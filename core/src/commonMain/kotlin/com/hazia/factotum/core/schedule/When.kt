package com.hazia.factotum.core.schedule

import com.hazia.factotum.core.recurrence.TimeWindow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

/** What a repeat counts in; minutes and hours repeat inside a day's window. */
enum class WhenUnit(val withinDay: Boolean) { MINUTE(true), HOUR(true), DAY(false), WEEK(false), MONTH(false), YEAR(false) }

/** Which day of the month a monthly repeat falls on. */
sealed interface MonthDay {
    /** Day [day], 1 to 31 (the last day in shorter months), or -1 for the last day. */
    data class Day(val day: Int) : MonthDay

    /** The [nth] [weekday] of the month, 1 to 4, or -1 for the last. */
    data class Nth(val nth: Int, val weekday: DayOfWeek) : MonthDay
}

/** The sentence's time. */
sealed interface WhenTime {
    /** All day; after it's done, no set time. */
    data object None : WhenTime

    /** At one time, or several on a repeat. */
    data class At(val times: List<LocalTime>) : WhenTime

    /**
     * From [from] to [to]: the item's span on Once and on days or longer; the window the repeats stay inside by
     * minutes and hours, and the one a random gap's time falls in. A [to] before [from] is the next
     * day, and one equal to it an hour later ([When.normalised]).
     */
    data class Span(val from: LocalTime, val to: LocalTime) : WhenTime

    /** [count] random times a day between [from] and [to]. */
    data class Random(val count: Int, val from: LocalTime, val to: LocalTime) : WhenTime
}

enum class TimeKind { AT, SPAN, RANDOM, NONE }

val WhenTime.kind: TimeKind
    get() = when (this) {
        WhenTime.None -> TimeKind.NONE
        is WhenTime.At -> TimeKind.AT
        is WhenTime.Span -> TimeKind.SPAN
        is WhenTime.Random -> TimeKind.RANDOM
    }

/**
 * What an item's kind can hold (the item rules of ADR 02, 03 and 06): only an event has an end of its own ([ends]), only a
 * habit that rolls already keeps "after it's done" ([rolls], SPEC:R87), and a standalone reminder always has a time ([timed]).
 */
data class WhenLimits(val ends: Boolean = true, val rolls: Boolean = true, val timed: Boolean = false)

/** How a repeat ends. */
sealed interface WhenEnd {
    data object Forever : WhenEnd
    /** On [date], inclusive. */
    data class Until(val date: LocalDate) : WhenEnd
    /** After [count] occurrences in all. */
    data class Count(val count: Int) : WhenEnd
    /** For [days] days from the start, by minutes and hours (R63's until). */
    data class ForDays(val days: Int) : WhenEnd
}

enum class EndKind { FOREVER, UNTIL, COUNT, FOR_DAYS }

val WhenEnd.kind: EndKind
    get() = when (this) {
        WhenEnd.Forever -> EndKind.FOREVER
        is WhenEnd.Until -> EndKind.UNTIL
        is WhenEnd.Count -> EndKind.COUNT
        is WhenEnd.ForDays -> EndKind.FOR_DAYS
    }

/**
 * A When sentence (SPEC:R249, decision 17's grammar): Once on [start], or Every [every] [unit]s from [start], at
 * random with gaps of [random], or [afterDone]. [days] are a week's days, and those minutes and hours repeat on;
 * [monthDay] is a month's day; a year falls on [start]'s date.
 */
data class When(
    val repeats: Boolean,
    val start: LocalDate,
    val every: Int = 1,
    val unit: WhenUnit = WhenUnit.WEEK,
    val random: IntRange? = null,
    val afterDone: Boolean = false,
    val days: Set<DayOfWeek> = setOf(start.dayOfWeek),
    val monthDay: MonthDay = MonthDay.Day(start.day),
    val time: WhenTime = WhenTime.None,
    val end: WhenEnd = WhenEnd.Forever,
    /** The last day of an occurrence that spans days, all day or from a time to a time; null when it ends on its day, or the next for an overnight span. */
    val lastDay: LocalDate? = null,
    /** What the item's kind can hold. */
    val limits: WhenLimits = WhenLimits(),
) {
    /** Whether a from–to is the item's own end (on Once and a fixed repeat by days or longer), not a window. */
    private fun spanIsEnd(): Boolean = !repeats || (!unit.withinDay && random == null && !afterDone)

    /** Whether an occurrence may span days: an item that has ends, on Once and on a fixed repeat by days or longer, all day or from–to. */
    fun spansDays(): Boolean = limits.ends && spanIsEnd() && (time is WhenTime.None || time is WhenTime.Span)

    /** Whether "after it's done" is offered: only where the item rolls already (SPEC:R87). */
    fun afterDoneOffered(): Boolean = limits.rolls

    /** The units this sentence may count in: no stored form holds the others (SPEC:R249). */
    fun units(): List<WhenUnit> = when {
        afterDone -> listOf(WhenUnit.DAY, WhenUnit.WEEK, WhenUnit.MONTH)
        // Random gaps by minutes and hours need a window, so no start time: an item that needs one cannot take them.
        random != null && limits.timed -> listOf(WhenUnit.DAY, WhenUnit.WEEK, WhenUnit.MONTH)
        random != null -> WhenUnit.entries - WhenUnit.YEAR
        else -> WhenUnit.entries
    }

    /** The times this sentence may take, the impossible ones left out (decision 17), and those the item's kind cannot hold. */
    fun timeKinds(): List<TimeKind> = anyTimeKinds().filter { k ->
        val noEnd = k == TimeKind.SPAN && spanIsEnd() && !limits.ends
        // A start time is the first time of the day: a window by minutes or hours has one, a random window does not.
        val noTime = limits.timed && (k == TimeKind.NONE || k == TimeKind.RANDOM || (k == TimeKind.SPAN && !(repeats && unit.withinDay && random == null)))
        !noEnd && !noTime
    }

    private fun anyTimeKinds(): List<TimeKind> = when {
        !repeats -> listOf(TimeKind.AT, TimeKind.SPAN, TimeKind.NONE)
        unit.withinDay -> if (random != null) listOf(TimeKind.SPAN) else listOf(TimeKind.SPAN, TimeKind.NONE)
        random != null -> listOf(TimeKind.AT, TimeKind.SPAN)
        afterDone -> listOf(TimeKind.AT, TimeKind.NONE)
        else -> listOfNotNull(
            TimeKind.AT, TimeKind.SPAN,
            TimeKind.RANDOM.takeIf { every == 1 && (unit == WhenUnit.DAY || unit == WhenUnit.WEEK) },
            TimeKind.NONE,
        )
    }

    /** Whether "at" may hold several times: on a fixed repeat by days or longer. */
    fun severalTimes(): Boolean = repeats && !afterDone && random == null && !unit.withinDay

    /** The ends this sentence may take. */
    fun endKinds(): List<EndKind> = when {
        !repeats -> emptyList()
        afterDone -> listOf(EndKind.FOREVER)
        else -> listOfNotNull(
            EndKind.FOREVER, EndKind.UNTIL,
            // A RULE_SET counts each of its rules apart, so a count over several rules would not be "in all".
            EndKind.COUNT.takeIf { random != null || (!unit.withinDay && ((time as? WhenTime.At)?.times?.size ?: 1) <= 1) },
            EndKind.FOR_DAYS.takeIf { unit.withinDay },
        )
    }

    /** Whether the sentence says which days: a week's, a month's or a year's, or those minutes and hours repeat on. */
    fun saysOn(): Boolean = repeats && !afterDone && random == null &&
        unit in setOf(WhenUnit.WEEK, WhenUnit.MONTH, WhenUnit.YEAR, WhenUnit.MINUTE, WhenUnit.HOUR)

    /**
     * This sentence with every choice made possible: an option no longer offered falls back to the first that is,
     * a backwards gap is swapped, an end before the start moves to it, and an empty week takes the start's day.
     */
    fun normalised(): When {
        var w = this
        if (w.afterDone && !w.afterDoneOffered()) w = w.copy(afterDone = false)
        if (w.unit !in w.units()) w = w.copy(unit = w.units().first())
        w = w.copy(every = w.every.coerceIn(1, MAX_EVERY))
        w.random?.let { r -> w = w.copy(random = minOf(r.first, r.last).coerceAtLeast(1)..maxOf(r.first, r.last).coerceAtLeast(1)) }
        if (w.time.kind !in w.timeKinds()) {
            // A random time's window stays a window when the time can no longer be random.
            val kind = TimeKind.SPAN.takeIf { w.time is WhenTime.Random && it in w.timeKinds() } ?: w.timeKinds().first()
            w = w.copy(time = w.time.convertedTo(kind))
        }
        (w.time as? WhenTime.At)?.let { at ->
            // One time keeps the first given: a span made a time keeps its start.
            val times = at.times.distinct().ifEmpty { listOf(LocalTime(9, 0)) }
            w = w.copy(time = WhenTime.At(if (w.severalTimes()) times.sorted() else times.take(1)))
        }
        if (w.repeats && w.end.kind !in w.endKinds()) w = w.copy(end = WhenEnd.Forever)
        (w.end as? WhenEnd.Until)?.let { if (it.date < w.start) w = w.copy(end = WhenEnd.Until(w.start)) }
        (w.end as? WhenEnd.Count)?.let { w = w.copy(end = WhenEnd.Count(it.count.coerceAtLeast(1))) }
        (w.end as? WhenEnd.ForDays)?.let { w = w.copy(end = WhenEnd.ForDays(it.days.coerceAtLeast(1))) }
        if (w.days.isEmpty()) w = w.copy(days = if (w.unit.withinDay) DayOfWeek.entries.toSet() else setOf(w.start.dayOfWeek))
        // A window is a minute or more (R63); ends typed alike are an hour apart.
        (w.time as? WhenTime.Span)?.let { if (it.from == it.to) w = w.copy(time = it.copy(to = it.from.plusHours(1))) }
        (w.time as? WhenTime.Random)?.let { r ->
            val to = if (r.from == r.to) r.from.plusHours(1) else r.to
            // Each random time has a minute of its own, so a short window holds fewer (R63).
            w = w.copy(time = r.copy(to = to, count = r.count.coerceIn(1, minOf(MAX_RANDOM_TIMES, TimeWindow(r.from, to).minutes))))
        }
        w.lastDay?.let { last ->
            val overnight = (w.time as? WhenTime.Span)?.let { it.to <= it.from } == true
            val redundant = last <= w.start || (overnight && last == w.start.plus(1, DateTimeUnit.DAY))
            if (!w.spansDays() || redundant) w = w.copy(lastDay = null)
        }
        // Once keeps a repeat's other choices, so switching to Every and back loses nothing; only its time is checked.
        return w
    }

    companion object {
        /** A repeat's largest count of units, as the expander's INTERVAL (R67). */
        const val MAX_EVERY = 10_000

        /** The most random times a day the sheet offers (decision 17's chips: 1, 2, 3, 4, 6). */
        const val MAX_RANDOM_TIMES = 6
    }
}

/**
 * This time as [kind], keeping what carries over: two times chosen "at" stay the two ends of a span and back
 * (owner, 2026-10-08), and a window keeps its ends.
 */
fun WhenTime.convertedTo(kind: TimeKind): WhenTime {
    val (from, to) = when (this) {
        is WhenTime.At -> times.first() to (times.getOrNull(1) ?: times.first().plusHours(8))
        is WhenTime.Span -> from to to
        is WhenTime.Random -> from to to
        WhenTime.None -> LocalTime(9, 0) to LocalTime(17, 0)
    }
    return when (kind) {
        TimeKind.NONE -> WhenTime.None
        TimeKind.AT -> WhenTime.At(if (this is WhenTime.Span) listOf(from, to) else listOf(from))
        TimeKind.SPAN -> WhenTime.Span(from, to)
        TimeKind.RANDOM -> WhenTime.Random((this as? WhenTime.Random)?.count ?: 1, from, to)
    }
}

private fun LocalTime.plusHours(h: Int) = LocalTime.fromSecondOfDay((toSecondOfDay() + h * 3600) % 86_400)
