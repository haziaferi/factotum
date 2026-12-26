package com.hazia.factotum.data.item

import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.label.LABELLED
import com.hazia.factotum.data.page.PageState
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
        writes.write(mapOf(ITEM to listOf(id))) { store ->
            merger.created(store, itemRow(id, clock.tick(), kind, title, parentId, schedule, status, importance, capacityRank, labelId = labelId))
        }
        return id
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
        mapOf(ITEM to listOf(id), HABIT_IF to routineOf(id))
    }) { store, targets ->
        val ends = schedule?.endDate != null || schedule?.endTime != null
        val values = schedule(schedule?.start, schedule?.at, schedule?.endDate, schedule?.endTime, null) - "due_date" - "deleted_at" +
            recurrenceValues(schedule?.recurrence) + (if (ends) mapOf("duration_min" to null) else emptyMap())
        asStep(store, id, values, targets.getValue(HABIT_IF), consent)
    }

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

    /** Sets a task's status; done or skipped, its running timers stop (owner, 2026-10-02). */
    suspend fun setStatus(id: String, status: TaskStatus) = writes.write({
        mapOf(ITEM to listOf(id), TIME_SPAN to if (status == TaskStatus.PENDING) emptyList() else times.runningOf(listOf(id)))
    }) { store, targets ->
        val s = clock.tick()
        store.put(requireNotNull(store.row(id)) { "no item $id" }.edit(STATUS, s, mapOf("status" to status.name)))
        endRunning(store, targets.getValue(TIME_SPAN), now(), s)
    }

    /** The manual order of an activity, or of a habit inside its time block (ADR 07). */
    suspend fun setSortOrder(id: String, order: Double) = edit(id, DETAILS, mapOf("sort_order" to order))

    suspend fun setImportance(id: String, importance: Long) = edit(id, STATUS, mapOf("importance" to importance))

    suspend fun setCapacityRank(id: String, rank: Long?) = edit(id, STATUS, mapOf("capacity_rank" to rank))

    /**
     * Deletes [id] and its subtasks, which go with their parent (ADR 02), and stops their running
     * timers (owner, 2026-10-02); "delete forever" is [purge]. An activity is deleted with its
     * time by `ActivityRepository`. A row's task is deleted with its row, as they are one thing
     * (rows as tasks, answer 17).
     */
    suspend fun delete(id: String) {
        requireRowHere(id)
        pageOfRowTask(id)?.takeIf { rowIsLive(id, it) }?.let { trashPage(db, writes, it, now()); return }
        writes.write({
            // A second delete would stamp the item again, and its restore would no longer find the subtasks the first took.
            requireNotNull(dao.items(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no item $id" }
            val ids = listOf(id) + dao.liveChildren(id)
            mapOf(ITEM to ids, TIME_SPAN to times.runningOf(ids))
        }) { store, targets ->
            val s = clock.tick()
            for (target in targets.getValue(ITEM)) {
                store.put(requireNotNull(store.row(target)) { "no item $target" }.edit(SCHEDULE, s, mapOf("deleted_at" to s.hlc)))
            }
            endRunning(store, targets.getValue(TIME_SPAN), now(), s)
        }
    }

    /**
     * Restores [id] from the Trash (owner, 2026-10-09), as an edit with a new stamp, so it syncs as
     * any change does: with it come the subtasks its deletion took and, for a standalone reminder,
     * the reminders that went with it, each deleted in that one stamp; a subtask deleted by hand
     * before stays in the Trash. A row's task comes back with its row, as they are one thing. A
     * subtask whose parent, or a habit whose tracker, is in the Trash waits for it; an activity is
     * restored with its time by `ActivityRepository`. A step of a routine comes back with its own days
     * and times, in its routine's window or beside it (SPEC:R221).
     */
    suspend fun restore(id: String) {
        pageOfRowTask(id)?.takeIf { db.pageDao().pages(listOf(it)).singleOrNull()?.deletedAt != null }?.let { return restorePage(db, writes, it) }
        writes.write({
            val item = requireNotNull(dao.items(listOf(id)).singleOrNull()?.takeIf { it.deletedAt != null }) { "item $id is not in the Trash" }
            require(item.kind != ItemKind.ACTIVITY.name) { "an activity is restored with its time, by ActivityRepository" }
            require(item.parentId?.let { p -> dao.items(listOf(p)).singleOrNull()?.deletedAt == null } ?: true) { "subtask $id waits for its parent" }
            require(item.trackerId?.let { t -> db.trackerDao().trackers(listOf(t)).singleOrNull()?.deletedAt == null } ?: true) { "habit $id waits for its tracker" }
            mapOf(
                ITEM to listOf(id) + dao.children(id).filter { it.deletedAt == item.deletedAt }.map { it.id },
                REMINDER to if (item.kind == ItemKind.REMINDER.name) reminders.everyReminderOf(id).filter { it.deletedAt == item.deletedAt }.map { it.id } else emptyList(),
            )
        }) { store, targets ->
            val s = clock.tick()
            targets.getValue(ITEM).forEach { store.put(requireNotNull(store.row(it)).edit(SCHEDULE, s, mapOf("deleted_at" to null))) }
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
        val goneTrackers = readChunked(gone.mapNotNull { it.trackerId }.distinct()) { db.trackerDao().trackers(it) }.filter { it.deletedAt != null }.associateBy { it.id }
        return gone.filter { i ->
            i.kind != ItemKind.ACTIVITY.name && pageOfRowTask(i.id) == null &&
                i.parentId?.let(goneIds::get)?.deletedAt != i.deletedAt &&
                i.trackerId?.let(goneTrackers::get)?.deletedAt != i.deletedAt
        }.map { it.toItem() }
    }

    /**
     * "Delete forever" (ADR 01), from the Trash only (owner, 2026-10-09): the purge travels; subtasks,
     * completions and tracked time go by the foreign keys. An activity is deleted forever by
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
            mapOf(ITEM to listOf(id)) + dao.goingWith(if (item.kind == ItemKind.HABIT.name) listOf(id) else emptyList())
        }) { store, targets ->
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
     * Settles a pending question. "Keep both" makes their version a new item; a standalone
     * reminder's copy gets copies of its reminders too, or it would never fire.
     */
    suspend fun answer(question: Question, answer: Answer) {
        val (id, group) = question
        // A row's task is one with its row: a copy would be a task of no row (answer 21).
        require(answer != Answer.KEEP_BOTH || pageOfRowTask(id) == null) { "a row's task keeps one date" }
        val copy = if (answer == Answer.KEEP_BOTH) newId() else null
        val copied = mutableMapOf<String, String>()
        writes.write({
            if (copy != null && dao.items(listOf(id)).singleOrNull()?.kind == ItemKind.REMINDER.name) {
                reminders.remindersOf(id).forEach { copied[it.id] = newId() }
            }
            mapOf(ITEM to listOfNotNull(id, copy), REMINDER to (copied.keys + copied.values).toList())
        }) { store, _ ->
            when (answer) {
                Answer.KEEP_MINE -> merger.keepMine(store, id, group)
                Answer.TAKE_THEIRS -> merger.takeTheirs(store, id, group)
                Answer.KEEP_BOTH -> {
                    merger.keepBoth(store, id, group, requireNotNull(copy))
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
) = Row(ITEM, id, mapOf(
    DETAILS to Group(s, mapOf(
        "kind" to kind.name, "title" to title, "parent_id" to parentId, "tracker_id" to trackerId, "block_id" to blockId,
        "icon" to null, "color" to null, "sort_order" to null,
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

internal fun ItemEntity.dtstart(): LocalDateTime? = startDate?.let { dtstartOf(it, startTime) }

/** Where an item's recurrence starts (DTSTART): its start date at its start time, or midnight for a whole-day item. */
internal fun dtstartOf(startDate: String, startTime: String?) = LocalDateTime(LocalDate.parse(startDate), startTime?.let(LocalTime::parse) ?: LocalTime(0, 0))
