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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.hazia.factotum.core.label.nameKey
import com.hazia.factotum.data.item.Item
import com.hazia.factotum.data.label.Label

/** An item's title, typed in place on its page (SPEC:R258); the keyboard's Done saves it, and a blank one is put back. */
@Composable
internal fun TitleField(item: Item, version: Int, onTitle: (Item, String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val typing = rememberTyping(item.id, item.title, version, blank = false) { onTitle(item, it) }
    BasicTextField(
        value = typing.text,
        onValueChange = { typing.text = oneLine(it) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            typing.save()
            defaultKeyboardAction(ImeAction.Done)
        }),
        modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) typing.save() }.testTag("page:title"),
        decorationBox = { inner ->
            Box {
                Lined(true, inner)
                FieldName(ItemWords.TITLE)
            }
        },
    )
}

/**
 * An item's notes, typed in place on its page (SPEC:R259), as many lines as it takes: the keyboard's Enter starts a new
 * one, so leaving the field is what saves them. With none it reads "Add a note", as every unset field does (T2).
 */
@Composable
internal fun NotesField(item: Item, version: Int, onNotes: (Item, String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val typing = rememberTyping(item.id, item.notes.orEmpty(), version, blank = true) { onNotes(item, it) }
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = typing.text,
        onValueChange = { typing.text = it.replace("\r\n", "\n") },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        modifier = Modifier.fillMaxWidth().onFocusChanged {
            focused = it.isFocused
            if (!it.isFocused) typing.save()
        }.testTag("page:notes"),
        decorationBox = { inner ->
            Box {
                Lined(focused || typing.text.isNotEmpty()) {
                    if (typing.text.isEmpty()) Text(ItemWords.ADD_NOTE, color = colors.primary)
                    inner()
                }
                FieldName(ItemWords.NOTES)
            }
        },
    )
}

/** A page's text field: 48 dp to touch, with a line under it when [line]. */
@Composable
private fun Lined(line: Boolean, text: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
        // The text keeps clear of the line at any text size; at the default size the row stays 48 dp.
        Box(Modifier.padding(vertical = 12.dp)) { text() }
        if (line) HorizontalDivider(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), color = MaterialTheme.colorScheme.outline)
    }
}

/** What is typed into a page's field, and [save], which writes it when it differs from what the item holds. */
private class Typing(text: String) {
    var text by mutableStateOf(text)
    /** The text last sent to be saved, so leaving right after Done does not write it twice; a failed write is tried again. */
    var sent: String? = null
    /** The item's own text when it was last read. */
    var read = text
    var save: () -> Unit = { }
}

/**
 * The text typed into the field of [itemId] that holds [held], for a title and for notes (SPEC:R258, R259): saved by
 * leaving the field and by leaving the page or the app, so nothing typed is lost. One that arrives from elsewhere while
 * another is typed leaves the typed one, which is saved over it. Without [blank] a blank text is put back, not saved.
 */
@Composable
private fun rememberTyping(itemId: String, held: String, version: Int, blank: Boolean, onSave: (String) -> Unit): Typing {
    val typing = remember(itemId) { Typing(held) }
    LaunchedEffect(held) {
        if (typing.text == typing.read || typing.text.trim() == held) typing.text = held
        typing.read = held
    }
    LaunchedEffect(held, version) { typing.sent = null }
    val now by rememberUpdatedState(held)
    val write by rememberUpdatedState(onSave)
    typing.save = {
        val clean = typing.text.trim()
        when {
            clean.isEmpty() && !blank -> typing.text = now
            // Against what is on its way to be saved, when something is: the old text typed again is a change to that.
            clean != (typing.sent ?: now) -> {
                typing.sent = clean
                write(clean)
            }
            // Only spaces where there was nothing: the field reads as unset again.
            clean.isEmpty() -> typing.text = clean
        }
    }
    LifecycleResumeEffect(itemId) { onPauseOrDispose { typing.save() } }
    return typing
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
                prefix = if (typed.isEmpty()) null else ({ FieldName(PickerWords.SEARCH) }),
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
