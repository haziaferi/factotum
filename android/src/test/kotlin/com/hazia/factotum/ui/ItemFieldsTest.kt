package com.hazia.factotum.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertTextEquals
import com.hazia.factotum.data.item.Item
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.RowLabel
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.item.Today
import com.hazia.factotum.data.item.TodayRow
import com.hazia.factotum.data.item.TodayZone
import com.hazia.factotum.data.label.Label
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** An item's title and label, changed on its page (SPEC:R258). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w412dp-h1600dp")
class ItemFieldsTest {

    @get:Rule val compose = createComposeRule()

    private val dec1 = LocalDate(2026, 12, 1)
    private val labels = mutableListOf(Label("work", "Work", 0xFF1565C0, 1.0), Label("home", "Home", 0xFF8E4B10, 2.0))
    private var title = "Call the bank"
    private var label: String? = "home"
    private var works = true
    private val log = mutableListOf<String>()
    private var shown by mutableStateOf(true)

    private fun item() = Item("bank", ItemKind.TASK, title, null, dec1, null, null, null, null, false, TaskStatus.PENDING, 0, null, null)

    private fun row() = TodayRow("bank", ItemKind.TASK, title, dec1, null, null, null, null, false, 0, labels.firstOrNull { it.id == label }?.let { RowLabel(it.id, it.name, it.color) })

    /** Today with one row, its page open, over a store that keeps what is written. */
    private fun openPage() {
        compose.setContent {
            MaterialTheme {
                if (shown) TodayScreen(
                    refresh = 0,
                    actions = TodayActions(
                        load = { Today(dec1, TodayZone(emptyList(), emptyList()), TodayZone(listOf(row()), emptyList()), LocalDateTime(2026, 12, 2, 0, 0)) },
                        tick = { false },
                        untick = { },
                        item = { item() },
                        rename = { _, t -> log += "title:$t"; if (works) title = t; works },
                        labels = { labels.toList() },
                        setLabel = { _, l -> log += "label:$l"; if (works) label = l; works },
                        labelNamed = { name -> if (works) name.also { labels += Label(it, it, 0xFF000000, 3.0) } else null },
                        background = CoroutineScope(Dispatchers.Unconfined),
                    ),
                    onCapture = { },
                )
            }
        }
        tap("title:bank")
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag, useUnmergedTree = true).performClick()
        compose.waitForIdle()
    }

    private fun type(tag: String, text: String) {
        compose.onNodeWithTag(tag).performTextReplacement(text)
        compose.waitForIdle()
    }

    private fun done(tag: String) {
        compose.onNodeWithTag(tag).performImeAction()
        compose.waitForIdle()
    }

    @Test
    fun aTitleIsSavedOnceOnDoneAndUndoPutsTheOldOneBack_SPEC_R258() {
        openPage()
        type("page:title", " Call the new bank ")
        assertEquals(emptyList(), log, "a title was written while it was typed")
        done("page:title")
        compose.onNodeWithText(TodayWords.SAVED).assertExists()
        tap("title:bank")
        assertEquals(listOf("title:Call the new bank"), log)
        compose.onNodeWithText(TodayWords.UNDO).performClick()
        compose.waitForIdle()
        assertEquals("Call the bank", title)
    }

    @Test
    fun aTitleTypedAndLeftWithoutDoneIsSaved_SPEC_R258() {
        openPage()
        type("page:title", "Ring the bank")
        tap("title:bank")
        assertEquals("Ring the bank", title)
        compose.onNodeWithText(TodayWords.SAVED).assertExists()
    }

    @Test
    fun aTitleTypedAsTheScreenIsLeftIsSaved_SPEC_R258() {
        openPage()
        type("page:title", "Ring the bank")
        shown = false
        compose.waitForIdle()
        assertEquals(listOf("title:Ring the bank"), log)
    }

    @Test
    fun aBlankTitleIsPutBackAndWritesNothing_SPEC_R258() {
        openPage()
        type("page:title", "  ")
        done("page:title")
        compose.onNodeWithTag("page:title").assertTextEquals("Call the bank")
        assertEquals(emptyList(), log)
    }

    @Test
    fun aTitleThatCouldNotBeSavedOffersNoUndoAndIsTriedAgainOnLeaving_SPEC_R258() {
        works = false
        openPage()
        type("page:title", "Ring the bank")
        done("page:title")
        compose.onNodeWithText(TodayWords.SAVED).assertDoesNotExist()
        works = true
        tap("title:bank")
        assertEquals("Ring the bank", title)
    }

    @Test
    fun thePickerMarksTheItemsLabelAndATapReplacesItWithUndo_SPEC_R258() {
        openPage()
        tap("page:label")
        compose.onNodeWithTag("pick:home").assertIsSelected()
        compose.onNodeWithTag("pick:work").assertIsNotSelected()
        tap("pick:work")
        compose.onNodeWithTag("label-picker").assertDoesNotExist()
        assertEquals("work", label)
        compose.onNodeWithText(TodayWords.UNDO).performClick()
        compose.waitForIdle()
        assertEquals("home", label)
    }

    @Test
    fun aTapOnTheItemsOwnLabelTakesItOff_SPEC_R258() {
        openPage()
        tap("page:label")
        tap("pick:home")
        assertNull(label)
        compose.onNodeWithText(ItemWords.ADD_LABEL).assertExists()
    }

    @Test
    fun theBoxFiltersAndMakesALabelOnlyOfANameNoneHas_SPEC_R258() {
        openPage()
        tap("page:label")
        type("pick:search", "wo")
        compose.onNodeWithTag("pick:work").assertExists()
        compose.onNodeWithTag("pick:home").assertDoesNotExist()
        // Half of "Work": Done makes nothing of it, though the chip offers to.
        done("pick:search")
        assertEquals(emptyList(), log)
        compose.onNodeWithTag("pick:create").assertExists()
        type("pick:search", " WORK")
        compose.onNodeWithTag("pick:create").assertDoesNotExist()
        type("pick:search", "Errands")
        done("pick:search")
        assertEquals(listOf("label:Errands"), log)
        assertEquals("Errands", label)
    }

    @Test
    fun aLabelThatCouldNotBeMadeLeavesTheItemsOwn_SPEC_R258() {
        works = false
        openPage()
        tap("page:label")
        type("pick:search", "Errands")
        tap("pick:create")
        assertEquals(emptyList(), log)
        assertEquals("home", label)
        compose.onNodeWithText(TodayWords.SAVED).assertDoesNotExist()
    }

    @Test
    fun thePickerListsLabelsByName_SPEC_R258() {
        assertEquals(listOf("Home", "Work") to null, pickable(labels, "").let { (l, c) -> l.map { it.name } to c })
        assertEquals(listOf("Home") to "ho", pickable(labels, "ho").let { (l, c) -> l.map { it.name } to c })
    }
}
