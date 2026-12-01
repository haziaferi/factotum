package com.hazia.factotum.data

import com.hazia.factotum.data.reminder.AlertKind
import kotlinx.datetime.LocalDateTime

/**
 * One firing as the phone rings it: which reminder, of which item, when, its title and how it alerts
 * (SPEC:R60). [of] is the firing it stands for, which a snooze names (SPEC:R57): [at] itself, or for a
 * snoozed firing the one it snoozed.
 */
data class Ring(val reminderId: String, val itemId: String, val at: LocalDateTime, val title: String, val kind: AlertKind, val of: LocalDateTime = at)
