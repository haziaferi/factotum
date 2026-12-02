package com.hazia.factotum.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.RingtoneManager
import com.hazia.factotum.MainActivity
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind

/**
 * The app's notification channels and the notifications a firing posts (SPEC:R60, R208).
 *
 * - An ALARM posts on the alarm channel, at high importance with the alarm sound, insistent, and
 *   with a full-screen intent to the ringing screen. Where Android shows it as a heads-up instead (the
 *   phone in use, or the full-screen permission off), it offers "Snooze 10 min" and "Open", and no
 *   Dismiss: dismissing is a slide on the ringing screen (owner, 2026-11-30).
 * - A NOTIFICATION posts on the reminders channel and opens the app.
 * - Either shows the item's picture, when its reminders show one (SPEC:R220), as a big picture.
 */
object Notifier {
    const val ALARMS = "alarms"
    const val REMINDERS = "reminders"
    const val NOTICES = "notices"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val alarm = NotificationChannel(ALARMS, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            enableVibration(true)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val reminders = NotificationChannel(REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH)
        val notices = NotificationChannel(NOTICES, "Notices", NotificationManager.IMPORTANCE_DEFAULT)
        manager.createNotificationChannels(listOf(alarm, reminders, notices))
    }

    /** One notification per reminder: a later firing of the same reminder replaces it. */
    fun id(reminderId: String) = reminderId.hashCode()

    fun post(context: Context, ring: Ring, picture: Bitmap? = null) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(id(ring.reminderId), build(context, ring, picture))
    }

    fun cancel(context: Context, reminderId: String) {
        context.getSystemService(NotificationManager::class.java).cancel(id(reminderId))
    }

    fun build(context: Context, ring: Ring, picture: Bitmap? = null): Notification = when (ring.kind) {
        AlertKind.ALARM -> {
            val ringing = PendingIntent.getActivity(context, id(ring.reminderId), RingingActivity.intent(context, ring), IMMUTABLE)
            val snooze = PendingIntent.getBroadcast(context, id(ring.reminderId), AlarmReceiver.snoozeIntent(context, ring), IMMUTABLE)
            Notification.Builder(context, ALARMS)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(ring.title.ifEmpty { "Alarm" })
                .setContentText(ring.at.time.toString())
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setFullScreenIntent(ringing, true)
                .setContentIntent(ringing)
                .setOngoing(true)
                .addAction(Notification.Action.Builder(null, "Snooze $SNOOZE_MINUTES min", snooze).build())
                .addAction(Notification.Action.Builder(null, "Open", ringing).build())
                .picture(picture)
                .build()
                .apply { flags = flags or Notification.FLAG_INSISTENT }
        }
        AlertKind.NOTIFICATION -> {
            val open = PendingIntent.getActivity(
                context, id(ring.reminderId),
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), IMMUTABLE,
            )
            Notification.Builder(context, REMINDERS)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(ring.title.ifEmpty { "Reminder" })
                .setContentText(ring.at.time.toString())
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(open)
                .setAutoCancel(true)
                .picture(picture)
                .build()
        }
    }

    /** The item's picture, shown small when folded and whole when the notification opens. */
    private fun Notification.Builder.picture(picture: Bitmap?): Notification.Builder =
        if (picture == null) this else setLargeIcon(picture).setStyle(Notification.BigPictureStyle().bigPicture(picture).bigLargeIcon(null as Bitmap?))

    /** A notice the app gives about itself (R61's force-stop), on its own quiet channel. */
    fun notice(context: Context, id: Int, title: String, text: String) {
        val open = PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), IMMUTABLE)
        val n = Notification.Builder(context, NOTICES)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, n)
    }

    private const val IMMUTABLE = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
}
