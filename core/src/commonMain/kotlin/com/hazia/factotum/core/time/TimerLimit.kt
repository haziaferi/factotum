package com.hazia.factotum.core.time

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/*
 * A timer's limit (SPEC:R107, SPEC:R108), worked out once, when its timer starts, and kept on its
 * span: a paced run's own length, else the item's usual length once it has enough counted spans,
 * else a habit's planned length, else the PERSONAL `long_run_hours` setting. Each is taken three
 * times over, so a timer runs well past its usual length before the person is asked about it.
 */

/** How many times its usual length a timer runs before it is asked about. */
const val LIMIT_FACTOR = 3

/** The counted spans an item's usual length is the median of: its last ones by start. */
const val USUAL_LENGTH_SPANS = 10

/** How many counted spans an item needs before its usual length sets the limit. */
const val SPANS_FOR_USUAL_LENGTH = 3

/** A span shorter than this is an accidental start, or a timer ended as it began, and is not counted. */
val SHORTEST_COUNTED: Duration = 1.minutes

/**
 * The run's length in a paced run's text, Chronicle's `RunStamp`: its second `;` field, in seconds.
 * Text it does not read, or a length of nothing, gives none.
 */
fun pacedRunLength(text: String?): Duration? = text?.split(';')?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0 }?.seconds

/**
 * A new timer's limit: [pacedRun]'s length when it reads; else, with [counted] (the lengths in
 * seconds of the item's last counted spans) holding [SPANS_FOR_USUAL_LENGTH] or more, their median,
 * the item's usual length (with an even count, the mean of the middle two); else [habitMinutes]
 * when above 0; else [setting]. All but the setting are taken [LIMIT_FACTOR] times, to the second.
 */
fun timerLimit(pacedRun: String?, counted: List<Long>, habitMinutes: Long, setting: Duration): Duration {
    pacedRunLength(pacedRun)?.let { return it * LIMIT_FACTOR }
    if (counted.size >= SPANS_FOR_USUAL_LENGTH) {
        val sorted = counted.sorted()
        val mid = sorted.size / 2
        // Tripled before the middle two are halved, so whole seconds lose at most half a second.
        val tripled = if (sorted.size % 2 == 1) sorted[mid] * LIMIT_FACTOR else (sorted[mid - 1] + sorted[mid]) * LIMIT_FACTOR / 2
        return tripled.seconds
    }
    if (habitMinutes > 0) return (habitMinutes * LIMIT_FACTOR).minutes
    return setting
}
