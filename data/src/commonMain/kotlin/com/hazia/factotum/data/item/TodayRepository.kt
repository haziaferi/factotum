package com.hazia.factotum.data.item

import com.hazia.factotum.core.capture.Capture
import com.hazia.factotum.core.capture.CaptureKind
import com.hazia.factotum.core.capture.schedule
import com.hazia.factotum.core.habit.dayOf
import com.hazia.factotum.core.habit.sinceDayStart
import com.hazia.factotum.core.plan.EarlierOrder
import com.hazia.factotum.core.recurrence.Occurrence
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.label.LabelRepository
import com.hazia.factotum.data.label.labelKey
import com.hazia.factotum.data.label.resolver
import com.hazia.factotum.data.reminder.Firing
import com.hazia.factotum.data.reminder.secondBefore
import com.hazia.factotum.data.settings.SettingsRepository
import com.hazia.factotum.data.sync.readChunked
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** One row of the Reminders list (SPEC:R257): an item at the occurrence its soonest firing stands for, and when that fires. */
data class ReminderRow(val row: TodayRow, val fires: LocalDateTime)

/** The Reminders list on personal [day] (SPEC:R257): its rows, soonest firing first; the rows done today; when the day ends (R94). */
data class RemindersList(val day: LocalDate, val rows: List<ReminderRow>, val doneToday: List<TodayRow>, val ends: LocalDateTime)

/** A label as a row shows it: its dot's colour and, for the screen reader, its name. */
data class RowLabel(val id: String, val name: String, val color: Long)

/**
 * One row of Today (SPEC:R248): a one-off item, or one occurrence of a repeating one, named by the date-time
 * its series gave it ([occurrence]). [day] is the personal day it falls on; [done] is done or skipped. [due] says
 * that [day] is the day a task is due, with no time when it is planned for another. A task that has subtasks, as a
 * bundle has, says how many ([subtasks]) and how many of them are done ([subtasksDone]) (SPEC:R263).
 */
data class TodayRow(
    val itemId: String,
    val kind: ItemKind,
    val title: String,
    val day: LocalDate,
    val at: LocalTime?,
    val endDate: LocalDate?,
    val endTime: LocalTime?,
    val occurrence: LocalDateTime?,
    val done: Boolean,
    val importance: Long,
    val label: RowLabel?,
    val due: Boolean = false,
    val subtasks: Int = 0,
    val subtasksDone: Int = 0,
)

/** A zone of Today: its open rows, then those that fold into "Done today · n" (decision 15). */
data class TodayZone(val open: List<TodayRow>, val done: List<TodayRow>)

/** Today's zones in M1 (SPEC:R248): "Still open from earlier" and the agenda; [ends] is the next day's start (R94). */
data class Today(val day: LocalDate, val earlier: TodayZone, val agenda: TodayZone, val ends: LocalDateTime)

/** What a capture line made (SPEC:R247): the item, or why nothing was made. */
sealed interface Captured {
    data class Made(val itemId: String, val day: LocalDate) : Captured
    /** A kind M1 does not build yet; the line is kept as typed. */
    data class NotYet(val kind: CaptureKind) : Captured
    /** Nothing left to name the item once the understood words were taken out. */
    data object NoTitle : Captured
}

/** Today's rows, ticking them and the capture line (SPEC:R247, R248), each write through [items] or [writes]. */
internal class TodayRepository(
    private val db: FactotumDatabase,
    private val writes: LocalWrites,
    private val items: ItemRepository,
    private val occurrences: OccurrenceRepository,
    private val labels: LabelRepository,
    private val settings: SettingsRepository,
) {
    private val dao = db.itemDao()

    /** The personal day [now] falls in (SPEC:R94). */
    suspend fun personalDay(now: LocalDateTime): LocalDate = dayOf(now, settings.dayStart())

    suspend fun today(day: LocalDate): Today = zones(day, settings.get(Settings.SHOW_REMINDERS_ON_DAY))

    /** Today's zones on [day], the agenda with the day's standalone reminders only when [showReminders] (SPEC:R55). */
    private suspend fun zones(day: LocalDate, showReminders: Boolean): Today {
        val dayStart = settings.dayStart()
        val next = day.plus(DatePeriod(days = 1))
        val tree = dao.taskTree()
        val since = LocalDateTime(day, dayStart).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
        val candidates = dao.todayCandidates(day.minus(DatePeriod(days = 1)).toString(), next.toString(), day.toString(), since)
            .filter { tree.alone(it.id) && !tree.gone(it.id) }
        val adrift = adrift(tree, dayStart)
        val label = labelsOf(candidates + adrift.keys)
        val earlier = mutableListOf<TodayRow>()
        val agenda = mutableListOf<TodayRow>()
        val (repeating, oneOff) = candidates.partition { it.repeat.kind != null }

        for (item in oneOff) {
            val on = item.personalDay(dayStart)
            val due = item.dueDate?.let(LocalDate::parse)
            val done = item.status != null && item.status != TaskStatus.PENDING.name
            fun row(at: LocalDate) = item.row(at, null, done, label, tree)
            when {
                on != null && (on == day || item.spans(on, day, dayStart)) -> if (item.kind != ItemKind.REMINDER.name || showReminders) agenda += row(on)
                // One from another day folds into "Done today" on the day it was ticked, which its status's stamp tells, and no other.
                item.kind == ItemKind.EVENT.name || done && item.statusDay(dayStart) != day -> {}
                due == day -> agenda += row(day).copy(at = null)
                else -> (on ?: due)?.takeIf { it < day }?.let { earlier += row(it) }
            }
        }
        for ((item, on) in adrift) {
            val row = item.row(on, null, false, label, tree)
            if (on == day) agenda += row else if (on < day) earlier += row
        }

        val completions = readChunked(repeating.map { it.id }) { dao.completionsOfItems(it) }.groupBy { it.itemId }
        val edits = readChunked(repeating.map { it.id }) { dao.liveEditsOfItems(it) }.groupBy({ it.itemId }, { it.toEdit() })
        for (item in repeating) {
            if (item.kind == ItemKind.REMINDER.name && !showReminders) continue
            val mine = edits[item.id].orEmpty()
            val resolved = completionsBy(item.series(mine, dayStart), completions[item.id].orEmpty())
            val untimed = item.startTime == null
            // An occurrence that started on an earlier day still shows on each later day it spans, as a one-off does:
            // the longest it may last is the series' own length, or one an edit gave.
            val lengths = if (item.kind == ItemKind.EVENT.name) mine.map { it.changes.durationMin?.minutes } else emptyList()
            val back = (lengths + item.length()).maxOf { it ?: Duration.ZERO }.inWholeDays + 1
            val from = LocalDateTime(day.minus(DatePeriod(days = back.toInt())), LocalTime(0, 0))
            for (o in occurrences.occurrences(item.id, from, LocalDateTime(next.plus(DatePeriod(days = 1)), LocalTime(0, 0)))) {
                val on = if (untimed && o.at.time == LocalTime(0, 0)) o.at.date else dayOf(o.at, dayStart)
                val ends = item.endOf(o)
                val spans = item.kind == ItemKind.EVENT.name && on < day && ends != null &&
                    reaches(ends.takeIf { !untimed }, ends.date, day, dayStart)
                if (on != day && !spans) continue
                agenda += item.row(on, o, resolved.has(o), label, tree, ends)
            }
        }
        return Today(day, zone(earlier, earlierOrder(settings.get(Settings.EARLIER_ORDER), dayStart)), zone(agenda, agendaOrder(day, dayStart)), LocalDateTime(next, dayStart))
    }

    /** The personal day an item's status was last written on, by the clock of the device that wrote it. */
    private fun ItemEntity.statusDay(dayStart: LocalTime): LocalDate =
        dayOf(Instant.fromEpochMilliseconds(statusHlc).toLocalDateTime(TimeZone.currentSystemDefault()), dayStart)

    /** Whether an event that began on the earlier day [on] still shows on [day]. */
    private fun ItemEntity.spans(on: LocalDate, day: LocalDate, dayStart: LocalTime): Boolean {
        if (kind != ItemKind.EVENT.name || on >= day) return false
        val end = endDate?.let(LocalDate::parse)
        val ends = if (startTime != null && endTime != null) LocalDateTime(end ?: LocalDate.parse(startDate!!), LocalTime.parse(endTime)) else null
        return reaches(ends, end ?: on, day, dayStart)
    }

    /** The open subtasks that show on their own and have no day (SPEC:R51), each by the day of the task it is under, so none is lost from sight. */
    private suspend fun adrift(tree: TaskTree, dayStart: LocalTime): Map<ItemEntity, LocalDate> {
        val alone = readChunked(tree.adrift()) { dao.items(it) }.filter { it.startDate == null && it.dueDate == null }
        val tops = readChunked(alone.map { tree.top(it.id)!!.id }.distinct()) { dao.items(it) }.associateBy { it.id }
        return alone.mapNotNull { item ->
            val top = tops.getValue(tree.top(item.id)!!.id)
            (top.personalDay(dayStart) ?: top.dueDate?.let(LocalDate::parse))?.let { item to it }
        }.toMap()
    }

    /**
     * The Reminders list on [day] (SPEC:R257): each item with a live reminder once, at the occurrence its soonest
     * firing from the day's start, that moment included, stands for, as [firings] gives those after a moment (soonest
     * first, SPEC:R56); then the rows of reminded items done today. A pending one-off on [day] or later whose
     * reminders all fired before the day stays listed, first, at its start. Reads only.
     */
    suspend fun reminders(day: LocalDate, firings: suspend (LocalDateTime) -> List<Firing>): RemindersList {
        val dayStart = settings.dayStart()
        val reminded = db.reminderDao().allReminders().filter { it.deletedAt == null }.map { it.itemId }.toSet()
        // Firings come soonest first, so an item's first is its soonest.
        val soonest = firings(secondBefore(LocalDateTime(day, dayStart))).filter { it.occurrence != null }.distinctBy { it.itemId }
        val tree = dao.taskTree()
        val entities = readChunked(reminded.toList()) { dao.items(it) }.filter { it.deletedAt == null && !tree.gone(it.id) }.associateBy { it.id }
        val label = labelsOf(entities.values.toList())
        val listed = soonest.map { it.itemId }.toSet()
        val fired = entities.values
            .filter { it.id !in listed && it.repeat.kind == null && it.startDate != null && (it.status == null || it.status == "PENDING") }
            .map { it to it.personalDay(dayStart)!! }
            .filter { (_, on) -> on >= day }
            .map { (item, on) -> ReminderRow(item.row(on, null, false, label, tree), LocalDateTime(LocalDate.parse(item.startDate!!), item.startTime?.let(LocalTime::parse) ?: dayStart)) }
            .sortedBy { it.fires }
        val rows = fired + soonest.mapNotNull { f ->
            val item = entities[f.itemId] ?: return@mapNotNull null
            // Firings are found without the series' title: an occurrence carries one only when an edit gave it its own.
            val o = requireNotNull(f.occurrence).let { if (it.title.isEmpty()) it.copy(title = item.title) else it }
            val row = if (item.repeat.kind != null) {
                val on = if (item.startTime == null && o.at.time == LocalTime(0, 0)) o.at.date else dayOf(o.at, dayStart)
                item.row(on, o, false, label, tree, item.endOf(o))
            } else {
                item.row(item.personalDay(dayStart)!!, null, false, label, tree)
            }
            ReminderRow(row, f.at)
        }
        // A standalone reminder done today folds here whether or not Today shows the day's.
        val done = zones(day, showReminders = true).let { it.agenda.done + it.earlier.done }.filter { it.itemId in reminded }
        return RemindersList(day, rows, done, LocalDateTime(day.plus(DatePeriod(days = 1)), dayStart))
    }

    /**
     * Whether an event that started on an earlier day still shows on [day]: a timed end ([ends]) once past
     * the day's start (SPEC:R94), so an evening running to 02:00 stays on its own day; else its end date.
     */
    private fun reaches(ends: LocalDateTime?, endDate: LocalDate, day: LocalDate, dayStart: LocalTime): Boolean =
        if (ends != null) ends > LocalDateTime(day, dayStart) else endDate >= day

    /**
     * Ticks [row], a task's or a standalone reminder's, done: a one-off's status, its open subtasks with it (SPEC:R263),
     * or a completion for its occurrence. An event has no Done (decision 02). A row already done is left as it is, so a second tap writes nothing; returns whether
     * this tick did it. [untick] puts it back.
     */
    suspend fun tick(row: TodayRow): Boolean {
        require(row.kind != ItemKind.EVENT) { "an event has no Done" }
        val occurrence = row.occurrence
        if (occurrence == null) {
            if (dao.items(listOf(row.itemId)).singleOrNull()?.status != TaskStatus.PENDING.name) return false
            items.setStatus(row.itemId, TaskStatus.DONE)
        } else {
            if (completionsNaming(row.itemId, occurrence).isNotEmpty()) return false
            items.resolve(row.itemId, occurrence, Outcome.DONE)
        }
        return true
    }

    /**
     * Puts [row] back open: a one-off to pending, or every live completion of its occurrence deleted, so the
     * deletion syncs and one written on another device goes too.
     */
    suspend fun untick(row: TodayRow) {
        val occurrence = row.occurrence ?: return items.setStatus(row.itemId, TaskStatus.PENDING)
        writes.write({
            mapOf(COMPLETION to completionsNaming(row.itemId, occurrence).map { it.id })
        }) { store, targets ->
            val s = writes.clock.tick()
            for (id in targets.getValue(COMPLETION)) {
                store.put(requireNotNull(store.row(id)) { "no completion $id" }.edit(WHOLE, s, mapOf("deleted_at" to s.hlc)))
            }
        }
    }

    /**
     * Makes the item a capture line read as (SPEC:R247): a task, or an event for `ev`, on its day and time, with
     * its label, made if no live label has that name (SPEC:R112), and its repeat, from the first day it falls on.
     */
    suspend fun capture(line: Capture): Captured {
        val kind = line.kind ?: CaptureKind.TASK
        if (kind != CaptureKind.TASK && kind != CaptureKind.EVENT) return Captured.NotYet(kind)
        if (line.title.isBlank()) return Captured.NoTitle
        val made = line.schedule()
        // The label first, found again by its name on a retry; then the item with it, in one write, so a line
        // added again after a failure never makes the item twice.
        val labelId = line.label?.let { name ->
            labels.labels().firstOrNull { labelKey(it.name) == labelKey(name) }?.id ?: labels.create(name)
        }
        val id = if (kind == CaptureKind.EVENT) {
            items.createEvent(line.title, made.start, made.at, recurrence = made.recurrence, labelId = labelId)
        } else {
            items.createTask(line.title, made.start, made.at, recurrence = made.recurrence, labelId = labelId)
        }
        return Captured.Made(id, dayOf(LocalDateTime(made.start, made.at ?: settings.dayStart()), settings.dayStart()))
    }

    private suspend fun labelsOf(items: List<ItemEntity>): (String?) -> RowLabel? {
        val all = db.labelDao().allLabels()
        val live = resolver(all)
        val byId = all.associateBy { it.id }
        return { id -> live(id)?.let(byId::getValue)?.let { RowLabel(it.id, it.name, it.color) } }
    }

    /** The live completions of [itemId]'s occurrence at [occurrence], those made before its time changed too (SPEC:R50); two devices resolving one leave two. */
    private suspend fun completionsNaming(itemId: String, occurrence: LocalDateTime): List<CompletionEntity> {
        val item = requireNotNull(dao.items(listOf(itemId)).singleOrNull()) { "no item $itemId" }
        return dao.completionsBy(item, settings.dayStart()).of(occurrence)
    }

    /**
     * How long each occurrence of a repeating item lasts when no edit gives its own: the series' `duration_min`,
     * else its first occurrence's span, from the start to `end_date` and `end_time`. Null when it has neither.
     */
    private fun ItemEntity.length(): Duration? {
        durationMin?.let { return it.minutes }
        if (endDate == null && endTime == null) return null
        val start = LocalDate.parse(startDate!!)
        val at = startTime?.let(LocalTime::parse) ?: LocalTime(0, 0)
        val end = LocalDateTime(endDate?.let(LocalDate::parse) ?: start, endTime?.let(LocalTime::parse) ?: at)
        return (end.toInstant(TimeZone.UTC) - LocalDateTime(start, at).toInstant(TimeZone.UTC)).takeIf { it.isPositive() }
    }

    /** When the occurrence [o] of an event ends, by its own length or else the series' (floating times, so read in UTC); a task's length is no end (SPEC:R229). */
    private fun ItemEntity.endOf(o: Occurrence): LocalDateTime? {
        if (kind != ItemKind.EVENT.name) return null
        val length = o.durationMin?.minutes ?: length() ?: return null
        return (o.at.toInstant(TimeZone.UTC) + length).toLocalDateTime(TimeZone.UTC)
    }

    private fun ItemEntity.row(on: LocalDate, o: Occurrence?, done: Boolean, label: (String?) -> RowLabel?, tree: TaskTree, ends: LocalDateTime? = null): TodayRow {
        val under = tree.liveUnder(id)
        return TodayRow(
            itemId = id,
            kind = ItemKind.valueOf(kind),
            title = o?.title ?: title,
            day = on,
            at = if (o != null) o.at.time.takeIf { startTime != null || it != LocalTime(0, 0) } else startTime?.let(LocalTime::parse),
            endDate = if (o == null) endDate?.let(LocalDate::parse) else ends?.date?.takeIf { it != o.at.date },
            endTime = if (o == null) endTime?.let(LocalTime::parse) else ends?.time?.takeIf { startTime != null },
            occurrence = o?.let { it.original ?: it.at },
            done = done && kind != ItemKind.EVENT.name,
            importance = importance,
            label = label(labelId),
            due = o == null && dueDate == on.toString(),
            subtasks = under.size,
            subtasksDone = under.count { !it.open },
        )
    }

    /** A zone's rows in [order], and those alike in it in the order they were made (SPEC:R231). */
    private fun zone(rows: List<TodayRow>, order: Comparator<TodayRow>): TodayZone {
        val sorted = rows.sortedWith(order.thenBy { it.itemId })
        return TodayZone(sorted.filter { !it.done }, sorted.filter { it.done })
    }

    private fun earlierOrder(chosen: EarlierOrder, dayStart: LocalTime): Comparator<TodayRow> = chosen.comparing(dayStart, { it.day }, { it.at }, { it.importance })

    /**
     * The agenda as a timeline (SPEC:R231): timed rows first, one still running from an earlier day before all of
     * [day]'s, each by its time from the day's start (SPEC:R94); then the untimed by importance, higher first.
     */
    private fun agendaOrder(day: LocalDate, dayStart: LocalTime): Comparator<TodayRow> =
        compareBy<TodayRow> { it.at == null }
            .thenBy { if (it.at == null) day else it.day }
            .thenBy { it.at?.sinceDayStart(dayStart) ?: 0 }
            .thenByDescending { if (it.at == null) it.importance else 0 }
}
