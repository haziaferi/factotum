package com.hazia.factotum.ui

import android.app.Application
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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

/** What Android hands a screen reader for a field named by [FieldName], beside one with Material's own label. */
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

    @Test
    fun aNamedFieldGivesItsNameAndItsTextAsAMaterialLabelDoes() {
        shadowOf(RuntimeEnvironment.getApplication().getSystemService(AccessibilityManager::class.java)).run {
            setEnabled(true)
            setTouchExplorationEnabled(true)
        }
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
