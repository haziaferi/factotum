package com.hazia.factotum.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.habit.HabitTimes
import com.hazia.factotum.data.item.Counted
import com.hazia.factotum.data.item.HabitEntry
import com.hazia.factotum.data.item.HabitIf
import com.hazia.factotum.data.item.HabitLine
import com.hazia.factotum.data.item.HabitsDay
import com.hazia.factotum.data.item.IfChoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/** What the Habits screen reads and writes; each does nothing until the data layer is wired in. */
class HabitActions(
    val load: suspend () -> HabitsDay? = { null },
    val log: suspend (HabitLine) -> Boolean = { false },
    val unlog: suspend (HabitLine) -> Boolean = { false },
    val setFilter: suspend (Energy) -> Unit = {},
    val ifs: suspend () -> List<HabitIf> = { emptyList() },
    val create: suspend (String, IfChoice, HabitTimes, Energy) -> Added? = { _, _, _, _ -> null },
    val delete: suspend (String) -> Unit = {},
    /** Runs several writes that are one change to the person to their end, though the screen is left between two of them. */
    val outliving: suspend (suspend () -> Unit) -> Unit = { it() },
)

/** What Add did: the habit made, or a routine that would miss it asking first, with [Asks.anyway] to add it all the same. */
sealed interface Added {
    data class Made(val id: String) : Added
    class Asks(val routine: String, val anyway: suspend () -> String?) : Added
}

/** A block's name, or the default five's until named (provisional: Tendril's defaults carry no name). */
fun sectionName(blockId: String?, name: String?): String = name ?: when (blockId) {
    "block-morning" -> "Morning"
    "block-midday" -> "Midday"
    "block-afternoon" -> "Afternoon"
    "block-evening" -> "Evening"
    "block-night" -> "Night"
    null -> HabitWords.ANY_TIME
    else -> HabitWords.ANY_TIME
}

/** A number habit's day as its row says it, never as a fraction (Tendril): "3 glasses today". */
fun countedWords(c: Counted): String {
    val n = if (c.amount % 1.0 == 0.0) c.amount.toLong().toString() else c.amount.toString()
    return listOfNotNull(n, c.unit, HabitWords.TODAY).joinToString(" ")
}

/** "2 of 3 steps" under a routine's header while the energy filter hides some (SPEC:R223). */
fun stepsWords(shown: Int, total: Int): String = "$shown ${HabitWords.OF} $total ${HabitWords.STEPS}"

/** The last Log made here and how to take it back. */
private class Undoable(val text: String, val undo: suspend () -> Unit)

/**
 * Habits (T3a in Material 3, SPEC:R251): the energy chips High · Mid · Low, then each time block's habits,
 * a routine's name over its if with its steps under it, a lone habit's if above its title, Done or Log on
 * the right; Logged habits fold into "Done today". Its reorder in Edit and its label filter row come later.
 */
@Composable
fun HabitsScreen(refresh: Any?, actions: HabitActions, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    val day by produceState<HabitsDay?>(null, refresh, version) { value = actions.load() }
    var undoable by remember { mutableStateOf<Undoable?>(null) }
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(undoable) {
        if (undoable != null) {
            delay(TOAST_MILLIS)
            undoable = null
        }
    }
    val handlers = HabitHandlers(
        log = { line ->
            scope.launch {
                if (actions.log(line)) undoable = Undoable(if (line.counted != null) HabitWords.LOGGED else "1 ${TodayWords.DONE}") { actions.unlog(line) }
                version++
            }
        },
        unlog = { line -> scope.launch { actions.unlog(line); version++ } },
    )
    Box(modifier) {
        LazyColumn(Modifier.fillMaxSize().testTag("habits")) {
            item(key = "energy") {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Energy.HIGH, Energy.MID, Energy.LOW).forEach { e ->
                        Choice(e.word(), day?.filter == e, tag = "energy:${e.name}") { scope.launch { actions.setFilter(e); version++ } }
                    }
                }
            }
            day?.let { d -> habitSections(d, handlers) }
            item(key = "add") {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { adding = true }.padding(horizontal = 16.dp).testTag("habits:add"),
                    contentAlignment = Alignment.CenterStart,
                ) { Text(HabitWords.ADD_A_HABIT, color = MaterialTheme.colorScheme.primary) }
            }
        }
        undoable?.let { u ->
            UndoToast(1, onUndo = { undoable = null; scope.launch { u.undo(); version++ } }, onGone = { undoable = null }, Modifier.align(Alignment.BottomCenter), text = u.text)
        }
    }
    if (adding) NewHabitFlow(actions, scope, onTakenBack = { version++ }, onDone = { id -> adding = false; version++; id?.let { undoable = Undoable(HabitWords.ADDED) { actions.delete(it) } } })
}

/**
 * The sheet, and the question a routine asks before it would miss the new step (SPEC:R242). It adds in [scope], the screen's,
 * as an add can wait out a sync pass and end after Cancel: the habit then goes as with Undo, though the screen was left too,
 * and [onTakenBack] is called.
 */
@Composable
private fun NewHabitFlow(actions: HabitActions, scope: CoroutineScope, onTakenBack: () -> Unit, onDone: (String?) -> Unit) {
    val ifs by produceState<List<HabitIf>?>(null) { value = actions.ifs() }
    var asking by remember { mutableStateOf<Added.Asks?>(null) }
    // One Add at a time, as a second tap while the first is saving would make the habit twice.
    var adding by remember { mutableStateOf(false) }
    // Read where the add ends, which is not the screen's thread.
    val cancelled = remember { AtomicBoolean() }
    val known = ifs ?: return
    // A write that did not go through (null) leaves the sheet open with its words, as the capture sheet does.
    fun add(write: suspend () -> Unit) {
        if (adding) return
        adding = true
        scope.launch { try { write() } finally { adding = false } }
    }
    suspend fun make(by: suspend () -> Added?) {
        var added: Added? = null
        var takenBack = false
        actions.outliving {
            added = by()
            (added as? Added.Made)?.takeIf { cancelled.get() }?.let { actions.delete(it.id); takenBack = true }
        }
        when (val a = added) {
            is Added.Made -> if (cancelled.get()) {
                // Cancel tapped just as the add ended.
                if (!takenBack) actions.delete(a.id)
                onTakenBack()
            } else {
                onDone(a.id)
            }
            is Added.Asks -> asking = a
            null -> Unit
        }
    }
    NewHabitSheet(known, onAdd = { d ->
        add { make { actions.create(d.title.trim(), d.takes(known), d.habitTimes(), d.energy ?: Energy.DEFAULT) } }
    }, onCancel = { cancelled.set(true); onDone(null) })
    asking?.let { asks ->
        // The sheet stays under the question: No leaves its words as written.
        AddAnyway(asks.routine, onYes = { asking = null; add { make { asks.anyway()?.let(Added::Made) } } }, onNo = { asking = null })
    }
}

/** What a habit row's right edge does. */
class HabitHandlers(val log: (HabitLine) -> Unit, val unlog: (HabitLine) -> Unit)

private fun LazyListScope.habitSections(d: HabitsDay, h: HabitHandlers) {
    if (d.sections.isEmpty() && d.done.isEmpty()) {
        item(key = "none") {
            Box(Modifier.fillMaxWidth().padding(vertical = 48.dp).testTag("habits:none"), contentAlignment = Alignment.Center) {
                Text(HabitWords.NONE_YET, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    d.sections.forEach { s ->
        item(key = "section:${s.blockId}") { Heading(sectionName(s.blockId, s.name)) }
        s.entries.keyed { if (it is HabitEntry.Single) "line:${it.line.key()}" else "routine:${(it as HabitEntry.Routine).ifId}" }.forEach { (key, e) ->
            when (e) {
                is HabitEntry.Single -> item(key = key) { HabitRow(e.line, h) }
                is HabitEntry.Routine -> {
                    item(key = key) { RoutineHeader(e) }
                    e.steps.keyed { "step:${e.ifId}:${it.key()}" }.forEach { (k, line) -> item(key = k) { HabitRow(line, h) } }
                }
            }
        }
    }
    doneFold(d.done, "habits:done", h)
}

/** "Done today · n", the Logged rows folded (decision 15), as on Today. */
internal fun LazyListScope.doneFold(done: List<HabitLine>, tag: String, h: HabitHandlers) {
    if (done.isEmpty()) return
    item(key = tag) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Fold("${TodayWords.DONE_TODAY} · ${done.size}", tag) { Column { done.forEach { HabitRow(it, h) } } }
        }
    }
}

internal fun HabitLine.key() = "$habitId:${occurrence ?: ""}"

/** A routine's header: its name over its if, or its if alone, and how many steps show while the filter hides some. */
@Composable
private fun RoutineHeader(r: HabitEntry.Routine) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(start = 16.dp + timeColumn(), end = 16.dp, top = 16.dp).semantics(mergeDescendants = true) { }.testTag("routine:${r.ifId}")) {
        val cue = "${r.cue.connective.word()} ${r.cue.premise}"
        Text(r.name ?: cue, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = colors.onSurface)
        if (r.name != null) Text(cue, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        if (r.shown < r.total) Text(stepsWords(r.shown, r.total), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.testTag("routine:${r.ifId}:shown"))
    }
}

/** The time column, as wide as "00:00" at the current text size, as Today's. */
@Composable
private fun timeColumn() = with(LocalDensity.current) {
    rememberTextMeasurer().measure("00:00", MaterialTheme.typography.bodySmall).size.width.toDp()
} + 12.dp

/**
 * A habit row (the approved item row): 56 dp, its time on the left, a lone habit's if above its title, a number
 * habit's day after it; Done on the right, or Log for a number habit, which Logs its amount again each tap.
 */
@Composable
internal fun HabitRow(line: HabitLine, h: HabitHandlers) {
    val colors = MaterialTheme.colorScheme
    val small = MaterialTheme.typography.bodySmall
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp).testTag("habit:${line.key()}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(timeColumn()).clearAndSetSemantics { }) { line.at?.let { Text(it.hhmm(), style = small, color = colors.onSurfaceVariant) } }
        Column(Modifier.weight(1f).padding(vertical = 8.dp).semantics(mergeDescendants = true) { contentDescription = habitDescription(line) }) {
            line.cue?.let { Text("${it.connective.word()} ${it.premise}", style = small, color = colors.onSurfaceVariant) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(line.title, style = MaterialTheme.typography.bodyLarge, color = if (line.done) colors.onSurfaceVariant else colors.onSurface)
                line.counted?.let { Text(" · ${countedWords(it)}", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) }
            }
        }
        if (line.counted != null) {
            TextButton({ h.log(line) }, Modifier.heightIn(min = 48.dp).testTag("log:${line.habitId}")) { Text(HabitWords.LOG, color = colors.primary) }
        } else {
            HabitDone(line, h)
        }
    }
}

/** The screen reader's line: "Take vitamins, 08:30, After the walk", and a number habit's day. */
fun habitDescription(line: HabitLine): String = buildList {
    add(line.title)
    line.at?.let { add(it.hhmm()) }
    line.cue?.let { add("${it.connective.word()} ${it.premise}") }
    line.counted?.let { add(countedWords(it)) }
}.joinToString(", ")

/** The Done circle, as Today's: Logs the occurrence, and a tap on a done one takes its Log back. */
@Composable
private fun HabitDone(line: HabitLine, h: HabitHandlers) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(48.dp).clickable(role = Role.Checkbox, onClickLabel = if (line.done) "Not done" else "Done") {
            if (line.done) h.unlog(line) else h.log(line)
        }.semantics { contentDescription = circleDescription(line.title, line.at); stateDescription = if (line.done) "done" else "not done" }.testTag("done:${line.key()}"),
        contentAlignment = Alignment.Center,
    ) {
        val circle = Modifier.size(22.dp)
        if (line.done) {
            Box(circle.background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                Sign(TICK, colors.onPrimary, MaterialTheme.typography.labelSmall)
            }
        } else {
            Box(circle.border(2.dp, colors.onSurfaceVariant, CircleShape))
        }
    }
}
