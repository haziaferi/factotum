package com.hazia.factotum.data.item

import androidx.room.execSQL
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import com.hazia.factotum.core.checkin.Direction
import com.hazia.factotum.core.checkin.MaskedLevel
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.checkin.CHECK_IN
import com.hazia.factotum.data.checkin.MASKING_ENTRY
import com.hazia.factotum.data.checkin.REGULATION_EVENT
import com.hazia.factotum.data.checkin.SENSORY_LOG
import com.hazia.factotum.data.isConstraintViolation
import com.hazia.factotum.data.label.LabelRepository
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.reminder.REMINDER
import com.hazia.factotum.data.settings.MemorySecretStore
import com.hazia.factotum.data.settings.SettingsRepository
import com.hazia.factotum.data.sync.AskEntity
import com.hazia.factotum.data.sync.FolderLayout
import com.hazia.factotum.data.sync.RecordCodec
import com.hazia.factotum.data.sync.RowRecord
import com.hazia.factotum.data.sync.World
import com.hazia.factotum.data.sync.loadClock
import com.hazia.factotum.data.syncedTables
import com.hazia.factotum.data.time.TIME_SPAN
import com.hazia.factotum.data.tracker.TRACKER_READING
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** ADR 02's cases (`decisions/cases/02-task.jsonl`) against the real database and repository. */
class ItemCasesTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: FactotumDatabase
    private lateinit var items: ItemRepository
    private lateinit var today: TodayRepository
    private var now = 1_000L

    @Before fun open() {
        db = openFactotumDatabase(File(tmp.root, "items.db")).database
        var n = 0
        val clock = runBlocking { db.syncDao().loadClock("A") { now } }
        val writes = LocalWrites(db, clock)
        val newId = { "id-$now-${n++}" }
        items = ItemRepository(db, writes, newId = newId)
        val settings = SettingsRepository(db, writes, MemorySecretStore())
        today = TodayRepository(db, writes, items, OccurrenceRepository(db, writes, newId, settings), LabelRepository(db, writes, newId), settings)
    }

    @After fun close() = db.close()

    /** ADR 02's fixture: an event, a timed task, two whole-day tasks, and a subtask with no date. */
    private class Monday(val event: String, val call: String, val tax: String, val plants: String)

    private fun monday() = runBlocking {
        val event = items.createEvent("standup", MONDAY, LocalTime(10, 0), MONDAY, LocalTime(11, 0))
        val call = items.createTask("call", MONDAY, LocalTime(14, 0), capacityRank = 3)
        val tax = items.createTask("tax form", MONDAY, due = LocalDate(2026, 10, 9), capacityRank = 1)
        val plants = items.createTask("plants", MONDAY, capacityRank = 2)
        items.createTask("find receipts", parentId = tax)
        Monday(event, call, tax, plants)
    }

    @Test
    fun tendrilTimeline_timedItemsInTimeOrderThenWholeDayOnes() {
        val m = monday()
        // A recurring task from two weeks before, due at noon on this Monday too.
        val meds = runBlocking { items.createTask("meds", LocalDate(2026, 9, 21), LocalTime(12, 0), recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=WEEKLY")))) }

        val day = runBlocking { today.today(MONDAY) }.agenda.open

        assertEquals(listOf(m.event, meds, m.call, m.tax, m.plants), day.map { it.itemId })
        assertEquals(LocalDateTime(MONDAY, LocalTime(12, 0)), day[1].occurrence)
    }

    /** SPEC:R55: the rows of one date as they are stored, the timed ones first; a series is its start date's alone. */
    @Test
    fun theStoredRowsOfADateComeInTimeOrder() {
        val m = monday()

        assertEquals(listOf(m.event, m.call, m.tax, m.plants), runBlocking { items.day(MONDAY, showReminders = false) }.map { it.id })
    }

    /** SPEC:R41: every reader parses these texts, so a row holding one that is no date or time is refused as it arrives. */
    @Test
    fun aRowWhoseDateOrTimeIsNoneDoesNotFitItsTable_SPEC_R41() {
        val w = World(tmp.root, 1)
        try {
            val a = w.Device("A")
            val meds = runBlocking { a.habits.create("meds", MONDAY, LocalTime(8, 0)) }
            val call = runBlocking { a.items.createTask("call", MONDAY, LocalTime(14, 0)) }
            val reminder = runBlocking { a.reminders.add(call, -5) }
            runBlocking { a.items.resolve(call, LocalDateTime(MONDAY, LocalTime(14, 0)), Outcome.DONE) }
            runBlocking { a.habits.log(meds, LocalDateTime(MONDAY, LocalTime(8, 5)), occurrence = LocalDateTime(MONDAY, LocalTime(8, 0))) }
            val span = runBlocking { a.time.start(call, LocalDateTime(MONDAY, LocalTime(14, 0))) }
            val noon = LocalDateTime(MONDAY, LocalTime(12, 0))
            runBlocking {
                val calm = a.checkIns.record(noon, energy = 0.2, pleasantness = 0.8)
                a.regulation.record(calm, Direction.UP, "walk", com.hazia.factotum.core.checkin.Outcome.HELPED, noon)
                a.ledger.logSensory(noon, 0.1, 0.2, 0.3, 0.4, 0.5)
                a.ledger.setMasked(MONDAY, MaskedLevel.entries.first())
            }
            val tables = a.db.syncedTables()
            fun row(table: String, id: String? = null) = runBlocking { tables.getValue(table).all() }.first { id == null || it.id == id }
            fun with(row: Row, group: String, field: String, value: Any?) =
                row.copy(groups = row.groups + (group to row.groups.getValue(group).let { it.copy(values = it.values + (field to value)) }))
            val texts = listOf(
                row(ITEM, call) to (SCHEDULE to listOf("start_date", "start_time", "end_date", "end_time", "due_date", "pause_from", "pause_until")),
                row(COMPLETION) to (WHOLE to listOf("occurrence")),
                row(TRACKER_READING) to (WHOLE to listOf("at", "occurrence")),
                row(REMINDER, reminder) to ("alert" to listOf("anchor_time")),
                row(REMINDER, reminder) to (STATUS to listOf("snoozed_until", "snoozed_from")),
                row(TIME_SPAN, span) to ("kept" to listOf("kept_at")),
                row(CHECK_IN) to ("said" to listOf("at", "day")),
                row(SENSORY_LOG) to ("said" to listOf("at")),
                row(MASKING_ENTRY) to ("made" to listOf("day")),
                row(REGULATION_EVENT) to ("said" to listOf("at")),
            )
            for ((row, fields) in texts) {
                val table = tables.getValue(row.table)
                assertTrue(table.fits(row), row.table)
                for (field in fields.second) assertFalse(table.fits(with(row, fields.first, field, "2026-13-01")), "${row.table}.$field")
            }

            // From a peer's file, the bad line is counted and left out, and what it would have broken still reads.
            val bad = with(row(ITEM, call).copy(id = "bad"), SCHEDULE, "start_date", "2026-13-01")
            val b = w.Device("B")
            w.syncthing.folder("B").replace(FolderLayout.segment("X", 0), "${RecordCodec.encode(RowRecord(bad))}\n".encodeToByteArray())
            assertEquals(1, b.import().skipped)
            assertNull(b.rows()["bad"])
            assertEquals(emptyList(), runBlocking { b.reminders.firings() })
        } finally {
            w.close()
        }
    }

    /** A version before the check could store such a text: the row still takes a peer's change, a tick and a deletion, and no pass stops at it. */
    @Test
    fun aRowStoredWithADateThatIsNoneStillTakesChangesAndStopsNoPass_SPEC_R41() {
        val w = World(tmp.root, 1)
        try {
            val a = w.Device("A")
            val call = runBlocking { a.items.createTask("call", MONDAY, LocalTime(14, 0)) }
            val good = a.rows().getValue(call)
            runBlocking { a.db.itemDao().let { dao -> dao.putItems(dao.items(listOf(call)).map { it.copy(dueDate = "2026-13-01") }) } }

            val status = good.groups.getValue(STATUS)
            val ranked = good.copy(groups = good.groups + (STATUS to Group(Stamp(status.stamp.hlc + 1, "X"), status.values + ("importance" to 3L))))
            w.syncthing.folder("A").replace(FolderLayout.segment("X", 0), "${RecordCodec.encode(RowRecord(ranked))}\n".encodeToByteArray())
            assertEquals(0, a.import().skipped)
            assertEquals(3L, a.rows().getValue(call).groups.getValue(STATUS).values["importance"])

            runBlocking { a.items.setStatus(call, TaskStatus.DONE) }
            runBlocking { a.items.delete(call) }
            val row = a.rows().getValue(call)
            assertEquals("DONE", row.groups.getValue(STATUS).values["status"])
            assertNotNull(row.groups.getValue(SCHEDULE).values["deleted_at"])
        } finally {
            w.close()
        }
    }

    @Test
    fun aRestoredTaskBringsBackTheSubtasksItsDeletionTookAndNotOneDeletedBefore() {
        val parent = runBlocking { items.createTask("tax form", MONDAY) }
        val receipts = runBlocking { items.createTask("find receipts", parentId = parent) }
        val copies = runBlocking { items.createTask("make copies", parentId = parent) }
        runBlocking { items.delete(copies) }
        runBlocking { items.delete(parent) }

        // The Trash shows each thing once: the receipts come back with their parent.
        assertEquals(listOf(parent, copies), runBlocking { items.trashed() }.map { it.id })
        assertFailsWith<IllegalArgumentException> { runBlocking { items.restore(copies) } }

        runBlocking { items.restore(parent) }
        assertEquals(listOf(false, false, true), listOf(parent, receipts, copies).map { runBlocking { items.item(it) }!!.deleted })
        assertEquals(listOf(copies), runBlocking { items.trashed() }.map { it.id })

        runBlocking { items.restore(copies) }
        assertEquals(false, runBlocking { items.item(copies) }!!.deleted)
        assertFailsWith<IllegalArgumentException> { runBlocking { items.restore(copies) } }
    }

    @Test
    fun tendrilSubtaskCascade_aDeletedParentTakesItsSubtasks() {
        val parent = runBlocking { items.createTask("tax form", MONDAY) }
        val child = runBlocking { items.createTask("find receipts", parentId = parent) }

        runBlocking { items.delete(parent) }

        assertTrue(runBlocking { items.item(child) }!!.deleted)
    }

    @Test
    fun tendrilSubtaskCascade_aPurgedParentTakesItsSubtasksAndCompletions() {
        val parent = runBlocking { items.createTask("tax form", MONDAY) }
        val child = runBlocking { items.createTask("find receipts", parentId = parent) }
        runBlocking { items.resolve(parent, LocalDateTime(MONDAY, LocalTime(0, 0)), Outcome.DONE) }
        // Delete forever is the Trash's (owner, 2026-10-09).
        assertFailsWith<IllegalArgumentException> { runBlocking { items.purge(parent) } }

        runBlocking { items.delete(parent) }
        runBlocking { items.purge(parent) }

        assertNull(runBlocking { items.item(child) })
        assertEquals(emptyMap(), runBlocking { items.outcomes(parent) })
    }

    @Test
    fun tendrilCompletionLog_eachOccurrenceKeepsItsOutcomeAndNoOtherStatusIsTaken() {
        val task = runBlocking { items.createTask("plants", MONDAY) }
        runBlocking {
            items.resolve(task, LocalDateTime(MONDAY, LocalTime(0, 0)), Outcome.DONE)
            items.resolve(task, LocalDateTime(2026, 10, 12, 0, 0), Outcome.SKIPPED)
        }

        assertEquals(mapOf(LocalDateTime(MONDAY, LocalTime(0, 0)) to Outcome.DONE, LocalDateTime(2026, 10, 12, 0, 0) to Outcome.SKIPPED), runBlocking { items.outcomes(task) })
        refused("UPDATE completion SET status = 'PENDING'")
    }

    @Test
    fun tendrilPlannedAndDue_aTaskHasAPlannedDayAndASeparateDeadline() {
        val task = runBlocking { items.createTask("tax form", MONDAY, due = LocalDate(2026, 10, 9)) }

        val read = runBlocking { items.item(task) }!!

        assertEquals(MONDAY, read.start)
        assertEquals(LocalDate(2026, 10, 9), read.due)
    }

    @Test
    fun equipoiseCapacityQuery_oneSlotGetsTheRankOneTask() {
        val m = monday()

        assertEquals(listOf(m.tax), runBlocking { items.capacity(MONDAY, 1) }.map { it.id })
        assertEquals(listOf(m.tax, m.plants, m.call), runBlocking { items.capacity(MONDAY, 5) }.map { it.id })
    }

    @Test
    fun equipoiseCapacityIgnoresEvents_theQueryNeverScansTheTable() {
        monday()
        val sql = CAPACITY_QUERY.replace(":date", "'$MONDAY'").replace(":n", "1")

        val plan = runBlocking {
            db.useReaderConnection { c ->
                c.usePrepared("EXPLAIN QUERY PLAN $sql") { s -> buildList { while (s.step()) add(s.getText(3)) } }
            }
        }

        assertTrue(plan.any { "USING INDEX item_kind_date" in it }, plan.toString())
        assertTrue(plan.none { it.startsWith("SCAN item") }, plan.toString())
    }

    @Test
    fun sharedEventHasNoTaskState_theDatabaseRefusesIt() {
        val m = monday()

        refused("UPDATE item SET status = 'PENDING' WHERE id = '${m.event}'")
        refused("UPDATE item SET due_date = '2026-10-09' WHERE id = '${m.event}'")
        refused("UPDATE item SET capacity_rank = 1 WHERE id = '${m.event}'")
        refused("UPDATE item SET end_time = '15:00' WHERE id = '${m.call}'")
        refused("UPDATE item SET kind = 'NOTE' WHERE id = '${m.call}'")
    }

    @Test
    fun sharedOneIdSpace_theSyncLayerFindsATaskOrEventByIdAlone() {
        val m = monday()

        val found = runBlocking { db.syncedTables().getValue(ITEM).load(listOf(m.event, m.call)) }

        assertEquals(setOf(m.event, m.call), found.map { it.id }.toSet())
    }

    @Test
    fun theKindRulesHoldAfterAReopen() {
        val m = monday()
        db.close()
        open()

        refused("UPDATE item SET status = 'DONE' WHERE id = '${m.event}'")
    }

    @Test
    fun eachWriteSavesTheClockWithIt() {
        now = 50_000
        runBlocking { items.createTask("call") }
        db.close()
        now = 0
        open()

        val id = runBlocking { items.createTask("later") }

        assertTrue(runBlocking { items.item(id) } != null)
        assertTrue(runBlocking { db.syncedTables().getValue(ITEM).load(listOf(id)) }.single().newest.hlc > 50_000)
    }

    @Test
    fun aTaskMarkedDoneLeavesTheCapacityDayAndARankMovesItUp() {
        val m = monday()

        runBlocking {
            items.setStatus(m.tax, TaskStatus.DONE)
            items.setCapacityRank(m.call, 0)
        }

        assertEquals(TaskStatus.DONE, runBlocking { items.item(m.tax) }?.status)
        assertEquals(listOf(m.call, m.plants), runBlocking { items.capacity(MONDAY, 5) }.map { it.id })
    }

    @Test
    fun aPurgedParentTakesItsSubtasksPendingQuestionWithIt() {
        val parent = runBlocking { items.createTask("tax form", MONDAY) }
        val child = runBlocking { items.createTask("find receipts", parentId = parent) }
        val theirs = runBlocking { db.syncedTables().getValue(ITEM).load(listOf(child)) }.single().groups.getValue(SCHEDULE)
        runBlocking { db.syncDao().putAsks(listOf(AskEntity(child, SCHEDULE, RecordCodec.encodeGroup(theirs)))) }

        runBlocking { items.delete(parent) }
        assertEquals(1, runBlocking { items.questions() }.size)
        runBlocking { items.purge(parent) }

        assertEquals(emptyList(), runBlocking { items.questions() })
    }

    @Test
    fun rescheduleLeavesADeletedItemDeleted() {
        val task = runBlocking { items.createTask("call", MONDAY) }
        runBlocking { items.delete(task) }

        runBlocking { items.reschedule(task, LocalDate(2026, 10, 6)) }

        assertTrue(runBlocking { items.item(task) }!!.deleted)
    }

    private fun refused(sql: String) {
        try {
            runBlocking { db.useWriterConnection { it.execSQL(sql) } }
        } catch (e: Exception) {
            if (isConstraintViolation(e)) return
            throw e
        }
        fail("the database took: $sql")
    }

    private companion object {
        val MONDAY = LocalDate(2026, 10, 5)
    }
}
