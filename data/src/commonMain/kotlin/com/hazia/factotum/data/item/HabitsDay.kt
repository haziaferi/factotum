package com.hazia.factotum.data.item

import com.hazia.factotum.core.habit.Connective
import com.hazia.factotum.core.habit.Energy
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/** A habit's if as its line reads it: "After" and "the walk" (SPEC:R221). */
data class Cue(val connective: Connective, val premise: String)

/** A number habit's amount today, against its daily goal when it has one, in its unit: "3 glasses today". */
data class Counted(val amount: Double, val goal: Double?, val unit: String?)

/**
 * One row on Habits and in Today's Routines zone (SPEC:R251): a habit's occurrence of the day, or a number
 * habit's whole day. [occurrence] is what a Log names; a number habit's row names none, as each Log adds to
 * the day. [at] is the time column: the occurrence's time, or a number habit's next block's start. [moved] is
 * where a moved occurrence now falls, as a Log naming it there counts it too.
 */
data class HabitLine(
    val habitId: String,
    val title: String,
    val occurrence: LocalDateTime?,
    val at: LocalTime?,
    val timed: Boolean,
    val cue: Cue?,
    val counted: Counted?,
    val done: Boolean,
    val energy: Energy,
    val moved: LocalDateTime? = null,
)

/** What a section lists: a habit's row, or a routine's header with its steps under it (SPEC:R221). */
sealed interface HabitEntry {
    data class Single(val line: HabitLine) : HabitEntry

    /**
     * A routine: its name over its if, its open steps of the day, and how many steps the energy filter
     * shows of the day's [total] (SPEC:R223), so a header can say "2 of 3 steps".
     */
    data class Routine(val ifId: String, val name: String?, val cue: Cue, val steps: List<HabitLine>, val shown: Int, val total: Int) : HabitEntry
}

/** A time block's habits, by its name; [blockId] null holds those outside every block or at any time. */
data class HabitSection(val blockId: String?, val name: String?, val entries: List<HabitEntry>)

/** One day's habits under the energy filter in force (SPEC:R251), the done ones folded apart. */
data class HabitsDay(val day: LocalDate, val filter: Energy, val sections: List<HabitSection>, val done: List<HabitLine>) {
    /** Every open row in the screen's order: Today's Routines zone (SPEC:R248). */
    val open: List<HabitLine>
        get() = sections.flatMap { s ->
            s.entries.flatMap { e ->
                when (e) {
                    is HabitEntry.Single -> listOf(e.line)
                    is HabitEntry.Routine -> e.steps
                }
            }
        }
}
