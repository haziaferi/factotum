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
import com.hazia.factotum.data.reminder.DEFAULT_SNOOZE_MINUTES
import com.hazia.factotum.ui.AlarmNotices
import com.hazia.factotum.ui.AskForNotificationsWhenNeeded
import com.hazia.factotum.ui.CaptureSheet
import com.hazia.factotum.ui.Destination
import com.hazia.factotum.ui.TodayActions
import com.hazia.factotum.ui.TodayScreen
import kotlinx.datetime.LocalDate
import com.hazia.factotum.ui.FolderActions
import com.hazia.factotum.ui.FolderSettings
import com.hazia.factotum.ui.FolderState
import com.hazia.factotum.data.NewHabitResult
import com.hazia.factotum.ui.Added
import com.hazia.factotum.ui.HabitActions
import com.hazia.factotum.ui.label
import com.hazia.factotum.ui.HabitsScreen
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
                val hasReminders by produceState(false, last) { value = app.readOrNull { it.hasReminders() } ?: false }
                AskForNotificationsWhenNeeded(hasReminders, onAnswer = app::refreshNotices)
                var capturing by rememberSaveable { mutableStateOf(false) }
                var made by remember { mutableIntStateOf(0) }
                val today = remember {
                    TodayActions(
                        load = { app.readOrNull { it.today() } },
                        tick = { row -> app.writeOrNull { it.tick(row) } == true },
                        untick = { row -> app.writeOrNull { it.untick(row) } },
                        item = { id -> app.readOrNull { it.item(id) } },
                        setSchedule = { id, schedule -> app.writeOrNull { it.setSchedule(id, schedule) } != null },
                        reminders = { id -> app.readOrNull { it.reminders(id) } },
                        snoozeLength = { app.readOrNull { it.snoozeLength() } ?: DEFAULT_SNOOZE_MINUTES },
                        addReminder = { id, r -> app.writeOrNull { it.addReminder(id, r) } },
                        updateReminder = { r -> app.writeOrNull { it.updateReminder(r) } != null },
                        deleteReminder = { id -> app.writeOrNull { it.deleteReminder(id) } != null },
                        restoreReminder = { id -> app.writeOrNull { it.restoreReminder(id) } != null },
                    )
                }
                val habits = remember {
                    HabitActions(
                        load = { app.readOrNull { it.habitsDay() } },
                        log = { line -> app.writeOrNull { it.logHabit(line) } != null },
                        unlog = { line -> app.writeOrNull { it.unlogHabit(line) } == true },
                        setFilter = { level -> app.writeOrNull { it.setEnergyFilter(level) } },
                        ifs = { app.readOrNull { it.habitIfs() }.orEmpty() },
                        create = { title, takes, times, energy ->
                            when (val r = app.writeOrNull { it.createHabit(title, takes, times, energy, null) }) {
                                is NewHabitResult.Made -> Added.Made(r.id)
                                // SPEC:R242: the routine asks; a yes makes it again with the consent, which only the data layer reads.
                                is NewHabitResult.Asks -> {
                                    val routine = app.readOrNull { d -> d.habitIfs().firstOrNull { it.id == r.leaving.firstOrNull()?.ifId } }?.label().orEmpty()
                                    Added.Asks(routine) { (app.writeOrNull { it.createHabit(title, takes, times, energy, r.consent) } as? NewHabitResult.Made)?.id }
                                }
                                null -> null
                            }
                        },
                        delete = { id -> app.writeOrNull { it.deleteHabit(id) } },
                    )
                }
                // A Hub sheet's screen, open over the destination until a tab or Back closes it.
                var hubScreen by rememberSaveable { mutableStateOf<HubScreen?>(null) }
                BackHandler(hubScreen != null) { hubScreen = null }
                // The header's Settings glyph and the Hub sheet's Settings both open the folder settings until the Settings screen.
                Shell(
                    actions = ShellActions(
                        settings = { settings = true },
                        open = {
                            when (it) {
                                HubScreen.SETTINGS -> settings = true
                                HubScreen.HABITS -> hubScreen = it
                                HubScreen.REMINDERS -> Unit
                            }
                        },
                        capture = { capturing = true },
                    ),
                    title = hubScreen?.label,
                    onDestination = { hubScreen = null },
                    content = { d, m ->
                        Column(m) {
                            AlarmNotices(notices)
                            if (hubScreen == HubScreen.HABITS) {
                                HabitsScreen(last to made, habits, Modifier.weight(1f).fillMaxWidth())
                            } else if (d == Destination.TODAY) {
                                TodayScreen(last to made, today, onCapture = { capturing = true }, Modifier.weight(1f).fillMaxWidth(), habits)
                            } else {
                                Placeholder(d, Modifier.weight(1f).fillMaxWidth())
                            }
                        }
                    },
                )
                if (capturing) {
                    val day by produceState<LocalDate?>(null) { value = app.readOrNull { it.personalDay() } }
                    day?.let { d ->
                        CaptureSheet(
                            d,
                            capture = { line, kept -> app.writeOrNull { it.capture(line, kept) } },
                            onMade = { made++ },
                            onDismiss = { capturing = false },
                        )
                    }
                }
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
