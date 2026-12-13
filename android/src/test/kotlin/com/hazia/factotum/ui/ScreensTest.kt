package com.hazia.factotum.ui

import androidx.compose.runtime.saveable.SaverScope
import kotlin.test.Test
import kotlin.test.assertEquals

/** SPEC:R255: the screens over the destination survive being saved, a label's page by its label. */
class ScreensTest {

    @Test
    fun theStackIsSavedAndRestoredInOrder() {
        val stack = listOf(Over.Hub(HubScreen.HABITS), Over.Settings, Over.Labels, Over.Label("01J9ZX"), Over.Trash, Over.About)
        val saved = with(Over.StackSaver) { SaverScope { true }.save(stack) }!!
        assertEquals(stack, Over.StackSaver.restore(saved))
        assertEquals(emptyList(), Over.StackSaver.restore(with(Over.StackSaver) { SaverScope { true }.save(emptyList()) }!!))
    }

    @Test
    fun eachHubCardOpensItsScreenOverTheBar_SPEC_R257() {
        assertEquals(listOf(Over.Hub(HubScreen.REMINDERS)), Over.fromHub(HubScreen.REMINDERS))
        assertEquals(listOf(Over.Hub(HubScreen.HABITS)), Over.fromHub(HubScreen.HABITS))
    }

    @Test
    fun onlyTheScreensBehindSettingsHaveBack() {
        assertEquals(false, Over.Hub(HubScreen.HABITS).hasBack)
        assertEquals(true, Over.Settings.hasBack)
        assertEquals(true, Over.Label("x").hasBack)
    }
}
