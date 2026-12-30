package com.hazia.factotum.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.hazia.factotum.data.PassReport
import com.hazia.factotum.data.backup.BackupOutcome
import com.hazia.factotum.data.backup.PassphraseNotTheLast
import com.hazia.factotum.data.backup.RestoreNotSaved
import com.hazia.factotum.data.backup.RestoreOutcome
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the folder settings do; the app gives the data layer's calls, a test gives its own. */
class FolderActions(
    val chooseSync: suspend (tree: String) -> Unit,
    val chooseBackup: suspend (tree: String) -> Unit,
    val setPassphrase: suspend (String) -> Unit,
    val syncNow: () -> Unit,
    /** A manual export now (SPEC:R216). */
    val backUpNow: suspend () -> BackupOutcome = { BackupOutcome.NoFolder },
    /** The sync folder and the backup folder as saved now, which the screen's state may not show yet. */
    val folders: suspend () -> Pair<String, String> = { "" to "" },
    /** Where a folder choice runs: one the screen's leaving does not cancel, so a saved choice gives back the old grant. */
    val background: CoroutineScope? = null,
    /** Sets a new passphrase in place of a lost one, on purpose (SPEC:R235). */
    val setNewPassphrase: suspend (String) -> Unit = {},
)

/** The folder grants Android keeps for the app across restarts, 512 at most. */
interface FolderGrants {
    /** Keeps the grant the picker gave on [tree]; false when Android will not. */
    fun keep(tree: String): Boolean
    fun giveBack(tree: String)
}

/**
 * SPEC:R45, R215: saves [tree], a folder the picker just granted, with [save], and gives back the grant
 * of the folder it replaces, unless the other folder setting uses it too. Both are read by [folders]
 * as saved now. A refused folder has its grant given back unless a folder setting uses it. A cancelled
 * save gives back nothing: whether it was saved is unknown, and a grant kept costs one of 512, where one
 * given back too soon loses the folder. Returns what to say, or null.
 */
suspend fun chooseFolder(tree: String, grants: FolderGrants, folders: suspend () -> Pair<String, String>, save: suspend (String) -> Unit): String? {
    if (!grants.keep(tree)) return "Android did not let Factotum keep that folder. Choose it again."
    val (previous, other) = try {
        folders()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        return e.message
    }
    val refused = try {
        save(tree)
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e
    }
    // The folder no setting holds any more: the replaced one, or the refused one.
    val (gone, kept) = if (refused == null) previous to setOf(tree, other) else tree to setOf(previous, other)
    if (gone.isNotEmpty() && gone !in kept) grants.giveBack(gone)
    return refused?.message
}

/** What the folder settings show. */
data class FolderState(val syncFolder: String, val backupFolder: String, val lastPass: PassReport?, val passphraseSet: Boolean = false)

/** What a value not yet chosen reads (owner, 2026-11-30, Settings). */
const val NOT_SET = "Not set"

/**
 * A folder as the person knows it, by its name, never as the raw tree URI (owner, 2026-11-30): the last
 * name of a SAF tree's document id (`primary:Sync/Factotum` reads `Factotum`), or "Not set".
 */
fun folderName(tree: String): String {
    if (tree.isEmpty()) return NOT_SET
    val doc = tree.substringAfter("/tree/", "").substringBefore('/')
    if (doc.isEmpty()) return tree.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
    // The charset-name overload: the Charset one is API 33, past minSdk 30 (tools/apicheck.py).
    val id = URLDecoder.decode(doc, "UTF-8")
    val path = id.substringAfter(':')
    // The volume's root reads as the volume ("primary" is the phone's own storage).
    return path.trimEnd('/').substringAfterLast('/').ifEmpty { if (id.startsWith("primary:")) "Internal storage" else id.substringBefore(':') }
}

/** What "Back up now" says (owner, 2026-11-30): what it made, or what is missing first; the button is never greyed out. */
fun backUpMessage(outcome: BackupOutcome): String = when (outcome) {
    is BackupOutcome.Made -> "Backed up."
    BackupOutcome.NoFolder -> "Choose a backup folder first"
    BackupOutcome.NoPassphrase -> "Set a backup passphrase first"
    BackupOutcome.PassphraseLost -> LOST_PASSPHRASE
    BackupOutcome.NotDue, BackupOutcome.Unchanged -> "Backed up."
}

/**
 * "Restore from a backup" (owner, 2026-11-30, Settings): the row's words, and what a restore says. The row's two
 * lines are the approved mockup's; the rest are provisional (R07).
 */
object RestoreWords {
    const val ROW = "Restore from a backup"
    const val ROW_HINT = "Merges a backup into what this device holds"
    const val NO_FOLDER = "Choose a backup folder first"
    const val RESTORING = "Restoring…"
    const val ASK = "This backup was made with another passphrase. Enter it to restore."
    const val WRONG = "That passphrase doesn't open this backup."
    const val NOT_A_BACKUP = "That file isn't a backup Factotum can read. Nothing was restored."
    const val PASSPHRASE = "Backup passphrase"
    const val RESTORE = "Restore"
    const val CANCEL = "Cancel"

    const val NOT_SAVED = "This device couldn't save everything in the backup. Check its free storage, then restore it again."

    fun outside(folder: String) = "Choose a backup in the backup folder, $folder."
    fun unreachable(folder: String) = "The backup folder $folder could not be read. The restore stopped."
}

/** What a restore that merged says (SPEC:R219): what it brought, what it left out, and what it could not find. */
fun restoredMessage(r: RestoreOutcome.Restored): String = buildList {
    add(if (r.changed == 0) "Restored. This device already held everything in it." else "Restored: ${count(r.changed, "change")} merged.")
    if (r.pictures > 0) add("${count(r.pictures, "picture")} brought back.")
    // SPEC:R219: rows of a table this version lacks are left out, and the app says so.
    r.leftOut.values.sum().takeIf { it > 0 }?.let { add("${count(it, "row")} left out: this version of Factotum can't hold them.") }
    if (r.picturesMissing > 0) add("${count(r.picturesMissing, "picture")} the backup names weren't in its folder.")
}.joinToString(" ")

private fun count(n: Int, one: String) = if (n == 1) "1 $one" else "$n ${one}s"

/**
 * SPEC:R219: the path, inside [tree] (the backup folder, a SAF tree URI), of [document], the file the system picker
 * gave, or null when the file lies outside the folder: `Backups.restore` reads only the backup folder. Both are read
 * as Android's document providers name them: the same authority, and a document id under the tree's.
 */
fun backupPath(tree: String, document: String): String? {
    fun id(uri: String, part: String) = uri.substringAfter(part, "").substringBefore('/').let { URLDecoder.decode(it, "UTF-8") }
    if (!sameProvider(tree, document)) return null
    val folder = id(tree, "/tree/")
    val file = id(document, "/document/")
    if (folder.isEmpty() || file.isEmpty()) return null
    // A volume's root ("primary:") holds its files with no slash after it.
    val under = if (folder.endsWith(':') || folder.endsWith('/')) folder else "$folder/"
    return file.removePrefix(under).takeIf { file.startsWith(under) && it.isNotEmpty() }
}

/** Whether [document] comes from the provider that holds [tree]: a file from another one is never in the folder. */
fun sameProvider(tree: String, document: String): Boolean {
    fun authority(uri: String) = uri.substringAfter("content://", "").substringBefore('/')
    return authority(tree).isNotEmpty() && authority(tree) == authority(document)
}

/**
 * "Restore from a backup" on the Settings screen (SPEC:R218, R219): a file picked in the backup folder is restored
 * with this device's passphrase first; only when that does not open it does the screen ask for one ([asking] is the
 * file's path), and a wrong one keeps the prompt open to try again. A restore that merged, or that stopped and may have
 * says is in [message]. The app holds it, not the screen, so a rotation loses neither the prompt nor the result.
 */
class RestoreFlow(
    /** Restores the backup at a path in the backup folder, with this device's passphrase or else the one given. */
    private val restore: suspend (path: String, passphrase: String?) -> RestoreOutcome,
    /** A pass, which sends the merged rows on, sets the alarms again (SPEC:R60) and reads every file again if the restore took back a purge (SPEC:R28). */
    private val afterRestore: () -> Unit,
    /** The path in the backup folder `tree` of the picked `document`, found by walking the folder, or null. */
    private val locate: suspend (tree: String, document: String) -> String? = { _, _ -> null },
) {
    var asking by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var running by mutableStateOf(false)
        private set

    /** The row tapped with no backup folder chosen: it says what is missing, never greyed out (owner, 2026-11-30). */
    fun noFolder() {
        message = RestoreWords.NO_FOLDER
    }

    /**
     * The picker's answer: [document] in [tree], or null when the person backed out of it, which restores nothing. Its
     * path is read from its id where the provider names documents by path, and otherwise found by [locate] in the folder.
     */
    suspend fun picked(tree: String, document: String?) {
        document ?: return
        once {
            val path = try {
                backupPath(tree, document) ?: if (sameProvider(tree, document)) locate(tree, document) else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = RestoreWords.unreachable(folderName(tree))
                return@once
            }
            if (path == null) message = RestoreWords.outside(folderName(tree)) else attempt(tree, path, null)
        }
    }

    /** The prompt's Restore, with what was typed. */
    suspend fun withPassphrase(tree: String, passphrase: String) {
        once { attempt(tree, asking ?: return@once, passphrase) }
    }

    private val busy = AtomicBoolean(false)

    /**
     * Runs [block] unless a restore is under way. A second tap lands before [running] greys the buttons out, as the
     * restore sets it on another thread; it would restore twice, and its "already held everything" hide what the first merged.
     */
    private suspend fun once(block: suspend () -> Unit) {
        if (!busy.compareAndSet(false, true)) return
        running = true
        try {
            block()
        } finally {
            running = false
            busy.set(false)
        }
    }

    /** The prompt's Cancel: nothing is restored. */
    fun cancel() {
        asking = null
        message = null
    }

    /** Settings was left: a prompt or a finished restore's message is dropped; a restore under way goes on and is said on the return. */
    fun left() {
        if (!running) cancel()
    }

    private suspend fun attempt(tree: String, path: String, passphrase: String?) {
        message = RestoreWords.RESTORING
        val outcome = try {
            restore(path, passphrase)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            asking = null
            message = if (e is RestoreNotSaved) RestoreWords.NOT_SAVED else RestoreWords.unreachable(folderName(tree))
            // The rows merge before the pictures are read: a stop between them leaves reminders whose alarms are not set.
            afterRestore()
            return
        }
        when (outcome) {
            RestoreOutcome.NeedsPassphrase -> {
                asking = path
                message = if (passphrase == null) RestoreWords.ASK else RestoreWords.WRONG
            }
            RestoreOutcome.NotABackup -> {
                asking = null
                message = RestoreWords.NOT_A_BACKUP
            }
            is RestoreOutcome.Restored -> {
                asking = null
                message = restoredMessage(outcome)
                afterRestore()
            }
        }
    }
}

/**
 * The backup folder as saved, or [shown] when it cannot be read: a screen made again while the file picker was open (a
 * rotation) gets the picked file before it has read its folders.
 */
private suspend fun FolderActions.savedBackupFolder(shown: String): String = try {
    folders().second.ifEmpty { shown }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    shown
}

/** The system's file picker, opened in the backup folder (SPEC:R219), for a file of any type: a backup's `.fbak` has none. */
private class OpenBackup : ActivityResultContract<String, Uri?>() {
    private val open = ActivityResultContracts.OpenDocument()

    override fun createIntent(context: Context, input: String): Intent = open.createIntent(context, arrayOf("*/*")).apply {
        runCatching {
            val tree = Uri.parse(input)
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)))
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = open.parseResult(resultCode, intent)
}

/** SPEC:R235: what the app says while backups stop for a lost passphrase; the owner's words, 2026-12-08 (R07). */
const val LOST_PASSPHRASE = "Backups stopped: enter your backup passphrase again"

/** SPEC:R235: said before a new passphrase is set in place of a lost one; the owner's words, 2026-12-08 (R07). */
const val NEW_PASSPHRASE_WARNING = "Enter your old passphrase if you can. With a new one, earlier backups still need the old one to restore"

/**
 * SPEC:R45, R215, R218: the sync folder, the backup folder and the backup passphrase, each chosen
 * here. Both folders come from the system folder picker, and the app keeps its read and write grant
 * across restarts. A placeholder: its layout and words are for the Settings screen (track B).
 */
@Composable
fun FolderSettings(
    state: FolderState,
    actions: FolderActions,
    modifier: Modifier = Modifier,
    // The shell passes the app's, which a rotation keeps.
    restoring: RestoreFlow = remember { RestoreFlow({ _, _ -> RestoreOutcome.NotABackup }, {}) },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var passphrase by remember { mutableStateOf("") }
    // A pass says that the passphrase is lost only when a backup is due; a try to set one or to back up finds it out before.
    var foundLost by remember { mutableStateOf(false) }
    val lost = foundLost || state.lastPass?.backup == BackupOutcome.PassphraseLost

    val resolver = context.contentResolver
    val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    val grants = object : FolderGrants {
        override fun keep(tree: String) = runCatching { resolver.takePersistableUriPermission(Uri.parse(tree), readWrite) }.isSuccess
        override fun giveBack(tree: String) {
            runCatching { resolver.releasePersistableUriPermission(Uri.parse(tree), readWrite) }
        }
    }

    /** Saves a picked folder with [save]; [swap] for the backup folder, so this setting's folder is read first. */
    fun granted(uri: Uri?, swap: Boolean, save: suspend (String) -> Unit) {
        uri ?: return
        (actions.background ?: scope).launch {
            val folders = suspend { actions.folders().let { if (swap) it.second to it.first else it } }
            error = chooseFolder(uri.toString(), grants, folders, save)
            actions.syncNow()
        }
    }

    val syncPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { granted(it, swap = false, actions.chooseSync) }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { granted(it, swap = true, actions.chooseBackup) }
    // A restore runs where leaving the screen does not cancel it part way (SPEC:R219).
    val backupFilePicker = rememberLauncherForActivityResult(OpenBackup()) { picked ->
        (actions.background ?: scope).launch { restoring.picked(actions.savedBackupFolder(state.backupFolder), picked?.toString()) }
    }

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp).testTag("folder-settings"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Sync folder", style = MaterialTheme.typography.titleMedium)
        Text(folderName(state.syncFolder), modifier = Modifier.testTag("sync-folder"))
        Button({ syncPicker.launch(null) }) { Text("Choose sync folder") }

        Text("Backup folder", style = MaterialTheme.typography.titleMedium)
        Text(folderName(state.backupFolder), modifier = Modifier.testTag("backup-folder"))
        Button({ backupPicker.launch(null) }) { Text("Choose backup folder") }

        Text("Backup passphrase", style = MaterialTheme.typography.titleMedium)
        Text(if (state.passphraseSet) "Set" else NOT_SET, modifier = Modifier.testTag("passphrase"))
        if (lost) Text(NEW_PASSPHRASE_WARNING, modifier = Modifier.testTag("new-passphrase-warning"))
        OutlinedTextField(passphrase, { passphrase = it }, label = { Text("Backup passphrase") }, modifier = Modifier.testTag("passphrase-field"), visualTransformation = PasswordVisualTransformation(), singleLine = true)
        val set = { save: suspend (String) -> Unit ->
            scope.launch {
                val refused = runCatching { save(passphrase) }.exceptionOrNull()
                error = refused?.message
                foundLost = refused is PassphraseNotTheLast || refused != null && foundLost
                passphrase = ""
            }
            Unit
        }
        Button({ set(actions.setPassphrase) }, enabled = passphrase.isNotEmpty()) { Text("Set passphrase") }
        if (lost) {
            Button({ set(actions.setNewPassphrase) }, enabled = passphrase.isNotEmpty()) { Text("Set as a new passphrase") }
        }

        // Never greyed out: it says what is missing instead (owner, 2026-11-30).
        Button({
            scope.launch {
                error = runCatching { actions.backUpNow().also { if (it == BackupOutcome.PassphraseLost) foundLost = true } }.fold(::backUpMessage) { it.message }
            }
        }, modifier = Modifier.testTag("back-up-now")) { Text("Back up now") }

        Button(actions.syncNow) { Text("Sync now") }
        error?.let { Text(it, modifier = Modifier.testTag("folder-message")) }
        state.lastPass?.let { Text(describe(it), modifier = Modifier.testTag("last-pass")) }

        // Last, as it changes the data (owner, 2026-11-30); never greyed out: with no folder it says so.
        Button({
            when {
                restoring.running -> Unit
                state.backupFolder.isEmpty() -> restoring.noFolder()
                else -> backupFilePicker.launch(state.backupFolder)
            }
        }, modifier = Modifier.testTag("restore")) {
            Column {
                Text(RestoreWords.ROW)
                Text(RestoreWords.ROW_HINT, style = MaterialTheme.typography.bodySmall)
            }
        }
        restoring.message?.let { Text(it, modifier = Modifier.testTag("restore-message")) }
    }

    if (restoring.asking != null) RestorePassphrase(restoring, onRestore = { typed -> (actions.background ?: scope).launch { restoring.withPassphrase(state.backupFolder, typed) } })
}

/** SPEC:R218: asked only when this device's passphrase did not open the backup; a wrong one keeps it open to try again. */
@Composable
private fun RestorePassphrase(restoring: RestoreFlow, onRestore: (String) -> Unit) {
    var typed by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!restoring.running) restoring.cancel() },
        title = { Text(RestoreWords.ROW) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                restoring.message?.let { Text(it, modifier = Modifier.testTag("restore-asks")) }
                OutlinedTextField(
                    typed, { typed = it }, label = { Text(RestoreWords.PASSPHRASE) }, visualTransformation = PasswordVisualTransformation(),
                    singleLine = true, modifier = Modifier.testTag("restore-passphrase"),
                )
            }
        },
        confirmButton = {
            TextButton({ onRestore(typed) }, enabled = typed.isNotEmpty() && !restoring.running, modifier = Modifier.testTag("restore-confirm")) { Text(RestoreWords.RESTORE) }
        },
        dismissButton = {
            TextButton({ restoring.cancel() }, enabled = !restoring.running, modifier = Modifier.testTag("restore-cancel")) { Text(RestoreWords.CANCEL) }
        },
    )
}

/** The last pass in plain words, shown in Settings. Provisional wording (R07). */
fun describe(p: PassReport): String = buildList {
    when {
        p.folder == null -> add("No sync folder chosen.")
        // By name, never the raw folder link (owner, 2026-11-30); the reason, which holds the link, goes to the log.
        p.unavailable != null -> add("The sync folder ${folderName(p.unavailable!!.folder)} could not be reached.")
        else -> add("Synced: ${p.changed} rows changed.")
    }
    if (p.renewed) add("This device took a new id.")
    p.backupUnavailable?.let { add("The backup folder ${folderName(it.folder)} could not be reached.") }
    p.backup?.let { add(if (it == BackupOutcome.PassphraseLost) LOST_PASSPHRASE else "Backup: ${it::class.simpleName}") }
}.joinToString(" ")
