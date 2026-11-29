package com.hazia.factotum.core.time

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** SPEC:R107, SPEC:R108: how a timer's limit is worked out, on the pure functions. */
class TimerLimitTest {

    private fun min(vararg m: Long) = m.map { it * 60 }

    @Test
    fun aPacedRunsLengthIsItsTextsSecondFieldAndTextThatDoesNotReadGivesNone() {
        assertEquals(1500.seconds, pacedRunLength("1;1500;4;1,1,1,1"))
        for (text in listOf(null, "", "1500", "1;", "1;abc;4", "1;0;4", "1;-60;4")) assertNull(pacedRunLength(text), text)
    }

    @Test
    fun theLimitIsThreeTimesTheMedianOnceThereAreThreeCountedSpans() {
        // Even: the mean of the middle two, 45 and 50 minutes, so 142.5 minutes; a forgotten 10 h timer does not move it.
        assertEquals(142.5.minutes, timerLimit(null, min(45, 600, 45, 50), 0, 12.hours))
        assertEquals(135.minutes, timerLimit(null, min(45, 45, 45, 45, 45, 45, 45, 45, 45) + 600 * 60, 0, 12.hours))
        assertEquals(60.minutes, timerLimit(null, min(30, 10, 20), 0, 12.hours))
        // Whole seconds: 61 and 62 seconds make a median of 61.5, so 184.5 seconds, kept as 184.
        assertEquals(184.seconds, timerLimit(null, listOf(61, 62, 10, 90), 0, 12.hours))
    }

    @Test
    fun aPacedRunComesFirstAndOneThatDoesNotReadFallsThrough() {
        assertEquals(75.minutes, timerLimit("1;1500;4;1,1,1,1", min(10, 10, 10), 20, 12.hours))
        assertEquals(30.minutes, timerLimit("not a run", min(10, 10, 10), 20, 12.hours))
    }

    @Test
    fun beforeThreeSpansAHabitsLengthThenTheSetting() {
        assertEquals(60.minutes, timerLimit(null, min(10, 10), 20, 12.hours))
        assertEquals(2.hours, timerLimit(null, min(10, 10), 0, 2.hours))
        assertEquals(12.hours, timerLimit(null, emptyList(), 0, 12.hours))
    }
}
