package com.hazia.factotum.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import kotlin.test.assertEquals

/**
 * What a screen reader is given, checked on the screen each test ends with: whatever can be tapped, moved or typed in
 * has a name; no sign that only the eye reads ("▾", a tab's placeholder letter) is said; and no field that is typed in
 * has a `contentDescription`, which would be read in place of its text. Inside the compose rule, so the screen is still up.
 */
class Spoken(private val compose: ComposeTestRule) : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            base.evaluate()
            val up = compose.onAllNodes(isRoot()).fetchSemanticsNodes(atLeastOneRootRequired = false).flatMap { it.all() }
            assertEquals(emptyList(), up.mapNotNull(::fault), "what a screen reader is given")
        }
    }
}

/** What is wrong with what [node] says, or null. */
internal fun fault(node: SemanticsNode): String? {
    val c = node.config
    val typed = c.contains(SemanticsActions.SetText)
    val named = c.getOrNull(SemanticsProperties.ContentDescription)
    val said = named ?: c.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    // Material wraps a sheet's handle, which has its own name, in a box that shows a tooltip when held.
    val handle = !c.contains(SemanticsActions.OnClick) && node.children.any { it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Drag handle") }
    // A word of a sentence that can be tapped is handed over as a link inside the sentence's own text; its node is for tests only.
    val link = c.any { (key, _) -> key.name == "LinkTestMarker" }
    val used = !handle && !link && listOf(SemanticsActions.OnClick, SemanticsActions.OnLongClick, SemanticsActions.SetProgress, SemanticsActions.SetText).any { c.contains(it) }
    val where = "${c.getOrNull(SemanticsProperties.TestTag) ?: "untagged"} $said"
    return when {
        typed && named != null -> "$where: a field named by a contentDescription"
        used && said.none { s -> s.any(Char::isLetterOrDigit) } -> "$where: no name"
        said.any { s -> s.any { it in SIGNS } } -> "$where: a sign is said"
        used && said.size > 1 && said.any { it.length == 1 && it[0].isLetter() } -> "$where: a placeholder letter is said"
        else -> null
    }
}

private const val SIGNS = "▾▴›✓✕✎↶↷▭⋯⚙←→"

private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }
