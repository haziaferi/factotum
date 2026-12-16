package com.hazia.factotum.data

import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.backup.BackupCheck
import com.hazia.factotum.data.backup.BackupCipher
import com.hazia.factotum.data.backup.BackupOutcome
import com.hazia.factotum.data.backup.Backups
import com.hazia.factotum.data.sync.SyncFolder

/**
 * The folder before one is chosen. Nothing reads or writes it: a pass syncs only once a folder is
 * chosen, and builds the data layer again over that folder. Any call means a sync ran without a
 * folder, which would lose what it exported, so it throws.
 */
internal object NoSyncFolder : SyncFolder {
    private fun none(): Nothing = error("no sync folder chosen")
    override fun list(dir: String) = none()
    override fun size(path: String) = none()
    override fun read(path: String) = none()
    override fun start(path: String, count: Int) = none()
    override fun replace(path: String, bytes: ByteArray) = none()
    override fun delete(path: String) = none()
}

/** What a shell keeps of one device's data layer, so a pass can build it again under a new id (SPEC:R37). */
internal interface DeviceCore {
    /** This device's id, as its id file holds it now. */
    val device: String

    /** The last check for a due backup: one for as long as the app runs, as each pass builds the data layer anew (SPEC:R216). */
    val backupCheck: BackupCheck

    /** The data layer over [folder] for [device]. */
    suspend fun build(folder: SyncFolder): Factotum

    /** Writes a new id in place of [device] and returns it (SPEC:R37). */
    fun renewDevice(): String
}

/** Why a pass did not sync: the folder the device keeps could not be read or written. */
data class FolderUnavailable(val folder: String, val reason: String)

/**
 * What a pass did. [folder] is null when none is chosen; [changed] counts the rows its import
 * changed; [renewed] says the device took a new id; [unavailable] says the sync folder could not be
 * reached, and the pass then exported nothing; [backup] is what `backupIfDue` did, or null when the
 * backup folder could not be reached.
 */
data class PassReport(
    val device: String,
    val folder: String?,
    val changed: Int,
    val renewed: Boolean,
    val unavailable: FolderUnavailable?,
    val backup: BackupOutcome?,
    val backupUnavailable: FolderUnavailable?,
)

/**
 * The phone's sync pass (SPEC:R45, R37, R216), run at start and on each return to the app: when a
 * sync folder is chosen, take a new id while one is owed, import, take one again if the import found
 * a clone, export; then make a backup when one is due. [openFolder] opens a folder as the device keeps
 * it (a SAF tree URI on Android). A folder that cannot be reached stops only its own half: an
 * unreachable sync folder still lets the backup run, and the other way round. Returns the data layer
 * last built, over the sync folder when one was reached, for the screens to use.
 */
internal suspend fun devicePass(
    core: DeviceCore,
    openFolder: (String) -> SyncFolder,
    newCipher: () -> BackupCipher,
    wallMillis: () -> Long,
): Pair<Factotum, PassReport> {
    var app = core.build(NoSyncFolder)
    val path = app.settings.get(Settings.SYNC_FOLDER).ifEmpty { null }
    var changed = 0
    var renewed = false
    var unavailable: FolderUnavailable? = null
    if (path != null) {
        try {
            val folder = openFolder(path)
            app = core.build(folder)
            suspend fun renewIfOwed() {
                if (!app.newIdOwed()) return
                core.renewDevice()
                app = core.build(folder)
                renewed = true
            }
            // A debt left by a pass that stopped before its new id is paid before anything is read (SPEC:R37).
            renewIfOwed()
            changed = app.import().changed
            renewIfOwed()
            // After a new id this export is a snapshot of everything the device holds (SPEC:R37).
            app.export()
        } catch (e: Exception) {
            if (!e.isUnreachableFolder()) throw e
            unavailable = FolderUnavailable(path, e.message ?: e::class.simpleName.orEmpty())
            app = core.build(NoSyncFolder)
        }
    }
    val backupFolder = app.settings.get(Settings.BACKUP_FOLDER)
    var backup: BackupOutcome? = null
    var backupUnavailable: FolderUnavailable? = null
    try {
        backup = Backups(app, core.device, openFolder, newCipher, wallMillis, core.backupCheck).backupIfDue()
    } catch (e: Exception) {
        if (!e.isUnreachableFolder()) throw e
        backupUnavailable = FolderUnavailable(backupFolder, e.message ?: e::class.simpleName.orEmpty())
    }
    return app to PassReport(core.device, path, changed, renewed, unavailable, backup, backupUnavailable)
}

/**
 * A folder that is gone or no longer granted: the shell's folder throws an I/O error (a SAF folder
 * deleted, a drive unplugged) or a security error (a SAF grant revoked). Anything else is a defect,
 * and is thrown on.
 */
internal expect fun Exception.isUnreachableFolder(): Boolean
