package com.hazia.factotum.data.sync

import com.hazia.factotum.core.checkin.Direction
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.checkin.MaskedLevel
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.core.time.GoalPeriod
import com.hazia.factotum.data.SYNCED_TABLES
import com.hazia.factotum.data.chart.ChartType
import com.hazia.factotum.data.chart.SourceKind
import com.hazia.factotum.data.item.Answer
import com.hazia.factotum.data.item.COMPLETION
import com.hazia.factotum.data.item.DETAILS
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.item.Outcome
import com.hazia.factotum.data.item.Question
import com.hazia.factotum.data.item.SCHEDULE
import com.hazia.factotum.data.item.STATUS
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.item.WHOLE
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.page.PropertyType
import com.hazia.factotum.data.page.ViewType
import com.hazia.factotum.data.reminder.Alert
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.search.SearchRepository
import com.hazia.factotum.data.syncedTables
import com.hazia.factotum.data.tracker.TRACKER_READING
import com.hazia.factotum.data.tracker.TrackerType
import com.hazia.factotum.core.checkin.Outcome as RegulationOutcome
import androidx.room.execSQL
import androidx.room.useWriterConnection
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ADR 13's cases (`decisions/cases/13-folder.jsonl`) through the real importer, exporter and item table. */
class FolderSyncTest {

    @get:Rule val tmp = TemporaryFolder()

    private val worlds = mutableListOf<World>()

    private fun world(seed: Int = 1, segmentBytes: Int = 16 * 1024, snapshotEvery: Int = 64) =
        World(tmp.root, seed, segmentBytes, snapshotEvery).also { worlds += it }

    @After fun close() = worlds.forEach { it.close() }

    private val hour = 3_600_000L

    /**
     * [days] of a phone and a laptop editing while online and offline: every [stepHours] a device is
     * online with some chance, and two online devices meet in a session that is cut 5% of the time.
     */
    private fun ordinaryUse(w: World, days: Int, editsPerStep: Int, random: Random, stepHours: Int = 1): List<World.Device> {
        val devices = listOf(w.Device("phone"), w.Device("laptop"))
        for (step in 0 until days * 24 / stepHours) {
            w.syncthing.now = step * stepHours * hour
            val online = devices.filter { random.nextDouble() < 0.6 }
            for (d in devices) repeat(random.nextInt(editsPerStep + 1)) {
                val rows = d.rows().keys.toList()
                if (rows.isEmpty() || random.nextDouble() < 0.1) d.create() else d.edit(rows.random(random), GROUPS.random(random))
            }
            online.forEach { it.import() }
            online.forEach { it.export() }
            if (online.size == 2) w.syncthing.session("phone", "laptop", cut = random.nextDouble() < 0.05)
        }
        return devices
    }

    @Test
    fun stNoConflictCopies_aMonthOfOrdinaryUseMakesNone() {
        val w = world()
        val devices = ordinaryUse(w, days = 30, editsPerStep = 2, Random(7))
        w.settle(devices)

        assertEquals(0, w.syncthing.conflictCopies)
    }

    @Test
    fun ffNothingLost_cutSessionsThenSettlingLeaveEveryDeviceWithTheJoin() {
        val w = world()
        val devices = ordinaryUse(w, days = 30, editsPerStep = 3, Random(11))
        w.settle(devices)

        w.assertJoined(devices)
        assertTrue(w.truth.size > 100, "the month wrote too little to test: ${w.truth.size}")
    }

    @Test
    fun stRetiredLoser_aWipedDevicesChangeSurvives() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val row = a.create()
        a.export()
        w.syncthing.session("A", "B")
        b.import()

        w.syncthing.now = 10
        b.edit(row, STATUS)
        w.syncthing.now = 20
        a.edit(row, DETAILS)
        b.export()
        a.export()
        w.syncthing.session("A", "B")
        w.syncthing.forget("B")
        val c = w.Device("C")
        w.settle(listOf(a, c))

        w.assertJoined(listOf(a, c))
    }

    @Test
    fun aVersionOutlivesTheLossOfItsAuthorsFiles() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val row = b.create()
        b.edit(row, DETAILS)
        b.export()
        w.syncthing.session("A", "B")
        a.import()
        a.export()

        // B is wiped, and its files are lost from the folder too: only A's copy of B's versions is left.
        w.syncthing.forget("B")
        val folder = w.syncthing.folder("A")
        folder.list(FolderLayout.dir("B")).forEach { folder.delete("${FolderLayout.dir("B")}/$it") }
        val c = w.Device("C")
        w.settle(listOf(a, c))

        w.assertJoined(listOf(a, c))
    }

    @Test
    fun androidFiles1y_aYearKeepsEachDeviceToItsSegmentsAndOneSnapshot() {
        val w = world()
        // Steps of 4 hours: the file count follows how much is exported, not how often devices meet.
        val devices = ordinaryUse(w, days = 365, editsPerStep = 4, Random(3), stepHours = 4)
        w.settle(devices)

        val files = devices.flatMap { w.syncthing.paths(it.name) }.toSet()
        assertTrue(files.size < 10_000)
        for (d in devices) {
            val own = files.filter { it.startsWith("devices/${d.id}/") }
            assertTrue(own.size <= 64 + 1, "${d.id} holds ${own.size} files")
            assertTrue(own.any { "/snapshot-" in it }, "a year should have compacted ${d.id}'s log at least once")
        }
        w.assertJoined(devices)
    }

    @Test
    fun aClonedDeviceIdsClashIsMergedAndTheCopyRemoved() {
        val w = world()
        val a = w.Device("A")
        val clone = w.Device("A'", id = "A")
        val mine = a.create()
        w.syncthing.now = 5
        val theirs = clone.create()
        a.export()
        clone.export()
        w.syncthing.session("A", "A'")
        assertEquals(1, w.syncthing.conflictCopies)

        a.import()
        w.syncthing.forget("A'")

        assertNotNull(a.rows()[mine])
        assertNotNull(a.rows()[theirs])
        assertTrue(w.syncthing.paths("A").none { ".sync-conflict-" in it })
    }

    /**
     * SPEC:R37: a clash in its own folder leaves the device owing a new id, held in its database
     * before the copy is deleted, so stopping before the shell takes one does not lose it. Built again
     * under a new id it owes nothing; its first export starts the new folder with a snapshot of
     * everything, since what it wrote under the old id is in no file a peer reads (the clone's writing
     * won the clash, and the copy is gone). It reads the old folder, still the clone's, as a peer's,
     * and no clash follows. The shell's step is taken by hand here; `SyncPassTest` runs it through
     * the Windows pass.
     */
    @Test
    fun aClonedIdIsOwedANewOneUntilTheDeviceRunsUnderAnother() {
        val w = world()
        val a = w.Device("A")
        val clone = w.Device("A'", id = "A")
        val mine = a.create()
        w.syncthing.now = 5
        val theirs = clone.create()
        a.export()
        clone.export()
        assertFalse(runBlocking { a.app.newIdOwed() })
        w.syncthing.session("A", "A'")

        a.import()

        assertTrue(runBlocking { a.app.newIdOwed() })
        assertEquals("A", runBlocking { a.db.syncDao().idOwedBy() })
        // The import changed nothing more, yet the debt stays until another id runs.
        a.import()
        assertTrue(runBlocking { a.app.newIdOwed() })

        // The shell writes a new id file and builds the device again, over the same database and folder.
        a.db.close()
        val renewed = w.Device("A", id = "A2", rowIds = "A2")
        assertFalse(runBlocking { renewed.app.newIdOwed() })

        w.syncthing.now = 9
        val later = renewed.create()
        val b = w.Device("B")
        val copies = w.syncthing.conflictCopies
        w.settle(listOf(renewed, clone, b))

        assertEquals(copies, w.syncthing.conflictCopies, "a clash after the new id")
        assertTrue(w.syncthing.paths("B").any { it.startsWith("devices/A2/snapshot-") })
        assertNull(runBlocking { renewed.db.syncDao().idOwedBy() }, "the debt outlived the first export under the new id")
        for (d in listOf(renewed, clone, b)) assertEquals(setOf(mine, theirs, later), d.rows().keys, d.name)
        // A copy in another device's folder is merged, and owes nothing.
        assertFalse(runBlocking { b.app.newIdOwed() })
    }

    /** SPEC:R37: the debt is in the database before the copy is deleted, so a stop at the delete keeps it. */
    @Test
    fun aClonedIdIsOwedBeforeItsConflictCopyIsDeleted() {
        val w = world()
        val a = w.Device("A")
        val clone = w.Device("A'", id = "A")
        a.create()
        w.syncthing.now = 5
        clone.create()
        a.export()
        clone.export()
        w.syncthing.session("A", "A'")
        val folder = w.syncthing.folder("A")
        val stopsAtDelete = object : SyncFolder by folder {
            override fun delete(path: String) = throw IllegalStateException("stopped at the delete")
        }

        assertFailsWith<IllegalStateException> {
            runBlocking { FolderSync(a.db, stopsAtDelete, "A", a.clock, a.db.syncedTables()).import() }
        }

        assertEquals("A", runBlocking { a.db.syncDao().idOwedBy() })
        assertTrue(w.syncthing.paths("A").any { ".sync-conflict-" in it })
    }

    @Test
    fun aPurgeReachesAPeerAndOutlivesCompaction() {
        // Segments of one line, compacted every two, so three edits compact.
        val w = world(segmentBytes = 200, snapshotEvery = 2)
        val a = w.Device("A")
        val b = w.Device("B")
        val gone = a.create()
        val kept = a.create()
        a.export()
        w.syncthing.session("A", "B")
        b.import()
        a.purge(gone)
        repeat(3) { a.edit(kept, DETAILS); a.export() }

        val late = w.Device("C")
        w.settle(listOf(a, b, late))

        for (d in listOf(a, b, late)) {
            assertEquals(setOf(kept), d.rows().keys, d.name)
            assertEquals(listOf(gone), runBlocking { d.db.syncDao().purges() }.map { it.id }, d.name)
        }
        assertTrue(w.syncthing.paths("A").any { "/snapshot-" in it })
    }

    /**
     * SPEC:R35: a compaction stopped after its snapshot leaves the segments; the next one writes its
     * snapshot under a new name, so a peer that read the first does not take the second for it grown
     * and read on mid-file.
     */
    @Test
    fun aSnapshotAfterAStoppedCompactionTakesANewName() {
        val w = world(snapshotEvery = 1)
        val a = w.Device("A")
        val b = w.Device("B")
        val first = a.create()
        a.create()
        val folder = w.syncthing.folder("A")
        val stopsAtDelete = object : SyncFolder by folder {
            override fun delete(path: String) = throw IllegalStateException("stopped at the delete")
        }
        assertFailsWith<IllegalStateException> {
            runBlocking { FolderSync(a.db, stopsAtDelete, "A", a.clock, a.db.syncedTables(), snapshotEvery = 1).export() }
        }
        w.syncthing.session("A", "B")
        b.import()
        assertEquals(a.rows(), b.rows())

        // A longer title, so the new snapshot is larger than the one B read.
        w.syncthing.now = 1_000_000_000_000
        a.edit(first, DETAILS)
        a.export()
        w.syncthing.session("A", "B")
        b.import()

        assertEquals(a.rows(), b.rows())
        assertEquals(1, w.syncthing.paths("A").count { "/snapshot-" in it })
    }

    @Test
    fun aPurgeReachesAPeerThroughTheLog() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val gone = a.create()
        a.export()
        w.syncthing.session("A", "B")
        b.import()

        a.purge(gone)
        a.export()
        w.syncthing.session("A", "B")
        // The row is live on B when the purge arrives: the import applies it all the same.
        assertEquals(setOf(gone), b.rows().keys)
        assertEquals(false, runBlocking { b.items.item(gone) }?.deleted)
        b.import()

        assertTrue(b.rows().isEmpty())
        assertTrue(w.syncthing.paths("A").none { "/snapshot-" in it })
    }

    @Test
    fun aPeerFileIsReadOnlyWhenItHasGrown() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        a.create()
        a.export()
        w.syncthing.session("A", "B")
        b.import()
        val before = w.syncthing.bytesRead

        b.import()

        assertEquals(before, w.syncthing.bytesRead)
    }

    @Test
    fun aBigFileIsMergedInChunksEachWithItsReadPosition() {
        val w = world()
        val lines = (0 until 2_500).map { "${line("r$it")}\n" }
        w.syncthing.folder("B").replace(FolderLayout.segment("A", 0), lines.joinToString("").encodeToByteArray())
        val memory = MemoryTable()
        val b = w.Device("B", extra = mapOf(ITEM to memory))

        // The first 2,000 lines are one transaction, saved 500 rows at a time.
        memory.savesLeft = 2_000 / StagedStore.CHUNK
        assertFailsWith<IllegalStateException> { b.import() }
        assertEquals(2_000, memory.rows.size)
        val firstChunk = lines.take(2_000).sumOf { it.encodeToByteArray().size }.toLong()
        assertEquals(firstChunk, runBlocking { b.db.syncDao().reads() }.single().readBytes)

        memory.savesLeft = Int.MAX_VALUE
        b.import()
        assertEquals(2_500, memory.rows.size)
    }

    /** A device's folder emptied by hand: its next file takes a name it never wrote, so an older peer reads all of it. */
    @Test
    fun aFolderEmptiedByHandGoesOnPastTheNamesItWrote() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        w.syncthing.now = 1_000
        val first = a.create()
        a.export()
        w.syncthing.session("A", "B")
        b.import()
        assertNotNull(b.rows()[first])

        val folder = w.syncthing.folder("A")
        val dir = FolderLayout.dir("A")
        folder.list(dir).forEach { folder.delete("$dir/$it") }
        w.syncthing.now = 2_000
        val second = a.create()
        a.export()
        assertEquals(listOf("log-000001.jsonl"), folder.list(dir))
        w.syncthing.session("A", "B")
        b.import()
        assertNotNull(b.rows()[second])
    }

    /** A folder emptied in part, its newest files gone: the export after it does not lower the names a later emptying goes on from. */
    @Test
    fun aFolderEmptiedInPartDoesNotLowerTheNamesItGoesOnFrom() {
        val w = world(segmentBytes = 1)
        val a = w.Device("A")
        val folder = w.syncthing.folder("A")
        val dir = FolderLayout.dir("A")
        fun seqs() = folder.list(dir).mapNotNull(FolderLayout::segmentSeq).sorted()
        repeat(3) { a.create() }
        a.export()
        val highest = seqs().last()
        assertTrue(highest > 0)

        seqs().drop(1).forEach { folder.delete(FolderLayout.segment("A", it)) }
        a.create()
        a.export()
        seqs().forEach { folder.delete(FolderLayout.segment("A", it)) }
        a.create()
        a.export()
        assertTrue(seqs().first() > highest, "${seqs()} after $highest")
    }

    /** A file written again under a name already read part way, as an older device does after its folder is emptied: read again from its start. */
    @Test
    fun aFileRewrittenUnderANameReadPartWayIsReadFromItsStart() {
        val w = world()
        val b = w.Device("B", extra = mapOf(ITEM to MemoryTable()))
        val path = FolderLayout.segment("A", 0)
        val folder = w.syncthing.folder("B")
        folder.replace(path, "${line("x")}\n".encodeToByteArray())
        b.import()

        val rewritten = "${line("y")}\n${line("z")}\n".encodeToByteArray()
        folder.replace(path, rewritten)
        b.import()

        assertNotNull(b.rows()["y"], "the line where the old file's bytes were")
        assertNotNull(b.rows()["z"])
        val read = runBlocking { b.db.syncDao().reads() }.single()
        assertEquals(headHash(rewritten, read.readBytes.toInt()), read.readHash)
    }

    @Test
    fun aLineStillBeingWrittenWaitsForItsNewline() {
        val w = world()
        val b = w.Device("B", extra = mapOf(ITEM to MemoryTable()))
        val path = FolderLayout.segment("A", 0)
        val folder = w.syncthing.folder("B")

        folder.replace(path, line("x").encodeToByteArray())
        b.import()
        assertTrue(b.rows().isEmpty())

        folder.replace(path, "${line("x")}\n".encodeToByteArray())
        b.import()
        assertNotNull(b.rows()["x"])
    }

    @Test
    fun aLineForATableThisVersionLacksIsReadAgainOnceItHasIt() {
        val w = world()
        val node = Row("future_table", "n", mapOf("a" to Group(Stamp(1, "A"), mapOf("title" to "notes"))))
        val lines = RecordCodec.encode(RowRecord(node)) + "\n{not json\n"
        w.syncthing.folder("old").replace(FolderLayout.segment("A", 0), lines.encodeToByteArray())

        val old = w.Device("old")
        assertEquals(ImportReport(changed = 0, skipped = 2), old.import())
        old.db.close()

        val upgraded = w.Device("old", extra = mapOf("future_table" to MemoryTable()))
        assertEquals(ImportReport(changed = 1, skipped = 1), upgraded.import())
    }

    /** A table as an older version saves it: the groups it knows, the rest dropped (an item's picture before Schema 30). */
    private class OlderTable(private val inner: MemoryTable, private val knows: Set<String>) : RowTable by inner {
        override suspend fun save(rows: Collection<Row>) = inner.save(rows.map { r -> r.copy(groups = r.groups.filterKeys { it in knows }) })
    }

    /** SPEC:R41: a group an older version read past, in a table it had, is applied once a new schema reads every file again. */
    @Test
    fun aGroupAnOlderVersionReadPastIsAppliedAfterTheUpgrade() {
        val w = world()
        val note = Row("future_table", "n", mapOf(
            "a" to Group(Stamp(1, "A"), mapOf("title" to "notes")),
            "b" to Group(Stamp(1, "A"), mapOf("picture" to "x")),
        ))
        w.syncthing.folder("old").replace(FolderLayout.segment("A", 0), "${RecordCodec.encode(RowRecord(note))}\n".encodeToByteArray())
        val memory = MemoryTable()

        val old = w.Device("old", extra = mapOf("future_table" to OlderTable(memory, setOf("a"))), schemaVersion = com.hazia.factotum.data.SCHEMA_VERSION - 1)
        old.import()
        assertEquals(setOf("a"), memory.rows.getValue("n").groups.keys)
        old.db.close()

        val upgraded = w.Device("old", extra = mapOf("future_table" to memory))
        upgraded.import()
        assertEquals(note, memory.rows.getValue("n"), "the group the older version dropped was never read again")
    }

    /** The table [name] as a version before Schema 37 has it: a row is saved without the fields that version does not know. */
    private class BeforeSchema37(private val name: String) : RowTable {
        lateinit var inner: RowTable
        override suspend fun load(ids: Collection<String>) = inner.load(ids)
        override suspend fun all() = inner.all()
        override suspend fun save(rows: Collection<Row>) = inner.save(rows.map { r ->
            r.copy(groups = r.groups.mapValues { (_, g) -> g.copy(values = g.values - setOf("habit_id", "occurrence_day")) })
        })
        override suspend fun delete(ids: Collection<String>) = inner.delete(ids)
        override fun fits(row: Row) = inner.fits(row)
        override fun parents(row: Row) = inner.parents(row)

        /** The device's own table of that name, once its database is open. */
        fun over(d: World.Device) { inner = d.db.syncedTables().getValue(name) }
    }

    /**
     * SPEC:R41, R50, R88: what a newer version wrote loses nothing on its way through an older one. A Log and a
     * completion say whose occurrence they name, fields added to a group the older version had; the device
     * gets them back once it is upgraded, and passes them on to one that reads only its files.
     */
    @Test
    fun fieldsAnOlderVersionDroppedAreBackAfterTheUpgrade_SPEC_R41() {
        val w = world()
        val a = w.Device("A")
        val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
        val pill = runBlocking { a.habits.create("pill", MONDAY, LocalTime(8, 0), daily) }
        val bins = runBlocking { a.items.createTask("bins", MONDAY, LocalTime(8, 0), recurrence = daily) }
        val eight = LocalDateTime(MONDAY, LocalTime(8, 0))
        runBlocking { a.habits.log(pill, eight, occurrence = eight) }
        runBlocking { a.items.resolve(bins, eight, Outcome.DONE) }

        val names = listOf(TRACKER_READING, COMPLETION)
        val before = names.associateWith(::BeforeSchema37)
        val old = w.Device("old", extra = before, schemaVersion = com.hazia.factotum.data.SCHEMA_VERSION - 1)
        before.values.forEach { it.over(old) }
        w.settle(listOf(a, old))
        fun rows(d: World.Device) = names.map { runBlocking { d.db.syncedTables().getValue(it).all() }.single() }
        assertEquals(listOf(null, null), rows(old).map { it.groups.getValue(WHOLE).values["occurrence_day"] })
        old.db.close()

        val upgraded = w.Device("old")
        w.settle(listOf(a, upgraded))
        assertEquals(rows(a), rows(upgraded), "what the older version dropped did not come back")
        // Its time changed, the day Logged stays done on both.
        runBlocking { a.items.reschedule(pill, MONDAY, LocalTime(20, 0)) }
        w.settle(listOf(a, upgraded))
        for (d in listOf(a, upgraded)) assertEquals(listOf(true), runBlocking { d.habits.day(MONDAY, Energy.HIGH) }.done.map { it.done }, d.name)

        // One that only ever meets the upgraded device: its files hold both the short lines and the whole ones.
        val third = w.Device("third")
        w.syncthing.session("old", "third")
        third.import()
        assertEquals(rows(a), rows(third))
    }

    /**
     * A pass clears what it no longer tracks a chunk at a time: one statement naming every picture or
     * file would pass the variables SQLite allows (999 on Android 11, 32766 here), and stop every pass.
     */
    @Test
    fun aPassForgetsMoreTrackedPicturesAndFilesThanOneStatementTakes() {
        val w = world()
        val b = w.Device("B")
        val many = 40_000
        // A first pass drops every read position wholesale (R41), so the tables are known before the test begins.
        b.import()
        val numbers = "WITH RECURSIVE n(i) AS (SELECT 0 UNION ALL SELECT i + 1 FROM n WHERE i < ${many - 1})"
        runBlocking {
            b.db.useWriterConnection {
                it.execSQL("INSERT INTO blob_seen (name, folder_since, local_since) $numbers SELECT 'gone' || i, 1, NULL FROM n")
                it.execSQL("INSERT INTO sync_read (path, read_bytes) $numbers SELECT 'devices/Z/gone' || i, 1 FROM n")
            }
        }
        b.import()
        runBlocking {
            assertEquals(emptyList(), b.db.blobDao().seen(), "pictures no longer anywhere were not forgotten")
            assertEquals(emptyList(), b.db.syncDao().reads().filter { it.path.startsWith("devices/Z/") }, "files no longer in the folder were not forgotten")
        }
    }

    @Test
    fun aRowThatDoesNotFitItsTableIsSkipped() {
        val w = world()
        w.syncthing.folder("B").replace(FolderLayout.segment("A", 0), "${line("x")}\n".encodeToByteArray())
        val b = w.Device("B")

        assertEquals(ImportReport(changed = 0, skipped = 1), b.import())
        assertTrue(b.rows().isEmpty())
    }

    @Test
    fun aPendingQuestionOutlivesAReopen() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val row = a.create()
        a.export()
        w.syncthing.session("A", "B")
        b.import()

        // The schedule is the group that asks (ADR 01): both sides change it since their base.
        runBlocking { a.items.reschedule(row, MONDAY) }
        runBlocking { b.items.reschedule(row, TUESDAY) }
        a.export()
        b.export()
        w.syncthing.session("A", "B")
        b.import()
        b.db.close()

        val reopened = openFactotumDatabase(File(tmp.root, "B.db")).database
        val asked = runBlocking { reopened.syncDao().asks(listOf(row)) }
        reopened.close()
        assertEquals(listOf(SCHEDULE), asked.map { it.grp })
        assertEquals(MONDAY.toString(), RecordCodec.decodeGroup(asked.single().theirs).values["start_date"])
    }

    @Test
    fun anAnswerSettlesTheQuestionOnBothDevices() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val row = a.create()
        a.export()
        w.syncthing.session("A", "B")
        b.import()
        runBlocking { a.items.reschedule(row, MONDAY) }
        runBlocking { b.items.reschedule(row, TUESDAY) }
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(listOf(Question(row, SCHEDULE)), runBlocking { d.items.questions() }, d.name)

        runBlocking { b.items.answer(Question(row, SCHEDULE), Answer.KEEP_MINE) }
        w.settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(emptyList(), runBlocking { d.items.questions() }, d.name)
            assertEquals(TUESDAY, runBlocking { d.items.item(row) }?.start, d.name)
        }
    }

    /** Changed twice here, the first change passed back before the second had left: only this device changed it. */
    @Test
    fun aDevicesOwnChangePassedBackAsksNothing_SPEC_R23() {
        val second = listOf<suspend World.Device.(String) -> Unit>({ items.reschedule(it, TUESDAY) }, { items.delete(it) })
        for ((n, change) in second.withIndex()) {
            val w = world()
            val a = w.Device("A$n")
            val b = w.Device("B$n")
            val row = a.create()
            w.settle(listOf(a, b))
            runBlocking { a.items.reschedule(row, MONDAY) }
            a.export()
            w.syncthing.session(a.name, b.name)
            b.import()
            b.export()
            w.syncthing.now += 10
            runBlocking { a.change(row) }
            w.syncthing.session(a.name, b.name)

            a.import()
            assertEquals(emptyList(), runBlocking { a.items.questions() })

            // A change made there from the first one is still asked about.
            w.syncthing.now += 10
            runBlocking { b.items.reschedule(row, TUESDAY, LocalTime(9, 0)) }
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(listOf(Question(row, SCHEDULE)), runBlocking { d.items.questions() }, d.name)
        }
    }

    @Test
    fun aSubtaskThatArrivesBeforeItsParentWaitsForIt() {
        val w = world()
        val a = w.Device("A")
        val parent = runBlocking { a.items.createTask("tax form") }
        val child = runBlocking { a.items.createTask("find receipts", parentId = parent) }
        a.export()
        val lines = w.syncthing.folder("A").read(FolderLayout.segment("A", 0))!!.decodeToString().lines().filter { it.isNotEmpty() }
        val (parentLine, childLine) = listOf(parent, child).map { id -> lines.single { "\"id\":\"$id\"" in it } }

        // The subtask reaches B in one device's file before the parent arrives in another's.
        val b = w.Device("B")
        val folder = w.syncthing.folder("B")
        folder.replace(FolderLayout.segment("X", 0), "$childLine\n".encodeToByteArray())
        b.import()
        assertEquals(emptySet(), b.rows().keys)
        assertEquals(1, runBlocking { b.db.syncDao().waiting() }.size)

        folder.replace(FolderLayout.segment("Y", 0), "$parentLine\n".encodeToByteArray())
        b.import()
        assertEquals(setOf(parent, child), b.rows().keys)
        assertEquals(emptyList(), runBlocking { b.db.syncDao().waiting() })
    }

    @Test
    fun aSubtaskWhoseParentWasPurgedIsDroppedNotKeptWaiting() {
        val w = world()
        val a = w.Device("A")
        val parent = runBlocking { a.items.createTask("tax form") }
        val child = runBlocking { a.items.createTask("find receipts", parentId = parent) }
        a.export()
        val childLine = w.syncthing.folder("A").read(FolderLayout.segment("A", 0))!!.decodeToString()
            .lines().single { "\"id\":\"$child\"" in it }
        a.purge(parent)
        a.export()
        val b = w.Device("B")
        w.syncthing.session("A", "B")
        b.import()

        w.syncthing.folder("B").replace(FolderLayout.segment("X", 0), "$childLine\n".encodeToByteArray())

        assertEquals(ImportReport(changed = 0, skipped = 1), b.import())
        assertEquals(emptyList(), runBlocking { b.db.syncDao().waiting() })
    }

    @Test
    fun aLineWaitingForItsParentIsKeptOnceThoughTwoFilesHoldIt() {
        val w = world()
        val a = w.Device("A")
        val parent = runBlocking { a.items.createTask("tax form") }
        val child = runBlocking { a.items.createTask("find receipts", parentId = parent) }
        a.export()
        val childLine = w.syncthing.folder("A").read(FolderLayout.segment("A", 0))!!.decodeToString()
            .lines().single { "\"id\":\"$child\"" in it }
        val b = w.Device("B")
        val folder = w.syncthing.folder("B")

        folder.replace(FolderLayout.segment("X", 0), "$childLine\n".encodeToByteArray())
        folder.replace(FolderLayout.segment("Y", 0), "$childLine\n".encodeToByteArray())
        b.import()

        assertEquals(1, runBlocking { b.db.syncDao().waiting() }.size)
    }

    /** [d]'s log lines in its own copy of the folder, by the id of the row each holds. */
    private fun World.lines(d: World.Device): Map<String, String> =
        syncthing.folder(d.name).read(FolderLayout.segment(d.id, 0))!!.decodeToString().lines().filter { it.isNotEmpty() }
            .associateBy { (RecordCodec.decode(it) as RowRecord).row.id }

    /** SPEC:R42: a tick that arrives before its task waits for it; one whose task was deleted for good is dropped. */
    @Test
    fun aCompletionThatArrivesBeforeItsItemWaitsAndIsDroppedOnceTheItemIsPurged() {
        val w = world()
        val a = w.Device("A")
        val nine = LocalDateTime(MONDAY, LocalTime(9, 0))
        val task = runBlocking { a.items.createTask("plants", MONDAY, LocalTime(9, 0)) }
        val gone = runBlocking { a.items.createTask("post", MONDAY, LocalTime(9, 0)) }
        runBlocking { a.items.resolve(task, nine, Outcome.DONE); a.items.resolve(gone, nine, Outcome.DONE) }
        a.export()
        val ticks = runBlocking { listOf(task, gone).map { a.db.itemDao().completionsOf(it).single().id } }
        val lines = w.lines(a)

        val b = w.Device("B")
        val folder = w.syncthing.folder("B")
        folder.replace(FolderLayout.segment("X", 0), ticks.joinToString("") { "${lines.getValue(it)}\n" }.encodeToByteArray())
        b.import()
        assertEquals(2, runBlocking { b.db.syncDao().waiting() }.size)

        val purge = PurgeRecord(gone, Stamp(a.rows().getValue(gone).groups.values.maxOf { it.stamp.hlc } + 1, "Y"))
        folder.replace(FolderLayout.segment("Y", 0), "${lines.getValue(task)}\n${RecordCodec.encode(purge)}\n".encodeToByteArray())
        b.import()

        assertEquals(mapOf(nine to Outcome.DONE), runBlocking { b.items.outcomes(task) })
        assertEquals(emptyList(), runBlocking { b.db.itemDao().completionsOf(gone) })
        assertEquals(emptyList(), runBlocking { b.db.syncDao().waiting() })
    }

    /**
     * SPEC:R42: three levels arriving the wrong way round, one file at a time: the reminder's habit is itself
     * waiting for its tracker, so the reminder waits on rather than being taken for a row that breaks the rules.
     */
    @Test
    fun aReminderWaitsWhileItsHabitWaitsForTheTracker() {
        val w = world()
        val a = w.Device("A")
        val habit = runBlocking { a.habits.create("water", MONDAY, LocalTime(8, 0)) }
        val reminder = runBlocking { a.reminders.add(habit, 0) }
        a.export()
        val tracker = requireNotNull(runBlocking { a.db.itemDao().items(listOf(habit)) }.single().trackerId)
        val lines = w.lines(a)
        val b = w.Device("B")

        listOf(reminder, habit, tracker).forEachIndexed { n, id ->
            assertEquals(n, runBlocking { b.db.syncDao().waiting() }.size)
            w.syncthing.folder("B").replace(FolderLayout.segment("X$n", 0), "${lines.getValue(id)}\n".encodeToByteArray())
            assertEquals(0, b.import().skipped, "a line was dropped at file $n")
        }

        assertEquals(listOf(reminder), runBlocking { b.reminders.of(habit) }.map { it.id })
        assertEquals(emptyList(), runBlocking { b.db.syncDao().waiting() })
    }

    /** SPEC:R42: a chain of pages in one file, its top not here yet, waits whole: each is refused for the one above, not for a rule it breaks. */
    @Test
    fun aChainOfPagesWhoseTopHasNotArrivedWaitsWhole() {
        val w = world()
        val a = w.Device("A")
        val chain = runBlocking {
            generateSequence(a.pages.create("Trip")) { above -> runBlocking { a.pages.create("Under $above", parentId = above) } }.take(5).toList()
        }
        a.export()
        val lines = w.lines(a)
        val b = w.Device("B")
        val folder = w.syncthing.folder("B")

        folder.replace(FolderLayout.segment("X", 0), chain.drop(1).joinToString("") { "${lines.getValue(it)}\n" }.encodeToByteArray())
        assertEquals(ImportReport(changed = 0, skipped = 0), b.import())
        assertEquals(4, runBlocking { b.db.syncDao().waiting() }.size)
        folder.replace(FolderLayout.segment("Y", 0), "${lines.getValue(chain.first())}\n".encodeToByteArray())
        b.import()

        for (page in chain) assertNotNull(runBlocking { b.pages.page(page) }, page)
        assertEquals(emptyList(), runBlocking { b.db.syncDao().waiting() })
    }

    /** SPEC:R41, R42: a line that breaks its table's rules costs no other line of its file, not even a page listed before the page it is under. */
    @Test
    fun aRefusedLineCostsNoPageListedBeforeItsParent() {
        val w = world()
        val a = w.Device("A")
        val event = runBlocking { a.items.createEvent("standup", MONDAY) }
        val row = a.rows().getValue(event)
        val status = row.groups.getValue(STATUS)
        val bad = RecordCodec.encode(RowRecord(row.copy(groups = row.groups + (STATUS to status.copy(values = status.values + ("status" to "PENDING"))))))
        val trip = runBlocking { a.pages.create("Trip") }
        val hotel = runBlocking { a.pages.create("Hotel", parentId = trip) }
        a.export()
        val lines = w.lines(a)
        val b = w.Device("B")

        w.syncthing.folder("B").replace(FolderLayout.segment("X", 0), "${lines.getValue(hotel)}\n${lines.getValue(trip)}\n$bad\n".encodeToByteArray())

        assertEquals(1, b.import().skipped)
        assertEquals(trip, runBlocking { b.db.pageDao().pages(listOf(hotel)) }.singleOrNull()?.parentId)
        assertEquals(emptySet(), b.rows().keys)
        assertEquals(emptyList(), runBlocking { b.db.syncDao().waiting() })
    }

    /** SPEC:R104: time logged on one device for an activity deleted forever on another goes with it everywhere, and holds up no later sync. */
    @Test
    fun timeLoggedForAnActivityDeletedForeverElsewhereGoesWithIt() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val reading = runBlocking { a.activities.create("Reading") }
        w.settle(listOf(a, b))
        w.syncthing.now = 10
        val span = runBlocking { b.time.logManual(reading, LocalDateTime(MONDAY, LocalTime(9, 0)), LocalDateTime(MONDAY, LocalTime(10, 0))) }
        assertEquals(listOf(span), runBlocking { b.db.timeDao().allSpans() }.map { it.id })
        w.syncthing.now = 20
        runBlocking { a.activities.delete(reading); a.activities.purge(reading) }
        w.settle(listOf(a, b))

        w.syncthing.now = 30
        val later = b.create()
        w.settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(emptyList(), runBlocking { d.db.timeDao().allSpans() }, d.name)
            assertEquals(emptyList(), runBlocking { d.db.syncDao().waiting() }, d.name)
            assertTrue(later in d.rows(), d.name)
        }
    }

    @Test
    fun aRowThatBreaksItsKindsRulesIsDroppedNotKeptWaiting() {
        val w = world()
        val a = w.Device("A")
        val event = runBlocking { a.items.createEvent("standup", MONDAY) }
        val row = a.rows().getValue(event)
        val status = row.groups.getValue(STATUS)
        val bad = row.copy(groups = row.groups + (STATUS to status.copy(values = status.values + ("status" to "PENDING"))))
        val b = w.Device("B")
        w.syncthing.folder("B").replace(FolderLayout.segment("A", 0), "${RecordCodec.encode(RowRecord(bad))}\n".encodeToByteArray())

        assertEquals(ImportReport(changed = 0, skipped = 1), b.import())
        assertTrue(b.rows().isEmpty())
        assertEquals(emptyList(), runBlocking { b.db.syncDao().waiting() })
    }

    @Test
    fun aSnoozeOnOneDeviceAndAnAlertChangeOnAnotherBothStayWithoutAQuestion() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val task = runBlocking { a.items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { a.reminders.add(task, -5) }
        w.settle(listOf(a, b))

        val snoozed = LocalDateTime(MONDAY, LocalTime(14, 10))
        runBlocking { a.reminders.snooze(reminder, LocalDateTime(MONDAY, LocalTime(13, 55)), snoozed) }
        runBlocking { b.reminders.setAlert(reminder, Alert(AlertKind.ALARM)) }
        w.settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(AlertKind.ALARM, runBlocking { d.reminders.alertOf(reminder) }?.kind, d.name)
            assertEquals(snoozed, runBlocking { d.reminders.firings() }.single().at, d.name)
            assertEquals(emptyList(), runBlocking { d.items.questions() }, d.name)
        }
    }

    /** SPEC:R226: the setting and a reminder's own length both reach the peer, and the length merges with no question. */
    @Test
    fun aSnoozeLengthReachesThePeer_SPEC_R226() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        runBlocking { a.settings.set(Settings.SNOOZE_LENGTH, 5L) }
        w.settle(listOf(a, b))
        val task = runBlocking { b.items.createTask("pills", MONDAY, LocalTime(8, 0)) }
        val reminder = runBlocking { b.reminders.add(task, 0) }
        w.settle(listOf(a, b))
        assertEquals(5, runBlocking { a.reminders.snoozeOf(reminder) }, "B's new reminder took the length A set")

        runBlocking { a.reminders.setSnooze(reminder, 30) }
        runBlocking { b.reminders.setAlert(reminder, Alert(AlertKind.ALARM)) }
        w.settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(30, runBlocking { d.reminders.snoozeOf(reminder) }, d.name)
            assertEquals(AlertKind.ALARM, runBlocking { d.reminders.alertOf(reminder) }?.kind, d.name)
            assertEquals(emptyList(), runBlocking { d.items.questions() }, d.name)
        }
    }

    /** SPEC:R59: each device removes one of a standalone reminder's last two; the one removed last comes back, the same on both. */
    @Test
    fun aStandaloneRemindersLastTwoRemovedOnTwoDevicesLeaveTheOneRemovedLast_SPEC_R59() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val bins = runBlocking { a.reminders.createStandalone("bins", MONDAY, LocalTime(7, 0)) }
        val atTheTime = runBlocking { a.reminders.remindersOf(bins) }.single()
        val evening = runBlocking { a.reminders.add(bins, -660) }
        w.settle(listOf(a, b))

        runBlocking { a.reminders.delete(evening, keepItem = true) }
        runBlocking { b.reminders.delete(atTheTime, keepItem = true) }
        w.settle(listOf(a, b))

        // Both devices bring back the same one, so the item keeps firing and they agree.
        val back = runBlocking { a.reminders.remindersOf(bins) }
        assertEquals(1, back.size)
        assertTrue(back.single() in listOf(atTheTime, evening))
        for (d in listOf(a, b)) {
            assertEquals(back, runBlocking { d.reminders.remindersOf(bins) }, d.name)
            assertEquals(false, runBlocking { d.items.item(bins) }?.deleted, d.name)
            assertEquals(emptyList(), runBlocking { d.items.questions() }, d.name)
        }
    }

    @Test
    fun keepingBothTimesOfAStandaloneReminderKeepsBothFiring() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val pills = runBlocking { a.reminders.createStandalone("take pills", MONDAY, LocalTime(8, 0)) }
        w.settle(listOf(a, b))
        runBlocking { a.items.reschedule(pills, MONDAY, LocalTime(9, 0)) }
        runBlocking { b.items.reschedule(pills, MONDAY, LocalTime(10, 0)) }
        w.settle(listOf(a, b))

        runBlocking { b.items.answer(Question(pills, SCHEDULE), Answer.KEEP_BOTH) }
        w.settle(listOf(a, b))

        for (d in listOf(a, b)) {
            val times = runBlocking { d.reminders.firings() }.map { it.at.time }
            assertEquals(listOf(LocalTime(9, 0), LocalTime(10, 0)), times, d.name)
        }
    }

    /** The copy's time is one of the two a person kept, so it rings as the item it was copied from does; a copy with no date cannot. */
    @Test
    fun keepingBothTimesOfATaskKeepsBothRinging_SPEC_R24() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val (call, idea) = runBlocking {
            listOf("Call the bank", "Paint the door").map { a.items.createTask(it, MONDAY, LocalTime(8, 0)) }
        }
        runBlocking { a.reminders.add(call, -5) }
        w.settle(listOf(a, b))
        runBlocking { a.items.reschedule(call, MONDAY, LocalTime(9, 0)); a.items.reschedule(idea, MONDAY, LocalTime(9, 0)); a.reminders.add(idea, 0) }
        runBlocking { b.items.reschedule(call, MONDAY, LocalTime(10, 0)); b.items.reschedule(idea, null) }
        w.settle(listOf(a, b))

        runBlocking { for (item in listOf(call, idea)) a.items.answer(Question(item, SCHEDULE), Answer.KEEP_BOTH) }
        w.settle(listOf(a, b))

        for (d in listOf(a, b)) {
            val times = runBlocking { d.reminders.firings() }.map { it.at.time }
            assertEquals(listOf(LocalTime(8, 55), LocalTime(9, 0), LocalTime(9, 55)), times, d.name)
            val undated = d.rows().values.single { it.groups.getValue(SCHEDULE).values["start_date"] == null }
            assertEquals(emptyList(), runBlocking { d.reminders.of(undated.id) }, d.name)
        }
    }

    /**
     * SPEC:R18: every synced table has its export trigger, and its rows reach a peer whole. A row is
     * made in each through the repositories (a CHOICE tracker's choice straight through the writes,
     * as no repository makes one), and a title changed on both devices makes the notice.
     */
    @Test
    fun everySyncedTableIsQueuedForExportAndRoundTrips() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val queued = mutableSetOf<String>()
        fun World.Device.queue() { queued += runBlocking { db.syncDao().outbox() }.mapNotNull { it.table } }
        val noon = LocalDateTime(MONDAY, LocalTime(12, 0))
        val notes = runBlocking {
            a.settings.set(Settings.CRISIS_CONTACTS, "Ada")
            val home = a.labels.create("Home")
            val mood = a.trackers.create("Mood", TrackerType.CHOICE)
            val calm = a.trackers.addChoice(mood, "calm")
            a.trackers.log(mood, noon, choiceId = calm)
            a.habits.addBlock(480, 540, "Morning")
            a.habits.create("Make the bed", MONDAY, takes = com.hazia.factotum.data.item.IfChoice.New(com.hazia.factotum.core.habit.Connective.AFTER, "waking"))
            val walk = a.items.createTask("walk", MONDAY, LocalTime(9, 0), recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY"))))
            a.items.resolve(walk, LocalDateTime(MONDAY, LocalTime(9, 0)), Outcome.DONE)
            a.reminders.add(walk, -5)
            a.occurrences.skip(walk, LocalDateTime(TUESDAY, LocalTime(9, 0)))
            val reading = a.activities.create("Reading")
            a.time.logManual(reading, LocalDateTime(MONDAY, LocalTime(8, 0)), LocalDateTime(MONDAY, LocalTime(9, 0)))
            a.time.addAmount(reading, 45 * 60L, MONDAY)
            a.activities.addGoal(reading, GoalPeriod.DAY, 30)
            val checkIn = a.checkIns.record(noon, energy = 0.2, pleasantness = 0.8)
            a.regulation.record(checkIn, Direction.DOWN, "rest", RegulationOutcome.HELPED, noon)
            a.ledger.logSensory(noon, 0.2, 0.4, 0.6, 0.5, 0.1)
            a.ledger.setMasked(MONDAY, MaskedLevel.SOME)
            val notes = a.pages.create("Notes")
            a.pages.addBlock(notes, content = "first line")
            a.labels.labelPage(notes, home)
            val trips = a.databases.create("Trips")
            val people = a.databases.create("People")
            val status = a.databases.addProperty(trips, "Status", PropertyType.SELECT)
            val done = a.databases.addOption(status, "done")
            val tags = a.databases.addProperty(trips, "Tags", PropertyType.MULTI_SELECT)
            val urgent = a.databases.addOption(tags, "urgent")
            val with = a.databases.addRelation(trips, "With", people)
            val rome = a.pages.create("Rome", parentId = trips)
            val ada = a.pages.create("Ada", parentId = people)
            a.databases.setOption(rome, status, done)
            a.databases.pick(rome, tags, urgent)
            a.databases.link(rome, with, ada)
            a.databases.addView(trips, "Board", ViewType.BOARD)
            a.relations.relate(notes, rome)
            val canvas = a.canvases.create("Ideas")
            val one = a.canvases.addText(canvas, 0.0, 0.0, "one")
            val two = a.canvases.addText(canvas, 100.0, 0.0, "two")
            a.canvases.addEdge(one, two)
            val packing = a.checklists.create("Packing")
            a.checklists.addItem(packing, "passport")
            a.charts.create(ChartType.LINE, 30, listOf(SourceKind.ACTIVITY to reading))
            notes
        }
        a.queue()
        w.settle(listOf(a, b))

        // A title changed on both devices: the earlier is kept, and its notice is a synced row.
        w.syncthing.now = 10
        runBlocking { a.pages.rename(notes, "Notes from A") }
        w.syncthing.now = 20
        runBlocking { b.pages.rename(notes, "Notes from B") }
        a.export()
        b.export()
        w.syncthing.session("A", "B")
        for (d in listOf(a, b)) {
            d.import()
            d.queue()
        }
        w.settle(listOf(a, b))

        assertEquals(SYNCED_TABLES.toSet(), queued)
        for (table in SYNCED_TABLES) {
            val held = runBlocking { a.db.syncedTables().getValue(table).all() }.sortedBy { it.id }
            assertTrue(held.isNotEmpty(), "no $table row was made")
            assertEquals(held, runBlocking { b.db.syncedTables().getValue(table).all() }.sortedBy { it.id }, table)
        }
    }

    /** SPEC:R27: the registry never shrinks, so it is looked up by id, never loaded whole: an import touching one purged id reads one registry row. */
    @Test
    fun anImportTouchingOnePurgedIdReadsOneRegistryRow() {
        val w = world()
        val a = w.Device("A")
        val reads = RegistryReads()
        val b = w.Device("B", open = reads::database)
        val ids = (0 until 30).map { a.create() }
        val late = a.rows().getValue(ids.first())
        ids.forEach(a::purge)
        a.export()
        w.syncthing.session("A", "B")
        b.import()
        assertEquals(30, runBlocking { b.db.syncDao().purges() }.size)

        // An old copy of one purged row turns up in another file: the import looks up that id alone.
        w.syncthing.folder("B").replace(FolderLayout.segment("X", 0), "${RecordCodec.encode(RowRecord(late))}\n".encodeToByteArray())
        reads.rows.set(0)
        assertEquals(ImportReport(changed = 0, skipped = 0), b.import())

        assertEquals(1, reads.rows.get())
        assertTrue(b.rows().isEmpty())
    }

    /**
     * SPEC:R27: the registry keeps a row's latest purge. One this device already holds, or an
     * earlier one, changes nothing and is not exported again; a later one raises the entry.
     */
    @Test
    fun aPurgeAlreadyHeldOrAnEarlierOneChangesNothingAndALaterOneRaisesIt() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val id = a.create()
        a.purge(id)
        a.export()
        w.syncthing.session("A", "B")
        b.import()
        fun registry() = runBlocking { b.db.syncDao().purges() }.map { it.id to it.stamp() }
        val held = registry().single().second
        val folder = w.syncthing.folder("B")
        fun arrives(seq: Long, stamp: Stamp): ImportReport {
            folder.replace(FolderLayout.segment("X", seq), "${RecordCodec.encode(PurgeRecord(id, stamp))}\n".encodeToByteArray())
            return b.import()
        }

        // The same purge again, as a replayed log brings it, and an earlier one from a device that purged it first.
        assertEquals(ImportReport(changed = 0, skipped = 0), arrives(0L, held))
        assertEquals(ImportReport(changed = 0, skipped = 0), arrives(1L, Stamp(held.hlc - 1, "X")))
        assertEquals(listOf(id to held), registry())

        // A later one, made by a device that purged the row again after an edit brought it back there.
        val later = Stamp(held.hlc + 1, "X")
        assertEquals(ImportReport(changed = 1, skipped = 0), arrives(2L, later))
        assertEquals(listOf(id to later), registry())
    }

    /**
     * SPEC:R26: a peer's older version read again from the folder, as a log or a slow device's snapshot brings it,
     * moves no base and replaces no question, so the peer's next change is still asked about.
     */
    @Test
    fun anOldVersionReadAgainFromTheFolderMovesNoBaseAndNoQuestion() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val task = runBlocking { a.items.createTask("dentist", MONDAY) }
        w.settle(listOf(a, b))
        val folder = w.syncthing.folder("A")
        val first = "${RecordCodec.encode(RowRecord(b.rows().getValue(task)))}\n"
        fun asked() = runBlocking { a.items.questions() }
        fun replayed(seq: Long, line: String) {
            folder.replace(FolderLayout.segment("X", seq), line.encodeToByteArray())
            a.import()
        }

        // A changed it since: the version both had, read again, is no clash and is not taken for B's latest.
        w.syncthing.now = 10
        runBlocking { a.items.reschedule(task, TUESDAY) }
        replayed(0, first)
        assertEquals(emptyList(), asked())
        w.syncthing.now = 20
        runBlocking { b.items.reschedule(task, MONDAY.plus(2, DateTimeUnit.DAY)) }
        val second = "${RecordCodec.encode(RowRecord(b.rows().getValue(task)))}\n"
        b.export()
        w.syncthing.session("A", "B")
        a.import()
        assertEquals(listOf(Question(task, SCHEDULE)), asked())

        // The question then follows B's latest, and B's earlier answer to it, read again, does not take its place.
        w.syncthing.now = 30
        runBlocking { b.items.reschedule(task, MONDAY.plus(3, DateTimeUnit.DAY)) }
        b.export()
        w.syncthing.session("A", "B")
        a.import()
        replayed(1, second)
        assertEquals(listOf(Question(task, SCHEDULE)), asked())
        runBlocking { a.items.answer(Question(task, SCHEDULE), Answer.TAKE_THEIRS) }
        assertEquals(MONDAY.plus(3, DateTimeUnit.DAY), runBlocking { a.items.item(task) }?.start)
    }

    /**
     * SPEC:R27: a row deleted forever, brought back by an edit made before that was seen, and deleted
     * forever again by a device that saw the edit, stays gone on every device, whichever order the
     * two deletes and the edit reach it in: a device catching up reads the second delete first.
     * End to end: R28's re-read of every file also holds this, so the registry's own order is
     * pinned by the held test and the backup test.
     */
    @Test
    fun aRowDeletedForeverAgainAfterAnEditBroughtItBackStaysGoneEverywhere() {
        val w = world()
        val laptop = w.Device("L")
        val phone = w.Device("P")
        val desktop = w.Device("D")
        val tablet = w.Device("T")
        val id = laptop.create()
        laptop.export()
        w.syncthing.session("L", "P")
        phone.import()

        // The laptop deletes it forever; the phone, not yet told, edits it after.
        laptop.purge(id)
        laptop.export()
        w.syncthing.now += 1_000
        phone.edit(id, DETAILS)
        phone.export()

        // The desktop gets both: the edit is newer than the delete, so the row comes back, and is deleted forever again.
        w.syncthing.session("L", "D")
        w.syncthing.session("P", "D")
        desktop.import()
        assertTrue(id in desktop.rows(), "the edit made after the first delete did not bring the row back")
        w.syncthing.now += 1_000
        desktop.purge(id)
        desktop.export()

        // The tablet hears from the desktop first, then from the laptop and the phone in a later read:
        // the earlier delete and the edit arrive after the later delete; then everyone syncs.
        w.syncthing.session("D", "T")
        tablet.import()
        for (from in listOf("L", "P")) w.syncthing.session(from, "T")
        tablet.import()
        assertFalse(id in tablet.rows(), "a device catching up brought back a row deleted forever after its last edit")
        tablet.export()
        val devices = listOf(laptop, phone, desktop, tablet)
        repeat(2) {
            for (a in devices) for (b in devices) if (a !== b) w.syncthing.session(a.name, b.name)
            devices.forEach { it.import(); it.export() }
        }
        for (d in devices) assertFalse(id in d.rows(), "${d.name} still holds a row deleted forever after its last edit")
    }

    /** SPEC:R27: one file naming a row's delete forever twice, with an edit between, keeps the later delete: the edit does not bring the row back. */
    @Test
    fun twoDeletesForeverInOneFileKeepTheLater() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        b.import()
        val id = a.create()
        val edited = a.rows().getValue(id)
        val e = edited.newest
        val lines = listOf(PurgeRecord(edited.id, Stamp(e.hlc - 1, "X")), RowRecord(edited), PurgeRecord(edited.id, Stamp(e.hlc + 1, "X")))
        w.syncthing.folder("B").replace(FolderLayout.segment("X", 0), lines.joinToString("") { "${RecordCodec.encode(it)}\n" }.encodeToByteArray())
        b.import()

        assertFalse(edited.id in b.rows(), "an edit between two deletes forever brought the row back")
        assertEquals(listOf(edited.id to Stamp(e.hlc + 1, "X")), runBlocking { b.db.syncDao().purges() }.map { it.id to it.stamp() })
    }

    /** SPEC:R36, requirement 1: a firing is device state, so working out the next firings writes nothing that syncs. */
    @Test
    fun aReminderFiringLeavesTheOutboxEmpty() {
        val w = world()
        val a = w.Device("A")
        val task = runBlocking { a.items.createTask("call", MONDAY, LocalTime(14, 0)) }
        runBlocking { a.reminders.add(task, -5) }
        runBlocking { a.reminders.createStandalone("take pills", MONDAY, LocalTime(8, 0)) }
        a.export()
        assertEquals(emptyList(), runBlocking { a.db.syncDao().outbox() })

        val due = runBlocking { a.reminders.firings() }
        val later = runBlocking { a.reminders.firings(after = due.first().at) }

        assertEquals(listOf(LocalTime(8, 0), LocalTime(13, 55)), due.map { it.at.time })
        assertEquals(listOf(LocalTime(13, 55)), later.map { it.at.time })
        assertEquals(emptyList(), runBlocking { a.db.syncDao().outbox() })
    }

    /** SPEC:R40: a file shorter than what was read was rewritten under the reader (a torn SAF write), so it is read again from its start. */
    @Test
    fun aFileThatShrankIsReadAgainFromTheStart() {
        val w = world()
        val memory = MemoryTable()
        val b = w.Device("B", extra = mapOf(ITEM to memory))
        val path = FolderLayout.segment("A", 0)
        val folder = w.syncthing.folder("B")
        folder.replace(path, "${line("first")}\n${line("second")}\n".encodeToByteArray())
        b.import()
        assertEquals(setOf("first", "second"), memory.rows.keys)

        val shorter = "${line("z")}\n".encodeToByteArray()
        folder.replace(path, shorter)
        b.import()

        assertNotNull(memory.rows["z"])
        assertEquals(shorter.size.toLong(), runBlocking { b.db.syncDao().reads() }.single().readBytes)
    }

    /** SPEC:R48: only the schedule asks; the details, status and notes groups changed on two devices merge silently, the later write standing. */
    @Test
    fun theDetailsAndStatusGroupsChangedOnTwoDevicesMergeWithNoQuestion() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val row = a.create()
        w.settle(listOf(a, b))

        w.syncthing.now = 10
        runBlocking { a.items.rename(row, "from A"); a.items.setImportance(row, 1); a.items.setNotes(row, "notes from A") }
        w.syncthing.now = 20
        runBlocking { b.items.rename(row, "from B"); b.items.setImportance(row, 3); b.items.setNotes(row, "notes from B") }
        w.settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(emptyList(), runBlocking { d.items.questions() }, d.name)
            val item = assertNotNull(runBlocking { d.items.item(row) }, d.name)
            assertEquals("from B", item.title, d.name)
            assertEquals(3L, item.importance, d.name)
            assertEquals("notes from B", item.notes, d.name)
        }
    }

    /** SPEC:R50: one occurrence resolved on two devices leaves two log rows, and reads take the later stamp. */
    @Test
    fun oneOccurrenceResolvedOnTwoDevicesReadsOneResultTheLater() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val nine = LocalDateTime(MONDAY, LocalTime(9, 0))
        val task = runBlocking { a.items.createTask("plants", MONDAY, LocalTime(9, 0)) }
        w.settle(listOf(a, b))

        w.syncthing.now = 10
        runBlocking { b.items.resolve(task, nine, Outcome.SKIPPED) }
        w.syncthing.now = 20
        runBlocking { a.items.resolve(task, nine, Outcome.DONE) }
        w.settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(2, runBlocking { d.db.itemDao().completionsOf(task) }.size, d.name)
            assertEquals(mapOf(nine to Outcome.DONE), runBlocking { d.items.outcomes(task) }, d.name)
        }
    }

    /** What Today lists as open on Monday, each with how many subtasks it has. */
    private fun World.Device.open(): Map<String, Int> =
        runBlocking { app.today.today(MONDAY) }.let { it.earlier.open + it.agenda.open }.associate { it.title to it.subtasks }

    private fun World.Device.found(word: String): List<String> = runBlocking { SearchRepository(db).search(word, LocalDateTime(2026, 10, 5, 12, 0)) }.map { it.id }

    private fun World.Device.gone(ids: List<String>): List<Boolean> = ids.map { runBlocking { items.item(it) }!!.deleted }

    /** SPEC:R51: two moves apart make a second level: it shows under the top task, and goes and comes back with it. */
    @Test
    fun aSecondLevelMadeApartGoesWithTheTopTask_SPEC_R51() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val ids = runBlocking { listOf("move house", "kitchen", "pack pans").map { a.items.createTask(it, MONDAY) } }
        val (house, kitchen, pans) = ids
        w.settle(listOf(a, b))

        runBlocking { a.items.setParent(pans, kitchen) }
        runBlocking { b.items.setParent(kitchen, house) }
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals(mapOf("move house" to 2), d.open(), d.name)
            assertEquals(setOf(kitchen, pans), runBlocking { d.items.subtasks(house) }.map { it.id }.toSet(), d.name)
        }

        runBlocking { a.items.delete(house) }
        w.settle(listOf(a, b))
        assertEquals(listOf(true, true, true), b.gone(ids))
        assertEquals(listOf(house), runBlocking { b.items.trashed() }.map { it.id })
        assertFailsWith<IllegalArgumentException> { runBlocking { b.items.restore(pans) } }

        runBlocking { b.items.restore(house) }
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(listOf(false, false, false), d.gone(ids), d.name)
    }

    /** SPEC:R51: two tasks put under each other apart both stand on their own, and neither goes with the other. */
    @Test
    fun tasksPutUnderEachOtherApartStandOnTheirOwn_SPEC_R51() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val bank = runBlocking { a.items.createTask("call bank", MONDAY, LocalTime(9, 0)) }
        val post = runBlocking { a.items.createTask("call post", MONDAY, LocalTime(10, 0)) }
        val reminder = runBlocking { a.reminders.add(post, 0) }
        w.settle(listOf(a, b))

        runBlocking { a.items.setParent(bank, post) }
        runBlocking { b.items.setParent(post, bank) }
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals(mapOf("call bank" to 0, "call post" to 0), d.open(), d.name)
            assertEquals(setOf(bank, post), d.found("call").toSet(), d.name)
        }

        runBlocking { a.items.delete(bank) }
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals(mapOf("call post" to 0), d.open(), d.name)
            assertEquals(listOf(post), d.found("call"), d.name)
            assertEquals(listOf(bank), runBlocking { d.items.trashed() }.map { it.id }, d.name)
        }

        runBlocking { a.items.purge(bank) }
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals(setOf(post), d.rows().keys, d.name)
            assertEquals(listOf(reminder), runBlocking { d.reminders.firings() }.map { it.reminderId }, d.name)
        }
    }

    /** SPEC:R51: a task put under one the other device ticks Done stays open and shows on its own until that one is open again. */
    @Test
    fun aTaskPutUnderOneDoneApartShowsOnItsOwn_SPEC_R51() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val trip = runBlocking { a.items.createTask("shopping trip", MONDAY) }
        val jeans = runBlocking { a.items.createTask("shopping jeans", MONDAY) }
        w.settle(listOf(a, b))

        runBlocking { a.items.setParent(jeans, trip) }
        // One with no day of its own shows on its task's.
        runBlocking { a.items.createTask("shopping bags", parentId = trip) }
        runBlocking { b.items.setStatus(trip, TaskStatus.DONE) }
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals(mapOf("shopping jeans" to 0, "shopping bags" to 0), d.open(), d.name)
            assertEquals(3, d.found("shopping").size, d.name)
        }

        runBlocking { b.items.setStatus(trip, TaskStatus.PENDING) }
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(mapOf("shopping trip" to 2), d.open(), d.name)
    }

    /** SPEC:R51, R127: a task put under one the other device deletes reads as deleted with it, its reminder quiet, until that one is restored. */
    @Test
    fun aTaskPutUnderOneDeletedApartIsQuietUntilThatOneIsBack_SPEC_R51() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val trip = runBlocking { a.items.createTask("shopping trip", MONDAY) }
        val jeans = runBlocking { a.items.createTask("shopping jeans", MONDAY, LocalTime(9, 0)) }
        val reminder = runBlocking { a.reminders.add(jeans, 0) }
        w.settle(listOf(a, b))

        runBlocking { a.items.setParent(jeans, trip) }
        runBlocking { b.items.delete(trip) }
        w.settle(listOf(a, b))
        val midnight = LocalDateTime(MONDAY, LocalTime(0, 0))
        val evening = LocalDateTime(MONDAY, LocalTime(20, 0))
        for (d in listOf(a, b)) {
            assertEquals(emptyList(), runBlocking { d.reminders.firings() }, d.name)
            assertEquals(emptyList(), runBlocking { d.reminders.coming(midnight, evening) }, d.name)
            assertEquals(emptyList(), runBlocking { d.reminders.missed(midnight, evening) }, d.name)
            assertEquals(emptyMap(), d.open(), d.name)
            assertEquals(emptyList(), runBlocking { d.app.today.reminders(MONDAY) { d.reminders.firings(it) } }.rows, d.name)
            assertEquals(emptyList(), d.found("shopping"), d.name)
            assertEquals(listOf(trip), runBlocking { d.items.trashed() }.map { it.id }, d.name)
        }

        runBlocking { a.items.restore(trip) }
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals(listOf(reminder), runBlocking { d.reminders.firings() }.map { it.reminderId }, d.name)
            assertEquals(listOf(reminder), runBlocking { d.reminders.coming(midnight, evening) }.map { it.reminderId }, d.name)
            assertEquals(listOf(reminder), runBlocking { d.reminders.missed(midnight, evening) }.map { it.reminderId }, d.name)
            assertEquals(mapOf("shopping trip" to 1), d.open(), d.name)
        }
    }

    /** SPEC:R51: a task given a repeat while the other device puts it under another stands on its own, for a subtask does not repeat. */
    @Test
    fun aTaskThatRepeatsApartStandsOnItsOwn_SPEC_R51() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val trip = runBlocking { a.items.createTask("trip", MONDAY) }
        val bins = runBlocking { a.items.createTask("bins", MONDAY, LocalTime(9, 0)) }
        w.settle(listOf(a, b))

        runBlocking { a.items.setParent(bins, trip) }
        runBlocking { b.items.setRecurrence(bins, Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))) }
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(mapOf("trip" to 0, "bins" to 0), d.open(), d.name)

        // The trip's Done, Delete and Delete forever are the trip's alone.
        runBlocking { a.items.setStatus(trip, TaskStatus.DONE) }
        a.purge(trip)
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(TaskStatus.PENDING, runBlocking { d.items.item(bins) }?.status, d.name)
    }

    /** A record of a row in a table only [MemoryTable] would take: one group, no item fields. */
    private fun line(id: String) =
        RecordCodec.encode(RowRecord(Row(ITEM, id, mapOf("a" to Group(Stamp(1, "A"), mapOf("v" to id))))))

    private companion object {
        val MONDAY = LocalDate(2026, 10, 5)
        val TUESDAY = MONDAY.plus(1, DateTimeUnit.DAY)
    }
}
