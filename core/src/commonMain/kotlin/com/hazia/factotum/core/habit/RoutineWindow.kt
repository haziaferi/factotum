package com.hazia.factotum.core.habit

import com.hazia.factotum.core.recurrence.Frequency
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime

/**
 * A routine's days and the window it runs in on each (SPEC:R221, owner 2026-12-06): a time block,
 * Morning from 07:30 to 08:30, that its steps fall in at their own times. The window runs from
 * [start] up to [end]; an [end] before [start] runs past midnight into the next day. With neither,
 * the routine runs all day on its [days] (SPEC:R243), as a Saturday clean at any hour.
 */
data class RoutineWindow(val days: Set<DayOfWeek>, val start: LocalTime? = null, val end: LocalTime? = null) {
    init {
        require(days.isNotEmpty()) { "a routine runs on one day of the week at least" }
        require((start == null) == (end == null)) { "a window has a start and an end, or neither: $start-$end" }
        require(start == null || start != end) { "a routine's window has a length" }
        require(listOfNotNull(start, end).all { it.second == 0 && it.nanosecond == 0 }) { "a window is in whole minutes: $start-$end" }
    }

    /** Whether the routine runs all day on its days, with no times (SPEC:R243). */
    val allDay: Boolean get() = start == null

    /**
     * Whether an occurrence on [day] at [at] falls in the routine: inside the window on one of its
     * days; an untimed one ([at] null) on any of its days. Past midnight, the part after it belongs
     * to the day the window started.
     */
    fun contains(day: DayOfWeek, at: LocalTime?): Boolean =
        if (at == null) day in days else intervals().any { it.holds(minuteOf(day, at)) || it.holds(minuteOf(day, at) + WEEK) }

    /** The day a run that holds [day] at [at] belongs to: the window's start day (SPEC:R232). */
    fun runDay(day: DayOfWeek, at: LocalTime?): DayOfWeek =
        if (at == null || start == null || end == null || start < end || day in days && at >= start) day else previous(day)

    /**
     * Whether a habit with [startTime] and [recurrence] has no occurrence the window can hold, so as
     * a step it would never run in the routine (SPEC:R242). False whenever that cannot be told from
     * the rule: only a sure miss asks.
     */
    fun missedBy(startTime: LocalTime?, recurrence: Recurrence?): Boolean {
        val habit = spans(startTime, recurrence) ?: return false
        val mine = intervals()
        return habit.none { h -> mine.any { it.meets(h) } }
    }

    /** Whether this window and [other] share a minute of the week (SPEC:R243); two all-day routines do on a shared day. */
    fun overlaps(other: RoutineWindow): Boolean {
        if (allDay != other.allDay) return false
        val theirs = other.intervals()
        return intervals().any { a -> theirs.any { a.meets(it) } }
    }

    /** The window as minutes of the week from Monday 00:00, split where it wraps past Sunday. */
    private fun intervals(): List<Span> = days.flatMap { d ->
        val from = minuteOf(d, start ?: MIDNIGHT)
        val length = if (start == null || end == null) DAY else ((end.toMinutes() - start.toMinutes()) + DAY) % DAY
        span(from, length)
    }

    private class Span(val from: Int, val to: Int) {
        fun holds(minute: Int) = minute in from until to
        fun meets(o: Span) = from < o.to && o.from < to
    }

    private companion object {
        const val DAY = 1440
        const val WEEK = 7 * DAY
        val MIDNIGHT = LocalTime(0, 0)

        fun LocalTime.toMinutes() = hour * 60 + minute

        fun minuteOf(day: DayOfWeek, at: LocalTime) = day.ordinal * DAY + at.toMinutes()

        fun previous(day: DayOfWeek) = DayOfWeek.entries[(day.ordinal + 6) % 7]

        /** [length] minutes from [from], as one or two spans inside the week. */
        fun span(from: Int, length: Int): List<Span> =
            if (from + length <= WEEK) listOf(Span(from, from + length)) else listOf(Span(from, WEEK), Span(0, from + length - WEEK))

        /** A time range on [days]: a point for a time, the whole day for none, a stretch for a range. */
        fun on(days: Set<DayOfWeek>, from: LocalTime?, to: LocalTime? = null): List<Span> = days.flatMap { d ->
            when {
                from == null -> span(d.ordinal * DAY, DAY)
                to == null -> span(minuteOf(d, from), 1)
                else -> span(minuteOf(d, from), ((to.toMinutes() - from.toMinutes()) + DAY) % DAY)
            }
        }

        /**
         * Every minute of the week a habit's occurrence can fall on, or null when the rule cannot say:
         * days a rule names (or any day for a gap or a roll), at its times, inside its random window,
         * or all day when it has none. A planned habit's blocks are not read, only its days.
         */
        fun spans(startTime: LocalTime?, recurrence: Recurrence?): List<Span>? {
            val every = HabitTimes.EVERY_DAY
            return when (recurrence) {
                null -> null
                is Recurrence.Rule -> spans(recurrence.rule, startTime)
                is Recurrence.RuleSet -> recurrence.rules.map { spans(it, startTime) ?: return null }.flatten()
                is Recurrence.RandomWindow -> on(recurrence.days, recurrence.start, recurrence.end)
                is Recurrence.RandomDays -> recurrence.window?.let { on(every, it.start, it.end) } ?: on(every, startTime.takeUnless { recurrence.unit.withinDay })
                is Recurrence.Rolling -> on(every, startTime)
                is Recurrence.Planned -> on(recurrence.days, null)
            }
        }

        /**
         * A rule's minutes as its expansion gives them: a BYHOUR or BYMINUTE the rule leaves out comes
         * from the start time, midnight for an untimed habit. A rule that repeats within the day is
         * not read.
         */
        fun spans(r: RRule, startTime: LocalTime?): List<Span>? {
            val days = when {
                r.frequency <= Frequency.HOURLY -> return null
                r.byDay.any { it.ordinal != null } || r.byMonthDay.isNotEmpty() || r.bySetPos.isNotEmpty() -> return null
                r.byDay.isNotEmpty() -> r.byDay.map { it.day }.toSet()
                r.frequency == Frequency.DAILY -> HabitTimes.EVERY_DAY
                else -> return null
            }
            if (r.byHour.isEmpty() && r.byMinute.isEmpty()) return on(days, startTime)
            val hours = r.byHour.ifEmpty { listOf(startTime?.hour ?: 0) }
            val minutes = r.byMinute.ifEmpty { listOf(startTime?.minute ?: 0) }
            return hours.flatMap { h -> minutes.flatMap { m -> on(days, LocalTime(h, m)) } }
        }
    }
}

/** How a step comes up in a run (SPEC:R244): at its own time, or in its turn. */
enum class StepTiming { AT_TIME, IN_ORDER }
