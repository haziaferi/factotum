package com.hazia.factotum.core.capture

import com.hazia.factotum.core.schedule.Schedule
import com.hazia.factotum.core.schedule.When
import com.hazia.factotum.core.schedule.WhenTime
import com.hazia.factotum.core.schedule.WhenUnit
import com.hazia.factotum.core.schedule.next
import com.hazia.factotum.core.schedule.schedule
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

/** How a captured item repeats, from the markers M1 reads (SPEC:R247). */
enum class Repeat { DAILY, WEEKLY, MONTHLY, YEARLY, WEEKDAYS }

/** One understood piece of a line, highlighted on screen; "Keep as text" puts it back by its [range]. */
data class Piece(val range: IntRange, val text: String)

/**
 * A capture line as read (SPEC:R247): what M1 makes of it, the title left once the understood pieces are
 * taken out, and the [pieces] to highlight. [kind] is null for a plain line, which makes a task. [nextDate] is whether
 * [date] is the one after the line's personal day, whose last hours its [time] is in (SPEC:R94).
 */
data class Capture(
    val kind: CaptureKind?,
    val title: String,
    val date: LocalDate,
    val nextDate: Boolean,
    val time: LocalTime?,
    val label: String?,
    val repeat: Repeat?,
    val pieces: List<Piece>,
)

private val DAY_WORDS: Map<String, DayOfWeek> = DayOfWeek.entries.associateBy { it.name.lowercase() } + mapOf(
    "mon" to DayOfWeek.MONDAY, "tue" to DayOfWeek.TUESDAY, "wed" to DayOfWeek.WEDNESDAY,
    "thu" to DayOfWeek.THURSDAY, "fri" to DayOfWeek.FRIDAY,
)

private val TOKEN = Regex("""\S+""")
private val CLOCK = Regex("""^([01]?\d|2[0-3]):([0-5]\d)$""")
private val AM_PM = Regex("""^(1[0-2]|0?[1-9])(?::([0-5]\d))?(am|pm)$""", RegexOption.IGNORE_CASE)

/** The time [word] names, "21:00", "9am" or "9:30pm", or null. */
internal fun timeWord(word: String): LocalTime? {
    CLOCK.matchEntire(word)?.let { return LocalTime(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }
    val m = AM_PM.matchEntire(word) ?: return null
    val hour = m.groupValues[1].toInt() % 12 + if (m.groupValues[3].equals("pm", ignoreCase = true)) 12 else 0
    return LocalTime(hour, m.groupValues[2].ifEmpty { "0" }.toInt())
}

private val BARE_HOUR = Regex("""^(0?[7-9]|1\d|2[0-3])$""")

/** A bare hour, 7 to 23 on the 24-hour clock: a smaller number more often counts something, or means the afternoon. */
internal fun bareHour(word: String): LocalTime? = BARE_HOUR.matchEntire(word)?.let { LocalTime(it.groupValues[1].toInt(), 0) }

/** The day [word] names from [today]: today, tomorrow, or the nearest such weekday, today included. */
internal fun dayWord(word: String, today: LocalDate): LocalDate? = when (val w = word.lowercase()) {
    "today" -> today
    "tomorrow" -> today.plus(DatePeriod(days = 1))
    else -> DAY_WORDS[w]?.let { day -> today.plus(DatePeriod(days = (day.ordinal - today.dayOfWeek.ordinal + 7) % 7)) }
}

/**
 * Reads [line] typed on the personal day [today] (SPEC:R247). The kind, a `#` label, a repeat marker, and the first
 * day word and first time word are understood; the pieces at [kept] stay text, as "Keep as text" leaves them. A time
 * before [dayStart] with no day named, or a word for [today] itself, is today's, on the next date (SPEC:R94); any
 * other day named is the date it is.
 */
fun readCapture(line: String, today: LocalDate, kept: Set<IntRange> = emptySet(), dayStart: LocalTime = LocalTime(0, 0)): Capture {
    val shorthand = readShorthand(line)
    val pieces = mutableListOf<Piece>()
    fun take(range: IntRange): Boolean = (range !in kept).also { if (it) pieces += Piece(range, line.substring(range)) }

    val kind = shorthand.kind?.takeIf { take(shorthand.kindRange!!) }
    var label: String? = null
    var repeat: Repeat? = null
    for (m in shorthand.markers) {
        when {
            m.mark == '#' && label == null -> if (take(m.range)) label = m.value
            m.mark == '*' && repeat == null && m.value != "every" -> if (take(m.range)) repeat = Repeat.valueOf(m.value.uppercase())
        }
    }
    var date: LocalDate? = null
    var time: LocalTime? = null
    val markerRanges = shorthand.markers.map { it.range }
    fun isMarker(token: MatchResult) = markerRanges.any { token.range.first in it }
    val tokens = TOKEN.findAll(line).toList()
    var afterDay = false
    for ((i, token) in tokens.withIndex()) {
        val follows = afterDay
        afterDay = false
        if (token.range == shorthand.kindRange || isMarker(token)) continue
        val day = if (date == null) dayWord(token.value, today) else null
        // A bare hour counts only right after the day word, with nothing but markers after it: "fri 9" is 09:00, "tomorrow 8 eggs" stays text.
        val clock = if (day == null && time == null) timeWord(token.value) ?: token.value.takeIf { follows && tokens.drop(i + 1).all(::isMarker) }?.let(::bareHour) else null
        if (day != null && take(token.range)) {
            date = day
            afterDay = true
        }
        if (clock != null && take(token.range)) time = clock
    }
    val title = buildString {
        var at = 0
        for (p in pieces.sortedBy { it.range.first }) {
            append(line, at, p.range.first)
            at = p.range.last + 1
        }
        append(line, at, line.length)
    }.split(Regex("""\s+""")).filter { it.isNotEmpty() }.joinToString(" ")
    val named = date ?: today
    val nextDate = named == today && time != null && time < dayStart
    val on = if (nextDate) today.plus(DatePeriod(days = 1)) else named
    return Capture(kind, title, on, nextDate, time, label, repeat, pieces.sortedBy { it.range.first })
}

/**
 * What [this] line stores (SPEC:R247): its day and time, repeating as the When sentence would write it, so the 31st
 * and 29 February keep their shorter months and years (SPEC:R249), from the first date the repeat falls on (SPEC:R65).
 */
fun Capture.schedule(): Schedule {
    val at = time?.let { WhenTime.At(listOf(it)) } ?: WhenTime.None
    val line = When(repeats = repeat != null, start = date, time = at)
    return when (repeat) {
        null, Repeat.WEEKLY -> line
        Repeat.DAILY -> line.copy(unit = WhenUnit.DAY)
        Repeat.MONTHLY -> line.copy(unit = WhenUnit.MONTH)
        Repeat.YEARLY -> line.copy(unit = WhenUnit.YEAR)
        Repeat.WEEKDAYS -> {
            // Monday to Friday are personal days, so a line in the last hours of one repeats on the dates after each.
            val days = if (nextDate) WEEKDAYS.map { it.next() }.toSet() else WEEKDAYS
            line.copy(start = generateSequence(date) { it.plus(DatePeriod(days = 1)) }.first { it.dayOfWeek in days }, days = days)
        }
    }.schedule()
}

private val WEEKDAYS = DayOfWeek.entries.take(5).toSet()
