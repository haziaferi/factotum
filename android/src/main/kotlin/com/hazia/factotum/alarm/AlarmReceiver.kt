package com.hazia.factotum.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.hazia.factotum.FactotumApplication
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * A reminder's alarm going off (SPEC:R60): posts its notification, then sets the next firings. Also
 * the alarm notification's "Snooze 10 min".
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val ring = ringOf(intent) ?: return
        val app = context.applicationContext as FactotumApplication
        val done = goAsync()
        if (intent.action == SNOOZE) Notifier.cancel(context, ring.reminderId)
        app.scope.launch {
            try {
                // With the item's picture (SPEC:R220), waiting a moment at most for it: it rings without one rather than late.
                if (intent.action == FIRE) Notifier.post(context, ring, ReminderPictures.of(app.data, ring.itemId, ReminderPictures.NOTIFICATION_EDGE))
                val data = app.data.await()
                if (intent.action == SNOOZE) snooze(data, ring)
                Alarms.refresh(context, data, handled = ring)
            } catch (e: Exception) {
                Log.e("Factotum", "alarm refresh failed", e)
            } finally {
                done.finish()
            }
        }
    }

    companion object {
        const val FIRE = "com.hazia.factotum.FIRE"
        const val SNOOZE = "com.hazia.factotum.SNOOZE"
        private const val REMINDER = "reminder"
        private const val ITEM = "item"
        private const val AT = "at"
        private const val TITLE = "title"
        private const val KIND = "kind"
        private const val OF = "of"

        fun putRing(intent: Intent, ring: Ring): Intent = intent
            .putExtra(REMINDER, ring.reminderId).putExtra(ITEM, ring.itemId).putExtra(AT, ring.at.toString())
            .putExtra(TITLE, ring.title).putExtra(KIND, ring.kind.name).putExtra(OF, ring.of.toString())

        fun ringOf(intent: Intent): Ring? {
            val reminder = intent.getStringExtra(REMINDER) ?: return null
            val at = intent.getStringExtra(AT)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: return null
            val kind = AlertKind.entries.firstOrNull { it.name == intent.getStringExtra(KIND) } ?: AlertKind.NOTIFICATION
            val of = intent.getStringExtra(OF)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: at
            return Ring(reminder, intent.getStringExtra(ITEM).orEmpty(), at, intent.getStringExtra(TITLE).orEmpty(), kind, of)
        }

        fun snoozeIntent(context: Context, ring: Ring): Intent =
            putRing(Intent(context, AlarmReceiver::class.java).setAction(SNOOZE).setData(android.net.Uri.parse("factotum://snooze/${ring.reminderId}")), ring)

        /**
         * Snoozes [ring] for [SNOOZE_MINUTES] from now; the snooze syncs and holds for this firing only
         * (SPEC:R57). It names the firing the ring stands for, so snoozing a snoozed alarm snoozes it again.
         */
        suspend fun snooze(data: com.hazia.factotum.data.AndroidDataLayer, ring: Ring) {
            val zone = TimeZone.currentSystemDefault()
            val until = Alarms.localNow().toInstant(zone).plus(SNOOZE_MINUTES, DateTimeUnit.MINUTE).toLocalDateTime(zone)
            data.snooze(ring.reminderId, ring.of, until)
        }
    }
}

/** Sets the alarms again where Android clears or may have cleared them (SPEC:R60, R207). */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as FactotumApplication
        val done = goAsync()
        app.scope.launch {
            try {
                Alarms.refresh(context, app.data.await())
            } catch (e: Exception) {
                Log.e("Factotum", "alarm refresh failed after ${intent.action}", e)
            } finally {
                done.finish()
            }
        }
    }
}
