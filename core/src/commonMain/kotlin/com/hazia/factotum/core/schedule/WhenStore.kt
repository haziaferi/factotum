package com.hazia.factotum.core.schedule

import com.hazia.factotum.core.recurrence.Frequency
import com.hazia.factotum.core.recurrence.GapUnit
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.RollUnit
import com.hazia.factotum.core.recurrence.TimeWindow
import com.hazia.factotum.core.recurrence.WeekdayNum
import com.hazia.factotum.core.recurrence.untilForDays
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.plus

/** An item's schedule as stored: its start, the end of its first occurrence, and how it repeats (R62). */
data class Schedule(
    val start: LocalDate,
    val at: LocalTime? = null,
    val endDate: LocalDate? = null,
    val endTime: LocalTime? = null,
    val recurrence: Recurrence? = null,
)

/** The stored form of this sentence (SPEC:R249). */
fun When.schedule(): Schedule {
    val w = normalised()
    if (!w.repeats) return w.once()
    val until = when (val e = w.end) {
        is WhenEnd.Until -> endOfDay(e.date)
        is WhenEnd.ForDays -> untilForDays(w.start, e.days)
        else -> null
    }
    val count = (w.end as? WhenEnd.Count)?.count
    val time = w.time
    w.random?.let { gaps ->
        val window = (time as? WhenTime.Span)?.let { TimeWindow(it.from, it.to) }
        val r = Recurrence.RandomDays(gaps.first, gaps.last, GapUnit.valueOf(w.unit.name), window, until?.wholeNight(window), count)
        return Schedule(w.start, (time as? WhenTime.At)?.times?.first(), recurrence = r)
    }
    if (w.afterDone) {
        return Schedule(w.start, (time as? WhenTime.At)?.times?.first(), recurrence = Recurrence.Rolling(w.every, RollUnit.valueOf(w.unit.name)))
    }
    if (time is WhenTime.Random) {
        val days = if (w.unit == WhenUnit.DAY) DayOfWeek.entries.toSet() else w.days
        return Schedule(w.start, recurrence = Recurrence.RandomWindow(days, time.from, time.to, time.count, until?.wholeNight(TimeWindow(time.from, time.to)), count))
    }
    if (w.unit.withinDay) return w.withinDay(until)
    val base = w.baseRule(until, count)
    return when (time) {
        is WhenTime.At -> if (time.times.size == 1) {
            Schedule(w.start, time.times.single(), recurrence = Recurrence.Rule(base))
        } else {
            Schedule(w.start, time.times.first(), recurrence = Recurrence.RuleSet(time.times.map { base.copy(byHour = listOf(it.hour), byMinute = listOf(it.minute)) }))
        }
        else -> w.once().copy(recurrence = Recurrence.Rule(base))
    }
}

/**
 * The sentence [this] schedule says, or null when the grammar cannot say it: a candidate is read, then written
 * again, and kept only if that gives this very schedule, so nothing read is ever changed unasked (SPEC:R249).
 */
fun Schedule.sentence(): When? = candidate()?.takeIf { same(it.schedule(), this) }

/** The first occurrence alone: its start, and its end when it has one. */
private fun When.once(): Schedule = when (val t = time) {
    is WhenTime.At -> Schedule(start, t.times.first())
    is WhenTime.Span -> Schedule(start, t.from, lastDay ?: start.nextIf(t.to <= t.from), t.to)
    else -> Schedule(start, endDate = lastDay)
}

/** The rule a fixed repeat by days or longer takes, before its times. */
private fun When.baseRule(until: LocalDateTime?, count: Int?): RRule = when (unit) {
    WhenUnit.DAY -> RRule(Frequency.DAILY, every, count, until)
    // The start's own day needs no BYDAY: a plain weekly rule falls on it, as `*weekly` writes it.
    WhenUnit.WEEK -> RRule(Frequency.WEEKLY, every, count, until, byDay = if (days == setOf(start.dayOfWeek)) emptyList() else weekdays(days))
    WhenUnit.MONTH -> when (val d = monthDay) {
        is MonthDay.Day -> when {
            d.day == start.day && d.day <= 28 -> RRule(Frequency.MONTHLY, every, count, until)
            d.day in 29..31 -> RRule(Frequency.MONTHLY, every, count, until, byMonthDay = (28..d.day).toList(), bySetPos = listOf(-1))
            else -> RRule(Frequency.MONTHLY, every, count, until, byMonthDay = listOf(d.day))
        }
        is MonthDay.Nth -> RRule(Frequency.MONTHLY, every, count, until, byDay = listOf(WeekdayNum(d.nth, d.weekday)))
    }
    WhenUnit.YEAR -> if (start.month == Month.FEBRUARY && start.day == 29) {
        RRule(Frequency.YEARLY, every, count, until, byMonthDay = listOf(28, 29), byMonth = listOf(2), bySetPos = listOf(-1))
    } else {
        RRule(Frequency.YEARLY, every, count, until)
    }
    else -> error("$unit repeats within a day")
}

/**
 * The times of a repeat by minutes or hours, from its window's start up to its end, or all day: in minutes from the
 * midnight before the window opens, so those past the next midnight count from [MINUTES_PER_DAY] on.
 */
internal fun When.timesInWindow(): List<Int> {
    val (from, to) = (time as? WhenTime.Span)?.let { it.from.minuteOfDay to it.to.minuteOfDay } ?: (0 to MINUTES_PER_DAY - 1)
    val last = if (to <= from) to + MINUTES_PER_DAY else to
    val step = every * if (unit == WhenUnit.HOUR) 60 else 1
    return (from..last step step).toList()
}

/**
 * Every [every] minutes or hours inside its window: its times as daily rules, one per minute past the hour, so each
 * day restarts at the window's start. On named days the times past midnight take rules of their own, on the day
 * after each one named.
 */
private fun When.withinDay(until: LocalDateTime?): Schedule {
    val times = timesInWindow()
    val rules = times.groupBy { it % 60 to (days.size < 7 && it >= MINUTES_PER_DAY) }
    // Rules of one hour each are how set times are kept too (R65): all seven days named tell a window from them.
    val named = days.size < 7 || rules.size > 1 && rules.values.all { it.size == 1 }
    val ends = if (times.last() < MINUTES_PER_DAY) until else until?.wholeNight(TimeWindow(timeOf(times.first()), timeOf(times.last())))
    val daily = rules.map { (rule, at) ->
        val (minute, nextDay) = rule
        val on = if (nextDay) days.map { it.next() }.toSet() else days
        RRule(
            Frequency.DAILY, until = ends, byDay = if (named) weekdays(on) else emptyList(),
            byHour = at.map { it % MINUTES_PER_DAY / 60 }.sorted(), byMinute = listOf(minute),
        )
    }.sortedBy { it.byHour.first() * 60 + it.byMinute.first() }
    return Schedule(start, timeOf(times.first()), recurrence = daily.singleOrNull()?.let(Recurrence::Rule) ?: Recurrence.RuleSet(daily))
}

/** A sentence that may say [this] schedule, checked by [sentence] before it is believed. */
private fun Schedule.candidate(): When? {
    val r = recurrence ?: return When(repeats = false, start = start, time = ownTime(), lastDay = endDate)
    val atTime = at?.let { WhenTime.At(listOf(it)) } ?: WhenTime.None
    return when (r) {
        is Recurrence.Rolling -> When(true, start, r.every, WhenUnit.valueOf(r.unit.name), afterDone = true, time = atTime)
        is Recurrence.RandomDays -> When(
            true, start, r.minDays, WhenUnit.valueOf(r.unit.name), random = r.minDays..r.maxDays,
            time = r.window?.let { WhenTime.Span(it.start, it.end) } ?: atTime, end = endOf(r.until, r.total, r.window),
        )
        is Recurrence.RandomWindow -> When(
            true, start, unit = if (r.days.size == 7) WhenUnit.DAY else WhenUnit.WEEK, days = r.days,
            time = WhenTime.Random(r.count, r.start, r.end), end = endOf(r.until, r.total, TimeWindow(r.start, r.end)),
        )
        is Recurrence.Planned -> null
        is Recurrence.Rule -> fromRules(listOf(r.rule))
        is Recurrence.RuleSet -> fromRules(r.rules)
    }
}

private fun Schedule.fromRules(rules: List<RRule>): When? {
    val first = rules.first()
    val end = endOf(first.until, first.count)
    val daily = rules.all { it.frequency == Frequency.DAILY && it.interval == 1 && it.byMinute.size == 1 && it.byHour.isNotEmpty() }
    val bare = rules.map { it.copy(byHour = emptyList(), byMinute = emptyList()) }.distinct()
    // Several set times: one rule each, alike but for one hour and one minute (R65). Daily rules that name days are a window's.
    val setTimes = rules.size > 1 && bare.size == 1 && rules.all { it.byHour.size == 1 && it.byMinute.size == 1 }
    if (daily && !(setTimes && first.byDay.isEmpty())) return withinDayOf(rules)
    if (setTimes) return fromRule(bare.single(), WhenTime.At(rules.map { LocalTime(it.byHour.single(), it.byMinute.single()) }.sorted()), end)
    if (rules.size > 1) return null
    return fromRule(first, ownTime(), end)?.copy(lastDay = endDate)
}

/** The time the item's own start and end say. */
private fun Schedule.ownTime(): WhenTime = when {
    at == null -> WhenTime.None
    endTime != null -> WhenTime.Span(at, endTime)
    else -> WhenTime.At(listOf(at))
}

/**
 * Minutes or hours in a window: the times the daily rules give, from the item's own time, the first of them, to the
 * last, on the days and until the end of the rule that holds the first. A time before it is past midnight. One time
 * alone, as a step longer than its window leaves, is a set time every day or on the days named.
 */
private fun Schedule.withinDayOf(rules: List<RRule>): When? {
    val opens = at ?: return null
    val opening = rules.firstOrNull { opens.hour in it.byHour && opens.minute in it.byMinute } ?: return null
    val times = rules.flatMap { r -> r.byHour.map { it * 60 + r.byMinute.single() } }
        .map { if (it < opens.minuteOfDay) it + MINUTES_PER_DAY else it }.distinct().sorted()
    if (times.size == 1) return fromRule(opening.atItsStart(opens), WhenTime.At(listOf(opens)), endOf(opening.until, opening.count))
    val step = times[1] - times[0]
    val (unit, every) = if (step % 60 == 0) WhenUnit.HOUR to step / 60 else WhenUnit.MINUTE to step
    val closes = timeOf(times.last())
    val allDay = times.first() == 0 && times.last() + step >= MINUTES_PER_DAY
    val days = opening.byDay.map { it.day }.toSet().ifEmpty { DayOfWeek.entries.toSet() }
    return When(
        true, start, every, unit, days = days, time = if (allDay) WhenTime.None else WhenTime.Span(opens, closes),
        end = endOf(opening.until, null, TimeWindow(opens, closes)),
    )
}

private fun Schedule.fromRule(rule: RRule, time: WhenTime, end: WhenEnd): When? {
    val unit = when (rule.frequency) {
        Frequency.DAILY -> WhenUnit.DAY
        Frequency.WEEKLY -> WhenUnit.WEEK
        Frequency.MONTHLY -> WhenUnit.MONTH
        Frequency.YEARLY -> WhenUnit.YEAR
        else -> return null
    }
    val days = rule.byDay.filter { it.ordinal == null }.map { it.day }.toSet().ifEmpty { setOf(start.dayOfWeek) }
    val monthDay = when {
        rule.byDay.singleOrNull()?.ordinal != null -> rule.byDay.single().let { MonthDay.Nth(it.ordinal!!, it.day) }
        rule.bySetPos == listOf(-1) -> MonthDay.Day(rule.byMonthDay.maxOrNull() ?: return null)
        rule.byMonthDay.size == 1 -> MonthDay.Day(rule.byMonthDay.single())
        else -> MonthDay.Day(start.day)
    }
    return When(true, start, rule.interval, unit, days = days, monthDay = monthDay, time = time, end = end)
}

/** The end a stored one says: [window] is the one the times fall in, whose last night runs into the day after ([wholeNight]). */
private fun endOf(until: LocalDateTime?, count: Int?, window: TimeWindow? = null): WhenEnd = when {
    until != null && window?.pastMidnight == true && until.time == window.end -> WhenEnd.Until(until.date.plus(-1, DateTimeUnit.DAY))
    until != null -> WhenEnd.Until(until.date)
    count != null -> WhenEnd.Count(count)
    else -> WhenEnd.Forever
}

/** This end so that the last night of a [window] past midnight runs to its own end, on the day after, not to midnight. */
private fun LocalDateTime.wholeNight(window: TimeWindow?): LocalDateTime =
    if (window?.pastMidnight == true) LocalDateTime(date.plus(1, DateTimeUnit.DAY), window.end) else this

private val TimeWindow.pastMidnight: Boolean get() = end <= start

/**
 * Whether [a] and [b] are one schedule: a rule set's rules in any order; a weekly `BYDAY` or monthly `BYMONTHDAY`
 * naming only the start's own day read as the plain rule, which falls on that day anyway; and a daily rule's one time
 * left to the start when it is the start's own.
 */
private fun same(a: Schedule, b: Schedule): Boolean {
    if (a.copy(recurrence = null) != b.copy(recurrence = null)) return false
    return a.canonical() == b.canonical()
}

private fun Schedule.canonical(): Any? = when (val r = recurrence) {
    is Recurrence.Rule -> r.rule.atItsStart(at).canonical(start)
    is Recurrence.RuleSet -> r.rules.map { it.canonical(start) }.toSet()
    else -> r
}

/** A daily rule whose one time is the start's own, [at], as the plain rule every day, or every week on the days it names. */
private fun RRule.atItsStart(at: LocalTime?): RRule =
    if (frequency != Frequency.DAILY || interval != 1 || byHour != listOf(at?.hour) || byMinute != listOf(at?.minute)) this
    else copy(frequency = if (byDay.isEmpty()) Frequency.DAILY else Frequency.WEEKLY, byHour = emptyList(), byMinute = emptyList())

private fun RRule.canonical(start: LocalDate): RRule = when {
    frequency == Frequency.WEEKLY && byDay == listOf(WeekdayNum(null, start.dayOfWeek)) -> copy(byDay = emptyList())
    frequency == Frequency.MONTHLY && byMonthDay == listOf(start.day) && byDay.isEmpty() && bySetPos.isEmpty() -> copy(byMonthDay = emptyList())
    else -> this
}

internal fun DayOfWeek.next() = DayOfWeek.entries[isoDayNumber % 7]

private fun weekdays(days: Set<DayOfWeek>) = days.sortedBy { it.isoDayNumber }.map { WeekdayNum(null, it) }

private fun endOfDay(date: LocalDate) = LocalDateTime(date, LocalTime(23, 59, 59))

private fun LocalDate.nextIf(overnight: Boolean): LocalDate? = if (overnight) plus(1, DateTimeUnit.DAY) else null

private val LocalTime.minuteOfDay: Int get() = hour * 60 + minute

internal fun timeOf(minute: Int) = LocalTime((minute % MINUTES_PER_DAY) / 60, minute % 60)

private const val MINUTES_PER_DAY = 24 * 60
