package com.hazia.factotum.core.settings

import kotlinx.datetime.LocalTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/**
 * Where a setting lives (ADR 09, scoped-live): PERSONAL follows you to every device and into a
 * backup; DEVICE_PREF stays on its device but rides in a backup; DEVICE_STATE never leaves the
 * device; SECRET never leaves its device's secret store, not even into a backup.
 */
enum class SettingScope { PERSONAL, DEVICE_PREF, DEVICE_STATE, SECRET }

/**
 * One setting: its [key], [scope] and [default], and how its value is kept as text. [decode]
 * answers null for a value it will not take (unreadable, or out of range), and the default is
 * read instead, as Chronicle's day boundary and Mnemo's nag interval are read.
 */
class Setting<T>(
    val key: String,
    val scope: SettingScope,
    val default: T,
    val encode: (T) -> String,
    val decode: (String) -> T?,
)

private fun text(key: String, scope: SettingScope, default: String = "") = Setting(key, scope, default, { it }, { it })

private fun flag(key: String, scope: SettingScope, default: Boolean) =
    Setting(key, scope, default, { it.toString() }, { it.toBooleanStrictOrNull() })

/** One of [names], kept by name: a stored value that is none of them, as one no longer offered, reads as [default]. */
private fun choice(key: String, scope: SettingScope, default: String, vararg names: String) =
    Setting(key, scope, default, { it }, { it.takeIf { v -> v in names } })

/** The minutes `alarm_length` offers (SPEC:R262), 0 for until answered. */
val ALARM_LENGTHS = listOf(0, 5, 10, 15, 30, 60)

/** The settings Factotum has so far, each placed by ADR 09 or the owner (SPEC:R120). */
object Settings {
    /** Which day a Log or a span counts for (ADR 06): before this on the wall clock, it is still yesterday. */
    val DAY_START = Setting("day_start", SettingScope.PERSONAL, LocalTime(0, 0), { it.toString() }, { runCatching { LocalTime.parse(it) }.getOrNull() })

    /** How long a timer runs before it is asked about (ADR 07), in whole hours, one at least. */
    val LONG_RUN = Setting("long_run_hours", SettingScope.PERSONAL, com.hazia.factotum.core.time.LONG_RUN, { it.inWholeHours.toString() }, { v -> v.toIntOrNull()?.takeIf { it >= 1 }?.hours })

    /** Equipoise's burnout threshold, between 0 and 1. */
    val BURNOUT_THRESHOLD = Setting("burnout_threshold", SettingScope.PERSONAL, 0.5, { it.toString() }, { v -> v.toDoubleOrNull()?.takeIf { it in 0.0..1.0 } })

    /** Equipoise's crisis contacts, as the person wrote them. */
    val CRISIS_CONTACTS = text("crisis_contacts", SettingScope.PERSONAL)

    /** Equipoise's one onboarding answer: what usually helps in a low moment. Personal, so every device folds one recommendation. */
    val ONBOARDING_ANSWER = Setting("onboarding_answer", SettingScope.PERSONAL, com.hazia.factotum.core.checkin.OnboardingAnswer.MIXED, { it.name }, { v ->
        com.hazia.factotum.core.checkin.OnboardingAnswer.entries.firstOrNull { it.name == v }
    })

    /** What Mixed means: ask at every low moment, or only until the outcomes say. */
    val MIXED_MODE = Setting("mixed_mode", SettingScope.PERSONAL, com.hazia.factotum.core.checkin.MixedMode.EVERY_TIME, { it.name }, { v ->
        com.hazia.factotum.core.checkin.MixedMode.entries.firstOrNull { it.name == v }
    })

    /** The activity, or the number tracker in hours, the burnout index reads sleep from (SPEC:R139); empty for none. */
    val SLEEP_TRACKER = text("sleep_tracker", SettingScope.PERSONAL)

    /** Whether the day view shows standalone reminders (ADR 03), per device (owner, 2026-10-02). */
    val SHOW_REMINDERS_ON_DAY = flag("show_reminders_on_day", SettingScope.DEVICE_PREF, false)

    /** Whether a new reminder is a notification or an alarm (SPEC:R53, R250), as `AlertKind` names them; each reminder keeps its own once made. */
    val DEFAULT_ALERT_KIND = choice("default_alert_kind", SettingScope.DEVICE_PREF, "NOTIFICATION", "NOTIFICATION", "ALARM")

    /** How long an unanswered alarm sounds (SPEC:R262), in minutes; 0 for until it is answered. */
    val ALARM_LENGTH = Setting("alarm_length", SettingScope.PERSONAL, 0, { it.toString() }, { v -> v.toIntOrNull()?.takeIf { it in ALARM_LENGTHS } })

    /** How long a new reminder snoozes (SPEC:R226), 1 to 120 minutes; each reminder keeps its own once made. */
    val SNOOZE_LENGTH = Setting("snooze_length", SettingScope.PERSONAL, 10L, { it.toString() }, { v -> v.toLongOrNull()?.takeIf { it in 1L..120L } })

    /** How long before a firing a new reminder's upcoming notice comes (SPEC:R225), 5 minutes to 24 hours. */
    val UPCOMING_LEAD = Setting("upcoming_lead", SettingScope.PERSONAL, 60L, { it.toString() }, { v -> v.toLongOrNull()?.takeIf { it in 5L..1440L } })

    /** How loud a new reminder's upcoming notice is (SPEC:R225): QUIET, SOUND or POP_UP. */
    val UPCOMING_LOUDNESS = choice("upcoming_loudness", SettingScope.PERSONAL, "QUIET", "QUIET", "SOUND", "POP_UP")

    /** The theme (SPEC:R188), per device: the system's, light or dark. */
    val THEME = choice("theme", SettingScope.DEVICE_PREF, "SYSTEM", "SYSTEM", "LIGHT", "DARK")

    /** The dark theme's black background (SPEC:R188), which only the phone offers. */
    val OLED = flag("oled", SettingScope.DEVICE_PREF, false)

    /** The typeface (SPEC:R192), per device: the phone's own, Atkinson Hyperlegible or the grotesk. */
    val TYPEFACE = choice("typeface", SettingScope.DEVICE_PREF, "PHONE", "PHONE", "ATKINSON", "GROTESK")

    /** The spacing (SPEC:R192), per device. */
    val SPACING = choice("spacing", SettingScope.DEVICE_PREF, "STANDARD", "STANDARD", "COMPACT")

    /** Whether the Hub shows Pinned and recent (SPEC:R191, R209), per device. */
    val HUB_PINNED_RECENT = flag("hub_pinned_recent", SettingScope.DEVICE_PREF, false)

    /** App lock, per device (owner, 2026-10-02): on or off, and how long the app stays open after leaving it. */
    val APP_LOCK = flag("app_lock", SettingScope.DEVICE_PREF, false)
    val APP_LOCK_GRACE: Setting<Duration> = Setting("app_lock_grace_seconds", SettingScope.DEVICE_PREF, Duration.ZERO, { it.inWholeSeconds.toString() }, { v ->
        v.toLongOrNull()?.takeIf { it >= 0 }?.seconds
    })

    /** Whether first-run questions were asked here: a new device asks again, so a restore does not carry it. */
    val FIRST_RUN_DONE = flag("first_run_done", SettingScope.DEVICE_STATE, false)

    /** The sync folder this device writes to (a SAF tree URI on Android, a path on Windows). */
    val SYNC_FOLDER = text("sync_folder", SettingScope.DEVICE_STATE)

    /** The desktop window's place and size. */
    val WINDOW_FRAME = text("window_frame", SettingScope.DEVICE_STATE)

    /** Where this device's language model is (Equipoise): a file here, or an endpoint. */
    val LLM_MODEL = text("llm_model", SettingScope.DEVICE_STATE)

    /** Tendril's Anthropic API key. */
    val AI_KEY = text("ai_key", SettingScope.SECRET)

    /** Equipoise's language-model endpoint key: another service than Tendril's, so another secret (ADR 09). */
    val LLM_ENDPOINT_KEY = text("llm_endpoint_key", SettingScope.SECRET)

    /** The app lock's PIN, as Chronicle keeps it (salt and hash), never the PIN itself. */
    val APP_LOCK_PIN = text("app_lock_pin", SettingScope.SECRET)

    /** The folder this device writes its backups to (SPEC:R215): a SAF tree URI on Android, a path on Windows. */
    val BACKUP_FOLDER = text("backup_folder", SettingScope.DEVICE_STATE)

    /** The passphrase this device's backups are encrypted with (SPEC:R218); it never leaves the secret store. */
    val BACKUP_PASSPHRASE = text("backup_passphrase", SettingScope.SECRET)

    /**
     * The device id that set the Android app's force-stop sentinel (SPEC:R206), empty before the first
     * start. A start finding this device's id here and the sentinel job gone was force-stopped.
     */
    val FORCE_STOP_SENTINEL = text("force_stop_sentinel", SettingScope.DEVICE_STATE)

    /**
     * The habits' energy filter (SPEC:R223), one for the person on every device (owner, 2026-10-13):
     * the level with the personal day it was set on, High on any other day. A routine counts the steps
     * it shows of its day's run.
     */
    val HABIT_ENERGY_FILTER = Setting("habit_energy_filter", SettingScope.PERSONAL, com.hazia.factotum.core.habit.EnergyFilter.NONE, { it.encode() }, {
        com.hazia.factotum.core.habit.EnergyFilter.decode(it)
    })

    /** How "Still open from earlier days" is ordered (SPEC:R231), one choice for the person on every device (owner, 2026-12-25). */
    val EARLIER_ORDER = Setting("earlier_order", SettingScope.PERSONAL, com.hazia.factotum.core.plan.EarlierOrder.DEFAULT, { it.name }, { v ->
        com.hazia.factotum.core.plan.EarlierOrder.entries.firstOrNull { it.name == v }
    })

    val all: List<Setting<*>> = listOf(
        DAY_START, LONG_RUN, BURNOUT_THRESHOLD, CRISIS_CONTACTS, ONBOARDING_ANSWER, MIXED_MODE, SLEEP_TRACKER, SHOW_REMINDERS_ON_DAY, DEFAULT_ALERT_KIND, APP_LOCK, APP_LOCK_GRACE,
        FIRST_RUN_DONE, SYNC_FOLDER, WINDOW_FRAME, LLM_MODEL, AI_KEY, LLM_ENDPOINT_KEY, APP_LOCK_PIN, BACKUP_FOLDER, BACKUP_PASSPHRASE,
        FORCE_STOP_SENTINEL, HABIT_ENERGY_FILTER, SNOOZE_LENGTH, UPCOMING_LEAD, UPCOMING_LOUDNESS, EARLIER_ORDER,
        ALARM_LENGTH, THEME, OLED, TYPEFACE, SPACING, HUB_PINNED_RECENT,
    )

    fun byKey(key: String): Setting<*>? = all.firstOrNull { it.key == key }
}
