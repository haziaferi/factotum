package com.hazia.factotum.data

import com.hazia.factotum.core.time.LONG_RUN
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.Loudness
import com.hazia.factotum.data.settings.PersonalSettings
import kotlinx.datetime.LocalTime
import kotlin.time.Duration

/** Personal settings fixed for a test: midnight, 12 hours, a notification, a 10-minute snooze and a quiet notice an hour ahead unless given. */
internal class FixedSettings(
    private val start: LocalTime = LocalTime(0, 0),
    private val limit: Duration = LONG_RUN,
    private val snooze: Long = 10,
    private val lead: Long = 60,
    private val loudness: Loudness = Loudness.QUIET,
    private val kind: AlertKind = AlertKind.NOTIFICATION,
) : PersonalSettings {
    override suspend fun dayStart() = start
    override suspend fun longRun() = limit
    override suspend fun snoozeLength() = snooze
    override suspend fun alertKind() = kind
    override suspend fun upcomingLead() = lead
    override suspend fun upcomingLoudness() = loudness
}
