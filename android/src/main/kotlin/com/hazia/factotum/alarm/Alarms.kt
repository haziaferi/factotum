package com.hazia.factotum.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.hazia.factotum.core.habit.dayOf
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.AndroidDataLayer
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * Sets each reminder's next firing with the OS (SPEC:R60): an ALARM through `setAlarmClock`, which
 * rings while the app is dead; a NOTIFICATION through an exact alarm. A refresh runs at each start,
 * after each sync pass, after each firing, and after a reboot, an update, a change of time or zone and
 * a change of the exact-alarm permission (SPEC:R207); it rings once, late, what was missed meanwhile, and lists
 * what was missed too long ago to ring. Before the phone's first unlock it goes by [BeforeUnlock] ([refreshLocked]).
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
     * The most firings set at once, and the most notices: Android refuses an app's 501st alarm with an exception.
     * The soonest are set, and each one that goes off runs a refresh, which sets the next.
     */
    internal const val MOST = 200

    /**
     * Reads the firings and sets them, once what was snoozed before the unlock is written (SPEC:R60). [handled] is a
     * firing the caller has just rung itself, so it is not rung again as missed. [noticeDue] is the upcoming notice whose own alarm has
     * just gone off: it is posted if its firings are still to come (SPEC:R225). It goes by the moment [now], or, with none,
     * by that at which it could read the data: behind a sync pass that is minutes after it was asked for, and an alarm rung
     * late would be some of its length short (SPEC:R262), and one that rang meanwhile would be forgotten and ring again.
     */
    suspend fun refresh(
        context: Context,
        data: AndroidDataLayer,
        handled: Ring? = null,
        now: Instant? = null,
        zone: TimeZone = TimeZone.currentSystemDefault(),
        noticeDue: String? = null,
    ) = lock.withLock {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // A snooze chosen before the unlock had its alarm set by [refreshLocked], which can note it nowhere: one that is no
        // longer to come is taken back with the others ([apply]).
        val locked = BeforeUnlock.snoozed(context).map { it.reminderId }
        if (locked.isNotEmpty()) prefs.edit().putStringSet(SET, prefs.getStringSet(SET, emptySet()).orEmpty() + locked).apply()
        val unwritten = writeSnoozes(context, data)
        // Before anything rings: a sync may have brought another length (SPEC:R262).
        BeforeUnlock.setLength(context, data.get(Settings.ALARM_LENGTH))
        val at = now ?: Clock.System.now()
        val checked = prefs.getString(CHECKED, null)?.let(LocalDateTime::parse)
        val from = AlarmPlan.readFrom(at, zone)
        val until = maxOf(from, at.toLocalDateTime(zone))
        // The first refresh on a device rings nothing late: a fresh install would ring history.
        val missed = if (checked == null) emptyList() else data.missed(after = checked, until = until)
        val plan = AlarmPlan.of(missed + unwritten, data.coming(after = from, through = ahead(from)) + unwritten, at, zone, handled) { BeforeUnlock.rang(context, it) }
        takeDown(context, data, plan.coming, from)
        val pictures = ReminderPictures.ofAll(data, plan.late)
        plan.late.forEach { BeforeUnlock.ring(context, it) { Notifier.post(context, it, pictures[it], now = at) } }
        Notifier.postMissed(context, plan.silent, at, zone)
        BeforeUnlock.forget(context, until)
        Sounding.prune(context)
        val set = plan.upcoming.take(MOST).map { it.reminderId }.toSet()
        BeforeUnlock.keep(context, plan.coming.filter { it.reminderId in set })
        // Kept before the alarms are set: should setting one fail, what has just been listed is not listed again.
        prefs.edit().putString(CHECKED, from.toString()).apply()
        apply(context, plan.upcoming, at)
        notices(context, plan.coming, at, zone, noticeDue, data.get(Settings.DAY_START))
        plan
    }

    /** How far ahead of [from] a refresh reads the firings: further than any notice's lead (SPEC:R225), and as far as [BeforeUnlock] keeps them. */
    private fun ahead(from: LocalDateTime) = LocalDateTime(from.date.plus(BeforeUnlock.DAYS, DateTimeUnit.DAY), from.time)

    /**
     * A refresh before the phone's first unlock since it started (SPEC:R60), when nothing but [BeforeUnlock] can be read:
     * rings each reminder's latest ALARM missed, the phone having been off, and sets each one's next. One missed too long
     * ago is left to the first refresh after the unlock, which lists it, as are NOTIFICATIONs and upcoming notices.
     */
    suspend fun refreshLocked(context: Context, now: Instant = Clock.System.now(), zone: TimeZone = TimeZone.currentSystemDefault()) = lock.withLock {
        val kept = BeforeUnlock.coming(context)
        val gone = kept.filter { it.at.toInstant(zone) <= now }.groupBy { it.reminderId }.values.map { of -> of.maxBy { it.at } }
        val plan = AlarmPlan.of(gone, kept, now, zone) { BeforeUnlock.rang(context, it) }
        plan.late.forEach { BeforeUnlock.ring(context, it) { Notifier.post(context, it, now = now) } }
        setAll(context, plan.upcoming, now)
        plan
    }

    /**
     * Writes each snooze [BeforeUnlock] still holds (SPEC:R57, R60), once, and answers those that could not be written:
     * they are still to ring, and to write at the next refresh. One whose reminder has gone since is dropped with it, and
     * so is one that has ended and rung: it has nothing left to say, and written now it would undo a snooze chosen after
     * it on another device, whose alarm would never ring.
     */
    private suspend fun writeSnoozes(context: Context, data: AndroidDataLayer): List<Ring> = BeforeUnlock.snoozed(context).filterNot { ring ->
        try {
            if (!BeforeUnlock.rang(context, ring)) data.snooze(ring.reminderId, ring.of, ring.at)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalArgumentException) {
            true
        } catch (e: Exception) {
            Log.e("Factotum", "a snooze from before the unlock was not written", e)
            false
        }.also { if (it) BeforeUnlock.written(context, ring) }
    }

    /**
     * Takes down each reminder showing that has nothing left to say (SPEC:R56, R60): its item was done, skipped or
     * deleted, here or on another device, or its firing was snoozed there (SPEC:R57) and rings again among [coming].
     */
    private suspend fun takeDown(context: Context, data: AndroidDataLayer, coming: List<Ring>, now: LocalDateTime) {
        val showing = Notifier.showing(context)
        if (showing.isEmpty()) return
        val answered = data.answered(showing, now)
        for (ring in showing) {
            val snoozed = coming.any { it.reminderId == ring.reminderId && it.of == ring.of && it.at != it.of && it.at > ring.at }
            // Read again: a later firing of the same reminder may have taken its place while the data was read.
            if ((ring.reminderId in answered || snoozed) && Notifier.shows(context, ring)) Notifier.cancel(context, ring.reminderId)
        }
    }

    /**
     * The upcoming notices (SPEC:R225), at each refresh: a notice showing goes once one of its firings is no
     * longer to come (it rang, or its occurrence was skipped, done, Logged or rescheduled, or the firing
     * silenced); the one [due] now is posted once its moment has come; and an exact alarm is set toward the
     * moment of the next of each ([Notices.toSet]; in steps, [Steps]; the soonest [MOST]), beside its firings' own, each set
     * before taken back when its notice is no longer planned. Nothing is posted at a refresh for a moment missed: a notice
     * comes only from its own alarm, at its moment. [upcoming] are the firings of the days ahead, not each reminder's next
     * alone: a notice can be due before the firing ahead of its own has rung, and merged reminders' next firings can be
     * of different occurrences.
     */
    fun notices(context: Context, upcoming: List<Ring>, now: Instant, zone: TimeZone, due: String? = null, dayStart: LocalTime = LocalTime(0, 0)) {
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
        // A step toward the moment wakes the same alarm (Steps): only the moment itself posts. The notice is known by its
        // first firing: a reminder merged into it since it was set is named with the others.
        all.firstOrNull { it.members.first() == due?.substringBefore(',') }?.takeIf { n -> n.moment(zone) <= now && n.first.at.toInstant(zone) > now && n.members.none { it in posted } }?.let { n ->
            Notifier.postNotice(context, n, dayOf(now.toLocalDateTime(zone), dayStart), dayStart)
            posted += n.members
            shown += n.key
        }
        val manager = context.getSystemService(AlarmManager::class.java)
        val set = Notices.toSet(all, now, zone, posted).sortedBy { it.moment(zone) }.take(MOST)
        val before = prefs.getStringSet(NOTICES_SET, emptySet()).orEmpty()
        // One whose moment has just come may be held back by the phone and still on its way ([Steps]): an alarm that rings
        // meanwhile, such as the firing a day before it, leaves it be.
        val onItsWay = all.filter { n -> n.key in before && n.members.none { it in posted } && now - n.moment(zone) in Duration.ZERO..Steps.CLOSE }.map { it.key }
        val setNow = (set.map { it.key } + onItsWay).toSet()
        for (gone in before - setNow) manager.cancel(noticePending(context, gone))
        for (n in set) setExact(manager, Steps.at(n.moment(zone), now), noticePending(context, n.key))
        prefs.edit().putStringSet(POSTED, posted).putStringSet(SHOWN, shown).putStringSet(NOTICES_SET, setNow).apply()
    }

    /**
     * A notice's action (SPEC:R225): the notice goes at once, then "Skip for today", or the day it names, skips the
     * occurrence on every device (SPEC:R71), "Skip this alarm" silences its one firing on every device, and "Later" snoozes the first
     * firing it names from its own time by its reminder's snooze length, as a snooze does (SPEC:R57, R226); the
     * occurrence never moves. The notice is read again from the data, so one whose firings have gone does nothing.
     * One whose read or write fails is put back up, so it is still there to act on rather than silently gone (as R57).
     */
    suspend fun act(
        context: Context,
        data: AndroidDataLayer,
        action: String,
        key: String,
        now: Instant? = null,
        zone: TimeZone = TimeZone.currentSystemDefault(),
    ) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        val shown = notifications.activeNotifications.firstOrNull { it.id == Notifier.noticeId(key) }?.notification
        Notifier.cancelNotice(context, key)
        try {
            val at = now ?: Clock.System.now()
            val from = AlarmPlan.readFrom(at, zone)
            val coming = AlarmPlan.of(emptyList(), data.coming(after = from, through = ahead(from)), at, zone).coming
            val notice = Notices.of(coming).firstOrNull { it.key == key }
            if (notice != null) {
                val first = notice.first
                when (action) {
                    AlarmReceiver.NOTICE_SKIP_TODAY -> first.occurrence?.let { data.skipOccurrence(first.itemId, it) }
                    AlarmReceiver.NOTICE_SKIP_THIS -> data.silence(first.reminderId, first.of)
                    AlarmReceiver.NOTICE_LATER -> data.snooze(first.reminderId, first.of, AlarmPlan.localFor(first.at.toInstant(zone) + first.snoozeMin.minutes, zone))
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

    /** Sets the soonest [MOST] of [upcoming] and cancels every alarm set before for a reminder not among them. */
    fun apply(context: Context, upcoming: List<Ring>, now: Instant = Clock.System.now()) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val before = prefs.getStringSet(SET, emptySet()).orEmpty()
        val soonest = upcoming.sortedBy { it.at }.take(MOST)
        val firing = soonest.map { it.reminderId }.toSet()
        for (gone in before - firing) manager.cancel(pending(context, gone, null))
        setAll(context, soonest, now)
        prefs.edit().putStringSet(SET, firing).apply()
    }

    /**
     * Sets each of [rings]. An alarm clock is set for its time, and tapped in the system's clock or quick settings it
     * opens the app, since it is not ringing yet; an exact alarm in steps toward its time ([Steps]), which the receiver
     * tells from the firing by its time.
     */
    private fun setAll(context: Context, rings: List<Ring>, now: Instant) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val exact = canExact(manager)
        for (ring in rings) {
            val time = ring.at.toInstant(TimeZone.currentSystemDefault())
            val at = time.toEpochMilliseconds()
            val fire = pending(context, ring.reminderId, ring)
            when {
                ring.kind == AlertKind.ALARM && exact ->
                    manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, Notifier.openApp(context, Notifier.id(ring.reminderId))), fire)
                exact -> manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, Steps.at(time, now).toEpochMilliseconds(), fire)
                // Without the permission (Android 12 with exact alarms turned off) it rings late rather
                // than not at all; the app says so at the next start (SPEC:R207).
                else -> manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
            }
        }
    }

    /** Sets [pending] to go off at [at], or late without the permission (SPEC:R207). */
    internal fun setExact(manager: AlarmManager, at: Instant, pending: PendingIntent) {
        if (canExact(manager)) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilliseconds(), pending)
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilliseconds(), pending)
    }

    fun canExact(manager: AlarmManager): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()

    /** One PendingIntent per reminder: setting it again replaces the earlier one. */
    private fun pending(context: Context, reminderId: String, ring: Ring?): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.FIRE).setData(android.net.Uri.parse("factotum://reminder/$reminderId"))
        ring?.let { AlarmReceiver.putRing(intent, it) }
        return PendingIntent.getBroadcast(context, Notifier.id(reminderId), intent, FLAGS)
    }

    internal const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
}
