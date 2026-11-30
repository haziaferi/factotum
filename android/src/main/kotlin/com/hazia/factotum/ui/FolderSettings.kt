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
import kotlinx.coroutines.launch

/** What the folder settings do; the app gives the data layer's calls, a test gives its own. */
class FolderActions(
    val chooseSync: suspend (tree: String) -> Unit,
    val chooseBackup: suspend (tree: String) -> Unit,
    val setPassphrase: suspend (String) -> Unit,
    val syncNow: () -> Unit,
)

/** What the folder settings show. */
data class FolderState(val syncFolder: String, val backupFolder: String, val lastPass: PassReport?)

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

    fun granted(uri: Uri?, then: suspend (String) -> Unit) {
        uri ?: return
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        scope.launch {
            error = runCatching { then(uri.toString()) }.exceptionOrNull()?.message
            actions.syncNow()
        }
    }

    val syncPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { granted(it, actions.chooseSync) }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { granted(it, actions.chooseBackup) }

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp).testTag("folder-settings"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Sync folder", style = MaterialTheme.typography.titleMedium)
        Text(state.syncFolder.ifEmpty { "none" }, modifier = Modifier.testTag("sync-folder"))
        Button({ syncPicker.launch(null) }) { Text("Choose sync folder") }

        Text("Backup folder", style = MaterialTheme.typography.titleMedium)
        Text(state.backupFolder.ifEmpty { "none" }, modifier = Modifier.testTag("backup-folder"))
        Button({ backupPicker.launch(null) }) { Text("Choose backup folder") }

        OutlinedTextField(passphrase, { passphrase = it }, label = { Text("Backup passphrase") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
        Button({
            scope.launch {
                error = runCatching { actions.setPassphrase(passphrase) }.exceptionOrNull()?.message
                passphrase = ""
            }
        }, enabled = passphrase.isNotEmpty()) { Text("Set passphrase") }

        Button(actions.syncNow) { Text("Sync now") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("folder-error")) }
        state.lastPass?.let { Text(describe(it), modifier = Modifier.testTag("last-pass")) }
    }
}

/** The last pass in plain words, as a placeholder until the Settings screen's own. */
fun describe(p: PassReport): String = buildList {
    when {
        p.folder == null -> add("No sync folder chosen.")
        p.unavailable != null -> add("The sync folder could not be reached: ${p.unavailable!!.reason}")
        else -> add("Synced: ${p.changed} rows changed.")
    }
    if (p.renewed) add("This device took a new id.")
    p.backupUnavailable?.let { add("The backup folder could not be reached: ${it.reason}") }
    p.backup?.let { add("Backup: ${it::class.simpleName}") }
}.joinToString(" ")
