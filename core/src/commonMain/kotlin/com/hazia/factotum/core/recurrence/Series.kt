package com.hazia.factotum.core.recurrence

import com.hazia.factotum.core.habit.dayOf
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus

/**
 * The occurrence a completion, a habit's Log or an edit of one occurrence names (SPEC:R50): [at] is the date-time the
 * series gave it, or an added one's own. [day] is the personal day it was the series' only occurrence of when the
 * record was made, by which the record follows it to another time; empty when it was one of several that day, or an
 * added one, which are named by their time alone. Null is a record that does not say, from before Schema 37 or from an
 * older device: it is read as the only one of its day, as most series have one, so nothing done comes open again.
 */
data class OccurrenceName(val at: LocalDateTime, val day: String? = null) {
    init {
        if (!day.isNullOrEmpty()) LocalDate.parse(day)
    }
}

/**
 * One item's series as its occurrences are worked out: its [rule] from [dtstart], with what its live [edits] make of
 * the pattern. [setTime] says whether the item has a time of its own; [dayStart] is when a personal day starts
 * (SPEC:R94) and [lastDone] what a ROLLING item rolls from, as [occurrences] takes them.
 */
class Series(
    private val itemId: String,
    private val rule: Recurrence?,
    private val dtstart: LocalDateTime,
    edits: List<OccurrenceEdit>,
    private val setTime: Boolean,
    private val dayStart: LocalTime,
    private val lastDone: LocalDate? = null,
) {
    private val ordered = edits.sortedBy { it.created }
    private val patterns = patternsOf(ordered)

    /** The latest WEEK edit that confirms each week's days, by its Monday. */
    private val weeks = ordered.filter { it.scope == EditScope.WEEK && it.changes.weekDays != null }.associateBy { requireNotNull(it.date) }
    private val added = ordered.filter { it.scope == EditScope.EXTRA }.mapNotNull { it.at }.toSet()

    /** What the rule and the patterns give in `[from, to)`, before any week is confirmed. */
    private fun generated(from: LocalDateTime, to: LocalDateTime): List<LocalDateTime> {
        val segments = listOf<Pair<LocalDate?, Recurrence?>>(null to rule) + patterns
        return segments.flatMapIndexed { i, (start, rule) ->
            val begin = start?.let { LocalDateTime(it, dtstart.time) } ?: dtstart
            val end = segments.drop(i + 1).mapNotNull { it.first }.minOrNull()?.let { LocalDateTime(it, MIDNIGHT) }
            val lo = maxOf(from, begin)
            val hi = minOf(to, end ?: to)
            if (lo >= hi) emptyList()
            else rule?.occurrences(itemId, begin, lo, hi, lastDone, dayStart.takeIf { setTime }) ?: listOf(begin).filter { it >= lo && it < hi }
        }.distinct().sorted()
    }

    /**
     * The days of every confirmed week at the series' time, from the start on and, for a planned rule, on its own
     * days: they stand in place of what the rule gave that week.
     */
    internal val confirmed: List<LocalDateTime> = weeks.values.flatMap { week ->
        requireNotNull(week.changes.weekDays)
            .map { LocalDateTime(requireNotNull(week.date).plus(it.isoDayNumber - 1, DateTimeUnit.DAY), dtstart.time) }
            .filter { at -> ruleOn(at.date).let { at >= dtstart && (it !is Recurrence.Planned || at.dayOfWeek in it.days) } }
    }

    private fun ruleOn(day: LocalDate): Recurrence? = patterns.lastOrNull { (start, _) -> start != null && start <= day }?.second ?: rule

    /** The date-times the series gives in `[from, to)`, by which its occurrences are named. */
    internal fun originals(from: LocalDateTime, to: LocalDateTime): List<LocalDateTime> =
        (generated(from, to).filter { at -> weeks.values.none { it.reaches(at) } } + confirmed.filter { it >= from && it < to }).distinct().sorted()

    /** Whether the series gives [at]. */
    internal fun gives(at: LocalDateTime): Boolean = originals(at, LocalDateTime(at.date.plus(1, DateTimeUnit.DAY), at.time)).firstOrNull() == at

    /** The personal day of the series' occurrence at [at]: a whole-day one's is its own date. */
    internal fun dayOfOriginal(at: LocalDateTime): LocalDate = if (setTime || ruleOn(at.date)?.setsTimes == true) dayOf(at, dayStart) else at.date

    /** The series' one occurrence of the personal day [day]; null when it gives none that day, or several. */
    private fun onlyOn(day: LocalDate): LocalDateTime? =
        originals(LocalDateTime(day, MIDNIGHT), LocalDateTime(day.plus(2, DateTimeUnit.DAY), MIDNIGHT)).filter { dayOfOriginal(it) == day }.singleOrNull()

    /**
     * How a record of the occurrence at [at], made now, names it (SPEC:R50). A date-time the series does not give is one
     * a screen read before its time changed, so its record does not say, and is read as its day's.
     */
    fun name(at: LocalDateTime): OccurrenceName {
        val day = dayOfOriginal(at)
        return OccurrenceName(at, when {
            rule == null || at in added -> ""
            !gives(at) -> null
            onlyOn(day) == at -> day.toString()
            else -> ""
        })
    }

    /**
     * The date-time the series now gives the occurrence [name] names (SPEC:R50): its own while the series has it or it
     * is an added one's, else that of the one occurrence of the same personal day. Its own too when there is no such
     * one, and it then names none.
     */
    fun now(name: OccurrenceName): LocalDateTime {
        if (rule == null || name.at in added || gives(name.at)) return name.at
        return dayNamed(name)?.let(::onlyOn) ?: name.at
    }

    /**
     * The personal day whose one occurrence [name] names, or null for one of several. A record that does not say, in the
     * first seconds of a date, is a whole-day one's or a planned day's ([slotTime]).
     */
    internal fun dayNamed(name: OccurrenceName): LocalDate? = when {
        name.day == null -> if (name.at.time < slotTime(MAX_PER_DAY)) name.at.date else dayOf(name.at, dayStart)
        name.day.isEmpty() -> null
        else -> LocalDate.parse(name.day)
    }

    /** The live edits in the order they apply, each on the occurrence it now names. */
    internal val followed: List<OccurrenceEdit> by lazy { follow(ordered) }

    /** [edits] of this series, each OCCURRENCE one at the date-time of the occurrence it now names (SPEC:R72), so two on one occurrence are on one place. */
    fun follow(edits: List<OccurrenceEdit>): List<OccurrenceEdit> = edits.map { e ->
        if (e.scope != EditScope.OCCURRENCE) return@map e
        val at = now(e.name)
        if (at == e.at) e else e.copy(at = at, day = dayNamed(e.name)?.toString())
    }
}

/** The occurrence this OCCURRENCE edit names. */
private val OccurrenceEdit.name get() = OccurrenceName(requireNotNull(at), day)

/**
 * The [records] of one [series], completions or Logs, by the occurrence each names (SPEC:R50): the one way every reader
 * asks which are an occurrence's. [name] reads a record's.
 */
class OccurrenceRecords<T>(private val series: Series?, records: Collection<T>, private val name: (T) -> OccurrenceName) {
    private val exact = records.groupBy { name(it).at }
    private val byDay: Map<LocalDate, List<T>> = if (series == null) emptyMap() else
        records.mapNotNull { r -> series.dayNamed(name(r))?.let { it to r } }.groupBy({ it.first }, { it.second })

    /** Every record of the occurrence at [at], where the series put it, or an added one's own date-time. */
    fun of(at: LocalDateTime): List<T> {
        val here = exact[at].orEmpty()
        if (series == null) return here
        // Most days have no record but those that name the occurrence outright, so the series is seldom worked out.
        return here + byDay[series.dayOfOriginal(at)].orEmpty().filter { name(it).at != at && series.now(name(it)) == at }
    }

    /** Whether a record names the occurrence [o]. */
    fun has(o: Occurrence): Boolean = of(o.original ?: o.at).isNotEmpty()
}
