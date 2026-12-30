package com.hazia.factotum.alarm

import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.datetime.toJavaZoneId
import kotlinx.datetime.toKotlinLocalDateTime
import kotlinx.datetime.toLocalDateTime

/**
 * What a refresh does (SPEC:R60): ring once, late, each reminder's latest firing missed since the last refresh ([late]),
 * name without ringing an ALARM missed by more than [LATEST] ([silent]), and set the firings still to come ([coming],
 * soonest first). `AndroidDataLayer.missed` and `coming` give them, and write nothing.
 */
data class AlarmPlan(val late: List<Ring>, val silent: List<Ring>, val coming: List<Ring>) {
    /** Each reminder's next firing, which its alarm is set for. */
    val upcoming: List<Ring> get() = coming.distinctBy { it.reminderId }

    companion object {
        /** How late a missed ALARM still rings, this much itself included (SPEC:R60). */
        val LATEST: Duration = 6.hours

        /**
         * [handled] is the firing the caller has just rung itself, and [rang] tells one that has rung already: they
         * alone are left out of the late ones, known by when they rang, as a snooze of the same firing has yet to.
         * Moving the whole window up to it instead would pass over another reminder's firing that was due before it and
         * is still on its way (an inexact alarm, one Doze held back), and setting that reminder's next firing would
         * then take back the one on its way.
         *
         * A firing is compared with [now] at the moment it rings in [zone], as its alarm is set: a
         * local time the clock repeats when it turns back rings in its first pass.
         */
        fun of(missed: List<Ring>, next: List<Ring>, now: Instant, zone: TimeZone, handled: Ring? = null, rang: (Ring) -> Boolean = { false }): AlarmPlan {
            val gone = missed.filter { it.at.toInstant(zone) <= now && !(handled != null && it.reminderId == handled.reminderId && it.at == handled.at) && !rang(it) }
            val (silent, late) = gone.partition { tooLate(it, now, zone) }
            return AlarmPlan(late, silent, coming = next.filter { it.at.toInstant(zone) > now }.sortedBy { it.at.toInstant(zone) })
        }

        /** Whether [ring] is an ALARM missed by so much at [now] that it does not ring any more (SPEC:R60). */
        fun tooLate(ring: Ring, now: Instant, zone: TimeZone): Boolean = ring.kind == AlertKind.ALARM && now - ring.at.toInstant(zone) > LATEST

        /**
         * The local time a refresh reads the coming firings after, and keeps as checked: [now]'s own, except around a
         * change of the clocks, where a firing is told from one that has rung by the moment it rings ([of]).
         *
         * In the second pass of the hour a clock turned back repeats, each local time of that hour stands for its first
         * pass, gone by then, so a firing in it has rung (or was missed); read from [now]'s own, it would be set for a
         * moment past and ring at once, a second time (SPEC:R60). There it is the last moment of that hour. In the hour
         * after a clock went forward, a firing in the hour skipped is still to ring, as much later (SPEC:R56), while the
         * clock's face is past it: there it is as much earlier.
         */
        fun readFrom(now: Instant, zone: TimeZone): LocalDateTime {
            val local = now.toLocalDateTime(zone)
            val rules = zone.toJavaZoneId().rules
            if (local.toInstant(zone) == now) {
                val change = rules.previousTransition(java.time.Instant.ofEpochMilli(now.toEpochMilliseconds() + 1)) ?: return local
                val since = java.time.Duration.ofMillis(now.toEpochMilliseconds() - change.instant.toEpochMilli())
                return if (change.isGap && since < change.duration) local.toJavaLocalDateTime().minus(change.duration).toKotlinLocalDateTime() else local
            }
            val turn = rules.getTransition(local.toJavaLocalDateTime()) ?: return local
            // Turning back, the local time before the turn is the later one: where the repeated hour ends.
            return turn.dateTimeBefore.minusNanos(1).toKotlinLocalDateTime()
        }

        /**
         * The local time a snooze until [moment] is kept as (SPEC:R57): [moment]'s own, except in the second pass
         * of a repeated hour, whose local times stand for the first pass ([readFrom]), so a snooze kept as one would
         * be over before it began and never ring. There it is that hour's end: late rather than never.
         */
        fun localFor(moment: Instant, zone: TimeZone): LocalDateTime {
            val local = moment.toLocalDateTime(zone)
            val read = readFrom(moment, zone)
            return if (read <= local) local else read.toJavaLocalDateTime().plusNanos(1).toKotlinLocalDateTime()
        }
    }
}
