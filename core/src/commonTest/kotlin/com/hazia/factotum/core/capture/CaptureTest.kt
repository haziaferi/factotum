package com.hazia.factotum.core.capture

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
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
    fun onlyTheFirstDayAndTimeCount() {
        val c = readCapture("move fri meeting to mon 9am 10am", wednesday)
        assertEquals(LocalDate(2026, 12, 11), c.date)
        assertEquals(LocalTime(9, 0), c.time)
        assertEquals("move meeting to mon 10am", c.title)
    }
}
