package com.hazia.factotum.core.schedule

import com.hazia.factotum.core.recurrence.occurrences
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** The part of the sentence a tappable word opens. */
enum class Slot { MODE, DATE, INTERVAL, ON, TIME, START, END }

/** One run of the sentence: plain text, or a tappable word when it has a [slot]. */
data class Word(val text: String, val slot: Slot? = null)

/**
 * The sentence's words (decision 17's grammar, as `when-prototype.html` and the approved `when-m3.html` read it), as
 * they are read on the day [read], from which a date over a year away shows its year (SPEC:R249). [showStart] adds
 * ", starting [date]" once the start has been moved from Once's date.
 */
fun When.words(read: LocalDate, showStart: Boolean = false): List<Word> {
    val w = normalised()
    val out = mutableListOf(Word(if (w.repeats) "Every" else "Once", Slot.MODE))
    if (!w.repeats) {
        out += Word(" on ")
        out += Word(day(w.start, read), Slot.DATE)
        out += w.timeWords(read)
        return out
    }
    out += Word(" ")
    out += Word(w.interval(), Slot.INTERVAL)
    if (w.random != null) out += Word(" at random")
    if (w.afterDone) out += Word(" after it's done")
    if (w.saysOn()) {
        out += Word(" on ")
        out += Word(w.onText(), Slot.ON)
    }
    out += w.timeWords(read)
    if (showStart) {
        out += Word(", starting ")
        out += Word(day(w.start, read), Slot.START)
    }
    out += Word(", ")
    out += Word(w.endText(read), Slot.END)
    return out
}

/** The sentence as plain text, as it is read on the day [read]. */
fun When.text(read: LocalDate, showStart: Boolean = false): String = words(read, showStart).joinToString("") { it.text }

/**
 * The readout under the sentence: the next occurrences from [now], the last one when it ends, and the notes for a
 * window its step does not fill and a month's or a year's short days. Random and after-it's-done repeats say how they
 * fall instead, as their dates are drawn or wait on a Log.
 */
fun When.readout(itemId: String, now: LocalDateTime, count: Int = 1): String {
    val w = normalised()
    val window = when (val t = w.time) {
        is WhenTime.Span -> " between ${hm(t.from)} and ${hm(t.to)}"
        is WhenTime.At -> " at " + t.times.joinToString(", ", transform = ::hm)
        else -> ""
    }
    if (w.repeats && w.afterDone) return "${w.every} ${plural(w.every, w.unit)} after each time it is marked done$window"
    if (w.repeats && w.random != null) return "Random gaps of ${w.random.first}–${w.random.last} ${w.unit.noun}s$window"
    val s = w.schedule()
    val dtstart = LocalDateTime(s.start, s.at ?: LocalTime(0, 0))
    val r = s.recurrence
    val untimed = s.at == null || w.time is WhenTime.Random
    // A whole day, or a day whose times are drawn, is still to come all of today.
    val from = if (untimed) LocalDateTime(now.date, MIDNIGHT) else now
    // Windows that widen, so every few minutes costs a day's expansion, not years'.
    val next = if (r == null) listOf(dtstart).filter { it >= from } else {
        SPANS.firstNotNullOfOrNull { days ->
            r.occurrences(itemId, dtstart, from, LocalDateTime(now.date.plus(days, DateTimeUnit.DAY), MIDNIGHT)).takeIf { it.size >= count }
        } ?: r.occurrences(itemId, dtstart, from, LocalDateTime(now.date.plus(SPANS.last(), DateTimeUnit.DAY), MIDNIGHT))
    }.take(count)
    val parts = mutableListOf("Next: " + (next.joinToString(", ") { if (untimed) day(it.date, now.date) else "${day(it.date, now.date)} ${hm(it.time)}" }.ifEmpty { "none" }))
    if (r != null) {
        val last = when (val e = w.end) {
            // A count counts the whole series, so it is expanded from the start; it stops at the count.
            is WhenEnd.Count -> r.occurrences(itemId, dtstart, dtstart, LocalDateTime(s.start.plus(COUNT_YEARS, DateTimeUnit.YEAR), MIDNIGHT)).lastOrNull()
            is WhenEnd.Until, is WhenEnd.ForDays -> {
                // The rule holds its own end; a window past midnight, whose last night is kept whole, goes on into the day after it.
                val stop = LocalDateTime((if (e is WhenEnd.Until) e.date else s.start.plus((e as WhenEnd.ForDays).days - 1, DateTimeUnit.DAY)).plus(2, DateTimeUnit.DAY), MIDNIGHT)
                SPANS.firstNotNullOfOrNull { days ->
                    val from = maxOf(dtstart, LocalDateTime(stop.date.plus(-days, DateTimeUnit.DAY), MIDNIGHT))
                    r.occurrences(itemId, dtstart, from, stop).lastOrNull()
                }
            }
            WhenEnd.Forever -> null
        }
        last?.let { parts += "last: " + day(it.date, now.date) }
    }
    if (w.repeats && w.unit.withinDay) {
        // The words keep the window's end as chosen; what is stored ends at the last time the step gives (SPEC:R249).
        val times = w.timesInWindow()
        val last = timeOf(times.last())
        if (times.size == 1) parts += "once a day" else if ((w.time as? WhenTime.Span)?.let { it.to != last } == true) parts += "each day's last at ${hm(last)}"
    }
    if (w.repeats && w.unit == WhenUnit.MONTH && (w.monthDay as? MonthDay.Day)?.day in 29..31) parts += "the last day in shorter months"
    if (w.repeats && w.unit == WhenUnit.YEAR && w.start.month == Month.FEBRUARY && w.start.day == 29) parts += "28 Feb in other years"
    return parts.joinToString(" · ")
}

private fun When.timeWords(read: LocalDate): List<Word> {
    val t = time
    val nextDay = when (t) {
        is WhenTime.Span -> if (t.to <= t.from && lastDay == null) " the next day" else ""
        is WhenTime.Random -> if (t.to <= t.from) " the next day" else ""
        else -> ""
    }
    return when (t) {
        WhenTime.None -> when {
            afterDone -> emptyList()
            lastDay != null -> listOf(Word(" "), Word("all day to ${day(lastDay, read)}", Slot.TIME))
            else -> listOf(Word(" "), Word("all day", Slot.TIME))
        }
        is WhenTime.At -> listOf(Word(AT), Word(t.times.joinToString(" and ", transform = ::hm), Slot.TIME))
        is WhenTime.Random -> listOf(
            Word(AT),
            Word((if (t.count == 1) "a random time" else "${t.count} random times") + " between ${hm(t.from)} and ${hm(t.to)}$nextDay", Slot.TIME),
        )
        is WhenTime.Span -> {
            val between = repeats && (unit.withinDay || random != null)
            val text = if (between) "between ${hm(t.from)} and ${hm(t.to)}" else "from ${hm(t.from)} to ${hm(t.to)}"
            listOf(Word(" "), Word(text + (lastDay?.let { " on ${day(it, read)}" } ?: nextDay), Slot.TIME))
        }
    }
}

private fun When.interval(): String = random?.let { "${it.first}–${it.last} ${unit.noun}s" }
    ?: if (every == 1) unit.noun else "$every ${plural(every, unit)}"

private fun When.onText(): String = when (unit) {
    WhenUnit.MONTH -> when (val d = monthDay) {
        is MonthDay.Day -> if (d.day == -1) "the last day" else "day ${d.day}"
        is MonthDay.Nth -> "the ${ordinal(d.nth)} ${weekday(d.weekday)}"
    }
    WhenUnit.YEAR -> "${start.day} ${month(start.month)}"
    else -> daysText(days)
}

/** Weekdays as the sentence reads them: "any day", "weekdays", "weekends" or "Mon, Thu". */
internal fun daysText(days: Set<DayOfWeek>): String {
    val sorted = days.sortedBy { it.isoDayNumber }
    return when {
        sorted.size == 7 -> "any day"
        sorted == WEEKDAYS -> "weekdays"
        sorted == WEEKEND -> "weekends"
        else -> sorted.joinToString(", ", transform = ::weekday)
    }
}

private fun When.endText(read: LocalDate): String = when (val e = end) {
    WhenEnd.Forever -> "forever"
    is WhenEnd.Count -> "${e.count} times in all"
    is WhenEnd.ForDays -> "for ${e.days} ${if (e.days == 1) "day" else "days"}"
    is WhenEnd.Until -> "until ${e.date.day} ${month(e.date.month)}${farYear(e.date, read)}"
}

private val WhenUnit.noun get() = name.lowercase()

private fun plural(n: Int, unit: WhenUnit) = if (n == 1) unit.noun else unit.noun + "s"

private fun ordinal(n: Int) = when (n) {
    -1 -> "last"
    1 -> "1st"
    2 -> "2nd"
    3 -> "3rd"
    else -> "${n}th"
}

/** A day as the sheet reads it: "Tue 1 Dec". */
fun day(date: LocalDate) = "${weekday(date.dayOfWeek)} ${date.day} ${month(date.month)}"

/** As [day], with its year when it is over a year from the day [read] it is read on (SPEC:R249): "Fri 30 Jun 2028". */
fun day(date: LocalDate, read: LocalDate) = day(date) + farYear(date, read)

private fun farYear(date: LocalDate, read: LocalDate) =
    if (date > read.plus(1, DateTimeUnit.YEAR) || date < read.minus(1, DateTimeUnit.YEAR)) " ${date.year}" else ""

/** A weekday as the sheet reads it: "Tue". */
fun weekday(d: DayOfWeek) = WEEKDAY_NAMES[d.isoDayNumber - 1]

private fun month(m: Month) = MONTH_NAMES[m.ordinal]

internal fun hm(t: LocalTime) = "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"

/** What joins a repeat to its set or random times. */
internal const val AT = " at "

private val WEEKDAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val WEEKDAYS = DayOfWeek.entries.take(5)
private val WEEKEND = DayOfWeek.entries.drop(5)

/** The readout's search windows, in days: a day, a month, a year and more, then the horizon. */
private val SPANS = listOf(1, 32, 400, 5 * 366, 50 * 366)

/** How far a count is expanded to find its last occurrence. */
private const val COUNT_YEARS = 200

private val MIDNIGHT = LocalTime(0, 0)
