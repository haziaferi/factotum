package com.hazia.factotum.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.hazia.factotum.data.trash.TrashKind
import com.hazia.factotum.data.trash.Trashed
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** SPEC:R253: the Trash, its groups and dates, its selection, and Empty Trash taking only what it showed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w412dp-h1600dp")
class TrashScreenTest {

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private val zone = TimeZone.UTC
    private val today = LocalDate(2026, 12, 13)
    private fun at(y: Int, m: Int, d: Int, h: Int = 9) = LocalDateTime(y, m, d, h, 0).toInstant(zone).toEpochMilliseconds()

    private val plumber = Trashed(TrashKind.ITEM, "p", "Call the plumber", at(2026, 12, 13))
    private val book = Trashed(TrashKind.ITEM, "b", "Return the book", at(2026, 12, 12))
    private val floss = Trashed(TrashKind.HABIT, "f", "Floss", at(2026, 11, 28))
    private val errands = Trashed(TrashKind.LABEL, "e", "Errands", at(2025, 11, 28))
    private val all = listOf(plumber, book, floss, errands)

    @Test
    fun aRowSaysTheDayItWent() {
        assertEquals("Deleted today", deletedWords(plumber.deletedAt, today, zone))
        assertEquals("Deleted yesterday", deletedWords(book.deletedAt, today, zone))
        assertEquals("Deleted 28 Nov", deletedWords(floss.deletedAt, today, zone))
        assertEquals("Deleted 28 Nov 2025", deletedWords(errands.deletedAt, today, zone))
        // The day is the local one: 23:30 UTC is the next day an hour east.
        assertEquals("Deleted today", deletedWords(at(2026, 12, 12, 23) + 30 * 60_000, today, TimeZone.of("Europe/Rome")))
    }

    private fun show(state: TrashState, actions: TrashActions, width: Int? = null) = compose.setContent {
        MaterialTheme {
            Column(if (width != null) Modifier.width(width.dp) else Modifier) {
                if (state.selecting) TrashSelectionHeader(state, actions)
                TrashScreen(0, state, actions)
            }
        }
    }

    @Test
    fun theTrashGroupsItsRowsAndSaysWhatItKeeps() {
        show(TrashState(), TrashActions(load = { all }, today = { today }, zone = { zone }))

        compose.onNodeWithText("Items").assertIsDisplayed()
        compose.onNodeWithText("Habits").assertIsDisplayed()
        compose.onNodeWithText("Labels").assertIsDisplayed()
        compose.onNodeWithTag("trash:ITEM:p").assertTextContains("Deleted today")
        compose.onNodeWithTag("trash:line").assertTextContains(TrashWords.KEPT)
    }

    @Test
    fun holdingEmptyTrashDeletesForeverWhatItShowedAndATapDoesNothing() {
        val emptied = mutableListOf<List<Trashed>>()
        var listed = listOf(plumber, floss)
        show(TrashState(), TrashActions(load = { listed }, empty = { emptied += it }, today = { today }, zone = { zone }))

        compose.onNodeWithTag("trash:empty").performClick()
        compose.waitForIdle()
        assertEquals(emptyList(), emptied, "a tap is not a hold")

        // A deletion that arrives after the Trash was drawn is not among what the hold empties.
        listed = listOf(plumber, floss, book)
        hold("trash:empty")
        assertEquals(listOf(listOf(plumber, floss)), emptied)
    }

    /** Holds [tag] down past [HOLD_MS], then lets go: on the root, as the held button may be gone by then. */
    private fun hold(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(HOLD_MS + 200)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    @Test
    fun aLongPressSelectsAndRestoreRestoresTheSelection() {
        val state = TrashState()
        val restored = mutableListOf<List<Trashed>>()
        show(state, TrashActions(load = { all }, restore = { restored += it; emptyList() }, today = { today }, zone = { zone }))

        compose.onNodeWithTag("trash:HABIT:f").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithText("1 selected").assertIsDisplayed()
        compose.onNodeWithTag("trash:LABEL:e").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("2 selected").assertIsDisplayed()

        compose.onNodeWithTag("trash:restore").performClick()
        compose.waitForIdle()
        assertEquals(listOf(listOf(floss, errands)), restored)
        assertEquals(false, state.selecting)
    }

    @Test
    fun aLabelWhoseNameWasTakenIsSaidToStay() {
        val state = TrashState()
        show(state, TrashActions(load = { all }, restore = { it }, today = { today }, zone = { zone }))

        compose.onNodeWithTag("trash:LABEL:e").performTouchInput { longClick() }
        compose.onNodeWithTag("trash:restore").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("trash:kept").assertTextContains("Errands", substring = true)
    }

    @Test
    fun deleteForeverIsHeldAndTakesTheSelection() {
        val state = TrashState()
        val gone = mutableListOf<List<Trashed>>()
        show(state, TrashActions(load = { all }, deleteForever = { gone += it }, today = { today }, zone = { zone }))
        compose.onNodeWithTag("trash:ITEM:b").performTouchInput { longClick() }
        compose.waitForIdle()

        compose.onNodeWithTag("trash:delete-forever").performClick()
        compose.waitForIdle()
        assertEquals(emptyList(), gone)
        assertEquals(true, state.selecting, "a tap leaves the selection as it was")
        hold("trash:delete-forever")
        assertEquals(listOf(listOf(book)), gone)
    }

    @Test
    fun at320DpTheSelectionsActionsDropToASecondLine() {
        val state = TrashState().apply { select() }
        show(state, TrashActions(load = { all }, today = { today }, zone = { zone }), width = 320)
        compose.onNodeWithTag("trash:ITEM:p").performClick()
        compose.waitForIdle()

        val close = compose.onNodeWithTag("trash:close").getBoundsInRoot()
        val restore = compose.onNodeWithTag("trash:restore").getBoundsInRoot()
        assert(restore.top >= close.bottom) { "Restore is under the ✕ line" }
    }
}
