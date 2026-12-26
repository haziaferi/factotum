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

/** Where an edit applies, as a clash [read] on a day names it (SPEC:R73): "Tue 13 Oct at 09:00", or "From Mon 5 Oct". [timed] says whether the series has a time. */
fun OccurrenceEdit.placeText(timed: Boolean, read: LocalDate): String {
    at?.let { return moment(it.date, it.time.takeIf { timed }, read) }
    val first = day(requireNotNull(date), read)
    val on = if (days.isEmpty()) "" else " on " + days.sortedBy { it.isoDayNumber }.joinToString(", ", transform = ::weekday)
    return if (scope == EditScope.FROM) "From $first$on" else first + on
}

/** One occurrence as one side of a clash reads it (SPEC:R260): its day, its time when it is [timed], and its length where it is not the series' [usual]. */
fun Occurrence.text(timed: Boolean, usual: Long?, read: LocalDate): String =
    listOfNotNull("On " + moment(at.date, at.time.takeIf { timed }, read), durationMin?.takeIf { it != usual }?.let(::minutes)).joinToString(", ")

/** What [this] makes of a series from [date] on, as one side of a clash reads it (SPEC:R260); [at] is the series' own time, if it has one. */
fun EditChanges.patternText(date: LocalDate, at: LocalTime?, read: LocalDate): String {
    val pattern = rule?.let { Schedule(date, time ?: at, recurrence = it).sentence()?.text(read) ?: OWN_RULE }
        ?: listOfNotNull(
            weekDays?.let { d -> if (d.isEmpty()) "on no day" else "on " + d.sortedBy { it.isoDayNumber }.joinToString(", ", transform = ::weekday) },
            time?.let { "at ${hm(it)}" },
        ).joinToString(" ").ifEmpty { null }
    return listOfNotNull(pattern, durationMin?.let(::minutes)).joinToString(", ").replaceFirstChar { it.uppercase() }
}

/** A length as a clash reads it. */
fun minutes(n: Long): String = if (n == 1L) "1 minute" else "$n minutes"

/** A day with its time: "Tue 13 Oct at 09:00", or "Tue 13 Oct all day" with none; its year when it is over a year from the day [read]. */
fun moment(date: LocalDate, time: LocalTime?, read: LocalDate): String = day(date, read) + (time?.let { " at ${hm(it)}" } ?: " all day")
