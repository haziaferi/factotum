package com.hazia.factotum.core.schedule

import com.hazia.factotum.core.habit.HabitTimes
import com.hazia.factotum.core.habit.RoutineWindow
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.RollUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** SPEC:R242: the question before a routine would lose a step, both times shown (owner, 2026-12-25). */
class LeaveWordsTest {

    private val everyDay = HabitTimes.EVERY_DAY
    private val morning = RoutineWindow(everyDay, LocalTime(7, 30), LocalTime(8, 30))
    private val dec1 = LocalDate(2026, 12, 1)
    private val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

    private fun ask(days: Set<DayOfWeek>, vararg times: LocalTime, window: RoutineWindow = morning, routine: String = "Morning routine") =
        HabitTimes(days, times.toList()).schedule().let { (at, rule) -> leaveQuestion(at, rule, routine, window, dec1) }

    private fun ask(at: LocalTime?, rule: String) = leaveQuestion(at, Recurrence.Rule(RRule.parse(rule)!!), "Morning routine", morning, dec1).times

    @Test
    fun oneTimeIsShownBesideTheRoutinesWindow_SPEC_R242() {
        val q = ask(everyDay, LocalTime(18, 0))
        assertEquals(Triple("18:00 every day", "Morning routine", "07:30 to 08:30"), Triple(q.times, q.routine, q.window))
        assertEquals("18:00 every day falls outside “Morning routine” (07:30 to 08:30), so it would not show in that routine's run.", q.sentence)
    }

    @Test
    fun severalTimesFallOutsideTogether_SPEC_R242() {
        val q = ask(weekend, LocalTime(13, 0), LocalTime(20, 0))
        assertEquals("13:00 and 20:00 every week on weekends", q.times)
        assertEquals("13:00 and 20:00 every week on weekends fall outside “Morning routine” (07:30 to 08:30), so they would not show in that routine's run.", q.sentence)
    }

    @Test
    fun aWindowPastMidnightAndItsDaysAreSaid_SPEC_R242() {
        val night = RoutineWindow(everyDay, LocalTime(22, 0), LocalTime(1, 0))
        assertEquals("18:00 every day falls outside “Night” (22:00 to 01:00 the next day), so it would not show in that routine's run.", ask(everyDay, LocalTime(18, 0), window = night, routine = "Night").sentence)
        assertEquals("22:00 to 01:00 the next day, on Fri", night.copy(days = setOf(DayOfWeek.FRIDAY)).text())
        assertEquals("all day, on weekends", RoutineWindow(weekend).text())
        // No day in common: the window's days are what the step misses.
        assertEquals("Every week on weekends falls outside “Morning routine” (07:30 to 08:30, on Mon), so it would not show in that routine's run.", ask(weekend, window = morning.copy(days = setOf(DayOfWeek.MONDAY))).sentence)
    }

    @Test
    fun theWholeScheduleIsShownItsEndAndKindIncluded_SPEC_R242() {
        assertEquals("20:00 every day until 12 Oct", ask(LocalTime(20, 0), "FREQ=DAILY;UNTIL=20261012T235959"))
        assertEquals("20:00 every day until 30 Jun 2028", ask(LocalTime(20, 0), "FREQ=DAILY;UNTIL=20280630T235959"))
        assertEquals("20:00 every 2 days, 10 times in all", ask(LocalTime(20, 0), "FREQ=DAILY;INTERVAL=2;COUNT=10"))
        assertEquals("20:00 by its own rule", ask(LocalTime(20, 0), "FREQ=DAILY;BYMONTH=6"))
        fun kind(at: LocalTime?, rule: Recurrence) = leaveQuestion(at, rule, "Morning routine", morning, dec1)
        assertEquals("09:00 every 3 days after it's done", kind(LocalTime(9, 0), Recurrence.Rolling(3, RollUnit.DAY)).times)
        val random = kind(null, Recurrence.RandomWindow(everyDay, LocalTime(13, 0), LocalTime(17, 0), count = 3))
        assertEquals("3 random times between 13:00 and 17:00 every day fall outside “Morning routine” (07:30 to 08:30), so they would not show in that routine's run.", random.sentence)
        val planned = kind(null, Recurrence.Planned(2, Recurrence.Planned.Per.WEEK, weekend))
        assertEquals("2 times a week on Sat, Sun fall outside “Morning routine” (07:30 to 08:30), so they would not show in that routine's run.", planned.sentence)
        val hours = When(true, LocalDate(2026, 12, 1), 2, WhenUnit.HOUR, days = everyDay, time = WhenTime.Span(LocalTime(13, 0), LocalTime(17, 0))).schedule()
        assertEquals("every 2 hours on any day between 13:00 and 17:00", kind(hours.at, hours.recurrence!!).times)
    }
}
