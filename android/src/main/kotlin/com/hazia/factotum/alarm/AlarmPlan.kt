package com.hazia.factotum.alarm

import com.hazia.factotum.data.Ring
import kotlinx.datetime.LocalDateTime

/**
 * What a refresh does (SPEC:R60): ring once, late, each firing missed since the last refresh (one per
 * reminder: a phone off for a week rings each reminder once, not seven times), and set each reminder's
 * next firing. [missed] is each reminder's first firing after the last refresh, [next] each one's first
 * after [now]; both come from `AndroidDataLayer.firings`, which writes nothing.
 */
data class AlarmPlan(val late: List<Ring>, val upcoming: List<Ring>) {
    companion object {
        fun of(missed: List<Ring>, next: List<Ring>, now: LocalDateTime): AlarmPlan =
            AlarmPlan(late = missed.filter { it.at <= now }, upcoming = next.filter { it.at > now })
    }
}

/** How long "Snooze 10 min" snoozes (owner, 2026-11-30: the reminder's own length, 10 minutes in M1). */
const val SNOOZE_MINUTES = 10
