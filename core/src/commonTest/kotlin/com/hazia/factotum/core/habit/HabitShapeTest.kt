package com.hazia.factotum.core.habit

import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.RollUnit
import com.hazia.factotum.core.recurrence.format
import com.hazia.factotum.core.settings.Settings
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HabitShapeTest {

    /** SPEC:R223: High shows every habit, Mid low and mid, Low low only; a routine's count is HabitIfTest's. */
    @Test
    fun theEnergyFilterIsCumulativeFromLow() {
        val shown = Energy.entries.associateWith { filter -> Energy.entries.filter { it.shownUnder(filter) } }
        assertEquals(
            mapOf(
                Energy.HIGH to listOf(Energy.LOW, Energy.MID, Energy.HIGH),
                Energy.MID to listOf(Energy.LOW, Energy.MID),
                Energy.LOW to listOf(Energy.LOW),
            ),
            shown,
        )
    }

    /** SPEC:R222: a habit made without a level is Mid (owner, 2026-12-03). */
    @Test
    fun aHabitsDefaultEnergyIsMid() = assertEquals(Energy.MID, Energy.DEFAULT)

    /** SPEC:R223: a level holds on the personal day it was set on, and reads as High on any other day. */
    @Test
    fun theEnergyFilterIsHighOnAnyDayButTheOneItWasSetOn() {
        val today = LocalDate(2026, 12, 3)
        val low = EnergyFilter.set(Energy.LOW, today)
        assertEquals(Energy.LOW, low.on(today))
        assertEquals(Energy.HIGH, low.on(LocalDate(2026, 12, 4)))
        assertEquals(Energy.HIGH, low.on(LocalDate(2026, 12, 2)))
        assertEquals(Energy.HIGH, EnergyFilter.NONE.on(today))
        // High is the default, kept with no day, so setting it clears the setting (SPEC:R119).
        assertEquals(EnergyFilter.NONE, EnergyFilter.set(Energy.HIGH, today))
        assertEquals(EnergyFilter.NONE, Settings.HABIT_ENERGY_FILTER.default)
    }

    /** SPEC:R223: the setting's text reads back, and text no version could write reads as the default. */
    @Test
    fun theEnergyFilterReadsBackAndRefusesWhatNoVersionWrote() {
        val s = Settings.HABIT_ENERGY_FILTER
        val mid = EnergyFilter.set(Energy.MID, LocalDate(2026, 12, 3))
        assertEquals(mid, s.decode(s.encode(mid)))
        assertEquals(EnergyFilter.NONE, s.decode(s.encode(EnergyFilter.NONE)))
        for (bad in listOf("", "MID", "MID@", "LOUD@2026-12-03", "MID@2026-13-40", "@2026-12-03")) assertNull(s.decode(bad), bad)
    }

    /** SPEC:R224: every day or chosen weekdays; no time, one (the set time), or several (one rule each). */
    @Test
    fun aHabitsDaysAndTimesWriteTheScheduleAndReadBack() {
        val weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        val cases = listOf(
            HabitTimes(HabitTimes.EVERY_DAY, emptyList()) to (null to listOf("FREQ=DAILY")),
            HabitTimes(weekdays, listOf(LocalTime(8, 30))) to (LocalTime(8, 30) to listOf("FREQ=WEEKLY;BYDAY=MO,WE,FR")),
            HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(8, 0), LocalTime(20, 15))) to
                (null to listOf("FREQ=DAILY;BYHOUR=8;BYMINUTE=0", "FREQ=DAILY;BYHOUR=20;BYMINUTE=15")),
        )
        for ((times, expected) in cases) {
            val (at, recurrence) = times.schedule()
            val rules = when (recurrence) {
                is Recurrence.Rule -> listOf(recurrence.rule)
                is Recurrence.RuleSet -> recurrence.rules
                else -> error("not a habit's rule: $recurrence")
            }
            assertEquals(expected, at to rules.map { it.format() })
            assertEquals(times, HabitTimes.of(at, recurrence))
        }
    }

    /** SPEC:R224: a rule days and times cannot say reads as none, and is left as it is. */
    @Test
    fun aRuleThatIsNotDaysAndTimesReadsAsNone() {
        fun rule(text: String) = Recurrence.Rule(requireNotNull(RRule.parse(text)))
        val none = listOf(
            null to Recurrence.Rolling(2, RollUnit.DAY),
            null to rule("FREQ=DAILY;INTERVAL=2"),
            null to rule("FREQ=DAILY;COUNT=5"),
            null to rule("FREQ=MONTHLY;BYMONTHDAY=1"),
            null to rule("FREQ=MONTHLY;BYDAY=2TU"),
            null to rule("FREQ=DAILY;BYDAY=MO"),
            null to rule("FREQ=DAILY;BYHOUR=8,20;BYMINUTE=0"),
            null to Recurrence.RuleSet(listOf(requireNotNull(RRule.parse("FREQ=DAILY;BYHOUR=8;BYMINUTE=0")), requireNotNull(RRule.parse("FREQ=WEEKLY;BYDAY=MO;BYHOUR=9;BYMINUTE=0")))),
            LocalTime(7, 0) to Recurrence.RuleSet(listOf(requireNotNull(RRule.parse("FREQ=DAILY;BYHOUR=8;BYMINUTE=0")), requireNotNull(RRule.parse("FREQ=DAILY;BYHOUR=9;BYMINUTE=0")))),
            null to null,
        )
        for ((at, r) in none) assertNull(HabitTimes.of(at, r), "$at $r")
    }
}
