package com.hazia.factotum.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import com.hazia.factotum.data.Ring
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import org.json.JSONArray
import org.json.JSONObject

/**
 * The alarms that rang and nobody has answered yet (SPEC:R262), each from its notification's posting ([Notifier.post]) to
 * its going ([Notifier.cancel]). The sound is the system's, which repeats it until the notification goes, with the app
 * dead too: so what ends it after the setting's length is an alarm of its own, set beside this record.
 *
 * Android drops both notifications and alarms at a restart, and the notifications at an update, so [restore] brings each
 * back from here as it was. It is kept in [BeforeUnlock]'s storage, as an alarm sounds before the unlock too.
 */
internal object Sounding {
    private const val SOUNDING = "sounding"

    /** LOUD while it sounds, QUIET once swiped away and put back without a sound, OVER once its time was up. */
    private enum class State { LOUD, QUIET, OVER }

    /** [ring] began to sound at [since], and stops at [stop], or never by itself when null. */
    private data class Record(val ring: Ring, val since: Instant, val stop: Instant?, val state: State)

    /** [ring]'s notification was posted, sounding unless [quiet]: it stops after the length the setting gives now, whatever it is changed to since. */
    fun begin(context: Context, ring: Ring, quiet: Boolean, now: Instant) {
        val since = if (quiet) records(context).firstOrNull { it.ring.reminderId == ring.reminderId }?.since ?: now else now
        val record = Record(ring, since, if (quiet) null else BeforeUnlock.length(context)?.let { now + it }, if (quiet) State.QUIET else State.LOUD)
        put(context, record)
        setStop(context, record, now)
    }

    /** [reminderId]'s alarm was answered, or has nothing left to say; false when there was none. */
    fun end(context: Context, reminderId: String): Boolean {
        val ended = BeforeUnlock.change(context) {
            val (gone, left) = records(context).partition { it.ring.reminderId == reminderId }
            if (gone.isNotEmpty()) putRecords(left)
            gone.isNotEmpty()
        }
        if (ended) context.getSystemService(AlarmManager::class.java).cancel(stopping(context, reminderId, null))
        return ended
    }

    /**
     * The alarm that ends [ring]'s sound went off: once its time is up the notification goes, and the ringing screen with
     * it, and a silent one stays that names it and says when it rang. Its item stays open, and it counts as rung (SPEC:R60).
     * An alarm that goes off before that is a step toward it ([Steps]); one for a firing answered since does nothing.
     */
    fun stop(context: Context, ring: Ring, now: Instant = Clock.System.now(), zone: TimeZone = TimeZone.currentSystemDefault()) {
        val record = records(context).firstOrNull { it.ring.reminderId == ring.reminderId && it.ring.of == ring.of && it.ring.at == ring.at && it.state == State.LOUD } ?: return
        val stop = record.stop ?: return
        if (now < stop) setStop(context, record, now) else over(context, record, zone)
    }

    /**
     * After a restart or an update of the app, each alarm nobody had answered as it was: it sounds again for what is left
     * of its time, or, until answered, up to [AlarmPlan.LATEST] after it was due; one whose time was up meanwhile stays
     * named by its silent notification.
     */
    fun restore(context: Context, now: Instant = Clock.System.now(), zone: TimeZone = TimeZone.currentSystemDefault()) {
        val up = Notifier.showing(context).map { it.reminderId }.toSet()
        for (record in records(context)) when {
            record.ring.reminderId in up -> {}
            record.state == State.QUIET -> Notifier.put(context, record.ring, quiet = true)
            record.state == State.LOUD && (if (record.stop != null) now < record.stop else !AlarmPlan.tooLate(record.ring, now, zone)) -> {
                Notifier.put(context, record.ring)
                setStop(context, record, now)
            }
            else -> over(context, record, zone)
        }
    }

    /** Forgets the silent notifications tapped or swiped away since, so a later restart does not bring them back. */
    fun prune(context: Context) {
        val up = Notifier.showing(context).map { it.reminderId }.toSet()
        BeforeUnlock.change(context) { putRecords(records(context).filter { it.state != State.OVER || it.ring.reminderId in up }) }
    }

    private fun over(context: Context, record: Record, zone: TimeZone) {
        // Answered this very moment: nothing is left to say of it.
        if (!end(context, record.ring.reminderId)) return
        Notifier.cancel(context, record.ring.reminderId)
        Notifier.postRang(context, record.ring, record.since, zone)
        put(context, record.copy(stop = null, state = State.OVER))
    }

    /** Sets the alarm that ends [record]'s sound, or takes back the one set, when it sounds until answered. */
    private fun setStop(context: Context, record: Record, now: Instant) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val stop = record.stop ?: return manager.cancel(stopping(context, record.ring.reminderId, null))
        Alarms.setExact(manager, Steps.at(stop, now), stopping(context, record.ring.reminderId, record.ring))
    }

    /** One PendingIntent per reminder, as its firing's. */
    private fun stopping(context: Context, reminderId: String, ring: Ring?): PendingIntent =
        PendingIntent.getBroadcast(context, Notifier.id(reminderId), AlarmReceiver.stopIntent(context, reminderId, ring), Alarms.FLAGS)

    private fun put(context: Context, record: Record) =
        BeforeUnlock.change(context) { putRecords(records(context).filter { it.ring.reminderId != record.ring.reminderId } + record) }

    private fun records(context: Context): List<Record> {
        val kept = JSONArray(BeforeUnlock.prefs(context).getString(SOUNDING, null) ?: return emptyList())
        return (0 until kept.length()).mapNotNull { i ->
            val o = kept.getJSONObject(i)
            val ring = ringOf(o.getJSONObject("ring")) ?: return@mapNotNull null
            val stop = o.optLong("stop").takeIf { it > 0 }?.let(Instant::fromEpochMilliseconds)
            Record(ring, Instant.fromEpochMilliseconds(o.getLong("since")), stop, State.valueOf(o.getString("state")))
        }
    }

    private fun android.content.SharedPreferences.Editor.putRecords(records: List<Record>) {
        putString(SOUNDING, JSONArray(records.map { r ->
            JSONObject().put("ring", ringJson(r.ring)).put("since", r.since.toEpochMilliseconds()).put("stop", r.stop?.toEpochMilliseconds() ?: 0).put("state", r.state.name)
        }).toString())
    }
}
