package com.hazia.factotum

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.ui.FolderActions
import com.hazia.factotum.ui.FolderSettings
import com.hazia.factotum.ui.FolderState
import com.hazia.factotum.ui.HubScreen
import com.hazia.factotum.ui.Shell
import com.hazia.factotum.ui.ShellActions

/** The app's one Activity: every screen is a destination of [Shell]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as FactotumApplication
        setContent {
            MaterialTheme {
                var settings by rememberSaveable { mutableStateOf(false) }
                // The header's Settings glyph and the Hub sheet's Settings both open the folder settings until the Settings screen.
                Shell(actions = ShellActions(settings = { settings = true }, open = { if (it == HubScreen.SETTINGS) settings = true }))
                if (settings) {
                    BackHandler { settings = false }
                    val last by app.lastPass.collectAsState()
                    // Read again after each pass and each choice, which a pass follows.
                    var refresh by remember { mutableIntStateOf(0) }
                    val state by produceState(FolderState("", "", null), last, refresh) {
                        val data = app.data.await()
                        value = FolderState(data.get(Settings.SYNC_FOLDER), data.get(Settings.BACKUP_FOLDER), last, data.hasBackupPassphrase())
                    }
                    Surface(Modifier.fillMaxSize()) {
                        FolderSettings(
                            state,
                            FolderActions(
                                chooseSync = { app.data.await().chooseSyncFolder(it) },
                                chooseBackup = { app.data.await().chooseBackupFolder(it) },
                                setPassphrase = { app.data.await().setBackupPassphrase(it).also { refresh++ } },
                                syncNow = app::syncNow,
                                backUpNow = { app.data.await().backUpNow() },
                            ),
                            Modifier.safeDrawingPadding(),
                        )
                    }
                }
            }
        }
    }
}
