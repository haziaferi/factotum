package com.hazia.factotum.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.hazia.factotum.core.label.nameKey
import com.hazia.factotum.data.item.Item
import com.hazia.factotum.data.label.Label

/**
 * An item's title, typed in place on its page (SPEC:R258). Saved by the keyboard's Done, by going to another field and
 * by leaving the page or the app, so nothing typed is lost; a blank one is put back, as an item keeps a title. A title
 * that arrives from elsewhere while one is typed leaves the typed one, which is saved over it.
 */
@Composable
internal fun TitleField(item: Item, version: Int, onTitle: (Item, String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var typed by remember(item.id) { mutableStateOf(item.title) }
    // The title last sent to be saved, so leaving right after Done does not write it twice; a failed write is tried again.
    val sent = remember(item.id) { arrayOfNulls<String>(1) }
    var read by remember(item.id) { mutableStateOf(item.title) }
    LaunchedEffect(item.title) {
        if (typed == read || typed.trim() == item.title) typed = item.title
        read = item.title
    }
    LaunchedEffect(item.title, version) { sent[0] = null }
    val now by rememberUpdatedState(item)
    fun save() {
        val title = typed.trim()
        when {
            title.isEmpty() -> typed = now.title
            title != now.title && title != sent[0] -> {
                sent[0] = title
                onTitle(now, title)
            }
        }
    }
    LifecycleResumeEffect(item.id) { onPauseOrDispose { save() } }
    BasicTextField(
        value = typed,
        onValueChange = { typed = oneLine(it) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            save()
            defaultKeyboardAction(ImeAction.Done)
        }),
        modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) save() }
            .semantics { contentDescription = ItemWords.TITLE }.testTag("page:title"),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                // The text keeps clear of the line at any text size; at the default size the row stays 48 dp.
                Box(Modifier.padding(vertical = 10.dp)) { inner() }
                HorizontalDivider(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), color = colors.outline)
            }
        },
    )
}

/** A pasted text on one line: a single-line field shows its line breaks as none but would keep them. */
internal fun oneLine(text: String): String = text.replace(LINE_BREAKS, " ")

private val LINE_BREAKS = Regex("[\r\n]+")

/** The label picker's words (`docs/screens/m1/picker-m3-*.html`); the provisional one is the builder's (R07). */
object PickerWords {
    const val SEARCH = "Search or create a label"
    /** Provisional: the chip that makes the label typed. */
    fun create(name: String) = "Create “$name”"
}

/** What the picker shows for [typed]: the labels whose name holds it, by name, and the name to make, if none has it. */
internal fun pickable(labels: List<Label>, typed: String): Pair<List<Label>, String?> {
    val key = nameKey(typed)
    val found = labels.filter { key in nameKey(it.name) }.sortedWith(compareBy({ nameKey(it.name) }, { it.id }))
    return found to typed.trim().takeIf { it.isNotEmpty() && labels.none { l -> nameKey(l.name) == key } }
}

/**
 * The label picker (T1.7, owner 2026-11-30; SPEC:R258): every label in a grid, by name, [current] filled with a tick,
 * the search-and-create box below. One tap picks and closes; a tap on the current one takes it off. The keyboard's Done
 * picks the label of exactly that name, or makes it when nothing matches, and never makes one from half a name.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabelPicker(labels: List<Label>, current: String?, onPick: (String?) -> Unit, onCreate: (String) -> Unit, onCancel: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    val (found, create) = pickable(labels, typed)
    ModalBottomSheet(onDismissRequest = onCancel, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = Modifier.testTag("label-picker")) {
        Column(Modifier.fillMaxWidth().imePadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text(
                ItemWords.LABEL, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(vertical = 12.dp).semantics { heading() },
            )
            LazyVerticalGrid(
                GridCells.Adaptive(120.dp),
                Modifier.fillMaxWidth().weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(found, key = { it.id }) { l ->
                    val on = l.id == current
                    SelectableChip(on, { onPick(if (on) null else l.id) }, l.name, Modifier.fillMaxWidth().testTag("pick:${l.id}"), dot = l.color)
                }
                create?.let { name ->
                    item(key = "create") { SelectableChip(false, { onCreate(name) }, PickerWords.create(name), Modifier.fillMaxWidth().testTag("pick:create")) }
                }
            }
            TextField(
                typed, { typed = oneLine(it) },
                placeholder = { Text(PickerWords.SEARCH) },
                singleLine = true,
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    val exact = found.firstOrNull { nameKey(it.name) == nameKey(typed) }
                    when {
                        exact != null -> if (exact.id == current) onCancel() else onPick(exact.id)
                        found.isEmpty() && create != null -> onCreate(create)
                    }
                }),
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).testTag("pick:search"),
            )
        }
    }
}
