package com.hazia.factotum.data.item

import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.label.LABELLED
import com.hazia.factotum.data.label.resolver
import com.hazia.factotum.data.page.PageState
import com.hazia.factotum.data.page.automatic
import com.hazia.factotum.data.page.changePageTitle
import com.hazia.factotum.data.page.pageOfRowTask
import com.hazia.factotum.data.page.pageStates
import com.hazia.factotum.data.page.purgePage
import com.hazia.factotum.data.page.restorePage
import com.hazia.factotum.data.page.trashPage
import com.hazia.factotum.data.reminder.ALERT
import com.hazia.factotum.data.reminder.REMINDER
import com.hazia.factotum.data.sync.StagedStore
import com.hazia.factotum.data.sync.readChunked
import com.hazia.factotum.data.time.TIME_SPAN
import com.hazia.factotum.data.time.endRunning
import com.hazia.factotum.data.time.localNow
import com.hazia.factotum.core.habit.dayOf
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.schedule.Schedule
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/** The one way the app writes items (SPEC:R12), each write through [writes]. [newId] makes row ids (ULIDs). */
internal class ItemRepository(
    private val db: FactotumDatabase,
    private val writes: LocalWrites,
    private val newId: () -> String,
    private val now: () -> LocalDateTime = ::localNow,
) {
    private val dao = db.itemDao()
    private val times = db.timeDao()
    private val reminders = db.reminderDao()
    private val sync = db.syncDao()
    private val clock = writes.clock
    private val merger = writes.merger

    /** Makes a task; under [parentId] it is a subtask, which has none of its own and does not repeat (SPEC:R51). */
    suspend fun createTask(
        title: String,
        start: LocalDate? = null,
        at: LocalTime? = null,
        due: LocalDate? = null,
        importance: Long = 0,
        capacityRank: Long? = null,
        parentId: String? = null,
        recurrence: Recurrence? = null,
        labelId: String? = null,
    ): String = create(ItemKind.TASK, title, parentId, schedule(start, at, null, null, due) + recurrenceValues(recurrence), TaskStatus.PENDING, importance, capacityRank, labelId)

    suspend fun createEvent(
        title: String,
        start: LocalDate,
        at: LocalTime? = null,
        endDate: LocalDate? = null,
        endTime: LocalTime? = null,
        recurrence: Recurrence? = null,
        labelId: String? = null,
    ): String = create(ItemKind.EVENT, title, null, schedule(start, at, endDate, endTime, null) + recurrenceValues(recurrence), null, 0, null, labelId)

    /** Writes the new item, its label included, in one write: a failed write leaves nothing to make again. */
    private suspend fun create(
        kind: ItemKind,
        title: String,
        parentId: String?,
        schedule: Map<String, Any?>,
        status: TaskStatus?,
        importance: Long,
        capacityRank: Long?,
        labelId: String?,
    ): String {
        val id = newId()
        var order: Double? = null
        writes.write({
            if (parentId != null) {
                require(schedule["recurrence_kind"] == null) { "a subtask does not repeat" }
                val tree = dao.taskTree()
                requireParent(parentId, tree)
                order = lastUnder(parentId, tree)
            }
            mapOf(ITEM to listOf(id))
        }) { store, _ ->
            merger.created(store, itemRow(id, clock.tick(), kind, title, parentId, schedule, status, importance, capacityRank, labelId = labelId, sortOrder = order))
        }
        return id
    }

    /** Refuses [parentId] as a task's parent unless it is a live task and no subtask itself: one level (SPEC:R51). */
    private suspend fun requireParent(parentId: String, tree: TaskTree) {
        val parent = dao.items(listOf(parentId)).singleOrNull()?.takeIf { it.kind == ItemKind.TASK.name && it.deletedAt == null && !tree.gone(parentId) }
        requireNotNull(parent) { "no live task $parentId" }
        require(tree.parent(parentId) == null) { "$parentId is a subtask, so it has none" }
    }

    /** Where one more subtask of [id] goes: last in the order of a bundle (SPEC:R263), or none, by when each was made. */
    private suspend fun lastUnder(id: String, tree: TaskTree): Double? = tasksUnder(id, tree).mapNotNull { it.sortOrder }.maxOrNull()?.plus(1)

    private suspend fun tasksUnder(id: String, tree: TaskTree): List<ItemEntity> = readChunked(tree.liveUnder(id).map { it.id }) { dao.items(it) }

    /**
     * The live subtasks of task [id], in the order a bundle gave them (SPEC:R263), then that they were made in. A
     * level under them, which only two devices apart or an import can make, is listed with them (SPEC:R51).
     */
    suspend fun subtasks(id: String): List<Item> =
        tasksUnder(id, dao.taskTree()).sortedWith(compareBy({ it.sortOrder ?: 0.0 }, { it.id })).map { it.toItem() }

    /**
     * Moves task [id] under the task [parentId], last in a bundle's order, or with null lets it stand on its own
     * (SPEC:R51, R263), in one write. Let out, it keeps its own day, planned or due; one with neither gets the day of
     * the task it was under, so it is not lost from sight. Returns what [undoMoves] turns back, or null when it was
     * there already and nothing was written.
     */
    suspend fun setParent(id: String, parentId: String?): TaskMove? {
        var made: TaskMove? = null
        var order: Double? = null
        writes.write({
            val item = requireNotNull(dao.items(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no live task $id" }
            if (item.parentId == parentId) return@write emptyMap()
            val tree = dao.taskTree()
            if (parentId != null) {
                require(parentId != id) { "a task cannot go under itself" }
                val why = refusal(item, tree)
                require(why == null || why == BundleRefusal.NOT_OPEN) { "task $id goes under no other: $why" }
                requireParent(parentId, tree)
                order = lastUnder(parentId, tree)
            }
            val day = if (parentId == null && item.startDate == null && item.dueDate == null) tree.top(id)?.let { dayOfTask(it.id) } else null
            made = TaskMove(id, item.parentId, item.sortOrder, day)
            mapOf(ITEM to listOf(id))
        }) { store, _ -> made?.let { move(store, id, parentId, order, it.day?.let { day -> mapOf("start_date" to day.toString()) }, clock.tick()) } }
        return made
    }

    /** Puts task [id] under [parentId] at [order], with [start]'s change of its day in the same stamp. */
    private fun move(store: StagedStore, id: String, parentId: String?, order: Double?, start: Map<String, Any?>?, s: Stamp) {
        val moved = requireNotNull(store.row(id)) { "no task $id" }.edit(DETAILS, s, mapOf("parent_id" to parentId, "sort_order" to order))
        store.put(if (start == null) moved else moved.edit(SCHEDULE, s, start))
    }

    /** The day task [id] is seen on: its personal day, else the day it is due; a repeating one that began before today is seen today. */
    private suspend fun dayOfTask(id: String): LocalDate? {
        val item = dao.items(listOf(id)).single()
        val dayStart = db.dayStart()
        val on = item.seenDay(dayStart) ?: return null
        return if (item.repeat.kind == null) on else maxOf(on, dayOf(now(), dayStart))
    }

    /**
     * Gathers the tasks [ids], in that order, under a new task [title] (SPEC:R263), in one write; each keeps all that is
     * its own. The bundle is for [day], the screen's; null, from a list of several days, takes the earliest day among
     * the tasks, planned or due. It carries the label they all carry. When one cannot go in, nothing is written and each
     * refusal says why.
     */
    suspend fun bundle(title: String, ids: List<String>, day: LocalDate?): Bundled {
        require(title.isNotBlank() && ids.isNotEmpty()) { "a bundle has a name and tasks" }
        val picked = ids.distinct()
        val bundle = newId()
        var why = emptyMap<String, BundleRefusal>()
        var tasks = emptyList<ItemEntity>()
        var on: LocalDate? = null
        var label: String? = null
        writes.write({
            why = bundleRefusals(picked)
            if (why.isNotEmpty()) return@write emptyMap()
            val rows = readChunked(picked) { dao.items(it) }.associateBy { it.id }
            tasks = picked.map(rows::getValue)
            val dayStart = db.dayStart()
            on = day ?: tasks.mapNotNull { it.seenDay(dayStart) }.minOrNull()
            val live = resolver(db.labelDao().allLabels())
            label = tasks.map { live(it.labelId) }.distinct().singleOrNull()
            mapOf(ITEM to picked + bundle)
        }) { store, _ ->
            if (tasks.isEmpty()) return@write
            val s = clock.tick()
            merger.created(store, itemRow(bundle, s, ItemKind.TASK, title.trim(), null, schedule(on, null, null, null, null), TaskStatus.PENDING, 0, null, labelId = label))
            picked.forEachIndexed { i, id -> move(store, id, bundle, i + 1.0, null, s) }
        }
        return if (why.isNotEmpty()) Bundled.Refused(why) else Bundled.Made(bundle, tasks.map { TaskMove(it.id, it.parentId, it.sortOrder, null) })
    }

    /** Which of [ids] cannot go in a bundle, and why (SPEC:R263), for the screen to say. */
    suspend fun bundleRefusals(ids: List<String>): Map<String, BundleRefusal> {
        val rows = readChunked(ids) { dao.items(it) }.associateBy { it.id }
        val tree = dao.taskTree()
        return ids.mapNotNull { id -> refusal(rows[id], tree)?.let { id to it } }.toMap()
    }

    /** Why [item] can go under no task (SPEC:R51, R263), or null when it can. */
    private fun refusal(item: ItemEntity?, tree: TaskTree): BundleRefusal? = when {
        item == null || item.deletedAt != null || tree.gone(item.id) -> BundleRefusal.GONE
        item.kind != ItemKind.TASK.name -> BundleRefusal.NOT_A_TASK
        pageOfRowTask(item.id) != null -> BundleRefusal.DATABASE_ROW
        item.repeat.kind != null -> BundleRefusal.REPEATS
        tree.liveUnder(item.id).isNotEmpty() -> BundleRefusal.HAS_SUBTASKS
        item.status != TaskStatus.PENDING.name -> BundleRefusal.NOT_OPEN
        else -> null
    }

    /**
     * Turns [moves] back in one write, as Undo does: each task to where it was, without the day its move gave it, and
     * the [bundle] made for them to the Trash. One whose parent is gone or a subtask itself since, or that was given a
     * repeat or subtasks since (SPEC:R51), stands on its own, on the day it was given.
     */
    suspend fun undoMoves(moves: List<TaskMove>, bundle: String? = null) {
        val back = mutableMapOf<String, Pair<String?, Boolean>>()
        writes.write({
            val tree = dao.taskTree()
            val rows = readChunked((moves.flatMap { listOfNotNull(it.itemId, it.parentId) } + listOfNotNull(bundle)).distinct()) { dao.items(it) }.associateBy { it.id }
            for (m in moves) {
                val item = rows[m.itemId] ?: continue
                val parent = m.parentId?.takeIf {
                    item.repeat.kind == null && tree.liveUnder(item.id).isEmpty() && rows[it]?.deletedAt == null && it in rows && !tree.gone(it) && tree.parent(it) == null
                }
                val given = parent != null && m.day != null && item.startDate == m.day.toString() && item.startTime == null && reminders.remindersOf(item.id).isEmpty()
                back[item.id] = parent to given
            }
            val gone = bundle?.takeIf { rows[it]?.deletedAt == null && it in rows }?.let { b -> listOf(b) + tree.liveUnder(b).map { it.id }.filter { it !in back } }.orEmpty()
            mapOf(ITEM to back.keys.toList() + gone, TIME_SPAN to readChunked(gone) { times.runningOf(it) })
        }) { store, targets ->
            val s = clock.tick()
            for (m in moves) {
                val (parent, given) = back[m.itemId] ?: continue
                move(store, m.itemId, parent, m.order.takeIf { parent != null }, if (given) mapOf("start_date" to null) else null, s)
            }
            trash(store, targets.getValue(ITEM) - back.keys, targets.getValue(TIME_SPAN), s)
        }
    }

    /** Renames [id]; a row's task is renamed through its page, which renames both (rows as tasks, answer 15). */
    suspend fun rename(id: String, title: String) {
        requireRowHere(id)
        pageOfRowTask(id)?.let { changePageTitle(db, writes, it, "title" to title) } ?: edit(id, DETAILS, mapOf("title" to title))
    }

    /** Sets what is written about the live item [id], trimmed (SPEC:R259); a blank text leaves it with no notes. */
    suspend fun setNotes(id: String, notes: String?) = writes.write({
        requireNotNull(dao.items(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no live item $id" }
        mapOf(ITEM to listOf(id))
    }) { store, _ ->
        store.put(requireNotNull(store.row(id)).set(NOTES, clock.tick(), mapOf("notes" to notes?.trim()?.ifEmpty { null })))
    }

    /**
     * Moves [id]. Taking the start date away from an item with live reminders is refused, as
     * adding a reminder to an undated item is (ADR 03): those reminders could never fire.
     */
    suspend fun reschedule(
        id: String, start: LocalDate?, at: LocalTime? = null, endDate: LocalDate? = null, endTime: LocalTime? = null, due: LocalDate? = null,
        consent: LeaveConsent? = null,
    ) =
        writes.write({
            require(start != null || reminders.remindersOf(id).isEmpty()) { "item $id has reminders, so it keeps a start date" }
            mapOf(ITEM to listOf(id), HABIT_IF to routineOf(id))
        }) { store, targets ->
            asStep(store, id, schedule(start, at, endDate, endTime, due) - "deleted_at", targets.getValue(HABIT_IF), consent)
        }

    /** Sets how [id] repeats (ADR 04), from its start; an item that repeats needs a start date. */
    suspend fun setRecurrence(id: String, recurrence: Recurrence?, consent: LeaveConsent? = null) = writes.write({
        require(recurrence == null || dao.items(listOf(id)).singleOrNull()?.startDate != null) { "item $id has no start date to repeat from" }
        requireRepeats(id, recurrence)
        mapOf(ITEM to listOf(id), HABIT_IF to routineOf(id))
    }) { store, targets ->
        asStep(store, id, recurrenceValues(recurrence), targets.getValue(HABIT_IF), consent)
    }

    /**
     * Writes a When sentence's stored form (SPEC:R249) to [id] as one change: its start, end and recurrence together,
     * so no reader sees a new start under an old rule. The due date is not the sentence's and is kept; a length
     * (`duration_min`) gives way to an end the sentence sets. A null [schedule] takes the item's date away, as Undo
     * does for an item that had none; one with live reminders keeps it (ADR 03).
     */
    suspend fun setSchedule(id: String, schedule: Schedule?, consent: LeaveConsent? = null) = writes.write({
        require(schedule != null || reminders.remindersOf(id).isEmpty()) { "item $id has reminders, so it keeps a start date" }
        requireRepeats(id, schedule?.recurrence)
        mapOf(ITEM to listOf(id), HABIT_IF to routineOf(id))
    }) { store, targets ->
        val ends = schedule?.endDate != null || schedule?.endTime != null
        val values = schedule(schedule?.start, schedule?.at, schedule?.endDate, schedule?.endTime, null) - "due_date" - "deleted_at" +
            recurrenceValues(schedule?.recurrence) + (if (ends) mapOf("duration_min" to null) else emptyMap())
        asStep(store, id, values, targets.getValue(HABIT_IF), consent)
    }

    /** Refuses a repeat on a subtask, which has none (SPEC:R51): it has one status, its bundle's row on Today no occurrence of it. */
    private suspend fun requireRepeats(id: String, recurrence: Recurrence?) =
        require(recurrence == null || dao.taskTree().parent(id) == null) { "a subtask does not repeat" }

    /**
     * Sets how long task [id] takes, in minutes, or with null that no one said (SPEC:R229, R85). An event is as long as
     * its end says, and a habit's length is `HabitRepository`'s.
     */
    suspend fun setLength(id: String, minutes: Long?) = writes.write({
        require(minutes == null || minutes > 0) { "a length is at least a minute" }
        requireNotNull(dao.items(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null && it.kind == ItemKind.TASK.name }) { "no live task $id" }
        mapOf(ITEM to listOf(id))
    }) { store, _ -> store.put(requireNotNull(store.row(id)).edit(SCHEDULE, clock.tick(), mapOf("duration_min" to minutes))) }

    /** The ifs of the routines [id] is a step of, when it is a habit (SPEC:R221), so a write can read their windows. */
    private suspend fun routineOf(id: String): List<String> =
        if (dao.items(listOf(id)).singleOrNull()?.kind == ItemKind.HABIT.name) dao.routinesOf(id) else emptyList()

    /**
     * Writes [values] to [id]'s schedule, its own alone: a step keeps its own times in its routines'
     * windows (SPEC:R221), asked about first where a window held it and would miss them (SPEC:R242).
     */
    private fun asStep(store: StagedStore, id: String, values: Map<String, Any?>, routines: List<String>, consent: LeaveConsent?) {
        val was = requireNotNull(store.row(id)) { "no item $id" }
        askBeforeStepLeaving(store, was, values, routines, consent)
        store.put(was.edit(SCHEDULE, clock.tick(), values))
    }

    /**
     * Sets a task's status; done or skipped, its running timers stop (owner, 2026-10-02). Its Done marks its open
     * subtasks in the same stamp, and by that stamp an Undo finds exactly those again (SPEC:R263).
     */
    suspend fun setStatus(id: String, status: TaskStatus) = writes.write({
        val ids = listOf(id) + markedWith(id, status)
        mapOf(ITEM to ids, TIME_SPAN to if (status == TaskStatus.PENDING) emptyList() else readChunked(ids) { times.runningOf(it) })
    }) { store, targets ->
        val s = clock.tick()
        for (target in targets.getValue(ITEM)) {
            store.put(requireNotNull(store.row(target)) { "no item $target" }.edit(STATUS, s, mapOf("status" to status.name)))
        }
        endRunning(store, targets.getValue(TIME_SPAN), now(), s)
    }

    /** The subtasks [status] on task [id] is for too: the open ones for Done, those its Done marked for pending. */
    private suspend fun markedWith(id: String, status: TaskStatus): List<String> {
        if (status == TaskStatus.SKIPPED) return emptyList()
        val under = tasksUnder(id, dao.taskTree()).ifEmpty { return emptyList() }
        if (status == TaskStatus.DONE) return under.filter { it.status == TaskStatus.PENDING.name }.map { it.id }
        val task = dao.items(listOf(id)).single()
        return under.filter { it.status == TaskStatus.DONE.name && it.statusHlc == task.statusHlc && it.statusDevice == task.statusDevice }.map { it.id }
    }

    /** The manual order of an activity, of a habit inside its time block (ADR 07), or of a task in its bundle (SPEC:R263). */
    suspend fun setSortOrder(id: String, order: Double) = edit(id, DETAILS, mapOf("sort_order" to order))

    suspend fun setImportance(id: String, importance: Long) = edit(id, STATUS, mapOf("importance" to importance))

    suspend fun setCapacityRank(id: String, rank: Long?) = edit(id, STATUS, mapOf("capacity_rank" to rank))

    /**
     * Deletes [id] and every subtask under it, which go with it (ADR 02, SPEC:R51), and stops their
     * running timers (owner, 2026-10-02); "delete forever" is [purge]. An activity is deleted with its
     * time by `ActivityRepository`. A row's task is deleted with its row, as they are one thing
     * (rows as tasks, answer 17).
     */
    suspend fun delete(id: String) {
        requireRowHere(id)
        pageOfRowTask(id)?.takeIf { rowIsLive(id, it) }?.let { trashPage(db, writes, it, now()); return }
        writes.write({
            // A second delete would stamp the item again, and its restore would no longer find the subtasks the first took.
            requireNotNull(dao.items(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no item $id" }
            val ids = listOf(id) + dao.taskTree().liveUnder(id).map { it.id }
            mapOf(ITEM to ids, TIME_SPAN to readChunked(ids) { times.runningOf(it) })
        }) { store, targets -> trash(store, targets.getValue(ITEM), targets.getValue(TIME_SPAN), clock.tick()) }
    }

    /** Deletes [ids] as one deletion, by its stamp [s], and stops their timers [running]. */
    private fun trash(store: StagedStore, ids: List<String>, running: List<String>, s: Stamp) {
        for (id in ids) store.put(requireNotNull(store.row(id)) { "no item $id" }.edit(SCHEDULE, s, mapOf("deleted_at" to s.hlc)))
        endRunning(store, running, now(), s)
    }

    /**
     * Restores [id] from the Trash (owner, 2026-10-09), as an edit with a new stamp, so it syncs as
     * any change does: with it come the subtasks its deletion took, at every level, and, for a standalone reminder,
     * the reminders that went with it, each deleted in that one stamp; a subtask deleted by hand
     * before stays in the Trash. A row's task comes back with its row, as they are one thing. A
     * subtask whose parent, or a habit whose tracker, is in the Trash waits for it, and one whose parent
     * is a subtask itself by now goes under the top task, where it shows (SPEC:R51); an activity is
     * restored with its time by `ActivityRepository`. A step of a routine comes back with its own days
     * and times, in its routine's window or beside it (SPEC:R221).
     */
    suspend fun restore(id: String) {
        pageOfRowTask(id)?.takeIf { db.pageDao().pages(listOf(it)).singleOrNull()?.deletedAt != null }?.let { return restorePage(db, writes, it) }
        var top: String? = null
        var order: Double? = null
        writes.write({
            val item = requireNotNull(dao.items(listOf(id)).singleOrNull()?.takeIf { it.deletedAt != null }) { "item $id is not in the Trash" }
            require(item.kind != ItemKind.ACTIVITY.name) { "an activity is restored with its time, by ActivityRepository" }
            val tree = dao.taskTree()
            require(!tree.gone(id)) { "subtask $id waits for its parent" }
            top = tree.top(id)?.id?.takeIf { it != tree.parent(id) }
            order = top?.let { lastUnder(it, tree) }
            require(item.trackerId?.let { t -> db.trackerDao().trackers(listOf(t)).singleOrNull()?.deletedAt == null } ?: true) { "habit $id waits for its tracker" }
            mapOf(
                ITEM to listOf(id) + tree.under(id).filter { it.deletedAt == item.deletedAt }.map { it.id },
                REMINDER to if (item.kind == ItemKind.REMINDER.name) reminders.everyReminderOf(id).filter { it.deletedAt == item.deletedAt }.map { it.id } else emptyList(),
            )
        }) { store, targets ->
            val s = clock.tick()
            targets.getValue(ITEM).forEach { store.put(requireNotNull(store.row(it)).edit(SCHEDULE, s, mapOf("deleted_at" to null))) }
            top?.let { move(store, id, it, order, null, s) }
            targets.getValue(REMINDER).forEach { store.put(requireNotNull(store.row(it)).edit(ALERT, s, mapOf("deleted_at" to null))) }
        }
    }

    /**
     * The tasks, events, standalone reminders and habits in the Trash, each once: not a subtask or
     * a habit that comes back with its parent or tracker, nor a row's task (its row is in the pages'
     * Trash), nor an activity (`ActivityRepository.trashed`).
     */
    suspend fun trashed(): List<Item> {
        val gone = dao.deletedItems()
        val goneIds = gone.associateBy { it.id }
        val tree = dao.taskTree()
        val goneTrackers = readChunked(gone.mapNotNull { it.trackerId }.distinct()) { db.trackerDao().trackers(it) }.filter { it.deletedAt != null }.associateBy { it.id }
        return gone.filter { i ->
            i.kind != ItemKind.ACTIVITY.name && pageOfRowTask(i.id) == null &&
                tree.parent(i.id)?.let(goneIds::get)?.deletedAt != i.deletedAt &&
                i.trackerId?.let(goneTrackers::get)?.deletedAt != i.deletedAt
        }.map { it.toItem() }
    }

    /**
     * "Delete forever" (ADR 01), from the Trash only (owner, 2026-10-09): the purge travels; subtasks,
     * completions and tracked time go by the foreign keys, so a task that stands on its own though its
     * row names one of those (SPEC:R51) is let out first. An activity is deleted forever by
     * `ActivityRepository`, which takes its goals too. A purge from a peer is the import's own
     * (`Merger.import`), and applies to a row live here too. A habit takes its if with it when no
     * other item names it (SPEC:R221).
     */
    suspend fun purge(id: String) {
        pageOfRowTask(id)?.takeIf { db.pageDao().pages(listOf(it)).singleOrNull()?.deletedAt != null }?.let { return purgePage(db, writes, it) }
        writes.write({
            val item = requireNotNull(dao.items(listOf(id)).singleOrNull()) { "no item $id" }
            require(item.kind != ItemKind.ACTIVITY.name) { "an activity is deleted forever by ActivityRepository, with its goals" }
            require(item.deletedAt != null) { "only an item in the Trash is deleted forever" }
            mapOf(ITEM to listOf(id) + dao.taskTree().loose(id)) + dao.goingWith(if (item.kind == ItemKind.HABIT.name) listOf(id) else emptyList())
        }) { store, targets ->
            val loose = targets.getValue(ITEM) - id
            // The app's move, not a person's.
            if (loose.isNotEmpty()) automatic(clock.tick()).let { s -> loose.forEach { move(store, it, null, null, null, s) } }
            merger.purge(store, id)
            (targets.getValue(ROUTINE_STEP) + targets.getValue(HABIT_IF)).forEach { merger.purge(store, it) }
        }
    }

    /**
     * Records how one occurrence of a recurring task was resolved (ADR 02's completion log). The
     * occurrence is named by the date-time the series gave it, or an added one's own, so two
     * occurrences on one day are told apart, and by its day, so it follows a changed time (SPEC:R50). The task's running timers stop (owner, 2026-10-02).
     */
    suspend fun resolve(itemId: String, occurrence: LocalDateTime, outcome: Outcome): String = resolve(itemId, outcome) { occurrence }

    /** As [resolve], the occurrence found by [occurrence] inside the write, so two taps never resolve one twice. */
    suspend fun resolve(itemId: String, outcome: Outcome, occurrence: suspend () -> LocalDateTime): String {
        val id = newId()
        var at = LocalDateTime(1, 1, 1, 0, 0)
        var day: String? = null
        writes.write({
            at = occurrence()
            day = dao.items(listOf(itemId)).singleOrNull()?.series(dao.liveEditsOf(itemId).map { it.toEdit() }, db.dayStart())?.name(at)?.day
            mapOf(COMPLETION to listOf(id), TIME_SPAN to times.runningOf(listOf(itemId)))
        }) { store, targets ->
            val s = clock.tick()
            merger.created(store, Row(COMPLETION, id, mapOf(
                WHOLE to Group(s, mapOf(
                    "item_id" to itemId, "occurrence" to at.toString(), "occurrence_day" to day, "status" to outcome.name, "deleted_at" to null,
                )),
            )))
            endRunning(store, targets.getValue(TIME_SPAN), now(), s, occurrence = at.date)
        }
        return id
    }

    /**
     * Each occurrence's outcome. Two devices resolving one occurrence leave two log rows; the
     * later stamp is the answer.
     */
    suspend fun outcomes(itemId: String): Map<LocalDateTime, Outcome> {
        val series = dao.items(listOf(itemId)).singleOrNull()?.series(dao.liveEditsOf(itemId).map { it.toEdit() }, db.dayStart())
        return dao.completionsOf(itemId).groupBy { c -> c.name().let { series?.now(it) ?: it.at } }
            .mapValues { (_, rows) -> Outcome.valueOf(rows.maxBy { Stamp(it.hlc, it.device) }.status) }
    }

    suspend fun item(id: String): Item? = dao.items(listOf(id)).singleOrNull()?.toItem()

    /**
     * One day's timeline (Tendril): timed items in time order, then whole-day ones. Standalone
     * reminders show only with [showReminders], a setting that is off by default (ADR 03).
     */
    suspend fun day(date: LocalDate, showReminders: Boolean): List<Item> = dao.day(date.toString(), showReminders).map { it.toItem() }

    /** Equipoise's capacity-sized day: at most [n] pending top-level tasks, by capacity rank. */
    suspend fun capacity(date: LocalDate, n: Int): List<Item> = dao.capacity(date.toString(), n).map { it.toItem() }

    suspend fun questions(): List<Question> = sync.allAsks().map { Question(it.id, it.grp) }

    /**
     * Settles a pending question. "Keep both" makes their version a new item with copies of the
     * item's reminders, or its time would pass without them; one with no date can have none.
     */
    suspend fun answer(question: Question, answer: Answer) {
        val (id, group) = question
        // A row's task is one with its row: a copy would be a task of no row (answer 21).
        require(answer != Answer.KEEP_BOTH || pageOfRowTask(id) == null) { "a row's task keeps one date" }
        val copy = if (answer == Answer.KEEP_BOTH) newId() else null
        val copied = mutableMapOf<String, String>()
        writes.write({
            if (copy != null) {
                reminders.remindersOf(id).forEach { copied[it.id] = newId() }
            }
            mapOf(ITEM to listOfNotNull(id, copy), REMINDER to (copied.keys + copied.values).toList())
        }) { store, _ ->
            when (answer) {
                Answer.KEEP_MINE -> merger.keepMine(store, id, group)
                Answer.TAKE_THEIRS -> merger.takeTheirs(store, id, group)
                Answer.KEEP_BOTH -> {
                    val made = merger.keepBoth(store, id, group, requireNotNull(copy))
                    if (made.groups.getValue(SCHEDULE).values["start_date"] == null) return@write
                    val s = clock.tick()
                    for ((original, reminderCopy) in copied) {
                        val groups = requireNotNull(store.row(original)).groups.mapValues { (name, g) ->
                            Group(s, if (name == ALERT) g.values + ("item_id" to copy) else g.values)
                        }
                        merger.created(store, Row(REMINDER, reminderCopy, groups))
                    }
                }
            }
        }
    }

    private suspend fun edit(id: String, group: String, changes: Map<String, Any?>) = writes.edit(ITEM, id, group) { changes }

    /**
     * Refuses a rename or a delete of a row's task whose page has not reached this device yet: its
     * title and its life are its row's, so the page's arrival would undo either.
     */
    private suspend fun requireRowHere(id: String) {
        val page = pageOfRowTask(id) ?: return
        require(pageStates(db, listOf(page)).getValue(page) != PageState.ABSENT) { "the row of task $id has not reached this device yet" }
    }

    /** Whether row task [id] and its page [pageId] are both live: deleting it then deletes its row; a task its row let go of is deleted alone. */
    private suspend fun rowIsLive(id: String, pageId: String) =
        dao.items(listOf(id)).singleOrNull()?.deletedAt == null && db.pageDao().pages(listOf(pageId)).singleOrNull()?.deletedAt == null

}

/** An item's schedule group values; a new item is not deleted. */
internal fun schedule(start: LocalDate?, at: LocalTime?, endDate: LocalDate?, endTime: LocalTime?, due: LocalDate?) = mapOf(
    "start_date" to start?.toString(), "start_time" to at?.toString(), "end_date" to endDate?.toString(),
    "end_time" to endTime?.toString(), "due_date" to due?.toString(), "deleted_at" to null,
)

/** A new item row, every group stamped [s]. */
internal fun itemRow(
    id: String,
    s: Stamp,
    kind: ItemKind,
    title: String,
    parentId: String?,
    schedule: Map<String, Any?>,
    status: TaskStatus?,
    importance: Long,
    capacityRank: Long?,
    trackerId: String? = null,
    blockId: String? = null,
    labelId: String? = null,
    sortOrder: Double? = null,
) = Row(ITEM, id, mapOf(
    DETAILS to Group(s, mapOf(
        "kind" to kind.name, "title" to title, "parent_id" to parentId, "tracker_id" to trackerId, "block_id" to blockId,
        "icon" to null, "color" to null, "sort_order" to sortOrder,
    )),
    SCHEDULE to Group(s, mapOf<String, Any?>("pause_from" to null, "pause_until" to null, "duration_min" to null) + schedule),
    STATUS to Group(s, mapOf("status" to status?.name, "importance" to importance, "capacity_rank" to capacityRank)),
    LABELLED to Group(s, mapOf("label_id" to labelId)),
))

internal fun ItemEntity.toItem() = Item(
    id = id,
    kind = ItemKind.valueOf(kind),
    title = title,
    parentId = parentId,
    start = startDate?.let(LocalDate::parse),
    at = startTime?.let(LocalTime::parse),
    endDate = endDate?.let(LocalDate::parse),
    endTime = endTime?.let(LocalTime::parse),
    due = dueDate?.let(LocalDate::parse),
    deleted = deletedAt != null,
    status = status?.let(TaskStatus::valueOf),
    importance = importance,
    capacityRank = capacityRank,
    recurrence = recurrence(),
    trackerId = trackerId,
    pauseFrom = pauseFrom?.let(LocalDate::parse),
    pauseUntil = pauseUntil?.let(LocalDate::parse),
    blockId = blockId,
    durationMin = durationMin,
    notes = notes,
)

/** The personal day (SPEC:R94) a one-off's start falls on, or null when it has none. */
internal fun ItemEntity.personalDay(dayStart: LocalTime): LocalDate? = dtstart()?.let { if (startTime == null) it.date else dayOf(it, dayStart) }

/** The day a one-off is seen on (SPEC:R248): its personal day, else the day it is due; null when it has neither. */
internal fun ItemEntity.seenDay(dayStart: LocalTime): LocalDate? = personalDay(dayStart) ?: dueDate?.let(LocalDate::parse)

internal fun ItemEntity.dtstart(): LocalDateTime? = startDate?.let { dtstartOf(it, startTime) }

/** Where an item's recurrence starts (DTSTART): its start date at its start time, or midnight for a whole-day item. */
internal fun dtstartOf(startDate: String, startTime: String?) = LocalDateTime(LocalDate.parse(startDate), startTime?.let(LocalTime::parse) ?: LocalTime(0, 0))
