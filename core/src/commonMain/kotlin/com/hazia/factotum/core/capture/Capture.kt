package com.hazia.factotum.core.capture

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
 * taken out, and the [pieces] to highlight. [kind] is null for a plain line, which makes a task.
 */
data class Capture(
    val kind: CaptureKind?,
    val title: String,
    val date: LocalDate,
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

private val BARE_HOUR = Regex("""^([01]?\d|2[0-3])$""")

/** A bare hour, 0 to 23, as on the 24-hour clock. */
internal fun bareHour(word: String): LocalTime? = BARE_HOUR.matchEntire(word)?.let { LocalTime(it.groupValues[1].toInt(), 0) }

/** The day [word] names from [today]: today, tomorrow, or the nearest such weekday, today included. */
internal fun dayWord(word: String, today: LocalDate): LocalDate? = when (val w = word.lowercase()) {
    "today" -> today
    "tomorrow" -> today.plus(DatePeriod(days = 1))
    else -> DAY_WORDS[w]?.let { day -> today.plus(DatePeriod(days = (day.ordinal - today.dayOfWeek.ordinal + 7) % 7)) }
}

/**
 * Reads [line] typed on [today] (SPEC:R247). The kind, a `#` label, a repeat marker, and the first day
 * word and first time word are understood; the pieces at [kept] stay text, as "Keep as text" leaves them.
 */
fun readCapture(line: String, today: LocalDate, kept: Set<IntRange> = emptySet()): Capture {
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
    var afterDay = false
    for (token in TOKEN.findAll(line)) {
        val follows = afterDay
        afterDay = false
        if (token.range == shorthand.kindRange || markerRanges.any { token.range.first in it }) continue
        val day = if (date == null) dayWord(token.value, today) else null
        // A bare hour counts only right after the day word: "fri 9" is 09:00, "ate 9 apples" stays text.
        val clock = if (day == null && time == null) timeWord(token.value) ?: token.value.takeIf { follows }?.let(::bareHour) else null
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
    return Capture(kind, title, date ?: today, time, label, repeat, pieces.sortedBy { it.range.first })
}
