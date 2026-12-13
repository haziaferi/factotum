package com.hazia.factotum.ui

import androidx.compose.runtime.saveable.Saver

/**
 * A screen open over the bar's destination (SPEC:R255): one of the Hub sheet's, or one behind ⚙. They stack: Settings, then
 * Labels, then a label's page; Back closes the top one and a tab on the bar closes them all.
 */
sealed interface Over {
    data class Hub(val screen: HubScreen) : Over
    data object Settings : Over
    data object Labels : Over
    data class Label(val id: String) : Over
    data object Trash : Over
    data object About : Over

    /** What the header names it; a label's page is named by the label, which [Label] does not hold. */
    val title: String?
        get() = when (this) {
            is Hub -> screen.label
            Settings -> LabelWords.SETTINGS
            Labels -> LabelWords.LABELS
            is Label -> null
            Trash -> LabelWords.TRASH
            About -> LabelWords.ABOUT
        }

    /** The Hub's screens are reached from the bar and closed by it; the ones behind ⚙ have ← in the header. */
    val hasBack: Boolean get() = this !is Hub

    companion object {
        private fun Over.code(): String = when (this) {
            is Hub -> "hub:${screen.name}"
            Settings -> "settings"
            Labels -> "labels"
            is Label -> "label:$id"
            Trash -> "trash"
            About -> "about"
        }

        private fun of(code: String): Over? = when {
            code.startsWith("hub:") -> HubScreen.entries.firstOrNull { it.name == code.removePrefix("hub:") }?.let(::Hub)
            code.startsWith("label:") -> Label(code.removePrefix("label:"))
            code == "settings" -> Settings
            code == "labels" -> Labels
            code == "trash" -> Trash
            code == "about" -> About
            else -> null
        }

        /** The stack a card of the Hub's sheet opens: its screen alone, over the bar (SPEC:R255, R257). */
        fun fromHub(screen: HubScreen): List<Over> = listOf(Hub(screen))

        /** Keeps the stack across a configuration change or process death as one string, a screen a line. */
        val StackSaver: Saver<List<Over>, String> = Saver(
            save = { stack -> stack.joinToString("\n") { it.code() } },
            restore = { s -> s.split("\n").filter { it.isNotEmpty() }.mapNotNull(::of) },
        )
    }
}
