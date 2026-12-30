package com.hazia.factotum.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.os.Build
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.AndroidDataLayer
import java.util.concurrent.TimeUnit

/**
 * What the app says at a start about its data (SPEC:R13, R34) and its alarms (SPEC:R61, R207, R208). One about a thing
 * that has passed stays until it is closed ([closes]); the others stand while what they say is so. Provisional words (R07).
 */
enum class Notice(val text: String, val closes: Boolean = false) {
    NOT_OPENED("Factotum could not open its data, so its screens are empty. Nothing was deleted. Check that the phone has free space, then come back to the app."),
    STARTED_AGAIN(
        "Factotum's data was damaged, so it started again empty and kept the damaged file. To bring your data back, choose your sync folder again in Settings, or restore a backup.",
        closes = true,
    ),
    FORCE_STOPPED("Factotum was force-stopped, which cancels its alarms. They are set again.", closes = true),
    EXACT_ALARMS_OFF("Alarms and reminders are off for Factotum in Settings, so they may ring late."),
    NOTIFICATIONS_OFF("Notifications are off for Factotum, so reminders stay silent."),
    ALARMS_SILENT("Alarms are off or silent in Factotum's notification settings, so an alarm makes no sound."),
    ALARM_VOLUME_ZERO("The phone's alarm volume is at 0, so an alarm makes no sound."),
    REMINDERS_OFF("Reminders are off in Factotum's notification settings, so they do not show."),
    FULL_SCREEN_OFF("Full-screen alarms are off for Factotum, so an alarm shows only as a notification."),
}

/**
 * SPEC:R206: the force-stop sentinel, a periodic daily job that does nothing, persisted across a
 * reboot, under an id no other job uses. Android cancels it on a force-stop, running or not, and keeps
 * it on a plain end, an update and a reboot.
 */
class SentinelJob : JobService() {
    override fun onStartJob(params: JobParameters?) = false
    override fun onStopJob(params: JobParameters?) = false

    companion object {
        /** No other job of the app uses it. */
        const val ID = 206

        fun pending(context: Context): Boolean = context.getSystemService(JobScheduler::class.java).getPendingJob(ID) != null

        fun set(context: Context) {
            val job = JobInfo.Builder(ID, ComponentName(context, SentinelJob::class.java))
                .setPeriodic(TimeUnit.DAYS.toMillis(1))
                .setPersisted(true)
                .build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }
    }
}

object Readiness {
    /**
     * At each start (SPEC:R206): when `force_stop_sentinel` names this device and the job is not
     * pending, the app was force-stopped. Then sets the job and the value; the caller sets the alarms.
     * A value naming another device (a database copied whole) or none (a first start, "Clear data")
     * tells nothing.
     */
    suspend fun forceStopped(context: Context, data: AndroidDataLayer): Boolean {
        val stopped = data.get(Settings.FORCE_STOP_SENTINEL) == data.device && !SentinelJob.pending(context)
        SentinelJob.set(context)
        data.set(Settings.FORCE_STOP_SENTINEL, data.device)
        return stopped
    }

    /**
     * The permissions and the volume an alarm needs, as they stand (SPEC:R207, R208). Said only once there is a
     * reminder to ring ([hasReminders]): before one, the person would be told of a loss they cannot see
     * (R208's Not: "it asks before the person knows why").
     */
    fun missing(context: Context, hasReminders: Boolean): Set<Notice> = if (!hasReminders) emptySet() else buildSet {
        if (!Alarms.canExact(context.getSystemService(AlarmManager::class.java))) add(Notice.EXACT_ALARMS_OFF)
        val notifications = context.getSystemService(NotificationManager::class.java)
        // One kind can be turned off by itself, or made silent, from any notification of it; a reminder made silent still shows.
        fun importance(channel: String) = notifications.getNotificationChannel(channel)?.importance ?: NotificationManager.IMPORTANCE_HIGH
        if (!notifications.areNotificationsEnabled()) add(Notice.NOTIFICATIONS_OFF)
        else {
            if (importance(Notifier.ALARMS) < NotificationManager.IMPORTANCE_DEFAULT) add(Notice.ALARMS_SILENT)
            // An alarm's sound follows the phone's own alarm volume, which some phones let go down to 0.
            if (context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) == 0) add(Notice.ALARM_VOLUME_ZERO)
            if (importance(Notifier.REMINDERS) == NotificationManager.IMPORTANCE_NONE) add(Notice.REMINDERS_OFF)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !notifications.canUseFullScreenIntent()) add(Notice.FULL_SCREEN_OFF)
    }
}
