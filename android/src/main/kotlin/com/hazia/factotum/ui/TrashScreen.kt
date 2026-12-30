package com.hazia.factotum.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hazia.factotum.data.trash.TrashKind
import com.hazia.factotum.data.trash.Trashed
import kotlinx.coroutines.Job
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** The Trash's words: the approved mockups' (`docs/screens/m1/trash-m3-*`, `trash-select-m3-*`); the rest provisional (R07). */
object TrashWords {
    const val TITLE = "Trash"
    const val EMPTY_TRASH = "Hold to empty Trash"
    const val KEPT = "Kept until you empty it. Restore or delete forever from a selection: press and hold a row, or ✎."
    const val RESTORE = "Restore"
    const val DELETE_FOREVER = "Delete forever"
    const val TODAY = "Deleted today"
    const val YESTERDAY = "Deleted yesterday"

    // Provisional (R07).
    const val NOTHING = "Nothing in the Trash."
    const val CLOSE = "Close selection"
    const val NAME_TAKEN = "kept in the Trash: another label has its name now"
}

/** A group's heading: the mockup's Items, Habits and Labels; the others provisional. */
fun TrashKind.heading(): String = when (this) {
    TrashKind.ITEM -> "Items"
    TrashKind.HABIT -> "Habits"
    TrashKind.LABEL -> "Labels"
    TrashKind.TRACKER -> "Trackers"
    TrashKind.ACTIVITY -> "Activities"
    TrashKind.CHECKLIST -> "Checklists"
    TrashKind.PAGE -> "Pages"
    TrashKind.CHART -> "Charts"
}

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/**
 * When a row went, by the day it went on here: "Deleted today", "Deleted yesterday", "Deleted 28 Nov", and the year when it
 * is not this one ("Deleted 28 Nov 2025", provisional). [deletedAt] is the deletion's stamp, wall-clock milliseconds.
 */
fun deletedWords(deletedAt: Long, today: LocalDate, zone: TimeZone): String {
    val day = Instant.fromEpochMilliseconds(deletedAt).toLocalDateTime(zone).date
    return when (day) {
        today -> TrashWords.TODAY
        today.minus(DatePeriod(days = 1)) -> TrashWords.YESTERDAY
        else -> "Deleted ${day.day} ${MONTHS[day.month.ordinal]}" + if (day.year != today.year) " ${day.year}" else ""
    }
}

/** What the Trash does (SPEC:R253). */
class TrashActions(
    val load: suspend () -> List<Trashed>? = { emptyList() },
    /** Restores these; returns those kept back (a label whose name was taken since). */
    val restore: suspend (List<Trashed>) -> List<Trashed> = { emptyList() },
    val deleteForever: suspend (List<Trashed>) -> Unit = {},
    /** Empty Trash: deletes forever exactly the list shown, never what came in after it was drawn. */
    val empty: suspend (List<Trashed>) -> Unit = {},
    val today: () -> LocalDate,
    val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
)

private fun Trashed.key() = "${kind.name}:$id"

/** The Trash's state, kept by the screen that also draws its selection header in the app's header. */
@Stable
class TrashState {
    var shown by mutableStateOf<List<Trashed>?>(null)
    var selecting by mutableStateOf(false)
    var selected by mutableStateOf(emptySet<String>())
    /** Labels a Restore kept back, named until the next action. */
    var keptBack by mutableStateOf(emptyList<String>())
    internal var version by mutableStateOf(0)

    fun select() { selecting = true }
    fun close() { selecting = false; selected = emptySet() }
    fun toggle(t: Trashed) {
        val k = t.key()
        selected = if (k in selected) selected - k else selected + k
        if (selected.isEmpty()) selecting = false
    }
    fun chosen(): List<Trashed> = shown.orEmpty().filter { it.key() in selected }
    fun reload() { version++ }
}

/** How long a held button takes to act (provisional). */
const val HOLD_MS = 1_000L

/**
 * A button that acts only when held for [HOLD_MS], filling as it is held; let go early and nothing happens (T1.8: Empty
 * Trash and Delete forever cannot be undone). Screen readers get it as a long-press action.
 */
@Composable
fun HoldButton(text: String, tag: String, onHeld: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(0f) }
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.heightIn(min = 48.dp).clip(shape).border(1.dp, colors.error, shape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onLongClick(text) { onHeld(); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    // Timed by frames, so the fill moves with what is drawn (and a test's clock drives it).
                    val filling: Job = scope.launch {
                        val start = withFrameMillis { it }
                        while (true) {
                            val now = withFrameMillis { it }
                            progress = ((now - start).toFloat() / HOLD_MS).coerceAtMost(1f)
                            if (progress >= 1f) { onHeld(); break }
                        }
                    }
                    waitForUpOrCancellation()
                    filling.cancel()
                    progress = 0f
                }
            }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(colors.errorContainer))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = colors.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
    }
}

/**
 * The header while rows are selected (T1.8, approved 2026-11-30): "✕ n selected", then Restore and a held Delete forever;
 * under 360 dp the two drop to a line of their own.
 */
@Composable
fun TrashSelectionHeader(state: TrashState, actions: TrashActions) {
    val scope = rememberCoroutineScope()
    val n = state.selected.size
    fun act(block: suspend (List<Trashed>) -> Unit) {
        val chosen = state.chosen()
        if (chosen.isEmpty()) return
        scope.launch { block(chosen); state.close(); state.reload() }
    }
    val buttons: @Composable () -> Unit = {
        androidx.compose.material3.TextButton({ act { state.keptBack = actions.restore(it).map { t -> t.title } } }, Modifier.testTag("trash:restore")) {
            Text(TrashWords.RESTORE)
        }
        Spacer(Modifier.width(8.dp))
        HoldButton(TrashWords.DELETE_FOREVER, "trash:delete-forever", onHeld = { act { state.keptBack = emptyList(); actions.deleteForever(it) } })
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        BoxWithConstraints(Modifier.statusBarsPadding().fillMaxWidth().testTag("trash:selection")) {
            val narrow = maxWidth < 360.dp
            Column {
                Row(Modifier.fillMaxWidth().height(ShellSizes.header).padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(state::close, Modifier.semantics { contentDescription = TrashWords.CLOSE }.testTag("trash:close")) { Text("✕") }
                    Text("$n selected", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (!narrow) buttons()
                }
                if (narrow) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        buttons()
                    }
                }
            }
        }
    }
}

/**
 * The Trash (SPEC:R253): every kind deleted, grouped and latest first, kept until emptied. A press and hold on a row, or
 * the header's ✎ ([TrashState.select]), selects; Empty Trash takes exactly the rows shown.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrashScreen(refresh: Any, state: TrashState, actions: TrashActions, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(refresh, state.version) { state.shown = actions.load() }
    val shown = state.shown ?: return
    val today = actions.today()
    val zone = actions.zone()
    LazyColumn(modifier.fillMaxSize().testTag("trash")) {
        item {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (shown.isNotEmpty()) {
                    HoldButton(TrashWords.EMPTY_TRASH, "trash:empty", onHeld = {
                        scope.launch { actions.empty(shown); state.keptBack = emptyList(); state.close(); state.reload() }
                    }, Modifier.align(Alignment.End))
                }
                Text(
                    if (shown.isEmpty()) TrashWords.NOTHING else TrashWords.KEPT,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // The sign ✎ is said as the name its button in the header has.
                    modifier = Modifier.testTag("trash:line").semantics { if (shown.isNotEmpty()) contentDescription = TrashWords.KEPT.replace("✎", "Edit") },
                )
                state.keptBack.forEach {
                    Text("$it ${TrashWords.NAME_TAKEN}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("trash:kept"))
                }
            }
        }
        shown.groupBy { it.kind }.forEach { (kind, rows) ->
            item(key = "heading:${kind.name}") {
                Text(kind.heading(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
            }
            items(rows, key = { it.key() }) { t ->
                val on = t.key() in state.selected
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .combinedClickable(
                            onClick = { if (state.selecting) state.toggle(t) },
                            onLongClick = { state.select(); if (!on) state.toggle(t) },
                        )
                        .padding(horizontal = 16.dp)
                        .testTag("trash:${t.key()}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.selecting) {
                        Checkbox(on, { state.toggle(t) }, Modifier.semantics { contentDescription = "Select, ${t.title}" }.testTag("trash-check:${t.key()}"))
                        Spacer(Modifier.width(8.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(t.title, style = MaterialTheme.typography.bodyLarge)
                        Text(deletedWords(t.deletedAt, today, zone), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
