package com.hazia.factotum.alarm

import android.os.Build
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * How an exact alarm is set so a phone that holds it back still sets it off near its moment (SPEC:R60, R225).
 * OxygenOS (OnePlus 9 Pro, Android 14) gives any app's exact alarm, the alarm clocks aside, up to three quarters
 * of the time it was set ahead, at most an hour. A far moment gets a step instead; the refresh a step wakes sets
 * the next, and the last is asked for at most [CLOSE] ahead.
 */
object Steps {
    /** An alarm is set for its moment once the moment is this close. */
    val CLOSE: Duration = 2.minutes

    /** How long before its moment a step goes off at the latest. */
    private val MARGIN: Duration = 1.minutes

    /**
     * When a refresh at [now] sets the alarm for [moment]: the moment itself once it is [CLOSE], otherwise a step
     * early enough that, held back by three quarters of the time it was set ahead, it still goes off [MARGIN]
     * before the moment.
     */
    fun wakeAt(moment: Instant, now: Instant): Instant {
        val left = moment - now
        return if (left <= CLOSE) moment else now + (left - MARGIN) / 1.75
    }

    /**
     * [wakeAt] from Android 12 on. Before it an app's alarms that go off while idle are spaced (12 minutes on a
     * OnePlus 6T in deep Doze), which steps a minute apart would run into: there the moment is asked for at once
     * (the 6T kept it exact).
     */
    fun at(moment: Instant, now: Instant): Instant =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) wakeAt(moment, now) else moment
}
