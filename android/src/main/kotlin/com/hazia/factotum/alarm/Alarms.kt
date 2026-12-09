package com.hazia.factotum.alarm

import android.app.AlarmManager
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
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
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
    private val lock = Mutex()

    /**
     * Reads the firings and sets them. [handled] is a firing the caller has just rung itself, so it,
     * and only it, is not rung again as missed.
     */
    suspend fun refresh(
        context: Context,
        data: AndroidDataLayer,
        handled: Ring? = null,
        now: Instant = Clock.System.now(),
        zone: TimeZone = TimeZone.currentSystemDefault(),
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
        prefs.edit().putString(CHECKED, from.toString()).apply()
        plan
    }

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
