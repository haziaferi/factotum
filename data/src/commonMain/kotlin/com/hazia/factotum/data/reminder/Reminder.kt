package com.hazia.factotum.data.reminder

import com.hazia.factotum.core.recurrence.Occurrence
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/** How long a reminder may snooze, in minutes (SPEC:R226). */
val SNOOZE_MINUTES = 1L..120L

/** What a reminder from before snooze lengths snoozes, and the setting's default (SPEC:R226). */
const val DEFAULT_SNOOZE_MINUTES = 10L

/**
 * One live reminder on an item, as its page shows it: [offsetMin] from the item's start (negative is
 * before), at [anchor] on a whole-day item, how it alerts, and how long it snoozes (SPEC:R226).
 */
data class ItemReminder(val id: String, val offsetMin: Long, val anchor: LocalTime?, val kind: AlertKind, val snoozeMin: Long)

enum class AlertKind { NOTIFICATION, ALARM }

/** Mnemo's modes: how insistent a reminder is. */
enum class AlertMode { EASE, SCHEDULE, ALERT }

/**
 * How a reminder alerts (ADR 03): the superset of Chronicle's and Mnemo's settings, per reminder.
 * [sound] and [vibration] keep Mnemo's three states: null is the default, "" is none, any other
 * value names one. A [nagRepeats] of 0 is Mnemo's nag off; [nagMinutes] bounds the nag, if set.
 */
data class Alert(
    val kind: AlertKind = AlertKind.NOTIFICATION,
    val nagRepeats: Long = 0,
    val nagMinutes: Long? = null,
    val sound: String? = null,
    val vibration: String? = null,
    val mode: AlertMode = AlertMode.SCHEDULE,
    val skin: String? = null,
    val exact: Boolean = false,
)

/**
 * When one reminder next fires, and for which item. [of] is the firing this one stands for: [at] itself,
 * or for a snoozed firing the one it snoozed, which a further snooze must name (SPEC:R57). [occurrence]
 * is the item's occurrence [of] fires for, which the Reminders list shows, ticks and skips (SPEC:R257).
 */
data class Firing(val reminderId: String, val itemId: String, val at: LocalDateTime, val of: LocalDateTime = at, val occurrence: Occurrence? = null)
