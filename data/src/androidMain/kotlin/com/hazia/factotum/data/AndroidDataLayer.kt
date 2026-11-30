package com.hazia.factotum.data

import android.content.Context
import com.hazia.factotum.core.settings.Setting
import com.hazia.factotum.core.sync.Ulid
import com.hazia.factotum.data.image.AndroidImageScaler
import com.hazia.factotum.data.image.DirectoryBlobStore
import com.hazia.factotum.data.image.ImageScaler
import com.hazia.factotum.data.settings.KeystoreSecretStore
import com.hazia.factotum.data.settings.SecretStore
import com.hazia.factotum.data.sync.SyncFolder
import com.hazia.factotum.data.sync.loadClock
import com.hazia.factotum.data.time.localNow
import kotlinx.coroutines.sync.Mutex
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
 * The folder before one is chosen. Nothing reads or writes it: the app syncs only once a folder is
 * chosen, and then builds its data layer again over that folder. Any call means a sync ran without a
 * folder, which would lose what it exported, so it throws.
 */
internal object NoSyncFolder : SyncFolder {
    private fun none(): Nothing = error("no sync folder chosen")
    override fun list(dir: String) = none()
    override fun size(path: String) = none()
    override fun read(path: String) = none()
    override fun replace(path: String, bytes: ByteArray) = none()
    override fun delete(path: String) = none()
}

/**
 * The Android app's data layer (SPEC:R33): one database, this device's id, its secrets in the
 * Keystore (SPEC:R118) and its pictures in `pictures/` (SPEC:R212), with every repository built over
 * them by [Factotum]. [open] once at start, off the main thread; the screens reach the repositories
 * through it as they are built.
 */
class AndroidDataLayer internal constructor(
    val files: DeviceFiles,
    private val opened: DatabaseOpen<FactotumDatabase>,
    internal val secrets: SecretStore,
    internal val scaler: ImageScaler,
    private val wallMillis: () -> Long,
) {
    /** This device's sync identity (SPEC:R32), read from or made in [DeviceFiles.deviceId]. */
    var device: String = deviceId(files.deviceId, wallMillis)
        private set

    /** True when a corrupt database was set aside at this open (SPEC:R13, R34). */
    val recovered: Boolean get() = opened.recovered

    internal val db: FactotumDatabase get() = opened.database

    internal val blobs = DirectoryBlobStore(files.pictures)

    /** The data layer over [folder] for this device's id; built again under a new id or a new folder (SPEC:R37). */
    internal suspend fun build(folder: SyncFolder = NoSyncFolder): Factotum = Factotum(
        db, folder, device, db.syncDao().loadClock(device, wallMillis), secrets, blobs, scaler,
        { Ulid.next(wallMillis()) }, wallMillis, ::localNow,
    )

    /**
     * One [Factotum] is current at a time, built under [lock], so one clock stamps every write and is
     * saved in order (SPEC:R25); a new id drops it, so the next write is stamped with the new id.
     */
    private val lock = Mutex()
    private var current: Factotum? = null

    /** Writes a new id for this device in place of the old one (SPEC:R37); the next call builds again under it. */
    internal suspend fun renewDevice(): String = lock.withLock {
        renewDeviceId(files.deviceId, wallMillis).also {
            device = it
            current = null
        }
    }

    private suspend fun app(): Factotum = current ?: build().also { current = it }

    /** A setting's value on this device, of any scope (SPEC:R118). */
    suspend fun <T> get(setting: Setting<T>): T = lock.withLock { app().settings.get(setting) }

    /** Sets a setting; a DEVICE_STATE value never leaves the device, a SECRET goes to the Keystore store. */
    suspend fun <T> set(setting: Setting<T>, value: T) = lock.withLock { app().settings.set(setting, value) }

    fun close() = db.close()

    companion object {
        /** Opens the app's data layer, recovering a corrupt database (SPEC:R13). Blocks; call it off the main thread. */
        fun open(context: Context, wallMillis: () -> Long = System::currentTimeMillis): AndroidDataLayer {
            val app = context.applicationContext
            return AndroidDataLayer(
                androidDeviceFiles(app),
                openFactotumDatabase(app),
                KeystoreSecretStore(File(app.noBackupFilesDir, SECRETS_FOLDER)),
                AndroidImageScaler(),
                wallMillis,
            )
        }
    }
}
