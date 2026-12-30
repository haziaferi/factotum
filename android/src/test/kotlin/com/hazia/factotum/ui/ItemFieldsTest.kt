package com.hazia.factotum.ui

import android.app.Application
import android.view.View
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hazia.factotum.data.item.Item
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.ReminderRow
import com.hazia.factotum.data.item.RemindersList
import com.hazia.factotum.data.item.RowLabel
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.item.Today
import com.hazia.factotum.data.item.TodayRow
import com.hazia.factotum.data.item.TodayZone
import com.hazia.factotum.data.label.Label
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** An item's title, label and notes, changed on its page (SPEC:R258, R259). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w412dp-h1600dp")
class ItemFieldsTest {

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private val dec1 = LocalDate(2026, 12, 1)
    private val labels = mutableListOf(Label("work", "Work", 0xFF1565C0, 1.0), Label("home", "Home", 0xFF8E4B10, 2.0))
    private var title = "Call the bank"
    private var label: String? = "home"
    private var notes: String? = null
    private var works = true
    private var deleted = false
    private var occurrence: LocalDateTime? = null
    /** Holds every write of notes, and the making of a label, until it completes, when set. */
    private var gate: CompletableDeferred<Unit>? = null
    private val log = mutableListOf<String>()
    private var shown by mutableStateOf(true)

    private fun item() = Item("bank", ItemKind.TASK, title, null, dec1, null, null, null, null, false, TaskStatus.PENDING, 0, null, null, notes = notes)

    private fun row() = TodayRow("bank", ItemKind.TASK, title, dec1, null, null, null, occurrence, false, 0, labels.firstOrNull { it.id == label }?.let { RowLabel(it.id, it.name, it.color) })

    private val ends = LocalDateTime(2026, 12, 2, 0, 0)

    private val background = CoroutineScope(Dispatchers.Unconfined)

    /** A store of one item that keeps what is written. */
    private val actions = TodayActions(
        load = { Today(dec1, TodayZone(emptyList(), emptyList()), TodayZone(listOf(row()), emptyList()), ends) },
        tick = { false },
        untick = { },
        item = { item() },
        rename = { _, t -> log += "title:$t"; if (works) title = t; works },
        setNotes = { _, n ->
            log += "notes:$n"
            gate?.await()
            (works && !deleted).also { if (it) notes = n?.ifBlank { null } }
        },
        deleteItem = { log += "delete"; deleted = true; true },
        skipToday = { log += "skip"; "skip" },
        restoreItem = { deleted = false; true },
        labels = { labels.toList() },
        setLabel = { _, l -> log += "label:$l"; if (works) label = l; works },
        labelNamed = { name ->
            gate?.await()
            if (works) name.also { labels += Label(it, it, 0xFF000000, 3.0) } else null
        },
        background = background,
        outliving = { change -> background.launch { change() }.join() },
    )

    /** Today with one row, its page open. */
    private fun openPage() {
        compose.setContent { MaterialTheme { if (shown) TodayScreen(refresh = 0, actions = actions, onCapture = { }) } }
        tap("title:bank")
    }

    /** The Reminders list with the same row, its page open (SPEC:R257). */
    private fun openPageOnReminders() {
        val list = RemindersActions(load = { RemindersList(dec1, listOf(ReminderRow(row(), LocalDateTime(2026, 12, 1, 9, 0))), emptyList(), ends) })
        compose.setContent { MaterialTheme { if (shown) RemindersScreen(refresh = 0, actions = list, items = actions) } }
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

    /** Leaves the screen, and only then lets the write it was waiting for end. */
    private fun leaveBeforeTheWriteEnds() {
        shown = false
        compose.waitForIdle()
        compose.runOnUiThread { gate?.complete(Unit) }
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
    fun aTitleTypedAsTheAppIsLeftIsSavedWithThePageStillOpen_SPEC_R258() {
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        }
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                MaterialTheme { TodayScreen(refresh = 0, actions = actions, onCapture = { }) }
            }
        }
        tap("title:bank")
        type("page:title", "Ring the bank")
        assertEquals(emptyList(), log)
        compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        compose.waitForIdle()
        assertEquals(listOf("title:Ring the bank"), log)
        compose.onNodeWithTag("page:title").assertExists()
    }

    @Test
    fun openingAnotherFieldSavesTheTitleTyped_SPEC_R258() {
        openPage()
        for ((field, close) in listOf("page:when" to "when:cancel", "page:add-reminder" to "reminder:cancel", "page:label" to "pick:home")) {
            type("page:title", "Before $field")
            tap(field)
            assertEquals("Before $field", title)
            tap(close)
        }
    }

    @Test
    fun aTitleFromElsewhereLeavesTheOneBeingTyped_SPEC_R258() {
        openPage()
        tap("page:label")
        type("page:title", "Ring the ba")
        title = "From the other phone"
        tap("pick:work")
        compose.onNodeWithTag("page:title").assertTextEquals("Title", "Ring the ba")
        tap("title:bank")
        assertEquals("Ring the ba", title)
    }

    @Test
    fun aTitleFromElsewhereIsShownWhenNoneIsTyped_SPEC_R258() {
        openPage()
        title = "From the other phone"
        tap("page:label")
        tap("pick:work")
        compose.onNodeWithTag("page:title").assertTextEquals("Title", "From the other phone")
        tap("title:bank")
        assertEquals(listOf("label:work"), log)
    }

    @Test
    fun aPastedLineBreakIsASpace_SPEC_R258() {
        openPage()
        type("page:title", "Ring\r\nthe bank\n")
        done("page:title")
        assertEquals(listOf("title:Ring the bank"), log)
        tap("page:label")
        type("pick:search", "Errands\nin town")
        done("pick:search")
        assertEquals("Errands in town", label)
    }

    @Test
    fun theRemindersListChangesATitleAndALabelToo_SPEC_R258() {
        openPageOnReminders()
        type("page:title", "Ring the bank")
        done("page:title")
        assertEquals("Ring the bank", title)
        compose.onNodeWithText(TodayWords.UNDO).performClick()
        compose.waitForIdle()
        assertEquals("Call the bank", title)
        tap("page:label")
        tap("pick:work")
        assertEquals("work", label)
    }

    @Test
    @Config(fontScale = 2f)
    fun theTitlesLineKeepsClearOfItsTextAtTheLargestSize_SPEC_R258() {
        openPage()
        val field = compose.onNodeWithTag("page:title").getBoundsInRoot()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("page:title").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val text = with(compose.density) { layouts.single().size.height.toDp() }
        // The line lies 8 dp above the field's foot and the text is centred, so as much is kept free over it.
        assertTrue(field.bottom - field.top >= text + 18.dp, "the line crosses the text: field ${field.bottom - field.top}, text $text")
    }

    @Test
    fun aBlankTitleIsPutBackAndWritesNothing_SPEC_R258() {
        openPage()
        type("page:title", "  ")
        done("page:title")
        compose.onNodeWithTag("page:title").assertTextEquals("Title", "Call the bank")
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

    /** The label is made and then put on the item, two writes that are one change to the person. */
    @Test
    fun aNewLabelIsPutOnTheItemThoughTheScreenIsLeftMeanwhile_SPEC_R258() {
        gate = CompletableDeferred()
        openPage()
        tap("page:label")
        type("pick:search", "Errands")
        tap("pick:create")
        leaveBeforeTheWriteEnds()
        assertEquals("Errands", label)
    }

    @Test
    fun notesTypedAreSavedOnLeavingThePageAndUndoTakesThemAway_SPEC_R259() {
        openPage()
        compose.onNodeWithText(ItemWords.ADD_NOTE, useUnmergedTree = true).assertExists()
        type("page:notes", "Ask for Ms Rossi\r\nBring the form\n")
        compose.onNodeWithText(ItemWords.ADD_NOTE, useUnmergedTree = true).assertDoesNotExist()
        assertEquals(emptyList(), log, "notes were written while they were typed")
        tap("title:bank")
        assertEquals(listOf("notes:Ask for Ms Rossi\nBring the form"), log)
        compose.onNodeWithText(TodayWords.UNDO).performClick()
        compose.waitForIdle()
        assertNull(notes)
    }

    @Test
    fun goingFromTheNotesToAnotherFieldSavesThem_SPEC_R259() {
        openPage()
        type("page:notes", "Bring the form")
        tap("page:title")
        assertEquals(listOf("notes:Bring the form"), log)
        type("page:notes", "Bring both forms")
        tap("page:label")
        assertEquals("Bring both forms", notes)
    }

    @Test
    fun clearedNotesAreTakenAwayAndUndoBringsThemBack_SPEC_R259() {
        notes = "Bring the form"
        openPage()
        compose.onNodeWithTag("page:notes").assertTextEquals("Notes", "Bring the form")
        type("page:notes", " ")
        tap("page:title")
        assertNull(notes)
        compose.onNodeWithText(TodayWords.UNDO).performClick()
        compose.waitForIdle()
        assertEquals("Bring the form", notes)
        compose.onNodeWithTag("page:notes").assertTextEquals("Notes", "Bring the form")
    }

    @Test
    fun notesThatCouldNotBeSavedStayTypedAndOfferNoUndo_SPEC_R259() {
        works = false
        openPage()
        type("page:notes", "Bring the form")
        tap("page:title")
        compose.onNodeWithText(TodayWords.SAVED).assertDoesNotExist()
        compose.onNodeWithTag("page:notes").assertTextEquals("Notes", "Bring the form")
        works = true
        tap("title:bank")
        assertEquals("Bring the form", notes)
    }

    /** Delete takes what was typed with it, so its Undo brings the item back whole, and the toast is Delete's. */
    @Test
    fun notesTypedAndThenDeletedAreBackWithTheItem_SPEC_R259() {
        openPage()
        type("page:notes", "Bring the form")
        tap("page:delete")
        assertEquals(listOf("notes:Bring the form", "delete"), log)
        assertEquals("Bring the form", notes)
        compose.onNodeWithText(ItemWords.DELETED).assertExists()
        compose.onNodeWithText(TodayWords.UNDO).performClick()
        compose.waitForIdle()
        assertEquals(false, deleted)
    }

    /** "Skip for today" saves what was typed first too, so its own toast, with its Undo, is the one left. */
    @Test
    fun notesTypedAndThenSkippedAreSavedUnderTheSkipsToast_SPEC_R259() {
        occurrence = LocalDateTime(2026, 12, 1, 9, 0)
        openPageOnReminders()
        type("page:notes", "Bring the form")
        tap("page:skip")
        assertEquals(listOf("notes:Bring the form", "skip"), log)
        compose.onNodeWithText(ItemWords.SKIPPED).assertExists()
    }

    /** Delete waits for notes still being written, which an item in the Trash would refuse. */
    @Test
    fun deleteWaitsForNotesStillBeingWritten_SPEC_R259() {
        gate = CompletableDeferred()
        openPage()
        type("page:notes", "Bring the form")
        tap("page:delete")
        assertEquals(listOf("notes:Bring the form"), log)
        compose.runOnUiThread { gate?.complete(Unit) }
        compose.waitForIdle()
        assertEquals("Bring the form" to true, notes to deleted)
        compose.onNodeWithText(ItemWords.DELETED).assertExists()
    }

    @Test
    fun deleteWaitingForNotesIsDoneThoughTheScreenIsLeft_SPEC_R256() {
        gate = CompletableDeferred()
        openPage()
        type("page:notes", "Bring the form")
        tap("page:delete")
        leaveBeforeTheWriteEnds()
        assertEquals("Bring the form" to true, notes to deleted)
    }

    @Test
    fun aSkipWaitingForNotesIsDoneThoughTheScreenIsLeft_SPEC_R257() {
        occurrence = LocalDateTime(2026, 12, 1, 9, 0)
        gate = CompletableDeferred()
        openPageOnReminders()
        type("page:notes", "Bring the form")
        tap("page:skip")
        leaveBeforeTheWriteEnds()
        assertEquals(listOf("notes:Bring the form", "skip"), log)
    }

    /** Notes put back as they were while the change is still being written: what was typed last stands. */
    @Test
    fun notesPutBackWhileAWriteIsUnderWayStand_SPEC_R259() {
        notes = "Bring the form"
        gate = CompletableDeferred()
        openPage()
        type("page:notes", "Bring both forms")
        tap("page:title")
        type("page:notes", "Bring the form")
        tap("title:bank")
        compose.runOnUiThread { gate?.complete(Unit) }
        compose.waitForIdle()
        assertEquals("Bring the form", notes)
    }

    @Test
    fun onlySpacesTypedReadAsNoNotes_SPEC_R259() {
        openPage()
        type("page:notes", " \n ")
        tap("page:title")
        assertEquals(emptyList(), log)
        compose.onNodeWithText(ItemWords.ADD_NOTE, useUnmergedTree = true).assertExists()
    }

    /** The window runs under the keyboard, so the screen leaves room for it and the last field can be seen. */
    @Test
    fun theScreenEndsAboveTheKeyboard_SPEC_R259() {
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            MaterialTheme { Shell { _, m -> TodayScreen(refresh = 0, actions = actions, onCapture = { }, modifier = m) } }
        }
        val screen = compose.onNodeWithTag("screen:TODAY")
        val bar = compose.onNodeWithTag("bar").getBoundsInRoot()
        assertEquals(bar.top, screen.getBoundsInRoot().bottom)
        val keyboard = with(compose.density) { 400.dp.roundToPx() }
        compose.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(view, WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard)).build())
        }
        compose.waitForIdle()
        assertEquals(bar.bottom - 400.dp, screen.getBoundsInRoot().bottom)
    }

    @Test
    fun theRemindersListChangesNotesToo_SPEC_R259() {
        openPageOnReminders()
        type("page:notes", "Bring the form")
        tap("title:bank")
        assertEquals("Bring the form", notes)
    }

    @Test
    fun thePickerListsLabelsByName_SPEC_R258() {
        assertEquals(listOf("Home", "Work") to null, pickable(labels, "").let { (l, c) -> l.map { it.name } to c })
        assertEquals(listOf("Home") to "ho", pickable(labels, "ho").let { (l, c) -> l.map { it.name } to c })
    }
}
