package com.hazia.factotum.core.habit

import com.hazia.factotum.core.recurrence.Frequency
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.WeekdayNum
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** How an if's sentence opens (SPEC:R221): "After [waking] then [make the bed]"; a routine's days and window are a [RoutineWindow]. */
enum class Connective { IF, AFTER, BEFORE, WHEN, DURING }

/** A habit's energy level (SPEC:R222), in the order the filter counts them: LOW below MID below HIGH. */
enum class Energy {
    LOW, MID, HIGH;

    /** Whether a habit of this energy shows under [filter] (SPEC:R223): High shows all, Mid low and mid, Low low only. */
    fun shownUnder(filter: Energy): Boolean = this <= filter

    companion object {
        /** A habit made without a level, or from before levels existed (owner, 2026-12-03). */
        val DEFAULT = MID
    }
}

/**
 * The energy filter as stored (SPEC:R223): the level and the personal day it was set on. It reads
 * as High on any other day, so the filter is High when a day starts without anything written then.
 */
data class EnergyFilter(val level: Energy, val day: LocalDate?) {

    /** The level in force on the personal day [today]. */
    fun on(today: LocalDate): Energy = if (day == today) level else Energy.HIGH

    fun encode(): String = "${level.name}@${day ?: ""}"

    companion object {
        /** High, set on no day: the default, which a level set to High is stored as (SPEC:R119 clears it). */
        val NONE = EnergyFilter(Energy.HIGH, null)

        /** [level] chosen on the personal day [today]; High is the default and keeps no day. */
        fun set(level: Energy, today: LocalDate): EnergyFilter = if (level == Energy.HIGH) NONE else EnergyFilter(level, today)

        fun decode(text: String): EnergyFilter? {
            val at = text.indexOf('@').takeIf { it > 0 } ?: return null
            val level = Energy.entries.firstOrNull { it.name == text.substring(0, at) } ?: return null
            val day = text.substring(at + 1).takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() ?: return null }
            return set(level, day ?: return NONE.takeIf { level == Energy.HIGH })
        }
    }
}

/**
 * A habit's days and "at" times (SPEC:R224): every day or chosen weekdays, and no time, one or
 * several. One time is the item's set time; several are a RULE_SET of one rule per time.
 */
data class HabitTimes(val days: Set<DayOfWeek>, val times: List<LocalTime>) {
    init {
        require(days.isNotEmpty()) { "a habit repeats on one day of the week at least" }
        require(times == times.distinct().sorted()) { "times in order, each once: $times" }
        require(times.all { it.second == 0 && it.nanosecond == 0 }) { "times are whole minutes: $times" }
    }

    /** The item's set time and its recurrence, as the schedule group stores them. */
    fun schedule(): Pair<LocalTime?, Recurrence> {
        val byDay = if (days.size == 7) emptyList() else DayOfWeek.entries.filter { it in days }.map { WeekdayNum(null, it) }
        val frequency = if (byDay.isEmpty()) Frequency.DAILY else Frequency.WEEKLY
        if (times.size < 2) return times.singleOrNull() to Recurrence.Rule(RRule(frequency, byDay = byDay))
        return null to Recurrence.RuleSet(times.map { RRule(frequency, byDay = byDay, byHour = listOf(it.hour), byMinute = listOf(it.minute)) })
    }

    companion object {
        val EVERY_DAY: Set<DayOfWeek> = DayOfWeek.entries.toSet()

        /**
         * The days and times of a schedule [HabitTimes.schedule] could have written, or null for
         * one it could not (a PLANNED or ROLLING habit, a cron rule, an end): those read as none.
         */
        fun of(startTime: LocalTime?, recurrence: Recurrence?): HabitTimes? = when (recurrence) {
            is Recurrence.Rule -> daysOf(recurrence.rule)?.takeIf { recurrence.rule.byHour.isEmpty() && recurrence.rule.byMinute.isEmpty() }
                ?.let { d -> HabitTimes(d, listOfNotNull(startTime?.takeIf { it.second == 0 && it.nanosecond == 0 })) }
            is Recurrence.RuleSet -> {
                val days = recurrence.rules.map(::daysOf).distinct().singleOrNull()
                val times = recurrence.rules.map { r -> r.byHour.singleOrNull()?.let { h -> r.byMinute.singleOrNull()?.let { LocalTime(h, it) } } }
                if (startTime == null && days != null && times.none { it == null } && times == times.distinct().sortedBy { it }) {
                    HabitTimes(days, times.filterNotNull())
                } else null
            }
            else -> null
        }

        private fun daysOf(r: RRule): Set<DayOfWeek>? {
            if (r.interval != 1 || r.count != null || r.until != null || r.byMonthDay.isNotEmpty() || r.byMonth.isNotEmpty() || r.bySetPos.isNotEmpty()) return null
            return when {
                r.frequency == Frequency.DAILY && r.byDay.isEmpty() -> EVERY_DAY
                r.frequency == Frequency.WEEKLY && r.byDay.isNotEmpty() && r.byDay.all { it.ordinal == null } -> r.byDay.map { it.day }.toSet()
                else -> null
            }
        }
    }
}
