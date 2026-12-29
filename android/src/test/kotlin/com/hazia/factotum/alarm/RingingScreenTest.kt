package com.hazia.factotum.alarm

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The ringing screen (SPEC:R60): what answers the alarm is always in reach, however small the window, and only a slide dismisses it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w412dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RingingScreenTest {

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private var dismissed = 0

    private fun show(font: Float = 1f, direction: LayoutDirection = LayoutDirection.Ltr, title: String = "Take the pills with a full glass of water, after breakfast", picture: Boolean = true) {
        val ring = Ring("a", "item", LocalDateTime.parse("2026-12-01T07:00"), title, AlertKind.ALARM)
        val image = if (picture) Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).asImageBitmap() else null
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, font), LocalLayoutDirection provides direction) {
                MaterialTheme { Ringing(ring, {}, { dismissed++ }, image) }
            }
        }
    }

    /** Snooze and the slide are whole and on the screen, and the title and the picture can be scrolled to. */
    private fun bothControlsAreInReach() {
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        for (tag in listOf("snooze", "slide-to-dismiss")) {
            compose.onNodeWithTag(tag).assertIsDisplayed().assertHeightIsAtLeast(40.dp)
            val at = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            assertTrue(at.top >= screen.top && at.bottom <= screen.bottom && at.left >= screen.left && at.right <= screen.right, "$tag at $at, the screen $screen")
        }
        compose.onNodeWithText("Slide to dismiss").assertIsDisplayed()
        compose.onNodeWithTag("ringing-title").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("ringing-picture").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theControlsStayOnTheScreenUpright_SPEC_R60() {
        show()
        bothControlsAreInReach()
    }

    @Test
    fun theControlsStayOnTheScreenUprightAtTwiceTheTextSize_SPEC_R60() {
        show(font = 2f)
        bothControlsAreInReach()
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun theControlsStayOnTheScreenOnItsSide_SPEC_R60() {
        show()
        bothControlsAreInReach()
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun theControlsStayOnTheScreenOnItsSideAtTwiceTheTextSize_SPEC_R60() {
        show(font = 2f)
        bothControlsAreInReach()
    }

    /**
     * A screen reader moves the slider by a twentieth and lets go each time, which no slide to the end is made of: it
     * dismisses by an action of its own.
     */
    @Test
    fun aScreenReaderDismissesByItsAction_SPEC_R60() {
        show()
        val slider = compose.onNodeWithTag("slide-to-dismiss")
        repeat(20) {
            val at = assertNotNull(slider.fetchSemanticsNode().config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)).current
            slider.performSemanticsAction(SemanticsActions.SetProgress) { it(at + 0.05f) }
            compose.waitForIdle()
        }
        assertEquals(0, dismissed, "small steps now dismiss: is the action still needed?")

        val action = slider.fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == "Dismiss" }
        compose.runOnIdle { action.action() }
        assertEquals(1, dismissed)
    }

    /** Owner, 2026-11-30: no one-tap dismiss in any form. A slider goes to where it is touched, so a tap at its end must not count. */
    @Test
    fun aTapAtTheEndOfTheSlideDoesNotDismissAndASlideDoes_SPEC_R60() {
        show()
        val slider = compose.onNodeWithTag("slide-to-dismiss")
        slider.performTouchInput { down(Offset(width * 0.98f, centerY)); up() }
        slider.performTouchInput { down(Offset(width * 0.85f, centerY)); moveTo(Offset(width * 0.9f, centerY)); moveTo(Offset(width * 1f, centerY)); up() }
        compose.waitForIdle()
        assertEquals(0, dismissed, "a touch near the end dismissed")

        slider.performTouchInput { down(Offset(width * 0.03f, centerY)); for (i in 1..10) moveTo(Offset(width * i / 10f, centerY)); up() }
        compose.waitForIdle()
        assertEquals(1, dismissed, "a slide from its start to its end did not dismiss")
    }

    @Test
    fun theSlideStartsAtTheRightWhereTextRunsRightToLeft_SPEC_R60() {
        show(direction = LayoutDirection.Rtl)
        val slider = compose.onNodeWithTag("slide-to-dismiss")
        slider.performTouchInput { down(Offset(width * 0.02f, centerY)); up() }
        compose.waitForIdle()
        assertEquals(0, dismissed, "a tap at the end dismissed")

        slider.performTouchInput { down(Offset(width * 0.97f, centerY)); for (i in 9 downTo 0) moveTo(Offset(width * i / 10f, centerY)); up() }
        compose.waitForIdle()
        assertEquals(1, dismissed)
    }
}
