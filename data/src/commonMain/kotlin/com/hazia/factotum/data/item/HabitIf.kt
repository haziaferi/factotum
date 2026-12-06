package com.hazia.factotum.data.item

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hazia.factotum.core.habit.Connective
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.habit.RoutineWindow
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.sync.StagedStore
import kotlinx.datetime.LocalTime

internal const val HABIT_IF = "habit_if"

/** The item group naming a habit's if (SPEC:R221). */
internal const val IF = "if"

/** The item group holding a habit's energy (SPEC:R222). */
internal const val ENERGY = "energy"

/** The if group holding a routine's days and window (SPEC:R221), apart from its words. */
internal const val WINDOW = "window"

/**
 * An if that habits share (SPEC:R221, owner 2026-10-13): "[connective] [premise]", and a [name] when
 * the person gives the routine one. One group: the words are one sentence, edited together. Habits
 * name it without a foreign key. A routine's days and window (owner 2026-12-06) are a group of their
 * own, set once the person gives them: `days` a mask (Monday bit 0), `window_start` and `window_end`.
 */
@Entity(tableName = HABIT_IF)
internal data class HabitIfEntity(
    @PrimaryKey val id: String,
    val connective: String,
    val premise: String,
    val name: String?,
    val hlc: Long,
    val device: String,
    val days: Long? = null,
    @ColumnInfo(name = "window_start") val windowStart: String? = null,
    @ColumnInfo(name = "window_end") val windowEnd: String? = null,
    @ColumnInfo(name = "window_hlc") val windowHlc: Long? = null,
    @ColumnInfo(name = "window_device") val windowDevice: String? = null,
) {
    val window: RoutineWindow?
        get() = windowStart?.let { RoutineWindow(daysOf(requireNotNull(days)), LocalTime.parse(it), LocalTime.parse(requireNotNull(windowEnd))) }
}

/** What a habit's if is to be (SPEC:R221): one offered, by its id, or new words, with a routine's window when given. */
sealed interface IfChoice {
    data class Existing(val ifId: String) : IfChoice
    data class New(val connective: Connective, val premise: String, val name: String? = null, val window: RoutineWindow? = null) : IfChoice
}

/** The window group's values for [window], or none. */
internal fun windowValues(window: RoutineWindow?): Map<String, Any?> = mapOf(
    "days" to window?.let { maskOf(it.days) }, "window_start" to window?.start?.toString(), "window_end" to window?.end?.toString(),
)

/**
 * A habit's whole schedule as the question shows it (SPEC:R242): its set time and its rule, with any
 * end (UNTIL, COUNT) and kind (PLANNED, ROLLING). [rule] is null when there is none, or one this
 * version cannot read.
 */
data class ScheduleShown(val at: LocalTime?, val rule: Recurrence?)

/**
 * The person's yes to the question [StepsWouldLeave] asked (SPEC:R242). It holds only while the steps'
 * schedules and the window are still the ones shown; a sync that changed any asks again.
 */
class LeaveConsent internal constructor(internal val leaving: Map<String, Map<String, Any?>>, internal val window: RoutineWindow)

/**
 * In [StepsWouldLeave.leaving], the habit being made: it has no id until the write that makes it,
 * and a yes must still hold when that write runs again with a new one.
 */
const val NEW_HABIT = ""

/**
 * A write would leave the steps in [leaving] (a habit being made under [NEW_HABIT]) with no occurrence
 * inside their routine's [window] (SPEC:R242): they would stay its steps but never run in it. The app
 * asks, showing each one's schedule and the window, and on a yes writes again with [consent].
 */
class StepsWouldLeave internal constructor(
    val ifId: String,
    val leaving: Map<String, ScheduleShown>,
    val window: RoutineWindow,
    val consent: LeaveConsent,
) : IllegalStateException("routine $ifId would no longer hold ${leaving.keys}: ask first")

/**
 * Throws [StepsWouldLeave] unless [consent] is a yes to exactly these: the steps whose schedule in
 * [after] (each step's TIMES) [window] misses, of those in [held], the ones the routine held before
 * the write (null: every one) (SPEC:R242). A step already outside stays without a question, and so
 * does every step of a routine with no window.
 */
internal fun askBeforeLeaving(
    ifId: String, window: RoutineWindow?, held: Set<String>?, after: Map<String, Map<String, Any?>>, consent: LeaveConsent?,
) {
    window ?: return
    val leaving = after.filter { (id, t) -> (held == null || id in held) && misses(window, t) }
    if (leaving.isEmpty() || (consent != null && consent.leaving == leaving && consent.window == window)) return
    throw StepsWouldLeave(ifId, leaving.mapValues { shown(it.value) }, window, LeaveConsent(leaving, window))
}

/**
 * Before [was], an item, takes the schedule [values], asks (SPEC:R242) when it is a step whose routine's
 * window held it and would miss every occurrence of the new days and times. The routine's if must be
 * among the write's targets; an item in no routine, or one whose if this device lacks, is not asked about.
 */
internal fun askBeforeStepLeaving(store: StagedStore, was: Row, values: Map<String, Any?>, consent: LeaveConsent?) {
    val ifId = was.groups[IF]?.values?.get("if_id") as String? ?: return
    val window = store.row(ifId)?.toIfEntity()?.window ?: return
    val before = was.times()
    val after = TIMES.associateWith { if (it in values) values[it] else before[it] }
    askBeforeLeaving(ifId, window, if (misses(window, before)) emptySet() else null, mapOf(was.id to after), consent)
}

/** Whether [window] surely misses every occurrence of a schedule's [times] (TIMES). */
internal fun misses(window: RoutineWindow, times: Map<String, Any?>): Boolean = shown(times).let { window.missedBy(it.at, it.rule) }

/** A row's days and times (TIMES) as a question shows them. */
internal fun shown(times: Map<String, Any?>): ScheduleShown = ScheduleShown(
    (times["start_time"] as String?)?.let(LocalTime::parse),
    runCatching { recurrenceColumnsOf(times).recurrence() }.getOrNull(),
)

/** A step of an if: a live habit and its energy (SPEC:R222). */
data class Step(val habitId: String, val energy: Energy)

/**
 * An if with the live habits naming it, in their order: a lone habit's if with one, a routine with two
 * or more (SPEC:R221), running in its [window] when it has one, its steps at their own times.
 */
data class HabitIf(
    val id: String, val connective: Connective, val premise: String, val name: String?, val steps: List<Step>, val window: RoutineWindow? = null,
) {
    val isRoutine: Boolean get() = steps.size >= 2

    /** The steps [filter] shows (SPEC:R223): a routine stays, saying how many of its steps show ("2 of 3 steps"). */
    fun shown(filter: Energy): List<Step> = steps.filter { it.energy.shownUnder(filter) }
}

/** A habit's energy level (SPEC:R222): MID when the habit has none. */
internal fun ItemEntity.energyLevel(): Energy = energy?.let(Energy::valueOf) ?: Energy.DEFAULT

/** A routine's steps in their manual order (SPEC:R95): `sort_order`, none counting as 0, then the item. */
internal val STEP_ORDER: Comparator<ItemEntity> = compareBy({ it.sortOrder ?: 0.0 }, { it.id })

/** The schedule values that are a habit's days and times (SPEC:R224), each step's own: the set time and the rule. */
internal val TIMES: List<String> = listOf("start_time") + recurrenceValues(null).keys

/** [this] item row's days and times (SPEC:R224), the values a routine's window is checked against. */
internal fun Row.times(): Map<String, Any?> = groups.getValue(SCHEDULE).values.let { v -> TIMES.associateWith { v[it] } }

/**
 * The ifs that only [habits] name, live or in the Trash: deleting those habits forever deletes these
 * ifs with them (SPEC:R221), so the words leave every device as the habits do.
 */
internal suspend fun ItemDao.ifsLeftBy(habits: List<ItemEntity>): List<String> {
    val ids = habits.mapNotNull { it.ifId }.distinct()
    if (ids.isEmpty()) return emptyList()
    val going = habits.map { it.id }.toSet()
    val kept = naming(ids).filter { it.id !in going }.mapNotNull { it.ifId }.toSet()
    return ids.filter { it !in kept }
}

internal fun habitIfTable(dao: ItemDao) =
    EntityTable(dao::ifs, dao::allIfs, dao::putIfs, dao::deleteIfs, HabitIfEntity::toRow, Row::toIfEntity) { emptyList() }

internal fun HabitIfEntity.toRow() = Row(HABIT_IF, id, listOfNotNull(
    WHOLE to Group(Stamp(hlc, device), mapOf("connective" to connective, "premise" to premise, "name" to name)),
    windowHlc?.let { WINDOW to Group(Stamp(it, requireNotNull(windowDevice)), mapOf("days" to days, "window_start" to windowStart, "window_end" to windowEnd)) },
).toMap())

/**
 * Throws when [this] is not an if this version can read: an unknown connective, no premise, or a
 * window that is not one. An if from before windows has no window group, as a routine with none.
 */
internal fun Row.toIfEntity(): HabitIfEntity {
    val g = groups.getValue(WHOLE)
    val connective = g.values["connective"] as String
    val premise = g.values["premise"] as String
    require(Connective.entries.any { it.name == connective } && premise.isNotBlank()) { "not an if: $connective $premise" }
    val w = groups[WINDOW]
    val entity = HabitIfEntity(
        id, connective, premise, g.values["name"] as String?, g.stamp.hlc, g.stamp.device,
        (w?.values?.get("days") as Number?)?.toLong(), w?.values?.get("window_start") as String?, w?.values?.get("window_end") as String?,
        w?.stamp?.hlc, w?.stamp?.device,
    )
    entity.window
    return entity
}
