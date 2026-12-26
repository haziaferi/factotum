package com.hazia.factotum.data

import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.DEFAULT_SNOOZE_MINUTES
import com.hazia.factotum.data.reminder.Upcoming
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * One firing as the phone rings it: which reminder, of which item, when, its title and how it alerts
 * (SPEC:R60). [of] is the firing it stands for, which a snooze names (SPEC:R57): [at] itself, or for a
 * snoozed firing the one it snoozed. [snoozeMin] is how long its Snooze lasts (SPEC:R226).
 *
 * [upcoming] is its reminder's upcoming notice (SPEC:R225); [occurrence] the item's occurrence it fires
 * for, as a skip names it (SPEC:R71), null for a one-off; [repeats] whether the item repeats, so its
 * notice offers a skip rather than "Open"; [keptApart] whether its notice is kept apart from those
 * of its item's other reminders with their notice on, so it offers "Skip this alarm"; [day] the personal day the
 * occurrence is on, which a notice posted on another day names, or null where the ring was not read from the data.
 */
data class Ring(
    val reminderId: String,
    val itemId: String,
    val at: LocalDateTime,
    val title: String,
    val kind: AlertKind,
    val of: LocalDateTime = at,
    val snoozeMin: Long = DEFAULT_SNOOZE_MINUTES,
    val upcoming: Upcoming = Upcoming(on = false),
    val occurrence: LocalDateTime? = null,
    val repeats: Boolean = false,
    val keptApart: Boolean = false,
    val day: LocalDate? = null,
)
