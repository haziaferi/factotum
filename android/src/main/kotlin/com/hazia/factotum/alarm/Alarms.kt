package com.hazia.factotum.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.hazia.factotum.data.AndroidDataLayer
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * Sets each reminder's next firing with the OS (SPEC:R60): an ALARM through `setAlarmClock`, which
 * rings while the app is dead; a NOTIFICATION through an exact alarm. A refresh runs at each start,
 * after each sync pass, after each firing, and after a reboot, an update, a change of time or zone and
 * a change of the exact-alarm permission (SPEC:R207); it rings once, late, what was missed meanwhile.
 *
 * What was set, and up to when the firings were read, is kept in this device's own `alarms` prefs:
 * scheduler bookkeeping, never synced and never backed up (SPEC:R36, requirement 1; R214).
 */
object Alarms {
    private const val PREFS = "alarms"
    private const val CHECKED = "checked_until"
    private const val SET = "set"
    private const val NOTICES_SET = "notices_set"
    private const val POSTED = "notices_posted"
    private const val SHOWN = "notices_shown"
    private val lock = Mutex()

    /**
     * Reads the firings and sets them. [handled] is a firing the caller has just rung itself, so it,
     * and only it, is not rung again as missed. [noticeDue] is the upcoming notice whose own alarm has
     * just gone off: it is posted if its firings are still to come (SPEC:R225).
     */
    suspend fun refresh(
        context: Context,
        data: AndroidDataLayer,
        handled: Ring? = null,
        now: Instant = Clock.System.now(),
        zone: TimeZone = TimeZone.currentSystemDefault(),
        noticeDue: String? = null,
    ) = lock.withLock {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val checked = prefs.getString(CHECKED, null)?.let(LocalDateTime::parse)
        // The first refresh on a device rings nothing late: a fresh install would ring history.
        val missed = if (checked == null) emptyList() else data.firings(after = checked)
        val from = AlarmPlan.readFrom(now, zone)
        val plan = AlarmPlan.of(missed, data.firings(after = from), now, zone, handled)
        val pictures = ReminderPictures.ofAll(data, plan.late)
        plan.late.forEach { Notifier.post(context, it, pictures[it]) }
        apply(context, plan.upcoming)
        notices(context, plan.upcoming, now, zone, noticeDue)
        prefs.edit().putString(CHECKED, from.toString()).apply()
        plan
    }

    /**
     * The upcoming notices (SPEC:R225), at each refresh: a notice showing goes once one of its firings is no
     * longer to come (it rang, or its occurrence was skipped, done, Logged or rescheduled, or the firing
     * silenced); the one [due] now is posted once its moment has come; and an exact alarm is set toward each
     * notice's moment still to come (in steps, [Notices.wakeAt]), beside its firings' own, each set before taken
     * back when its notice is no longer planned. Nothing is posted at a refresh for a moment missed: a notice
     * comes only from its own alarm, at its moment.
     */
    fun notices(context: Context, upcoming: List<Ring>, now: Instant, zone: TimeZone, due: String? = null) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val all = Notices.of(upcoming)
        val live = upcoming.map(::member).toSet()
        // A firing posted for is kept a day past it, so a skip undone or a snooze does not bring its notice back.
        val keep = now.toLocalDateTime(zone).let { LocalDateTime(it.date.plus(-1, DateTimeUnit.DAY), it.time) }
        val posted = prefs.getStringSet(POSTED, emptySet()).orEmpty().filter { firingOf(it)?.let { at -> at >= keep } ?: false }.toMutableSet()
        val shown = prefs.getStringSet(SHOWN, emptySet()).orEmpty().toMutableSet()
        for (key in shown.toList()) {
            if (key.split(",").any { it !in live }) {
                Notifier.cancelNotice(context, key)
                shown -= key
            }
        }
        // A step toward the moment wakes the same alarm (Notices.wakeAt): only the moment itself posts.
        all.firstOrNull { it.key == due }?.takeIf { n -> n.moment(zone) <= now && n.first.at.toInstant(zone) > now && n.members.none { it in posted } }?.let { n ->
            Notifier.postNotice(context, n)
            posted += n.members
            shown += n.key
        }
        val manager = context.getSystemService(AlarmManager::class.java)
        val set = Notices.toSet(all, now, zone, posted)
        for (gone in prefs.getStringSet(NOTICES_SET, emptySet()).orEmpty() - set.map { it.key }.toSet()) manager.cancel(noticePending(context, gone))
        val exact = canExact(manager)
        // Before Android 12 an app's alarms that go off while idle are spaced (12 minutes on a OnePlus 6T in deep
        // Doze), which steps a minute apart would run into: there the moment is asked for at once (the 6T kept it exact).
        val stepped = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        for (n in set) {
            val at = (if (stepped) Notices.wakeAt(n.moment(zone), now) else n.moment(zone)).toEpochMilliseconds()
            if (exact) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, noticePending(context, n.key))
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, noticePending(context, n.key))
        }
        prefs.edit().putStringSet(POSTED, posted).putStringSet(SHOWN, shown).putStringSet(NOTICES_SET, set.map { it.key }.toSet()).apply()
    }

    /**
     * A notice's action (SPEC:R225): the notice goes at once, then "Skip for today" skips the occurrence on every
     * device (SPEC:R71), "Skip this alarm" silences its one firing on every device, and "Later" snoozes the first
     * firing it names from its own time by its reminder's snooze length, as a snooze does (SPEC:R57, R226); the
     * occurrence never moves. The notice is read again from the data, so one whose firings have gone does nothing.
     * One whose read or write fails is put back up, so it is still there to act on rather than silently gone (as R57).
     */
    suspend fun act(
        context: Context,
        data: AndroidDataLayer,
        action: String,
        key: String,
        now: Instant = Clock.System.now(),
        zone: TimeZone = TimeZone.currentSystemDefault(),
    ) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        val shown = notifications.activeNotifications.firstOrNull { it.id == Notifier.noticeId(key) }?.notification
        Notifier.cancelNotice(context, key)
        try {
            val upcoming = AlarmPlan.of(emptyList(), data.firings(after = AlarmPlan.readFrom(now, zone)), now, zone).upcoming
            val notice = Notices.of(upcoming).firstOrNull { it.key == key }
            if (notice != null) {
                val first = notice.first
                when (action) {
                    AlarmReceiver.NOTICE_SKIP_TODAY -> first.occurrence?.let { data.skipOccurrence(first.itemId, it) }
                    AlarmReceiver.NOTICE_SKIP_THIS -> data.silence(first.reminderId, first.of)
                    AlarmReceiver.NOTICE_LATER -> data.snooze(first.reminderId, first.of, (first.at.toInstant(zone) + first.snoozeMin.minutes).toLocalDateTime(zone))
                }
            }
        } catch (e: Throwable) {
            // A cancellation too, unlike a snooze's (R57): no job takes a notice's action over, and a closed database cancels.
            shown?.let { notifications.notify(Notifier.noticeId(key), it) }
            throw e
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putStringSet(SHOWN, prefs.getStringSet(SHOWN, emptySet()).orEmpty() - key).apply()
        refresh(context, data, now = now, zone = zone)
    }

    /** The firing a notice's member names, "reminder@firing" (see [member]). */
    private fun firingOf(member: String): LocalDateTime? = runCatching { LocalDateTime.parse(member.substringAfter('@')) }.getOrNull()

    /** One PendingIntent per notice, named by its key: setting it again replaces the earlier one. */
    private fun noticePending(context: Context, key: String): PendingIntent =
        PendingIntent.getBroadcast(context, Notifier.noticeId(key), AlarmReceiver.noticeIntent(context, AlarmReceiver.NOTICE, key), FLAGS)

    /** Sets [upcoming] and cancels every alarm set before for a reminder that no longer fires. */
    fun apply(context: Context, upcoming: List<Ring>) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val before = prefs.getStringSet(SET, emptySet()).orEmpty()
        val now = upcoming.map { it.reminderId }.toSet()
        for (gone in before - now) manager.cancel(pending(context, gone, null))
        val exact = canExact(manager)
        for (ring in upcoming) {
            val at = ring.at.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
            val fire = pending(context, ring.reminderId, ring)
            when {
                ring.kind == AlertKind.ALARM && exact -> {
                    val show = PendingIntent.getActivity(context, Notifier.id(ring.reminderId), RingingActivity.intent(context, ring), FLAGS)
                    manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), fire)
                }
                exact -> manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
                // Without the permission (Android 12 with exact alarms turned off) it rings late rather
                // than not at all; the app says so at the next start (SPEC:R207).
                else -> manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
            }
        }
        prefs.edit().putStringSet(SET, now).apply()
    }

    fun canExact(manager: AlarmManager): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()

    /** One PendingIntent per reminder: setting it again replaces the earlier one. */
    private fun pending(context: Context, reminderId: String, ring: Ring?): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.FIRE).setData(android.net.Uri.parse("factotum://reminder/$reminderId"))
        ring?.let { AlarmReceiver.putRing(intent, it) }
        return PendingIntent.getBroadcast(context, Notifier.id(reminderId), intent, FLAGS)
    }

    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun localNow(): LocalDateTime = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
}
