package com.hazia.factotum.data

import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.core.sync.Ulid
import com.hazia.factotum.data.backup.BackupCheck
import com.hazia.factotum.data.backup.BackupName
import com.hazia.factotum.data.backup.BackupOutcome
import com.hazia.factotum.data.backup.Backups
import com.hazia.factotum.data.backup.PassphraseCipher
import com.hazia.factotum.data.image.DesktopImageScaler
import com.hazia.factotum.data.image.MemoryBlobStore
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.settings.MemorySecretStore
import com.hazia.factotum.data.sync.DirectorySyncFolder
import com.hazia.factotum.data.sync.SyncFolder
import com.hazia.factotum.data.sync.loadClock
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileNotFoundException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SPEC:R45, R37, R216: the phone's sync pass, over real databases and folders on the desktop. */
class DevicePassTest {

    @get:Rule val tmp = TemporaryFolder()

    private var now = 1_764_500_000_000L
    private val wall = { now }
    private val opened = mutableListOf<FactotumDatabase>()

    @After
    fun close() = opened.forEach { it.close() }

    /** One phone's data layer as `AndroidDataLayer` keeps it: a database, an id file, secrets and pictures. */
    private inner class Phone(name: String) : DeviceCore {
        val files = DeviceFiles.inFolder(File(tmp.root, name))
        val db = openFactotumDatabase(files.database).database.also { opened += it }
        val secrets = MemorySecretStore()
        val blobs = MemoryBlobStore()
        override var device = deviceId(files.deviceId, wall)
        override val backupCheck = BackupCheck()

        override suspend fun build(folder: SyncFolder) = Factotum(
            db, folder, device, db.syncDao().loadClock(device, wall), secrets, blobs, DesktopImageScaler(),
            { Ulid.next(wall()) }, wall, { LocalDateTime(2026, 11, 30, 12, 0) },
        )

        override fun renewDevice() = renewDeviceId(files.deviceId, wall).also { device = it }

        fun pass(openFolder: (String) -> SyncFolder = { DirectorySyncFolder(File(it)) }) =
            runBlocking { devicePass(this@Phone, openFolder, { PassphraseCipher(1_000) }, wall).second }

        fun write(title: String): String = runBlocking { build(NoSyncFolder).items.createTask(title) }

        fun set(folder: File) = runBlocking { build(NoSyncFolder).settings.set(Settings.SYNC_FOLDER, folder.path) }

        fun backUpTo(folder: File) = runBlocking {
            val b = Backups(build(NoSyncFolder), device, { DirectorySyncFolder(File(it)) }, { PassphraseCipher(1_000) }, wall, backupCheck)
            b.chooseFolder(folder.path)
            b.setPassphrase("correct horse")
        }

        fun items(): Set<String> = runBlocking { db.syncedTables().getValue(ITEM).all().map { it.id }.toSet() }
    }

    /** SPEC:R45: before a folder is chosen, a pass touches no folder (`NoSyncFolder` throws on any use) and syncs nothing. */
    @Test
    fun aPassWithNoFolderChosenSyncsNothing() {
        val a = Phone("A")
        a.write("kept")

        val report = a.pass()

        assertNull(report.folder)
        assertEquals(0, report.changed)
        assertNull(report.unavailable)
        assertEquals(BackupOutcome.NoFolder, report.backup)
    }

    /** SPEC:R45: a task written on one phone before its pass reaches another phone at that one's pass. */
    @Test
    fun aTaskWrittenOnOnePhoneReachesAnotherThroughTheFolder() {
        val folder = tmp.newFolder("sync")
        val a = Phone("A")
        val b = Phone("B")
        a.set(folder)
        b.set(folder)
        val task = a.write("buy bread")

        a.pass()
        val report = b.pass()

        assertEquals(folder.path, report.folder)
        assertEquals(1, report.changed)
        assertEquals(setOf(task), b.items())
    }

    /** SPEC:R37: a clone's conflict copy in this phone's own folder makes the pass take a new id and publish everything under it. */
    @Test
    fun aClonedIdFoundByTheImportIsRenewedAndEverythingPublishedUnderTheNewOne() {
        val folder = tmp.newFolder("sync")
        val cloneFolder = tmp.newFolder("syncClone")
        val a = Phone("A")
        a.set(folder)
        a.pass()
        val old = a.device
        // A phone restored from a copy of A's files: the same id.
        a.files.deviceId.copyTo(File(tmp.root, "clone/$DEVICE_ID_FILE"))
        val clone = Phone("clone")
        assertEquals(old, clone.device)
        clone.set(cloneFolder)
        val mine = a.write("mine")
        clone.write("theirs")
        a.pass()
        clone.pass()
        for (f in File(cloneFolder, "devices/$old").listFiles()!!) {
            f.copyTo(File(folder, "devices/$old/${f.nameWithoutExtension}.sync-conflict-20261130-120000-CLONE77.jsonl"))
        }

        val report = a.pass()

        assertTrue(report.renewed)
        assertNotEquals(old, report.device)
        assertEquals(report.device, a.files.deviceId.readText().trim())
        // A new phone reading only the new id's files gets everything A holds, its own task included.
        val b = Phone("B")
        File(folder, "devices/$old").deleteRecursively()
        b.set(folder)
        b.pass()
        assertTrue(mine in b.items())
    }

    /** SPEC:R216: the pass makes a backup when one is due, and not again the same day. */
    @Test
    fun aPassMakesABackupWhenOneIsDueAndNotAgainTheSameDay() {
        val a = Phone("A")
        val backups = tmp.newFolder("backups")
        a.backUpTo(backups)
        a.write("something to back up")

        val first = a.pass()
        now += 60_000
        val second = a.pass()

        assertIs<BackupOutcome.Made>(first.backup)
        assertEquals(BackupOutcome.NotDue, second.backup)
        assertEquals(1, backups.list()!!.count { BackupName.parse(it) != null })
    }

    /**
     * SPEC:R216: a pass that finds nothing changed reads the whole database, so the passes of the next
     * hour do not look again, though each builds the data layer anew: a change made in that hour is
     * backed up after it. Another backup folder is looked at at once.
     */
    @Test
    fun aPassWithinTheHourOfOneThatFoundNothingChangedDoesNotLookAgain() {
        val a = Phone("A")
        val backups = tmp.newFolder("backups")
        val other = tmp.newFolder("other")
        a.write("backed up")
        for (folder in listOf(other, backups)) {
            a.backUpTo(folder)
            assertIs<BackupOutcome.Made>(a.pass().backup)
        }
        now += Backups.DAY_MILLIS
        assertEquals(BackupOutcome.Unchanged, a.pass().backup)

        a.write("written within the hour")
        now += Backups.RECHECK_MILLIS - 1
        assertEquals(BackupOutcome.Unchanged, a.pass().backup, "looked again within the hour")

        a.backUpTo(other)
        assertIs<BackupOutcome.Made>(a.pass().backup, "another folder waited")
        a.backUpTo(backups)
        now += 1
        assertIs<BackupOutcome.Made>(a.pass().backup, "the change was not backed up after the hour")
    }

    /** A sync folder that is gone or no longer granted stops only the sync: the backup still runs, and nothing throws. */
    @Test
    fun anUnreachableSyncFolderIsReportedAndTheBackupStillRuns() {
        val folder = tmp.newFolder("sync")
        val a = Phone("A")
        a.set(folder)
        a.backUpTo(tmp.newFolder("backups"))
        a.write("something to back up")

        val report = a.pass { path ->
            if (path == folder.path) throw FileNotFoundException("the grant was revoked") else DirectorySyncFolder(File(path))
        }

        assertEquals(folder.path, assertNotNull(report.unavailable).folder)
        assertIs<BackupOutcome.Made>(report.backup)
        assertFalse(File(folder, "devices").exists())
    }
}
