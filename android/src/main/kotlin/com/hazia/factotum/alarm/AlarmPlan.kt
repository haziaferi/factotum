package com.hazia.factotum.alarm

import com.hazia.factotum.data.Ring
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.datetime.toJavaZoneId
import kotlinx.datetime.toKotlinLocalDateTime
import kotlinx.datetime.toLocalDateTime

/**
 * What a refresh does (SPEC:R60): ring once, late, each firing missed since the last refresh (one per
 * reminder: a phone off for a week rings each reminder once, not seven times), and set each reminder's
 * next firing. [missed] is each reminder's first firing after the last refresh, [next] each one's first
 * after [readFrom]; both come from `AndroidDataLayer.firings`, which writes nothing.
 */
data class AlarmPlan(val late: List<Ring>, val upcoming: List<Ring>) {
    companion object {
        /**
         * [handled] is the firing the caller has just rung itself: it alone is left out of the late
         * ones. Moving the whole window up to it instead would pass over another reminder's firing
         * that was due before it and is still on its way (an inexact alarm, one Doze held back), and
         * setting that reminder's next firing would then take back the one on its way.
         *
         * A firing is compared with [now] at the moment it rings in [zone], as its alarm is set: a
         * local time the clock repeats when it turns back rings in its first pass.
         */
        fun of(missed: List<Ring>, next: List<Ring>, now: Instant, zone: TimeZone, handled: Ring? = null): AlarmPlan = AlarmPlan(
            late = missed.filter { it.at.toInstant(zone) <= now && !(handled != null && it.reminderId == handled.reminderId && it.of == handled.of) },
            upcoming = next.filter { it.at.toInstant(zone) > now },
        )

        /**
         * The local time a refresh reads the coming firings after, and keeps as checked: [now]'s own,
         * except in the second pass of the hour a clock turned back repeats. Each local time of that
         * hour stands for its first pass, gone by then, so a firing in it has rung (or was missed); read
         * from [now]'s own, it would be set for a moment past and ring at once, a second time (SPEC:R60).
         * There it is the last moment of that hour.
         */
        fun readFrom(now: Instant, zone: TimeZone): LocalDateTime {
            val local = now.toLocalDateTime(zone)
            if (local.toInstant(zone) == now) return local
            val turn = zone.toJavaZoneId().rules.getTransition(local.toJavaLocalDateTime()) ?: return local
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
            return if (read == local) local else read.toJavaLocalDateTime().plusNanos(1).toKotlinLocalDateTime()
        }
    }
}
