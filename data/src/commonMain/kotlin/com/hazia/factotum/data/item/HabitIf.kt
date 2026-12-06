package com.hazia.factotum.data.item

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hazia.factotum.core.habit.Connective
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.recurrence.Recurrence
import kotlinx.datetime.LocalTime
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.sync.StagedStore

internal const val HABIT_IF = "habit_if"

/** The item group naming a habit's if (SPEC:R221). */
internal const val IF = "if"

/** The item group holding a habit's energy (SPEC:R222). */
internal const val ENERGY = "energy"

/**
 * An if that habits share (SPEC:R221, owner 2026-10-13): "[connective] [premise]", and a [name] when
 * the person gives the routine one. One group: the words are one sentence, edited together. Habits
 * name it without a foreign key; it holds no days or times, which are each step's own.
 */
@Entity(tableName = HABIT_IF)
internal data class HabitIfEntity(
    @PrimaryKey val id: String,
    val connective: String,
    val premise: String,
    val name: String?,
    val hlc: Long,
    val device: String,
)

/** What a habit's if is to be (SPEC:R221): one offered, by its id, or new words. */
sealed interface IfChoice {
    data class Existing(val ifId: String) : IfChoice
    data class New(val connective: Connective, val premise: String, val name: String? = null) : IfChoice
}

/**
 * A habit's whole schedule as the question shows it (SPEC:R242): its set time and its rule, with any
 * end (UNTIL, COUNT) and kind (PLANNED, ROLLING), so nothing is replaced that the person did not see.
 * [rule] is null when there is none, or one this version cannot read.
 */
data class ScheduleShown(val at: LocalTime?, val rule: Recurrence?)

/**
 * The person's yes to the question [TimesWouldChange] asked (SPEC:R242). It holds only while every
 * habit's schedule and the one it takes are still the ones shown; a sync that changed either asks again.
 */
class TimesConsent internal constructor(internal val replaced: Map<String, Map<String, Any?>>, internal val taken: Map<String, Any?>)

/**
 * In [TimesWouldChange.replaced], the habit being made: it has no id until the write that makes it,
 * and a yes must still hold when that write runs again with a new one.
 */
const val NEW_HABIT = ""

/**
 * Joining a routine, or changing one, would replace the own days and times of the habits in [replaced]
 * (a habit being made under [NEW_HABIT]) with [taken] (SPEC:R242). The app asks, showing both, and on a
 * yes writes again with [consent].
 */
class TimesWouldChange internal constructor(
    val ifId: String,
    val replaced: Map<String, ScheduleShown>,
    val taken: ScheduleShown,
    val consent: TimesConsent,
) : IllegalStateException("routine $ifId would replace the days and times of ${replaced.keys}: ask first")

/** Throws [TimesWouldChange] unless [consent] is a yes to replacing exactly [replaced] with [taken] (SPEC:R242). */
internal fun askBeforeReplacing(ifId: String, replaced: Map<String, Map<String, Any?>>, taken: Map<String, Any?>, consent: TimesConsent?) {
    if (replaced.isEmpty() || (consent != null && consent.replaced == replaced && consent.taken == taken)) return
    throw TimesWouldChange(ifId, replaced.mapValues { shown(it.value) }, shown(taken), TimesConsent(replaced, taken))
}

/** A row's days and times (TIMES) as a question shows them. */
internal fun shown(times: Map<String, Any?>): ScheduleShown = ScheduleShown(
    (times["start_time"] as String?)?.let(LocalTime::parse),
    runCatching { recurrenceColumnsOf(times).recurrence() }.getOrNull(),
)

/** True when [step]'s own days and times are set and are not [times]: replacing them would lose something. */
internal fun replaces(step: Map<String, Any?>, times: Map<String, Any?>): Boolean = step.values.any { it != null } && step != times

/**
 * Before a routine's days and times change to [taken] from [was], its step, asks (SPEC:R242) about any
 * other step in [steps] whose own differ from [was]'s, as a sync can leave one: they would be lost.
 */
internal fun askForSteps(store: StagedStore, was: Row, steps: List<String>, taken: Map<String, Any?>, consent: TimesConsent?) {
    val ifId = was.groups[IF]?.values?.get("if_id") as String? ?: return
    val before = was.times()
    val wanted = TIMES.associateWith { taken[it] }
    val differing = steps.mapNotNull { id -> store.row(id)?.let { id to it.times() } }.filter { (_, t) -> t != before && replaces(t, wanted) }.toMap()
    askBeforeReplacing(ifId, differing, wanted, consent)
}

/** A step of an if: a live habit and its energy (SPEC:R222). */
data class Step(val habitId: String, val energy: Energy)

/** An if with the live habits naming it, in their order: a lone habit's if with one, a routine with two or more (SPEC:R221). */
data class HabitIf(val id: String, val connective: Connective, val premise: String, val name: String?, val steps: List<Step>) {
    val isRoutine: Boolean get() = steps.size >= 2

    /** The steps [filter] shows (SPEC:R223): a routine stays, saying how many of its steps show ("2 of 3 steps"). */
    fun shown(filter: Energy): List<Step> = steps.filter { it.energy.shownUnder(filter) }
}

/** A habit's energy level (SPEC:R222): MID when the habit has none. */
internal fun ItemEntity.energyLevel(): Energy = energy?.let(Energy::valueOf) ?: Energy.DEFAULT

/** A routine's steps in their manual order (SPEC:R95): `sort_order`, none counting as 0, then the item. */
internal val STEP_ORDER: Comparator<ItemEntity> = compareBy({ it.sortOrder ?: 0.0 }, { it.id })

/** The schedule values that are a habit's days and times (SPEC:R224), which a routine's steps share: the set time and the rule. */
internal val TIMES: List<String> = listOf("start_time") + recurrenceValues(null).keys

/** [this] item row's days and times (SPEC:R224), the values a routine's steps share. */
internal fun Row.times(): Map<String, Any?> = groups.getValue(SCHEDULE).values.let { v -> TIMES.associateWith { v[it] } }

/** The other live steps of [habit]'s routine in their order, when it is a habit naming an if (SPEC:R221). */
internal suspend fun ItemDao.stepsAlongside(habit: ItemEntity): List<String> =
    habit.ifId?.takeIf { habit.kind == ItemKind.HABIT.name }
        ?.let { id -> liveHabits().filter { it.ifId == id && it.id != habit.id }.sortedWith(STEP_ORDER).map { it.id } }.orEmpty()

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

internal fun HabitIfEntity.toRow() = Row(HABIT_IF, id, mapOf(
    WHOLE to Group(Stamp(hlc, device), mapOf("connective" to connective, "premise" to premise, "name" to name)),
))

/** Throws when [this] is not an if this version can read: an unknown connective, or no premise. */
internal fun Row.toIfEntity(): HabitIfEntity {
    val g = groups.getValue(WHOLE)
    val connective = g.values["connective"] as String
    val premise = g.values["premise"] as String
    require(Connective.entries.any { it.name == connective } && premise.isNotBlank()) { "not an if: $connective $premise" }
    return HabitIfEntity(id, connective, premise, g.values["name"] as String?, g.stamp.hlc, g.stamp.device)
}
