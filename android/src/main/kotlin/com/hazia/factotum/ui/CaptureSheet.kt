package com.hazia.factotum.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.hazia.factotum.core.capture.Capture
import com.hazia.factotum.core.capture.CaptureKind
import com.hazia.factotum.core.capture.Piece
import com.hazia.factotum.core.capture.readCapture
import com.hazia.factotum.data.item.Captured
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** The capture sheet's words (decision 17, T1.3 v4; owner, 2026-10-07), with M1's provisional ones marked. */
object CaptureWords {
    /** Provisional for M1: the empty line's hint names only the kinds M1 makes; decision 17's reads "j journal · lg log · t timer · ck check-in · td task". */
    const val HINT = "td task · ev event"
    const val TASK = "Task"
    const val EVENT = "Event"
    /** Provisional: the markers M1 reads, after the kind, where decision 17 lists the kind's own. */
    const val MARKERS = "# label · * repeat"
    /** Provisional: "Keep as text" (decision 17, rule 3) offered while the cursor is in an understood piece. */
    fun keep(piece: String) = "Keep “$piece” as text"
    val KIND_NAMES = mapOf(
        CaptureKind.REMINDER to "Reminder", CaptureKind.LOG to "Log", CaptureKind.JOURNAL to "Journal",
        CaptureKind.TIMER to "Timer", CaptureKind.CHECK_IN to "Check-in", CaptureKind.LEDGER to "Ledger",
    )
}

/**
 * Captures a line (SPEC:R247), the approved v4 sheet over the keyboard: understood words highlighted in the
 * primary-container tint with a 2 dp underline in primary, the hint or the kind in the small line under it,
 * Enter (the keyboard's Done) adds. After an add the line is cleared for the next one; back closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptureSheet(day: LocalDate, capture: suspend (String, Set<IntRange>) -> Captured?, onMade: () -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var kept by remember { mutableStateOf(emptyMap<IntRange, String>()) }
    var notYet by remember { mutableStateOf<CaptureKind?>(null) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    // A kept piece stays kept while its words stay where they were.
    val keptNow = kept.filter { (r, s) -> r.last < value.text.length && value.text.substring(r) == s }.keys
    val read = readCapture(value.text, day, keptNow)
    val colors = MaterialTheme.colorScheme

    // One add at a time: a second Done before the first clears the line would make the item twice.
    var adding by remember { mutableStateOf(false) }

    fun add() {
        val text = value.text
        if (text.isBlank() || adding) return
        adding = true
        scope.launch {
            val made = try {
                capture(text, keptNow)
            } finally {
                adding = false
            }
            when (made) {
                is Captured.Made -> {
                    value = TextFieldValue("")
                    kept = emptyMap()
                    notYet = null
                    onMade()
                }
                is Captured.NotYet -> notYet = made.kind
                Captured.NoTitle, null -> Unit
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), modifier = Modifier.testTag("capture-sheet")) {
        Column(Modifier.fillMaxWidth().imePadding().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            BasicTextField(
                value = value,
                onValueChange = {
                    value = it
                    notYet = null
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                visualTransformation = Highlight(read.pieces, colors.primaryContainer, colors.onPrimaryContainer),
                onTextLayout = { layout = it },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).focusRequester(focus).testTag("capture:line")
                    .semantics { customActions = listOf(CustomAccessibilityAction("Add") { add(); true }) },
                decorationBox = { inner ->
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .background(colors.surfaceContainerHighest, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .padding(horizontal = 12.dp, vertical = 13.dp),
                    ) {
                        if (value.text.isEmpty()) Text(TodayWords.PLACEHOLDER, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                        Box(Modifier.drawBehind {
                            val l = layout ?: return@drawBehind
                            underline(l, read.pieces).forEach { (at, width) ->
                                drawRect(colors.primary, Offset(at.x, at.y), Size(width, 2.dp.toPx()))
                            }
                        }) { inner() }
                        if (value.text.isNotEmpty()) FieldName(TodayWords.PLACEHOLDER)
                    }
                },
            )
            HintLine(value, read, notYet, onKeep = { p ->
                kept = kept + (p.range to p.text)
            })
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

/** Where each understood piece is underlined: one segment per line it covers, at the line's foot. */
private fun underline(l: TextLayoutResult, pieces: List<Piece>): List<Pair<Offset, Float>> = pieces.flatMap { p ->
    p.range.filter { it < l.layoutInput.text.length }.groupBy { l.getLineForOffset(it) }.map { (line, chars) ->
        val left = chars.minOf { l.getBoundingBox(it).left }
        val right = chars.maxOf { l.getBoundingBox(it).right }
        Offset(left, l.getLineBottom(line)) to (right - left)
    }
}

/** The small line under the text: the hint while empty, then the kind and the markers M1 reads, or "Keep as text". */
@Composable
private fun HintLine(value: TextFieldValue, read: Capture, notYet: CaptureKind?, onKeep: (Piece) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall
    val cursor = value.selection.takeIf { it.collapsed }?.start
    val under = cursor?.let { c -> read.pieces.firstOrNull { c in it.range.first..(it.range.last + 1) } }
    Row(Modifier.fillMaxWidth().heightIn(min = 32.dp).horizontalScroll(rememberScrollState()).testTag("capture:hint")) {
        when {
            under != null -> TextButton({ onKeep(under) }, Modifier.testTag("capture:keep")) {
                Text(CaptureWords.keep(under.text), style = style, color = colors.primary)
            }
            notYet != null -> Text("${CaptureWords.KIND_NAMES.getValue(notYet)} · $COMING_LATER", style = style, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            value.text.isEmpty() -> Text(CaptureWords.HINT, style = style, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            else -> {
                val kind = when (read.kind) {
                    null, CaptureKind.TASK -> CaptureWords.TASK
                    CaptureKind.EVENT -> CaptureWords.EVENT
                    else -> CaptureWords.KIND_NAMES.getValue(read.kind!!)
                }
                Text("$kind · ${CaptureWords.MARKERS}", style = style, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Understood words drawn in the primary-container tint with on-primary-container text; the text itself is unchanged. */
private class Highlight(
    private val pieces: List<Piece>,
    private val tint: androidx.compose.ui.graphics.Color,
    private val on: androidx.compose.ui.graphics.Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText = TransformedText(
        buildAnnotatedString {
            append(text)
            pieces.filter { it.range.last < text.length }.forEach {
                addStyle(SpanStyle(background = tint, color = on), it.range.first, it.range.last + 1)
            }
        },
        OffsetMapping.Identity,
    )

    override fun equals(other: Any?) = other is Highlight && other.pieces == pieces && other.tint == tint && other.on == on
    override fun hashCode() = pieces.hashCode()
}
