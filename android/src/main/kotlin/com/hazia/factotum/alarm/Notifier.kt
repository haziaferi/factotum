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
import com.hazia.factotum.ui.hhmm
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * The app's notification channels and the notifications a firing posts (SPEC:R60, R208).
 *
 * - An ALARM posts on the alarm channel, at high importance with the alarm sound, insistent, and
 *   with a full-screen intent to the ringing screen. Where Android shows it as a heads-up instead (the
 *   phone in use, or the full-screen permission off), it offers "Snooze n min" and "Open", and no
 *   Dismiss: dismissing is a slide on the ringing screen (owner, 2026-11-30). Swiped away, as Android 14
 *   and later let even an ongoing one be, it comes back without a sound, so it still waits for an answer.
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
        val open = openApp(context, noticeId(notice.key))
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

    /**
     * Opens the app as it was left. Without SINGLE_TOP, Android would end the running activity and start another
     * with nothing kept, the screen open and what was being typed included.
     */
    fun appIntent(context: Context): Intent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun openApp(context: Context, code: Int): PendingIntent = PendingIntent.getActivity(context, code, appIntent(context), IMMUTABLE)

    /** One notification per reminder: a later firing of the same reminder replaces it. */
    fun id(reminderId: String) = reminderId.hashCode()

    /** Posts [ring]'s notification; [quiet], it makes no sound, does not pop up and opens nothing by itself. */
    fun post(context: Context, ring: Ring, picture: Bitmap? = null, quiet: Boolean = false) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(id(ring.reminderId), build(context, ring, picture, quiet).apply { extras.putBundle(RING, AlarmReceiver.putRing(Intent(), ring).extras) })
    }

    /** The reminders whose notification is up, each as the firing it was posted for. */
    fun showing(context: Context): List<Ring> = context.getSystemService(NotificationManager::class.java)
        .activeNotifications.mapNotNull { n -> n.notification.extras.getBundle(RING)?.let { AlarmReceiver.ringOf(Intent().putExtras(it)) } }

    /**
     * Whether [ring]'s firing is already up (SPEC:R60): a refresh rang it late while its own alarm, held back by
     * the phone, was still on its way. That alarm then posts nothing, so the reminder does not sound twice.
     */
    fun shows(context: Context, ring: Ring): Boolean =
        showing(context).any { it.reminderId == ring.reminderId && it.of == ring.of && it.at == ring.at }

    /** The ring a notification was posted for, in its extras. */
    private const val RING = "com.hazia.factotum.ring"

    private val down = MutableSharedFlow<String>(extraBufferCapacity = 64)

    /** Each reminder whose notification the app takes down, so the ringing screen leaves an alarm answered elsewhere. */
    val takenDown: SharedFlow<String> get() = down

    fun cancel(context: Context, reminderId: String) {
        context.getSystemService(NotificationManager::class.java).cancel(id(reminderId))
        down.tryEmit(reminderId)
    }

    fun build(context: Context, ring: Ring, picture: Bitmap? = null, quiet: Boolean = false): Notification = when (ring.kind) {
        AlertKind.ALARM -> {
            val ringing = PendingIntent.getActivity(context, id(ring.reminderId), RingingActivity.intent(context, ring), IMMUTABLE)
            val snooze = PendingIntent.getBroadcast(context, id(ring.reminderId), AlarmReceiver.snoozeIntent(context, ring), IMMUTABLE)
            val swiped = PendingIntent.getBroadcast(context, id(ring.reminderId), AlarmReceiver.swipedIntent(context, ring), IMMUTABLE)
            Notification.Builder(context, ALARMS)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(ring.title.ifEmpty { "Alarm" })
                .setContentText(ring.at.time.hhmm())
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(ringing)
                .setDeleteIntent(swiped)
                .setOngoing(true)
                .addAction(Notification.Action.Builder(null, "Snooze ${ring.snoozeMin} min", snooze).build())
                .addAction(Notification.Action.Builder(null, "Open", ringing).build())
                .picture(picture)
                // A group whose summary alone alerts, and which has none, is Android's way to post on a loud channel without a sound.
                .apply { if (quiet) setGroup(QUIET).setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY) else setFullScreenIntent(ringing, true) }
                .build()
                .apply { if (!quiet) flags = flags or Notification.FLAG_INSISTENT }
        }
        AlertKind.NOTIFICATION -> Notification.Builder(context, REMINDERS)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(ring.title.ifEmpty { "Reminder" })
            .setContentText(ring.at.time.hhmm())
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(openApp(context, id(ring.reminderId)))
            .setAutoCancel(true)
            .picture(picture)
            .build()
    }

    private const val QUIET = "quiet"

    /** The item's picture, shown small when folded and whole when the notification opens. */
    private fun Notification.Builder.picture(picture: Bitmap?): Notification.Builder =
        if (picture == null) this else setLargeIcon(picture).setStyle(Notification.BigPictureStyle().bigPicture(picture).bigLargeIcon(null as Bitmap?))

    private const val IMMUTABLE = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
}
