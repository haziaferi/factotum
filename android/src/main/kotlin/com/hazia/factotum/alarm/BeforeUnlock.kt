package com.hazia.factotum.alarm

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.json.JSONArray
import org.json.JSONObject

/**
 * What ringing needs while the phone has not been unlocked since it started (SPEC:R60): until then the app's own files,
 * the database and the preferences among them, are sealed, and only device-protected storage can be read. Here are the
 * ALARMs to come, as the last refresh read them, how long an alarm sounds (SPEC:R262), which firings have rung, the
 * snoozes still to be written, and the alarms nobody has answered yet ([Sounding]).
 *
 * The names in it can be read without the unlock code, which the owner accepts (SPEC:R60); it stays on this device
 * (SPEC:R19) and out of every backup (SPEC:R214).
 */
internal object BeforeUnlock {
    private const val PREFS = "before_unlock"
    private const val COMING = "coming"
    private const val LENGTH = "alarm_length"
    private const val RANG = "rang"
    private const val SNOOZED = "snoozed"

    /** How far ahead the firings are kept, so a phone left locked rings on: this many days, and each reminder's first one beyond. */
    const val DAYS = 7

    /** Whether the phone has been unlocked since it started, so the app's own files can be read. */
    fun unlocked(context: Context): Boolean = context.getSystemService(UserManager::class.java).isUserUnlocked

    fun prefs(context: Context): SharedPreferences = context.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Changes the store in one step: receivers, a refresh and the ringing screen all write it. */
    fun <T> change(context: Context, work: SharedPreferences.Editor.(SharedPreferences) -> T): T = synchronized(this) {
        val prefs = prefs(context)
        val edit = prefs.edit()
        edit.work(prefs).also { edit.apply() }
    }

    /**
     * Keeps the ALARMs among [coming], soonest first, in place of those kept before, so what is over goes: each
     * reminder's next one, then the others, [Alarms.MOST] in all.
     */
    fun keep(context: Context, coming: List<Ring>): Unit = change(context) {
        val alarms = coming.filter { it.kind == AlertKind.ALARM }
        val next = alarms.distinctBy { it.reminderId }
        putString(COMING, ringsJson((next + (alarms - next.toSet())).take(Alarms.MOST)))
    }

    /** The ALARMs kept, each one's snooze still to be written in it too, soonest first; a NOTIFICATION's waits for the unlock. */
    fun coming(context: Context): List<Ring> =
        (ringsOf(prefs(context).getString(COMING, null)) + snoozed(context).filter { it.kind == AlertKind.ALARM }).sortedBy { it.at }

    /** How long an alarm sounds unanswered, null for until it is answered (SPEC:R262): the setting, as the last refresh read it. */
    fun length(context: Context): Duration? = prefs(context).getInt(LENGTH, 0).takeIf { it > 0 }?.minutes

    fun setLength(context: Context, minutes: Int): Unit = change(context) { putInt(LENGTH, minutes) }

    /**
     * Rings [ring]'s firing with [post], unless it has rung already: its own alarm, a refresh and a start before the unlock
     * can each find it due, and only the first of them rings it (SPEC:R60). One that could not be posted has not rung, so
     * the next refresh finds it missed.
     */
    fun ring(context: Context, ring: Ring, post: () -> Unit) {
        val name = nameOf(ring)
        val first = change(context) { prefs -> (name !in rung(prefs)).also { if (it) putStringSet(RANG, rung(prefs) + name) } }
        if (!first) return
        try {
            post()
        } catch (e: Throwable) {
            val up = runCatching { Notifier.shows(context, ring) }.getOrDefault(false)
            if (!up) change(context) { prefs -> putStringSet(RANG, rung(prefs) - name) }
            throw e
        }
    }

    fun rang(context: Context, ring: Ring): Boolean = nameOf(ring) in rung(prefs(context))

    private fun rung(prefs: SharedPreferences): Set<String> = prefs.getStringSet(RANG, emptySet()).orEmpty()

    /**
     * Forgets the firings that rang more than a day before [now], which nothing reads again, and those after it: a clock
     * set back or a flight west makes their times come again, and then they ring again.
     */
    fun forget(context: Context, now: LocalDateTime): Unit = change(context) { prefs ->
        // By the clock's face, as firings are named. A clock put right by some seconds is not one set back.
        val lately = now.toInstant(TimeZone.UTC).let { it - 1.days..it + 1.minutes }
        putStringSet(RANG, rung(prefs).filter { name -> timeOf(name)?.let { it.toInstant(TimeZone.UTC) in lately } ?: false }.toSet())
    }

    /**
     * Keeps the snooze of [ring] until [until], chosen before the unlock, or after it and not written in time
     * ([AlarmReceiver.handOff]): it holds here at once, and the first refresh that can write it does (SPEC:R57, R60).
     */
    fun snooze(context: Context, ring: Ring, until: LocalDateTime): Unit = change(context) { prefs ->
        val others = ringsOf(prefs.getString(SNOOZED, null)).filter { it.reminderId != ring.reminderId }
        putString(SNOOZED, ringsJson(others + ring.copy(at = until)))
    }

    /** The snoozes not written yet, each as it rings when it ends. */
    fun snoozed(context: Context): List<Ring> = ringsOf(prefs(context).getString(SNOOZED, null))

    /** [snooze] is written: it is the data's from here on. One chosen since for the same reminder stays. */
    fun written(context: Context, snooze: Ring): Unit = change(context) { prefs ->
        putString(SNOOZED, ringsJson(ringsOf(prefs.getString(SNOOZED, null)) - snooze))
    }

    /** [reminderId]'s snooze, if one is still to be written, is not wanted any more: a later one takes its place. */
    fun drop(context: Context, reminderId: String): Unit = change(context) { prefs ->
        putString(SNOOZED, ringsJson(ringsOf(prefs.getString(SNOOZED, null)).filter { it.reminderId != reminderId }))
    }

    /** A firing's name in the record of those that rang: a snoozed one rings again at its own time. */
    private fun nameOf(ring: Ring) = "${ring.reminderId}@${ring.of}@${ring.at}"

    private fun timeOf(name: String): LocalDateTime? = runCatching { LocalDateTime.parse(name.substringAfterLast('@')) }.getOrNull()
}

/** [rings] as text, with what ringing them needs and no more. */
internal fun ringsJson(rings: List<Ring>): String = JSONArray(rings.map(::ringJson)).toString()

internal fun ringsOf(text: String?): List<Ring> = text?.let(::JSONArray)?.let { a -> (0 until a.length()).mapNotNull { ringOf(a.getJSONObject(it)) } }.orEmpty()

internal fun ringJson(ring: Ring): JSONObject = JSONObject()
    .put("reminder", ring.reminderId).put("item", ring.itemId).put("at", ring.at.toString()).put("of", ring.of.toString())
    .put("title", ring.title).put("kind", ring.kind.name).put("snooze_min", ring.snoozeMin)

internal fun ringOf(o: JSONObject): Ring? = runCatching {
    Ring(
        o.getString("reminder"), o.getString("item"), LocalDateTime.parse(o.getString("at")), o.getString("title"), AlertKind.valueOf(o.getString("kind")),
        LocalDateTime.parse(o.getString("of")), AlarmReceiver.snoozeMinOf(o.getLong("snooze_min")),
    )
}.getOrNull()
