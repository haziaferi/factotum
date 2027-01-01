package com.hazia.factotum.data.settings

import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.Loudness
import kotlinx.datetime.LocalTime
import kotlin.time.Duration

/**
 * The person's settings the repositories read on every call (ADR 09), PERSONAL but for [alertKind], so a change made
 * on another device applies as soon as it is imported. [SettingsRepository] is the real one; it is required,
 * so no repository can be built that silently ignores the person's setting.
 */
interface PersonalSettings {
    /** Which day a Log or a span counts for (ADR 06). */
    suspend fun dayStart(): LocalTime

    /** How long a timer runs before it is asked about (ADR 07). */
    suspend fun longRun(): Duration

    /** How long a new reminder snoozes, in minutes (SPEC:R226). */
    suspend fun snoozeLength(): Long

    /** Whether a new reminder is a notification or an alarm, on this device (SPEC:R53). */
    suspend fun alertKind(): AlertKind

    /** How long before its firings a new reminder's upcoming notice comes, in minutes (SPEC:R225). */
    suspend fun upcomingLead(): Long

    /** How loud a new reminder's upcoming notice is (SPEC:R225). */
    suspend fun upcomingLoudness(): Loudness
}
