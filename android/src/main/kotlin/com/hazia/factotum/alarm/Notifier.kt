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
import com.hazia.factotum.core.schedule.day
import com.hazia.factotum.core.schedule.weekday
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.Loudness
import com.hazia.factotum.ui.hhmm
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The app's notification channels and the notifications a firing posts (SPEC:R60, R208).
 *
 * - An ALARM posts on the alarm channel, at high importance with the alarm sound, insistent, and
 *   with a full-screen intent to the ringing screen. Where Android shows it as a heads-up instead (the
 *   phone in use, or the full-screen permission off), it offers "Snooze n min" and "Open", and no
 *   Dismiss: dismissing is a slide on the ringing screen (owner, 2026-11-30). Swiped away, as Android 14
 *   and later let even an ongoing one be, it comes back without a sound, so it still waits for an answer.
 *   Unanswered for as long as `alarm_length` says, it gives way to a silent one that says when it rang (SPEC:R262).
 * - The ALARMs missed too long ago to ring are listed in one silent notification (SPEC:R60).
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
    const val MISSED = "missed"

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
        // SPEC:R60, R262: the alarms that did not ring and those that rang with nobody to answer. Name provisional (R07).
        val missed = NotificationChannel(MISSED, "Missed and unanswered alarms", NotificationManager.IMPORTANCE_LOW).apply {
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannels(listOf(alarm, reminders, quiet, sound, popUp, missed))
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

    fun postNotice(context: Context, notice: UpcomingNotice, today: LocalDate, dayStart: LocalTime) {
        context.getSystemService(NotificationManager::class.java).notify(noticeId(notice.key), buildNotice(context, notice, today, dayStart))
    }

    fun cancelNotice(context: Context, key: String) {
        context.getSystemService(NotificationManager::class.java).cancel(noticeId(key))
    }

    /**
     * An upcoming notice (SPEC:R225), posted on the personal day [today]: the item and its firings' times, "Skip for
     * today", or the day's name when the occurrence is on another, "Open" or "Skip this alarm", and "Later"; a tap
     * opens the app. Words provisional (R07) where R225 does not give them.
     */
    fun buildNotice(context: Context, notice: UpcomingNotice, today: LocalDate = notice.first.at.date, dayStart: LocalTime = LocalTime(0, 0)): Notification {
        val open = openApp(context, noticeId(notice.key))
        fun act(action: String) = PendingIntent.getBroadcast(context, noticeId(notice.key), AlarmReceiver.noticeIntent(context, action, notice.key), IMMUTABLE)
        val first = when (notice.action) {
            NoticeAction.SKIP_TODAY -> {
                val skip = Notices.otherDay(notice, today, dayStart)?.let { "Skip ${day(it)}" } ?: "Skip for today"
                Notification.Action.Builder(null, skip, act(AlarmReceiver.NOTICE_SKIP_TODAY)).build()
            }
            NoticeAction.SKIP_THIS -> Notification.Action.Builder(null, "Skip this alarm", act(AlarmReceiver.NOTICE_SKIP_THIS)).build()
            NoticeAction.OPEN -> Notification.Action.Builder(null, "Open", open).build()
        }
        return Notification.Builder(context, channelOf(notice.first.upcoming.loudness))
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(notice.first.title.ifEmpty { "Reminder" })
            .setContentText(Notices.times(notice, today, dayStart))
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

    /**
     * Rings [ring]: posts its notification, which for an ALARM sounds for as long as the setting says (SPEC:R262).
     * [quiet], it makes no sound, does not pop up and opens nothing by itself.
     */
    fun post(context: Context, ring: Ring, picture: Bitmap? = null, quiet: Boolean = false, now: Instant = Clock.System.now()) {
        put(context, ring, picture, quiet)
        // Posted first: nothing that goes wrong with ending its sound keeps an alarm from ringing.
        if (ring.kind == AlertKind.ALARM) Sounding.begin(context, ring, quiet, now) else Sounding.end(context, ring.reminderId)
    }

    /** Puts [ring]'s notification up, and nothing else: [Sounding] brings one back with it, as it was. */
    internal fun put(context: Context, ring: Ring, picture: Bitmap? = null, quiet: Boolean = false) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(id(ring.reminderId), build(context, ring, picture, quiet).apply { extras.putBundle(RING, AlarmReceiver.putRing(Intent(), ring).extras) })
    }

    /**
     * The silent notification an ALARM nobody answered leaves once its time is up (SPEC:R262), in its own place: its name,
     * that it rang, at [since], and its Snooze. A tap opens the app; it can be swiped away. Words provisional (R07).
     */
    internal fun postRang(context: Context, ring: Ring, since: Instant, zone: TimeZone) {
        val rang = since.toLocalDateTime(zone)
        val swiped = PendingIntent.getBroadcast(context, id(ring.reminderId), AlarmReceiver.clearedIntent(context, ring), IMMUTABLE)
        val n = Notification.Builder(context, MISSED)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(ring.title.ifEmpty { "Alarm" })
            .setContentText("Rang at ${rang.time.hhmm()}, ${day(rang.date)}")
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(context, id(ring.reminderId)))
            .setDeleteIntent(swiped)
            .setAutoCancel(true)
            .addAction(snoozing(context, ring))
            .build()
        n.extras.putBundle(RING, AlarmReceiver.putRing(Intent(), ring).extras)
        n.extras.putBoolean(OVER, true)
        context.getSystemService(NotificationManager::class.java).notify(id(ring.reminderId), n)
    }

    /**
     * Lists [missed], the ALARMs missed too long ago to ring (SPEC:R60), with those of the list still up, each reminder's
     * latest, in one silent notification that says when each was due. A tap opens the app.
     */
    fun postMissed(context: Context, missed: List<Ring>, now: Instant, zone: TimeZone) {
        if (missed.isEmpty()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val up = manager.activeNotifications.firstOrNull { it.id == MISSED_ID }?.notification?.extras?.getString(LISTED)
        val all = (ringsOf(up) + missed).groupBy { it.reminderId }.values.map { of -> of.maxBy { it.at } }.sortedBy { it.at }
        val today = now.toLocalDateTime(zone).date
        // Within the week a weekday's name says which day; before it, only the date does.
        val text = "Missed: " + all.joinToString("; ") { r ->
            "${r.title.ifEmpty { "Alarm" }}, ${if (r.at.date.daysUntil(today) < DAYS_A_WEEK) weekday(r.at.date.dayOfWeek) else day(r.at.date)} ${r.at.time.hhmm()}"
        }
        val n = Notification.Builder(context, MISSED)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(openApp(context, MISSED_ID))
            .setAutoCancel(true)
            .build()
        n.extras.putString(LISTED, ringsJson(all))
        manager.notify(MISSED_ID, n)
    }

    /** The list's one notification. */
    internal val MISSED_ID = "missed".hashCode()

    /** What the list names, in its extras, so a later one goes on from it. */
    private const val LISTED = "com.hazia.factotum.missed"

    private const val DAYS_A_WEEK = 7

    /** The reminders whose notification is up, each as the firing it was posted for. */
    fun showing(context: Context): List<Ring> = context.getSystemService(NotificationManager::class.java)
        .activeNotifications.mapNotNull { n -> ringOf(n.notification) }

    /** The ALARMs still waiting for an answer, sounding or swiped away: not those whose time was up (SPEC:R262). */
    fun ringing(context: Context): List<Ring> = context.getSystemService(NotificationManager::class.java)
        .activeNotifications.filterNot { it.notification.extras.getBoolean(OVER) }.mapNotNull { n -> ringOf(n.notification) }.filter { it.kind == AlertKind.ALARM }

    private fun ringOf(n: Notification): Ring? = n.extras.getBundle(RING)?.let { AlarmReceiver.ringOf(Intent().putExtras(it)) }

    /** Whether [ring]'s firing is already up (SPEC:R60). */
    fun shows(context: Context, ring: Ring): Boolean =
        showing(context).any { it.reminderId == ring.reminderId && it.of == ring.of && it.at == ring.at }

    /** The ring a notification was posted for, in its extras. */
    private const val RING = "com.hazia.factotum.ring"

    /** Marks the notification of an alarm whose time was up. */
    private const val OVER = "com.hazia.factotum.over"

    private val down = MutableSharedFlow<String>(extraBufferCapacity = 64)

    /** Each reminder whose notification the app takes down, so the ringing screen leaves an alarm answered elsewhere. */
    val takenDown: SharedFlow<String> get() = down

    fun cancel(context: Context, reminderId: String) {
        context.getSystemService(NotificationManager::class.java).cancel(id(reminderId))
        Sounding.end(context, reminderId)
        down.tryEmit(reminderId)
    }

    fun build(context: Context, ring: Ring, picture: Bitmap? = null, quiet: Boolean = false): Notification = when (ring.kind) {
        AlertKind.ALARM -> {
            val ringing = PendingIntent.getActivity(context, id(ring.reminderId), RingingActivity.intent(context, ring), IMMUTABLE)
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
                .addAction(snoozing(context, ring))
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

    /** "Snooze n min", by the reminder's own length (SPEC:R226). */
    private fun snoozing(context: Context, ring: Ring): Notification.Action {
        val snooze = PendingIntent.getBroadcast(context, id(ring.reminderId), AlarmReceiver.snoozeIntent(context, ring), IMMUTABLE)
        return Notification.Action.Builder(null, "Snooze ${ring.snoozeMin} min", snooze).build()
    }

    private const val QUIET = "quiet"

    /** The item's picture, shown small when folded and whole when the notification opens. */
    private fun Notification.Builder.picture(picture: Bitmap?): Notification.Builder =
        if (picture == null) this else setLargeIcon(picture).setStyle(Notification.BigPictureStyle().bigPicture(picture).bigLargeIcon(null as Bitmap?))

    private const val IMMUTABLE = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
}
