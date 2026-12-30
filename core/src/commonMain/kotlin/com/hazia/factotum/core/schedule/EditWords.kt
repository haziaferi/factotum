package com.hazia.factotum.core.schedule

import com.hazia.factotum.core.recurrence.EditChanges
import com.hazia.factotum.core.recurrence.EditScope
import com.hazia.factotum.core.recurrence.Occurrence
import com.hazia.factotum.core.recurrence.OccurrenceEdit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber

/** A schedule the When sentence cannot say (SPEC:R249). */
const val OWN_RULE = "Repeats by its own rule"

/** Where an edit applies, as a clash names it (SPEC:R73): "Tue 13 Oct at 09:00", or "From Mon 5 Oct". [timed] says whether the series has a time. */
fun OccurrenceEdit.placeText(timed: Boolean): String {
    at?.let { return moment(it.date, it.time.takeIf { timed }) }
    val first = day(requireNotNull(date))
    val on = if (days.isEmpty()) "" else " on " + days.sortedBy { it.isoDayNumber }.joinToString(", ", transform = ::weekday)
    return if (scope == EditScope.FROM) "From $first$on" else first + on
}

/** One occurrence as one side of a clash reads it (SPEC:R260): its day, its time when it is [timed], and its length where it is not the series' [usual]. */
fun Occurrence.text(timed: Boolean, usual: Long?): String =
    listOfNotNull("On " + moment(at.date, at.time.takeIf { timed }), durationMin?.takeIf { it != usual }?.let(::minutes)).joinToString(", ")

/** What [this] makes of a series from [date] on, as one side of a clash reads it (SPEC:R260); [at] is the series' own time, if it has one. */
fun EditChanges.patternText(date: LocalDate, at: LocalTime?): String {
    val pattern = rule?.let { Schedule(date, time ?: at, recurrence = it).sentence()?.text() ?: OWN_RULE }
        ?: listOfNotNull(
            weekDays?.let { d -> if (d.isEmpty()) "on no day" else "on " + d.sortedBy { it.isoDayNumber }.joinToString(", ", transform = ::weekday) },
            time?.let { "at ${hm(it)}" },
        ).joinToString(" ").ifEmpty { null }
    return listOfNotNull(pattern, durationMin?.let(::minutes)).joinToString(", ").replaceFirstChar { it.uppercase() }
}

/** A length as a clash reads it. */
fun minutes(n: Long): String = if (n == 1L) "1 minute" else "$n minutes"

/** A day with its time: "Tue 13 Oct at 09:00", or "Tue 13 Oct all day" with none. */
fun moment(date: LocalDate, time: LocalTime?): String = day(date) + (time?.let { " at ${hm(it)}" } ?: " all day")
