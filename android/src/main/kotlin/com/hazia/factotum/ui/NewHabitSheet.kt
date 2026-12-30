package com.hazia.factotum.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazia.factotum.core.habit.Connective
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.habit.HabitTimes
import com.hazia.factotum.data.item.HabitIf
import com.hazia.factotum.data.item.IfChoice
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime

/** The New habit sheet's words. T3a.2 drew the sentence; the rest is provisional (R07). */
object HabitWords {
    const val NEW_HABIT = "New habit"
    const val ADD = "Add"
    const val CANCEL = "Cancel"
    const val AVAILABLE_IFS = "Available ifs"
    const val THEN = "then"
    const val SOMETHING = "something"
    const val THE_HABIT = "the habit"
    const val EVERY_DAY = "every day"
    const val NO_SET_TIME = "no set time"
    const val AT = "at"
    const val AND = "and"
    const val ADD_TIME = "+ time"
    const val ENERGY = "energy"
    const val A_NEW_IF = "A new if, with this one habit"
    const val ADD_ANYWAY = "Add anyway"
    const val ADDED = "Habit added"
    const val LOGGED = "Logged"
    const val ADD_A_HABIT = "Add a habit"
    const val NONE_YET = "No habits yet."
    const val ANY_TIME = "Any time"
    const val TODAY = "today"
    const val STEPS = "steps"
    const val OF = "of"
    const val LOG = "Log"
    const val ROUTINES = "Routines"
}

/** A connective as the sentence starts with it. */
fun Connective.word(): String = name.lowercase().replaceFirstChar { it.uppercase() }

/** An energy level as a chip and the sentence name it. */
fun Energy.word(): String = name.lowercase().replaceFirstChar { it.uppercase() }

/** Weekdays as the sentence names them: "every day", else "Mon, Wed, Fri". */
fun daysWords(days: Set<DayOfWeek>): String =
    if (days.size == 7) HabitWords.EVERY_DAY else DayOfWeek.entries.filter { it in days }.joinToString(", ") { it.short() }

private fun DayOfWeek.short() = name.take(3).lowercase().replaceFirstChar { it.uppercase() }

/** Times as the sentence names them: "no set time", "at 07:00", "at 07:00 and 20:00" (T3a.2: "and" between boxes). */
fun timesWords(times: List<LocalTime>): String =
    if (times.isEmpty()) HabitWords.NO_SET_TIME else "${HabitWords.AT} " + times.sorted().joinToString(" ${HabitWords.AND} ") { it.hhmm() }

/**
 * What the New habit sheet holds (SPEC:R251): the if's connective and premise, the if chosen from the list
 * while its words are as chosen, the habit's name, its days and times, and its energy (none chosen: Mid).
 */
data class HabitDraft(
    val connective: Connective = Connective.IF,
    val premise: String = "",
    val chosenIf: String? = null,
    val title: String = "",
    val days: Set<DayOfWeek> = HabitTimes.EVERY_DAY,
    val times: List<LocalTime> = emptyList(),
    val energy: Energy? = null,
) {
    /** Add appears once the premise and the habit are written (T3a.2c). */
    val ready: Boolean get() = premise.isNotBlank() && title.isNotBlank()

    /** Takes [f]'s words: a habit shares an if only when it is chosen from the list (SPEC:R221). */
    fun choose(f: HabitIf) = copy(connective = f.connective, premise = f.premise, chosenIf = f.id)

    /** The if chosen, while its words are still as chosen; else a new if of these words. */
    fun takes(ifs: List<HabitIf>): IfChoice =
        chosenIf?.let { id -> ifs.firstOrNull { it.id == id && it.connective == connective && it.premise == premise.trim() } }
            ?.let { IfChoice.Existing(it.id) } ?: IfChoice.New(connective, premise.trim())

    fun habitTimes() = HabitTimes(days, times.distinct().sorted())
}

/** An if as a chip, a header or a question names it: a routine's name, else its words ("After waking"). */
fun HabitIf.label(): String = name ?: "${connective.word()} $premise"

/** What Add will do, said under the sentence (T3a.2c's readout). */
fun readout(d: HabitDraft, ifs: List<HabitIf>): String = when (val t = d.takes(ifs)) {
    is IfChoice.Existing -> ifs.first { it.id == t.ifId }.let { f -> "Joins “${f.label()}” as step ${f.steps.size + 1}" }
    is IfChoice.New -> HabitWords.A_NEW_IF
}

/** A value with Undo and Redo, each change one step, as the When sheet keeps its sentence. */
class History<T>(first: T) {
    var now by mutableStateOf(first)
        private set
    private var past by mutableStateOf(listOf<T>())
    private var future by mutableStateOf(listOf<T>())
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun set(next: T) {
        if (next == now) return
        past = past + now
        future = emptyList()
        now = next
    }

    fun undo() {
        if (past.isEmpty()) return
        future = listOf(now) + future
        now = past.last()
        past = past.dropLast(1)
    }

    fun redo() {
        if (future.isEmpty()) return
        past = past + now
        now = future.first()
        future = future.drop(1)
    }
}

private enum class Opened { CONNECTIVE, DAYS, TIME, ENERGY }

/**
 * The New habit sheet (T3a.2 in Material 3, SPEC:R251): Cancel, the title and Add over the available ifs,
 * then the sentence "If [something] then [the habit], every day, no set time, energy." with its blanks typed
 * in place, its tappable words opening their choices above it, and the readout with Undo and Redo at the foot.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewHabitSheet(ifs: List<HabitIf>, onAdd: (HabitDraft) -> Unit, onCancel: () -> Unit) {
    val history = remember { History(HabitDraft()) }
    val d = history.now
    var opened by remember { mutableStateOf<Opened?>(null) }
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onCancel, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = Modifier.testTag("new-habit")) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onCancel, Modifier.testTag("habit:cancel")) { Text(HabitWords.CANCEL) }
                Text(HabitWords.NEW_HABIT, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                if (d.ready) Button({ onAdd(d) }, Modifier.testTag("habit:add")) { Text(HabitWords.ADD) }
            }
            when (opened) {
                null -> if (ifs.isNotEmpty()) {
                    Text("${HabitWords.AVAILABLE_IFS} · ${ifs.size}", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ifs.forEach { f -> Choice(f.label(), d.chosenIf == f.id, tag = "if:${f.id}") { history.set(d.choose(f)) } }
                    }
                }
                Opened.CONNECTIVE -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Connective.entries.forEach { c -> Choice(c.word(), d.connective == c) { history.set(d.copy(connective = c)); opened = null } }
                }
                Opened.DAYS -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice(HabitWords.EVERY_DAY, d.days.size == 7) { history.set(d.copy(days = HabitTimes.EVERY_DAY)) }
                    DayOfWeek.entries.forEach { day ->
                        Choice(day.short(), day in d.days && d.days.size < 7, tag = "day:${day.name}") {
                            val picked = if (d.days.size == 7) setOf(day) else if (day in d.days) d.days - day else d.days + day
                            history.set(d.copy(days = picked.ifEmpty { HabitTimes.EVERY_DAY }))
                        }
                    }
                }
                Opened.TIME -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
                    Choice(HabitWords.NO_SET_TIME, d.times.isEmpty()) { history.set(d.copy(times = emptyList())) }
                    d.times.forEachIndexed { i, t ->
                        if (i > 0) Text(HabitWords.AND, Modifier.align(Alignment.CenterVertically))
                        TimeField(t, "habit:time:$i") { picked -> history.set(d.copy(times = d.times.mapIndexed { j, o -> if (j == i) picked else o }.distinct().sorted())) }
                    }
                    Choice(HabitWords.ADD_TIME, false, tag = "habit:add-time") {
                        val next = d.times.maxOrNull()?.let { LocalTime((it.hour + 1) % 24, it.minute) } ?: LocalTime(8, 0)
                        history.set(d.copy(times = (d.times + next).distinct().sorted()))
                    }
                }
                Opened.ENERGY -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Energy.HIGH, Energy.MID, Energy.LOW).forEach { e -> Choice(e.word(), d.energy == e) { history.set(d.copy(energy = e)); opened = null } }
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            val big = TextStyle(fontSize = 20.sp, color = colors.onSurface)
            val tappable = big.copy(color = colors.primary, textDecoration = TextDecoration.Underline)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Word(d.connective.word(), tappable, "habit:connective") { opened = if (opened == Opened.CONNECTIVE) null else Opened.CONNECTIVE }
                Blank(d.premise, HabitWords.SOMETHING, big, "habit:premise") { history.set(d.copy(premise = it)) }
                Text(HabitWords.THEN, style = big)
                Blank(d.title, HabitWords.THE_HABIT, big, "habit:title") { history.set(d.copy(title = it)) }
                Word(daysWords(d.days) + ",", tappable, "habit:days") { opened = if (opened == Opened.DAYS) null else Opened.DAYS }
                Word(timesWords(d.times) + ",", tappable, "habit:times") { opened = if (opened == Opened.TIME) null else Opened.TIME }
                Word((d.energy?.let { "${it.word().lowercase()} ${HabitWords.ENERGY}" } ?: HabitWords.ENERGY) + ".", tappable, "habit:energy") {
                    opened = if (opened == Opened.ENERGY) null else Opened.ENERGY
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(readout(d, ifs), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f).testTag("habit:readout"))
                TextButton(history::undo, enabled = history.canUndo, modifier = Modifier.testTag("habit:undo")) { Text("↶", Modifier.semantics { contentDescription = WhenWords.UNDO }) }
                TextButton(history::redo, enabled = history.canRedo, modifier = Modifier.testTag("habit:redo")) { Text("↷", Modifier.semantics { contentDescription = WhenWords.REDO }) }
            }
        }
    }
}

@Composable
private fun Word(text: String, style: TextStyle, tag: String, onClick: () -> Unit) {
    TextButton(onClick, Modifier.testTag(tag)) { Text(text, style = style) }
}

/** A blank of the sentence, typed in place: its hint until written, underlined either way (T3a.2c). */
@Composable
private fun Blank(value: String, hint: String, style: TextStyle, tag: String, onValue: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value, onValue,
        textStyle = style,
        singleLine = true,
        cursorBrush = SolidColor(colors.primary),
        modifier = Modifier.widthIn(min = 96.dp).padding(vertical = 8.dp).testTag(tag),
        decorationBox = { inner ->
            Column {
                Box {
                    if (value.isEmpty()) Text(hint, style = style.copy(color = colors.onSurfaceVariant))
                    inner()
                    if (value.isNotEmpty()) FieldName(hint)
                }
                HorizontalDivider(thickness = 1.dp, color = colors.onSurfaceVariant)
            }
        },
    )
}

/** Asked before a routine would lose the new step (SPEC:R242): its window misses every time the habit has. */
@Composable
fun AddAnyway(routine: String, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        confirmButton = { TextButton(onYes, Modifier.testTag("habit:anyway")) { Text(HabitWords.ADD_ANYWAY) } },
        dismissButton = { TextButton(onNo, Modifier.testTag("habit:not-anyway")) { Text(HabitWords.CANCEL) } },
        text = { Text("Its times fall outside “$routine”, so it would not show in that routine's run.") },
    )
}
