package com.hazia.factotum.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.ItemReminder
import com.hazia.factotum.data.reminder.SNOOZE_MINUTES
import com.hazia.factotum.data.reminder.WHOLE_DAY_ANCHOR

/** The reminder editor's words. No mockup draws it, so every one is provisional (R07). */
object ReminderWords {
    const val AT_THE_TIME = "At the time"
    const val NOTIFICATION = "Notification"
    const val ALARM = "Alarm"
    const val WHEN = "When"
    const val HOW = "How"
    const val SNOOZE = "Snooze"
    const val AT = "At"
    const val REMOVE = "Remove"
    const val CANCEL = "Cancel"
    const val DONE = "Done"
    const val ADDED = "Reminder added"
    const val REMOVED = "Reminder removed"
    const val CUSTOM = "Custom…"
    const val BEFORE = "before"
    const val MINUTES = "minutes"
    const val MIN = "min"
    const val HOURS = "h"
    const val DAYS = "days"
    const val OK = "OK"
}

/** The offsets offered before an item's start, in minutes (owner, 2026-12-12: 2 h, 2 days and 7 days added). */
val REMINDER_OFFSETS = listOf(0L, -5L, -10L, -15L, -30L, -60L, -120L, -1440L, -2880L, -10080L)

/** The snooze lengths offered (provisional), and any other through Custom (owner, 2026-12-12). */
val SNOOZE_CHOICES = listOf(5L, 10L, 15L, 30L)

/** A custom offset's units in minutes, and the most of each a custom offset takes (provisional). */
private val UNITS = listOf(Triple(ReminderWords.MIN, 1L, 999), Triple(ReminderWords.HOURS, 60L, 999), Triple(ReminderWords.DAYS, 1440L, 365))

/** A whole-day item's reminder time when none is set yet: the one it would count from (SPEC:R56, R250). */
val DEFAULT_ANCHOR = WHOLE_DAY_ANCHOR

/** "At the time", "10 min before", "1 h before", "1 day before", or "… after" for a later one. */
fun offsetWords(offset: Long): String {
    if (offset == 0L) return ReminderWords.AT_THE_TIME
    val m = kotlin.math.abs(offset)
    val amount = when {
        m % 1440 == 0L -> if (m == 1440L) "1 day" else "${m / 1440} days"
        m % 60 == 0L -> "${m / 60} h"
        else -> "$m min"
    }
    return if (offset < 0) "$amount before" else "$amount after"
}

/** A reminder as the item page lists it: "10 min before · Alarm · snooze 10 min", a whole-day one with its time. */
fun reminderLine(r: ItemReminder): String = buildList {
    add(offsetWords(r.offsetMin) + (r.anchor?.let { ", at %02d:%02d".format(it.hour, it.minute) } ?: ""))
    add(if (r.kind == AlertKind.ALARM) ReminderWords.ALARM else ReminderWords.NOTIFICATION)
    add("snooze ${r.snoozeMin} min")
}.joinToString(" · ")

/**
 * The reminder editor (M1 step 3, SPEC:R250; provisional: no approved layout). [initial] is the reminder edited,
 * or a new one with an empty id. [timed] says the item has a start time; a whole-day item's reminder also takes a
 * time of day. [onRemove] is null where Remove is not offered: a new reminder, or a standalone reminder's last (SPEC:R59).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReminderSheet(
    initial: ItemReminder,
    timed: Boolean,
    onDone: (ItemReminder) -> Unit,
    onRemove: (() -> Unit)?,
    onCancel: () -> Unit,
) {
    // A new whole-day reminder starts at DEFAULT_ANCHOR and keeps it; one already set without a time fires then too, and
    // is only shown so, since Done on what it opened with must write nothing (SPEC:R250).
    var r by remember { mutableStateOf(if (!timed && initial.id.isEmpty() && initial.anchor == null) initial.copy(anchor = DEFAULT_ANCHOR) else initial) }
    var customWhen by remember { mutableStateOf(false) }
    var customSnooze by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onCancel, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = Modifier.testTag("reminder-sheet")) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Part(ReminderWords.WHEN)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // An offset set elsewhere or through Custom, not one offered, stays listed and chosen.
                    (REMINDER_OFFSETS + listOf(r.offsetMin)).distinct().forEach { o ->
                        Choice(offsetWords(o), r.offsetMin == o) { r = r.copy(offsetMin = o) }
                    }
                    Choice(ReminderWords.CUSTOM, false, tag = "reminder:custom-when") { customWhen = true }
                }
                if (!timed) {
                    Part(ReminderWords.AT)
                    TimeField(r.anchor ?: DEFAULT_ANCHOR, "reminder:at") { r = r.copy(anchor = it) }
                }
                Part(ReminderWords.HOW)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice(ReminderWords.NOTIFICATION, r.kind == AlertKind.NOTIFICATION) { r = r.copy(kind = AlertKind.NOTIFICATION) }
                    Choice(ReminderWords.ALARM, r.kind == AlertKind.ALARM) { r = r.copy(kind = AlertKind.ALARM) }
                }
                Part(ReminderWords.SNOOZE)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (SNOOZE_CHOICES + listOf(r.snoozeMin)).distinct().sorted().forEach { m ->
                        Choice("$m min", r.snoozeMin == m) { r = r.copy(snoozeMin = m) }
                    }
                    Choice(ReminderWords.CUSTOM, false, tag = "reminder:custom-snooze") { customSnooze = true }
                }
            }
            if (customWhen) CustomOffset(onPick = { r = r.copy(offsetMin = it); customWhen = false }, onClose = { customWhen = false })
            if (customSnooze) CustomSnooze(r.snoozeMin, onPick = { r = r.copy(snoozeMin = it); customSnooze = false }, onClose = { customSnooze = false })
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                if (onRemove != null) {
                    TextButton(onRemove, Modifier.testTag("reminder:remove")) { Text(ReminderWords.REMOVE, color = MaterialTheme.colorScheme.error) }
                    Spacer(Modifier.weight(1f))
                }
                TextButton(onCancel, Modifier.testTag("reminder:cancel")) { Text(ReminderWords.CANCEL) }
                Spacer(Modifier.width(8.dp))
                Button({ onDone(r) }, Modifier.testTag("reminder:done")) { Text(ReminderWords.DONE) }
            }
        }
    }
}

/** Any number of minutes, hours or days before (owner, 2026-12-12); its caps are provisional. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomOffset(onPick: (Long) -> Unit, onClose: () -> Unit) {
    var n by remember { mutableStateOf(1) }
    var unit by remember { mutableStateOf(UNITS[1]) }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton({ onPick(-n.coerceAtMost(unit.third) * unit.second) }, Modifier.testTag("custom:ok")) { Text(ReminderWords.OK) } },
        dismissButton = { TextButton(onClose) { Text(ReminderWords.CANCEL) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NumberField(ReminderWords.BEFORE, n, unit.third) { n = it }
                    Spacer(Modifier.width(8.dp))
                    Text(ReminderWords.BEFORE)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UNITS.forEach { u -> Choice(u.first, unit == u) { unit = u } }
                }
            }
        },
    )
}

/** Any snooze length from 1 to 120 minutes, as the setting allows (SPEC:R226; owner, 2026-12-12). */
@Composable
private fun CustomSnooze(current: Long, onPick: (Long) -> Unit, onClose: () -> Unit) {
    var n by remember { mutableStateOf(current.toInt()) }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton({ onPick(n.toLong().coerceIn(SNOOZE_MINUTES)) }, Modifier.testTag("custom:ok")) { Text(ReminderWords.OK) } },
        dismissButton = { TextButton(onClose) { Text(ReminderWords.CANCEL) } },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumberField(ReminderWords.SNOOZE, n, SNOOZE_MINUTES.last.toInt()) { n = it }
                Spacer(Modifier.width(8.dp))
                Text(ReminderWords.MINUTES)
            }
        },
    )
}

@Composable
private fun Part(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
}
