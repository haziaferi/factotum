package com.hazia.factotum.data

import com.hazia.factotum.data.reminder.AlertKind
import kotlinx.datetime.LocalDateTime

/** One firing as the phone rings it: which reminder, of which item, when, its title and how it alerts (SPEC:R60). */
data class Ring(val reminderId: String, val itemId: String, val at: LocalDateTime, val title: String, val kind: AlertKind)
