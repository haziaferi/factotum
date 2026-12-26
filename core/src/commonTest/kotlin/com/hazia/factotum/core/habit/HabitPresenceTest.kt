package com.hazia.factotum.core.habit

import com.hazia.factotum.core.recurrence.EditChanges
import com.hazia.factotum.core.recurrence.EditScope
import com.hazia.factotum.core.recurrence.OccurrenceEdit
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.RollUnit
import com.hazia.factotum.core.recurrence.occurrences
import com.hazia.factotum.core.recurrence.occurrencesWithEdits
import com.hazia.factotum.core.sync.Stamp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** ADR 06 with the owner's 2026-10-02 answers: what a habit's Logs say, and rolling habits. */
class HabitPresenceTest {

    private val today = LocalDate(2026, 10, 14)

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime(2026, 10, day, hour, minute)

    @Test
    fun chronicleTrackerPresence_threeMorningsOfYesAreThreePresences() {
        val logs = listOf(Log(at(5, 7), yes = true), Log(at(6, 8), yes = true), Log(at(7, 7, 30), yes = true))

        val p = presenceOf(logs, today)

        assertEquals(3, p.daysThisMonth)
        assertEquals(LocalDate(2026, 10, 7), p.lastDate)
        assertEquals(TimeOfDay.MORNING, p.usualTime)
    }

    /** The days this month, the last date and the usual time are the "yes" Logs' alone. */
    @Test
    fun aYesCountsAndANoCountsForNothing_SPEC_R82() {
        val yes = listOf(Log(at(5, 7), yes = true), Log(at(6, 8), yes = true), Log(at(7, 7, 30), yes = true))
        val no = (8..12).map { Log(at(it, 19), yes = false) }

        assertEquals(HabitPresence(3, LocalDate(2026, 10, 7), TimeOfDay.MORNING), presenceOf(yes + no, today))
        assertEquals(HabitPresence(0, null, null), presenceOf(no, today))
    }

    /** An older version's number or rating habit is still read: a Log of it says it happened, whatever its value. */
    @Test
    fun aLogOfAHabitMadeBeforeYesOrNoOnlyIsAPresence_SPEC_R82() {
        val logs = listOf(Log(at(2, 9), rating = 1), Log(at(3, 9), number = 0.0), Log(at(4, 9), number = 2.0))

        assertEquals(3, presenceOf(logs, today).daysThisMonth)
    }

    @Test
    fun usualTimeNeedsThreeAndMoreThanHalfInOnePart() {
        assertNull(presenceOf(listOf(Log(at(1, 7), yes = true), Log(at(2, 7), yes = true)), today).usualTime)
        assertNull(presenceOf(listOf(Log(at(1, 7), yes = true), Log(at(2, 13), yes = true), Log(at(3, 19), yes = true), Log(at(4, 7), yes = true)), today).usualTime)
    }

    @Test
    fun aLogAfterMidnightCountsForYesterdayWhenTheDayStartsLater() {
        val late = Log(at(14, 1, 30), yes = true)

        assertEquals(LocalDate(2026, 10, 14), presenceOf(listOf(late), today).lastDate)
        assertEquals(LocalDate(2026, 10, 13), presenceOf(listOf(late), today, dayStart = LocalTime(4, 0)).lastDate)
    }

    @Test
    fun aRollingHabitIsDueAPeriodAfterItsLastLog() {
        val water = Recurrence.Rolling(2, RollUnit.DAY)
        val start = at(5, 8)

        // Never logged: due from the start, and every day until a Log.
        assertEquals(listOf(at(5, 8), at(6, 8), at(7, 8)), water.occurrences("w", start, at(5, 0), at(8, 0)))
        // Logged a day late, on the 8th: due again on the 10th, and every day from then until a Log.
        assertEquals(listOf(at(10, 8), at(11, 8), at(12, 8)), water.occurrences("w", start, at(8, 0), at(13, 0), lastDone = LocalDate(2026, 10, 8)))
    }

    @Test
    fun aRollingMonthIsACalendarMonth() {
        val haircut = Recurrence.Rolling(1, RollUnit.MONTH)

        val next = haircut.occurrences("h", at(1, 10), at(1, 0), LocalDateTime(2026, 12, 1, 0, 0), lastDone = LocalDate(2026, 10, 31))

        assertEquals(LocalDateTime(2026, 11, 30, 10, 0), next.first())
    }

    /** The last Log is a personal day, and a time before the day starts is on the date after its own. */
    @Test
    fun aRollingHabitBeforeTheDayStartIsDueThePersonalDaysAfterItsLastLog_SPEC_R94() {
        val four = LocalTime(4, 0)
        fun next(rule: Recurrence.Rolling, time: LocalTime, lastDone: LocalDate, dayStart: LocalTime?) =
            rule.occurrences("h", LocalDateTime(LocalDate(2026, 1, 5), time), LocalDateTime(2026, 1, 5, 0, 0), LocalDateTime(2027, 1, 1, 0, 0), lastDone, dayStart).first()
        val threeDays = Recurrence.Rolling(3, RollUnit.DAY)
        val monday = LocalDate(2026, 10, 5)
        assertEquals(at(9, 1), next(threeDays, LocalTime(1, 0), monday, four))
        assertEquals(at(8, 4), next(threeDays, four, monday, four))
        assertEquals(at(8, 1), next(threeDays, LocalTime(1, 0), monday, null))
        // A month on from 30 January is 28 February, whose end is on 1 March.
        assertEquals(LocalDateTime(2026, 3, 1, 1, 0), next(Recurrence.Rolling(1, RollUnit.MONTH), LocalTime(1, 0), LocalDate(2026, 1, 30), four))
        // A time an edit gives is on the date it was due.
        val atOne = OccurrenceEdit("e", EditScope.FROM, date = LocalDate(2026, 10, 1), changes = EditChanges(time = LocalTime(1, 0)), created = Stamp(1, "A"))
        assertEquals(at(8, 1), threeDays.occurrencesWithEdits("h", LocalDateTime(2026, 1, 5, 9, 0), "Filter", null, listOf(atOne), at(6, 0), at(20, 0), monday, four).first().at)
    }

    @Test
    fun anOverdueRollingHabitIsDueToday() {
        val weekly = Recurrence.Rolling(7, RollUnit.DAY)

        val got = weekly.occurrences("w", LocalDateTime(2026, 8, 1, 9, 0), LocalDateTime(2026, 10, 2, 0, 0), LocalDateTime(2026, 10, 4, 0, 0), lastDone = LocalDate(2026, 9, 1))

        assertEquals(listOf(LocalDateTime(2026, 10, 2, 9, 0), LocalDateTime(2026, 10, 3, 9, 0)), got)
    }
}
