package com.hazia.factotum.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazia.factotum.core.schedule.EndKind
import com.hazia.factotum.core.schedule.MonthDay
import com.hazia.factotum.core.schedule.Slot
import com.hazia.factotum.core.schedule.TimeKind
import com.hazia.factotum.core.schedule.When
import com.hazia.factotum.core.schedule.WhenEnd
import com.hazia.factotum.core.schedule.WhenTime
import com.hazia.factotum.core.schedule.WhenUnit
import com.hazia.factotum.core.schedule.Word
import com.hazia.factotum.core.schedule.convertedTo
import com.hazia.factotum.core.schedule.day
import com.hazia.factotum.core.schedule.kind
import com.hazia.factotum.core.schedule.readout
import com.hazia.factotum.core.schedule.words
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

/**
 * The When sheet's words: decision 17's prototype (`docs/screens/t1/when-prototype.html`) and the approved
 * `when-m3.html`. Those marked provisional are the builder's, for the owner to confirm (R07).
 */
object WhenWords {
    const val DONE = "Done"
    const val CANCEL = "Cancel"
    const val UNDO = "Undo"
    const val REDO = "Redo"
    const val AT_RANDOM = "At random"
    const val AFTER_DONE = "After it's done"
    const val STARTING = "Starting"
    const val DAY_OF_MONTH = "Day of the month"
    const val WEEKDAY_OF_MONTH = "Weekday of the month"
    const val LAST_DAY = "Last day"
    const val LAST = "Last"
    const val WEEKDAYS = "Weekdays"
    const val WEEKENDS = "Weekends"
    const val ANY_DAY = "Any day"
    const val ADD_TIME = "+ time"
    const val REMOVE_TIME = "− time"
    const val TIMES_A_DAY = "Times a day"
    const val TO = "to"
    const val AND = "and"
    const val FROM = "From"
    const val BETWEEN = "Between"
    const val EVERY = "Every"
    /** Provisional: the label of the typed day of the month. */
    const val DAY = "Day"
    /** Provisional: the label of the typed count, as the prototype's field suffix. */
    const val TIMES_IN_ALL_SUFFIX = "times in all"
    const val DAYS_SUFFIX = "days"
    /** Provisional: the OK of the time and date dialogs. */
    const val OK = "OK"

    fun timeKind(kind: TimeKind, w: When): String = when (kind) {
        TimeKind.AT -> "At"
        TimeKind.SPAN -> if (w.repeats && (w.unit.withinDay || w.random != null)) BETWEEN else "From–to"
        TimeKind.RANDOM -> "Random time"
        TimeKind.NONE -> if (w.afterDone) "No time" else "All day"
    }

    fun endKind(kind: EndKind): String = when (kind) {
        EndKind.FOREVER -> "Forever"
        EndKind.UNTIL -> "Until"
        EndKind.COUNT -> "Times in all"
        EndKind.FOR_DAYS -> "For days"
    }

    fun unit(u: WhenUnit) = u.name.lowercase() + "s"
}

/** The quick counts the interval offers per unit (the prototype's QUICK). */
private val QUICK = mapOf(
    WhenUnit.MINUTE to listOf(5, 10, 15, 30, 45, 60, 90), WhenUnit.HOUR to listOf(1, 2, 3, 4, 6, 8, 12),
    WhenUnit.DAY to listOf(1, 2, 3, 4, 5, 6), WhenUnit.WEEK to listOf(1, 2, 3, 4, 6, 8),
    WhenUnit.MONTH to listOf(1, 2, 3, 4, 6, 12), WhenUnit.YEAR to listOf(1, 2, 3, 5),
)

private val WEEK = DayOfWeek.entries
private val SHORT = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")

/**
 * The When sheet (decision 17, T1.5 + T1.6; M1's `when-m3.html`): the chooser of the word last tapped above, the
 * sentence in 20 sp at the foot with Undo and Redo under it, and the readout. Every change is one Undo step; Done
 * hands back the sentence, Cancel nothing. [entry] opens a chooser at once: ⋯ › Date opens the date, ⋯ › Repeat
 * the interval.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhenSheet(initial: When, itemId: String, now: LocalDateTime, onDone: (When) -> Unit, onCancel: () -> Unit, entry: Slot? = null) {
    val history = remember { WhenHistory(initial.normalised()) }
    var open by remember { mutableStateOf(entry) }
    var showStart by remember { mutableStateOf(false) }
    val w = history.now
    ModalBottomSheet(onDismissRequest = onCancel, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = Modifier.testTag("when-sheet")) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Chooser(open, w, history::set, onStartMoved = { showStart = true })
            }
            Spacer(Modifier.height(8.dp))
            Sentence(w.words(now.date, showStart), open) { slot ->
                if (slot == Slot.MODE) {
                    history.set(w.copy(repeats = !w.repeats))
                    open = null
                } else {
                    open = if (open == slot) null else slot
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    w.readout(itemId, now),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).testTag("when:readout"),
                )
                TextButton(history::undo, enabled = history.canUndo, modifier = Modifier.testTag("when:undo")) { Text("↶", Modifier.semantics { contentDescription = WhenWords.UNDO }) }
                TextButton(history::redo, enabled = history.canRedo, modifier = Modifier.testTag("when:redo")) { Text("↷", Modifier.semantics { contentDescription = WhenWords.REDO }) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onCancel, Modifier.testTag("when:cancel")) { Text(WhenWords.CANCEL) }
                Spacer(Modifier.width(8.dp))
                Button({ onDone(w.normalised()) }, Modifier.testTag("when:done")) { Text(WhenWords.DONE) }
            }
        }
    }
}

/** The sentence's past and future: every change is one step (owner: one misclick must not lose the work). */
class WhenHistory(first: When) {
    var now by mutableStateOf(first)
        private set
    private var past by mutableStateOf(listOf<When>())
    private var future by mutableStateOf(listOf<When>())
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun set(next: When) {
        val n = next.normalised()
        if (n == now) return
        past = past + now
        future = emptyList()
        now = n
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

/** The sentence in 20 sp: its tappable words in primary, underlined, wrapping at any text size. */
@Composable
private fun Sentence(words: List<Word>, open: Slot?, onTap: (Slot) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val text: AnnotatedString = buildAnnotatedString {
        for (word in words) {
            val slot = word.slot
            if (slot == null) {
                append(word.text)
                continue
            }
            val style = SpanStyle(color = primary, textDecoration = TextDecoration.Underline, fontWeight = if (open == slot) FontWeight.Bold else FontWeight.Medium)
            withLink(LinkAnnotation.Clickable(slot.name, TextLinkStyles(style)) { onTap(slot) }) { append(word.text) }
        }
    }
    Text(text, style = TextStyle(fontSize = 20.sp, lineHeight = 40.sp), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.testTag("when:sentence"))
}

/** The chooser of the word last tapped: only what the words before it make possible is drawn (decision 17). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chooser(open: Slot?, w: When, set: (When) -> Unit, onStartMoved: () -> Unit) {
    when (open) {
        Slot.DATE -> DateField(w.start, null) { set(w.copy(start = it, days = if (w.days == setOf(w.start.dayOfWeek)) setOf(it.dayOfWeek) else w.days)) }
        Slot.START -> DateField(w.start, null) { set(w.copy(start = it)); onStartMoved() }
        Slot.INTERVAL -> IntervalChooser(w, set, onStartMoved)
        Slot.ON -> OnChooser(w, set)
        Slot.TIME -> TimeChooser(w, set)
        Slot.END -> EndChooser(w, set)
        Slot.MODE, null -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IntervalChooser(w: When, set: (When) -> Unit, onStartMoved: () -> Unit) {
    val random = w.random
    if (random != null) {
        Chips {
            Label(WhenWords.EVERY)
            NumberField(WhenWords.EVERY, random.first) { set(w.copy(random = it..random.last)) }
            Label(WhenWords.TO)
            NumberField(WhenWords.TO, random.last) { set(w.copy(random = random.first..it)) }
        }
    } else {
        Chips {
            QUICK.getValue(w.unit).forEach { n -> Choice("$n", w.every == n) { set(w.copy(every = n)) } }
            NumberField(WhenWords.EVERY, w.every) { set(w.copy(every = it)) }
        }
    }
    Chips { w.units().forEach { u -> Choice(WhenWords.unit(u), w.unit == u) { set(unitChosen(w, u)) } } }
    Chips {
        if (!w.afterDone) Choice(WhenWords.AT_RANDOM, random != null) { set(w.copy(random = if (random == null) 2..4 else null)) }
        if (w.afterDoneOffered()) Choice(WhenWords.AFTER_DONE, w.afterDone) { set(w.copy(afterDone = !w.afterDone, random = null)) }
    }
    if (!w.afterDone) {
        // decision 17: the Starting row sits under the interval, 32 dp above "Repeat every" in the M3 sheet.
        Chips {
            Label(WhenWords.STARTING)
            var picking by remember { mutableStateOf(false) }
            Choice(day(w.start), false) { picking = true }
            if (picking) DateDialog(w.start, null, { picking = false }) { set(w.copy(start = it)); onStartMoved() }
        }
    }
}

/** A unit chosen: its first quick count when the count is not one of its own, and a window for minutes and hours. */
private fun unitChosen(w: When, u: WhenUnit): When {
    var n = w.copy(unit = u)
    if (w.every !in QUICK.getValue(u)) n = n.copy(every = QUICK.getValue(u).first())
    if (u.withinDay && !w.unit.withinDay) n = n.copy(days = WEEK.toSet(), time = WhenTime.Span(LocalTime(9, 0), LocalTime(17, 0)))
    if (u == WhenUnit.WEEK && w.unit.withinDay) n = n.copy(days = setOf(w.start.dayOfWeek))
    return n
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnChooser(w: When, set: (When) -> Unit) {
    when (w.unit) {
        WhenUnit.MONTH -> {
            val byDay = w.monthDay is MonthDay.Day
            Chips {
                Choice(WhenWords.DAY_OF_MONTH, byDay) { set(w.copy(monthDay = MonthDay.Day(w.start.day))) }
                Choice(WhenWords.WEEKDAY_OF_MONTH, !byDay) { set(w.copy(monthDay = MonthDay.Nth((w.start.day + 6) / 7, w.start.dayOfWeek))) }
            }
            when (val d = w.monthDay) {
                is MonthDay.Day -> Chips {
                    Label(WhenWords.DAY)
                    NumberField(WhenWords.DAY_OF_MONTH, if (d.day == -1) w.start.day else d.day, max = 31) { set(w.copy(monthDay = MonthDay.Day(it))) }
                    Choice(WhenWords.LAST_DAY, d.day == -1) { set(w.copy(monthDay = MonthDay.Day(-1))) }
                }
                is MonthDay.Nth -> {
                    Chips { listOf(1, 2, 3, 4, -1).forEach { n -> Choice(if (n == -1) WhenWords.LAST else ordinal(n), d.nth == n) { set(w.copy(monthDay = d.copy(nth = n))) } } }
                    Chips { WEEK.forEachIndexed { i, wd -> Choice(SHORT[i], d.weekday == wd) { set(w.copy(monthDay = d.copy(weekday = wd))) } } }
                }
            }
        }
        WhenUnit.YEAR -> DateField(w.start, null) { set(w.copy(start = it)) }
        else -> {
            Chips {
                WEEK.forEachIndexed { i, wd ->
                    Choice(SHORT[i], wd in w.days) {
                        val days = if (wd in w.days) w.days - wd else w.days + wd
                        set(w.copy(days = days.ifEmpty { setOf(wd) }))
                    }
                }
            }
            Chips {
                Choice(WhenWords.WEEKDAYS, w.days == WEEK.take(5).toSet()) { set(w.copy(days = WEEK.take(5).toSet())) }
                Choice(WhenWords.WEEKENDS, w.days == WEEK.drop(5).toSet()) { set(w.copy(days = WEEK.drop(5).toSet())) }
                if (w.unit.withinDay) Choice(WhenWords.ANY_DAY, w.days.size == 7) { set(w.copy(days = WEEK.toSet())) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimeChooser(w: When, set: (When) -> Unit) {
    Chips { w.timeKinds().forEach { k -> Choice(WhenWords.timeKind(k, w), w.time.kind == k) { set(w.copy(time = w.time.convertedTo(k))) } } }
    when (val t = w.time) {
        WhenTime.None -> Unit
        is WhenTime.At -> Chips {
            t.times.forEachIndexed { i, time ->
                if (i > 0) Label(WhenWords.AND)
                TimeField(time, "time:$i") { v -> set(w.copy(time = WhenTime.At(t.times.toMutableList().also { it[i] = v }))) }
            }
            if (w.severalTimes()) {
                Choice(WhenWords.ADD_TIME, false) { set(w.copy(time = WhenTime.At(t.times + LocalTime(20, 30)))) }
                if (t.times.size > 1) Choice(WhenWords.REMOVE_TIME, false) { set(w.copy(time = WhenTime.At(t.times.dropLast(1)))) }
            }
        }
        is WhenTime.Span -> Chips {
            Label(if (WhenWords.timeKind(TimeKind.SPAN, w) == WhenWords.BETWEEN) WhenWords.BETWEEN else WhenWords.FROM)
            TimeField(t.from, "time:from") { set(w.copy(time = t.copy(from = it))) }
            Label(WhenWords.TO)
            TimeField(t.to, "time:to") { set(w.copy(time = t.copy(to = it))) }
        }
        is WhenTime.Random -> {
            Chips {
                Label(WhenWords.BETWEEN)
                TimeField(t.from, "time:from") { set(w.copy(time = t.copy(from = it))) }
                Label(WhenWords.AND)
                TimeField(t.to, "time:to") { set(w.copy(time = t.copy(to = it))) }
            }
            Chips {
                Label(WhenWords.TIMES_A_DAY)
                listOf(1, 2, 3, 4, 6).forEach { k -> Choice("$k", t.count == k) { set(w.copy(time = t.copy(count = k))) } }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EndChooser(w: When, set: (When) -> Unit) {
    Chips {
        w.endKinds().forEach { k ->
            Choice(WhenWords.endKind(k), w.end.kind == k) {
                set(w.copy(end = when (k) {
                    EndKind.FOREVER -> WhenEnd.Forever
                    EndKind.UNTIL -> WhenEnd.Until(w.start.plus(3, DateTimeUnit.MONTH))
                    EndKind.COUNT -> WhenEnd.Count(6)
                    EndKind.FOR_DAYS -> WhenEnd.ForDays(7)
                }))
            }
        }
    }
    when (val e = w.end) {
        is WhenEnd.Count -> Chips { NumberField(WhenWords.endKind(EndKind.COUNT), e.count) { set(w.copy(end = WhenEnd.Count(it))) }; Label(WhenWords.TIMES_IN_ALL_SUFFIX) }
        is WhenEnd.ForDays -> Chips { NumberField(WhenWords.endKind(EndKind.FOR_DAYS), e.days) { set(w.copy(end = WhenEnd.ForDays(it))) }; Label(WhenWords.DAYS_SUFFIX) }
        is WhenEnd.Until -> DateField(e.date, w.start) { set(w.copy(end = WhenEnd.Until(it))) }
        WhenEnd.Forever -> Unit
    }
}

private fun ordinal(n: Int) = when (n) {
    1 -> "1st"
    2 -> "2nd"
    3 -> "3rd"
    else -> "${n}th"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A chip, 32 dp drawn in a 48 dp hit area (M3's own); a selected one has a tick and weight 500. */
@Composable
internal fun Choice(label: String, selected: Boolean, tag: String = "chip:$label", onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal) },
        leadingIcon = if (selected) ({ Sign(TICK) }) else null,
        modifier = Modifier.testTag(tag),
    )
}

/** A typed count, 1 or more; what is not a number is ignored. [name] is what a screen reader calls it. */
@Composable
internal fun NumberField(name: String, value: Int, max: Int = When.MAX_EVERY, onValue: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf("$value") }
    OutlinedTextField(
        text,
        { typed ->
            text = typed.filter(Char::isDigit).take(5)
            text.toIntOrNull()?.takeIf { it >= 1 }?.let { onValue(it.coerceAtMost(max)) }
        },
        singleLine = true,
        prefix = { FieldName(name) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.width(88.dp).heightIn(min = 48.dp).testTag("number"),
    )
}

/** A time as a pill; tapping it opens Android's M3 time picker in 24-hour mode (M1). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeField(time: LocalTime, tag: String, onTime: (LocalTime) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Choice("%02d:%02d".format(time.hour, time.minute), false) { picking = true }
    if (picking) {
        val state = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton({ picking = false; onTime(LocalTime(state.hour, state.minute)) }, Modifier.testTag("$tag:ok")) { Text(WhenWords.OK) } },
            dismissButton = { TextButton({ picking = false }) { Text(WhenWords.CANCEL) } },
            text = { TimePicker(state) },
        )
    }
}

/** A date as a pill that opens the M3 date picker; days before [notBefore] cannot be picked. */
@Composable
private fun DateField(date: LocalDate, notBefore: LocalDate?, onDate: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Chips { Choice(day(date), false) { picking = true } }
    if (picking) DateDialog(date, notBefore, { picking = false }, onDate)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(date: LocalDate, notBefore: LocalDate?, onClose: () -> Unit, onDate: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date.toEpochDays() * DAY_MILLIS,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = notBefore == null || utcTimeMillis / DAY_MILLIS >= notBefore.toEpochDays()
        },
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton({
                onClose()
                state.selectedDateMillis?.let { onDate(LocalDate.fromEpochDays(it / DAY_MILLIS)) }
            }, Modifier.testTag("date:ok")) { Text(WhenWords.OK) }
        },
        dismissButton = { TextButton(onClose) { Text(WhenWords.CANCEL) } },
    ) { DatePicker(state) }
}

private const val DAY_MILLIS = 86_400_000L
