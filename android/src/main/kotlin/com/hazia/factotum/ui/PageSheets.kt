package com.hazia.factotum.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.hazia.factotum.core.schedule.When
import com.hazia.factotum.core.schedule.schedule
import com.hazia.factotum.data.item.Item
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.TodayRow
import com.hazia.factotum.data.item.schedule
import com.hazia.factotum.data.item.sentence
import com.hazia.factotum.data.item.whenLimits
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.ItemReminder
import com.hazia.factotum.data.label.Label
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** The last change a page saved, and how to take it back (autosave, owner 2026-11-30). */
internal class PageSaved(val text: String, val undo: suspend () -> Unit)

/** The reminder sheet open: the item, the reminder edited (an empty id for a new one) and how many the item has live. */
internal class PageReminding(val item: Item, val reminder: ItemReminder, val live: Int)

/** The label picker open: the item, the label it carries and every label it can carry (SPEC:R258). */
internal class PageLabelling(val itemId: String, val current: String?, val labels: List<Label>)

/**
 * An item page's title and notes, its When, reminder and label sheets, its Delete, its Skip for today and its Undo toast (SPEC:R249, R250, R256, R258, R259), for
 * Today and the Reminders list (SPEC:R257). Every write goes through [actions]; [changed] reads the screen again after one.
 */
internal class PageSheets(private val actions: TodayActions, private val scope: CoroutineScope, private val changed: () -> Unit) {
    var editing by mutableStateOf<Item?>(null)
    var reminding by mutableStateOf<PageReminding?>(null)
    // "Add a reminder" on an item with no date opens When first, then the reminder (owner, 2026-12-12).
    var remindAfter by mutableStateOf(false)
    var saved by mutableStateOf<PageSaved?>(null)
    var labelling by mutableStateOf<PageLabelling?>(null)

    /** The last text sent to be saved: the next waits for it, and so does what would close or delete the item over it. */
    private var writing: Deferred<Boolean>? = null

    /** A title typed on the page (SPEC:R258). */
    fun title(item: Item, title: String) = typed({ actions.rename(item.id, title) }) { actions.rename(item.id, item.title) }

    /** Notes typed on the page, a blank text for none (SPEC:R259). */
    fun notes(item: Item, notes: String) = typed({ actions.setNotes(item.id, notes) }) { actions.setNotes(item.id, item.notes) }

    /**
     * Saves what was typed. It can be leaving the screen that saves it, whose own scope ends with it, so [save] runs in
     * the background; the toast, with [undo], shows only while the screen is still there.
     */
    private fun typed(save: suspend () -> Boolean, undo: suspend () -> Unit) {
        val before = writing
        val write = (actions.background ?: scope).async {
            before?.join()
            save()
        }
        writing = write
        scope.launch {
            if (write.await()) saved = PageSaved(TodayWords.SAVED, undo)
            changed()
        }
    }

    /**
     * Runs [change], several writes that are one change to the person, to its end though the screen is left between two
     * of them; the toast it gives shows only while the screen is still there.
     */
    private fun whole(change: suspend () -> PageSaved?) {
        scope.launch {
            var done: PageSaved? = null
            actions.outliving { done = change() }
            done?.let { saved = it }
            changed()
        }
    }

    /** Opens the label picker on [item], carrying the label [current]; a failed read opens nothing. */
    fun onLabel(item: Item, current: String?) {
        scope.launch { actions.labels()?.let { labelling = PageLabelling(item.id, current, it) } }
    }

    /** Puts what [pick] gives on the item, null for none (SPEC:R258); a label that could not be made changes nothing. */
    private fun label(open: PageLabelling, pick: suspend () -> Result<String?>) {
        labelling = null
        whole {
            val picked = pick()
            val id = picked.getOrNull()
            if (picked.isSuccess && id != open.current && actions.setLabel(open.itemId, id)) PageSaved(TodayWords.SAVED) { actions.setLabel(open.itemId, open.current) } else null
        }
    }

    fun labelPicked(open: PageLabelling, id: String?) = label(open) { Result.success(id) }

    fun labelCreated(open: PageLabelling, name: String) =
        label(open) { actions.labelNamed(name)?.let { Result.success(it) } ?: Result.failure(IllegalStateException("no label made")) }

    fun onWhen(item: Item) {
        remindAfter = false
        editing = item
    }

    fun onReminder(item: Item, r: ItemReminder?, live: Int) {
        when {
            r != null -> reminding = PageReminding(item, r, live)
            item.start == null -> { remindAfter = true; editing = item }
            else -> newReminder(item, live)
        }
    }

    /** Delete (SPEC:R256): the item to the Trash in one write, after what was typed on it, offered back with Undo; none after a failed write. */
    fun delete(item: Item) {
        val typed = writing
        whole {
            typed?.join()
            if (actions.deleteItem(item.id)) PageSaved(ItemWords.DELETED) { actions.restoreItem(item.id) } else null
        }
    }

    /** "Skip for today" (SPEC:R257): skips [row]'s occurrence (SPEC:R71), offered back with Undo; none after a failed write. */
    fun skip(row: TodayRow) {
        val typed = writing
        whole {
            typed?.join()
            actions.skipToday(row)?.let { id -> PageSaved(ItemWords.SKIPPED) { actions.unskip(id) } }
        }
    }

    private fun newReminder(item: Item, live: Int) {
        scope.launch {
            val snooze = actions.snoozeLength()
            reminding = PageReminding(item, ItemReminder("", if (item.at != null) -10 else 0, null, AlertKind.NOTIFICATION, snooze), live)
        }
    }

    fun undo(s: PageSaved) {
        saved = null
        scope.launch {
            s.undo()
            changed()
        }
    }

    /** The When sheet's Done (SPEC:R249): a schedule changes only when a new sentence is chosen. */
    fun whenDone(item: Item, initial: When, chosen: When) {
        editing = null
        val was = item.schedule()
        val next = chosen.schedule()
        // Done on the sentence the sheet opened with writes nothing, so a rule the sentence cannot say is not replaced
        // by the Once it opened on; an item with no date takes the one shown, as Done there is the choice.
        val unchanged = item.start != null && chosen == initial.normalised()
        val thenRemind = remindAfter
        remindAfter = false
        if (!unchanged && next != was) scope.launch {
            if (actions.setSchedule(item.id, next)) {
                saved = PageSaved(TodayWords.SAVED) { actions.setSchedule(item.id, was) }
                // The date is set: the reminder asked for opens on the item as it is now.
                if (thenRemind) actions.item(item.id)?.takeIf { it.start != null }?.let { newReminder(it, 0) }
            }
            changed()
        }
    }

    fun reminderDone(open: PageReminding, chosen: ItemReminder) {
        reminding = null
        val was = open.reminder
        scope.launch {
            when {
                was.id.isEmpty() -> actions.addReminder(open.item.id, chosen)?.let { id -> saved = PageSaved(ReminderWords.ADDED) { actions.deleteReminder(id) } }
                chosen != was -> if (actions.updateReminder(chosen)) saved = PageSaved(TodayWords.SAVED) { actions.updateReminder(was) }
            }
            changed()
        }
    }

    /** Remove, which a standalone reminder's last reminder never offers: its item would go with it (SPEC:R59, R250). */
    fun removal(open: PageReminding): (() -> Unit)? {
        val was = open.reminder
        val last = open.item.kind == ItemKind.REMINDER && open.live <= 1
        if (was.id.isEmpty() || last) return null
        return {
            reminding = null
            scope.launch {
                if (actions.deleteReminder(was.id)) saved = PageSaved(ReminderWords.REMOVED) { actions.restoreReminder(was.id) }
                changed()
            }
        }
    }
}

/** Page sheets kept across recompositions; the toast goes after 7 s (T1.8). */
@Composable
internal fun rememberPageSheets(actions: TodayActions, changed: () -> Unit): PageSheets {
    val scope = rememberCoroutineScope()
    val sheets = remember(actions) { PageSheets(actions, scope, changed) }
    LaunchedEffect(sheets.saved) {
        if (sheets.saved != null) {
            delay(TOAST_MILLIS)
            sheets.saved = null
        }
    }
    return sheets
}

/** The sheet open, if any; [day] is the personal day a dateless item's When opens on. */
@Composable
internal fun PageSheets.Sheets(day: LocalDate?) {
    editing?.let { item ->
        val d = day ?: return@let
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val initial = remember(item) { item.sentence() ?: When(false, item.start ?: d, limits = item.kind.whenLimits) }
        WhenSheet(
            initial = initial,
            itemId = item.id,
            now = now,
            onDone = { chosen -> whenDone(item, initial, chosen) },
            onCancel = { editing = null; remindAfter = false },
        )
    }
    reminding?.let { open ->
        ReminderSheet(
            initial = open.reminder,
            timed = open.item.at != null,
            onDone = { chosen -> reminderDone(open, chosen) },
            onRemove = removal(open),
            onCancel = { reminding = null },
        )
    }
    labelling?.let { open ->
        LabelPicker(
            open.labels, open.current,
            onPick = { labelPicked(open, it) },
            onCreate = { labelCreated(open, it) },
            onCancel = { labelling = null },
        )
    }
}

/** Whether a row's page offers "Skip for today": an open occurrence of a repeating item on [day] (SPEC:R257). */
fun skipsToday(row: TodayRow, day: LocalDate): Boolean = row.occurrence != null && !row.done && row.day == day

/** "Skip for today" under When (T2): primary text, 48 dp to touch. */
@Composable
internal fun SkipForToday(onSkip: () -> Unit) {
    val focus = LocalFocusManager.current
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) {
            // Saves what was typed first, so the toast left is the skip's, with its Undo.
            focus.clearFocus()
            onSkip()
        }.testTag("page:skip"),
        contentAlignment = Alignment.CenterStart,
    ) { Text(ItemWords.SKIP_TODAY, color = MaterialTheme.colorScheme.primary) }
}

/** The toast for the last change saved, with its Undo. */
@Composable
internal fun PageSheets.Toast(modifier: Modifier) {
    saved?.let { s -> UndoToast(count = 1, text = s.text, onUndo = { undo(s) }, onGone = { saved = null }, modifier = modifier) }
}
