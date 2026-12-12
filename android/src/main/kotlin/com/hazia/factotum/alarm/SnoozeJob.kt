package com.hazia.factotum.alarm

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.util.Log
import com.hazia.factotum.FactotumApplication
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime

/**
 * SPEC:R57: a snooze from the notification not written within the receiver's budget, a sync pass
 * holding the data layer. Android keeps the app alive for a job and starts it again if the app is
 * killed first, so the snooze is written, never lost, and the silenced alarm does not ring again for
 * it meanwhile. It writes the snooze until the moment the receiver chose, so a write the receiver
 * made after all is only made again, not moved.
 */
class SnoozeJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val (ring, until) = read(params.extras) ?: return false
        val app = application as FactotumApplication
        app.scope.launch {
            try {
                val data = app.data.await()
                data.snooze(ring.reminderId, ring.of, until)
                Alarms.refresh(this@SnoozeJob, data, handled = ring)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // As in the receiver: a snooze that could not be written puts the reminder back up.
                Log.e("Factotum", "snooze job failed", e)
                Notifier.post(this@SnoozeJob, ring)
            }
            jobFinished(params, false)
        }
        return true
    }

    /** Stopped by Android before it ended: run again, as the snooze may not be written. */
    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val REMINDER = "reminder"
        private const val ITEM = "item"
        private const val AT = "at"
        private const val TITLE = "title"
        private const val KIND = "kind"
        private const val OF = "of"
        private const val UNTIL = "until"
        private const val SNOOZE_MIN = "snooze_min"

        /** One job per reminder, never [SentinelJob.ID]: a second snooze of one reminder replaces its first. */
        fun id(reminderId: String): Int = Notifier.id(reminderId).let { if (it == SentinelJob.ID) it + 1 else it }

        fun schedule(context: Context, ring: Ring, until: LocalDateTime) {
            val job = JobInfo.Builder(id(ring.reminderId), ComponentName(context, SnoozeJob::class.java))
                .setExtras(bundle(ring, until))
                .setPersisted(true)
                .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setExpedited(true) }
                .build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }

        fun bundle(ring: Ring, until: LocalDateTime) = PersistableBundle().apply {
            putString(REMINDER, ring.reminderId)
            putString(ITEM, ring.itemId)
            putString(AT, ring.at.toString())
            putString(TITLE, ring.title)
            putString(KIND, ring.kind.name)
            putString(OF, ring.of.toString())
            putString(UNTIL, until.toString())
            putLong(SNOOZE_MIN, ring.snoozeMin)
        }

        fun read(extras: PersistableBundle): Pair<Ring, LocalDateTime>? {
            fun time(key: String) = extras.getString(key)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            val reminder = extras.getString(REMINDER) ?: return null
            val at = time(AT) ?: return null
            val until = time(UNTIL) ?: return null
            val kind = AlertKind.entries.firstOrNull { it.name == extras.getString(KIND) } ?: AlertKind.NOTIFICATION
            val snooze = AlarmReceiver.snoozeMinOf(extras.getLong(SNOOZE_MIN, 0))
            return Ring(reminder, extras.getString(ITEM).orEmpty(), at, extras.getString(TITLE).orEmpty(), kind, time(OF) ?: at, snooze) to until
        }
    }
}
