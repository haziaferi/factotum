package com.hazia.factotum.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import com.hazia.factotum.core.label.GUIDED_SWATCHES
import com.hazia.factotum.core.label.Vision
import com.hazia.factotum.data.LabelSummary
import com.hazia.factotum.data.label.Carrier
import com.hazia.factotum.data.label.CarrierKind
import com.hazia.factotum.data.label.Label
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** SPEC:R252, R254: Settings, Settings › Labels, a label's page and the guided colours. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w412dp-h1600dp")
class LabelScreensTest {

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private val navy = GUIDED_SWATCHES.first { it.name == "Navy" }.argb
    private val sage = GUIDED_SWATCHES.first { it.name == "Sage" }.argb

    private fun carrier(kind: CarrierKind, title: String) = Carrier(kind, title, title)

    private val health = LabelSummary(
        Label("h", "Health", sage, 1.0),
        listOf(carrier(CarrierKind.ITEM, "Dentist"), carrier(CarrierKind.HABIT, "Water"), carrier(CarrierKind.HABIT, "Stretch"), carrier(CarrierKind.ITEM, "Pills"), carrier(CarrierKind.ITEM, "Gym"), carrier(CarrierKind.HABIT, "Walk")),
    )
    private val home = LabelSummary(Label("o", "Home", navy, 2.0), listOf(carrier(CarrierKind.ITEM, "Bins"), carrier(CarrierKind.PAGE, "House notes")))
    private val work = LabelSummary(Label("w", "Work", 0xFF123456, 3.0), emptyList())

    @Test
    fun theRowsSayHowManyAndWhatKind() {
        assertEquals("3 labels, and what each colour means", labelsRowWords(3))
        assertEquals("1 label, and what each colour means", labelsRowWords(1))
        assertEquals("2 items, kept until you empty it", trashRowWords(2))
        assertEquals("Items and habits · 6", carriedSummary(health.carriers))
        assertEquals("Items and pages · 2", carriedSummary(home.carriers))
        assertEquals("Dentist, Water, Stretch and 3 more", carriedBy(health.carriers))
        assertEquals("Bins and House notes", carriedBy(home.carriers))
        assertEquals("Navy", colourName(navy))
        assertEquals("Custom", colourName(0xFF123456))
        assertEquals("Close to Home for red-green colour blindness", closeWords("Home", setOf(Vision.PROTAN, Vision.DEUTAN)))
        assertEquals("Close to Home for blue-yellow colour blindness", closeWords("Home", setOf(Vision.TRITAN)))
        assertEquals("Close to Home for red-green and blue-yellow colour blindness", closeWords("Home", setOf(Vision.TRITAN, Vision.DEUTAN)))
        assertEquals("Close to Home", closeWords("Home", Vision.entries.toSet()))
    }

    @Test
    fun settingsListsLabelsTrashAndAboutFirst() {
        var opened = ""
        compose.setContent { MaterialTheme { SettingsScreen(3, 2, { opened += "L" }, { opened += "T" }, { opened += "A" }) } }

        compose.onNodeWithTag("settings:labels").assertTextContains("3 labels, and what each colour means")
        compose.onNodeWithTag("settings:trash").assertTextContains("2 items, kept until you empty it")
        compose.onNodeWithTag("settings:labels").performClick()
        compose.onNodeWithTag("settings:trash").performClick()
        compose.onNodeWithTag("settings:about").performClick()
        assertEquals("LTA", opened)
    }

    @Test
    fun theLabelsListShowsEachWithWhatCarriesItAndOpensItsPage() {
        var opened: String? = null
        compose.setContent { MaterialTheme { LabelsScreen(0, LabelActions(load = { listOf(health, home) }), editing = false, open = { opened = it }) } }

        compose.onNodeWithTag("label:h").assertTextContains("Items and habits · 6")
        compose.onNodeWithTag("label:o").performClick()
        assertEquals("o", opened)
    }

    @Test
    fun editingMovesALabelUpOrDownAndNeverPastTheEnds() {
        val moves = mutableListOf<Pair<String, String?>>()
        compose.setContent { MaterialTheme { LabelsScreen(0, LabelActions(load = { listOf(health, home, work) }, move = { id, before -> moves += id to before }), editing = true, open = {}) } }

        compose.onNodeWithTag("move-up:h").assertIsNotEnabled()
        compose.onNodeWithTag("move-down:w").assertIsNotEnabled()
        compose.onNodeWithTag("move-up:w").performClick()
        compose.onNodeWithTag("move-down:h").performClick()
        compose.onNodeWithTag("move-down:o").performClick()
        compose.waitForIdle()
        // Up goes before the one above; down goes before the one two below, or last.
        assertEquals(listOf("w" to "o", "h" to "w", "o" to null), moves)
    }

    @Test
    fun aLabelsPageNamesItsColourAndWhatCarriesItAndRenamesInPlace() {
        val renames = mutableListOf<String>()
        compose.setContent { MaterialTheme { LabelPage("h", 0, LabelActions(load = { listOf(health, home) }, rename = { _, n -> renames += n; n != "Home" }), onDeleted = {}) } }

        compose.onNodeWithTag("label:colour").assertTextContains("Sage")
        compose.onNodeWithTag("label:carried").assertTextContains("Dentist, Water, Stretch and 3 more")
        compose.onNodeWithTag("label:name").performTextReplacement("Home")
        compose.onNodeWithTag("label:name").performImeAction()
        compose.waitForIdle()
        compose.onNodeWithText(LabelWords.NAME_TAKEN).assertIsDisplayed()
        assertEquals(listOf("Home"), renames)
    }

    @Test
    fun aNameTypedAndLeftWithoutDoneIsSaved() {
        val renames = mutableListOf<String>()
        var open by mutableStateOf(true)
        val actions = LabelActions(load = { listOf(health) }, rename = { _, n -> renames += n; true }, background = CoroutineScope(Dispatchers.Unconfined))
        compose.setContent { MaterialTheme { if (open) LabelPage("h", 0, actions, onDeleted = {}) } }
        compose.onNodeWithTag("label:name").performTextReplacement("Wellbeing")
        open = false
        compose.waitForIdle()
        assertEquals(listOf("Wellbeing"), renames)
    }

    @Test
    fun aPageWhoseLabelWentElsewhereCloses() {
        var gone = 0
        compose.setContent { MaterialTheme { LabelPage("h", 0, LabelActions(load = { listOf(home) }), onDeleted = {}, onGone = { gone++ }) } }
        compose.waitForIdle()
        assertEquals(1, gone)
    }

    @Test
    fun deletingALabelClosesItsPage() {
        val deleted = mutableListOf<String>()
        var closed: String? = null
        compose.setContent { MaterialTheme { LabelPage("h", 0, LabelActions(load = { listOf(health) }, delete = { deleted += it }), onDeleted = { closed = it }) } }
        compose.onNodeWithTag("label:delete").performClick()
        compose.waitForIdle()
        assertEquals(listOf("h"), deleted)
        assertEquals("h", closed)
    }

    @Test
    fun theListSaysALabelWasDeletedAndItsUndoBringsItBack() {
        val restored = mutableListOf<String>()
        compose.setContent { MaterialTheme { LabelsScreen(1, LabelActions(load = { listOf(home) }, restore = { restored += it; true }), editing = false, open = {}, undo = "h") } }
        compose.onNodeWithText(LabelWords.DELETED).assertIsDisplayed()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(listOf("h"), restored)
    }

    @Test
    fun theColourSheetRingsTheLabelsOwnAndNamesWhoWearsEachOther() {
        var picked: Long? = null
        compose.setContent { MaterialTheme { ColourSheet(health.label, listOf(health.label, home.label), onPick = { picked = it }, onDismiss = {}) } }

        compose.onNodeWithText("Colour for Health").assertIsDisplayed()
        compose.onNodeWithText(LabelWords.APART).assertIsDisplayed()
        GUIDED_SWATCHES.forEach { compose.onNodeWithTag("swatch:${it.name}").assertExists() }
        compose.onNodeWithTag("swatch:Navy").assertTextContains("Home")
        compose.onNodeWithTag("swatch:Sage").assertTextContains("Health")
        compose.onNodeWithTag("swatch:Navy").performClick()
        assertEquals(navy, picked)
    }

    @Test
    fun aCustomColourCloseToAnotherLabelIsNamedNotBlocked() {
        var picked: Long? = null
        // Health starting from Home's own Navy: as close as two colours can be.
        compose.setContent { MaterialTheme { ColourSheet(health.label.copy(color = navy), listOf(health.label, home.label), onPick = { picked = it }, onDismiss = {}) } }

        compose.onNodeWithTag("colour:custom").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("custom:close").assertTextContains("Close to Home", substring = true)
        compose.onNodeWithTag("custom:use").performClick()
        assert(picked != null) { "a close colour is still used" }
    }
}
