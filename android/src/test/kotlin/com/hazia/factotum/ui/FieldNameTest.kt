package com.hazia.factotum.ui

import android.app.Application
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/** What Android hands a screen reader for a field named by [FieldName], beside one with Material's own label, and for a [NamedSlider]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class FieldNameTest {
    @get:Rule val compose = createComposeRule()

    /** The field's own text and description, and the texts under it, in [tag]'s node. */
    private fun handed(view: View, tag: String): Triple<String?, String?, List<String>> {
        val provider = view.accessibilityNodeProvider
        val info = provider.createAccessibilityNodeInfo(compose.onNodeWithTag(tag).fetchSemanticsNode().id)!!
        val under = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().children.mapNotNull { provider.createAccessibilityNodeInfo(it.id) }
        return Triple(info.text?.toString(), info.contentDescription?.toString(), under.filter(AccessibilityNodeInfo::isVisibleToUser).mapNotNull { it.text?.toString() })
    }

    private fun screenReaderOn() = shadowOf(RuntimeEnvironment.getApplication().getSystemService(AccessibilityManager::class.java)).run {
        setEnabled(true)
        setTouchExplorationEnabled(true)
    }

    /** Its name, its value and its moves are all on the slider's own node; on a phone, a name on a node below it was not said (2026-12-30). */
    @Test
    fun aNamedSliderHandsOverItsNameAndValueOnItsOwnNodeAndMovesFromThere() {
        screenReaderOn()
        lateinit var view: View
        var value by mutableFloatStateOf(60.27f)
        compose.setContent {
            view = LocalView.current
            MaterialTheme { NamedSlider("Hue", value, 0f..359f, "hue") { value = it } }
        }
        compose.waitForIdle()

        val id = compose.onNodeWithTag("hue").fetchSemanticsNode().id
        val info = view.accessibilityNodeProvider.createAccessibilityNodeInfo(id)!!
        assertEquals(listOf("android.widget.SeekBar", "Hue", "60"), listOf(info.className, info.contentDescription, info.stateDescription).map { it?.toString() })
        assertEquals(0, info.childCount)
        view.accessibilityNodeProvider.performAction(id, AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null)
        compose.waitForIdle()
        assert(value > 60.27f) { "the slider did not move from $value" }

        fun focus() = view.accessibilityNodeProvider.createAccessibilityNodeInfo(id)!!.let { it.isFocusable to it.isFocused }
        assertEquals(true to false, focus())
        view.accessibilityNodeProvider.performAction(id, AccessibilityNodeInfo.ACTION_FOCUS, null)
        compose.waitForIdle()
        assertEquals(true to true, focus())
    }

    @Test
    fun aNamedFieldGivesItsNameAndItsTextAsAMaterialLabelDoes() {
        screenReaderOn()
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            Column {
                OutlinedTextField("Call the bank", {}, label = { Text("Title") }, modifier = Modifier.testTag("material"))
                BasicTextField("Call the bank", {}, Modifier.testTag("ours"), decorationBox = { inner -> Box { inner(); FieldName("Title") } })
            }
        }
        compose.waitForIdle()

        assertEquals(Triple("Call the bank", null, listOf("Title")), handed(view, "material"))
        assertEquals(Triple("Call the bank", null, listOf("Title")), handed(view, "ours"))
    }
}
