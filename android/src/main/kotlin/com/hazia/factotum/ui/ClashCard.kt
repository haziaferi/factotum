package com.hazia.factotum.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hazia.factotum.data.item.Answer
import com.hazia.factotum.data.item.Clash

/** The clash card's words: the approved `clash-m3-*.html` and `clash-folded-m3-*.html` (owner, 2026-12-03). */
object ClashWords {
    const val CHANGED = "Changed on two devices"
    const val ANSWER = "Answer"
    const val MINE = "This phone"
    const val THEIRS = "The other device"
    const val KEEP_MINE = "Keep this phone's"
    const val TAKE_THEIRS = "Keep the other's"
    const val KEEP_BOTH = "Keep both"
}

/**
 * A change made on two devices apart, as a card on Today (SPEC:R260): folded to one row; a tap opens it in place into the
 * two versions, stacked, with the answers (SPEC:R24), and a tap on its title folds it again.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClashCard(clash: Clash, open: Boolean, onToggle: () -> Unit, onAnswer: (Answer) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).testTag("clash:${clash.id}"),
        shape = RoundedCornerShape(12.dp), color = colors.surfaceContainerLow, border = BorderStroke(1.dp, colors.outline),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 4.dp).testTag("clash:row:${clash.id}")
                    .semantics { stateDescription = if (open) "open" else "folded" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(clash.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = colors.onSurface)
                    // Which occurrence it is about, when it is not the whole item.
                    Text(listOfNotNull(clash.about, ClashWords.CHANGED).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                if (!open) Text(ClashWords.ANSWER, style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(start = 8.dp))
            }
            if (open) {
                Version(ClashWords.MINE, clash.mine)
                Version(ClashWords.THEIRS, clash.theirs)
                FlowRow(Modifier.padding(horizontal = 4.dp)) {
                    AnswerButton(ClashWords.KEEP_MINE, "clash:mine") { onAnswer(Answer.KEEP_MINE) }
                    AnswerButton(ClashWords.TAKE_THEIRS, "clash:theirs") { onAnswer(Answer.TAKE_THEIRS) }
                    if (clash.canKeepBoth) AnswerButton(ClashWords.KEEP_BOTH, "clash:both") { onAnswer(Answer.KEEP_BOTH) }
                }
            }
        }
    }
}

@Composable
private fun Version(whose: String, text: String) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics(mergeDescendants = true) { }) {
        HorizontalDivider(color = colors.outlineVariant)
        Text(whose, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface, modifier = Modifier.padding(bottom = 8.dp))
    }
}

@Composable
private fun AnswerButton(text: String, tag: String, onClick: () -> Unit) {
    TextButton(onClick, Modifier.heightIn(min = 48.dp).testTag(tag)) { Text(text) }
}
