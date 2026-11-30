package com.hazia.factotum.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.hazia.factotum.data.FolderUnavailable
import com.hazia.factotum.data.PassReport
import com.hazia.factotum.data.backup.BackupOutcome
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FolderSettingsTest {

    @get:Rule val compose = createComposeRule()

    private fun report(folder: String? = "content://tree/Sync", unavailable: FolderUnavailable? = null, renewed: Boolean = false) =
        PassReport("D1", folder, 3, renewed, unavailable, BackupOutcome.NotDue, null)

    @Test
    fun thePassIsSaidInPlainWords() {
        assertEquals("No sync folder chosen. Backup: NotDue", describe(report(folder = null)))
        assertEquals("Synced: 3 rows changed. This device took a new id. Backup: NotDue", describe(report(renewed = true)))
        assertEquals(
            "The sync folder could not be reached: revoked Backup: NotDue",
            describe(report(unavailable = FolderUnavailable("content://tree/Sync", "revoked"))),
        )
    }

    @Test
    fun theFoldersChosenAndTheLastPassAreShown() {
        val actions = FolderActions({}, {}, {}, {})
        compose.setContent { MaterialTheme { FolderSettings(FolderState("content://tree/Sync", "", report()), actions) } }

        compose.onNodeWithTag("sync-folder").assertTextEquals("content://tree/Sync")
        compose.onNodeWithTag("backup-folder").assertTextEquals("none")
        compose.onNodeWithTag("last-pass").assertTextEquals("Synced: 3 rows changed. Backup: NotDue")
    }
}
