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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.ItemReminder
import kotlinx.datetime.LocalTime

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
}

/** The offsets offered before an item's start, in minutes (provisional). */
val REMINDER_OFFSETS = listOf(0L, -5L, -10L, -15L, -30L, -60L, -1440L)

/** The snooze lengths offered (provisional); the setting allows 1 to 120 minutes (SPEC:R226). */
val SNOOZE_CHOICES = listOf(5L, 10L, 15L, 30L)

/** A whole-day item's reminder time when none is set yet (provisional). */
val DEFAULT_ANCHOR = LocalTime(9, 0)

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
 * The reminder editor (M1 step 3, provisional: no approved layout). [initial] is the reminder edited, or a new
 * one with an empty id. [timed] says the item has a start time; a whole-day item's reminder also takes a time
 * of day. [retimable] is false for a standalone reminder's own reminder, whose time is its item's When (SPEC:R54).
 * [onRemove] is null where Remove is not offered: a new reminder, or a standalone reminder's last (SPEC:R59).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReminderSheet(
    initial: ItemReminder,
    timed: Boolean,
    retimable: Boolean,
    onDone: (ItemReminder) -> Unit,
    onRemove: (() -> Unit)?,
    onCancel: () -> Unit,
) {
    // A new whole-day reminder starts at DEFAULT_ANCHOR; one already set without a time fires at midnight, and is
    // shown so, since Done on what it opened with must write nothing.
    var r by remember { mutableStateOf(if (!timed && initial.id.isEmpty() && initial.anchor == null) initial.copy(anchor = DEFAULT_ANCHOR) else initial) }
    ModalBottomSheet(onDismissRequest = onCancel, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = Modifier.testTag("reminder-sheet")) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (retimable) {
                    Part(ReminderWords.WHEN)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // An offset set elsewhere, not one offered, stays listed and chosen.
                        (REMINDER_OFFSETS + listOf(r.offsetMin)).distinct().forEach { o ->
                            Choice(offsetWords(o), r.offsetMin == o) { r = r.copy(offsetMin = o) }
                        }
                    }
                    if (!timed) {
                        Part(ReminderWords.AT)
                        TimeField(r.anchor ?: LocalTime(0, 0), "reminder:at") { r = r.copy(anchor = it) }
                    }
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
                }
            }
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

@Composable
private fun Part(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
}
