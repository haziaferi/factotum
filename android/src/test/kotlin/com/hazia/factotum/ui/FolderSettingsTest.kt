package com.hazia.factotum.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.hazia.factotum.data.FolderUnavailable
import com.hazia.factotum.data.PassReport
import com.hazia.factotum.data.backup.BackupOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class FolderSettingsTest {

    @get:Rule val compose = createComposeRule()

    private fun report(folder: String? = "content://tree/Sync", unavailable: FolderUnavailable? = null, renewed: Boolean = false) =
        PassReport("D1", folder, 3, renewed, unavailable, BackupOutcome.NotDue, null)

    @Test
    fun thePassIsSaidInPlainWords() {
        assertEquals("No sync folder chosen. Backup: NotDue", describe(report(folder = null)))
        assertEquals("Synced: 3 rows changed. This device took a new id. Backup: NotDue", describe(report(renewed = true)))
        // By name, never the raw link (owner, 2026-11-30).
        assertEquals(
            "The sync folder Factotum could not be reached. Backup: NotDue",
            describe(report(unavailable = FolderUnavailable(syncTree, "the sync folder cannot be listed: $syncTree"))),
        )
    }

    private val syncTree = "content://com.android.externalstorage.documents/tree/primary%3ASync%2FFactotum"

    /** Settings (owner, 2026-11-30): a folder shows by its name, never as the raw path; one not chosen reads "Not set". */
    @Test
    fun aFolderShowsByItsNameAndOneNotChosenReadsNotSet() {
        assertEquals("Factotum", folderName(syncTree))
        assertEquals("Backups", folderName("content://com.android.externalstorage.documents/tree/1A2B-3C4D%3ABackups"))
        assertEquals("Internal storage", folderName("content://com.android.externalstorage.documents/tree/primary%3A"))
        assertEquals("Not set", folderName(""))
    }

    @Test
    fun theFoldersChosenThePassphraseAndTheLastPassAreShown() {
        val actions = FolderActions({}, {}, {}, {})
        compose.setContent { MaterialTheme { FolderSettings(FolderState(syncTree, "", report()), actions) } }

        compose.onNodeWithTag("sync-folder").assertTextEquals("Factotum")
        compose.onNodeWithTag("backup-folder").assertTextEquals("Not set")
        compose.onNodeWithTag("passphrase").assertTextEquals("Not set")
        compose.onNodeWithTag("last-pass").assertTextEquals("Synced: 3 rows changed. Backup: NotDue")
    }

    /** "Back up now" stays enabled and says what is missing (owner, 2026-11-30). */
    @Test
    fun backUpNowIsNeverGreyedOutAndSaysWhatIsMissing() {
        val actions = FolderActions({}, {}, {}, {}, backUpNow = { BackupOutcome.NoFolder })
        compose.setContent { MaterialTheme { FolderSettings(FolderState("", "", null), actions) } }

        compose.onNodeWithTag("back-up-now").performScrollTo().assertIsEnabled().performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("folder-message").performScrollTo().assertTextEquals("Choose a backup folder first")
        assertEquals("Set a backup passphrase first", backUpMessage(BackupOutcome.NoPassphrase))
    }

    /** The grants a choice keeps and gives back, as Android's resolver would. */
    private class Grants(private val refuse: Boolean = false) : FolderGrants {
        val kept = mutableListOf<String>()
        val givenBack = mutableListOf<String>()
        override fun keep(tree: String) = !refuse.also { if (!it) kept += tree }
        override fun giveBack(tree: String) {
            givenBack += tree
        }
    }

    /** SPEC:R45: a saved choice gives back the grant of the folder it replaces, unless the other setting uses it. */
    @Test
    fun aSavedChoiceGivesBackTheReplacedFoldersGrant() = runBlocking {
        val grants = Grants()
        assertNull(chooseFolder("new", grants, { "old" to "backup" }) {})
        assertEquals(listOf("new"), grants.kept)
        assertEquals(listOf("old"), grants.givenBack)

        val shared = Grants()
        chooseFolder("new", shared, { "same" to "same" }) {}
        assertEquals(emptyList(), shared.givenBack, "the other setting still uses the replaced folder")
    }

    /**
     * SPEC:R215: a refused folder has its grant given back, unless a setting uses it. The two folders are
     * read as saved, not as the screen showed them: choosing the sync folder as the backup folder before
     * the screen had read them must not give back the sync folder's grant.
     */
    @Test
    fun aRefusedChoiceGivesBackOnlyAGrantNoSettingUses() = runBlocking {
        val grants = Grants()
        assertEquals("inside the sync folder", chooseFolder("elsewhere", grants, { "" to "sync" }) { error("inside the sync folder") })
        assertEquals(listOf("elsewhere"), grants.givenBack)

        val syncAsBackup = Grants()
        chooseFolder("sync", syncAsBackup, { "" to "sync" }) { error("inside the sync folder") }
        assertEquals(emptyList(), syncAsBackup.givenBack, "the sync folder's grant was given back")
    }

    /** A choice the screen's leaving cancels gives back nothing, as whether it was saved is not known. */
    @Test
    fun aCancelledChoiceGivesBackNothing() = runBlocking {
        val grants = Grants()
        assertFailsWith<CancellationException> { chooseFolder("new", grants, { "old" to "" }) { throw CancellationException("left") } }
        assertEquals(emptyList(), grants.givenBack)
    }

    @Test
    fun aGrantAndroidWillNotKeepIsSaidAndNothingSaved() = runBlocking {
        var saved = false
        val said = chooseFolder("new", Grants(refuse = true), { "old" to "" }) { saved = true }
        assertEquals("Android did not let Factotum keep that folder. Choose it again.", said)
        assertFalse(saved)
    }
}
