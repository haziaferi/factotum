package com.hazia.factotum.data.backup

import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.item.DETAILS
import com.hazia.factotum.data.settings.SettingEntity
import com.hazia.factotum.data.sync.FolderLayout
import com.hazia.factotum.data.sync.FolderSync
import com.hazia.factotum.data.sync.MemoryTable
import com.hazia.factotum.data.sync.SyncFolder
import com.hazia.factotum.data.sync.World
import com.hazia.factotum.data.sync.loadClock
import com.hazia.factotum.data.sync.stamp
import com.hazia.factotum.data.syncedTables
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlinx.datetime.LocalDate
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The app's own backup (R213): its folder, seal, contents, schedule and restore (R215 to R219). */
class BackupTest {

    @get:Rule val tmp = TemporaryFolder()

    private val day = Backups.DAY_MILLIS

    /** 2026-11-29T10:00:00Z. */
    private val start = 1_796_032_800_000L

    private fun <T> go(block: suspend () -> T): T = runBlocking { block() }

    private fun world(seed: Int, body: World.() -> Unit) {
        val w = World(tmp.root, seed)
        w.syncthing.now = start
        try {
            w.body()
        } finally {
            w.close()
        }
    }

    /** Each device's last check, kept across its [backups] as a shell keeps it. */
    private val checks = mutableMapOf<String, BackupCheck>()

    /** A device's backups, with the backup folder at [folder] in the Syncthing double; the cipher derives fast, as no device would. */
    private fun World.backups(d: World.Device, folder: String = "bak-${d.name}", passphrase: String? = "correct horse", cipher: () -> BackupCipher = { PassphraseCipher(iterations = 1_000) }): Backups {
        val b = Backups(d.app, d.id, { syncthing.folder(it) }, cipher, { syncthing.now }, checks.getOrPut(d.id) { BackupCheck() })
        go {
            b.chooseFolder(folder)
            passphrase?.let { b.setPassphrase(it) }
        }
        return b
    }

    private fun World.folder(d: World.Device): SyncFolder = syncthing.folder("bak-${d.name}")

    private fun body(folder: SyncFolder, path: String, passphrase: String = "correct horse"): JsonObject =
        Json.parseToJsonElement(requireNotNull(PassphraseCipher(1_000).open(passphrase, requireNotNull(folder.read(path)))).decodeToString()).jsonObject

    private fun made(outcome: BackupOutcome): String = assertIs<BackupOutcome.Made>(outcome).path

    private fun picture(color: Color): ByteArray = ByteArrayOutputStream().also {
        ImageIO.write(BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB).apply { createGraphics().apply { this.color = color; fillRect(0, 0, 8, 8); dispose() } }, "jpg", it)
    }.toByteArray()

    /** SPEC:R215: a folder that is the sync folder, sits inside it or holds it is refused, on Windows paths and SAF tree URIs alike. */
    @Test
    fun aBackupFolderThatIsSitsInOrHoldsTheSyncFolderIsRefused() = world(1) {
        assertEquals(FolderClash.SAME, folderClash("""C:\Sync""", """c:\sync\"""))
        assertEquals(FolderClash.INSIDE, folderClash("""C:\Sync\Backups""", """C:\Sync"""))
        assertEquals(FolderClash.HOLDS, folderClash("""C:\""", """C:\Sync"""))
        assertNull(folderClash("""C:\Backups""", """C:\Sync"""))
        assertNull(folderClash("""C:\SyncBackups""", """C:\Sync"""))
        val tree = "content://com.android.externalstorage.documents/tree/"
        assertEquals(FolderClash.INSIDE, folderClash("${tree}primary%3ASync%2FBackups", "${tree}primary%3ASync"))
        assertEquals(FolderClash.HOLDS, folderClash("${tree}primary%3A", "${tree}primary%3ASync"))
        assertNull(folderClash("${tree}primary%3ABackups", "${tree}primary%3ASync"))

        val a = Device("a")
        go { a.settings.set(Settings.SYNC_FOLDER, """C:\Sync""") }
        val backups = Backups(a.app, a.id, { syncthing.folder(it) }, { PassphraseCipher(1_000) }, { syncthing.now }, BackupCheck())
        for (refused in listOf("""C:\Sync""", """C:\Sync\Backups""", """C:\""")) {
            assertFailsWith<BackupFolderRefused>(refused) { go { backups.chooseFolder(refused) } }
        }
        assertEquals("", go { a.settings.get(Settings.BACKUP_FOLDER) })
        go { backups.chooseFolder("""D:\Backups""") }
        assertEquals("""D:\Backups""", go { a.settings.get(Settings.BACKUP_FOLDER) })
    }

    /** SPEC:R218: without the passphrase a backup reads as no JSON and its picture as no picture; a changed header does not open either. */
    @Test
    fun aBackupAndItsPicturesReadAsNeitherJsonNorAPictureWithoutThePassphrase() = world(2) {
        val a = Device("a")
        val page = go { a.pages.create("Garden") }
        go { a.images.insert(page, picture(Color.BLUE)) }
        val path = made(go { backups(a).export() })
        val dir = folder(a)
        val sealed = requireNotNull(dir.read(path))
        // The plain header carries only the format, the digest and the pictures' names (SPEC:R217's collection).
        assertFalse("\"records\"" in sealed.decodeToString(), "the JSON body reads in the clear")
        assertFalse("Garden" in sealed.decodeToString(), "a page's title reads in the clear")
        val pictures = dir.list(Backups.pictureDir(a.id))
        assertEquals(1, pictures.size)
        val sealedPicture = requireNotNull(dir.read(Backups.picturePath(a.id, pictures.single())))
        assertFalse(sealedPicture.take(2) == listOf(0xFF.toByte(), 0xD8.toByte()), "the picture is a JPEG in the clear")

        val cipher = PassphraseCipher(1_000)
        assertNull(cipher.open("wrong horse", sealed))
        assertNotNull(cipher.open("correct horse", sealed))
        val at = 5 + 4 + 16 + 12 + 4 + 2
        assertNull(cipher.open("correct horse", sealed.copyOf().also { it[at] = (it[at] + 1).toByte() }), "a changed header opens")
        assertEquals(600_000, PassphraseCipher.ITERATIONS)
    }

    /** SPEC:R218: a restore opens with this device's passphrase and asks only when that fails. */
    @Test
    fun aRestoreTriesThisDevicesPassphraseFirstAndAsksOnlyWhenItFails() = world(3) {
        val a = Device("a")
        go { a.create() }
        val path = made(go { backups(a).export() })
        val b = Device("b")
        val c = Device("c")
        // Both read a's folder, as Syncthing-fork would put it on each.
        val sameHere = backups(b, folder = "bak-a")
        assertIs<RestoreOutcome.Restored>(go { sameHere.restore(path) })
        val otherHere = backups(c, folder = "bak-a", passphrase = "another horse")
        assertEquals(RestoreOutcome.NeedsPassphrase, go { otherHere.restore(path) })
        assertIs<RestoreOutcome.Restored>(go { otherHere.restore(path, passphrase = "correct horse") })
    }

    /** SPEC:R217: every synced row with its stamps, the purge registry and the settings part; no DEVICE_STATE, no secret, no local table. */
    @Test
    fun aBackupHoldsEverySyncedRowThePurgesAndTheSettingsPartAndNothingOfTheDevicesOwn() = world(4) {
        val a = Device("a")
        val kept = a.create()
        val purged = a.create()
        a.purge(purged)
        go {
            a.settings.set(Settings.DAY_START, kotlinx.datetime.LocalTime(5, 0))
            a.settings.set(Settings.SHOW_REMINDERS_ON_DAY, true)
            a.settings.set(Settings.WINDOW_FRAME, "10,10,800,600")
            a.settings.set(Settings.AI_KEY, "sk-not-in-any-backup")
            a.pages.create("A page with History").also { a.pages.rename(it, "Renamed") }
        }
        val path = made(go { backups(a).export() })
        val body = body(folder(a), path)
        val records = body.getValue("records").jsonArray.map { it.jsonObject }
        val rows = records.filter { "t" in it }
        val item = rows.single { it["id"]!!.jsonPrimitive.content == kept }
        assertEquals(a.rows().getValue(kept).groups.getValue(DETAILS).stamp.hlc, item["g"]!!.jsonObject[DETAILS]!!.jsonObject["h"]!!.jsonPrimitive.content.toLong())
        assertTrue(records.any { it["p"]?.jsonPrimitive?.content == purged }, "the purge is not in the backup")
        assertTrue(rows.any { it["id"]!!.jsonPrimitive.content == "setting:day_start" }, "a PERSONAL setting is not in the backup")
        assertEquals("true", body.getValue("device_prefs").jsonObject["show_reminders_on_day"]?.jsonPrimitive?.content)
        val text = body.toString()
        for (devices in listOf("window_frame", "backup_folder", "10,10,800,600", "sk-not-in-any-backup", "correct horse")) assertFalse(devices in text, devices)
        assertFalse(rows.any { it["t"]!!.jsonPrimitive.content == "page_revision" }, "History is in the backup")
    }

    /** SPEC:R217: a device writes each picture once for all its backups, collects it when none names it, and never touches another device's. */
    @Test
    fun picturesAreWrittenOncePerDeviceAndCollectedWhenNoBackupOfItsNamesThem() = world(5) {
        val a = Device("a")
        val b = Device("b")
        val page = go { a.pages.create("Garden") }
        go { a.images.insert(page, picture(Color.BLUE)) }
        val ab = backups(a, folder = "bak-a")
        val bb = backups(b, folder = "bak-a")
        go { b.images.insert(b.pages.create("Shed"), picture(Color.GREEN)) }
        made(go { bb.export() })
        val first = made(go { ab.backupIfDue() })
        syncthing.now += day
        go { a.create() }
        made(go { ab.backupIfDue() })
        val dir = folder(a)
        assertEquals(1, dir.list(Backups.pictureDir(a.id)).size, "two backups naming one picture wrote it twice")

        // Deleted for good, the page and its picture block with it: no synced row names the picture.
        go { a.pages.trash(page); a.pages.purge(page) }
        dir.delete(first)
        syncthing.now += day
        made(go { ab.backupIfDue() })
        assertEquals(1, dir.list(Backups.pictureDir(a.id)).size, "a picture the remaining backup names was collected")
        for (path in dir.list("").filter { BackupName.parse(it)?.device == a.id && BackupName.parse(it)!!.madeAt < syncthing.now }) dir.delete(path)
        syncthing.now += day
        go { a.create() }
        made(go { ab.backupIfDue() })
        assertEquals(emptyList(), dir.list(Backups.pictureDir(a.id)), "a picture no backup names was kept")
        assertEquals(1, dir.list(Backups.pictureDir(b.id)).size, "another device's picture was collected")
    }

    /**
     * SPEC:R216: one a day while something changed, 7 kept per device, and a manual export and another
     * device's backup never deleted. `DevicePassTest` checks that the phone's pass asks for one.
     */
    @Test
    fun nineChangedDaysAndTwoUnchangedOnesLeaveSevenAutomaticBackups() = world(6) {
        val a = Device("a")
        val b = Device("b")
        val ab = backups(a, folder = "bak-a")
        val bb = backups(b, folder = "bak-a")
        go { b.create() }
        made(go { bb.backupIfDue() })
        go { a.create() }
        val export = made(go { ab.export() })
        val dated = mutableListOf<Long>()
        repeat(11) { n ->
            if (n != 3 && n != 7) go { a.create() }
            val outcome = go { ab.backupIfDue() }
            if (n == 3 || n == 7) assertEquals(BackupOutcome.Unchanged, outcome, "day $n") else dated += BackupName.parse(made(outcome))!!.madeAt
            syncthing.now += day
        }
        assertEquals(BackupOutcome.NotDue, go { syncthing.now -= day / 2; ab.backupIfDue() }.also { syncthing.now += day / 2 })
        val names = folder(a).list("").mapNotNull(BackupName::parse)
        assertEquals(dated.takeLast(7).toSet(), names.filter { it.device == a.id && it.automatic }.map { it.madeAt }.toSet())
        assertTrue(export in folder(a).list(""), "the manual export was deleted")
        assertEquals(1, names.count { it.device == b.id }, "another device's backup was deleted")
    }

    /**
     * SPEC:R216: once a due backup finds nothing changed, it reads the database again only an hour
     * later, so a change made in that hour waits for it and is backed up then; another folder looks at once.
     */
    @Test
    fun aDueBackupThatFoundNothingChangedLooksAgainAnHourLater() = world(13) {
        val a = Device("a")
        go { a.create() }
        made(go { backups(a, folder = "bak-other").backupIfDue() })
        val ab = backups(a, folder = "bak-a")
        made(go { ab.backupIfDue() })
        syncthing.now += day
        assertEquals(BackupOutcome.Unchanged, go { ab.backupIfDue() })
        go { a.create() }
        syncthing.now += Backups.RECHECK_MILLIS - 1
        assertEquals(BackupOutcome.Unchanged, go { ab.backupIfDue() }, "looked again within the hour")
        made(go { backups(a, folder = "bak-other").backupIfDue() })
        syncthing.now += 1
        made(go { backups(a, folder = "bak-a").backupIfDue() })
    }

    /** SPEC:R216: a check that found nothing changed holds back neither a folder emptied since nor a clock set back since. */
    @Test
    fun aFolderEmptiedOrAClockSetBackWithinTheHourIsBackedUpAtOnce() = world(15) {
        val a = Device("a")
        val ab = backups(a)
        go { a.create() }
        val first = made(go { ab.backupIfDue() })
        syncthing.now += day
        assertEquals(BackupOutcome.Unchanged, go { ab.backupIfDue() })
        folder(a).delete(first)
        made(go { ab.backupIfDue() })

        syncthing.now += 30 * day
        assertEquals(BackupOutcome.Unchanged, go { ab.backupIfDue() })
        syncthing.now -= 28 * day
        go { a.create() }
        made(go { ab.backupIfDue() })
    }

    /** SPEC:R216: with no folder or no passphrase there is nothing to back up to. */
    @Test
    fun noFolderOrNoPassphraseMakesNoBackup() = world(7) {
        val a = Device("a")
        val none = Backups(a.app, a.id, { syncthing.folder(it) }, { PassphraseCipher(1_000) }, { syncthing.now }, BackupCheck())
        assertEquals(BackupOutcome.NoFolder, go { none.backupIfDue() })
        go { none.chooseFolder("bak-a") }
        assertEquals(BackupOutcome.NoPassphrase, go { none.export() })
    }

    /** SPEC:R219: an old backup over newer edits keeps them, a later purge holds, and an empty database gets every row back. */
    @Test
    fun anOldBackupKeepsNewerEditsAndLaterPurgesAndFillsAnEmptyDatabase() = world(8) {
        val a = Device("a")
        val edited = a.create()
        val purged = a.create()
        go { a.images.insert(a.pages.create("Garden"), picture(Color.RED)) }
        val ab = backups(a)
        val path = made(go { ab.export() })
        val before = a.rows()
        syncthing.now += 1_000
        a.edit(edited, DETAILS)
        a.purge(purged)
        val newer = a.rows().getValue(edited)

        assertIs<RestoreOutcome.Restored>(go { ab.restore(path) })
        assertEquals(newer, a.rows().getValue(edited), "the older backup outranked a newer edit")
        assertFalse(purged in a.rows(), "a row purged after the backup came back")

        val c = Device("c")
        val restored = assertIs<RestoreOutcome.Restored>(go { backups(c, folder = "bak-a").restore(path) })
        assertEquals(before, c.rows(), "an empty database did not get every row of the backup")
        assertTrue(restored.changed >= 2)
        assertEquals(1, restored.pictures)
        assertEquals(a.blobs.files.keys, c.blobs.files.keys, "the backup's picture did not come back")
    }

    /**
     * SPEC:R219, SPEC:R27: a backup holding a row's first delete forever, restored after the row came
     * back through a peer's edit and was deleted forever again, leaves the later delete as it is.
     */
    @Test
    fun anOldBackupsEarlierPurgeLeavesALaterOneHere() = world(12) {
        val a = Device("a")
        val b = Device("b")
        val id = a.create()
        a.export()
        syncthing.session("a", "b")
        b.import()
        a.purge(id)
        val ab = backups(a)
        val path = made(go { ab.export() })
        syncthing.now += 1_000
        b.edit(id, DETAILS)
        b.export()
        syncthing.session("b", "a")
        a.import()
        assertTrue(id in a.rows(), "the peer's edit after the delete did not bring the row back")
        syncthing.now += 1_000
        a.purge(id)
        fun registry() = go { a.db.syncDao().purges() }.map { it.id to it.stamp() }
        val later = registry()

        assertIs<RestoreOutcome.Restored>(go { ab.restore(path) })
        assertEquals(later, registry(), "the backup's earlier delete forever replaced the later one")
        assertFalse(id in a.rows())
    }

    /**
     * A page with a block that only [World.Device] a's own files hold: b took the page from a before
     * the block was written and never writes to the folder. a deletes the page forever, b renames it
     * after that and backs up, and a restores b's backup: the page comes back, its block not yet.
     */
    private fun World.restoreTakingBackAPurgeOverABlockOnlyAsOwnFilesHold(a: World.Device): Pair<String, String> {
        val b = Device("b")
        val trip = go { a.pages.create("Trip") }
        a.export()
        syncthing.session("a", "b")
        b.import()
        // a has imported before, as a device in use has: its next import is no first one (R34), which reads its own files anyway.
        a.import()
        syncthing.now += 1_000
        val hotel = go { a.pages.addBlock(trip, content = "Hotel") }
        // In a's own files before the purge: a purge leaves a row it took out of the next export.
        a.export()
        syncthing.now += 1_000
        go { a.pages.trash(trip) }
        syncthing.now += 1_000
        go { a.pages.purge(trip) }
        a.export()
        syncthing.now += 1_000
        go { b.pages.rename(trip, "Trip to Rome") }
        val path = made(go { backups(b).export() })

        assertIs<RestoreOutcome.Restored>(go { backups(a, folder = "bak-b").restore(path) })
        check(go { a.pages.page(trip) }?.title == "Trip to Rome" && go { a.pages.outline(trip) }.isEmpty()) {
            "the restore did not take the purge back, or the block came back without the read again"
        }
        return trip to hotel
    }

    /** An import by a data layer of its own over [d]'s database, stopped as a kill stops it at the first read of one of [d]'s own files. */
    private fun World.importKilledAtItsOwnFiles(d: World.Device) {
        val inner = syncthing.folder(d.name)
        val killed = object : SyncFolder by inner {
            override fun read(path: String): ByteArray? =
                if (path.startsWith(FolderLayout.dir(d.id) + "/")) throw IllegalStateException("killed at the read") else inner.read(path)
        }
        assertFailsWith<IllegalStateException>("the import did not read the device's own files") {
            go { FolderSync(d.db, killed, d.id, d.db.syncDao().loadClock(d.id) { syncthing.now }, d.db.syncedTables()).import() }
        }
    }

    /**
     * SPEC:R219, R28: the read of every file that a restore taking back a purge owes is kept in the
     * database, so the next import does it in a data layer built anew, as the phone's next pass is:
     * the block only this device's own files hold comes back under its page.
     */
    @Test
    fun aRestoreTakingBackAPurgeIsFollowedByAReadOfOwnFilesInADataLayerBuiltAnew_SPEC_R28() = world(31) {
        val a = Device("a")
        val (trip, hotel) = restoreTakingBackAPurgeOverABlockOnlyAsOwnFilesHold(a)

        val built = Device("a")
        built.import()

        assertEquals(listOf(hotel), go { built.pages.outline(trip) }.map { it.id }, "the read again was lost with the data layer")
    }

    /**
     * SPEC:R219, R28: the read again owed is given up only once it is done: an app killed during it
     * (after the restore, at the first of its own files) does it again at its next start.
     */
    @Test
    fun aReadAgainOwedByARestoreOutlivesAKillDuringIt_SPEC_R28() = world(32) {
        val a = Device("a")
        val (trip, hotel) = restoreTakingBackAPurgeOverABlockOnlyAsOwnFilesHold(a)

        importKilledAtItsOwnFiles(a)
        val started = Device("a")
        started.import()

        assertEquals(listOf(hotel), go { started.pages.outline(trip) }.map { it.id }, "the kill during the read again lost it")
    }

    /** SPEC:R219: a device's own backup is its own past: restored over later edits of the same groups, it asks nothing and keeps them. */
    @Test
    fun aDevicesOwnBackupRestoredOverItsLaterEditsAsksNothing() = world(10) {
        val a = Device("a")
        val item = a.create()
        go { a.items.reschedule(item, LocalDate(2026, 12, 3)) }
        val ab = backups(a)
        val path = made(go { ab.export() })
        syncthing.now += 1_000
        go { a.items.reschedule(item, LocalDate(2026, 12, 4)) }
        val newer = a.rows().getValue(item)

        assertIs<RestoreOutcome.Restored>(go { ab.restore(path) })
        assertEquals(emptyList(), go { a.items.questions() }, "a restore asked about the device's own two edits")
        assertEquals(newer, a.rows().getValue(item), "the older backup outranked a newer edit")
    }

    /** SPEC:R220, SPEC:R217: an item's picture, in the Trash too, goes into a backup and comes back with it. */
    @Test
    fun anItemsPictureIsCarriedByABackupAndComesBack() = world(30) {
        val a = Device("a")
        val bill = go { a.items.createTask("Pay the bill", kotlinx.datetime.LocalDate(2026, 12, 10)) }
        val binned = go { a.items.createTask("Old bill", kotlinx.datetime.LocalDate(2026, 12, 1)) }
        go { a.itemPictures.set(bill, picture(Color.BLUE)) }
        go { a.itemPictures.set(binned, picture(Color.GREEN)) }
        go { a.items.delete(binned) }
        val path = made(go { backups(a).export() })

        val c = Device("c")
        val restored = assertIs<RestoreOutcome.Restored>(go { backups(c, folder = "bak-a").restore(path) })
        assertEquals(2, restored.pictures)
        val image = assertNotNull(go { c.itemPictures.shown(bill) })
        assertEquals(a.blobs.read(image.name)?.toList(), c.itemPictures.bytes(image)?.toList())
        assertEquals(a.blobs.files.keys, c.blobs.files.keys)
    }

    /** SPEC:R219: rows of a table this version lacks are left out and counted; only known settings come back, and app lock never on (R123). */
    @Test
    fun aRestoreLeavesOutUnknownTablesAndSettingsAndNeverTurnsAppLockOn() = world(9) {
        val future = MemoryTable()
        val a = Device("a", extra = mapOf("future_table" to future))
        future.rows["f1"] = Row("future_table", "f1", mapOf("g" to Group(Stamp(1, a.id), mapOf("v" to "x"))))
        go {
            a.db.settingDao().putSettings(listOf(SettingEntity("setting:future_key", "x", 1, a.id)))
            a.settings.set(Settings.APP_LOCK_PIN, "salt:hash")
            a.settings.set(Settings.APP_LOCK, true)
        }
        val notes = go { a.pages.create("Notes") }
        val path = made(go { backups(a).export() })

        val c = Device("c")
        val restored = assertIs<RestoreOutcome.Restored>(go { backups(c, folder = "bak-a").restore(path) })
        assertEquals(mapOf("future_table" to 1), restored.leftOut)
        assertEquals(emptyList(), go { c.db.settingDao().settings(listOf("setting:future_key")) })
        assertFalse(go { c.settings.get(Settings.APP_LOCK) }, "a restore turned app lock on")
        assertEquals("Notes", go { c.pages.page(notes) }?.title)
    }

    /** SPEC:R219: a damaged file, another format, a body with no records, or a maker that is a path is no backup, and nothing is merged. */
    @Test
    fun aDamagedOrOtherFormatOrPathNamingFileIsNoBackup() = world(10) {
        val c = Device("c")
        val restores = backups(c)
        val dir = folder(c)
        val cipher = PassphraseCipher(1_000)
        fun sealed(json: String) = cipher.seal("correct horse", "{}".encodeToByteArray(), json.encodeToByteArray())
        val files = mapOf(
            "damaged" to "not a backup".encodeToByteArray(),
            "newer" to sealed("""{"factotum_backup":2,"device":"a","records":[]}"""),
            "no-records" to sealed("""{"factotum_backup":1,"device":"a"}"""),
            "a-path" to sealed("""{"factotum_backup":1,"device":"../escape","records":[],"pictures":[]}"""),
            "not-an-object" to sealed("""[1,2,3]"""),
        )
        for ((name, bytes) in files) {
            dir.replace(name, bytes)
            assertEquals(RestoreOutcome.NotABackup, go { restores.restore(name) }, name)
        }
        assertEquals(RestoreOutcome.NotABackup, go { restores.restore("absent") })
        assertEquals(emptyMap(), c.rows())
    }

    /** SPEC:R219: any file can be picked: one that does not start as a backup does is refused unread, however long, as a film would end the app. */
    @Test
    fun aFileThatDoesNotStartAsABackupIsNeverReadWhole() = world(31) {
        val a = Device("a")
        backups(a)
        val read = mutableListOf<String>()
        val dir = folder(a)
        val watched = object : SyncFolder by dir {
            override fun read(path: String) = dir.read(path).also { read += path }
        }
        val restores = Backups(a.app, a.id, { watched }, { PassphraseCipher(1_000) }, { syncthing.now }, BackupCheck())
        dir.replace("film.mp4", ByteArray(4_096) { 7 })
        dir.replace("empty", ByteArray(0))

        assertEquals(RestoreOutcome.NotABackup, go { restores.restore("film.mp4") })
        assertEquals(RestoreOutcome.NotABackup, go { restores.restore("empty") })
        assertEquals(emptyList(), read)

        val path = made(go { restores.export() })
        assertIs<RestoreOutcome.Restored>(go { restores.restore(path) })
        assertTrue(path in read)
    }

    /** SPEC:R219: a picture this device cannot keep, its storage full, is its own failure, not the folder's; with room again, the same backup brings it back. */
    @Test
    fun aDeviceThatCannotKeepAPictureIsToldFromAFolderThatCannotBeRead() = world(32) {
        val a = Device("a")
        val page = go { a.pages.create("Garden") }
        go { a.images.insert(page, picture(Color.BLUE)) }
        val path = made(go { backups(a).export() })

        val c = Device("c")
        val restores = backups(c, folder = "bak-a")
        c.blobs.full = true
        assertFailsWith<RestoreNotSaved> { go { restores.restore(path) } }
        assertEquals("Garden", go { c.pages.page(page) }?.title)

        c.blobs.full = false
        assertEquals(1, assertIs<RestoreOutcome.Restored>(go { restores.restore(path) }).pictures)
    }

    /** SPEC:R218: the passphrase is set once per device, and each run takes a cipher of its own, so its salt and key serve that run alone. */
    @Test
    fun thePassphraseIsSetOnceAndEachRunTakesItsOwnCipher() = world(11) {
        val a = Device("a")
        var made = 0
        val b = backups(a, cipher = { made++; PassphraseCipher(1_000) })
        go { b.setPassphrase("correct horse") }
        assertFailsWith<IllegalStateException> { go { b.setPassphrase("another horse") } }
        assertEquals("correct horse", go { a.settings.get(Settings.BACKUP_PASSPHRASE) })
        go { a.create() }
        val path = made(go { b.export() })
        made(go { b.backupIfDue() })
        assertIs<RestoreOutcome.Restored>(go { b.restore(path) })
        assertEquals(3, made, "a run reused another's cipher, or took two")
    }

    /** SPEC:R216: a backup made while the clock ran ahead does not hold back the day's backup once it is right again. */
    @Test
    fun aBackupDatedAheadOfTheClockDoesNotHoldBackTheDailyOne() = world(13) {
        val a = Device("a")
        val ab = backups(a)
        go { a.create() }
        syncthing.now = start + 30 * day
        made(go { ab.backupIfDue() })
        syncthing.now = start
        go { a.create() }
        made(go { ab.backupIfDue() })
        assertEquals(BackupOutcome.NotDue, go { ab.backupIfDue() })
        syncthing.now += day
        assertEquals(BackupOutcome.Unchanged, go { ab.backupIfDue() })
    }

    /** SPEC:R216: seven backups made while the clock ran ahead are the oldest once it is right again: the day's own is kept, and each day's then takes the place of one. */
    @Test
    fun sevenBackupsDatedAheadOfTheClockDoNotPushOutTheDaysOwn_SPEC_R216() = world(18) {
        val a = Device("a")
        val ab = backups(a)
        syncthing.now = start + 365 * day
        repeat(7) {
            go { a.create() }
            made(go { ab.backupIfDue() })
            syncthing.now += day
        }
        syncthing.now = start
        go { a.create() }

        val today = made(go { ab.backupIfDue() })

        assertTrue(today in folder(a).list(""), "the backup just made was deleted")
        assertEquals(BackupOutcome.NotDue, go { ab.backupIfDue() })
        repeat(6) {
            syncthing.now += day
            go { a.create() }
            made(go { ab.backupIfDue() })
        }
        val dated = folder(a).list("").mapNotNull(BackupName::parse).map { it.madeAt }
        assertEquals((0..6).map { start + it * day }.toSet(), dated.toSet())
    }

    /**
     * SPEC:R217: a picture is sealed once for every later backup, so a copy damaged on this device is not sealed; once
     * sync has brought a good one, the next backup seals that, and the earlier backup brings it back too.
     */
    @Test
    fun aPictureDamagedHereIsSealedOnlyOnceAGoodCopyIsBack_SPEC_R217() = world(19) {
        val a = Device("a")
        val b = Device("b")
        go { a.images.insert(a.pages.create("Garden"), picture(Color.BLUE)) }
        settle(listOf(a, b))
        val name = a.blobs.files.keys.single()
        a.blobs.files[name] = "garbage".encodeToByteArray()
        val ab = backups(a)

        val first = made(go { ab.export() })
        assertEquals(emptyList(), folder(a).list(Backups.pictureDir(a.id)), "a damaged picture was sealed")
        settle(listOf(a, b))
        syncthing.now += 1_000
        made(go { ab.export() })

        val c = Device("c")
        assertEquals(1, assertIs<RestoreOutcome.Restored>(go { backups(c, folder = "bak-a").restore(first) }).pictures)
        assertEquals(b.blobs.read(name)?.toList(), c.blobs.read(name)?.toList())
    }

    /**
     * SPEC:R216, R217: a backup that had to leave a damaged picture out does not count it as carried: once sync has
     * brought a good copy the next day's backup is made, though nothing else changed, and seals it.
     */
    @Test
    fun aPictureTheLastBackupLeftOutMakesTheNextOneDue_SPEC_R216() = world(23) {
        val a = Device("a")
        val b = Device("b")
        go { a.images.insert(a.pages.create("Garden"), picture(Color.BLUE)) }
        settle(listOf(a, b))
        a.blobs.files[a.blobs.files.keys.single()] = "garbage".encodeToByteArray()
        val ab = backups(a)
        val first = made(go { ab.backupIfDue() })
        assertEquals(emptyList(), folder(a).list(Backups.pictureDir(a.id)), "a damaged picture was sealed")

        syncthing.now += day
        assertEquals(BackupOutcome.Unchanged, go { ab.backupIfDue() }, "the picture is not back yet")
        settle(listOf(a, b))
        syncthing.now += day
        made(go { ab.backupIfDue() })

        assertEquals(1, folder(a).list(Backups.pictureDir(a.id)).size)
        val c = Device("c")
        assertEquals(1, assertIs<RestoreOutcome.Restored>(go { backups(c, folder = "bak-a").restore(first) }).pictures)
        syncthing.now += day
        assertEquals(BackupOutcome.Unchanged, go { ab.backupIfDue() })
    }

    /**
     * SPEC:R217: a picture sealed before its copy here was lost is still named by each later backup, or the week's
     * rotation would delete the last good copy, and a restore of any of them would come back without it.
     */
    @Test
    fun aPictureSealedBeforeItsCopyHereWasLostStaysInLaterBackups_SPEC_R217() = world(24) {
        val a = Device("a")
        go { a.images.insert(a.pages.create("Garden"), picture(Color.BLUE)) }
        val ab = backups(a)
        made(go { ab.backupIfDue() })
        a.blobs.files.clear()

        syncthing.now += day
        assertEquals(BackupOutcome.Unchanged, go { ab.backupIfDue() })
        val later = List(Backups.KEEP + 1) {
            syncthing.now += day
            go { a.create() }
            made(go { ab.backupIfDue() })
        }

        val c = Device("c")
        assertEquals(1, assertIs<RestoreOutcome.Restored>(go { backups(c, folder = "bak-a").restore(later.last()) }).pictures)
    }

    /** SPEC:R217, R170: the picture a sync replaced, which an open notice still offers, is carried by a backup and comes back with the notice. */
    @Test
    fun aPictureOnlyAnOpenNoticeNamesIsCarriedByABackup_SPEC_R217() = world(20) {
        val a = Device("a")
        val b = Device("b")
        val page = go { a.pages.create("Garden") }
        val block = go { a.images.insert(page, picture(Color.BLUE)) }
        settle(listOf(a, b))
        syncthing.now += 1_000
        go { a.images.replace(block, picture(Color.RED)) }
        syncthing.now += 1
        go { b.images.replace(block, picture(Color.GREEN)) }
        settle(listOf(a, b))
        val lost = assertNotNull(go { a.pages.notices(page) }.single().lostImage)

        val path = made(go { backups(a).export() })

        val c = Device("c")
        go { backups(c, folder = "bak-a").restore(path) }
        val back = assertNotNull(go { c.pages.notices(page) }.single().lostImage)
        assertEquals(lost, back)
        assertEquals(a.blobs.read(lost.name)?.toList(), c.images.bytes(back)?.toList())
    }

    /**
     * SPEC:R217: what a backup the app was stopped in left beside the others, as large as a backup and read by nothing,
     * goes before the next is written, so a full folder has its room back; another device's, and any other file, stay.
     */
    @Test
    fun whatAStoppedBackupLeftIsClearedBeforeTheNextIsWritten_SPEC_R217() = world(21) {
        val a = Device("a")
        go { a.create() }
        backups(a)
        val dir = folder(a)
        val mine = listOf(BackupName(true, a.id, start - day), BackupName(false, a.id, start - 2 * day)).map { ".tmp-${it.path}" }
        val others = listOf(".tmp-${BackupName(true, "b", start).path}", ".tmp-notes.txt", "notes.txt")
        for (name in mine + others) dir.replace(name, ByteArray(64))
        val full = object : SyncFolder by dir {
            override fun replace(path: String, bytes: ByteArray) = throw java.io.IOException("No space left on device")
        }

        assertFailsWith<java.io.IOException> { go { Backups(a.app, a.id, { full }, { PassphraseCipher(1_000) }, { syncthing.now }, BackupCheck()).backupIfDue() } }

        assertEquals(others.toSet(), dir.list("").toSet())
        val made = made(go { backups(a).backupIfDue() })
        assertEquals((others + made).toSet(), dir.list("").toSet())
    }

    /**
     * SPEC:R216, R217: a check for a change, and the look for pictures no backup names after each new one, read the plain
     * header at a backup's start and never the rest: exports are kept forever. A length a header claims is never trusted.
     */
    @Test
    fun noBackupIsReadWholeToLookAtItsHeader() = world(22) {
        val a = Device("a")
        go { a.images.insert(a.pages.create("Garden"), picture(Color.BLUE)) }
        backups(a)
        val dir = folder(a)
        val read = mutableListOf<String>()
        val asked = mutableListOf<Int>()
        val watched = object : SyncFolder by dir {
            override fun read(path: String) = dir.read(path).also { read += path }
            override fun start(path: String, count: Int) = dir.start(path, count).also { asked += count }
        }
        val ab = Backups(a.app, a.id, { watched }, { PassphraseCipher(1_000) }, { syncthing.now }, BackupCheck())

        val export = made(go { ab.export() })
        syncthing.now += day
        val auto = made(go { ab.backupIfDue() })
        syncthing.now += day
        assertEquals(BackupOutcome.Unchanged, go { ab.backupIfDue() })
        val sealed = requireNotNull(dir.read(auto))
        assertTrue(asked.max() < sealed.size - 16, "a backup of ${sealed.size} bytes was asked for ${asked.max()}")

        // A header claiming two gigabytes, in a file under this device's own name: no header, and so no picture is collected.
        dir.replace(BackupName(false, a.id, start - day).path, sealed.copyOf().also { java.nio.ByteBuffer.wrap(it).putInt(37, Int.MAX_VALUE) })
        dir.delete(export)
        dir.delete(auto)
        syncthing.now += 1_000
        made(go { ab.export() })
        assertTrue(asked.max() < sealed.size, "a claimed length was asked for: ${asked.max()}")
        assertEquals(1, dir.list(Backups.pictureDir(a.id)).size)
        assertEquals(emptyList(), read)
    }

    /** SPEC:R218: a file asking for more than ten times this version's iterations is no backup, refused before any key is derived. */
    @Test
    fun aFileAskingForTooManyIterationsIsNoBackup() = world(14) {
        val c = Device("c")
        val restores = backups(c)
        val cipher = PassphraseCipher(1_000)
        val sealed = cipher.seal("correct horse", "{}".encodeToByteArray(), """{"factotum_backup":1,"device":"a","records":[]}""".encodeToByteArray())
        fun asking(iterations: Int) = sealed.copyOf().also { java.nio.ByteBuffer.wrap(it).putInt(5, iterations) }
        assertNotNull(cipher.header(asking(PassphraseCipher.MAX_ITERATIONS)))
        assertNull(cipher.header(asking(PassphraseCipher.MAX_ITERATIONS + 1)))
        assertNull(cipher.header(asking(100_000_000)))
        folder(c).replace("slow", asking(100_000_000))
        assertEquals(RestoreOutcome.NotABackup, go { restores.restore("slow") })
    }

    /**
     * SPEC:R235: a key id, which a backup's plain header carries, is the same for one passphrase on one
     * device at every run, and differs between passphrases and between devices, so no list of guesses
     * worked out once checks every device's.
     */
    @Test
    fun aKeyIdIsTheSameAtEachRunAndDiffersByPassphraseAndDevice() {
        val id = PassphraseCipher(1_000).keyId("correct horse", "a")
        assertEquals(id, PassphraseCipher(1_000).keyId("correct horse", "a"))
        assertNotEquals(id, PassphraseCipher(1_000).keyId("battery staple", "a"))
        assertNotEquals(id, PassphraseCipher(1_000).keyId("correct horse", "b"))
    }

    /**
     * SPEC:R235: with its passphrase gone after a backup of its own, a device writes none and says so at
     * each start while one is due; a device that never made one is only told to set one; entered again,
     * the passphrase makes the due backup.
     */
    @Test
    fun aLostPassphraseStopsBackupsAndSaysSoUntilItIsEnteredAgain() = world(15) {
        val a = Device("a")
        val ab = backups(a)
        go { a.create() }
        made(go { ab.backupIfDue() })
        go { a.settings.set(Settings.BACKUP_PASSPHRASE, "") }
        syncthing.now += day
        go { a.create() }
        repeat(2) { assertEquals(BackupOutcome.PassphraseLost, go { ab.backupIfDue() }, "start $it") }
        assertEquals(BackupOutcome.PassphraseLost, go { ab.export() })
        assertEquals(1, folder(a).list("").count { BackupName.parse(it) != null }, "a backup was written without the passphrase")

        val b = Device("b")
        val bb = backups(b, passphrase = null)
        go { b.create() }
        assertEquals(BackupOutcome.NoPassphrase, go { bb.backupIfDue() })

        go { ab.setPassphrase("correct horse") }
        made(go { ab.backupIfDue() })
    }

    /**
     * SPEC:R235: a new passphrase in place of a lost one makes the due backup, its pictures written again
     * under the new one beside the old files; the new backup restores with the new passphrase and the
     * earlier one with the old, each with its pictures.
     */
    @Test
    fun aNewPassphraseInPlaceOfALostOneKeepsEachBackupsPictures() = world(16) {
        val a = Device("a")
        val ab = backups(a)
        val page = go { a.pages.create("Garden") }
        go { a.images.insert(page, picture(Color.BLUE)) }
        val old = made(go { ab.backupIfDue() })
        go { a.settings.set(Settings.BACKUP_PASSPHRASE, "") }
        go { ab.setPassphrase("new horse", asNew = true) }
        syncthing.now += day
        go { a.create() }
        val new = made(go { ab.backupIfDue() })
        assertEquals(2, folder(a).list(Backups.pictureDir(a.id)).size, "the new passphrase's picture took the old one's file")

        for ((name, backup, passphrase) in listOf(Triple("c", new, "new horse"), Triple("d", old, "correct horse"))) {
            val restored = assertIs<RestoreOutcome.Restored>(go { backups(Device(name), folder = "bak-a", passphrase = null).restore(backup, passphrase) })
            assertEquals(1 to 0, restored.pictures to restored.picturesMissing, "restoring $backup")
        }
    }

    /**
     * SPEC:R235: what is entered for a lost passphrase is refused, and nothing kept, when it does not
     * open this device's last backup; set as a new one it is taken, and from then on it is the one asked.
     */
    @Test
    fun aSlipInTheLostPassphraseIsRefusedAndNotTakenAsANewOne_SPEC_R235() = world(18) {
        val a = Device("a")
        val ab = backups(a)
        go { a.create() }
        val path = made(go { ab.backupIfDue() })
        go { a.settings.set(Settings.BACKUP_PASSPHRASE, "") }
        assertFailsWith<PassphraseNotTheLast> { go { ab.setPassphrase("corect horse") } }
        assertEquals("", go { a.settings.get(Settings.BACKUP_PASSPHRASE) }, "a slip was kept")
        // A later file of this device's that cannot be read says nothing: the backup before it is asked.
        syncthing.now += day
        val broken = BackupName(automatic = true, a.id, syncthing.now).path
        folder(a).replace(broken, "not a backup".encodeToByteArray())
        assertFailsWith<PassphraseNotTheLast> { go { ab.setPassphrase("corect horse") } }
        go { ab.setPassphrase("correct horse") }

        go { a.settings.set(Settings.BACKUP_PASSPHRASE, "") }
        go { ab.setPassphrase("new horse", asNew = true) }
        folder(a).delete(broken)
        go { a.create() }
        made(go { ab.backupIfDue() })
        go { a.settings.set(Settings.BACKUP_PASSPHRASE, "") }
        assertFailsWith<PassphraseNotTheLast> { go { ab.setPassphrase("correct horse") } }
        go { ab.setPassphrase("new horse") }
        assertTrue(path in folder(a).list(""), "the earlier backup is gone")
    }

    /** SPEC:R235: a backup written before key ids keeps its pictures, named by their hash alone: restored, and not collected while it is kept. */
    @Test
    fun aBackupFromBeforeKeyIdsKeepsItsPictures() = world(17) {
        val a = Device("a")
        val ab = backups(a)
        val page = go { a.pages.create("Garden") }
        go { a.images.insert(page, picture(Color.BLUE)) }
        val path = made(go { ab.export() })
        val dir = folder(a)
        val cipher = PassphraseCipher(1_000)
        // As a version before key ids wrote it: a header without the key, the picture under its hash alone.
        val sealed = requireNotNull(dir.read(path))
        val header = Json.parseToJsonElement(requireNotNull(cipher.header(sealed)).decodeToString()).jsonObject
        val keyed = dir.list(Backups.pictureDir(a.id)).single()
        val name = keyed.removePrefix(header.getValue("key").jsonPrimitive.content + "-")
        dir.replace(path, cipher.seal("correct horse", JsonObject(header - "key").toString().encodeToByteArray(), requireNotNull(cipher.open("correct horse", sealed))))
        dir.replace(Backups.picturePath(a.id, name), requireNotNull(dir.read(Backups.picturePath(a.id, keyed))))
        dir.delete(Backups.picturePath(a.id, keyed))

        // Its header names no key, so a passphrase entered for a lost one is tried on the file itself.
        go { a.settings.set(Settings.BACKUP_PASSPHRASE, "") }
        assertFailsWith<PassphraseNotTheLast> { go { ab.setPassphrase("corect horse") } }
        go { ab.setPassphrase("correct horse") }

        go { a.create() }
        made(go { ab.backupIfDue() })
        assertEquals(setOf(name, keyed), dir.list(Backups.pictureDir(a.id)).toSet(), "the older backup's picture was collected")
        val restored = assertIs<RestoreOutcome.Restored>(go { backups(Device("c"), folder = "bak-a", passphrase = null).restore(path, "correct horse") })
        assertEquals(1 to 0, restored.pictures to restored.picturesMissing)
    }
}
