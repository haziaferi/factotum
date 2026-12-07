package com.hazia.factotum

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import com.hazia.factotum.ui.FactotumTheme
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
import com.hazia.factotum.ui.AlarmNotices
import com.hazia.factotum.ui.AskForNotificationsWhenNeeded
import com.hazia.factotum.ui.FolderActions
import com.hazia.factotum.ui.FolderSettings
import com.hazia.factotum.ui.FolderState
import com.hazia.factotum.ui.HubScreen
import com.hazia.factotum.ui.Placeholder
import com.hazia.factotum.ui.Shell
import com.hazia.factotum.ui.ShellActions

/** The app's one Activity: every screen is a destination of [Shell]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as FactotumApplication
        setContent {
            FactotumTheme {
                var settings by rememberSaveable { mutableStateOf(false) }
                val last by app.lastPass.collectAsState()
                val notices by app.alarmNotices.collectAsState()
                // SPEC:R208: notifications are asked for once there is a reminder to notify, read after each pass.
                // A data layer that did not open is logged where it is awaited, and the screens stay up (no crash loop).
                val hasReminders by produceState(false, last) { value = app.readOrNull { it.firings(after = null).isNotEmpty() } ?: false }
                AskForNotificationsWhenNeeded(hasReminders, onAnswer = app::syncNow)
                // The header's Settings glyph and the Hub sheet's Settings both open the folder settings until the Settings screen.
                Shell(
                    actions = ShellActions(settings = { settings = true }, open = { if (it == HubScreen.SETTINGS) settings = true }),
                    content = { d, m ->
                        Column(m) {
                            AlarmNotices(notices)
                            Placeholder(d, Modifier.weight(1f).fillMaxWidth())
                        }
                    },
                )
                if (settings) {
                    BackHandler { settings = false }
                    // Read again after each pass and each choice, which a pass follows.
                    var refresh by remember { mutableIntStateOf(0) }
                    val state by produceState(FolderState("", "", null), last, refresh) {
                        value = app.readOrNull { FolderState(it.get(Settings.SYNC_FOLDER), it.get(Settings.BACKUP_FOLDER), last, it.hasBackupPassphrase()) }
                            ?: FolderState("", "", last)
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
                                folders = { app.data.await().let { it.get(Settings.SYNC_FOLDER) to it.get(Settings.BACKUP_FOLDER) } },
                                background = app.scope,
                            ),
                            Modifier.safeDrawingPadding(),
                        )
                    }
                }
            }
        }
    }
}
