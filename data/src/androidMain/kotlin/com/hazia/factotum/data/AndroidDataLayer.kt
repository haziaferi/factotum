package com.hazia.factotum.data

import android.content.Context
import android.net.Uri
import com.hazia.factotum.core.capture.readCapture
import com.hazia.factotum.core.settings.Setting
import com.hazia.factotum.core.schedule.Schedule
import com.hazia.factotum.data.item.Captured
import com.hazia.factotum.data.item.Item
import com.hazia.factotum.data.item.Today
import com.hazia.factotum.data.item.TodayRow
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.core.sync.Ulid
import com.hazia.factotum.data.backup.BackupCipher
import com.hazia.factotum.data.backup.BackupOutcome
import com.hazia.factotum.data.backup.Backups
import com.hazia.factotum.data.backup.PassphraseCipher
import com.hazia.factotum.data.image.AndroidImageScaler
import com.hazia.factotum.data.reminder.Alert
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.ItemReminder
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

    /** Sets the passphrase this device's backups are sealed with, once (SPEC:R218). */
    suspend fun setBackupPassphrase(passphrase: String) = lock.withLock { backups().setPassphrase(passphrase) }

    /** Whether this device's backup passphrase is set (SPEC:R218), without handing it out. */
    suspend fun hasBackupPassphrase(): Boolean = lock.withLock { app().settings.get(Settings.BACKUP_PASSPHRASE).isNotEmpty() }

    /** A manual export now (SPEC:R216): made, or what it is missing (a folder, a passphrase). */
    suspend fun backUpNow(): BackupOutcome = lock.withLock { backups().export() }

    private suspend fun backups() = Backups(app(), device, openFolder, newCipher, wallMillis)

    /** Whether a reminder is set, for asking for notifications (SPEC:R208); quick, unlike [firings]. */
    suspend fun hasReminders(): Boolean = lock.withLock { app().reminders.anySet() }

    /**
     * Each live reminder's next firing after [after] (all of them when null), with what the alarm
     * shows: the item's title and the reminder's kind (SPEC:R56, R60). Reading writes nothing (SPEC:R36).
     */
    suspend fun firings(after: LocalDateTime?): List<Ring> = lock.withLock {
        val app = app()
        app.reminders.firings(after).map { f ->
            Ring(
                f.reminderId, f.itemId, f.at, app.items.item(f.itemId)?.title.orEmpty(), app.reminders.alertOf(f.reminderId)?.kind ?: AlertKind.NOTIFICATION, f.of,
                app.reminders.snoozeOf(f.reminderId),
            )
        }
    }

    /** [itemId]'s live reminders, for its page (M1 step 3). */
    suspend fun reminders(itemId: String): List<ItemReminder> = lock.withLock { app().reminders.of(itemId) }

    /** How long a new reminder snoozes: the PERSONAL setting (SPEC:R226). */
    suspend fun snoozeLength(): Long = lock.withLock { app().settings.snoozeLength() }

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

    /** The personal day it is now (SPEC:R94), and that day's Today (SPEC:R248). */
    suspend fun today(): Today = lock.withLock {
        val today = app().today
        today.today(today.personalDay(localNow()))
    }

    /** Ticks [row] done (SPEC:R248). */
    suspend fun tick(row: TodayRow): Boolean = lock.withLock { app().today.tick(row) }

    /** Puts [row] back open, as Undo does (SPEC:R248). */
    suspend fun untick(row: TodayRow) = lock.withLock { app().today.untick(row) }

    /** The item [id], for its page in place (M1 step 2); null when it has gone. */
    suspend fun item(id: String): Item? = lock.withLock { app().items.item(id)?.takeUnless { it.deleted } }

    /** Writes a When sentence's stored form to [id] in one change (SPEC:R249); null takes its date away, for Undo. */
    suspend fun setSchedule(id: String, schedule: Schedule?) = lock.withLock { app().items.setSchedule(id, schedule) }

    /** The personal day it is now (SPEC:R94), which a capture line's words count from (SPEC:R247). */
    suspend fun personalDay(): LocalDate = lock.withLock { app().today.personalDay(localNow()) }

    /** Makes the item [line] reads as (SPEC:R247). */
    suspend fun capture(line: String, kept: Set<IntRange> = emptySet()): Captured = lock.withLock {
        val today = app().today
        today.capture(readCapture(line, today.personalDay(localNow()), kept))
    }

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
