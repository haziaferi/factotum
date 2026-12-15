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
import com.hazia.factotum.data.reminder.Loudness

/**
 * The app's notification channels and the notifications a firing posts (SPEC:R60, R208).
 *
 * - An ALARM posts on the alarm channel, at high importance with the alarm sound, insistent, and
 *   with a full-screen intent to the ringing screen. Where Android shows it as a heads-up instead (the
 *   phone in use, or the full-screen permission off), it offers "Snooze 10 min" and "Open", and no
 *   Dismiss: dismissing is a slide on the ringing screen (owner, 2026-11-30).
 * - A NOTIFICATION posts on the reminders channel and opens the app.
 * - Either shows the item's picture, when its reminders show one (SPEC:R220), as a big picture.
 * - An upcoming notice (SPEC:R225) posts on the channel of its loudness, ahead of the firing.
 */
object Notifier {
    const val ALARMS = "alarms"
    const val REMINDERS = "reminders"
    const val UPCOMING_QUIET = "upcoming_quiet"
    const val UPCOMING_SOUND = "upcoming_sound"
    const val UPCOMING_POP_UP = "upcoming_pop_up"

    /** A channel earlier versions made for notices nothing posted; deleted so it leaves the system settings. */
    private const val UNUSED_NOTICES = "notices"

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
        // SPEC:R225: one channel per loudness, since a channel's importance is fixed once made. Names provisional (R07).
        val quiet = NotificationChannel(UPCOMING_QUIET, "Upcoming, quiet", NotificationManager.IMPORTANCE_LOW).apply {
            setSound(null, null)
            enableVibration(false)
        }
        val sound = NotificationChannel(UPCOMING_SOUND, "Upcoming, with sound", NotificationManager.IMPORTANCE_DEFAULT).apply { enableVibration(true) }
        val popUp = NotificationChannel(UPCOMING_POP_UP, "Upcoming, pop-up", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) }
        manager.createNotificationChannels(listOf(alarm, reminders, quiet, sound, popUp))
        manager.deleteNotificationChannel(UNUSED_NOTICES)
    }

    /** The channel a notice of [loudness] posts on (SPEC:R225). */
    fun channelOf(loudness: Loudness): String = when (loudness) {
        Loudness.QUIET -> UPCOMING_QUIET
        Loudness.SOUND -> UPCOMING_SOUND
        Loudness.POP_UP -> UPCOMING_POP_UP
    }

    /** One notification per notice, apart from its firings' own. */
    fun noticeId(key: String) = "notice:$key".hashCode()

    fun postNotice(context: Context, notice: UpcomingNotice) {
        context.getSystemService(NotificationManager::class.java).notify(noticeId(notice.key), buildNotice(context, notice))
    }

    fun cancelNotice(context: Context, key: String) {
        context.getSystemService(NotificationManager::class.java).cancel(noticeId(key))
    }

    /**
     * An upcoming notice (SPEC:R225): the item and its firings' times, "Skip for today", "Open" or "Skip this
     * alarm", and "Later"; a tap opens the app. Words provisional (R07) where R225 does not give them.
     */
    fun buildNotice(context: Context, notice: UpcomingNotice): Notification {
        val open = PendingIntent.getActivity(
            context, noticeId(notice.key),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), IMMUTABLE,
        )
        fun act(action: String) = PendingIntent.getBroadcast(context, noticeId(notice.key), AlarmReceiver.noticeIntent(context, action, notice.key), IMMUTABLE)
        val first = when (notice.action) {
            NoticeAction.SKIP_TODAY -> Notification.Action.Builder(null, "Skip for today", act(AlarmReceiver.NOTICE_SKIP_TODAY)).build()
            NoticeAction.SKIP_THIS -> Notification.Action.Builder(null, "Skip this alarm", act(AlarmReceiver.NOTICE_SKIP_THIS)).build()
            NoticeAction.OPEN -> Notification.Action.Builder(null, "Open", open).build()
        }
        return Notification.Builder(context, channelOf(notice.first.upcoming.loudness))
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(notice.first.title.ifEmpty { "Reminder" })
            .setContentText(Notices.times(notice))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(open)
            .addAction(first)
            .addAction(Notification.Action.Builder(null, "Later", act(AlarmReceiver.NOTICE_LATER)).build())
            .build()
    }

    /** One notification per reminder: a later firing of the same reminder replaces it. */
    fun id(reminderId: String) = reminderId.hashCode()

    fun post(context: Context, ring: Ring, picture: Bitmap? = null) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(id(ring.reminderId), build(context, ring, picture).apply { extras.putString(FIRING, firing(ring)) })
    }

    /**
     * Whether [ring]'s firing is already up (SPEC:R60): a refresh rang it late while its own alarm, held back by
     * the phone, was still on its way. That alarm then posts nothing, so the reminder does not sound twice.
     */
    fun shows(context: Context, ring: Ring): Boolean = context.getSystemService(NotificationManager::class.java)
        .activeNotifications.any { it.id == id(ring.reminderId) && it.notification.extras.getString(FIRING) == firing(ring) }

    /** A firing as its notification names it: the one it stands for and when it rings, so a snooze's is its own. */
    private fun firing(ring: Ring) = "${ring.reminderId}@${ring.of}@${ring.at}"

    private const val FIRING = "com.hazia.factotum.firing"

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
                .addAction(Notification.Action.Builder(null, "Snooze ${ring.snoozeMin} min", snooze).build())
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

    private const val IMMUTABLE = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
}
