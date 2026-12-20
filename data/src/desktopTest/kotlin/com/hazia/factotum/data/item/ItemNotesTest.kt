package com.hazia.factotum.data.item

import androidx.sqlite.execSQL
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.createAtVersion
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.sync.FolderLayout
import com.hazia.factotum.data.sync.RecordCodec
import com.hazia.factotum.data.sync.RowRecord
import com.hazia.factotum.data.sync.World
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** What a person writes about an item (SPEC:R259): its own group, on every kind. */
class ItemNotesTest {

    @get:Rule val tmp = TemporaryFolder()

    private val worlds = mutableListOf<World>()

    @After fun close() = worlds.forEach { it.close() }

    private fun world() = World(tmp.root, 1).also { worlds += it }

    private fun World.Device.notes(id: String) = runBlocking { items.item(id) }!!.notes

    private fun World.Device.write(id: String, notes: String?) = runBlocking { items.setNotes(id, notes) }

    @Test
    fun notesAreTrimmedKeptThroughTheTrashAndTakenAwayByABlankText_SPEC_R259() {
        val a = world().Device("A")
        val task = a.create()
        assertNull(a.notes(task))

        a.write(task, "\n Ask for Ms Rossi\n\nBring the form ")
        assertEquals("Ask for Ms Rossi\n\nBring the form", a.notes(task))

        runBlocking { a.items.delete(task) }
        assertFailsWith<IllegalArgumentException> { a.write(task, "too late") }
        runBlocking { a.items.restore(task) }
        assertEquals("Ask for Ms Rossi\n\nBring the form", a.notes(task))

        a.write(task, " \n ")
        assertNull(a.notes(task))
    }

    /** A title changed on one device and notes on another both stand, with no question; of two notes the later does. */
    @Test
    fun notesMergeApartFromTheTitleAndTheLaterOfTwoStands_SPEC_R259() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val task = a.create()
        a.write(task, "first")
        w.settle(listOf(a, b))

        w.syncthing.now = 10
        a.write(task, "from A")
        w.syncthing.now = 20
        runBlocking { b.items.rename(task, "Renamed on B") }
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals("from A", d.notes(task), d.name)
            assertEquals("Renamed on B", runBlocking { d.items.item(task) }!!.title, d.name)
        }

        w.syncthing.now = 30
        a.write(task, "earlier")
        w.syncthing.now = 40
        b.write(task, "later")
        w.settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals("later", d.notes(task), d.name)
            assertEquals(emptyList(), runBlocking { d.items.questions() }, d.name)
        }
    }

    /** A version from before notes writes the item without them, later than they were: they stay. */
    @Test
    fun aLineFromBeforeNotesLeavesThem_SPEC_R259() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val task = a.create()
        a.write(task, "Bring the form")
        w.settle(listOf(a, b))

        val old = a.rows().getValue(task).let { r -> r.copy(groups = r.groups - NOTES) }
        val details = old.groups.getValue(DETAILS)
        val renamed = details.copy(stamp = Stamp(a.rows().getValue(task).newest.hlc + 1_000, "X"), values = details.values + ("title" to "From an old version"))
        val line = RowRecord(old.copy(groups = old.groups + (DETAILS to renamed)))
        w.syncthing.folder("B").replace(FolderLayout.segment("X", 0), "${RecordCodec.encode(line)}\n".encodeToByteArray())
        b.import()

        assertEquals("From an old version", runBlocking { b.items.item(task) }!!.title)
        assertEquals("Bring the form", b.notes(task))
    }

    /** "Keep both" makes their version a new item (SPEC:R23), with the notes the item had. */
    @Test
    fun keepBothCopiesTheNotes_SPEC_R259() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val task = runBlocking { a.items.createTask("Bank", LocalDate(2026, 10, 5)) }
        a.write(task, "Bring the form")
        w.settle(listOf(a, b))
        w.syncthing.now = 10
        runBlocking { a.items.reschedule(task, LocalDate(2026, 10, 6)) }
        w.syncthing.now = 20
        runBlocking { b.items.reschedule(task, LocalDate(2026, 10, 7)) }
        w.settle(listOf(a, b))

        runBlocking { b.items.answer(Question(task, SCHEDULE), Answer.KEEP_BOTH) }

        assertEquals(listOf<String?>("Bring the form", "Bring the form"), b.rows().keys.map { b.notes(it) })
    }

    /** SPEC:R15: a database from before notes opens with its items, none of them with notes, and takes them. */
    @Test
    fun aDatabaseFromBeforeNotesKeepsItsItems_SPEC_R259() {
        val file = File(tmp.root, "old.db")
        createAtVersion(file, 35) { c ->
            c.execSQL(
                "INSERT INTO item (id, kind, title, details_hlc, details_device, schedule_hlc, schedule_device, status, importance, status_hlc, status_device, label_hlc, label_device) " +
                    "VALUES ('bank', 'TASK', 'Call the bank', 1, 'A', 1, 'A', 'PENDING', 0, 1, 'A', 1, 'A')",
            )
        }
        val db = openFactotumDatabase(file).database
        try {
            val item = runBlocking { db.itemDao().items(listOf("bank")) }.single().toItem()
            assertEquals("Call the bank" to null, item.title to item.notes)
        } finally {
            db.close()
        }
        val a = world().Device("A", open = { openFactotumDatabase(file).database })
        a.write("bank", "Bring the form")
        assertEquals("Bring the form", a.notes("bank"))
    }
}
