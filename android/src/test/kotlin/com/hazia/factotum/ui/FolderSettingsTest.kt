package com.hazia.factotum.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.hazia.factotum.data.FolderUnavailable
import com.hazia.factotum.data.PassReport
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityOptionsCompat
import com.hazia.factotum.data.backup.BackupOutcome
import com.hazia.factotum.data.backup.PassphraseNotTheLast
import com.hazia.factotum.data.backup.RestoreNotSaved
import com.hazia.factotum.data.backup.RestoreOutcome
import androidx.compose.ui.test.performTextInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class FolderSettingsTest {

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private fun report(folder: String? = "content://tree/Sync", unavailable: FolderUnavailable? = null, renewed: Boolean = false, backup: BackupOutcome = BackupOutcome.NotDue) =
        PassReport("D1", folder, 3, renewed, unavailable, backup, null)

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

    /** SPEC:R235: with the passphrase lost, a slip is said and nothing is set; a new one is set only by its own button. */
    @Test
    fun aSlipInTheLostPassphraseIsSaidAndANewOneHasItsOwnButton_SPEC_R235() {
        val set = mutableListOf<String>()
        val actions = FolderActions({}, {}, { throw PassphraseNotTheLast() }, {}, setNewPassphrase = { set += it })
        compose.setContent { MaterialTheme { FolderSettings(FolderState(syncTree, syncTree, report(backup = BackupOutcome.PassphraseLost)), actions) } }

        compose.onNodeWithTag("passphrase-field").performScrollTo().performTextInput("corect horse")
        compose.onNodeWithText("Set passphrase").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("folder-message").performScrollTo().assertTextEquals("That passphrase doesn't open your last backup. Try again, or set a new one.")
        assertEquals(emptyList<String>(), set)

        compose.onNodeWithTag("passphrase-field").performScrollTo().performTextInput("new horse")
        compose.onNodeWithText("Set as a new passphrase").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf("new horse"), set)
    }

    /** SPEC:R235: no pass has said that the passphrase is lost, as none was due: a slip, or "Back up now", brings the button for a new one. */
    @Test
    fun aNewPassphraseCanBeSetBeforeAPassSaysTheOldOneIsLost_SPEC_R235() {
        val set = mutableListOf<String>()
        val actions = FolderActions({}, {}, { if (it != "old horse") throw PassphraseNotTheLast() }, {}, backUpNow = { BackupOutcome.PassphraseLost }, setNewPassphrase = { set += it })
        compose.setContent { MaterialTheme { FolderSettings(FolderState(syncTree, syncTree, report()), actions) } }
        fun type(text: String, button: String) {
            compose.onNodeWithTag("passphrase-field").performScrollTo().performTextInput(text)
            compose.onNodeWithText(button).performScrollTo().performClick()
            compose.waitForIdle()
        }

        compose.onNodeWithText("Set as a new passphrase").assertDoesNotExist()
        type("corect horse", "Set passphrase")
        compose.onNodeWithTag("new-passphrase-warning").assertExists()
        type("new horse", "Set as a new passphrase")
        assertEquals(listOf("new horse"), set)
        compose.onNodeWithTag("new-passphrase-warning").assertDoesNotExist()

        compose.onNodeWithTag("back-up-now").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Set as a new passphrase").assertExists()
        type("old horse", "Set passphrase")
        compose.onNodeWithText("Set as a new passphrase").assertDoesNotExist()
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

    private val backupTree = "content://com.android.externalstorage.documents/tree/primary%3ABackups%2FFactotum"
    private val backupName = "factotum-export-D1-20261214T101500000Z.fbak"
    private val picked = "content://com.android.externalstorage.documents/document/primary%3ABackups%2FFactotum%2F$backupName"

    /** A restore as the data layer would answer it: each call, and how many times the pass after a merge ran. */
    private class Restores(vararg outcomes: RestoreOutcome) {
        private val answers = ArrayDeque(outcomes.toList())
        val calls = mutableListOf<Pair<String, String?>>()
        var passes = 0
        val flow = RestoreFlow({ path, passphrase -> calls += path to passphrase; answers.removeFirst() }, { passes++ })
    }

    private val restored = RestoreOutcome.Restored(changed = 12, pictures = 2, leftOut = emptyMap(), picturesMissing = 0)

    /**
     * SPEC:R218, R219: a picked backup is restored with this device's passphrase first, asking nothing; once it merged,
     * the pass that sends the rows on and sets the alarms again runs, once. What that pass reads after a restore that took
     * back a purge is `AndroidDataLayerTest`'s (SPEC:R28).
     */
    @Test
    fun aRestoreTriesThisDevicesPassphraseFirstAndRunsThePassOnceItMerged() = runBlocking {
        val r = Restores(restored)
        r.flow.picked(backupTree, picked)

        assertEquals(listOf<Pair<String, String?>>(backupName to null), r.calls)
        assertNull(r.flow.asking)
        assertEquals(1, r.passes)
        assertEquals("Restored: 12 changes merged. 2 pictures brought back.", r.flow.message)
    }

    /** SPEC:R218: only when this device's passphrase does not open the file is one asked for, and the one typed restores it. */
    @Test
    fun aPassphraseIsAskedOnlyWhenThisDevicesDoesNotOpenTheBackup() = runBlocking {
        val r = Restores(RestoreOutcome.NeedsPassphrase, restored)
        r.flow.picked(backupTree, picked)

        assertEquals(backupName, r.flow.asking)
        assertEquals(RestoreWords.ASK, r.flow.message)
        assertEquals(0, r.passes)

        r.flow.withPassphrase(backupTree, "correct horse")
        assertEquals(listOf<Pair<String, String?>>(backupName to null, backupName to "correct horse"), r.calls)
        assertNull(r.flow.asking)
        assertEquals(1, r.passes)
    }

    /** SPEC:R218: a wrong passphrase is said, nothing is merged, and the prompt stays to try again. */
    @Test
    fun aWrongPassphraseIsSaidAndThePromptStaysToTryAgain() = runBlocking {
        val r = Restores(RestoreOutcome.NeedsPassphrase, RestoreOutcome.NeedsPassphrase, restored)
        r.flow.picked(backupTree, picked)
        r.flow.withPassphrase(backupTree, "wrong horse")

        assertEquals(backupName, r.flow.asking)
        assertEquals(RestoreWords.WRONG, r.flow.message)
        assertEquals(0, r.passes)

        r.flow.withPassphrase(backupTree, "correct horse")
        assertEquals(1, r.passes)
    }

    /** SPEC:R219: a file that is no backup is said, never asked a passphrase for, and runs no pass. */
    @Test
    fun anUnreadableFileIsSaidAndAsksNothing() = runBlocking {
        val r = Restores(RestoreOutcome.NotABackup)
        r.flow.picked(backupTree, picked)

        assertNull(r.flow.asking)
        assertEquals(RestoreWords.NOT_A_BACKUP, r.flow.message)
        assertEquals(0, r.passes)
    }

    /** A folder that cannot be read is said by its name, never its link; nothing is asked. */
    @Test
    fun anUnreachableBackupFolderIsSaidByName() = runBlocking {
        val flow = RestoreFlow({ _, _ -> throw java.io.FileNotFoundException("gone: $backupTree") }, {})
        flow.picked(backupTree, picked)

        assertEquals("The backup folder Factotum could not be read. The restore stopped.", flow.message)
        assertNull(flow.asking)
    }

    /** SPEC:R60: a restore that stops at a picture has merged its rows, so the pass that sets their alarms still runs. */
    @Test
    fun aRestoreThatStopsPartWayStillRunsThePass() = runBlocking {
        var passes = 0
        val flow = RestoreFlow({ _, _ -> throw java.io.IOException("a picture could not be read") }, { passes++ })
        flow.picked(backupTree, picked)

        assertEquals(1, passes)
        assertFalse(flow.running)
    }

    /**
     * SPEC:R219: a screen made again while the file picker was open, as by a rotation, gets the picked file before it has
     * read its folders: the file is read against the folder saved, not the empty one shown.
     */
    @Test
    fun aFilePickedBeforeTheScreenReadItsFoldersIsRestored() {
        var asked = -1
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                asked = requestCode
            }
        }
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = registry
        }
        val calls = mutableListOf<Pair<String, String?>>()
        val actions = FolderActions({}, {}, {}, {}, folders = { "" to backupTree })
        val flow = RestoreFlow({ path, passphrase -> calls += path to passphrase; restored }, {})
        var state by mutableStateOf(FolderState("", backupTree, null))
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) { MaterialTheme { FolderSettings(state, actions, restoring = flow) } }
        }
        compose.onNodeWithTag("restore").performScrollTo().performClick()
        compose.runOnIdle { state = FolderState("", "", null) }
        compose.runOnIdle { registry.dispatchResult(asked, Activity.RESULT_OK, Intent().setData(Uri.parse(picked))) }
        compose.waitForIdle()

        assertEquals(listOf<Pair<String, String?>>(backupName to null), calls)
    }

    /** A device that could not keep what the backup holds, its storage full, is said as such: the folder is not at fault. */
    @Test
    fun aDeviceThatCannotKeepTheBackupIsNotSaidAsTheFolder() = runBlocking {
        val flow = RestoreFlow({ _, _ -> throw RestoreNotSaved(java.io.IOException("No space left on device")) }, {})
        flow.picked(backupTree, picked)

        assertEquals(RestoreWords.NOT_SAVED, flow.message)
        assertNull(flow.asking)
    }

    /** The app holds the flow past the screen, so leaving Settings drops what is over, and keeps what a restore under way will say. */
    @Test
    fun leavingSettingsDropsWhatIsOverAndKeepsARestoreUnderWay() = runBlocking {
        val done = Restores(RestoreOutcome.NeedsPassphrase)
        done.flow.picked(backupTree, picked)
        done.flow.left()
        assertNull(done.flow.asking)
        assertNull(done.flow.message)

        lateinit var running: RestoreFlow
        val said = mutableListOf<String?>()
        running = RestoreFlow({ _, _ -> running.left(); said += running.message; restored }, {})
        running.picked(backupTree, picked)
        assertEquals(listOf<String?>(RestoreWords.RESTORING), said)
        assertEquals("Restored: 12 changes merged. 2 pictures brought back.", running.message)
    }

    /** Backing out of the picker or the prompt restores nothing and says nothing. */
    @Test
    fun aCancelledPickOrPromptRestoresNothing() = runBlocking {
        val r = Restores(RestoreOutcome.NeedsPassphrase)
        r.flow.picked(backupTree, null)
        assertEquals(emptyList(), r.calls)
        assertNull(r.flow.message)

        r.flow.picked(backupTree, picked)
        r.flow.cancel()
        r.flow.withPassphrase(backupTree, "typed after the prompt closed")

        assertEquals(listOf<Pair<String, String?>>(backupName to null), r.calls)
        assertNull(r.flow.asking)
        assertNull(r.flow.message)
        assertEquals(0, r.passes)
    }

    /** SPEC:R219: `Backups.restore` reads only the backup folder, so a file picked outside it is refused unread. */
    @Test
    fun aFilePickedOutsideTheBackupFolderIsRefusedUnread() = runBlocking {
        assertEquals(backupName, backupPath(backupTree, picked))
        assertEquals("old/$backupName", backupPath(backupTree, picked.replace("%2F$backupName", "%2Fold%2F$backupName")))
        assertEquals(backupName, backupPath("content://com.android.externalstorage.documents/tree/primary%3A", "content://com.android.externalstorage.documents/document/primary%3A$backupName"))
        // A sibling folder whose name starts as the backup folder's, the folder itself, and another provider's file.
        assertNull(backupPath(backupTree, picked.replace("%2FFactotum%2F", "%2FFactotum2%2F")))
        assertNull(backupPath(backupTree, "content://com.android.externalstorage.documents/document/primary%3ABackups%2FFactotum"))
        assertNull(backupPath(backupTree, picked.replace("com.android.externalstorage.documents", "com.android.providers.downloads.documents")))

        val r = Restores()
        r.flow.picked(backupTree, "content://com.android.providers.downloads.documents/document/msf%3A42")
        assertEquals(emptyList(), r.calls)
        assertEquals("Choose a backup in the backup folder, Factotum.", r.flow.message)
    }

    /**
     * SPEC:R219: a provider whose ids are not paths (a cloud drive's `f9d1`): the picked file is found in the backup
     * folder by its id and restored by the path found; one the folder does not hold is refused, and another provider's
     * file is never looked for. A provider that names documents by path is read from the id, with no walk.
     */
    @Test
    fun aFileFromAProviderWhoseIdsAreNotPathsIsFoundInTheFolder() = runBlocking {
        val cloudTree = "content://com.example.cloud.documents/tree/root-7"
        val looked = mutableListOf<String>()
        val calls = mutableListOf<Pair<String, String?>>()
        val flow = RestoreFlow(
            { path, passphrase -> calls += path to passphrase; restored },
            {},
            { tree, document -> looked += document; "old/$backupName".takeIf { tree == cloudTree && document.endsWith("/f9d1") } },
        )

        flow.picked(cloudTree, "content://com.example.cloud.documents/document/f9d1")
        assertEquals(listOf<Pair<String, String?>>("old/$backupName" to null), calls)

        flow.picked(cloudTree, "content://com.example.cloud.documents/document/a0b2")
        assertEquals("Choose a backup in the backup folder, root-7.", flow.message)

        flow.picked(cloudTree, "content://com.android.providers.downloads.documents/document/f9d1")
        flow.picked(backupTree, picked)
        assertEquals(listOf("content://com.example.cloud.documents/document/f9d1", "content://com.example.cloud.documents/document/a0b2"), looked)
        assertEquals(listOf<Pair<String, String?>>("old/$backupName" to null, backupName to null), calls)
    }

    /**
     * A second tap while a restore runs, before the buttons grey out, starts nothing: one restore, one pass, and its
     * message is the first restore's, not an "already held everything" from a second. The time limit makes a restore that
     * never starts, or a second one that does, a failure instead of an endless wait.
     */
    @Test
    fun aSecondTapWhileARestoreRunsStartsNothing() = runBlocking {
        withTimeout(10_000) {
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val calls = java.util.Collections.synchronizedList(mutableListOf<Pair<String, String?>>())
            val passes = java.util.concurrent.atomic.AtomicInteger()
            val flow = RestoreFlow({ path, passphrase -> calls += path to passphrase; started.complete(Unit); release.await(); restored }, { passes.incrementAndGet() })
            val first = launch(Dispatchers.Default) { flow.picked(backupTree, picked) }
            started.await()
            assertTrue(flow.running)

            flow.picked(backupTree, picked)
            flow.withPassphrase(backupTree, "typed twice")
            release.complete(Unit)
            first.join()

            assertEquals(listOf<Pair<String, String?>>(backupName to null), calls.toList())
            assertEquals(1, passes.get())
            assertEquals("Restored: 12 changes merged. 2 pictures brought back.", flow.message)
            assertFalse(flow.running)
        }
    }

    /** A backup folder the walk cannot read is said by its name, and nothing is restored. */
    @Test
    fun aFolderTheLookupCannotReadIsSaidByName() = runBlocking {
        val flow = RestoreFlow({ _, _ -> error("not restored") }, {}, { _, _ -> throw java.io.FileNotFoundException("gone") })
        flow.picked("content://com.example.cloud.documents/tree/root-7", "content://com.example.cloud.documents/document/f9d1")
        assertEquals("The backup folder root-7 could not be read. The restore stopped.", flow.message)
        assertNull(flow.asking)
    }

    /** SPEC:R219: what a merge brought, the rows of tables this version lacks, which it says it left out, and pictures not found. */
    @Test
    fun aRestoreSaysWhatItMergedLeftOutAndCouldNotFind() {
        assertEquals("Restored. This device already held everything in it.", restoredMessage(RestoreOutcome.Restored(0, 0, emptyMap(), 0)))
        assertEquals(
            "Restored: 1 change merged. 1 picture brought back. 3 rows left out: this version of Factotum can't hold them. 2 pictures the backup names weren't in its folder.",
            restoredMessage(RestoreOutcome.Restored(1, 1, mapOf("tracker" to 2, "canvas" to 1), 2)),
        )
    }

    /** The row is last, never greyed out, and with no backup folder says what is missing (owner, 2026-11-30). */
    @Test
    fun restoreIsNeverGreyedOutAndSaysWhatIsMissing() {
        var asked = false
        val flow = RestoreFlow({ _, _ -> asked = true; restored }, {})
        compose.setContent { MaterialTheme { FolderSettings(FolderState("", "", null), FolderActions({}, {}, {}, {}), restoring = flow) } }

        compose.onNodeWithTag("restore").performScrollTo().assertIsEnabled().performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("restore-message").performScrollTo().assertTextEquals(RestoreWords.NO_FOLDER)
        assertFalse(asked)
    }

    /** SPEC:R218: the prompt restores with what is typed, and its Cancel closes it with nothing restored. */
    @Test
    fun thePromptRestoresWithWhatIsTypedAndCancelClosesIt() {
        val r = Restores(RestoreOutcome.NeedsPassphrase, RestoreOutcome.NeedsPassphrase, restored)
        runBlocking { r.flow.picked(backupTree, picked) }
        compose.setContent { MaterialTheme { FolderSettings(FolderState("", backupTree, null), FolderActions({}, {}, {}, {}), restoring = r.flow) } }

        compose.onNodeWithTag("restore-asks").assertTextEquals(RestoreWords.ASK)
        compose.onNodeWithTag("restore-passphrase").performTextInput("wrong horse")
        compose.onNodeWithTag("restore-confirm").performClick()
        compose.waitUntil(5_000) { r.calls.size == 2 && !r.flow.running }
        compose.onNodeWithTag("restore-asks").assertTextEquals(RestoreWords.WRONG)

        compose.onNodeWithTag("restore-cancel").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("restore-passphrase").assertDoesNotExist()
        assertEquals(0, r.passes)
        assertEquals(listOf<Pair<String, String?>>(backupName to null, backupName to "wrong horse"), r.calls)
    }

    @Test
    fun aGrantAndroidWillNotKeepIsSaidAndNothingSaved() = runBlocking {
        var saved = false
        val said = chooseFolder("new", Grants(refuse = true), { "old" to "" }) { saved = true }
        assertEquals("Android did not let Factotum keep that folder. Choose it again.", said)
        assertFalse(saved)
    }
}
