package com.hazia.factotum.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import com.hazia.factotum.core.schedule.Schedule
import com.hazia.factotum.core.schedule.When
import com.hazia.factotum.core.schedule.Word
import com.hazia.factotum.core.schedule.schedule
import com.hazia.factotum.core.schedule.words
import com.hazia.factotum.data.item.HabitLine
import com.hazia.factotum.data.item.HabitsDay
import com.hazia.factotum.data.item.Item
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.schedule
import com.hazia.factotum.data.item.sentence
import com.hazia.factotum.data.item.whenLimits
import kotlinx.datetime.toLocalDateTime
import com.hazia.factotum.data.item.Today
import com.hazia.factotum.data.item.TodayRow
import com.hazia.factotum.data.item.TodayZone
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.DEFAULT_SNOOZE_MINUTES
import com.hazia.factotum.data.reminder.ItemReminder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Clock
import kotlinx.datetime.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

/** Today's words, the approved mockups' (`docs/screens/m1/today-top-*.html`, `toast-*.html`, `empty-*.html`). */
object TodayWords {
    const val PLACEHOLDER = "Add anything…"
    const val EARLIER = "Still open from earlier"
    const val AGENDA = "Agenda"
    const val DONE_TODAY = "Done today"
    const val NOTHING = "Nothing here."
    const val UNDO_ALL = "Undo all"
    /** Provisional: the toast's action for one row, where the mockup shows only the merged "Undo all". */
    const val UNDO = "Undo"
    const val DONE = "done"
    /** Provisional: the toast after an item page's field is saved, with its Undo. */
    const val SAVED = "Saved"
    /** A task's kind mark: a dash, never a dot, since dots are labels (owner, 2026-11-30). */
    const val TASK_MARK = "–"
    /** Provisional: a whole-day event's kind mark, which no mockup draws. */
    const val EVENT_MARK = "▭"
}

/** How long the Undo toast stays (T1.8: 7 s). */
const val TOAST_MILLIS = 7_000L

/** What Today reads and writes, each through the data layer; a null read leaves the screen as it was. */
class TodayActions(
    val load: suspend () -> Today?,
    /** Ticks a row done; false when the write failed or the row was done already, so no Undo is offered for it. */
    val tick: suspend (TodayRow) -> Boolean,
    val untick: suspend (TodayRow) -> Unit,
    /** The item a row shows, for its page in place; null when it has gone or the read failed. */
    val item: suspend (String) -> Item? = { null },
    /** Writes a When sentence's stored form (SPEC:R249); null takes the date away, for Undo. False when the write failed. */
    val setSchedule: suspend (String, Schedule?) -> Boolean = { _, _ -> false },
    /** An item's live reminders, for its page; null when the read failed. */
    val reminders: suspend (String) -> List<ItemReminder>? = { null },
    /** How long a new reminder snoozes (SPEC:R226). */
    val snoozeLength: suspend () -> Long = { DEFAULT_SNOOZE_MINUTES },
    /** Adds a reminder to an item; its id, or null when the write failed. */
    val addReminder: suspend (String, ItemReminder) -> String? = { _, _ -> null },
    /** Saves a reminder's timing, kind and length; false when the write failed. */
    val updateReminder: suspend (ItemReminder) -> Boolean = { false },
    /** Removes a reminder; false when the write failed. */
    val deleteReminder: suspend (String) -> Boolean = { false },
    /** Brings a removed reminder back, for Undo. */
    val restoreReminder: suspend (String) -> Boolean = { false },
    /** Deletes an item to the Trash; false when the write failed (SPEC:R256). */
    val deleteItem: suspend (String) -> Boolean = { false },
    /** Brings a deleted item back, for Undo. */
    val restoreItem: suspend (String) -> Boolean = { false },
)

/** The last change an item page saved, and how to take it back (autosave, owner 2026-11-30). */
private class Saved(val text: String, val undo: suspend () -> Unit)

/** The reminder sheet open: the item, the reminder edited (an empty id for a new one) and how many the item has live. */
private class Reminding(val item: Item, val reminder: ItemReminder, val live: Int)

/** What a row does: tick, untick, and open its page in place under its title (M1 step 2). */
class RowHandlers(
    val tick: (TodayRow) -> Unit,
    val untick: (TodayRow) -> Unit,
    val isOpen: (TodayRow) -> Boolean,
    val toggle: (TodayRow) -> Unit,
    val page: @Composable (TodayRow) -> Unit,
)

/** The key a row opens by: an occurrence opens alone, not its whole series. */
private fun TodayRow.key() = "$itemId:${occurrence ?: ""}"

/**
 * Today in M1 (SPEC:R248; owner, 2026-11-30): the capture line, "Still open from earlier · n" folded, the
 * agenda, each zone ending in "Done today · n". Read again whenever [refresh] changes, as after a sync pass
 * or a capture. Ticking shows the merged Undo toast for 7 s, above the bar, swiped away.
 */
@Composable
fun TodayScreen(refresh: Any?, actions: TodayActions, onCapture: () -> Unit, modifier: Modifier = Modifier, habits: HabitActions = HabitActions()) {
    var version by remember { mutableStateOf(0) }
    var today by remember { mutableStateOf<Today?>(null) }
    // The Routines zone: the day's habits as Habits lists them, flat (SPEC:R248, R251).
    var routines by remember { mutableStateOf<HabitsDay?>(null) }
    LaunchedEffect(refresh, version) {
        actions.load()?.let { today = it }
        routines = habits.load()
    }
    // A new personal day (SPEC:R94) is read on each return to the screen, since `delay` does not count deep
    // sleep, and at the day's end while the screen stays open.
    LifecycleResumeEffect(Unit) {
        version++
        onPauseOrDispose { }
    }
    LaunchedEffect(today?.ends) {
        val ends = today?.ends ?: return@LaunchedEffect
        delay(ends.toInstant(TimeZone.currentSystemDefault()) - Clock.System.now())
        version++
    }
    val scope = rememberCoroutineScope()
    var habitUndo by remember { mutableStateOf<HabitLine?>(null) }
    LaunchedEffect(habitUndo) {
        if (habitUndo != null) {
            delay(TOAST_MILLIS)
            habitUndo = null
        }
    }
    var toast by remember { mutableStateOf<List<TodayRow>>(emptyList()) }
    LaunchedEffect(toast) {
        if (toast.isNotEmpty()) {
            delay(TOAST_MILLIS)
            toast = emptyList()
        }
    }
    val tick: (TodayRow) -> Unit = { row ->
        scope.launch {
            if (actions.tick(row)) toast = toast + row
            version++
        }
    }
    val untick: (TodayRow) -> Unit = { row ->
        scope.launch {
            actions.untick(row)
            version++
        }
    }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Item?>(null) }
    var reminding by remember { mutableStateOf<Reminding?>(null) }
    // "Add a reminder" on an item with no date opens When first, then the reminder (owner, 2026-12-12).
    var remindAfter by remember { mutableStateOf(false) }
    val newReminder: (Item, Int) -> Unit = { item, live ->
        scope.launch {
            val snooze = actions.snoozeLength()
            reminding = Reminding(item, ItemReminder("", if (item.at != null) -10 else 0, null, AlertKind.NOTIFICATION, snooze), live)
        }
    }
    // The last field saved on a page, for its Undo.
    var saved by remember { mutableStateOf<Saved?>(null) }
    LaunchedEffect(saved) {
        if (saved != null) {
            delay(TOAST_MILLIS)
            saved = null
        }
    }
    val h = RowHandlers(
        tick, untick,
        isOpen = { it.key() == open },
        toggle = { open = if (open == it.key()) null else it.key() },
        page = { row ->
            ItemPage(
                row, version, actions,
                onWhen = { remindAfter = false; editing = it },
                onReminder = { item, r, live ->
                    when {
                        r != null -> reminding = Reminding(item, r, live)
                        item.start == null -> { remindAfter = true; editing = item }
                        else -> newReminder(item, live)
                    }
                },
                onDelete = { item ->
                    open = null
                    scope.launch {
                        if (actions.deleteItem(item.id)) saved = Saved(ItemWords.DELETED) { actions.restoreItem(item.id) }
                        version++
                    }
                },
            )
        },
    )
    Box(modifier.testTag("screen:TODAY")) {
        val t = today
        LazyColumn(
            Modifier.fillMaxSize(),
            // While the toast shows, the list gets 64 dp at its foot, so the row under it can be scrolled clear.
            contentPadding = PaddingValues(bottom = if (toast.isEmpty()) 16.dp else 64.dp),
        ) {
            item { CaptureLine(onCapture) }
            if (t != null) todayZones(t, h)
            routines?.let { r ->
                val hh = HabitHandlers(
                    log = { line -> scope.launch { if (habits.log(line)) habitUndo = line; version++ } },
                    unlog = { line -> scope.launch { habits.unlog(line); version++ } },
                )
                if (r.open.isNotEmpty() || r.done.isNotEmpty()) item(key = "routines:heading") { Heading(HabitWords.ROUTINES) }
                items(r.open, key = { "routines:${it.key()}" }) { HabitRow(it, hh) }
                doneFold(r.done, "today:routines:done", hh)
            }
        }
        habitUndo?.let { line ->
            UndoToast(1, onUndo = { habitUndo = null; scope.launch { habits.unlog(line); version++ } }, onGone = { habitUndo = null },
                Modifier.align(Alignment.BottomCenter), text = if (line.counted != null) HabitWords.LOGGED else "1 ${TodayWords.DONE}")
        }
        if (toast.isNotEmpty()) {
            UndoToast(
                count = toast.size,
                onUndo = {
                    val rows = toast
                    toast = emptyList()
                    scope.launch {
                        rows.forEach { actions.untick(it) }
                        version++
                    }
                },
                onGone = { toast = emptyList() },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else saved?.let { s ->
            UndoToast(
                count = 1,
                text = s.text,
                onUndo = {
                    saved = null
                    scope.launch {
                        s.undo()
                        version++
                    }
                },
                onGone = { saved = null },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
    editing?.let { item ->
        val day = today?.day ?: return@let
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val initial = remember(item) { item.sentence() ?: When(false, item.start ?: day, limits = item.kind.whenLimits) }
        WhenSheet(
            initial = initial,
            itemId = item.id,
            now = now,
            onDone = { chosen ->
                editing = null
                val was = item.schedule()
                val next = chosen.schedule()
                // SPEC:R249: a schedule changes only when a new sentence is chosen. Done on the sentence the sheet opened
                // with writes nothing, so a rule the sentence cannot say is not replaced by the Once it opened on; an
                // item with no date takes the one shown, as Done there is the choice.
                val unchanged = item.start != null && chosen == initial.normalised()
                val thenRemind = remindAfter
                remindAfter = false
                if (!unchanged && next != was) scope.launch {
                    if (actions.setSchedule(item.id, next)) {
                        saved = Saved(TodayWords.SAVED) { actions.setSchedule(item.id, was) }
                        // The date is set: the reminder asked for opens on the item as it is now.
                        if (thenRemind) actions.item(item.id)?.takeIf { it.start != null }?.let { newReminder(it, 0) }
                    }
                    version++
                }
            },
            onCancel = { editing = null; remindAfter = false },
        )
    }
    reminding?.let { open ->
        val item = open.item
        val was = open.reminder
        val isNew = was.id.isEmpty()
        // A standalone reminder's last reminder is not removed here: its item would go with it (SPEC:R59, R250).
        val last = item.kind == ItemKind.REMINDER && open.live <= 1
        ReminderSheet(
            initial = was,
            timed = item.at != null,
            onDone = { chosen ->
                reminding = null
                scope.launch {
                    when {
                        isNew -> actions.addReminder(item.id, chosen)?.let { id -> saved = Saved(ReminderWords.ADDED) { actions.deleteReminder(id) } }
                        chosen != was -> if (actions.updateReminder(chosen)) saved = Saved(TodayWords.SAVED) { actions.updateReminder(was) }
                    }
                    version++
                }
            },
            onRemove = if (isNew || last) null else ({
                reminding = null
                scope.launch {
                    if (actions.deleteReminder(was.id)) saved = Saved(ReminderWords.REMOVED) { actions.restoreReminder(was.id) }
                    version++
                }
            }),
            onCancel = { reminding = null },
        )
    }
}

/**
 * An item's page in place (T2; M1's `item-page-m3-*.html`): its fields under its title, each listed, an unset one
 * read in primary. When opens the When sheet; Reminder lists the item's reminders, each opening the reminder
 * sheet, then "Add a reminder" (M1 step 3). Label and Notes have their editors in later M1 steps. Delete, last,
 * moves the item to the Trash (SPEC:R256).
 */
@Composable
private fun ItemPage(row: TodayRow, version: Int, actions: TodayActions, onWhen: (Item) -> Unit, onReminder: (Item, ItemReminder?, Int) -> Unit, onDelete: (Item) -> Unit) {
    val item by produceState<Item?>(null, row.itemId, version) { value = actions.item(row.itemId) }
    val reminders by produceState<List<ItemReminder>?>(null, row.itemId, version) { value = actions.reminders(row.itemId) }
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val keyStyle = MaterialTheme.typography.labelLarge
    // The field names' column grows with the text, up to 72 dp (M1).
    val keys = listOf(ItemWords.WHEN, ItemWords.REMINDER, ItemWords.LABEL, ItemWords.NOTES)
    val indent = with(LocalDensity.current) { keys.maxOf { measurer.measure(it, keyStyle).size.width }.toDp() }.coerceAtMost(72.dp) + 12.dp
    val i = item ?: return
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp).testTag("page:${row.itemId}")) {
        Field(ItemWords.WHEN, indent) {
            val sentence = i.sentence()
            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = ItemWords.WHEN) { onWhen(i) }.testTag("page:when"), contentAlignment = Alignment.CenterStart) {
                when {
                    i.start == null -> Text(ItemWords.ADD_DATE, color = colors.primary)
                    sentence == null -> Text(ItemWords.OWN_RULE, color = colors.onSurface)
                    else -> Text(sentenceText(sentence.words(), colors.primary), color = colors.onSurface)
                }
            }
        }
        Field(ItemWords.REMINDER, indent) {
            Column {
                val listed = reminders.orEmpty()
                listed.forEach { r ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = ItemWords.REMINDER) { onReminder(i, r, listed.size) }.testTag("page:reminder:${r.id}"), contentAlignment = Alignment.CenterStart) {
                        Text(reminderLine(r), color = colors.onSurface)
                    }
                }
                // Every item takes more reminders, a standalone one too (owner, 2026-12-12). An item with no date is
                // given one first, since a reminder on it could never fire (SPEC:R58).
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { onReminder(i, null, listed.size) }
                        .testTag("page:add-reminder"),
                    contentAlignment = Alignment.CenterStart,
                ) { Text(ItemWords.ADD_REMINDER, color = colors.primary) }
            }
        }
        Field(ItemWords.LABEL, indent) {
            val label = row.label
            if (label == null) {
                Text(ItemWords.ADD_LABEL, color = colors.primary, modifier = Modifier.padding(vertical = 14.dp))
            } else {
                Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(dotColor(label.color, colors.surface, isSystemInDarkTheme()), CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(label.name, color = colors.onSurface)
                }
            }
        }
        Field(ItemWords.NOTES, indent) { Text(ItemWords.ADD_NOTE, color = colors.primary, modifier = Modifier.padding(vertical = 14.dp)) }
        // SPEC:R256: to the Trash, with Undo; a repeating item goes with its whole series, so the button says so.
        OutlinedButton({ onDelete(i) }, Modifier.padding(top = 8.dp).testTag("page:delete")) {
            Text(if (i.recurrence != null) ItemWords.DELETE_SERIES else ItemWords.DELETE)
        }
    }
}

@Composable
private fun Field(name: String, indent: Dp, value: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(indent))
        Box(Modifier.weight(1f)) { value() }
    }
}

/** A sentence as the page reads it: its tappable words in primary, as the sheet draws them. */
private fun sentenceText(words: List<Word>, primary: Color) = buildAnnotatedString {
    for (w in words) {
        if (w.slot == null) append(w.text) else withStyle(SpanStyle(color = primary)) { append(w.text) }
    }
}

/** The item page's words: the approved `item-page-m3-*.html`; those marked provisional are the builder's (R07). */
object ItemWords {
    const val WHEN = "When"
    const val REMINDER = "Reminder"
    const val LABEL = "Label"
    const val NOTES = "Notes"
    const val ADD_REMINDER = "Add a reminder"
    const val ADD_NOTE = "Add a note"
    /** Provisional: an unset label, as "Add a reminder" reads. */
    const val ADD_LABEL = "Add a label"
    /** Provisional: an item with no date. */
    const val ADD_DATE = "Add a date"
    /** SPEC:R249: a schedule the sentence cannot say. */
    const val OWN_RULE = "Repeats by its own rule"
    /** Provisional (SPEC:R256), as a label's page reads. */
    const val DELETE = "Delete"
    /** Provisional: a repeating item's Delete, which takes every day of it. */
    const val DELETE_SERIES = "Delete every repeat"
    /** Provisional: the toast after Delete, as "Label deleted" reads. */
    const val DELETED = "Moved to the Trash"
}

private fun LazyListScope.todayZones(t: Today, h: RowHandlers) {
    val nothing = t.earlier.open.isEmpty() && t.agenda.open.isEmpty()
    if (nothing) {
        item {
            Box(Modifier.fillMaxWidth().padding(vertical = 48.dp).testTag("today:nothing"), contentAlignment = Alignment.Center) {
                Text(TodayWords.NOTHING, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    if (t.earlier.open.isNotEmpty()) {
        item(key = "earlier") {
            Fold("${TodayWords.EARLIER} · ${t.earlier.open.size}", "today:earlier") {
                Column { t.earlier.open.forEach { RowView(it, h) } }
            }
        }
    }
    zone(TodayWords.AGENDA, "agenda", t.agenda, h)
}

private fun LazyListScope.zone(title: String, key: String, zone: TodayZone, h: RowHandlers) {
    if (zone.open.isEmpty() && zone.done.isEmpty()) return
    item(key = "$key:heading") { Heading(title) }
    items(zone.open, key = { "$key:${it.itemId}:${it.occurrence}" }) { RowView(it, h) }
    if (zone.done.isNotEmpty()) {
        item(key = "$key:done") {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Fold("${TodayWords.DONE_TODAY} · ${zone.done.size}", "today:$key:done") {
                    Column { zone.done.forEach { RowView(it, h) } }
                }
            }
        }
    }
}

@Composable
internal fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 32.dp, bottom = 8.dp).semantics { heading() },
    )
}

/** A folded line, "… · n ▾": neutral text, opened in place (decision 15). */
@Composable
internal fun Fold(label: String, tag: String, content: @Composable () -> Unit) {
    var open by rememberSaveable(tag) { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { open = !open }
                .padding(horizontal = 16.dp).testTag(tag)
                .semantics { stateDescription = if (open) "open" else "folded" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (open) " ▴" else " ▾", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) content()
    }
}

/** The capture line at the top of Today: tapping it opens the capture sheet (owner, 2026-11-30). */
@Composable
private fun CaptureLine(onCapture: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp).heightIn(min = 56.dp)
            .background(colors.surfaceContainerHighest, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .clickable(role = Role.Button, onClickLabel = "Capture", onClick = onCapture)
            .testTag("today:capture"),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(TodayWords.PLACEHOLDER, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
        HorizontalDivider(Modifier.align(Alignment.BottomCenter), thickness = 1.dp, color = colors.onSurfaceVariant)
    }
}

internal fun LocalTime.hhmm() = "%02d:%02d".format(hour, minute)

/** What the left column shows: a time, an event's start over its end, or a quiet kind mark. */
fun leftColumn(row: TodayRow): List<String> = when {
    row.at != null && row.endTime != null && row.kind == ItemKind.EVENT -> listOf(row.at!!.hhmm(), row.endTime!!.hhmm())
    row.at != null -> listOf(row.at!!.hhmm())
    row.kind == ItemKind.EVENT -> listOf(TodayWords.EVENT_MARK)
    else -> listOf(TodayWords.TASK_MARK)
}

/** The row as the screen reader reads it: "Dentist, 09:00 to 09:45, label Health" (owner, 2026-11-30). */
fun rowDescription(row: TodayRow): String = buildList {
    add(row.title)
    when {
        row.at != null && row.endTime != null && row.kind == ItemKind.EVENT -> add("${row.at!!.hhmm()} to ${row.endTime!!.hhmm()}")
        row.at != null -> add(row.at!!.hhmm())
    }
    row.label?.let { add("label ${it.name}") }
}.joinToString(", ")

/** An item row (T1.2 D in Material 3): 56 dp, the left column, the title wrapping, the Done circle for a task. */
@Composable
private fun RowView(row: TodayRow, h: RowHandlers) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.bodySmall
    // The time column grows with the text: as wide as "00:00" at the current size.
    val column = with(LocalDensity.current) { measurer.measure("00:00", small).size.width.toDp() } + 12.dp
    val open = h.isOpen(row)
    Column {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp)
            .testTag("row:${row.itemId}:${row.occurrence ?: ""}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(column).clearAndSetSemantics { }, verticalArrangement = Arrangement.Center) {
            leftColumn(row).forEach { Text(it, style = small, color = colors.onSurfaceVariant) }
            row.label?.let { label ->
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(8.dp).background(dotColor(label.color, colors.surface, isSystemInDarkTheme()), CircleShape))
            }
        }
        // A tap on the title opens the item's page in place, and another closes it (M1 step 2).
        Text(
            row.title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (open) FontWeight.Medium else FontWeight.Normal,
            color = if (row.done) colors.onSurfaceVariant else colors.onSurface,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = if (open) "Close" else "Open") { h.toggle(row) }
                .padding(vertical = 12.dp)
                .semantics { contentDescription = rowDescription(row); stateDescription = if (open) "open" else "closed" }
                .testTag("title:${row.itemId}"),
        )
        if (row.kind == ItemKind.TASK) DoneCircle(row, h.tick, h.untick)
    }
    if (open) h.page(row)
    }
}

/** A label's dot, its lightness moved, hue kept, until it reaches 3:1 against the surface (owner, 2026-11-30). */
fun dotColor(argb: Long, surface: Color, dark: Boolean): Color =
    moved(Color(argb.toInt()), listOf(surface), MARK_CONTRAST, lighter = dark) ?: Color(argb.toInt())

/** The Done circle, 48 dp to touch: its outline at 8.1:1, filled with a tick once done; tapping a done one opens it again. */
@Composable
private fun DoneCircle(row: TodayRow, tick: (TodayRow) -> Unit, untick: (TodayRow) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(48.dp).clickable(role = Role.Checkbox, onClickLabel = if (row.done) "Not done" else "Done") {
            if (row.done) untick(row) else tick(row)
        }.semantics { stateDescription = if (row.done) "done" else "not done" }.testTag("done:${row.itemId}"),
        contentAlignment = Alignment.Center,
    ) {
        val circle = Modifier.size(22.dp)
        if (row.done) {
            Box(circle.background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                Text("✓", color = colors.onPrimary, style = MaterialTheme.typography.labelSmall)
            }
        } else {
            Box(circle.border(2.dp, colors.onSurfaceVariant, CircleShape))
        }
    }
}

/** The Undo toast (T1.8): "n done · Undo all", merged, above the bar, swiped away. */
@Composable
internal fun UndoToast(count: Int, onUndo: () -> Unit, onGone: () -> Unit, modifier: Modifier, text: String = "$count ${TodayWords.DONE}") {
    var dx by remember { mutableFloatStateOf(0f) }
    val gone = with(LocalDensity.current) { 120.dp.toPx() }
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()
            .offset { IntOffset(dx.roundToInt(), 0) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { if (abs(dx) > gone) onGone() else dx = 0f },
                    onHorizontalDrag = { _, d -> dx += d },
                )
            }
            .testTag("toast"),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.weight(1f))
            TextButton(onUndo, Modifier.testTag("toast:undo")) {
                Text(
                    if (count > 1) TodayWords.UNDO_ALL else TodayWords.UNDO,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}
