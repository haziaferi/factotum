package com.hazia.factotum.core.habit

import com.hazia.factotum.core.recurrence.Frequency
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime

/**
 * A routine's days and the window it runs in on each (SPEC:R221, owner 2026-12-06): a time block,
 * Morning from 07:30 to 08:30, that its steps fall in at their own times. The window runs from
 * [start] up to [end]; an [end] before [start] runs past midnight into the next day.
 */
data class RoutineWindow(val days: Set<DayOfWeek>, val start: LocalTime, val end: LocalTime) {
    init {
        require(days.isNotEmpty()) { "a routine runs on one day of the week at least" }
        require(start != end) { "a routine's window has a length" }
        require(listOf(start, end).all { it.second == 0 && it.nanosecond == 0 }) { "a window is in whole minutes: $start-$end" }
    }

    /**
     * Whether an occurrence on [day] at [at] falls in the routine: on one of its days, inside the
     * window; an untimed one ([at] null) on any of its days. Past midnight, the part after it
     * belongs to the day the window started.
     */
    fun contains(day: DayOfWeek, at: LocalTime?): Boolean = when {
        at == null -> day in days
        start < end -> day in days && at >= start && at < end
        else -> (day in days && at >= start) || (previous(day) in days && at < end)
    }

    /**
     * Whether a habit with [startTime] and [recurrence] has no occurrence the window can hold, so as
     * a step it would never run in the routine (SPEC:R242). False whenever that cannot be told from
     * the rule (a random, rolling or planned one, a weekly rule with no days): only a sure miss asks.
     */
    fun missedBy(startTime: LocalTime?, recurrence: Recurrence?): Boolean {
        val rules = when (recurrence) {
            is Recurrence.Rule -> listOf(recurrence.rule)
            is Recurrence.RuleSet -> recurrence.rules
            null -> return false
            else -> return false
        }
        return rules.all { r -> missedBy(r, startTime) ?: return false }
    }

    private fun missedBy(r: RRule, startTime: LocalTime?): Boolean? {
        val ruleDays = when {
            r.byDay.any { it.ordinal != null } || r.byMonthDay.isNotEmpty() || r.bySetPos.isNotEmpty() -> return null
            r.byDay.isNotEmpty() -> r.byDay.map { it.day }.toSet()
            r.frequency == Frequency.DAILY && r.interval == 1 -> HabitTimes.EVERY_DAY
            else -> return null
        }
        val times = when {
            r.byHour.isNotEmpty() -> r.byHour.flatMap { h -> r.byMinute.ifEmpty { listOf(0) }.map { LocalTime(h, it) } }
            r.frequency == Frequency.HOURLY || r.byMinute.isNotEmpty() -> return null
            else -> listOf(startTime)
        }
        return ruleDays.none { d -> times.any { contains(d, it) } }
    }

    private fun previous(day: DayOfWeek) = DayOfWeek.entries[(day.ordinal + 6) % 7]
}
