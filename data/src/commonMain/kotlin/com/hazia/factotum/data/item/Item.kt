package com.hazia.factotum.data.item

import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.schedule.Schedule
import com.hazia.factotum.core.schedule.When
import com.hazia.factotum.core.schedule.WhenLimits
import com.hazia.factotum.core.schedule.sentence
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** The kinds of item (ADR 02, 03, 06, 07). */
enum class ItemKind { TASK, EVENT, REMINDER, HABIT, ACTIVITY }

enum class TaskStatus { PENDING, DONE, SKIPPED }

/** How one occurrence of a recurring task was resolved; PENDING is not an outcome. */
enum class Outcome { DONE, SKIPPED }

/**
 * A task, an event (ADR 02) or a standalone reminder (ADR 03). A task's [start] and [at] are
 * when it is planned, and [due] is a separate deadline. With no [at] the item takes the whole day.
 * Only a task has [due], [capacityRank] and [parentId], a subtask's task; an event has no [status].
 */
data class Item(
    val id: String,
    val kind: ItemKind,
    val title: String,
    val parentId: String?,
    val start: LocalDate?,
    val at: LocalTime?,
    val endDate: LocalDate?,
    val endTime: LocalTime?,
    val due: LocalDate?,
    val deleted: Boolean,
    val status: TaskStatus?,
    val importance: Long,
    val capacityRank: Long?,
    /** How the item repeats from its start (ADR 04), or null for a one-off. */
    val recurrence: Recurrence?,
    /** A habit's tracker (ADR 06). */
    val trackerId: String? = null,
    /** A habit's pause; no end means until resumed. */
    val pauseFrom: LocalDate? = null,
    val pauseUntil: LocalDate? = null,
    /** A habit's default time block (ADR 06, amended). */
    val blockId: String? = null,
    /** How many minutes a habit takes, or a task when the person said so (SPEC:R85, R229). */
    val durationMin: Long? = null,
    /** What a person wrote about the item (SPEC:R259), on any kind. */
    val notes: String? = null,
)

/** The item's schedule as the When sentence reads it (SPEC:R249), or null when it has no start. */
fun Item.schedule(): Schedule? = start?.let { Schedule(it, at, endDate, endTime, recurrence) }

/** What a sentence on this kind of item may say: the item rules let only an event end, a reminder always has a time, and nothing is offered "after it's done" (SPEC:R87). */
val ItemKind.whenLimits: WhenLimits
    get() = WhenLimits(ends = this == ItemKind.EVENT, rolls = false, timed = this == ItemKind.REMINDER)

/**
 * The item's When sentence, or null when it has no start or the sentence cannot say its schedule (SPEC:R249). A habit
 * that rolls already, as one from Tendril may, still reads as rolling.
 */
fun Item.sentence(): When? = schedule()?.sentence()?.let { it.copy(limits = kind.whenLimits.copy(rolls = it.afterDone)) }

/** Where task [itemId] was before a move, for Undo (SPEC:R51): under [parentId], at [order] there; [day] is the day the move gave it. */
data class TaskMove(val itemId: String, val parentId: String?, val order: Double?, val day: LocalDate?)

/** Why something picked cannot go in a bundle (SPEC:R263); GONE is deleted, or not here, since it was listed. */
enum class BundleRefusal { GONE, NOT_A_TASK, DATABASE_ROW, REPEATS, HAS_SUBTASKS, NOT_OPEN }

/** What gathering tasks into a bundle did (SPEC:R263): made it, with what Undo turns back, or nothing, as [Refused.why] says of each that cannot go in. */
sealed interface Bundled {
    data class Made(val itemId: String, val moves: List<TaskMove>) : Bundled
    data class Refused(val why: Map<String, BundleRefusal>) : Bundled
}

/** A person's answer to a clash on an item's schedule (ADR 01). */
enum class Answer { KEEP_MINE, TAKE_THEIRS, KEEP_BOTH }

/** A clash waiting for a person: the item, and the group both sides changed. */
data class Question(val itemId: String, val group: String)
