package com.hazia.factotum.data

import android.content.Context
import android.net.Uri
import com.hazia.factotum.core.capture.readCapture
import com.hazia.factotum.core.settings.Setting
import com.hazia.factotum.core.schedule.Schedule
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.habit.EnergyFilter
import com.hazia.factotum.core.habit.HabitTimes
import com.hazia.factotum.data.item.Answer
import com.hazia.factotum.data.item.BundleRefusal
import com.hazia.factotum.data.item.Bundled
import com.hazia.factotum.data.item.Captured
import com.hazia.factotum.data.item.Clash
import com.hazia.factotum.data.item.HabitIf
import com.hazia.factotum.data.item.HabitLine
import com.hazia.factotum.data.item.HabitsDay
import com.hazia.factotum.data.item.IfChoice
import com.hazia.factotum.data.item.Item
import com.hazia.factotum.data.item.LeaveConsent
import com.hazia.factotum.data.item.Leaving
import com.hazia.factotum.data.item.StepsWouldLeave
import com.hazia.factotum.data.item.RemindersList
import com.hazia.factotum.data.item.TaskMove
import com.hazia.factotum.data.item.Today
import com.hazia.factotum.data.item.TodayRow
import com.hazia.factotum.data.label.Carrier
import com.hazia.factotum.data.label.Label
import com.hazia.factotum.data.label.labelKey
import com.hazia.factotum.data.trash.TrashKind
import com.hazia.factotum.data.trash.Trashed
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.core.sync.Ulid
import com.hazia.factotum.data.backup.BackupCheck
import com.hazia.factotum.data.backup.BackupCipher
import com.hazia.factotum.data.backup.BackupOutcome
import com.hazia.factotum.data.backup.Backups
import com.hazia.factotum.data.backup.PassphraseCipher
import com.hazia.factotum.data.backup.RestoreOutcome
import com.hazia.factotum.data.image.AndroidImageScaler
import com.hazia.factotum.data.reminder.Alert
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.Firing
import com.hazia.factotum.data.reminder.ItemReminder
import com.hazia.factotum.data.reminder.Upcoming
import com.hazia.factotum.data.image.DirectoryBlobStore
import com.hazia.factotum.data.image.ImageScaler
import com.hazia.factotum.data.image.ItemPicture
import com.hazia.factotum.data.settings.KeystoreSecretStore
import com.hazia.factotum.data.settings.SecretStore
import com.hazia.factotum.data.sync.ContractDocuments
import com.hazia.factotum.data.sync.SafSyncFolder
import com.hazia.factotum.data.sync.SyncFolder
import com.hazia.factotum.data.sync.loadClock
import com.hazia.factotum.data.time.localNow
import kotlinx.coroutines.sync.Mutex
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.coroutines.sync.withLock
import java.io.File

/** What the New habit sheet's Add did: made the habit, or a routine asks first (SPEC:R242). */
sealed interface NewHabitResult {
    data class Made(val id: String) : NewHabitResult
    class Asks(val leaving: List<Leaving>, val consent: LeaveConsent) : NewHabitResult
}

/** A label as Settings › Labels lists it: the label and what carries it (SPEC:R254). */
data class LabelSummary(val label: Label, val carriers: List<Carrier>)

/** The folder in the app's no-backup files that holds the SECRET store (SPEC:R118). */
const val SECRETS_FOLDER = "secrets"

/**
 * Where the Android app keeps what is not in the sync folder (SPEC:R204, R212): the database in the
 * app's database folder, and the device-id file and `pictures/` in the app's files, the `file` domain
 * the backup rules name (SPEC:R32).
 */
fun androidDeviceFiles(context: Context): DeviceFiles {
    val app = context.applicationContext
    return DeviceFiles(
        database = app.getDatabasePath(DATABASE_NAME),
        deviceId = File(app.filesDir, DEVICE_ID_FILE),
        pictures = File(app.filesDir, PICTURES_FOLDER),
    )
}

/**
 * The Android app's data layer (SPEC:R33): one database, this device's id, its secrets in the
 * Keystore (SPEC:R118) and its pictures in `pictures/` (SPEC:R212), with every repository built over
 * them by [Factotum]. [open] once at start, off the main thread; the screens reach the repositories
 * through it as they are built.
 *
 * One [Factotum] is current at a time, so one clock stamps every write (SPEC:R25); a [syncPass]
 * replaces it, under a new id or over the sync folder, and every call here waits for a running pass.
 */
class AndroidDataLayer internal constructor(
    val files: DeviceFiles,
    private val opened: DatabaseOpen<FactotumDatabase>,
    internal val secrets: SecretStore,
    internal val scaler: ImageScaler,
    /** Opens a folder as this device keeps it: a SAF tree URI (SPEC:R45, R215). */
    private val openFolder: (String) -> SyncFolder,
    private val newCipher: () -> BackupCipher = { PassphraseCipher() },
    private val wallMillis: () -> Long = System::currentTimeMillis,
) {
    /** This device's sync identity (SPEC:R32), read from or made in [DeviceFiles.deviceId]. */
    var device: String = deviceId(files.deviceId, wallMillis)
        private set

    /** True when a corrupt database was set aside at this open (SPEC:R13, R34). */
    val recovered: Boolean get() = opened.recovered

    internal val db: FactotumDatabase get() = opened.database

    internal val blobs = DirectoryBlobStore(files.pictures)

    private val lock = Mutex()
    private var current: Factotum? = null

    /** The data layer over [folder] for this device's id; built again under a new id or a new folder (SPEC:R37). */
    internal suspend fun build(folder: SyncFolder): Factotum = Factotum(
        db, folder, device, db.syncDao().loadClock(device, wallMillis), secrets, blobs, scaler,
        { Ulid.next(wallMillis()) }, wallMillis, ::localNow,
    )

    /**
     * Writes a new id for this device in place of the old one (SPEC:R37) and drops the data layer built
     * under the old one, so the next write is stamped with the new id. A pass calls it holding [lock]; a
     * Mutex does not re-enter, so it takes none itself.
     */
    internal fun renewDevice(): String = renewDeviceId(files.deviceId, wallMillis).also {
        device = it
        current = null
    }

    /** This layer as a pass sees it. */
    private val core: DeviceCore = PassView(this)

    private class PassView(private val layer: AndroidDataLayer) : DeviceCore {
        override val device get() = layer.device
        override val backupCheck = BackupCheck()
        override suspend fun build(folder: SyncFolder) = layer.build(folder)
        override fun renewDevice() = layer.renewDevice()
    }

    private suspend fun app(): Factotum = current ?: build(NoSyncFolder).also { current = it }

    /** A setting's value on this device, of any scope (SPEC:R118). */
    suspend fun <T> get(setting: Setting<T>): T = lock.withLock { app().settings.get(setting) }

    /** Sets a setting; a DEVICE_STATE value never leaves the device, a SECRET goes to the Keystore store. */
    suspend fun <T> set(setting: Setting<T>, value: T) = lock.withLock { app().settings.set(setting, value) }

    /**
     * The sync pass at start and on each return to the app (SPEC:R45, R216): imports from and exports to
     * the sync folder when one is chosen, takes a new id while one is owed (SPEC:R37), and makes a backup
     * when one is due. Two passes never overlap.
     */
    suspend fun syncPass(): PassReport = lock.withLock {
        // Before the pass: one that throws after merging a chunk would leave the old clock here, which has
        // not seen the stamps it merged. The next call then loads the clock from the database (SPEC:R25).
        current = null
        val (app, report) = devicePass(core, openFolder, newCipher, wallMillis)
        current = app
        report
    }

    /** Saves the tree the system folder picker granted as this device's sync folder (SPEC:R45); the next pass syncs with it. */
    suspend fun chooseSyncFolder(tree: String) = lock.withLock {
        app().settings.set(Settings.SYNC_FOLDER, tree)
        // Built again at the next pass, over the new folder.
        current = null
    }

    /** Saves the tree as this device's backup folder, refusing the sync folder, one inside it and one holding it (SPEC:R215). */
    suspend fun chooseBackupFolder(tree: String) = lock.withLock { backups().chooseFolder(tree) }

    /** Sets the passphrase this device's backups are sealed with, once (SPEC:R218); in place of a lost one, only the same unless [asNew] (SPEC:R235). */
    suspend fun setBackupPassphrase(passphrase: String, asNew: Boolean = false) = lock.withLock { backups().setPassphrase(passphrase, asNew) }

    /** Whether this device's backup passphrase is set (SPEC:R218), without handing it out. */
    suspend fun hasBackupPassphrase(): Boolean = lock.withLock { app().settings.get(Settings.BACKUP_PASSPHRASE).isNotEmpty() }

    /** A manual export now (SPEC:R216): made, or what it is missing (a folder, a passphrase). */
    suspend fun backUpNow(): BackupOutcome = lock.withLock { backups().export() }

    /**
     * Restores the backup or manual export at [path] in the backup folder (SPEC:R219): its rows merge as an
     * import's do, opened with this device's passphrase, or else [passphrase] (SPEC:R218), which is not kept.
     * Under the lock, so no pass runs while it merges; the shell then runs a pass, which sends the merged rows
     * on and sets the alarms again. That pass builds the data layer anew; a read of every file a restore taking
     * back a purge owes it is kept in the database, so the new layer still does it (SPEC:R28).
     */
    suspend fun restoreBackup(path: String, passphrase: String? = null): RestoreOutcome = lock.withLock { backups().restore(path, passphrase) }

    private suspend fun backups() = Backups(app(), device, openFolder, newCipher, wallMillis, core.backupCheck)

    /** Whether a reminder is set, for asking for notifications (SPEC:R208); quick, unlike [firings]. */
    suspend fun hasReminders(): Boolean = lock.withLock { app().reminders.anySet() }

    /**
     * Each live reminder's next firing after [after] (all of them when null), with what the alarm
     * shows: the item's title and the reminder's kind (SPEC:R56, R60). Reading writes nothing (SPEC:R36).
     */
    suspend fun firings(after: LocalDateTime?): List<Ring> = lock.withLock { app().let { rings(it, it.reminders.firings(after)) } }

    /** Each live reminder's latest firing after [after] and no later than [until], as [firings] gives one: what the phone missed (SPEC:R60). */
    suspend fun missed(after: LocalDateTime, until: LocalDateTime): List<Ring> = lock.withLock { app().let { rings(it, it.reminders.missed(after, until)) } }

    /** Each live reminder's firings from [after] to [through] and the first one beyond, soonest first, as [firings] gives one (SPEC:R60, R225). */
    suspend fun coming(after: LocalDateTime, through: LocalDateTime): List<Ring> = lock.withLock { app().let { rings(it, it.reminders.coming(after, through)) } }

    /** [firings] as the phone rings them; what they take from their reminder and its item is read once for each reminder. */
    private suspend fun rings(app: Factotum, firings: List<Firing>): List<Ring> {
        // Whether an item has two or more reminders with their notice on: then one that does not merge is kept apart (SPEC:R225).
        val several = mutableMapOf<String, Boolean>()
        val read = mutableMapOf<String, Ring>()
        return firings.map { f ->
            val ring = read.getOrPut(f.reminderId) {
                val item = app.items.item(f.itemId)
                val kind = app.reminders.alertOf(f.reminderId)?.kind ?: AlertKind.NOTIFICATION
                val upcoming = app.reminders.upcomingOf(f.reminderId) ?: Upcoming.before(kind)
                Ring(
                    f.reminderId, f.itemId, f.at, item?.title.orEmpty(), kind, f.of,
                    app.reminders.snoozeOf(f.reminderId),
                    upcoming = upcoming,
                    repeats = item?.recurrence != null,
                    keptApart = upcoming.on && !upcoming.merge && several.getOrPut(f.itemId) { app.reminders.asksMerge(f.itemId) },
                )
            }
            ring.copy(at = f.at, of = f.of, occurrence = f.occurrence?.takeIf { ring.repeats }?.let { it.original ?: it.at }, day = f.day)
        }
    }

    /** Of the reminders still [showing], those with nothing left to say at [now], whose notification goes (SPEC:R56). */
    suspend fun answered(showing: List<Ring>, now: LocalDateTime): Set<String> =
        lock.withLock { app().reminders.answered(showing.map { Firing(it.reminderId, it.itemId, it.at, it.of) }, now) }

    /** [id]'s upcoming notice (SPEC:R225). */
    suspend fun upcoming(id: String): Upcoming? = lock.withLock { app().reminders.upcomingOf(id) }

    /** Sets [id]'s upcoming notice: on or off, its lead and loudness, whether it merges (SPEC:R225). */
    suspend fun setUpcoming(id: String, upcoming: Upcoming) = lock.withLock { app().reminders.setUpcoming(id, upcoming) }

    /** Whether [itemId] now has two or more reminders with their notice on, so the app asks "Merge their upcoming notices?" (SPEC:R225). */
    suspend fun asksMerge(itemId: String): Boolean = lock.withLock { app().reminders.asksMerge(itemId) }

    /** The answer to "Merge their upcoming notices?", for each of [itemId]'s reminders with the notice on (SPEC:R225). */
    suspend fun setMerge(itemId: String, merge: Boolean) = lock.withLock { app().reminders.setMerge(itemId, merge) }

    /**
     * "Skip for today" from an upcoming notice (SPEC:R225): skips [occurrence] of [itemId] as the Reminders list's does
     * (SPEC:R257, R71), so no reminder of it rings on any device. Returns the skip's id.
     */
    suspend fun skipOccurrence(itemId: String, occurrence: LocalDateTime): String = lock.withLock { app().occurrences.skip(itemId, occurrence) }

    /** "Skip this alarm" from a notice kept apart (SPEC:R225): [firing] of [reminderId] does not ring, on any device; the occurrence stays due. */
    suspend fun silence(reminderId: String, firing: LocalDateTime) = lock.withLock { app().reminders.silence(reminderId, firing) }

    /** [itemId]'s live reminders, for its page (M1 step 3). */
    suspend fun reminders(itemId: String): List<ItemReminder> = lock.withLock { app().reminders.of(itemId) }

    /** How long a new reminder snoozes: the PERSONAL setting (SPEC:R226). */
    suspend fun snoozeLength(): Long = lock.withLock { app().settings.snoozeLength() }

    /** Whether a new reminder is a notification or an alarm: this device's setting (SPEC:R53, R250). */
    suspend fun alertKind(): AlertKind = lock.withLock { app().settings.alertKind() }

    /** Adds a reminder to [itemId] as [r] sets it (its id unused); returns the new reminder's id. */
    suspend fun addReminder(itemId: String, r: ItemReminder): String = lock.withLock {
        app().reminders.add(itemId, r.offsetMin, r.anchor, Alert(kind = r.kind), r.snoozeMin)
    }

    /** Saves [r]'s timing, kind and snooze length in one change (SPEC:R226). */
    suspend fun updateReminder(r: ItemReminder) = lock.withLock { app().reminders.update(r) }

    /** Removes reminder [id] from its item's page: never a standalone reminder's last, which would take its item (SPEC:R250). */
    suspend fun deleteReminder(id: String) = lock.withLock { app().reminders.delete(id, keepItem = true) }

    /** Brings back reminder [id], as Undo does. */
    suspend fun restoreReminder(id: String) = lock.withLock { app().reminders.restore(id) }

    /** Gives item [id] the title [title], trimmed (SPEC:R258); false, and nothing changed, when it is blank or the item has gone. */
    suspend fun renameItem(id: String, title: String): Boolean = lock.withLock {
        val clean = title.trim()
        val items = app().items
        if (clean.isEmpty() || items.item(id)?.deleted != false) return@withLock false
        items.rename(id, clean)
        true
    }

    /** Sets item [id]'s notes, a blank text taking them away (SPEC:R259); false, and nothing changed, when the item has gone. */
    suspend fun setNotes(id: String, notes: String?): Boolean = lock.withLock {
        val items = app().items
        if (items.item(id)?.deleted != false) return@withLock false
        items.setNotes(id, notes)
        true
    }

    /** Every live label, in order, for an item's picker (SPEC:R258, R110). */
    suspend fun labels(): List<Label> = lock.withLock { app().labels.labels() }

    /** Puts the label [labelId] on item [itemId] in place of any it carries, or takes it off with null (SPEC:R258, R111). */
    suspend fun labelItem(itemId: String, labelId: String?) = lock.withLock { app().labels.label(itemId, labelId) }

    /** The label named [name], made if no live one has the name (SPEC:R112), as a capture line's `#` does; its id. */
    suspend fun labelNamed(name: String): String = lock.withLock {
        val labels = app().labels
        labels.labels().firstOrNull { labelKey(it.name) == labelKey(name) }?.id ?: labels.create(name)
    }

    /** Deletes item [id] to the Trash from its page, a repeating one with its whole series (SPEC:R256). */
    suspend fun deleteItem(id: String) = lock.withLock { app().items.delete(id) }

    /** Brings item [id] back from the Trash with what went with it, as Undo does (SPEC:R256). */
    suspend fun restoreItem(id: String) = lock.withLock { app().items.restore(id) }

    /**
     * The picture [itemId]'s reminders show now, as stored (a JPEG or PNG of at most 2048 px), or null:
     * none, hidden as done (Until done), or its bytes not yet arrived from the device that took it (SPEC:R220).
     */
    suspend fun reminderPicture(itemId: String): ByteArray? = lock.withLock {
        val pictures = app().itemPictures
        pictures.shown(itemId)?.let(pictures::bytes)
    }

    /** [itemId]'s picture, for its page: Keep or Until done, and whether its reminders show it now (SPEC:R220). */
    suspend fun itemPicture(itemId: String): ItemPicture? = lock.withLock { app().itemPictures.picture(itemId) }

    /** Sets [itemId]'s picture from a photo taken or picked ([picked], as read), Until done unless [keep] (SPEC:R220). */
    suspend fun setItemPicture(itemId: String, picked: ByteArray, keep: Boolean = false) = lock.withLock { app().itemPictures.set(itemId, picked, keep) }

    suspend fun setItemPictureKeep(itemId: String, keep: Boolean) = lock.withLock { app().itemPictures.setKeep(itemId, keep) }

    suspend fun removeItemPicture(itemId: String) = lock.withLock { app().itemPictures.remove(itemId) }

    /** Every change made on two devices apart that waits for a person (SPEC:R260). */
    suspend fun clashes(): List<Clash> = lock.withLock { app().clashes.clashes() }

    /** Answers [clash] (SPEC:R24, R74); false, and nothing changed, when it is no longer the question [clash] showed. */
    suspend fun answerClash(clash: Clash, answer: Answer): Boolean = lock.withLock { app().clashes.answer(clash, answer) }

    /** The personal day it is now (SPEC:R94), and that day's Today (SPEC:R248). */
    suspend fun today(): Today = lock.withLock {
        val today = app().today
        today.today(today.personalDay(localNow()))
    }

    /**
     * The Reminders list on the personal day it is now (SPEC:R257): each item with a live reminder at the occurrence its
     * soonest firing from the day's start stands for, and today's done ones. Reading writes nothing (SPEC:R36).
     */
    suspend fun remindersList(): RemindersList = lock.withLock {
        val app = app()
        app.today.reminders(app.today.personalDay(localNow())) { app.reminders.firings(it) }
    }

    /** "Skip for today" (SPEC:R257): skips [row]'s occurrence (SPEC:R71); the skip's id, for Undo, or null for a one-off row. */
    suspend fun skipToday(row: TodayRow): String? = lock.withLock { row.occurrence?.let { app().occurrences.skip(row.itemId, it) } }

    /** Takes the skip [editId] away, as Undo does: the occurrence is due again. */
    suspend fun unskip(editId: String) = lock.withLock { app().occurrences.undo(editId) }

    /** Ticks [row] done (SPEC:R248). */
    suspend fun tick(row: TodayRow): Boolean = lock.withLock { app().today.tick(row) }

    /** Puts [row] back open, as Undo does (SPEC:R248). */
    suspend fun untick(row: TodayRow) = lock.withLock { app().today.untick(row) }

    /** The item [id], for its page in place (M1 step 2); null when it has gone. */
    suspend fun item(id: String): Item? = lock.withLock { app().items.item(id)?.takeUnless { it.deleted } }

    /** Writes a When sentence's stored form to [id] in one change (SPEC:R249); null takes its date away, for Undo. */
    suspend fun setSchedule(id: String, schedule: Schedule?) = lock.withLock { app().items.setSchedule(id, schedule) }

    /** Sets how many minutes task [id] takes, or with null that no one said (SPEC:R229). */
    suspend fun setLength(id: String, minutes: Long?) = lock.withLock { app().items.setLength(id, minutes) }

    /** The live subtasks of task [id], in their order (SPEC:R51). */
    suspend fun subtasks(id: String): List<Item> = lock.withLock { app().items.subtasks(id) }

    /** Adds a subtask [title] to task [id], last (SPEC:R51); its id. */
    suspend fun addSubtask(id: String, title: String): String = lock.withLock {
        require(title.isNotBlank()) { "a subtask has a title" }
        app().items.createTask(title.trim(), parentId = id)
    }

    /**
     * Moves task [id] under [parentId], or with null lets it stand on its own (SPEC:R51, R263); what [undoMoves] turns
     * back, or null when it was there already.
     */
    suspend fun setParent(id: String, parentId: String?): TaskMove? = lock.withLock { app().items.setParent(id, parentId) }

    /** Turns [moves] back, as Undo does, with the [bundle] made for them to the Trash (SPEC:R263). */
    suspend fun undoMoves(moves: List<TaskMove>, bundle: String? = null) = lock.withLock { app().items.undoMoves(moves, bundle) }

    /** Which of the picked [ids] cannot go in a bundle, and why (SPEC:R263). */
    suspend fun bundleRefusals(ids: List<String>): Map<String, BundleRefusal> = lock.withLock { app().items.bundleRefusals(ids) }

    /** Gathers the tasks [ids] under a new one [title] on [day], the screen's, or null from a list of several days (SPEC:R263). */
    suspend fun bundle(title: String, ids: List<String>, day: LocalDate?): Bundled = lock.withLock { app().items.bundle(title, ids, day) }

    /** The personal day it is now (SPEC:R94), which a capture line's words count from (SPEC:R247). */
    suspend fun personalDay(): LocalDate = lock.withLock { app().today.personalDay(localNow()) }

    /** Makes the item [line] reads as (SPEC:R247). */
    suspend fun capture(line: String, kept: Set<IntRange> = emptySet()): Captured = lock.withLock {
        val a = app()
        a.today.capture(readCapture(line, a.today.personalDay(localNow()), kept, a.settings.dayStart()))
    }

    /** Today's habits under the energy filter in force (SPEC:R251, R223), for Habits and Today's Routines zone. */
    suspend fun habitsDay(): HabitsDay = lock.withLock {
        val a = app()
        val day = a.today.personalDay(localNow())
        a.habits.day(day, a.settings.get(Settings.HABIT_ENERGY_FILTER).on(day))
    }

    /** Sets the energy filter to [level] for the personal day it is now (SPEC:R223). */
    suspend fun setEnergyFilter(level: Energy) = lock.withLock {
        val a = app()
        a.settings.set(Settings.HABIT_ENERGY_FILTER, EnergyFilter.set(level, a.today.personalDay(localNow())))
    }

    /** Logs [line]'s occurrence now (SPEC:R251). */
    suspend fun logHabit(line: HabitLine): String = lock.withLock { app().habits.log(line.habitId, localNow(), occurrence = line.occurrence) }

    /** Takes back [line]'s Log, as Undo or a tap on a done row does (SPEC:R251). */
    suspend fun unlogHabit(line: HabitLine): Boolean = lock.withLock { app().habits.unlog(line.habitId, line.occurrence, line.timed, line.moved) }

    /** The ifs a new habit can take (SPEC:R221): every if live habits are steps of, then the empty ones. */
    suspend fun habitIfs(): List<HabitIf> = lock.withLock { app().habits.ifs() }

    /** Deletes the empty if [id] forever (SPEC:R221), after its question; false when a habit is its step or it is gone. */
    suspend fun deleteIf(id: String): Boolean = lock.withLock { app().habits.deleteIf(id) }

    /**
     * Makes a habit from the New habit sheet (SPEC:R251), starting on the personal day it is now. A routine whose
     * window would miss it asks first (SPEC:R242): [NewHabitResult.Asks] carries the consent to make it anyway.
     */
    suspend fun createHabit(title: String, takes: IfChoice?, times: HabitTimes, energy: Energy, consent: LeaveConsent? = null): NewHabitResult = lock.withLock {
        val a = app()
        val (at, rule) = times.schedule()
        try {
            NewHabitResult.Made(a.habits.create(title.trim(), a.today.personalDay(localNow()), at = at, recurrence = rule, energy = energy, takes = takes, consent = consent))
        } catch (asked: StepsWouldLeave) {
            NewHabitResult.Asks(asked.leaving, asked.consent)
        }
    }

    /** Deletes habit [id] to the Trash, as Undo of its making does. */
    suspend fun deleteHabit(id: String) = lock.withLock { app().items.delete(id) }

    /** Settings › Labels (SPEC:R254): every live label in its order, with what carries it. */
    suspend fun labelSummaries(): List<LabelSummary> = lock.withLock {
        val a = app()
        a.labels.labels().map { LabelSummary(it, a.labels.carriers(it.id)) }
    }

    /** Renames label [id]; false, and nothing changed, when [name] is blank or another label has it (R112). */
    suspend fun renameLabel(id: String, name: String): Boolean = lock.withLock {
        val a = app()
        a.labels.nameFree(name, except = id).also { if (it) a.labels.rename(id, name) }
    }

    /** Gives label [id] the colour [argb] (SPEC:R252). */
    suspend fun recolorLabel(id: String, argb: Long) = lock.withLock { app().labels.recolor(id, argb) }

    /** Moves label [id] just before [before], or last (SPEC:R254). */
    suspend fun moveLabel(id: String, before: String?) = lock.withLock { app().labels.move(id, before) }

    /** Deletes label [id] to the Trash, off what carried it (R116). */
    suspend fun deleteLabel(id: String) = lock.withLock { app().labels.delete(id) }

    /** Undo of a label's deletion: back on what carried it; false when its name was taken since (R112). */
    suspend fun restoreLabel(id: String): Boolean = lock.withLock {
        val a = app()
        a.trash.list().firstOrNull { it.kind == TrashKind.LABEL && it.id == id }?.let { a.trash.restore(it) } ?: false
    }

    /** The Trash, every kind (SPEC:R253). */
    suspend fun trash(): List<Trashed> = lock.withLock { app().trash.list() }

    /** Restores [entries]; returns those refused (a label whose name was taken since). */
    suspend fun restoreFromTrash(entries: List<Trashed>): List<Trashed> = lock.withLock { entries.filterNot { app().trash.restore(it) } }

    /** Deletes [entries] forever; how many went (one may already have gone with another). */
    suspend fun deleteForever(entries: List<Trashed>): Int = lock.withLock { entries.count { app().trash.purge(it) } }

    /** Empty Trash: deletes forever what the Trash showed, [shown] (SPEC:R253). */
    suspend fun emptyTrash(shown: List<Trashed>): Int = lock.withLock { app().trash.empty(shown) }

    /** Snoozes the [firing] of [reminderId] that just rang until [until]; the snooze syncs (SPEC:R57). */
    suspend fun snooze(reminderId: String, firing: LocalDateTime, until: LocalDateTime) = lock.withLock {
        app().reminders.snooze(reminderId, firing, until)
    }

    fun close() = db.close()

    companion object {
        /** Opens the app's data layer, recovering a corrupt database (SPEC:R13). Blocks; call it off the main thread. */
        fun open(context: Context): AndroidDataLayer {
            val app = context.applicationContext
            return AndroidDataLayer(
                androidDeviceFiles(app),
                openFactotumDatabase(app),
                KeystoreSecretStore(File(app.noBackupFilesDir, SECRETS_FOLDER)),
                AndroidImageScaler(),
                openFolder = { tree -> SafSyncFolder(ContractDocuments(app.contentResolver, Uri.parse(tree))) },
            )
        }
    }
}
