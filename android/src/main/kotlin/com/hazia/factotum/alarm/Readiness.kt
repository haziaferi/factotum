package com.hazia.factotum.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.AndroidDataLayer
import java.util.concurrent.TimeUnit

/** What the app says at a start about its alarms (SPEC:R61, R207, R208). Placeholders' words until track B's. */
enum class Notice(val text: String) {
    FORCE_STOPPED("Factotum was force-stopped, which cancels its alarms. They are set again."),
    EXACT_ALARMS_OFF("Alarms and reminders are off for Factotum in Settings, so they may ring late."),
    NOTIFICATIONS_OFF("Notifications are off for Factotum, so reminders stay silent."),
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
     * The permissions an alarm needs, as they stand (SPEC:R207, R208). Said only once there is a
     * reminder to ring ([hasReminders]): before one, the person would be told of a loss they cannot see
     * (R208's Not: "it asks before the person knows why").
     */
    fun missing(context: Context, hasReminders: Boolean): Set<Notice> = if (!hasReminders) emptySet() else buildSet {
        if (!Alarms.canExact(context.getSystemService(AlarmManager::class.java))) add(Notice.EXACT_ALARMS_OFF)
        val notifications = context.getSystemService(NotificationManager::class.java)
        if (!notifications.areNotificationsEnabled()) add(Notice.NOTIFICATIONS_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !notifications.canUseFullScreenIntent()) add(Notice.FULL_SCREEN_OFF)
    }
}
