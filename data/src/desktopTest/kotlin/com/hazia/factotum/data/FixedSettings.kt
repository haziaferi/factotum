package com.hazia.factotum.data

import com.hazia.factotum.core.time.LONG_RUN
import com.hazia.factotum.data.settings.PersonalSettings
import kotlinx.datetime.LocalTime
import kotlin.time.Duration

/** Personal settings fixed for a test: midnight, 12 hours and a 10-minute snooze unless given. */
internal class FixedSettings(
    private val start: LocalTime = LocalTime(0, 0),
    private val limit: Duration = LONG_RUN,
    private val snooze: Long = 10,
) : PersonalSettings {
    override suspend fun dayStart() = start
    override suspend fun longRun() = limit
    override suspend fun snoozeLength() = snooze
}
