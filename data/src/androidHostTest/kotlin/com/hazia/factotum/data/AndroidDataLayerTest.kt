package com.hazia.factotum.data

import androidx.room.Room
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.core.sync.HybridClock
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.core.sync.Ulid
import com.hazia.factotum.data.backup.BackupCheck
import com.hazia.factotum.data.backup.BackupOutcome
import com.hazia.factotum.data.backup.Backups
import com.hazia.factotum.data.backup.PassphraseCipher
import com.hazia.factotum.data.backup.RestoreOutcome
import com.hazia.factotum.data.image.DirectoryBlobStore
import com.hazia.factotum.data.item.Answer
import com.hazia.factotum.data.item.Captured
import com.hazia.factotum.data.item.Clash
import kotlinx.datetime.LocalDateTime
import com.hazia.factotum.data.settings.SETTING
import com.hazia.factotum.data.settings.VALUE
import com.hazia.factotum.data.sync.DirectorySyncFolder
import com.hazia.factotum.data.sync.FolderLayout
import com.hazia.factotum.data.sync.RecordCodec
import com.hazia.factotum.data.sync.RowRecord
import com.hazia.factotum.data.sync.SyncFolder
import kotlin.test.assertIs
import kotlinx.datetime.LocalTime
import com.hazia.factotum.data.image.AndroidImageScaler
import com.hazia.factotum.data.settings.KeystoreSecretStore
import com.hazia.factotum.data.settings.SecretSeal
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** AES-GCM under a key in memory: Robolectric has no Android Keystore, which the device test covers. */
private class MemorySeal : SecretSeal {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    override fun seal(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        return c.iv + c.doFinal(plain)
    }
    override fun open(sealed: ByteArray): ByteArray? = runCatching {
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 0, 12)) }
            .doFinal(sealed, 12, sealed.size - 12)
    }.getOrNull()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AndroidDataLayerTest {

    private val context = RuntimeEnvironment.getApplication()
    private val opened = mutableListOf<AndroidDataLayer>()

    private fun open(): AndroidDataLayer {
        val files = androidDeviceFiles(context)
        val layer = AndroidDataLayer(
            files, openFactotumDatabase(context),
            KeystoreSecretStore(File(context.noBackupFilesDir, SECRETS_FOLDER), MemorySeal()),
            AndroidImageScaler(), openFolder = { error("no folder in these tests") },
        )
        return layer.also { opened += it }
    }

    @After
    fun closeAll() = opened.forEach { it.close() }

    /**
     * SPEC:R204, R212, R32: the database in the app's database folder, and the device-id file and the
     * pictures in the app's files, the `file` domain the backup rules exclude the id from.
     */
    @Test
    fun theDatabaseTheDeviceIdAndThePicturesSitWhereR204AndR212PlaceThem() {
        val files = androidDeviceFiles(context)

        assertEquals(context.getDatabasePath("factotum.db"), files.database)
        assertEquals(File(context.filesDir, "device-id"), files.deviceId)
        assertEquals(File(context.filesDir, "pictures"), files.pictures)
    }

    /** SPEC:R32: the device keeps one identity across starts, written to its own file at the first. */
    @Test
    fun theDeviceIdIsMadeAtTheFirstStartAndKeptAtEveryLaterOne() {
        val first = open()
        val id = first.device
        first.close()
        opened.clear()

        assertTrue(Ulid.isValid(id))
        assertEquals(id, File(context.filesDir, DEVICE_ID_FILE).readText().trim())
        assertEquals(id, open().device)
    }

    /** SPEC:R37: a new id replaces the file's, and the next start reads the new one. */
    @Test
    fun aRenewedIdIsTheOneTheNextStartReads() = runBlocking {
        val layer = open()
        val old = layer.device
        val new = layer.renewDevice()
        layer.close()
        opened.clear()

        assertNotEquals(old, new)
        assertEquals(new, open().device)
    }

    /** SPEC:R37, R25: after a new id, the next write is stamped with it, by the one clock, after the writes before it. */
    @Test
    fun aWriteAfterANewIdIsStampedWithTheNewIdAfterTheLastWrite() = runBlocking {
        val layer = open()
        layer.set(Settings.DAY_START, LocalTime(4, 0))
        val before = layer.settingStamp()
        val new = layer.renewDevice()
        layer.set(Settings.DAY_START, LocalTime(5, 0))
        val after = layer.settingStamp()

        assertEquals(new, after.device)
        assertTrue(after.hlc > before.hlc, "the clock went back: ${before.hlc} then ${after.hlc}")
    }

    private suspend fun AndroidDataLayer.settingStamp(): Stamp =
        db.syncedTables().getValue(SETTING).all().single { it.id == "setting:day_start" }.groups.values.single().stamp

    /** SPEC:R118: a DEVICE_STATE value is kept on the device across starts. */
    @Test
    fun aDeviceStateValueIsKeptAcrossStarts() = runBlocking {
        val layer = open()
        layer.set(Settings.SYNC_FOLDER, "content://com.android.externalstorage.documents/tree/primary%3ASync")
        layer.close()
        opened.clear()

        assertEquals("content://com.android.externalstorage.documents/tree/primary%3ASync", open().get(Settings.SYNC_FOLDER))
    }

    /** SPEC:R118, R121: a SECRET reaches the secret store sealed, never the database nor its file in the clear. */
    @Test
    fun aSecretIsKeptSealedAndReadBack() = runBlocking {
        val layer = open()
        layer.set(Settings.BACKUP_PASSPHRASE, "correct horse battery staple")

        assertEquals("correct horse battery staple", layer.get(Settings.BACKUP_PASSPHRASE))
        val file = File(File(context.noBackupFilesDir, SECRETS_FOLDER), "backup_passphrase")
        assertFalse("correct horse" in file.readBytes().decodeToString())
        // The database file, and the write-ahead log a fresh write sits in before a checkpoint.
        val db = context.getDatabasePath("factotum.db")
        val files = listOf(db, File(db.path + "-wal"), File(db.path + "-shm")).filter { it.exists() }
        assertTrue(files.size > 1, "no write-ahead log beside ${db.name}: ${files.map { it.name }}")
        for (f in files) assertFalse("correct horse" in f.readBytes().decodeToString(), "the secret is in ${f.name}")
    }

    /**
     * SPEC:R219, R218: the layer restores a backup from its backup folder, opened with this device's passphrase, or,
     * when that does not open it, with the one given, which it does not keep.
     */
    @Test
    fun aBackupRestoresThroughTheLayerWithThisDevicesPassphraseOrTheOneGiven() = runBlocking {
        val folder = File(context.cacheDir, "backups").apply { deleteRecursively(); mkdirs() }
        val layer = AndroidDataLayer(
            androidDeviceFiles(context), openFactotumDatabase(context),
            KeystoreSecretStore(File(context.noBackupFilesDir, SECRETS_FOLDER), MemorySeal()),
            AndroidImageScaler(), openFolder = { DirectorySyncFolder(File(it)) }, newCipher = { PassphraseCipher(iterations = 1_000) },
        ).also { opened += it }
        layer.chooseBackupFolder(folder.path)
        layer.setBackupPassphrase("correct horse")
        layer.set(Settings.DAY_START, LocalTime(5, 0))
        val path = File(assertIs<BackupOutcome.Made>(layer.backUpNow()).path).name

        assertIs<RestoreOutcome.Restored>(layer.restoreBackup(path))
        // This device's passphrase gone, as after a cleared Keystore: the file opens only with the one given.
        layer.set(Settings.BACKUP_PASSPHRASE, "")
        assertEquals(RestoreOutcome.NeedsPassphrase, layer.restoreBackup(path))
        assertEquals(RestoreOutcome.NeedsPassphrase, layer.restoreBackup(path, "wrong horse"))
        assertIs<RestoreOutcome.Restored>(layer.restoreBackup(path, "correct horse"))
        assertFalse(layer.hasBackupPassphrase())
        assertEquals(RestoreOutcome.NotABackup, layer.restoreBackup("no-such-file.fbak"))
    }

    /** A layer over plain folders, with the wall clock [now]: a test's sync and backup folders. */
    private fun openOverFolders(openFolder: (String) -> SyncFolder = { DirectorySyncFolder(File(it)) }, now: () -> Long): AndroidDataLayer = AndroidDataLayer(
        androidDeviceFiles(context), openFactotumDatabase(context),
        KeystoreSecretStore(File(context.noBackupFilesDir, SECRETS_FOLDER), MemorySeal()),
        AndroidImageScaler(), openFolder = openFolder, newCipher = { PassphraseCipher(iterations = 1_000) }, wallMillis = now,
    ).also { opened += it }

    /** SPEC:R216: the layer keeps the last backup check from one pass to the next, so a change made within the hour waits for it. */
    @Test
    fun theLayerKeepsTheLastBackupCheckFromOnePassToTheNext() = runBlocking {
        val folder = File(context.cacheDir, "backups").apply { deleteRecursively(); mkdirs() }
        var wall = 1_796_000_000_000L
        val layer = openOverFolders { wall }
        layer.chooseBackupFolder(folder.path)
        layer.setBackupPassphrase("correct horse")
        assertIs<BackupOutcome.Made>(layer.syncPass().backup)
        wall += Backups.DAY_MILLIS
        assertEquals(BackupOutcome.Unchanged, layer.syncPass().backup)

        layer.set(Settings.DAY_START, LocalTime(5, 0))

        assertEquals(BackupOutcome.Unchanged, layer.syncPass().backup, "looked again within the hour")
        wall += Backups.RECHECK_MILLIS
        assertIs<BackupOutcome.Made>(layer.syncPass().backup)
        Unit
    }

    /**
     * SPEC:R25: a pass that stops after merging a peer's change, by an error no unreachable folder makes, leaves no
     * older clock behind: the next change here is stamped after the peer's, whose clock ran ten minutes ahead.
     */
    @Test
    fun aChangeAfterAPassThatStoppedIsStampedAfterWhatItMerged_SPEC_R25() = runBlocking {
        val sync = File(context.cacheDir, "sync").apply { deleteRecursively(); mkdirs() }
        val wall = 1_796_000_000_000L
        val stopping = { path: String ->
            object : SyncFolder by DirectorySyncFolder(File(path)) {
                override fun replace(path: String, bytes: ByteArray) = throw IllegalStateException("stopped at the export")
            }
        }
        val layer = openOverFolders(stopping) { wall }
        layer.chooseSyncFolder(sync.path)
        layer.set(Settings.DAY_START, LocalTime(4, 0))
        val row = layer.db.syncedTables().getValue(SETTING).all().single { it.id == "setting:day_start" }
        val ahead = Stamp(wall + 10 * 60_000, "peer")
        val theirs = row.copy(groups = row.groups.mapValues { (_, g) -> g.copy(stamp = ahead, values = g.values + (VALUE to "05:00")) })
        DirectorySyncFolder(sync).replace(FolderLayout.segment("peer", 0), "${RecordCodec.encode(RowRecord(theirs))}\n".encodeToByteArray())

        assertFailsWith<IllegalStateException> { layer.syncPass() }
        assertEquals(LocalTime(5, 0), layer.get(Settings.DAY_START))
        layer.set(Settings.DAY_START, LocalTime(6, 0))

        assertTrue(layer.settingStamp() > ahead, "stamped ${layer.settingStamp()}, before the $ahead it replaces")
    }

    private class Restored(val layer: AndroidDataLayer, val now: () -> Long, val trip: String, val hotel: String)

    /**
     * This phone writes a page, a peer takes it from the sync folder (and writes nothing there), the
     * phone adds a block, then deletes the page forever; the peer renames it after that and backs up,
     * and the phone restores that backup. The page comes back, and its block is in the phone's own
     * files only.
     */
    private suspend fun restoreTakingBackAPurgeOverABlockOnlyOwnFilesHold(): Restored {
        val sync = File(context.cacheDir, "sync").apply { deleteRecursively(); mkdirs() }
        val backups = File(context.cacheDir, "backups").apply { deleteRecursively(); mkdirs() }
        var wall = 1_796_000_000_000L
        val now = { wall }
        val layer = openOverFolders(now = now)
        layer.chooseSyncFolder(sync.path)
        val a = layer.build(DirectorySyncFolder(sync))
        val trip = a.pages.create("Trip")
        layer.syncPass()

        val peerDb = openDatabase(
            context.getDatabasePath("peer.db").apply { delete() },
            { Room.databaseBuilder<FactotumDatabase>(context, "peer.db") }, KeepFileOnCorruptionDriver(),
        ).database
        try {
            val peer = Factotum(
                peerDb, DirectorySyncFolder(sync), "peer", HybridClock("peer", now),
                KeystoreSecretStore(File(context.noBackupFilesDir, "peer-secrets"), MemorySeal()),
                DirectoryBlobStore(File(context.cacheDir, "peer-pictures")), AndroidImageScaler(),
                { Ulid.next(wall) }, now, { LocalDateTime(2026, 12, 14, 12, 0) },
            )
            peer.import()
            wall += 1_000
            val hotel = a.pages.addBlock(trip, content = "Hotel")
            // In the phone's own files before the purge: a purge leaves a row it took out of the next export.
            layer.syncPass()
            wall += 1_000
            a.pages.trash(trip)
            wall += 1_000
            a.pages.purge(trip)
            layer.syncPass()
            wall += 1_000
            peer.pages.rename(trip, "Trip to Rome")
            val peerBackups = Backups(peer, "peer", { DirectorySyncFolder(File(it)) }, { PassphraseCipher(iterations = 1_000) }, now, BackupCheck())
            peerBackups.chooseFolder(backups.path)
            peerBackups.setPassphrase("correct horse")
            val path = File(assertIs<BackupOutcome.Made>(peerBackups.export()).path).name

            layer.chooseBackupFolder(backups.path)
            layer.setBackupPassphrase("correct horse")
            assertIs<RestoreOutcome.Restored>(layer.restoreBackup(path))
            val held = layer.build(NoSyncFolder).pages
            check(held.page(trip)?.title == "Trip to Rome" && held.outline(trip).isEmpty()) {
                "the restore did not take the purge back, or the block came back without the read again"
            }
            return Restored(layer, now, trip, hotel)
        } finally {
            peerDb.close()
        }
    }

    /**
     * SPEC:R219, R28: the pass the phone runs after a restore builds the data layer anew; the read of
     * every file, its own too, that a restore taking back a purge owes is still done there.
     */
    @Test
    fun aPassAfterARestoreTakingBackAPurgeReadsThePhonesOwnFilesAgain_SPEC_R28() = runBlocking {
        val r = restoreTakingBackAPurgeOverABlockOnlyOwnFilesHold()

        r.layer.syncPass()

        assertEquals(listOf(r.hotel), r.layer.build(NoSyncFolder).pages.outline(r.trip).map { it.id }, "the pass lost the read again")
    }

    /** SPEC:R219, R28: the app killed after the restore, before its pass: the next start's pass still reads its own files again. */
    @Test
    fun aRestoreTakingBackAPurgeKilledBeforeItsPassReadsOwnFilesAgainAtTheNextStart_SPEC_R28() = runBlocking {
        val r = restoreTakingBackAPurgeOverABlockOnlyOwnFilesHold()
        r.layer.close()
        opened.remove(r.layer)

        val started = openOverFolders(now = r.now)
        started.syncPass()

        assertEquals(listOf(r.hotel), started.build(NoSyncFolder).pages.outline(r.trip).map { it.id }, "the kill lost the read again")
    }

    /** SPEC:R260: a question settled already is answered by nothing. */
    @Test
    fun anAnswerToNoQuestionChangesNothing_SPEC_R260() = runBlocking {
        val layer = openOverFolders { System.currentTimeMillis() }
        val id = (layer.capture("call the bank") as Captured.Made).itemId
        assertEquals(emptyList(), layer.clashes())
        assertFalse(layer.answerClash(Clash("item:$id", "call the bank", null, "", "", true, ""), Answer.KEEP_BOTH))
        assertEquals(1, layer.today().agenda.open.size)
    }

    /** SPEC:R259: an item's notes as its page writes and reads them; an item in the Trash takes none. */
    @Test
    fun anItemsNotesAreChangedFromItsPage_SPEC_R259() = runBlocking {
        val layer = openOverFolders { System.currentTimeMillis() }
        val id = (layer.capture("call the bank") as Captured.Made).itemId
        assertTrue(layer.setNotes(id, " Ask for Ms Rossi\nBring the form "))
        assertEquals("Ask for Ms Rossi\nBring the form", layer.item(id)?.notes)
        assertTrue(layer.setNotes(id, ""))
        assertNull(layer.item(id)?.notes)
        layer.deleteItem(id)
        assertFalse(layer.setNotes(id, "too late"), "an item in the Trash took notes")
    }

    /** SPEC:R258: what an item's page writes, read back as Today shows it. */
    @Test
    fun anItemsTitleAndLabelAreChangedFromItsPage_SPEC_R258() = runBlocking {
        val layer = openOverFolders { System.currentTimeMillis() }
        val id = (layer.capture("buy milk") as Captured.Made).itemId
        suspend fun row() = layer.today().agenda.open.single { it.itemId == id }

        assertTrue(layer.renameItem(id, "  Buy oat milk "))
        assertEquals("Buy oat milk", row().title)
        assertFalse(layer.renameItem(id, "   "), "a blank title was taken")
        assertEquals("Buy oat milk", row().title)

        val home = layer.labelNamed("Home")
        assertEquals(home, layer.labelNamed(" home"), "a second label of one name")
        assertEquals(listOf("Home"), layer.labels().map { it.name })
        layer.labelItem(id, home)
        assertEquals("Home", row().label?.name)
        layer.labelItem(id, layer.labelNamed("Errands"))
        assertEquals("Errands", row().label?.name)
        layer.labelItem(id, null)
        assertNull(row().label)

        layer.deleteItem(id)
        assertFalse(layer.renameItem(id, "Back again"), "an item in the Trash was renamed")
        assertNull(layer.item(id), "a rename brought a deleted item back")
    }

    @Test
    fun aSecretSetToNoneIsRemovedAndASealThatNoLongerOpensReadsAsNone() {
        val dir = File(context.noBackupFilesDir, "secrets-test")
        val store = KeystoreSecretStore(dir, MemorySeal())
        store.put("ai_key", "k")
        store.put("ai_key", null)
        assertFalse(File(dir, "ai_key").exists())

        store.put("ai_key", "k")
        // Another key: as after the Keystore lost the app's key.
        assertNull(KeystoreSecretStore(dir, MemorySeal()).get("ai_key"))
        assertContentEquals(emptyList(), dir.list()!!.filter { it.startsWith(".tmp-") })
    }
}
