package com.hazia.factotum.data.item

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hazia.factotum.core.habit.Connective
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.habit.RoutineWindow
import com.hazia.factotum.core.habit.StepTiming
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.schedule.LeaveQuestion
import com.hazia.factotum.core.schedule.leaveQuestion
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.sync.StagedStore
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

internal const val HABIT_IF = "habit_if"

/** The item group that named a habit's one if before version 32 (SPEC:R221): read by the upgrade and by [bridgeLegacyIfs]. */
internal const val IF = "if"

/** The item group holding a habit's energy (SPEC:R222). */
internal const val ENERGY = "energy"

/** The if group holding a routine's days and window (SPEC:R221), apart from its words. */
internal const val WINDOW = "window"

/**
 * An if that habits share (SPEC:R221, owner 2026-10-13): "[connective] [premise]", and a [name] when
 * the person gives the routine one. One group: the words are one sentence, edited together. Habits
 * are its steps through their step rows. A routine's days and window (owner 2026-12-06) are a group of
 * their own: `days` a mask (Monday bit 0), with `window_start` and `window_end`, or neither all day.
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
        get() = days?.let { RoutineWindow(daysOf(it), windowStart?.let(LocalTime::parse), windowEnd?.let(LocalTime::parse)) }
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
 * One step a write would leave (SPEC:R242): [habitId] (a habit being made under [NEW_HABIT]) in the
 * routine [ifId], whose [window] would miss every occurrence of its [schedule].
 */
data class Leaving(val ifId: String, val habitId: String, val schedule: ScheduleShown, val window: RoutineWindow) {
    /** What the question says of it as [read] on a day, [routine] being the routine's name as its screen shows it. */
    fun question(routine: String, read: LocalDate): LeaveQuestion = leaveQuestion(schedule.at, schedule.rule, routine, window, read)
}

/** A [Leaving] as the consent holds it: the step's days and times (TIMES) as they were when asked. */
internal data class Loss(val ifId: String, val habitId: String, val times: Map<String, Any?>, val window: RoutineWindow)

/**
 * The person's yes to the question [StepsWouldLeave] asked (SPEC:R242). It holds only while the steps'
 * schedules and the windows are still the ones shown; a sync that changed any asks again.
 */
class LeaveConsent internal constructor(internal val losses: Set<Loss>)

/**
 * In [Leaving.habitId], the habit being made: it has no id until the write that makes it, and a yes
 * must still hold when that write runs again with a new one.
 */
const val NEW_HABIT = ""

/** In [Leaving.ifId], the routine being made: a new routine or a copy, with no id until the write that makes it. */
const val NEW_ROUTINE = ""

/**
 * A write would leave the steps in [leaving] with no occurrence inside their routines' windows
 * (SPEC:R242): they would stay steps but never run there. The app asks, showing each one's schedule
 * and window, and on a yes writes again with [consent].
 */
class StepsWouldLeave internal constructor(val leaving: List<Leaving>, val consent: LeaveConsent) :
    IllegalStateException("${leaving.map { "${it.habitId} in ${it.ifId}" }} would no longer run in their routine: ask first")

/**
 * A window would share time with the routines [others] on a day they share (SPEC:R243): routines tell
 * the person what is ahead, so two never run at once, and [window] is refused for [ifId].
 */
class RoutinesOverlap internal constructor(val ifId: String, val window: RoutineWindow, val others: List<String>) :
    IllegalArgumentException("routine $ifId at $window would overlap $others")

/**
 * The steps of [ifId] whose days and times in [after] its [window] misses, of those in [held], the ones
 * the routine held before the write (null: every one) (SPEC:R242). A step already outside stays without
 * a question, and so does every step of a routine with no window.
 */
internal fun lossesOf(ifId: String, window: RoutineWindow?, held: Set<String>?, after: Map<String, Map<String, Any?>>): List<Loss> {
    window ?: return emptyList()
    return after.filter { (id, t) -> (held == null || id in held) && misses(window, t) }.map { (id, t) -> Loss(ifId, id, t, window) }
}

/** Throws [StepsWouldLeave] unless [losses] is none, or [consent] is a yes to exactly these (SPEC:R242). */
internal fun askBefore(losses: List<Loss>, consent: LeaveConsent?) {
    if (losses.isEmpty() || consent?.losses == losses.toSet()) return
    throw StepsWouldLeave(losses.map { Leaving(it.ifId, it.habitId, shown(it.times), it.window) }, LeaveConsent(losses.toSet()))
}

/**
 * Before [was], an item, takes the schedule [values], asks (SPEC:R242) for each of [routines], those it
 * is a step of, whose window held it and would miss every occurrence of the new days and times. Those
 * ifs must be among the write's targets; one this device lacks is not asked about.
 */
internal fun askBeforeStepLeaving(store: StagedStore, was: Row, values: Map<String, Any?>, routines: List<String>, consent: LeaveConsent?) {
    val before = was.times()
    val after = TIMES.associateWith { if (it in values) values[it] else before[it] }
    askBefore(routines.flatMap { ifId ->
        val window = store.row(ifId)?.toIfEntity()?.window
        lossesOf(ifId, window, if (window != null && misses(window, before)) emptySet() else null, mapOf(was.id to after))
    }, consent)
}

/** Whether [window] surely misses every occurrence of a schedule's [times] (TIMES). */
internal fun misses(window: RoutineWindow, times: Map<String, Any?>): Boolean = shown(times).let { window.missedBy(it.at, it.rule) }

/** Whether [window] surely misses every occurrence of [this] habit (SPEC:R246). */
internal fun ItemEntity.missedBy(window: RoutineWindow): Boolean =
    window.missedBy(startTime?.let(LocalTime::parse), runCatching { recurrence() }.getOrNull())

/** A row's days and times (TIMES) as a question shows them. */
internal fun shown(times: Map<String, Any?>): ScheduleShown = ScheduleShown(
    (times["start_time"] as String?)?.let(LocalTime::parse),
    runCatching { recurrenceColumnsOf(times).recurrence() }.getOrNull(),
)

/**
 * A step of an if: a live habit, its energy (SPEC:R222), and how it comes up in a run (SPEC:R244):
 * at its own time or in its turn, at its time by default when it has one.
 */
data class Step(val habitId: String, val energy: Energy, val timing: StepTiming = StepTiming.IN_ORDER)

/**
 * An if with the live habits that are its steps, in their order: a lone habit's if with one, a routine
 * with two or more or a window (SPEC:R221), running in its [window] when it has one, its steps at their
 * own times. One with none is kept for a habit to join or the person to delete. [outside] are the steps
 * the window misses (SPEC:R246); [today], when asked for a day, the steps with an occurrence its run that
 * day holds (SPEC:R223); [overlaps], another routine shares its time, as two devices apart can leave (SPEC:R243).
 */
data class HabitIf(
    val id: String,
    val connective: Connective,
    val premise: String,
    val name: String?,
    val steps: List<Step>,
    val window: RoutineWindow? = null,
    val outside: List<String> = emptyList(),
    val today: List<Step>? = null,
    val overlaps: List<String> = emptyList(),
) {
    val isRoutine: Boolean get() = steps.size >= 2 || window != null

    /** Every habit has left it (SPEC:R221): shown under "Empty", at the end of the list. */
    val isEmpty: Boolean get() = steps.isEmpty()

    /** The steps [filter] shows (SPEC:R223), of today's when asked for a day: a routine stays, saying how many show ("2 of 3 steps"). */
    fun shown(filter: Energy): List<Step> = (today ?: steps).filter { it.energy.shownUnder(filter) }
}

/** A habit's energy level (SPEC:R222): MID when the habit has none. */
internal fun ItemEntity.energyLevel(): Energy = energy?.let(Energy::valueOf) ?: Energy.DEFAULT

/** A routine's steps in their manual order (SPEC:R95): the step's order, then the habit. */
internal val STEP_ORDER: Comparator<RoutineStepEntity> = compareBy({ it.sortOrder }, { it.habitId })

/** The schedule values that are a habit's days and times (SPEC:R224), each step's own: the set time and the rule. */
internal val TIMES: List<String> = listOf("start_time") + recurrenceValues(null).keys

/** [this] item row's days and times (SPEC:R224), the values a routine's window is checked against. */
internal fun Row.times(): Map<String, Any?> = groups.getValue(SCHEDULE).values.let { v -> TIMES.associateWith { v[it] } }

/** The routines [habitId] is a step of (SPEC:R221), read in the write's transaction. */
internal suspend fun ItemDao.routinesOf(habitId: String): List<String> = stepsOf(listOf(habitId)).filter { it.isMember }.map { it.ifId }

/**
 * What deleting [habits] forever deletes with them (SPEC:R221): every step row of theirs, and the ifs
 * no other habit, live or in the Trash, is a step of, with those ifs' step rows; so the words leave
 * every device as the habits do. An if they had left stays.
 */
internal suspend fun ItemDao.goingWith(habits: List<String>): Map<String, List<String>> {
    val going = habits.toSet()
    val mine = habits.chunked(StagedStore.CHUNK).flatMap { stepsOf(it) }
    val named = mine.filter { it.isMember }.map { it.ifId }.distinct()
    val all = named.chunked(StagedStore.CHUNK).flatMap { stepsIn(it) }
    val kept = all.filter { it.isMember && it.habitId !in going }.map { it.ifId }.toSet()
    val ifs = named.filter { it !in kept }
    return mapOf(HABIT_IF to ifs, ROUTINE_STEP to (mine.map { it.id } + all.filter { it.ifId in ifs }.map { it.id }).distinct())
}

/**
 * Refuses [window] for [ifId] when it shares time with another routine's (SPEC:R243): one that a live
 * habit is a step of, on a day both run. An all-day routine shares time only with another all-day one.
 */
internal suspend fun ItemDao.refuseOverlap(ifId: String, window: RoutineWindow?) {
    window ?: return
    val others = overlapping(ifId, window)
    if (others.isNotEmpty()) throw RoutinesOverlap(ifId, window, others)
}

/** The routines, other than [ifId], that a live habit is a step of and whose window shares time with [window]. */
internal suspend fun ItemDao.overlapping(ifId: String, window: RoutineWindow): List<String> {
    val live = liveHabits().map { it.id }.toSet()
    val routines = memberSteps().filter { it.habitId in live && it.ifId != ifId }.map { it.ifId }.distinct()
    return routines.chunked(StagedStore.CHUNK).flatMap { ifs(it) }.filter { it.window?.overlaps(window) == true }.map { it.id }.sorted()
}

/**
 * The step rows that peer [rows] may move (SPEC:R221): a version before 32 names a habit's one routine
 * in the item's `if` group, so each such row's habit's step rows, and the one its if names, are loaded.
 */
internal suspend fun ItemDao.legacyStepTargets(rows: List<Row>): List<String> {
    val legacy = rows.filter { it.table == ITEM && IF in it.groups }
    if (legacy.isEmpty()) return emptyList()
    val named = legacy.mapNotNull { r -> (r.groups.getValue(IF).values["if_id"] as String?)?.let { stepId(it, r.id) } }
    return (legacy.map { it.id }.chunked(StagedStore.CHUNK).flatMap { stepsOf(it) }.map { it.id } + named).distinct()
}

/**
 * A habit's `if` group written by a version before 32, where it won the merge, as the step rows it
 * means (SPEC:R221): the habit a step of the routine it names and of no other, under the group's
 * stamp, so every device makes the same rows from the same line, and a step written later stands.
 * A step purged after the group stays purged (SPEC:R27). [steps] are the rows [legacyStepTargets] loaded.
 * A step row arriving in [rows], beside the group or in a later read, meets the group its habit holds.
 */
internal fun bridgeLegacyIfs(store: StagedStore, rows: List<Row>, steps: List<String>) {
    val byHabit = steps.mapNotNull { store.row(it)?.toStepEntity() }.groupBy({ it.habitId }, { it.id })
    for (r in rows) {
        val g = r.groups[IF]?.takeIf { r.table == ITEM } ?: continue
        val held = store.row(r.id) ?: continue
        if (held.groups[IF]?.stamp != g.stamp) continue
        val named = g.values["if_id"] as String?
        val mine = byHabit[r.id].orEmpty().mapNotNull { store.row(it) }.map { it to it.toStepEntity() }
        for ((row, step) in mine) {
            val member = step.ifId == named
            if (Stamp(step.memberHlc, step.memberDevice) < g.stamp) store.put(row.set(MEMBER, g.stamp, mapOf("member" to if (member) 1L else 0L)))
        }
        if (named != null && mine.none { it.second.ifId == named }) {
            val id = stepId(named, r.id)
            val purged = store.purge(id)
            if (purged != null && purged >= g.stamp) continue
            if (purged != null) store.removePurge(id)
            val order = (held.groups[DETAILS]?.values?.get("sort_order") as Number?)?.toDouble() ?: 0.0
            store.put(stepRow(named, r.id, order, g.stamp))
        }
    }
    // Every device ends with the same rows whichever it read first.
    for (id in rows.filter { it.table == ROUTINE_STEP }.map { it.id }) {
        val row = store.row(id) ?: continue
        val step = row.toStepEntity()
        val held = store.row(step.habitId)?.groups?.get(IF) ?: continue
        if (Stamp(step.memberHlc, step.memberDevice) < held.stamp) {
            store.put(row.set(MEMBER, held.stamp, mapOf("member" to if (step.ifId == held.values["if_id"]) 1L else 0L)))
        }
    }
}

/** The habits of the step rows in [rows], loaded so an `if` group held on one can meet its steps (SPEC:R221). */
internal fun arrivingStepHabits(rows: List<Row>): List<String> =
    rows.filter { it.table == ROUTINE_STEP }.mapNotNull { it.groups[WHOLE]?.values?.get("habit_id") as String? }.distinct()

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
