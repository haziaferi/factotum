package com.hazia.factotum.core.schedule

import com.hazia.factotum.core.habit.RoutineWindow
import com.hazia.factotum.core.recurrence.Recurrence
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * The question before a routine would lose a step (SPEC:R242), as the owner chose it on 2026-12-25: the step's [times]
 * ("18:00 every day") beside the [routine]'s name and its [window] ("07:30 to 08:30"), and the [sentence] they make.
 */
data class LeaveQuestion(val times: String, val routine: String, val window: String, private val several: Boolean) {
    val sentence: String
        get() {
            val (falls, it) = if (several) "fall" to "they" else "falls" to "it"
            return "${times.replaceFirstChar(Char::uppercase)} $falls outside “$routine” ($window), so $it would not show in that routine's run."
        }
}

/** What the question, [read] on a day, says of a step at [at] repeating by [rule], in the routine named [routine] whose [window] misses it. */
fun leaveQuestion(at: LocalTime?, rule: Recurrence?, routine: String, window: RoutineWindow, read: LocalDate): LeaveQuestion {
    // Several set times are kept in the rules alone (SPEC:R224); a sentence opens at the first of them.
    val opens = at ?: (rule as? Recurrence.RuleSet)?.rules?.mapNotNull { r -> r.byHour.firstOrNull()?.let { LocalTime(it, r.byMinute.firstOrNull() ?: 0) } }?.minOrNull()
    val w = rule?.let { Schedule(ANY_START, opens, recurrence = it).sentence() }
    val time = w?.time
    val (times, several) = when {
        w != null -> w.timesFirst(read) to ((time as? WhenTime.At)?.times?.size ?: (time as? WhenTime.Random)?.count ?: 1).let { it > 1 }
        rule is Recurrence.Planned -> rule.text() to (rule.n > 1)
        else -> listOfNotNull(at?.let(::hm), "by its own rule").joinToString(" ") to false
    }
    return LeaveQuestion(times, routine, window.text(), several)
}

/** A routine's window in words: "07:30 to 08:30", with the days it runs on when they are not every day. */
fun RoutineWindow.text(): String {
    val from = start
    val to = end
    val hours = if (from == null || to == null) "all day" else "${hm(from)} to ${hm(to)}" + if (to < from) " the next day" else ""
    return hours + if (days.size == 7) "" else ", on ${daysText(days)}"
}

/** A planned habit's rule in words: "2 times a week on Sat, Sun". */
fun Recurrence.Planned.text(): String = "$n ${if (n == 1) "time" else "times"} a ${per.name.lowercase()} on ${days.sorted().joinToString(", ", transform = ::weekday)}"

/** A repeat's sentence with its times first, "18:00 and 20:00 every day until 12 Oct"; an end that never comes, and a day without a time, are not said. */
private fun When.timesFirst(read: LocalDate): String {
    val said = words(read)
    val every = said.dropLast(2).filter { it.slot != Slot.TIME && it.text != AT }.joinToString("") { it.text }.trim().replaceFirstChar(Char::lowercase)
    val times = said.firstOrNull { it.slot == Slot.TIME }?.text.takeIf { time != WhenTime.None }
    val repeat = if (time is WhenTime.Span) "$every $times" else listOfNotNull(times, every).joinToString(" ")
    return repeat + when (end) {
        WhenEnd.Forever -> ""
        is WhenEnd.Count -> ", " + said.last().text
        else -> " " + said.last().text
    }
}

/** A start for reading a rule in words that say no start: before any end a habit has. */
private val ANY_START = LocalDate(1970, 1, 1)
