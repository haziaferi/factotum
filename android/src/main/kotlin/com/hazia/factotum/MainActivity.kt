package com.hazia.factotum

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import com.hazia.factotum.ui.FactotumTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.hazia.factotum.data.reminder.AlertKind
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
import com.hazia.factotum.ui.AboutScreen
import com.hazia.factotum.ui.LabelActions
import com.hazia.factotum.ui.LabelPage
import com.hazia.factotum.ui.LabelsScreen
import com.hazia.factotum.ui.Over
import com.hazia.factotum.ui.RemindersActions
import com.hazia.factotum.ui.RemindersScreen
import com.hazia.factotum.ui.SettingsScreen
import com.hazia.factotum.ui.TrashActions
import com.hazia.factotum.ui.TrashScreen
import com.hazia.factotum.ui.TrashSelectionHeader
import com.hazia.factotum.ui.TrashState
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/** The app's one Activity: every screen is a destination of [Shell]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as FactotumApplication
        setContent {
            FactotumTheme {
                val last by app.lastPass.collectAsState()
                val notices by app.alarmNotices.collectAsState()
                // SPEC:R208: notifications are asked for once there is a reminder to notify: one set here, read
                // after the write that set it, or one a pass brought.
                val hasReminders by app.hasReminders.collectAsState()
                AskForNotificationsWhenNeeded(hasReminders, onAnswer = app::refreshNotices)
                var capturing by rememberSaveable { mutableStateOf(false) }
                var made by remember { mutableIntStateOf(0) }
                // A write that ended after its screen had gone, as a line captured during a pass: the lists read again.
                val outlived by app.writesOutlived.collectAsState()
                LaunchedEffect(outlived) { if (outlived > 0) made++ }
                val today = remember {
                    TodayActions(
                        load = { app.readOrNull { it.today() } },
                        tick = { row -> app.writeOrNull { it.tick(row) } == true },
                        untick = { row -> app.writeOrNull { it.untick(row) } },
                        item = { id -> app.readOrNull { it.item(id) } },
                        setSchedule = { id, schedule -> app.writeOrNull { it.setSchedule(id, schedule) } != null },
                        reminders = { id -> app.readOrNull { it.reminders(id) } },
                        snoozeLength = { app.readOrNull { it.snoozeLength() } ?: DEFAULT_SNOOZE_MINUTES },
                        alertKind = { app.readOrNull { it.alertKind() } ?: AlertKind.NOTIFICATION },
                        addReminder = { id, r -> app.writeOrNull { it.addReminder(id, r) } },
                        updateReminder = { r -> app.writeOrNull { it.updateReminder(r) } != null },
                        deleteReminder = { id -> app.writeOrNull { it.deleteReminder(id) } != null },
                        restoreReminder = { id -> app.writeOrNull { it.restoreReminder(id) } != null },
                        deleteItem = { id -> app.writeOrNull { it.deleteItem(id) } != null },
                        restoreItem = { id -> app.writeOrNull { it.restoreItem(id) } != null },
                        skipToday = { row -> app.writeOrNull { it.skipToday(row) } },
                        unskip = { id -> app.writeOrNull { it.unskip(id) } },
                        rename = { id, title -> app.writeOrNull { it.renameItem(id, title) } == true },
                        setNotes = { id, notes -> app.writeOrNull { it.setNotes(id, notes) } == true },
                        labels = { app.readOrNull { it.labels() } },
                        setLabel = { id, label -> app.writeOrNull { it.labelItem(id, label) } != null },
                        labelNamed = { name -> app.writeOrNull { it.labelNamed(name) } },
                        clashes = { app.readOrNull { it.clashes() } },
                        answerClash = { clash, answer -> app.writeOrNull { it.answerClash(clash, answer) } == true },
                        background = app.scope,
                        outliving = { change -> app.outliving { change() } },
                    )
                }
                val reminders = remember { RemindersActions(load = { app.readOrNull { it.remindersList() } }) }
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
                        outliving = { change -> app.outliving { change() } },
                    )
                }
                // Counts renames, so the header reads a label's page's new name.
                var renamed by remember { mutableIntStateOf(0) }
                val labels = remember {
                    LabelActions(
                        load = { app.readOrNull { it.labelSummaries() } },
                        rename = { id, name -> (app.writeOrNull { it.renameLabel(id, name) } == true).also { if (it) renamed++ } },
                        recolor = { id, argb -> app.writeOrNull { it.recolorLabel(id, argb) } },
                        move = { id, before -> app.writeOrNull { it.moveLabel(id, before) } },
                        delete = { id -> app.writeOrNull { it.deleteLabel(id) } },
                        restore = { id -> app.writeOrNull { it.restoreLabel(id) } == true },
                        background = app.scope,
                    )
                }
                val trash = remember {
                    TrashActions(
                        load = { app.readOrNull { it.trash() } },
                        restore = { rows -> app.writeOrNull { it.restoreFromTrash(rows) }.orEmpty() },
                        deleteForever = { rows -> app.writeOrNull { it.deleteForever(rows) } },
                        empty = { rows -> app.writeOrNull { it.emptyTrash(rows) } },
                        today = { Clock.System.todayIn(TimeZone.currentSystemDefault()) },
                    )
                }
                val trashState = remember { TrashState() }
                // SPEC:R255: the screens open over the destination, top last; Back closes the top one, a tab on the bar all.
                var stack by rememberSaveable(stateSaver = Over.StackSaver) { mutableStateOf(emptyList<Over>()) }
                val top = stack.lastOrNull()
                fun open(o: Over) { stack = stack + o }
                fun back() { stack = stack.dropLast(1) }
                var reordering by remember { mutableStateOf(false) }
                var undoLabel by remember { mutableStateOf<String?>(null) }
                BackHandler(stack.isNotEmpty()) { if (trashState.selecting) trashState.close() else back() }
                val counts by produceState(0 to 0, last, top, trashState.version) {
                    value = if (top == Over.Settings) (app.readOrNull { it.labelSummaries().size } ?: 0) to (app.readOrNull { it.trash().size } ?: 0) else value
                }
                // Leaving a screen ends what it had under way: reordering, a selection, a word about a label kept back.
                LaunchedEffect(top) {
                    if (top != Over.Labels) reordering = false
                    if (top != Over.Settings) app.restoring.left()
                    if (top != Over.Trash) { trashState.close(); trashState.keptBack = emptyList(); trashState.shown = null }
                }
                val labelName by produceState<String?>(null, top, last, renamed) {
                    value = (top as? Over.Label)?.let { o -> app.readOrNull { d -> d.labelSummaries().firstOrNull { it.label.id == o.id }?.label?.name } }
                }
                Shell(
                    actions = ShellActions(
                        settings = { if (top != Over.Settings) open(Over.Settings) },
                        edit = {
                            when (top) {
                                Over.Labels -> reordering = !reordering
                                Over.Trash -> trashState.select()
                                else -> Unit
                            }
                        },
                        open = { stack = Over.fromHub(it) },
                        capture = { capturing = true },
                    ),
                    title = top?.let { it.title ?: labelName.orEmpty() },
                    onDestination = { stack = emptyList(); trashState.close() },
                    onBack = if (top?.hasBack == true) ({ back() }) else null,
                    header = if (top == Over.Trash && trashState.selecting) ({ TrashSelectionHeader(trashState, trash) }) else null,
                    content = { d, m ->
                        Column(m) {
                            AlarmNotices(notices, onClose = app::close)
                            val fill = Modifier.weight(1f).fillMaxWidth()
                            when (top) {
                                Over.Hub(HubScreen.HABITS) -> HabitsScreen(last to made, habits, fill)
                                Over.Hub(HubScreen.REMINDERS) -> RemindersScreen(last to made, reminders, today, fill)
                                Over.Settings -> SettingsScreen(
                                    counts.first, counts.second,
                                    openLabels = { open(Over.Labels) }, openTrash = { open(Over.Trash) }, openAbout = { open(Over.About) },
                                    fill,
                                ) { FolderSettingsHere(app, last) }
                                Over.Labels -> LabelsScreen(last to made, labels, reordering, open = { open(Over.Label(it)) }, fill, undoLabel, onUndoGone = { undoLabel = null })
                                is Over.Label -> LabelPage(top.id, last to made, labels, onDeleted = { id -> back(); undoLabel = id }, fill, onGone = ::back)
                                Over.Trash -> TrashScreen(last to made, trashState, trash, fill)
                                Over.About -> AboutScreen(packageManager.getPackageInfo(packageName, 0).versionName.orEmpty(), fill)
                                else -> if (d == Destination.TODAY) {
                                    TodayScreen(last to made, today, onCapture = { capturing = true }, fill, habits)
                                } else {
                                    Placeholder(d, fill)
                                }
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
            }
        }
    }
}

/** The settings M1 has so far, its folders and passphrase, under Settings' screens (the full list comes later). */
@Composable
private fun FolderSettingsHere(app: FactotumApplication, last: Any?) {
    // Read again after each pass and each choice, which a pass follows.
    var refresh by remember { mutableIntStateOf(0) }
    val state by produceState(FolderState("", "", null), last, refresh) {
        value = app.readOrNull { FolderState(it.get(Settings.SYNC_FOLDER), it.get(Settings.BACKUP_FOLDER), app.lastPass.value, it.hasBackupPassphrase()) }
            ?: FolderState("", "", app.lastPass.value)
    }
    FolderSettings(
        state,
        FolderActions(
            chooseSync = { app.data.await().chooseSyncFolder(it) },
            chooseBackup = { app.data.await().chooseBackupFolder(it) },
            setPassphrase = { typed -> app.outliving { app.data.await().setBackupPassphrase(typed) }.also { refresh++ } },
            setNewPassphrase = { typed -> app.outliving { app.data.await().setBackupPassphrase(typed, asNew = true) }.also { refresh++ } },
            syncNow = app::syncNow,
            backUpNow = { app.outliving { app.data.await().backUpNow() } },
            folders = { app.data.await().let { it.get(Settings.SYNC_FOLDER) to it.get(Settings.BACKUP_FOLDER) } },
            background = app.scope,
        ),
        restoring = app.restoring,
    )
}
