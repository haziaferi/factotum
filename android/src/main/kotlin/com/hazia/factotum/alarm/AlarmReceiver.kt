package com.hazia.factotum.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.hazia.factotum.FactotumApplication
import com.hazia.factotum.data.AndroidDataLayer
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.DEFAULT_SNOOZE_MINUTES
import com.hazia.factotum.data.reminder.SNOOZE_MINUTES
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * A reminder's alarm going off (SPEC:R60): posts its notification, then sets the next firings. Also
 * the alarm notification's Snooze, by the reminder's own length (SPEC:R226), and its being swiped away.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in NOTICE_ACTIONS) return onNotice(context, intent)
        val ring = ringOf(intent) ?: return
        val app = context.applicationContext as FactotumApplication
        val done = goAsync()
        // A snooze's moment is fixed here, so the job it may hand itself to writes the same one.
        val until = if (intent.action == SNOOZE) snoozeUntil(ring.snoozeMin) else null
        val late: (Job) -> Unit = if (until == null) { _ -> } else { work -> handOff(context, work, ring, until) }
        finishWithin(app.scope, RECEIVER_BUDGET_MS, done::finish, late) {
            try {
                handle(context, intent.action, ring, app.data, until)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Factotum", "alarm refresh failed", e)
            }
        }
    }

    /** An upcoming notice's moment, or one of its actions (SPEC:R225). */
    private fun onNotice(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val key = intent.getStringExtra(KEY) ?: return
        val app = context.applicationContext as FactotumApplication
        val done = goAsync()
        finishWithin(app.scope, RECEIVER_BUDGET_MS, done::finish) {
            try {
                handleNotice(context, action, key, app.data.await())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Factotum", "upcoming notice failed", e)
            }
        }
    }

    companion object {
        /**
         * A notice's alarm (SPEC:R225): a step toward its moment only sets the next (Steps); the moment posts
         * it, if its firings are still to come. An action does what it says.
         */
        suspend fun handleNotice(
            context: Context,
            action: String,
            key: String,
            data: AndroidDataLayer,
            now: Instant = Clock.System.now(),
            zone: TimeZone = TimeZone.currentSystemDefault(),
        ) {
            if (action == NOTICE) Alarms.refresh(context, data, now = now, zone = zone, noticeDue = key)
            else Alarms.act(context, data, action, key, now, zone)
        }

        const val NOTICE = "com.hazia.factotum.NOTICE"
        const val NOTICE_SKIP_TODAY = "com.hazia.factotum.NOTICE_SKIP_TODAY"
        const val NOTICE_SKIP_THIS = "com.hazia.factotum.NOTICE_SKIP_THIS"
        const val NOTICE_LATER = "com.hazia.factotum.NOTICE_LATER"
        private val NOTICE_ACTIONS = setOf(NOTICE, NOTICE_SKIP_TODAY, NOTICE_SKIP_THIS, NOTICE_LATER)
        private const val KEY = "notice"

        /** A notice's moment or action, for the notice [key]; each action and each notice its own PendingIntent. */
        fun noticeIntent(context: Context, action: String, key: String): Intent =
            Intent(context, AlarmReceiver::class.java).setAction(action).setData(android.net.Uri.parse("factotum://notice/${android.net.Uri.encode(key)}")).putExtra(KEY, key)

        /**
         * What a firing or a snooze does once received: a firing posts its notification with the item's
         * picture (SPEC:R220), waiting [ReminderPictures.WAIT_MS] at most for the data layer, so it rings
         * without the picture rather than late or not at all; then the next firings are set. A firing's alarm
         * that goes off before its time is a step toward it (Alarms.apply): it only sets the next. An alarm's
         * notification swiped away is put back without a sound: only a snooze or the slide answers an alarm.
         */
        suspend fun handle(
            context: Context,
            action: String?,
            ring: Ring,
            data: Deferred<AndroidDataLayer>,
            until: LocalDateTime? = null,
            now: Instant = Clock.System.now(),
            zone: TimeZone = TimeZone.currentSystemDefault(),
        ) {
            if (action == FIRE && ring.at.toInstant(zone) > now) {
                Alarms.refresh(context, data.await(), now = now, zone = zone)
                return
            }
            if (action == SWIPED) {
                Notifier.post(context, ring, ReminderPictures.of(data, ring.itemId, ReminderPictures.NOTIFICATION_EDGE), quiet = true)
                return
            }
            if (action == FIRE && !Notifier.shows(context, ring)) Notifier.post(context, ring, ReminderPictures.of(data, ring.itemId, ReminderPictures.NOTIFICATION_EDGE))
            if (action == SNOOZE) Notifier.cancel(context, ring.reminderId)
            val layer = data.await()
            if (action == SNOOZE) snoozeShown(context, ring) { snooze(layer, ring, until ?: snoozeUntil(ring.snoozeMin, now, zone)) }
            Alarms.refresh(context, layer, handled = ring, now = now, zone = zone)
        }

        /**
         * A snooze not written within the receiver's budget: its work here stops, and [SnoozeJob] writes
         * the same snooze (SPEC:R57). Stopped, it does not put the reminder back up, as the job takes it.
         */
        fun handOff(context: Context, work: Job, ring: Ring, until: LocalDateTime) {
            work.cancel()
            SnoozeJob.schedule(context, ring, until)
        }

        /**
         * Takes [ring]'s notification down at once, as an alarm's sound repeats until it goes, then writes
         * the snooze with [write], which may wait out a sync pass. A snooze that could not be written posts
         * the reminder again, so it is still there to act on rather than silently gone; one stopped to be
         * handed to [SnoozeJob] does not.
         */
        suspend fun snoozeShown(context: Context, ring: Ring, write: suspend () -> Unit) {
            Notifier.cancel(context, ring.reminderId)
            try {
                write()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Notifier.post(context, ring)
                throw e
            }
        }

        const val FIRE = "com.hazia.factotum.FIRE"
        const val SNOOZE = "com.hazia.factotum.SNOOZE"
        const val SWIPED = "com.hazia.factotum.SWIPED"
        private const val REMINDER = "reminder"
        private const val ITEM = "item"
        private const val AT = "at"
        private const val TITLE = "title"
        private const val KIND = "kind"
        private const val OF = "of"
        private const val SNOOZE_MIN = "snooze_min"

        fun putRing(intent: Intent, ring: Ring): Intent = intent
            .putExtra(REMINDER, ring.reminderId).putExtra(ITEM, ring.itemId).putExtra(AT, ring.at.toString())
            .putExtra(TITLE, ring.title).putExtra(KIND, ring.kind.name).putExtra(OF, ring.of.toString())
            .putExtra(SNOOZE_MIN, ring.snoozeMin)

        fun ringOf(intent: Intent): Ring? {
            val reminder = intent.getStringExtra(REMINDER) ?: return null
            val at = intent.getStringExtra(AT)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: return null
            val kind = AlertKind.entries.firstOrNull { it.name == intent.getStringExtra(KIND) } ?: AlertKind.NOTIFICATION
            val of = intent.getStringExtra(OF)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: at
            return Ring(reminder, intent.getStringExtra(ITEM).orEmpty(), at, intent.getStringExtra(TITLE).orEmpty(), kind, of, snoozeMinOf(intent.getLongExtra(SNOOZE_MIN, 0)))
        }

        /** A ring's snooze length as an intent or a job carried it; one set before lengths, or out of range, snoozes the default (SPEC:R226). */
        fun snoozeMinOf(carried: Long): Long = carried.takeIf { it in SNOOZE_MINUTES } ?: DEFAULT_SNOOZE_MINUTES

        fun snoozeIntent(context: Context, ring: Ring): Intent =
            putRing(Intent(context, AlarmReceiver::class.java).setAction(SNOOZE).setData(android.net.Uri.parse("factotum://snooze/${ring.reminderId}")), ring)

        /** What an alarm's notification sends when it is swiped away; one the app takes down sends nothing. */
        fun swipedIntent(context: Context, ring: Ring): Intent =
            putRing(Intent(context, AlarmReceiver::class.java).setAction(SWIPED).setData(android.net.Uri.parse("factotum://swiped/${ring.reminderId}")), ring)

        /**
         * Snoozes [ring] for its own length from now (SPEC:R226); the snooze syncs and holds for this firing
         * only (SPEC:R57). It names the firing the ring stands for, so snoozing a snoozed alarm snoozes it again.
         */
        suspend fun snooze(data: AndroidDataLayer, ring: Ring, until: LocalDateTime = snoozeUntil(ring.snoozeMin)) {
            data.snooze(ring.reminderId, ring.of, until)
        }

        fun snoozeUntil(minutes: Long, now: Instant = Clock.System.now(), zone: TimeZone = TimeZone.currentSystemDefault()): LocalDateTime =
            AlarmPlan.localFor(now + minutes.minutes, zone)
    }
}

/**
 * Sets the alarms again where Android clears or may have cleared them (SPEC:R60, R207). It is open
 * to the system's broadcasts, so another app could send it one: anything else is ignored.
 */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in RESCHEDULE_ON) return
        val app = context.applicationContext as FactotumApplication
        val done = goAsync()
        finishWithin(app.scope, RECEIVER_BUDGET_MS, done::finish) {
            try {
                Alarms.refresh(context, app.data.await())
            } catch (e: Exception) {
                Log.e("Factotum", "alarm refresh failed after ${intent.action}", e)
            }
        }
    }
}

/**
 * Runs [work] in [scope] and calls [finish] once it ends or after [budget] ms, whichever is first. The
 * data layer may be held through a whole sync pass, and a receiver held past its limit (10 s for a
 * foreground broadcast) is an ANR, which kills the process and that pass with it. Past [budget],
 * [late] is given the work first: by default it goes on, so a firing is still handled once the pass
 * lets go; a snooze hands itself to [SnoozeJob] instead.
 */
internal fun finishWithin(scope: CoroutineScope, budget: Long, finish: () -> Unit, late: (Job) -> Unit = {}, work: suspend () -> Unit) {
    val job = scope.launch { work() }
    scope.launch {
        try {
            if (withTimeoutOrNull(budget) { job.join() } == null) late(job)
        } finally {
            finish()
        }
    }
}

/** How long a receiver holds its broadcast: with the picture's [ReminderPictures.WAIT_MS], under the 10 s limit. */
internal const val RECEIVER_BUDGET_MS = 8_000L

/** The broadcasts [RescheduleReceiver] acts on: the actions its manifest entry names. */
internal val RESCHEDULE_ON = setOf(
    Intent.ACTION_BOOT_COMPLETED,
    Intent.ACTION_MY_PACKAGE_REPLACED,
    Intent.ACTION_TIME_CHANGED,
    Intent.ACTION_TIMEZONE_CHANGED,
    AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
)
