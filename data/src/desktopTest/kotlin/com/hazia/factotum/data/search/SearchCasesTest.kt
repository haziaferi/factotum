package com.hazia.factotum.data.search

import androidx.room.execSQL
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.sqlite.execSQL
import com.hazia.factotum.core.recurrence.Frequency
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.FixedSettings
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.createAtVersion
import com.hazia.factotum.data.item.ItemRepository
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.reminder.ReminderRepository
import com.hazia.factotum.data.sync.World
import com.hazia.factotum.data.sync.loadClock
import com.hazia.factotum.data.time.ActivityRepository
import com.hazia.factotum.data.time.TimeRepository
import com.hazia.factotum.data.tracker.TrackerRepository
import com.hazia.factotum.data.tracker.TrackerType
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * ADR 10's cases (`decisions/cases/10-search.jsonl`) that need no page, with the owner's 2026-10-03
 * answers; the page and block halves come with slice 12.
 */
class SearchCasesTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: FactotumDatabase
    private lateinit var search: SearchRepository
    private lateinit var items: ItemRepository
    private lateinit var reminders: ReminderRepository
    private lateinit var trackers: TrackerRepository
    private lateinit var activities: ActivityRepository
    private lateinit var time: TimeRepository

    @Before fun open() {
        db = openFactotumDatabase(File(tmp.root, "search.db")).database
        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val newId = { "id-${n++}" }
        search = SearchRepository(db)
        items = ItemRepository(db, writes, newId)
        reminders = ReminderRepository(db, writes, newId, FixedSettings())
        trackers = TrackerRepository(db, writes, newId)
        activities = ActivityRepository(db, writes, newId, FixedSettings())
        time = TimeRepository(db, writes, newId, FixedSettings())
    }

    @After fun close() = db.close()

    private val monday = LocalDate(2026, 10, 5)

    private fun at(day: Int, hour: Int) = LocalDateTime(2026, 10, day, hour, 0)

    private val now = LocalDateTime(2026, 10, 6, 12, 0)

    private fun indexed() = runBlocking { db.useReaderConnection { c -> c.usePrepared("SELECT count(*) FROM search_key") { it.step(); it.getLong(0) } } }

    private fun find(query: String) = runBlocking { search.search(query, now) }

    private fun ids(query: String) = find(query).map { it.id }

    @Test
    fun chronicleAllKinds_anActivityAReminderATrackerALogAndASessionAreFoundByOneWord() {
        val walk = runBlocking { activities.create("Quantum walk") }
        val pills = runBlocking { reminders.createStandalone("quantum pills", monday, LocalTime(8, 0)) }
        val mood = runBlocking { trackers.create("Quantum mood", TrackerType.RATING) }
        val log = runBlocking { trackers.log(mood, at(5, 9), rating = 3, note = "felt quantum") }
        val span = runBlocking { time.logManual(walk, at(5, 7), at(5, 8), "a quantum leap") }

        assertEquals(setOf(walk, pills, mood, log, span), ids("quantum").toSet())
    }

    @Test
    fun chronicleTombstoneLeaves_aDeletedReminderIsNoLongerFound() {
        val pills = runBlocking { reminders.createStandalone("quantum pills", monday, LocalTime(8, 0)) }
        assertEquals(listOf(pills), ids("quantum"))

        runBlocking { items.delete(pills) }

        assertEquals(emptyList(), ids("quantum"))
        assertEquals(0L, indexed())
    }

    @Test
    fun chronicleAnyWritePath_aLogWrittenAroundTheRepositoriesOrArrivingFromAPeerIsFound() {
        val mood = runBlocking { trackers.create("Mood", TrackerType.RATING) }
        runBlocking {
            db.useWriterConnection {
                it.execSQL(
                    "INSERT INTO tracker_reading (id, tracker_id, at, rating_value, note, hlc, device) VALUES ('raw', '$mood', '2026-10-05T09:00', 3, 'quantum by hand', 1, 'X')",
                )
            }
        }
        assertEquals(listOf("raw"), ids("quantum"))

        val w = World(tmp.root, 1)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val walk = runBlocking { a.activities.create("Quantum walk") }
            w.settle(listOf(a, b))
            assertEquals(listOf(walk), runBlocking { SearchRepository(b.db).search("quantum", now) }.map { it.id })
        } finally {
            w.close()
        }
    }

    @Test
    fun chronicleAccentsFolded_perchéIsFoundAsPercheAndCaseNeverMatters() {
        val why = runBlocking { items.createTask("Perché no?", monday) }

        assertEquals(listOf(why), ids("perche"))
        assertEquals(listOf(why), ids("PERCHÉ"))
        assertEquals(listOf(why), ids("perc"))
        // Typed or pasted with each accent apart from its letter, inside a word as well as at its end.
        val summer = runBlocking { items.createTask("\u00c9t\u00e9 chaud", monday) }
        assertEquals(listOf(summer), ids("e\u0301te\u0301"))
    }

    @Test
    fun sharedOneSearch_itemsAndSessionsComeBackFromOneQueryNamesFirstThenNewest() {
        val older = runBlocking { items.createTask("Dune reread", LocalDate(2026, 10, 1)) }
        val newer = runBlocking { items.createTask("Dune notes", LocalDate(2026, 10, 7)) }
        val reading = runBlocking { activities.create("Reading") }
        val early = runBlocking { time.logManual(reading, at(5, 20), at(5, 21), "Dune chapter one") }
        val late = runBlocking { time.logManual(reading, at(6, 20), at(6, 21), "Dune chapter two") }

        assertEquals(listOf(newer, older, late, early), ids("dune"))
        assertEquals(listOf(late), ids("dune two"))
        assertEquals("Reading", find("chapter").first().owner)
    }

    @Test
    fun searchStartsAtTwoLetters() {
        runBlocking { items.createTask("Quantum", monday) }

        assertEquals(emptyList(), ids("q"))
        assertEquals(emptyList(), ids(" - "))
        assertEquals(1, ids("qu").size)
    }

    @Test
    fun whatWasWrittenUnderAnActivityOrATrackerIsFoundWithItsOwnerUntilBothAreDeleted() {
        val walk = runBlocking { activities.create("Quantum walk") }
        val span = runBlocking { time.logManual(walk, at(5, 7), at(5, 8), "quantum park") }
        val mood = runBlocking { trackers.create("Quantum mood", TrackerType.RATING) }
        val log = runBlocking { trackers.log(mood, at(5, 9), rating = 3, note = "quantum note") }

        assertEquals(setOf(walk, span, mood, log), ids("quantum").toSet())
        assertEquals(setOf(span to "Quantum walk", log to "Quantum mood"), find("quantum").filter { it.id == span || it.id == log }.map { it.id to it.owner }.toSet())

        runBlocking { activities.delete(walk) }
        runBlocking { trackers.delete(mood) }
        assertEquals(emptyList(), ids("quantum"))
    }

    @Test
    fun finishedTasksAreFoundAndMarked() {
        val done = runBlocking { items.createTask("Quantum done", monday) }
        val open = runBlocking { items.createTask("Quantum open", monday) }
        runBlocking { items.setStatus(done, TaskStatus.DONE) }

        assertEquals(mapOf(done to true, open to false), find("quantum").associate { it.id to it.done })
    }

    /** SPEC:R127: a skipped task is finished as a done one is; a habit whose tracker is in the Trash is not found, though its own row is live. */
    @Test
    fun aSkippedTaskIsMarkedAndAHabitWhoseTrackerIsInTheTrashIsNotFound_SPEC_R127() {
        val skipped = runBlocking { items.createTask("Quantum skipped", monday) }
        runBlocking { items.setStatus(skipped, TaskStatus.SKIPPED) }
        assertEquals(listOf(skipped to true), find("quantum").map { it.id to it.done })

        val w = World(tmp.root, 3)
        try {
            val a = w.Device("A")
            val habit = runBlocking { a.habits.create("Harbour swim", monday, recurrence = Recurrence.Rule(RRule(Frequency.DAILY))) }
            // Its tracker carries its name, so both are found until the tracker goes.
            assertEquals(setOf("ITEM", "TRACKER"), runBlocking { a.search("harbour") }.map { it.kind }.toSet())
            // As when another device trashed the tracker before this habit reached it.
            runBlocking { a.db.useWriterConnection { it.execSQL("UPDATE tracker SET deleted_at = 1 WHERE id = (SELECT tracker_id FROM item WHERE id = '$habit')") } }
            assertEquals(emptyList(), runBlocking { a.search("harbour") }.map { it.id })
        } finally {
            w.close()
        }
    }

    /**
     * SPEC:R128: text found inside a page or a checklist has its own time, so the newest comes first:
     * a block's journal day, or, on any other page, when it was made. A page's name has none.
     */
    @Test
    fun aBlockIsDatedByItsJournalDayOrWhenItWasMadeAndTheNewestComesFirst_SPEC_R128() {
        val w = World(tmp.root, 2)
        try {
            val a = w.Device("A")
            fun on(day: Int, hour: Int) { w.syncthing.now = at(day, hour).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds() }
            on(1, 9)
            val notes = runBlocking { a.pages.create("Harbour notes") }
            val old = runBlocking { a.pages.addBlock(notes, content = "harbour old") }
            on(4, 9)
            val list = runBlocking { a.checklists.create("Bag") }
            val packed = runBlocking { a.checklists.addItem(list, "harbour map") }
            on(6, 9)
            val fifth = runBlocking { a.journal.day(LocalDate(2026, 10, 5)) }
            val third = runBlocking { a.journal.day(LocalDate(2026, 10, 3)) }
            val early = runBlocking { a.pages.addBlock(fifth, content = "harbour in the morning") }
            on(6, 10)
            // Written last, on an older day.
            val older = runBlocking { a.pages.addBlock(third, content = "harbour the day before") }
            val late = runBlocking { a.pages.addBlock(fifth, after = early, content = "harbour at night") }
            val untitled = runBlocking { a.pages.create("") }
            val last = runBlocking { a.pages.addBlock(untitled, content = "harbour last") }

            val hits = runBlocking { a.search("harbour") }
            assertEquals(
                listOf(notes to null, last to at(6, 10), late to at(5, 0), early to at(5, 0), packed to at(4, 9), older to at(3, 0), old to at(1, 9)),
                hits.map { it.id to it.at?.let { t -> LocalDateTime(t.date, LocalTime(t.hour, t.minute)) } },
            )
            assertEquals(listOf("Untitled", "2026-10-05"), hits.filter { it.id == last || it.id == late }.map { it.owner })
        } finally {
            w.close()
        }
    }

    /** SPEC:R128: a hit found inside something with no name says "Untitled" for it, whatever it is, as a page's block does. */
    @Test
    fun aSessionOfATaskWithNoNameIsShownUnderUntitled_SPEC_R128() {
        val task = runBlocking { items.createTask("") }
        val span = runBlocking { time.logManual(task, at(5, 7), at(5, 8), "quantum park") }

        assertEquals(listOf(span to "Untitled"), find("quantum").map { it.id to it.owner })
    }

    private suspend fun World.Device.search(query: String) = SearchRepository(db).search(query, this@SearchCasesTest.now)

    /**
     * SPEC:R126: an index as large as it should be may still hold old text: an upgrade drops the
     * triggers, and its migration, or an older version's triggers, may have left other words. It is
     * made again then, and only then.
     */
    @Test
    fun anIndexKeptByOtherTriggersIsRebuiltOnOpenThoughItMissesNoRow_SPEC_R126() {
        val task = runBlocking { items.createTask("Quantum one", monday) }
        fun sql(vararg statements: String) = runBlocking { db.useWriterConnection { c -> statements.forEach { c.execSQL(it) } } }
        fun reopen() { db.close(); open() }

        sql("DROP TRIGGER item_search_update", "UPDATE item SET title = 'Harbour' WHERE id = '$task'")
        reopen()
        assertEquals(emptyList<String>() to listOf(task), ids("quantum") to ids("harbour"))

        sql("DROP TRIGGER item_search_update", "CREATE TRIGGER item_search_update AFTER UPDATE OF deleted_at ON item BEGIN SELECT 1; END", "UPDATE item SET title = 'Lantern' WHERE id = '$task'")
        reopen()
        assertEquals(emptyList<String>() to listOf(task), ids("harbour") to ids("lantern"))

        // With this version's own triggers it is left as it is: a word put in by hand is still there.
        sql("UPDATE search_fts SET text = 'Compass'")
        reopen()
        assertEquals(listOf(task), ids("compass"))
    }

    /**
     * SPEC:R125, R259: an item's notes are found under its title, after every name, dated and marked
     * as the item is; they follow what is written and go with the item.
     */
    @Test
    fun anItemsNotesAreFoundUnderItsTitleAndFollowIt_SPEC_R125() {
        val plumber = runBlocking { items.createTask("Call the plumber", monday) }
        val named = runBlocking { items.createTask("Harbour walk", LocalDate(2026, 10, 1)) }
        runBlocking { items.setNotes(plumber, "Ask for Rossi\nat the harbour") }
        fun hits(query: String) = find(query).map { listOf(it.kind, it.id, it.owner, it.at, it.done) }

        assertEquals(
            listOf(listOf("ITEM", named, null, at(1, 0), false), listOf("NOTES", plumber, "Call the plumber", at(5, 0), false)),
            hits("harbour"),
        )
        runBlocking { items.setStatus(plumber, TaskStatus.DONE) }
        assertEquals(listOf(listOf("NOTES", plumber, "Call the plumber", at(5, 0), true)), hits("rossi"))
        runBlocking { items.setNotes(plumber, "Ask for Verdi") }
        assertEquals(emptyList<String>() to listOf(plumber), ids("rossi") to ids("verdi"))
        runBlocking { items.delete(plumber) }
        assertEquals(emptyList(), ids("verdi"))
        runBlocking { items.restore(plumber) }
        assertEquals(listOf(plumber), ids("verdi"))
        // The app writes a whole row at a time; a write of the notes alone is followed too.
        runBlocking { db.useWriterConnection { it.execSQL("UPDATE item SET notes = 'Ask for Bianchi' WHERE id = '$plumber'") } }
        assertEquals(emptyList<String>() to listOf(plumber), ids("verdi") to ids("bianchi"))
        runBlocking { items.setNotes(plumber, null) }
        assertEquals(emptyList(), ids("bianchi"))
        assertEquals(2L, indexed())
    }

    /** SPEC:R127: a subtask's notes go with the task above it, though its own row is live. */
    @Test
    fun theNotesOfASubtaskUnderADeletedParentAreNotFound_SPEC_R127() {
        val parent = runBlocking { items.createTask("Plan", monday) }
        val child = runBlocking { items.createTask("Step", monday, parentId = parent) }
        runBlocking { items.setNotes(child, "quantum") }
        assertEquals(listOf(child), ids("quantum"))

        runBlocking { db.useWriterConnection { it.execSQL("UPDATE item SET deleted_at = 1 WHERE id = '$parent'") } }

        assertEquals(emptyList(), ids("quantum"))
    }

    /** SPEC:R125: a database kept by a version that indexed no notes has them after its first open with this one. */
    @Test
    fun notesWrittenBeforeTheyWereIndexedAreFoundAfterAnOpen_SPEC_R125() {
        val task = runBlocking { items.createTask("Call the plumber", monday) }
        runBlocking {
            db.useWriterConnection { c ->
                for (event in listOf("insert", "update", "delete")) c.execSQL("DROP TRIGGER item_notes_search_$event")
            }
        }
        runBlocking { items.setNotes(task, "quantum") }
        assertEquals(emptyList(), ids("quantum"))

        db.close()
        open()

        assertEquals(listOf(task), ids("quantum"))
    }

    @Test
    fun aPastEventIsMarkedFinishedAndARepeatingOneIsNot() {
        val past = runBlocking { items.createEvent("Quantum talk", monday, LocalTime(10, 0)) }
        val later = runBlocking { items.createEvent("Quantum lunch", LocalDate(2026, 10, 9)) }

        assertEquals(mapOf(past to true, later to false), find("quantum").associate { it.id to it.done })
    }

    @Test
    fun aSubtaskUnderADeletedParentIsNotFound() {
        val parent = runBlocking { items.createTask("Plan", monday) }
        val child = runBlocking { items.createTask("Quantum step", monday, parentId = parent) }
        assertEquals(listOf(child), ids("quantum"))

        // As when another device deleted the parent before this subtask reached it.
        runBlocking { db.useWriterConnection { it.execSQL("UPDATE item SET deleted_at = 1 WHERE id = '$parent'") } }

        assertEquals(emptyList(), ids("quantum"))
    }

    @Test
    fun aQueryWithMoreHitsThanSqliteTakesVariablesStillAnswers() {
        val mood = runBlocking { trackers.create("Mood", TrackerType.RATING) }
        runBlocking {
            db.useWriterConnection {
                it.execSQL(
                    "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 1200) " +
                        "INSERT INTO tracker_reading (id, tracker_id, at, rating_value, note, hlc, device) " +
                        "SELECT 'r' || i, '$mood', '2026-10-05T09:00', 3, 'quantum ' || i, 1, 'X' FROM n",
                )
            }
        }

        assertEquals(1200, ids("quantum").size)
    }

    @Test
    fun anIndexThatMissesRowsIsRebuiltOnOpenAndAnUpgradedDatabaseIsIndexed() {
        runBlocking { items.createTask("Quantum one", monday) }
        runBlocking { db.useWriterConnection { it.execSQL("DELETE FROM search_fts") } }
        db.close()
        open()
        assertEquals(1, ids("quantum").size)

        val file = File(tmp.root, "v11.db")
        createAtVersion(file, 11) { c ->
            c.execSQL(
                "INSERT INTO item (id, kind, title, details_hlc, details_device, schedule_hlc, schedule_device, importance, status, status_hlc, status_device) " +
                    "VALUES ('old', 'TASK', 'Quantum old', 1, 'A', 1, 'A', 0, 'PENDING', 1, 'A')",
            )
        }
        val upgraded = openFactotumDatabase(file).database
        try {
            assertEquals(listOf("old"), runBlocking { SearchRepository(upgraded).search("quantum", now) }.map { it.id })
        } finally {
            upgraded.close()
        }
    }

    @Test
    fun spike1_theDesktopSqliteMakesTheFts4IndexAndReportsFts5() {
        // Spike 1 on the desktop driver (bundled SQLite); the phones' framework SQLite is measured with the Android shell.
        val (version, fts5) = runBlocking {
            db.useReaderConnection { c ->
                c.usePrepared("SELECT sqlite_version(), sqlite_compileoption_used('ENABLE_FTS5')") { it.step(); it.getText(0) to it.getLong(1) }
            }
        }
        println("spike 1, desktop: SQLite $version, FTS5 compiled in: ${fts5 == 1L}")
        // What the index needs: FTS4 with unicode61 folding accents by remove_diacritics=2.
        val sql = runBlocking { db.useReaderConnection { c -> c.usePrepared("SELECT sql FROM sqlite_master WHERE name = 'search_fts'") { it.step(); it.getText(0) } } }
        kotlin.test.assertTrue("FTS4" in sql && "remove_diacritics=2" in sql, sql)
    }
}
