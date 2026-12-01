package com.hazia.factotum.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import java.net.URLDecoder
import kotlinx.coroutines.launch

/** What the folder settings do; the app gives the data layer's calls, a test gives its own. */
class FolderActions(
    val chooseSync: suspend (tree: String) -> Unit,
    val chooseBackup: suspend (tree: String) -> Unit,
    val setPassphrase: suspend (String) -> Unit,
    val syncNow: () -> Unit,
    /** A manual export now (SPEC:R216). */
    val backUpNow: suspend () -> BackupOutcome = { BackupOutcome.NoFolder },
)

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
    BackupOutcome.NotDue, BackupOutcome.Unchanged -> "Backed up."
}

/**
 * SPEC:R45, R215, R218: the sync folder, the backup folder and the backup passphrase, each chosen
 * here. Both folders come from the system folder picker, and the app keeps its read and write grant
 * across restarts. A placeholder: its layout and words are for the Settings screen (track B).
 */
@Composable
fun FolderSettings(state: FolderState, actions: FolderActions, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var passphrase by remember { mutableStateOf("") }

    val resolver = context.contentResolver
    val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    /** Gives back a folder's grant unless the other folder setting still uses it; Android keeps at most 512. */
    fun release(tree: String, keep: Set<String>) {
        if (tree.isEmpty() || tree in keep) return
        runCatching { resolver.releasePersistableUriPermission(Uri.parse(tree), readWrite) }
    }

    /**
     * Keeps the grant the picker gave for [uri], saves it with [then], and gives back the grant of
     * [previous], the folder it replaces. A grant Android will not keep, or a folder [then] refuses
     * (a backup folder inside the sync folder, SPEC:R215), is said, and its grant given back.
     */
    fun granted(uri: Uri?, previous: String, other: String, then: suspend (String) -> Unit) {
        uri ?: return
        val tree = uri.toString()
        if (runCatching { resolver.takePersistableUriPermission(uri, readWrite) }.isFailure) {
            error = "Android did not let Factotum keep that folder. Choose it again."
            return
        }
        scope.launch {
            val refused = runCatching { then(tree) }.exceptionOrNull()
            error = refused?.message
            if (refused == null) release(previous, keep = setOf(tree, other)) else release(tree, keep = setOf(previous, other))
            actions.syncNow()
        }
    }

    val syncPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        granted(it, previous = state.syncFolder, other = state.backupFolder, actions.chooseSync)
    }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        granted(it, previous = state.backupFolder, other = state.syncFolder, actions.chooseBackup)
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
        OutlinedTextField(passphrase, { passphrase = it }, label = { Text("Backup passphrase") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
        Button({
            scope.launch {
                error = runCatching { actions.setPassphrase(passphrase) }.exceptionOrNull()?.message
                passphrase = ""
            }
        }, enabled = passphrase.isNotEmpty()) { Text("Set passphrase") }

        // Never greyed out: it says what is missing instead (owner, 2026-11-30).
        Button({
            scope.launch { error = runCatching { backUpMessage(actions.backUpNow()) }.getOrElse { it.message } }
        }, modifier = Modifier.testTag("back-up-now")) { Text("Back up now") }

        Button(actions.syncNow) { Text("Sync now") }
        error?.let { Text(it, modifier = Modifier.testTag("folder-message")) }
        state.lastPass?.let { Text(describe(it), modifier = Modifier.testTag("last-pass")) }
    }
}

/** The last pass in plain words, as a placeholder until the Settings screen's own. */
fun describe(p: PassReport): String = buildList {
    when {
        p.folder == null -> add("No sync folder chosen.")
        // By name, never the raw folder link (owner, 2026-11-30); the reason, which holds the link, goes to the log.
        p.unavailable != null -> add("The sync folder ${folderName(p.unavailable!!.folder)} could not be reached.")
        else -> add("Synced: ${p.changed} rows changed.")
    }
    if (p.renewed) add("This device took a new id.")
    p.backupUnavailable?.let { add("The backup folder ${folderName(it.folder)} could not be reached.") }
    p.backup?.let { add("Backup: ${it::class.simpleName}") }
}.joinToString(" ")
