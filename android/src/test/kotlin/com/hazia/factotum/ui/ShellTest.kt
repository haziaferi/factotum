package com.hazia.factotum.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
// The plain Application: FactotumApplication would open the real database behind every test.
@Config(sdk = [36], application = Application::class)
class ShellTest {

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private fun show(fontScale: Float = 1f, actions: ShellActions = ShellActions()) = compose.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
            MaterialTheme { Shell(actions = actions) }
        }
    }

    /**
     * The text's size as drawn, in dp (sp at the normal text size), through the density it was laid out
     * with: on API 34 and later that density scales sp non-linearly, so the font scale alone would not say.
     */
    private fun drawnLabelSp(tag: String): Float {
        val input = layoutOf(tag).layoutInput
        return with(input.density) { input.style.fontSize.toDp().value }
    }

    private fun layoutOf(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.single()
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

    /**
     * SPEC:R255: the Hub sheet is the capture line, then the purpose map's groups, What's next › Reminders and Daily basics ›
     * Habits; Settings is behind ⚙ only. A choice opens it and closes the sheet.
     */
    @Test
    fun theHubOpensASheetWithTheCaptureLineAndThePurposeMapsGroups() {
        val opened = mutableListOf<HubScreen>()
        show(actions = ShellActions(open = { opened += it }))

        compose.onNodeWithTag("bar:HUB").performClick()
        compose.waitForIdle()
        listOf("hub:capture", "hub-group:What's next", "hub-group:Daily basics", "hub:REMINDERS", "hub:HABITS").forEach { compose.onNodeWithTag(it).assertExists() }
        compose.onNodeWithText("Settings").assertDoesNotExist()
        val next = compose.onNodeWithTag("hub-group:What's next").getBoundsInRoot()
        val daily = compose.onNodeWithTag("hub-group:Daily basics").getBoundsInRoot()
        val reminders = compose.onNodeWithTag("hub:REMINDERS").getBoundsInRoot()
        val habits = compose.onNodeWithTag("hub:HABITS").getBoundsInRoot()
        assert(reminders.top >= next.top && reminders.bottom <= next.bottom) { "Reminders is in What's next" }
        assert(habits.top >= daily.top && habits.bottom <= daily.bottom) { "Habits is in Daily basics" }
        compose.onNodeWithTag("bar:TODAY").assertIsSelected()

        compose.onNodeWithTag("hub:HABITS").performClick()
        compose.waitForIdle()

        assertEquals(listOf(HubScreen.HABITS), opened)
        compose.onNodeWithTag("hub-sheet").assertDoesNotExist()
    }

    /** A screen behind ⚙ has ← before its title, which goes back. */
    @Test
    fun aScreenBehindSettingsHasABackArrowThatGoesBack() {
        var backs = 0
        compose.setContent { MaterialTheme { Shell(title = "Labels", onBack = { backs++ }) } }

        compose.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
        compose.onNodeWithTag("header-title").assertTextEquals("Labels")
    }

    /** A Hub sheet's screen names the header while it is open, and a tab on the bar says it was chosen, which closes it. */
    @Test
    fun aHubScreenNamesTheHeaderAndATabOnTheBarClosesIt() {
        var title by mutableStateOf<String?>(HubScreen.HABITS.label)
        compose.setContent { MaterialTheme { Shell(title = title, onDestination = { title = null }) } }

        compose.onNodeWithTag("header-title").assertTextEquals("Habits")
        compose.onNodeWithTag("bar:TODAY").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("header-title").assertTextEquals("Today")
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

    /** At twice the text size the bar still holds the Hub's whole circle, every label, and each placeholder letter in its slot. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real fonts: without them every line is 36 px high at any text size
    fun atTwiceTheTextSizeNothingInTheBarIsCutOff() {
        show(fontScale = 2f)

        val bar = compose.onNodeWithTag("bar").getBoundsInRoot()
        // Unclipped: the plain bounds end where the bar cuts a node off, and would always lie inside it.
        fun inside(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot().let {
            assert(it.top >= bar.top && it.bottom <= bar.bottom) { "$tag at $it, the bar at $bar" }
            it.bottom - it.top
        }
        inside("hub-circle")
        for (d in barOnFreshInstall) inside("label:${d.name}")
        for (letter in listOf("T", "P")) assert(inside("sign:$letter") <= ShellSizes.slotHeight) { "$letter is higher than its slot" }
    }

    /** On the narrowest phone, a normal one at its largest display size, every label is whole and all five are one size, no smaller than at the normal text size. */
    @Test
    @Config(qualifiers = "w320dp-h700dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real fonts: the stand-in ones have no true width
    fun at320DpEveryBarLabelIsWholeAtAnyTextSize() {
        var scale by mutableStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) { MaterialTheme { Shell() } }
        }

        for (s in listOf(1f, 1.3f, 2f)) {
            scale = s
            compose.waitForIdle()
            assertEquals(320.dp, compose.onNodeWithTag("bar").getUnclippedBoundsInRoot().let { it.right - it.left })
            for (d in barOnFreshInstall) {
                val place = compose.onNodeWithTag("bar:${d.name}").getUnclippedBoundsInRoot()
                val drawn = layoutOf("label:${d.name}")
                assert(drawn.getLineEnd(0) == d.label.length) { "${d.label} is cut off at $s" }
                val wide = with(drawn.layoutInput.density) { (drawn.getLineRight(0) - drawn.getLineLeft(0)).toDp() }
                assert(wide <= place.right - place.left) { "${d.label} is $wide wide at $s, its place $place" }
            }
            val sizes = barOnFreshInstall.map { drawnLabelSp("label:${it.name}") }
            assertEquals(1, sizes.distinct().size, "at $s: $sizes")
            assert(sizes.first() >= 12f) { "at $s the labels are ${sizes.first()}" }
        }
    }

    /** Android takes a text size far below its own smallest, from adb or another app: the bar is drawn, its labels as small as asked. */
    @Test
    fun aTextSizeFarBelowNormalStillDrawsTheBar() {
        show(fontScale = 0.6f)
        assertEquals(7.2f, drawnLabelSp("label:CALENDAR"), 0.01f)
    }

    /** Bar labels grow with the text size up to 1.3 × 12 sp (owner, 2026-11-30). */
    @Test
    fun aBarLabelGrowsWithTheTextSizeUpTo15Point6Sp() {
        show(fontScale = 2f)
        assertEquals(15.6f, drawnLabelSp("label:CALENDAR"), 0.01f)
    }

    @Test
    fun aBarLabelIs12SpAtTheNormalTextSizeAndGrowsBelowTheCap() {
        // Below the cap a label is drawn as the system draws 12 sp at that scale; at and above 1.3, at 15.6.
        for (scale in listOf(1f, 1.1f, 1.3f, 2f)) {
            val d = Density(1f, scale)
            val system = with(d) { 12.sp.toDp().value }
            assertEquals(minOf(system, 15.6f), drawn(barLabelSize(d), d), 0.001f, "at $scale")
        }
        assertEquals(12f, drawn(barLabelSize(Density(1f, 1f)), Density(1f, 1f)), 0.001f)
    }

    /** Android 14 and later scale sp non-linearly: the cap holds there too, and a size below it is left as the system scales it. */
    @Test
    fun theCapsHoldWhereTheSystemScalesTextNonLinearly() {
        // At 2.0 the system draws 12 sp at 20 dp, not 24, and 22 sp at 30 dp, not 44.
        val large = NonLinear(2f) { sp -> if (sp <= 12f) sp * 5f / 3f else 20f + (sp - 12f) }
        assertEquals(15.6f, drawn(barLabelSize(large), large), 0.001f)
        assertEquals(28.6f, drawn(headerTitleSize(large), large), 0.001f)
        // At 1.15 it draws 12 sp at 13 dp, under the cap: left as it is.
        val mild = NonLinear(1.15f) { sp -> sp + 1f }
        assertEquals(13f, drawn(barLabelSize(mild), mild), 0.001f)
    }

    /** The header title grows with the text size up to 1.3 × 22 sp (owner, 2026-11-30, T2). */
    @Test
    fun theHeaderTitleGrowsWithTheTextSizeUpTo28Point6Sp() {
        show(fontScale = 2f)
        assertEquals(28.6f, drawnLabelSp("header-title"), 0.01f)
        assertEquals(22f, drawn(headerTitleSize(Density(1f, 1f)), Density(1f, 1f)), 0.001f)
        val mild = Density(1f, 1.1f)
        assertEquals(with(mild) { 22.sp.toDp().value }, drawn(headerTitleSize(mild), mild), 0.001f)
    }

    /** The size [size] is drawn at under [density], in dp. */
    private fun drawn(size: TextUnit, density: Density): Float = with(density) { size.toDp().value }

    /** A density whose sp scale by [toDp] rather than times [fontScale], as Android 14's do. */
    private class NonLinear(override val fontScale: Float, private val toDp: (Float) -> Float) : Density {
        override val density = 1f
        override fun TextUnit.toDp(): Dp = Dp(toDp(value))
        override fun Dp.toSp(): TextUnit {
            // The inverse, by bisection: the converters Android uses are monotonic.
            var lo = 0f
            var hi = 200f
            repeat(60) { val mid = (lo + hi) / 2; if (toDp(mid) < value) lo = mid else hi = mid }
            return ((lo + hi) / 2).sp
        }
    }
}
