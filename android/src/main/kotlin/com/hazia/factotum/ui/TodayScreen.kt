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
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.Today
import com.hazia.factotum.data.item.TodayRow
import com.hazia.factotum.data.item.TodayZone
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
)

/**
 * Today in M1 (SPEC:R248; owner, 2026-11-30): the capture line, "Still open from earlier · n" folded, the
 * agenda, each zone ending in "Done today · n". Read again whenever [refresh] changes, as after a sync pass
 * or a capture. Ticking shows the merged Undo toast for 7 s, above the bar, swiped away.
 */
@Composable
fun TodayScreen(refresh: Any?, actions: TodayActions, onCapture: () -> Unit, modifier: Modifier = Modifier) {
    var version by remember { mutableStateOf(0) }
    var today by remember { mutableStateOf<Today?>(null) }
    LaunchedEffect(refresh, version) { actions.load()?.let { today = it } }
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
    Box(modifier.testTag("screen:TODAY")) {
        val t = today
        LazyColumn(
            Modifier.fillMaxSize(),
            // While the toast shows, the list gets 64 dp at its foot, so the row under it can be scrolled clear.
            contentPadding = PaddingValues(bottom = if (toast.isEmpty()) 16.dp else 64.dp),
        ) {
            item { CaptureLine(onCapture) }
            if (t != null) todayZones(t, tick, untick)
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
        }
    }
}

private fun LazyListScope.todayZones(t: Today, tick: (TodayRow) -> Unit, untick: (TodayRow) -> Unit) {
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
                Column { t.earlier.open.forEach { RowView(it, tick, untick) } }
            }
        }
    }
    zone(TodayWords.AGENDA, "agenda", t.agenda, tick, untick)
}

private fun LazyListScope.zone(title: String, key: String, zone: TodayZone, tick: (TodayRow) -> Unit, untick: (TodayRow) -> Unit) {
    if (zone.open.isEmpty() && zone.done.isEmpty()) return
    item(key = "$key:heading") { Heading(title) }
    items(zone.open, key = { "$key:${it.itemId}:${it.occurrence}" }) { RowView(it, tick, untick) }
    if (zone.done.isNotEmpty()) {
        item(key = "$key:done") {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Fold("${TodayWords.DONE_TODAY} · ${zone.done.size}", "today:$key:done") {
                    Column { zone.done.forEach { RowView(it, tick, untick) } }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 32.dp, bottom = 8.dp).semantics { heading() },
    )
}

/** A folded line, "… · n ▾": neutral text, opened in place (decision 15). */
@Composable
private fun Fold(label: String, tag: String, content: @Composable () -> Unit) {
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

private fun LocalTime.hhmm() = "%02d:%02d".format(hour, minute)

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
private fun RowView(row: TodayRow, tick: (TodayRow) -> Unit, untick: (TodayRow) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.bodySmall
    // The time column grows with the text: as wide as "00:00" at the current size.
    val column = with(LocalDensity.current) { measurer.measure("00:00", small).size.width.toDp() } + 12.dp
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
        Text(
            row.title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (row.done) colors.onSurfaceVariant else colors.onSurface,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp).semantics { contentDescription = rowDescription(row) },
        )
        if (row.kind == ItemKind.TASK) DoneCircle(row, tick, untick)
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
private fun UndoToast(count: Int, onUndo: () -> Unit, onGone: () -> Unit, modifier: Modifier) {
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
            Text("$count ${TodayWords.DONE}", color = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.weight(1f))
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
