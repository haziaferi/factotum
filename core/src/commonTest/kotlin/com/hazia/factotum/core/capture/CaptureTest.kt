package com.hazia.factotum.core.capture

import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.occurrences
import com.hazia.factotum.core.schedule.Schedule
import com.hazia.factotum.core.schedule.sentence
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** SPEC:R247: what a capture line makes, and what "Keep as text" leaves. Today is Wednesday 2026-12-09. */
class CaptureTest {

    private val wednesday = LocalDate(2026, 12, 9)

    @Test
    fun aPlainLineIsATaskOnTheDayItIsTyped() {
        val c = readCapture("buy milk", wednesday)
        assertNull(c.kind)
        assertEquals("buy milk", c.title)
        assertEquals(wednesday, c.date)
        assertNull(c.time)
        assertEquals(emptyList(), c.pieces)
    }

    @Test
    fun anEventTakesItsDayAndTimeOutOfTheTitle() {
        val c = readCapture("ev dentist tomorrow 9am", wednesday)
        assertEquals(CaptureKind.EVENT, c.kind)
        assertEquals("dentist", c.title)
        assertEquals(LocalDate(2026, 12, 10), c.date)
        assertEquals(LocalTime(9, 0), c.time)
        assertEquals(listOf("ev", "tomorrow", "9am"), c.pieces.map { it.text })
    }

    @Test
    fun aWeekdayIsTheNearestOneTodayIncluded() {
        assertEquals(LocalDate(2026, 12, 11), readCapture("call mum fri", wednesday).date)
        assertEquals(wednesday, readCapture("call mum wednesday", wednesday).date)
        assertEquals(LocalDate(2026, 12, 14), readCapture("call mum Monday", wednesday).date)
    }

    @Test
    fun timesAreReadInBothForms() {
        assertEquals(LocalTime(21, 0), readCapture("meds 21:00", wednesday).time)
        assertEquals(LocalTime(21, 30), readCapture("meds 9:30pm", wednesday).time)
        assertEquals(LocalTime(0, 15), readCapture("meds 12:15am", wednesday).time)
        assertEquals(LocalTime(12, 0), readCapture("lunch 12pm", wednesday).time)
        assertNull(readCapture("room 24:00", wednesday).time)
        assertNull(readCapture("ate 9 apples", wednesday).time)
    }

    @Test
    fun aBareHourCountsOnlyRightAfterTheDayWord() {
        val c = readCapture("ev dentist tomorrow 9 #health", wednesday)
        assertEquals(LocalTime(9, 0), c.time)
        assertEquals("dentist", c.title)
        assertNull(readCapture("ate 9 apples tomorrow", wednesday).time)
        assertNull(readCapture("tomorrow 24 hours", wednesday).time)
        assertEquals(LocalTime(9, 0), readCapture("dentist tomorrow 9 *weekly #health", wednesday).time)
        assertEquals(LocalTime(7, 0) to LocalTime(23, 0), readCapture("run fri 7", wednesday).time to readCapture("taxi fri 23", wednesday).time)
        for (text in listOf("dentist tomorrow 3", "dentist tomorrow 6", "buy tomorrow 3 loaves", "buy tomorrow 8 eggs", "buy tomorrow 8 eggs #home")) {
            assertNull(readCapture(text, wednesday).time, text)
        }
        assertEquals("buy 8 eggs", readCapture("buy tomorrow 8 eggs", wednesday).title)
        val kept = readCapture("call fri 9", wednesday).pieces.first().range
        assertNull(readCapture("call fri 9", wednesday, setOf(kept)).time)
    }

    @Test
    fun saturdayAndSundayAreReadOnlyInFull() {
        assertEquals(wednesday, readCapture("sat on the bench", wednesday).date)
        assertEquals("sat on the bench", readCapture("sat on the bench", wednesday).title)
        assertEquals(LocalDate(2026, 12, 13), readCapture("lunch sunday", wednesday).date)
    }

    @Test
    fun aLabelAndARepeatAreTaken() {
        val c = readCapture("td water plants #home *weekly", wednesday)
        assertEquals(CaptureKind.TASK, c.kind)
        assertEquals("water plants", c.title)
        assertEquals("home", c.label)
        assertEquals(Repeat.WEEKLY, c.repeat)
    }

    @Test
    fun markersM1DoesNotReadStayInTheTitle() {
        val c = readCapture("td gym *every monday ~1h", wednesday)
        assertNull(c.repeat)
        assertEquals("gym *every ~1h", c.title)
        assertEquals(LocalDate(2026, 12, 14), c.date)
    }

    @Test
    fun keepAsTextLeavesAPieceInTheTitle() {
        val first = readCapture("call mum fri", wednesday)
        val fri = first.pieces.single().range
        val kept = readCapture("call mum fri", wednesday, setOf(fri))
        assertEquals("call mum fri", kept.title)
        assertEquals(wednesday, kept.date)
        assertEquals(emptyList(), kept.pieces)
    }

    @Test
    fun aTimeBeforeTheDayStartIsTodaysLastPartOnTheNextDate_SPEC_R94() {
        val four = LocalTime(4, 0)
        fun date(line: String) = readCapture(line, wednesday, dayStart = four).date
        val thursday = LocalDate(2026, 12, 10)
        assertEquals(thursday, date("meds 1am"))
        assertEquals(thursday, date("meds today 1am"))
        assertEquals(wednesday, date("meds 4am"), "the day starts at 04:00 itself")
        assertEquals(wednesday, date("meds"))
        // A day named is the date it is: the line lands on the day it says, at the time it says.
        assertEquals(thursday, date("taxi tomorrow 1am"))
        assertEquals(LocalDate(2026, 12, 11), date("taxi fri 1am"))
        assertEquals(wednesday, readCapture("meds 1am", wednesday).date, "with the day starting at midnight, no time is before it")
    }

    @Test
    fun aRepeatStartsOnTheFirstDateItFallsOn_SPEC_R65() {
        val saturday = LocalDate(2026, 12, 12)
        val monday = LocalDate(2026, 12, 14)
        val weekdays = RRule.parse("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR")!!
        assertEquals(Schedule(monday, LocalTime(7, 0), recurrence = Recurrence.Rule(weekdays)), readCapture("gym *weekdays 7am", saturday).schedule())
        assertEquals(wednesday, readCapture("gym *weekdays", wednesday).schedule().start)
        assertEquals(Schedule(saturday, recurrence = Recurrence.Rule(RRule.parse("FREQ=WEEKLY")!!)), readCapture("water plants *weekly", saturday).schedule())
        assertEquals(Schedule(saturday, recurrence = Recurrence.Rule(RRule.parse("FREQ=DAILY")!!)), readCapture("stretch *daily", saturday).schedule())
        assertEquals(Schedule(saturday, LocalTime(9, 0)), readCapture("dentist 9am", saturday).schedule())
    }

    /** Monday to Friday are personal days: 01:00 at the end of Friday is Saturday's date, and the last of the week's. */
    @Test
    fun weekdaysBeforeTheDayStartAreTheEndOfMondayToFriday_SPEC_R94() {
        val four = LocalTime(4, 0)
        fun Schedule.first(n: Int): List<LocalDateTime> = LocalDateTime(start, at!!).let { recurrence!!.occurrences("", it, it, LocalDateTime(2027, 1, 1, 0, 0)).take(n) }
        fun at(day: Int, hour: Int) = LocalDateTime(2026, 12, day, hour, 0)
        val friday = LocalDate(2026, 12, 11)
        val typed = readCapture("meds 1am *weekdays", friday, dayStart = four).schedule()
        assertEquals(listOf(at(12, 1), at(15, 1), at(16, 1), at(17, 1), at(18, 1), at(19, 1), at(22, 1)), typed.first(7))
        assertNotNull(typed.sentence(), "it reads back as a sentence")
        assertEquals(listOf(at(15, 1)), readCapture("meds 1am *weekdays", LocalDate(2026, 12, 12), dayStart = four).schedule().first(1), "Saturday's end is no weekday's")
        // Another day named is a date, and so are its weekdays.
        assertEquals(listOf(at(11, 1), at(14, 1)), readCapture("taxi fri 1am *weekdays", wednesday, dayStart = four).schedule().first(2))
        assertEquals(listOf(at(11, 7), at(14, 7)), readCapture("gym 7am *weekdays", friday, dayStart = four).schedule().first(2))
    }

    @Test
    fun aRepeatOnAMonthsLastDaysKeepsTheShorterMonths_SPEC_R249() {
        fun dates(line: String, day: LocalDate, n: Int): List<LocalDate> {
            val s = readCapture(line, day).schedule()
            assertNotNull(s.sentence(), "$line reads back as a sentence")
            val from = LocalDateTime(s.start, LocalTime(0, 0))
            return s.recurrence!!.occurrences("", from, from, LocalDateTime(2040, 1, 1, 0, 0)).take(n).map { it.date }
        }
        assertEquals(listOf(LocalDate(2027, 1, 31), LocalDate(2027, 2, 28), LocalDate(2027, 3, 31)), dates("pay rent *monthly", LocalDate(2027, 1, 31), 3))
        assertEquals(listOf(LocalDate(2027, 1, 30), LocalDate(2027, 2, 28), LocalDate(2027, 3, 30)), dates("pay rent *monthly", LocalDate(2027, 1, 30), 3))
        assertEquals(listOf(LocalDate(2028, 2, 29), LocalDate(2029, 2, 28)), dates("leap day *yearly", LocalDate(2028, 2, 29), 2))
        assertEquals(listOf(wednesday, LocalDate(2027, 1, 9)), dates("pay rent *monthly", wednesday, 2))
    }

    @Test
    fun onlyTheFirstDayAndTimeCount() {
        val c = readCapture("move fri meeting to mon 9am 10am", wednesday)
        assertEquals(LocalDate(2026, 12, 11), c.date)
        assertEquals(LocalTime(9, 0), c.time)
        assertEquals("move meeting to mon 10am", c.title)
    }
}
