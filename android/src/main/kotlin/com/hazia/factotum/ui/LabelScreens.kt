package com.hazia.factotum.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.requestFocus
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme
import com.hazia.factotum.core.label.GUIDED_SWATCHES
import com.hazia.factotum.core.label.Vision
import com.hazia.factotum.core.label.closeLabels
import com.hazia.factotum.core.label.hex
import com.hazia.factotum.data.LabelSummary
import com.hazia.factotum.data.label.Carrier
import com.hazia.factotum.data.label.CarrierKind
import com.hazia.factotum.data.label.Label
import com.materialkolor.hct.Hct
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The words of Settings, Settings › Labels, a label's page and its colour sheet: the approved mockups'
 * (`docs/screens/m1/settings-m3-*`, `labels-list-m3-*`, `label-page-m3-*`, `colour-m3-*`); the rest provisional (R07).
 */
object LabelWords {
    const val SETTINGS = "Settings"
    const val LABELS = "Labels"
    const val TRASH = "Trash"
    const val ABOUT = "About"
    const val KEPT = "kept until you empty it"
    const val COLOURS_MEAN = "and what each colour means"
    const val NAME = "Name"
    const val COLOUR = "Colour"
    const val CARRIED_BY = "Carried by"
    const val DELETE = "Delete"
    const val APART = "These eight stay apart for colour-blind eyes too."
    const val CUSTOM = "Custom colour"

    // Provisional (R07): none of these is on an approved mockup.
    const val NONE_YET = "None yet"
    const val EMPTY = "Empty"
    const val NOTHING_YET = "Nothing yet"
    const val CUSTOM_NAME = "Custom"
    const val NO_LABELS = "No labels yet. A label is made where it is first put on something."
    const val NAME_TAKEN = "Another label has this name."
    const val DELETED = "Label deleted"
    const val HUE = "Hue"
    const val LIGHTNESS = "Lightness"
    const val USE = "Use this colour"
    const val MOVE_UP = "Move up"
    const val MOVE_DOWN = "Move down"
    const val VERSION = "Version"
}

/** "3 labels", "1 label". */
fun countOf(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

/** What Settings' Labels row says (owner's mockup: "3 labels, and what each colour means"). */
fun labelsRowWords(n: Int): String = if (n == 0) LabelWords.NONE_YET else "${countOf(n, "label", "labels")}, ${LabelWords.COLOURS_MEAN}"

/** What Settings' Trash row says ("2 items, kept until you empty it"). */
fun trashRowWords(n: Int): String = if (n == 0) LabelWords.EMPTY else "${countOf(n, "item", "items")}, ${LabelWords.KEPT}"

private fun CarrierKind.plural(): String = when (this) {
    CarrierKind.ITEM -> "items"
    CarrierKind.HABIT -> "habits"
    CarrierKind.ACTIVITY -> "activities"
    CarrierKind.TRACKER -> "trackers"
    CarrierKind.CHECKLIST -> "checklists"
    CarrierKind.PAGE -> "pages"
}

/** "A", "A and B", "A, B and C". */
fun joined(words: List<String>): String = when (words.size) {
    0 -> ""
    1 -> words[0]
    else -> words.dropLast(1).joinToString(", ") + " and " + words.last()
}

/** Settings › Labels' line under a label: what kinds carry it and how many ("Items and habits · 6"). */
fun carriedSummary(carriers: List<Carrier>): String {
    if (carriers.isEmpty()) return LabelWords.NOTHING_YET
    val kinds = joined(carriers.map { it.kind }.distinct().sortedBy { it.ordinal }.map { it.plural() })
    return kinds.replaceFirstChar { it.uppercase() } + " · ${carriers.size}"
}

/** A label's page's "Carried by": three names, then how many more ("Dentist, Water, Stretch and 3 more"). */
fun carriedBy(carriers: List<Carrier>): String = when {
    carriers.isEmpty() -> LabelWords.NOTHING_YET
    carriers.size <= 3 -> joined(carriers.map { it.title })
    else -> carriers.take(3).joinToString(", ") { it.title } + " and ${carriers.size - 3} more"
}

/** A stored colour's name: its guided swatch's, or "Custom". */
fun colourName(argb: Long): String = GUIDED_SWATCHES.firstOrNull { it.argb == argb }?.name ?: LabelWords.CUSTOM_NAME

/** What the colour sheet's "close to" line says for one label (owner, 2026-12-03: never blocked, only named): for whom, unless it is close for everyone. */
fun closeWords(name: String, visions: Set<Vision>): String {
    if (Vision.NORMAL in visions) return "Close to $name"
    val kinds = visions.sorted().map { if (it == Vision.TRITAN) "blue-yellow" else "red-green" }.distinct()
    return "Close to $name for ${joined(kinds)} colour blindness"
}

/** What Settings › Labels and a label's page do. */
class LabelActions(
    val load: suspend () -> List<LabelSummary>? = { emptyList() },
    /** False when the name is blank or taken (R112). */
    val rename: suspend (String, String) -> Boolean = { _, _ -> true },
    val recolor: suspend (String, Long) -> Unit = { _, _ -> },
    val move: suspend (String, String?) -> Unit = { _, _ -> },
    val delete: suspend (String) -> Unit = {},
    /** Undo of a deletion; false when its name was taken meanwhile. */
    val restore: suspend (String) -> Boolean = { true },
    /** Where a name typed and left without Done is saved once its page has closed. */
    val background: CoroutineScope? = null,
)

/** One row of Settings: a title, the line under it, and a tap. */
@Composable
private fun SettingsRow(title: String, line: String, tag: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Sign("›", MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Settings (SPEC:R255, approved 2026-11-30): first the screens behind ⚙, Labels, Trash and About, opened more often than
 * any setting; then the settings themselves, [rest] (M1 has its folders and passphrase there so far).
 */
@Composable
fun SettingsScreen(labels: Int, trash: Int, openLabels: () -> Unit, openTrash: () -> Unit, openAbout: () -> Unit, modifier: Modifier = Modifier, rest: @Composable () -> Unit = {}) {
    // [rest] scrolls in the height left under the three rows: a scroll inside a scroll would be measured unbounded.
    Column(modifier.testTag("settings")) {
        SettingsRow(LabelWords.LABELS, labelsRowWords(labels), "settings:labels", openLabels)
        SettingsRow(LabelWords.TRASH, trashRowWords(trash), "settings:trash", openTrash)
        SettingsRow(LabelWords.ABOUT, LabelWords.VERSION, "settings:about", openAbout)
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) { rest() }
    }
}

/** About: the app and its version (provisional: the licences come later). */
@Composable
fun AboutScreen(version: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(16.dp).testTag("about"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Factotum", style = MaterialTheme.typography.titleLarge)
        Text("${LabelWords.VERSION} $version", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A label's 8 dp dot, drawn by R109's rule in the scheme in force. */
@Composable
fun LabelDot(argb: Long, size: Int = 12, modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    Box(modifier.size(size.dp).background(labelDot(argb.toInt(), MaterialTheme.colorScheme, dark), CircleShape))
}

/**
 * Settings › Labels (SPEC:R254): T1.7 D's legend, every label with its dot, name and what carries it; a tap opens its
 * page. [editing] (the header's ✎) moves labels up and down instead.
 */
@Composable
fun LabelsScreen(refresh: Any, actions: LabelActions, editing: Boolean, open: (String) -> Unit, modifier: Modifier = Modifier, undo: String? = null, onUndoGone: () -> Unit = {}) {
    var version by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val labels by produceState<List<LabelSummary>?>(null, refresh, version) { value = actions.load() }
    Box(modifier) {
        val list = labels ?: return@Box
        if (list.isEmpty()) {
            Text(LabelWords.NO_LABELS, Modifier.align(Alignment.Center).padding(32.dp).testTag("labels:empty"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.fillMaxSize().testTag("labels")) {
            items(list, key = { it.label.id }) { s ->
                val i = list.indexOf(s)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(enabled = !editing, role = Role.Button) { open(s.label.id) }
                        .padding(start = 16.dp, end = 8.dp).testTag("label:${s.label.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LabelDot(s.label.color)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.label.name, style = MaterialTheme.typography.bodyLarge)
                        Text(carriedSummary(s.carriers), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (editing) {
                        // Before the one above; after the one below is before the one two below, or last.
                        MoveButton(LabelWords.MOVE_UP, "↑", "move-up:${s.label.id}", i > 0) {
                            scope.launch { actions.move(s.label.id, list[i - 1].label.id); version++ }
                        }
                        MoveButton(LabelWords.MOVE_DOWN, "↓", "move-down:${s.label.id}", i < list.size - 1) {
                            scope.launch { actions.move(s.label.id, list.getOrNull(i + 2)?.label?.id); version++ }
                        }
                    } else {
                        Sign("›", MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp))
                    }
                }
            }
        }
        undo?.let { id ->
            LaunchedEffect(id) { delay(UNDO_SHOWS_MS); onUndoGone() }
            UndoToast(1, onUndo = { onUndoGone(); scope.launch { actions.restore(id); version++ } }, onGone = onUndoGone, Modifier.align(Alignment.BottomCenter), text = LabelWords.DELETED)
        }
    }
}

/** How long an Undo toast shows (T1.8: 7 s). */
const val UNDO_SHOWS_MS = 7_000L

@Composable
private fun MoveButton(name: String, glyph: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled, modifier = Modifier.semantics { contentDescription = name }.testTag(tag)) { Text(glyph) }
}

/**
 * A label's page (SPEC:R254, T1.7 D): its name, typed in place; its colour, which opens the guided picker; what carries
 * it; and Delete, to the Trash with Undo on Settings › Labels.
 */
@Composable
fun LabelPage(id: String, refresh: Any, actions: LabelActions, onDeleted: (String) -> Unit, modifier: Modifier = Modifier, onGone: () -> Unit = {}) {
    var version by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val all by produceState<List<LabelSummary>?>(null, refresh, version) { value = actions.load() }
    val list = all ?: return
    val s = list.firstOrNull { it.label.id == id }
    if (s == null) {
        // Deleted or merged on another device while open: nothing is left to show.
        LaunchedEffect(id) { onGone() }
        return
    }
    var name by remember { mutableStateOf(s.label.name) }
    LaunchedEffect(s.label.name) { name = s.label.name }
    var taken by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    fun save() {
        if (name.trim() == s.label.name) return
        scope.launch { taken = !actions.rename(id, name); if (!taken) version++ }
    }
    // A name typed and left without Done is kept: the page's own scope ends with it, so it is saved in the background.
    val stored by rememberUpdatedState(s.label.name)
    val deleting = remember { booleanArrayOf(false) }
    DisposableEffect(id) {
        onDispose {
            val typed = name
            if (!deleting[0] && typed.trim() != stored) actions.background?.launch { actions.rename(id, typed) }
        }
    }
    Column(modifier.verticalScroll(rememberScrollState()).testTag("label-page")) {
        OutlinedTextField(
            name, { name = it; taken = false },
            label = { Text(LabelWords.NAME) },
            singleLine = true,
            isError = taken,
            supportingText = if (taken) ({ Text(LabelWords.NAME_TAKEN) }) else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("label:name"),
        )
        HorizontalDivider()
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { picking = true }.padding(16.dp).testTag("label:colour")) {
            Text(LabelWords.COLOUR, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                LabelDot(s.label.color)
                Spacer(Modifier.width(8.dp))
                Text(colourName(s.label.color), style = MaterialTheme.typography.bodyLarge)
            }
        }
        HorizontalDivider()
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(16.dp).testTag("label:carried")) {
            Text(LabelWords.CARRIED_BY, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(carriedBy(s.carriers), style = MaterialTheme.typography.bodyLarge)
        }
        HorizontalDivider()
        OutlinedButton({ deleting[0] = true; scope.launch { actions.delete(id); onDeleted(id) } }, Modifier.padding(16.dp).testTag("label:delete")) { Text(LabelWords.DELETE) }
    }
    if (picking) {
        ColourSheet(s.label, list.map { it.label }, onPick = { argb -> picking = false; scope.launch { actions.recolor(id, argb); version++ } }, onDismiss = { picking = false })
    }
}

/**
 * The guided colour picker (SPEC:R252): the eight colours that stay apart for colour-blind eyes, each with the labels
 * already wearing it, the label's own ringed; and Custom colour, which names any label it would be close to.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColourSheet(label: Label, labels: List<Label>, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = Modifier.testTag("colour-sheet")) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Colour for ${label.name}", style = MaterialTheme.typography.titleMedium)
            if (!custom) {
                Text(LabelWords.APART, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                GUIDED_SWATCHES.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { w ->
                            val mine = w.argb == label.color
                            val wearing = labels.filter { it.id != label.id && it.color == w.argb }.joinToString(", ") { it.name }
                            Column(
                                Modifier.weight(1f).clickable(role = Role.Button) { onPick(w.argb) }.padding(vertical = 4.dp).testTag("swatch:${w.name}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    Modifier.size(40.dp).then(if (mine) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier).padding(4.dp),
                                    contentAlignment = Alignment.Center,
                                ) { LabelDot(w.argb, size = 32) }
                                Text(w.name, style = MaterialTheme.typography.labelLarge, fontWeight = if (mine) FontWeight.Bold else null)
                                if (mine || wearing.isNotEmpty()) {
                                    Text(if (mine) label.name else wearing, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                OutlinedButton({ custom = true }, Modifier.testTag("colour:custom")) { Text(LabelWords.CUSTOM) }
            } else {
                CustomColour(label, labels, onPick)
            }
        }
    }
}

/**
 * Custom colour (provisional layout): a hue and a lightness, starting from the label's own colour and keeping its
 * colourfulness, unless it is grey ([CUSTOM_CHROMA]); the dot as drawn, and the labels it would be close to.
 */
@Composable
private fun CustomColour(label: Label, labels: List<Label>, onPick: (Long) -> Unit) {
    val start = remember { Hct.fromInt(label.color.toInt()) }
    // A grey would stay grey whatever the hue: it starts as colourful as the guided ones run instead.
    val chroma = remember { if (start.chroma < GREY_CHROMA) CUSTOM_CHROMA else start.chroma }
    var hue by remember { mutableFloatStateOf(start.hue.toFloat()) }
    var tone by remember { mutableFloatStateOf(start.tone.toFloat()) }
    var moved by remember { mutableStateOf(false) }
    val argb = if (moved) Hct.from(hue.toDouble(), chroma, tone.toDouble()).toInt() else label.color.toInt()
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val here = MaterialTheme.colorScheme
    val there = remember(dark) { schemeFor(context, !dark, oled = false) }
    val close = closeLabels(
        argb,
        labels.filter { it.id != label.id }.map { it.name to it.color.toInt() },
        listOf({ c: Int -> labelDot(c, here, dark).toArgb() }, { c: Int -> labelDot(c, there, !dark).toArgb() }),
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        LabelDot(argb.toLong() and 0xFFFFFFFF, size = 32)
        Spacer(Modifier.width(12.dp))
        Text(hex(argb), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("custom:hex"))
    }
    Text(LabelWords.HUE, style = MaterialTheme.typography.labelMedium)
    NamedSlider(LabelWords.HUE, hue, 0f..359f, "custom:hue") { hue = it; moved = true }
    Text(LabelWords.LIGHTNESS, style = MaterialTheme.typography.labelMedium)
    NamedSlider(LabelWords.LIGHTNESS, tone, 0f..100f, "custom:tone") { tone = it; moved = true }
    close.forEach { (name, visions) ->
        Text(closeWords(name, visions), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("custom:close"))
    }
    TextButton({ onPick(argb.toLong() and 0xFFFFFFFF) }, Modifier.testTag("custom:use")) { Text(LabelWords.USE) }
}

/**
 * A slider that a screen reader names. Material's holds its thumb as a child, so a name added to it reaches Android on
 * another node than the slider's own, where TalkBack does not look: this one says all of it on one node, in whole numbers,
 * its keyboard focus too, which would go with Material's own words.
 */
@Composable
internal fun NamedSlider(name: String, value: Float, range: ClosedFloatingPointRange<Float>, tag: String, onChange: (Float) -> Unit) {
    val touched = remember { MutableInteractionSource() }
    val hasFocus by touched.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    Slider(
        value,
        onChange,
        valueRange = range,
        interactionSource = touched,
        modifier = Modifier.focusRequester(focus).clearAndSetSemantics {
            testTag = tag
            contentDescription = name
            stateDescription = "${value.roundToInt()}"
            progressBarRangeInfo = ProgressBarRangeInfo(value, range)
            setProgress { onChange(it.coerceIn(range)); true }
            focused = hasFocus
            requestFocus { focus.requestFocus(); true }
        },
    )
}

/** A custom colour's chroma from a grey start: as colourful as the guided ones run (provisional). */
private const val CUSTOM_CHROMA = 48.0

/** Below this HCT chroma a colour reads as grey. */
private const val GREY_CHROMA = 8.0
