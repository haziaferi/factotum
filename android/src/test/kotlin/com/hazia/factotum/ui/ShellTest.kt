package com.hazia.factotum.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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

    /** SPEC:R191: on a fresh install the bar reads Today · Calendar · Hub · Pages · Check-in. */
    @Test
    fun theBarOnAFreshInstallReadsTodayCalendarHubPagesCheckIn() {
        assertEquals(listOf("Today", "Calendar", "Hub", "Pages", "Check-in"), barOnFreshInstall.map { it.label })
    }

    @Test
    fun theAppOpensOnTodayAndTheBarSwitchesDestination() {
        compose.setContent { MaterialTheme { Shell() } }

        compose.onNodeWithTag("bar:TODAY").assertIsSelected()
        compose.onNodeWithTag("screen:TODAY").assertExists()

        compose.onNodeWithTag("bar:PAGES").performClick()
        compose.onNodeWithTag("bar:PAGES").assertIsSelected()
        compose.onNodeWithTag("screen:PAGES").assertExists()
        compose.onNodeWithTag("screen:TODAY").assertDoesNotExist()
    }
}
