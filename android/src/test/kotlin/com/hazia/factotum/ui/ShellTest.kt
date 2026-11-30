package com.hazia.factotum.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShellTest {

    @get:Rule val compose = createComposeRule()

    private fun show(fontScale: Float = 1f, actions: ShellActions = ShellActions()) = compose.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
            MaterialTheme { Shell(actions = actions) }
        }
    }

    /** The label's size as drawn, in sp at the system's normal text size: its font size times the font scale. */
    private fun drawnLabelSp(tag: String, fontScale: Float): Float {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.single().layoutInput.style.fontSize.value * fontScale
    }

    /** SPEC:R191: on a fresh install the bar reads Today · Calendar · Hub · Pages · Check-in. */
    @Test
    fun theBarOnAFreshInstallReadsTodayCalendarHubPagesCheckIn() {
        assertEquals(listOf("Today", "Calendar", "Hub", "Pages", "Check-in"), barOnFreshInstall.map { it.label })
    }

    @Test
    fun theAppOpensOnTodayAndTheBarSwitchesDestination() {
        show()

        compose.onNodeWithTag("bar:TODAY").assertIsSelected()
        compose.onNodeWithTag("screen:TODAY").assertExists()

        compose.onNodeWithTag("bar:PAGES").performClick()
        compose.onNodeWithTag("bar:PAGES").assertIsSelected()
        compose.onNodeWithTag("bar:TODAY").assertIsNotSelected()
        compose.onNodeWithTag("screen:PAGES").assertExists()
        compose.onNodeWithTag("screen:TODAY").assertDoesNotExist()
    }

    /** SPEC:R191, header and bar B: a long press on the Hub captures, and the Hub is never the current tab. */
    @Test
    fun aLongPressOnTheHubCapturesAndTheHubIsNeverTheCurrentTab() {
        var capture = 0
        show(actions = ShellActions(capture = { capture++ }))

        compose.onNodeWithTag("bar:HUB").performTouchInput { longClick() }
        compose.waitForIdle()

        assertEquals(1, capture)
        compose.onNodeWithTag("hub-sheet").assertDoesNotExist()
        compose.onNodeWithTag("bar:TODAY").assertIsSelected()
        compose.onNodeWithTag("screen:TODAY").assertExists()
    }

    /** M1's Hub sheet (owner, 2026-11-30): the capture line, then Reminders, Habits and Settings; a choice opens it and closes the sheet. */
    @Test
    fun theHubOpensASheetWithCaptureRemindersHabitsAndSettings() {
        val opened = mutableListOf<HubScreen>()
        show(actions = ShellActions(open = { opened += it }))

        compose.onNodeWithTag("bar:HUB").performClick()
        compose.waitForIdle()
        listOf("hub:capture", "hub:REMINDERS", "hub:HABITS", "hub:SETTINGS").forEach { compose.onNodeWithTag(it).assertExists() }
        compose.onNodeWithTag("bar:TODAY").assertIsSelected()

        compose.onNodeWithTag("hub:SETTINGS").performClick()
        compose.waitForIdle()

        assertEquals(listOf(HubScreen.SETTINGS), opened)
        compose.onNodeWithTag("hub-sheet").assertDoesNotExist()
    }

    /** M1 (owner, 2026-11-30): Calendar, Pages and Check-in stay in the bar and say they come later. */
    @Test
    fun calendarPagesAndCheckInSayTheyComeInALaterVersion() {
        show()

        for (d in listOf(Destination.CALENDAR, Destination.PAGES, Destination.CHECK_IN)) {
            compose.onNodeWithTag("bar:${d.name}").performClick()
            compose.onNodeWithText("Coming in a later version.").assertExists()
        }
        compose.onNodeWithTag("bar:TODAY").performClick()
        compose.onNodeWithText("Coming in a later version.").assertDoesNotExist()
    }

    /** Header and bar B: a 64 dp header with Search, edit and Settings, an 80 dp bar, and five equal places. */
    @Test
    fun theHeaderIs64DpWithSearchEditAndSettingsAndTheBarIs80DpInFiveEqualPlaces() {
        show()

        compose.onNodeWithTag("header").assertHeightIsEqualTo(64.dp)
        compose.onNodeWithTag("bar").assertHeightIsEqualTo(80.dp)
        listOf("Search", "Edit", "Settings").forEach { compose.onNodeWithTag("header:$it").assertExists() }
        val widths = barOnFreshInstall.map { compose.onNodeWithTag("bar:${it.name}").getBoundsInRoot().let { b -> b.right - b.left } }
        assertEquals(1, widths.distinct().size, "widths $widths")
    }

    /** The Hub's 44 dp circle overhangs its 32 dp slot by 6 dp above and below, so its label shares the others' baseline. */
    @Test
    fun theHubsCircleOverhangsItsSlotAndItsLabelSharesTheOthersBaseline() {
        show()

        compose.onNodeWithTag("hub-circle", useUnmergedTree = true).assertWidthIsEqualTo(44.dp).assertHeightIsEqualTo(44.dp)
        val labels = barOnFreshInstall.map { compose.onNodeWithTag("label:${it.name}", useUnmergedTree = true).getBoundsInRoot().bottom }
        assertEquals(1, labels.distinct().size, "label bottoms $labels")
    }

    /** Bar labels grow with the text size up to 1.3 × 12 sp (owner, 2026-11-30). */
    @Test
    fun aBarLabelGrowsWithTheTextSizeUpTo15Point6Sp() {
        show(fontScale = 2f)
        assertEquals(15.6f, drawnLabelSp("label:CALENDAR", 2f), 0.01f)
    }

    @Test
    fun aBarLabelIs12SpAtTheNormalTextSizeAndGrowsBelowTheCap() {
        assertEquals(12f, barLabelSize(1f).value, 0.001f)
        assertEquals(13.2f, barLabelSize(1.1f).value * 1.1f, 0.001f)
        assertEquals(15.6f, barLabelSize(1.3f).value * 1.3f, 0.001f)
        assertEquals(15.6f, barLabelSize(2f).value * 2f, 0.001f)
    }

    /** The header title grows with the text size up to 1.3 × 22 sp (owner, 2026-11-30, T2). */
    @Test
    fun theHeaderTitleGrowsWithTheTextSizeUpTo28Point6Sp() {
        show(fontScale = 2f)
        assertEquals(28.6f, drawnLabelSp("header-title", 2f), 0.01f)
        assertEquals(22f, headerTitleSize(1f).value, 0.001f)
        assertEquals(24.2f, headerTitleSize(1.1f).value * 1.1f, 0.001f)
    }
}
