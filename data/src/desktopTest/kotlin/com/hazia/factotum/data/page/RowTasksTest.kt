package com.hazia.factotum.data.page

import com.hazia.factotum.core.recurrence.Interval
import com.hazia.factotum.core.recurrence.IntervalUnit
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Frequency
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.WeekdayNum
import com.hazia.factotum.data.item.Answer
import com.hazia.factotum.data.item.SCHEDULE
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.sync.PurgeEntity
import com.hazia.factotum.data.sync.World
import androidx.room.execSQL
import androidx.room.useWriterConnection
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tendril's database rows as tasks (decision 14, answers 15-30). */
class RowTasksTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun <T> two(seed: Int, body: World.(World.Device, World.Device) -> T): T {
        val w = World(tmp.root, seed)
        try {
            return w.body(w.Device("A"), w.Device("B"))
        } finally {
            w.close()
        }
    }

    private fun <T> go(block: suspend () -> T): T = runBlocking { block() }

    private val oct5 = LocalDate(2026, 10, 5)

    /** A database "Chores" with rows as tasks on and Done, Date, Due and Every bound, and a row "Bins". */
    private class Chores(val db: String, val done: String, val date: String, val due: String, val every: String, val bins: String)

    private fun World.Device.chores(): Chores = runBlocking {
        val db = databases.create("Chores")
        val done = databases.addProperty(db, "Done", PropertyType.CHECKBOX)
        val date = databases.addProperty(db, "Date", PropertyType.DATE, after = done)
        val due = databases.addProperty(db, "Due", PropertyType.DATE, after = date)
        val every = databases.addProperty(db, "Every", PropertyType.INTERVAL, after = due)
        val bins = pages.create("Bins", parentId = db)
        rowTasks.setRowsAsTasks(db, true)
        rowTasks.bind(done, TaskRole.DONE)
        rowTasks.bind(date, TaskRole.DATE)
        rowTasks.bind(due, TaskRole.DUE)
        rowTasks.bind(every, TaskRole.RECURRENCE)
        Chores(db, done, date, due, every, bins)
    }

    /** SPEC:R162, R149: History gives a row its title back, and its task takes it too: the title is one. */
    @Test
    fun historyGivesARowsTitleBackToItsTaskToo() = two(31) { a, _ ->
        val c = a.chores()
        val task = assertNotNull(go { a.rowTasks.taskOf(c.bins) })
        // The snapshot before the next change, ten minutes on, holds "Bins".
        go { a.db.useWriterConnection { it.execSQL("UPDATE page_revision SET at = at - 600000") } }
        go { a.pages.rename(c.bins, "Bins out") }
        val kept = go { a.pages.revisions(c.bins) }.first { it.title == "Bins" }

        go { a.pages.restoreRevision(kept.id) }

        assertEquals("Bins", go { a.pages.page(c.bins) }?.title)
        assertEquals("Bins", go { a.items.item(task) }?.title)
    }

    /** SPEC:R149: a cell that shows a task field is the task's, which no version holds, so a change to it keeps none. */
    @Test
    fun aCellShowingATaskFieldKeepsNoVersion_SPEC_R149() = two(32) { a, _ ->
        val c = a.chores()
        go { a.pages.rename(c.bins, "Bins out") }
        go { a.db.useWriterConnection { it.execSQL("UPDATE page_revision SET at = at - 600000") } }
        val before = go { a.pages.revisions(c.bins) }

        go { a.rowTasks.setDone(c.bins, true) }
        go { a.rowTasks.setDue(c.bins, oct5) }

        assertTrue(before.isNotEmpty())
        assertEquals(before, go { a.pages.revisions(c.bins) })
    }

    @Test
    fun everyRowIsATaskWithOneTitleAndItsCellsShowTheTask() = two(1) { a, _ ->
        val c = a.chores()
        val task = assertNotNull(go { a.rowTasks.taskOf(c.bins) })
        assertEquals("Bins", go { a.items.item(task) }?.title)

        go { a.pages.rename(c.bins, "Bins out") }
        assertEquals("Bins out", go { a.items.item(task) }?.title)
        go { a.items.rename(task, "Recycling") }
        assertEquals("Recycling", go { a.pages.page(c.bins) }?.title)

        // A row made later, and a page carrying the doorway label, are tasks too (answer 16).
        val later = go { a.pages.create("Laundry", parentId = c.db) }
        val label = go { a.labels.create("Home") }
        go { a.databases.setDoorway(c.db, label) }
        val loose = go { a.pages.create("Plants") }
        go { a.labels.labelPage(loose, label) }
        // A row's own edit seeds its task when none has been made yet.
        go { a.rowTasks.setDue(later, oct5) }
        assertEquals(oct5, go { a.items.item(requireNotNull(a.rowTasks.taskOf(later))) }?.due)
        assertNotNull(go { a.rowTasks.taskOf(loose) })

        go { a.rowTasks.setDone(c.bins, true) }
        go { a.rowTasks.setDate(c.bins, oct5, DateScope.SERIES) }
        go { a.rowTasks.setDue(c.bins, LocalDate(2026, 10, 9)) }
        val cells = go { a.databases.cells(c.db, c.bins) }
        assertTrue(cells.getValue(c.done).checked)
        assertEquals(oct5, cells.getValue(c.date).date)
        assertEquals(LocalDate(2026, 10, 9), cells.getValue(c.due).date)
        assertEquals(TaskStatus.DONE, go { a.items.item(task) }?.status)
        // A bound column is set through the task, and keeps its type while bound.
        assertFailsWith<IllegalArgumentException> { go { a.databases.setChecked(c.bins, c.done, false) } }
        assertFailsWith<IllegalArgumentException> { go { a.databases.setType(c.date, PropertyType.TEXT) } }
        Unit
    }

    @Test
    fun formulasSortsAndFiltersReadTheTask() = two(2) { a, _ ->
        val c = a.chores()
        val late = go { a.pages.create("Gutters", parentId = c.db) }
        go { a.rowTasks.settle() }
        go { a.rowTasks.setDate(c.bins, LocalDate(2026, 10, 7), DateScope.SERIES) }
        go { a.rowTasks.setDate(late, LocalDate(2026, 10, 6), DateScope.SERIES) }
        go { a.rowTasks.setDone(late, true) }
        val f = go { a.databases.addFormula(c.db, "Score", """if(prop("Done"), 1, 0)""") }
        assertEquals("1", go { a.databases.cells(c.db, late) }.getValue(f).text)
        val view = go { a.databases.views(c.db) }.single().id
        go { a.databases.setSort(view, c.date) }
        assertEquals(listOf(late, c.bins), go { a.databases.rows(view) }.map { it.pageId })
        go { a.databases.setFilter(view, c.done, FilterOp.EQUALS, "true") }
        assertEquals(listOf(late), go { a.databases.rows(view) }.map { it.pageId })
    }

    @Test
    fun deletingTheTaskTrashesTheRowAndTheRowCarriesItsTask() = two(3) { a, _ ->
        val c = a.chores()
        val task = requireNotNull(go { a.rowTasks.taskOf(c.bins) })
        go { a.items.delete(task) }
        assertEquals(true, go { a.pages.page(c.bins) }?.trashed)
        assertEquals(true, go { a.items.item(task) }?.deleted)
        go { a.pages.restore(c.bins) }
        assertEquals(false, go { a.items.item(task) }?.deleted)

        // Trashing the database trashes its rows' tasks (Tendril left them live), and stops their timers.
        val span = go { a.time.start(task, LocalDateTime(2026, 10, 5, 11, 0)) }
        go { a.pages.trash(c.db) }
        assertEquals(true, go { a.items.item(task) }?.deleted)
        assertNotNull(go { a.db.timeDao().spans(listOf(span)) }.single().endedAt)
        go { a.pages.restore(c.db) }
        assertEquals(false, go { a.items.item(task) }?.deleted)

        go { a.items.delete(task) }
        go { a.items.purge(task) }
        assertNull(go { a.pages.page(c.bins) })
        assertNull(go { a.items.item(task) })
    }

    /**
     * SPEC:R163: a database's Trash reads its rows' running timers in chunks, so a long database
     * goes to the Trash: past the bound variables SQLite takes in one query (32,766 bundled here,
     * 999 on older Android).
     */
    @Test
    fun aDatabaseWithVeryManyRowsGoesToTheTrash() = two(1) { a, _ ->
        val c = a.chores()
        val more = 33_000
        // Copies of Bins and its task, made in SQL: the app would take minutes to make them one by one.
        go {
            a.db.useWriterConnection {
                it.execSQL("CREATE TEMP TABLE n AS WITH RECURSIVE r(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM r WHERE i < $more) SELECT i FROM r")
                it.execSQL("CREATE TEMP TABLE tp AS SELECT page.* FROM page, n WHERE page.id = '${c.bins}' ORDER BY i")
                it.execSQL("UPDATE tp SET id = id || '-' || rowid")
                it.execSQL("INSERT INTO page SELECT * FROM tp")
                it.execSQL("CREATE TEMP TABLE ti AS SELECT item.* FROM item, n WHERE item.id = 'rowtask:${c.bins}' ORDER BY i")
                it.execSQL("UPDATE ti SET id = id || '-' || rowid")
                it.execSQL("INSERT INTO item SELECT * FROM ti")
            }
        }

        go { a.pages.trash(c.db) }

        assertEquals(more + 1, go { a.db.itemDao().rowTasks() }.count { it.deletedAt != null })

        // Deleted for good too: that binds the ids of the rows and of their tasks.
        go { a.pages.purge(c.db) }
        assertEquals(0, go { a.db.itemDao().rowTasks() }.size)
        assertEquals(emptyList(), go { a.pages.trashed() })
    }

    @Test
    fun aTaskEditedAfterItsRowWasTrashedElsewhereBringsTheRowBack() = two(4) { a, b ->
        syncthing.now = 1_000
        val c = a.chores()
        settle(listOf(a, b))
        val task = requireNotNull(go { b.rowTasks.taskOf(c.bins) })

        syncthing.now = 2_000
        go { a.pages.trash(c.bins) }
        syncthing.now = 3_000
        go { b.rowTasks.setDate(c.bins, oct5, DateScope.SERIES) }
        settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals(false, go { d.pages.page(c.bins) }?.trashed, d.name)
            assertEquals(false, go { d.items.item(task) }?.deleted, d.name)
            assertEquals(oct5, go { d.items.item(task) }?.start, d.name)
        }
        assertEquals(emptyList(), go { a.items.questions() } + go { b.items.questions() })

        // An edit made before the trash loses to it, and is kept in the trash.
        syncthing.now = 4_000
        go { b.rowTasks.setDue(c.bins, oct5) }
        syncthing.now = 5_000
        go { a.pages.trash(c.bins) }
        settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals(true, go { d.pages.page(c.bins) }?.trashed, d.name)
            assertEquals(true, go { d.items.item(task) }?.deleted, d.name)
            assertEquals(oct5, go { d.items.item(task) }?.due, d.name)
        }

        // A tick made after a trash brings the row back too.
        syncthing.now = 6_000
        go { a.pages.restore(c.bins) }
        settle(listOf(a, b))
        syncthing.now = 7_000
        go { a.pages.trash(c.bins) }
        syncthing.now = 8_000
        go { b.rowTasks.setDone(c.bins, true) }
        settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals(false, go { d.pages.page(c.bins) }?.trashed, d.name)
            assertEquals(false, go { d.items.item(task) }?.deleted, d.name)
            assertEquals(TaskStatus.DONE, go { d.items.item(task) }?.status, d.name)
        }
    }

    @Test
    fun twoDevicesSeedingOneRowMakeOneTaskAndADateClashOffersNoKeepBoth() = two(5) { a, b ->
        syncthing.now = 1_000
        val db = go { a.databases.create("Chores") }
        val bins = go { a.pages.create("Bins", parentId = db) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.rowTasks.setRowsAsTasks(db, true) }
        go { b.rowTasks.setRowsAsTasks(db, true) }
        settle(listOf(a, b))
        val task = requireNotNull(go { a.rowTasks.taskOf(bins) })
        assertEquals(task, go { b.rowTasks.taskOf(bins) })
        assertEquals(1, go { a.db.itemDao().rowTasks() }.size)

        syncthing.now = 3_000
        go { a.rowTasks.setDate(bins, oct5, DateScope.SERIES) }
        go { b.rowTasks.setDate(bins, LocalDate(2026, 10, 6), DateScope.SERIES) }
        settle(listOf(a, b))
        val question = go { a.items.questions() }.single()
        assertEquals(SCHEDULE, question.group)
        assertEquals(listOf(false), go { a.app.clashes.clashes() }.map { it.canKeepBoth })
        assertFailsWith<IllegalArgumentException> { go { a.items.answer(question, Answer.KEEP_BOTH) } }
        go { a.items.answer(question, Answer.KEEP_MINE) }
        settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(oct5, go { d.items.item(task) }?.start, d.name)
    }

    @Test
    fun turningRowsAsTasksOffTrashesTheTasksAndTheColumnsKeepTheirValues() = two(6) { a, _ ->
        val c = a.chores()
        val task = requireNotNull(go { a.rowTasks.taskOf(c.bins) })
        go { a.rowTasks.setDone(c.bins, true) }
        go { a.rowTasks.setDate(c.bins, oct5, DateScope.SERIES) }
        go { a.rowTasks.setInterval(c.bins, Interval(2, IntervalUnit.WEEK)) }
        go { a.rowTasks.setRowsAsTasks(c.db, false) }
        assertEquals(true, go { a.items.item(task) }?.deleted)
        assertEquals(emptyMap(), go { a.rowTasks.bindings(c.db) })
        val cells = go { a.databases.cells(c.db, c.bins) }
        // A repeating row was never done: its next occurrence is open.
        assertFalse(cells.getValue(c.done).checked)
        assertEquals(oct5, cells.getValue(c.date).date)
        assertEquals("2:WEEK", cells.getValue(c.every).text)
        // The cells are the person's now.
        go { a.databases.setChecked(c.bins, c.done, true) }
        assertTrue(go { a.databases.cells(c.db, c.bins) }.getValue(c.done).checked)

        // On again: the same task comes back, and binding a column gives the tasks its values.
        go { a.rowTasks.setRowsAsTasks(c.db, true) }
        assertEquals(false, go { a.items.item(task) }?.deleted)
        go { a.databases.setDate(c.bins, c.due, LocalDate(2026, 10, 9)) }
        go { a.rowTasks.bind(c.due, TaskRole.DUE) }
        assertEquals(LocalDate(2026, 10, 9), go { a.items.item(task) }?.due)
    }

    @Test
    fun unbindingFreezesTheValueAndARicherRepeatShowsReadOnlyAndFreezesEmpty() = two(7) { a, _ ->
        val c = a.chores()
        val task = requireNotNull(go { a.rowTasks.taskOf(c.bins) })
        go { a.rowTasks.setDue(c.bins, oct5) }
        go { a.rowTasks.unbind(c.due) }
        assertEquals(oct5, go { a.databases.cells(c.db, c.bins) }.getValue(c.due).date)
        go { a.rowTasks.setDue(c.bins, LocalDate(2026, 10, 9)) }
        assertEquals(oct5, go { a.databases.cells(c.db, c.bins) }.getValue(c.due).date)

        go { a.rowTasks.setDate(c.bins, oct5, DateScope.SERIES) }
        val mondaysAndThursdays = Recurrence.Rule(RRule(Frequency.WEEKLY, byDay = listOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY).map { WeekdayNum(null, it) }))
        go { a.items.setRecurrence(task, mondaysAndThursdays) }
        val every = go { a.databases.cells(c.db, c.bins) }.getValue(c.every)
        assertTrue(every.fixed)
        assertNull(Interval.parse(every.text))
        go { a.rowTasks.unbind(c.every) }
        assertNull(go { a.databases.cells(c.db, c.bins) }.getValue(c.every).text)
        assertEquals(mondaysAndThursdays, go { a.items.item(task) }?.recurrence)
    }

    @Test
    fun aRepeatingRowShowsItsNextOpenOccurrenceAndTickingResolvesIt() = two(8) { a, _ ->
        val c = a.chores()
        val task = requireNotNull(go { a.rowTasks.taskOf(c.bins) })
        // No date yet: an interval starts it today (answer 28).
        go { a.rowTasks.setInterval(c.bins, Interval(1, IntervalUnit.WEEK)) }
        assertEquals(oct5, go { a.items.item(task) }?.start)
        fun cells() = go { a.databases.cells(c.db, c.bins) }
        assertEquals(oct5, cells().getValue(c.date).date)
        assertFalse(cells().getValue(c.done).checked)

        go { a.rowTasks.setDone(c.bins, true) }
        assertEquals(LocalDate(2026, 10, 12), cells().getValue(c.date).date)
        assertEquals(mapOf(LocalDateTime(2026, 10, 5, 0, 0) to com.hazia.factotum.data.item.Outcome.DONE), go { a.items.outcomes(task) })
        assertFailsWith<IllegalArgumentException> { go { a.rowTasks.setDone(c.bins, false) } }

        // Answer 26: the next occurrence alone moves, or the series.
        go { a.rowTasks.setDate(c.bins, LocalDate(2026, 10, 14), DateScope.NEXT) }
        assertEquals(LocalDate(2026, 10, 14), cells().getValue(c.date).date)
        assertEquals(oct5, go { a.items.item(task) }?.start)
        go { a.rowTasks.setDone(c.bins, true) }
        assertEquals(LocalDate(2026, 10, 19), cells().getValue(c.date).date)
        go { a.rowTasks.setDate(c.bins, LocalDate(2026, 10, 21), DateScope.SERIES) }
        assertEquals(LocalDate(2026, 10, 21), go { a.items.item(task) }?.start)
        assertFailsWith<IllegalArgumentException> { go { a.rowTasks.setDate(c.bins, null, DateScope.SERIES) } }
        Unit
    }

    @Test
    fun aRowTickedPastEightYearsStillShowsItsNextOccurrence() = two(12) { a, _ ->
        val c = a.chores()
        go { a.rowTasks.setInterval(c.bins, Interval(1, IntervalUnit.MONTH)) }
        fun cells() = go { a.databases.cells(c.db, c.bins) }
        // 100 months: past the eight years a search from the start reaches.
        repeat(100) { go { a.rowTasks.setDone(c.bins, true) } }
        assertEquals(oct5.plus(100, DateTimeUnit.MONTH), cells().getValue(c.date).date)
        assertFalse(cells().getValue(c.done).checked)
    }

    /** SPEC:R167: any write here that makes a page a row, or takes that from it, is followed at once by its task; no caller asks. */
    @Test
    fun aWriteThatChangesWhichPagesAreRowsIsFollowedByTheirTasks_SPEC_R167() = two(33) { a, _ ->
        val c = a.chores()
        fun tasked(page: String) = go { a.rowTasks.taskOf(page) } != null
        val laundry = go { a.pages.create("Laundry", parentId = c.db) }
        assertTrue(tasked(laundry), "made in the database")
        go { a.pages.move(laundry, null) }
        assertFalse(tasked(laundry), "moved out of it")
        go { a.pages.move(laundry, c.db) }
        assertTrue(tasked(laundry), "moved back")

        val plants = go { a.pages.create("Plants") }
        val home = go { a.labels.create("Home") }
        go { a.labels.labelPage(plants, home) }
        assertFalse(tasked(plants), "no doorway yet")
        go { a.databases.setDoorway(c.db, home) }
        assertTrue(tasked(plants), "the doorway set")
        go { a.labels.unlabelPage(plants, home) }
        assertFalse(tasked(plants), "its label taken off")
        go { a.labels.labelPage(plants, home) }
        assertTrue(tasked(plants), "labelled again")
        go { a.labels.delete(home) }
        assertFalse(tasked(plants), "the label deleted")
        go { a.trash.restore(go { a.trash.list() }.single { it.id == home }) }
        assertTrue(tasked(plants), "the label back from the Trash")

        go { a.pages.trash(c.db) }
        assertFalse(tasked(laundry) || tasked(plants), "the database in the Trash")
        go { a.trash.restore(go { a.trash.list() }.single { it.id == c.db }) }
        assertTrue(tasked(laundry) && tasked(plants), "the database back from the Trash")
        go { a.databases.setDoorway(c.db, null) }
        assertFalse(tasked(plants), "the doorway taken away")
        assertTrue(tasked(laundry))
    }

    /**
     * SPEC:R163, R167: after an import the tasks follow their rows only once a page's trash and its task's later edit
     * are settled: a label merged first by the same import, which writes too, takes no task from a row coming back.
     */
    @Test
    fun aRowBroughtBackByALaterEditKeepsItThoughLabelsMergeInTheSameImport_SPEC_R167() = two(34) { a, b ->
        syncthing.now = 1_000
        val c = a.chores()
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.labels.create("Home") }
        go { b.labels.create("Home") }
        go { a.pages.trash(c.bins) }
        syncthing.now = 3_000
        go { b.rowTasks.setDate(c.bins, oct5, DateScope.SERIES) }
        // The device that edited it reads the trash alone first: whatever the other one brings back later is no help here.
        a.export()
        syncthing.session(a.name, b.name)
        b.import()
        assertEquals(1, go { b.labels.labels() }.size)
        assertEquals(false, go { b.pages.page(c.bins) }?.trashed)
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(1, go { d.labels.labels() }.size, d.name)
            assertEquals(false, go { d.pages.page(c.bins) }?.trashed, d.name)
            assertEquals(oct5, go { d.items.item(requireNotNull(d.rowTasks.taskOf(c.bins))) }?.start, d.name)
        }
    }

    /** SPEC:R166: however long its interval, a repeating row has a next occurrence: eight years ahead held none of these. */
    @Test
    fun aRowRepeatingLessOftenThanEveryEightYearsStillShowsItsNextOccurrence_SPEC_R166(): Unit = two(16) { a, _ ->
        val c = a.chores()
        fun next() = go { a.databases.cells(c.db, c.bins) }.getValue(c.date).date
        go { a.rowTasks.setInterval(c.bins, Interval(120, IntervalUnit.MONTH)) }
        go { a.rowTasks.setDone(c.bins, true) }
        assertEquals(LocalDate(2036, 10, 5), next())
        go { a.rowTasks.setDone(c.bins, true) }
        assertEquals(LocalDate(2046, 10, 5), next())
        assertFalse(go { a.databases.cells(c.db, c.bins) }.getValue(c.done).checked)

        // From a 31st, a step that lands in a month without one is skipped: 100 months on, then 200 more.
        val pills = go { a.pages.create("Pills", parentId = c.db) }
        go { a.rowTasks.settle() }
        go { a.rowTasks.setDate(pills, LocalDate(2026, 1, 31), DateScope.SERIES) }
        go { a.rowTasks.setInterval(pills, Interval(100, IntervalUnit.MONTH)) }
        fun pillsNext() = go { a.databases.cells(c.db, pills) }.getValue(c.date).date
        go { a.rowTasks.setDone(pills, true) }
        assertEquals(LocalDate(2034, 5, 31), pillsNext())
        go { a.rowTasks.setDone(pills, true) }
        assertEquals(LocalDate(2051, 1, 31), pillsNext())
        // The longest intervals a column takes.
        go { a.rowTasks.setInterval(pills, Interval(10_000, IntervalUnit.MONTH)) }
        assertNotNull(pillsNext())
        go { a.rowTasks.setInterval(pills, Interval(10_000, IntervalUnit.DAY)) }
        assertNotNull(pillsNext())
    }

    @Test
    fun aPageThatStopsBeingARowHasItsTaskTrashed() = two(9) { a, _ ->
        val c = a.chores()
        val task = requireNotNull(go { a.rowTasks.taskOf(c.bins) })
        val timer = go { a.time.start(task, LocalDateTime(2026, 10, 5, 9, 0)) }
        go { a.pages.move(c.bins, null) }
        go { a.rowTasks.settle() }
        assertEquals(true, go { a.items.item(task) }?.deleted)
        // Its timer stops with it, as any trashed task's does (SPEC:R105, R163).
        assertEquals(emptyList(), go { a.time.running() })
        assertEquals(a.now, go { a.db.timeDao().spans(listOf(timer)) }.single().endedAt?.let(LocalDateTime::parse))
        go { a.pages.move(c.bins, c.db) }
        go { a.rowTasks.settle() }
        assertEquals(false, go { a.items.item(task) }?.deleted)
    }

    /** SPEC:R51, R163: the subtasks of a task let go of by a page that lives stand on their own, on its day when they have none. */
    @Test
    fun aSubtaskStandsOnItsOwnWhenItsPageStopsBeingARow_SPEC_R163() = two(40) { a, b ->
        val c = a.chores()
        val task = requireNotNull(go { a.rowTasks.taskOf(c.bins) })
        go { a.rowTasks.setDate(c.bins, oct5, DateScope.SERIES) }
        val bags = go { a.items.createTask("bags", parentId = task) }
        val call = go { a.items.createTask("call", LocalDate(2026, 10, 7), parentId = task) }
        settle(listOf(a, b))

        go { a.pages.move(c.bins, null) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(true, go { d.items.item(task) }?.deleted, d.name)
            assertEquals(listOf(null, null), go { d.db.itemDao().items(listOf(bags, call)) }.map { it.parentId }, d.name)
            assertEquals(mapOf(bags to "2026-10-05", call to "2026-10-07"), go { d.db.itemDao().items(listOf(bags, call)) }.associate { it.id to it.startDate }, d.name)
        }
        // One whose page is in the Trash stays with it, and comes back with it.
        val glass = go { a.pages.create("Glass", parentId = c.db) }
        val jars = go { a.items.createTask("jars", parentId = requireNotNull(a.rowTasks.taskOf(glass))) }
        go { a.pages.trash(glass) }
        settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(rowTaskId(glass), go { d.db.itemDao().items(listOf(jars)) }.single().parentId, d.name)
    }

    /** SPEC:R163: one added on another device before it heard of the move stands on its own as well, on both. */
    @Test
    fun aSubtaskMadeApartFromItsRowsMoveStandsOnItsOwn_SPEC_R163() = two(42) { a, b ->
        val c = a.chores()
        val task = requireNotNull(go { a.rowTasks.taskOf(c.bins) })
        go { a.rowTasks.setDate(c.bins, oct5, DateScope.SERIES) }
        settle(listOf(a, b))

        go { a.pages.move(c.bins, null) }
        go { a.rowTasks.settle() }
        val bags = go { b.items.createTask("bags", parentId = task) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            val row = go { d.db.itemDao().items(listOf(bags)) }.single()
            assertEquals(listOf(null, "2026-10-05"), listOf(row.parentId, row.startDate), d.name)
        }
    }

    /** SPEC:R163: a subtask deleted by hand before its page stopped being a row stays in the Trash, and can be restored from there. */
    @Test
    fun aSubtaskInTheTrashOutlivesItsRow_SPEC_R163() = two(43) { a, _ ->
        val c = a.chores()
        val bags = go { a.items.createTask("bags", parentId = requireNotNull(a.rowTasks.taskOf(c.bins))) }
        go { a.items.delete(bags) }
        go { a.pages.move(c.bins, null) }
        go { a.rowTasks.settle() }

        assertEquals(listOf(bags), go { a.items.trashed() }.map { it.id })
        go { a.items.restore(bags) }
        assertEquals(false to null, go { a.items.item(bags) }!!.let { it.deleted to it.parentId })
    }

    /** SPEC:R51: a task that repeats stands on its own though it names a row's task, so deleting the row forever leaves it on every device. */
    @Test
    fun aRowDeletedForGoodLeavesATaskThatStandsOnItsOwn_SPEC_R51() = two(41) { a, b ->
        val c = a.chores()
        val task = requireNotNull(go { a.rowTasks.taskOf(c.bins) })
        val water = go { a.items.createTask("water", oct5) }
        val bags = go { a.items.createTask("bags", oct5, parentId = task) }
        settle(listOf(a, b))
        go { a.items.setParent(water, task) }
        go { b.items.setRecurrence(water, Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))) }
        settle(listOf(a, b))

        go { a.pages.trash(c.bins) }
        go { a.pages.purge(c.bins) }
        assertEquals(false, go { a.items.item(water) }?.deleted, "the device that deleted the row")
        // B reads the page's purge alone first, as a device can: the task let out is still to come.
        go { b.db.useWriterConnection { it.execSQL("DELETE FROM page WHERE id = '${c.bins}'") } }
        go { b.db.syncDao().putPurge(PurgeEntity(c.bins, 1, "A")) }
        go { b.rowTasks.settle() }
        assertEquals(false, go { b.items.item(water) }?.deleted, "a device the purge reached")
        settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertNull(go { d.items.item(task) }, d.name)
            assertNull(go { d.items.item(bags) }, d.name)
            assertEquals(false, go { d.items.item(water) }?.deleted, d.name)
        }
    }

    /** SPEC:R163: a task that arrives before its page waits for it, neither trashed nor brought back on the way, and is not renamed or deleted meanwhile. */
    @Test
    fun aTaskThatArrivesBeforeItsPageWaitsForIt() {
        // One line a file, so the folder can hand over the task's line before its page's, as Syncthing may.
        val w = World(tmp.root, 15, segmentBytes = 1, snapshotEvery = 100_000)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            w.syncthing.now = 1_000
            val c = a.chores()
            a.export()
            val task = requireNotNull(go { a.rowTasks.taskOf(c.bins) })
            val taskFiles = w.syncthing.paths("A").filter { "\"rowtask:" in w.syncthing.folder("A").read(it)!!.decodeToString() }.toSet()
            w.syncthing.session("A", "B", only = { it in taskFiles })
            b.import()
            assertNull(go { b.pages.page(c.bins) }, "the page came along")
            val arrived = b.rows().getValue(task).groups.getValue(SCHEDULE)
            assertNull(arrived.values["deleted_at"], "a task whose page has not arrived was trashed")
            assertFalse(arrived.stamp.device.startsWith("B"), "the device the page has not reached wrote the task: ${arrived.stamp}")
            // Its title and its life are its row's: a rename or a delete now, the page's arrival would undo.
            for (refused in listOf<suspend () -> Unit>({ b.items.rename(task, "Recycling") }, { b.items.delete(task) })) {
                val error = assertFailsWith<IllegalArgumentException> { go { refused() } }.message.orEmpty()
                assertTrue("has not reached this device yet" in error, error)
            }
            assertEquals(arrived, b.rows().getValue(task).groups.getValue(SCHEDULE), "a refused delete wrote the task")
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(false, go { d.items.item(task) }?.deleted, d.name)
            go { b.items.rename(task, "Recycling") }
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals("Recycling", go { d.pages.page(c.bins) }?.title, d.name)
        } finally {
            w.close()
        }
    }

    @Test
    fun aRowDeletedForGoodThatAnEditElsewhereBringsBackKeepsItsTask() = two(11) { a, b ->
        syncthing.now = 1_000
        val c = a.chores()
        settle(listOf(a, b))
        val task = requireNotNull(go { a.rowTasks.taskOf(c.bins) })
        syncthing.now = 2_000
        go { b.rowTasks.setDate(c.bins, oct5, DateScope.SERIES) }
        go { a.pages.trash(c.bins) }
        go { a.pages.purge(c.bins) }
        assertNull(go { a.items.item(task) })
        syncthing.now = 3_000
        // An edit of the page that leaves the task alone, so only the page outlives the purge.
        go { b.pages.setIcon(c.bins, "bin") }
        settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals(false, go { d.pages.page(c.bins) }?.trashed, d.name)
            assertEquals(oct5, go { d.items.item(task) }?.start, d.name)
        }
    }

    @Test
    fun aTaskItsRowLetGoOfIsDeletedAloneAndARestoreLeavesIt() = two(12) { a, _ ->
        val c = a.chores()
        val task = requireNotNull(go { a.rowTasks.taskOf(c.bins) })
        go { a.pages.move(c.bins, null) }
        go { a.rowTasks.settle() }
        assertEquals(true, go { a.items.item(task) }?.deleted)
        go { a.pages.trash(c.bins) }
        go { a.pages.restore(c.bins) }
        assertEquals(true, go { a.items.item(task) }?.deleted)
        go { a.items.purge(task) }
        assertNull(go { a.items.item(task) })
        assertEquals(false, go { a.pages.page(c.bins) }?.trashed)
    }

    @Test
    fun bindingOnADeviceThatHadNotSeenATrashDoesNotBringTheRowBack() = two(13) { a, b ->
        syncthing.now = 1_000
        val c = a.chores()
        val note = go { a.databases.addProperty(c.db, "Planned", PropertyType.DATE) }
        go { a.rowTasks.unbind(c.date) }
        go { a.databases.setDate(c.bins, note, LocalDate(2026, 10, 9)) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.pages.trash(c.bins) }
        syncthing.now = 3_000
        go { b.rowTasks.bind(note, TaskRole.DATE) }
        settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(true, go { d.pages.page(c.bins) }?.trashed, d.name)
    }

    @Test
    fun unbindingOrTurningTasksOffOnADeviceThatHadNotSeenATrashDoesNotBringTheRowBack_SPEC_R165() = two(15) { a, b ->
        syncthing.now = 1_000
        val unbound = a.chores()
        val off = a.chores()
        for (c in listOf(unbound, off)) go { a.rowTasks.setDate(c.bins, oct5, DateScope.SERIES) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.pages.trash(unbound.bins) }
        go { a.pages.trash(off.bins) }
        syncthing.now = 3_000
        go { b.rowTasks.unbind(unbound.date) }
        go { b.rowTasks.setRowsAsTasks(off.db, false) }
        // B wrote the tasks' dates into the cells, stamped as the app's.
        for (c in listOf(unbound, off)) assertEquals("2026-10-05", go { b.db.databaseDao().values(listOf(valueId(c.bins, c.date))) }.single().value)
        settle(listOf(a, b))

        for (d in listOf(a, b)) for (c in listOf(unbound, off)) assertEquals(true, go { d.pages.page(c.bins) }?.trashed, d.name)
    }

    /** SPEC:R156: a database in the Trash is not edited, its task fields included. */
    @Test
    fun aColumnOfATrashedDatabaseOrOneInTheTrashKeepsItsTaskField_SPEC_R156(): Unit = two(17) { a, b ->
        syncthing.now = 1_000
        val c = a.chores()
        // Two devices each give Done a column: the sync leaves both with it, and only the later one shows it.
        val other = go { a.databases.addProperty(c.db, "Ticked", PropertyType.CHECKBOX) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { b.rowTasks.bind(other, TaskRole.DONE) }
        syncthing.now = 3_000
        go { a.rowTasks.unbind(c.done) }
        go { a.rowTasks.bind(c.done, TaskRole.DONE) }
        settle(listOf(a, b))
        go { a.databases.deleteProperty(c.due) }
        assertFailsWith<IllegalArgumentException> { go { a.rowTasks.unbind(c.due) } }
        go { a.pages.trash(c.db) }
        assertFailsWith<IllegalArgumentException> { go { a.rowTasks.unbind(c.date) } }
        assertFailsWith<IllegalArgumentException> { go { a.rowTasks.unbind(other) } }
    }

    @Test
    fun turningRowsAsTasksOffLetsGoOfAColumnASyncLeftBound() = two(14) { a, b ->
        syncthing.now = 1_000
        val c = a.chores()
        val other = go { a.databases.addProperty(c.db, "Ticked", PropertyType.CHECKBOX) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { b.rowTasks.bind(other, TaskRole.DONE) }
        syncthing.now = 3_000
        go { a.rowTasks.unbind(c.done) }
        go { a.rowTasks.bind(c.done, TaskRole.DONE) }
        settle(listOf(a, b))
        assertEquals(c.done, go { a.rowTasks.bindings(c.db) }[TaskRole.DONE])
        go { a.rowTasks.setRowsAsTasks(c.db, false) }
        go { a.rowTasks.setRowsAsTasks(c.db, true) }
        assertEquals(emptyMap(), go { a.rowTasks.bindings(c.db) })
        go { a.databases.setType(other, PropertyType.TEXT) }
    }

    @Test
    fun anIntervalCellIsEveryNDaysWeeksOrMonths() = two(10) { a, _ ->
        val db = go { a.databases.create("Plans") }
        val every = go { a.databases.addProperty(db, "Every", PropertyType.INTERVAL) }
        val row = go { a.pages.create("Water", parentId = db) }
        go { a.databases.setInterval(row, every, Interval(3, IntervalUnit.DAY)) }
        assertEquals(Interval(3, IntervalUnit.DAY), Interval.parse(go { a.databases.cells(db, row) }.getValue(every).text))
        val longer = go { a.pages.create("Repot", parentId = db) }
        go { a.databases.setInterval(longer, every, Interval(10, IntervalUnit.DAY)) }
        val shorter = go { a.pages.create("Mist", parentId = db) }
        go { a.databases.setInterval(shorter, every, Interval(2, IntervalUnit.WEEK)) }
        val view = go { a.databases.views(db) }.single().id
        go { a.databases.setSort(view, every) }
        assertEquals(listOf(row, longer, shorter), go { a.databases.rows(view) }.map { it.pageId })
        // A column of another type cannot show the repeat.
        val text = go { a.databases.addProperty(db, "Note", PropertyType.TEXT) }
        go { a.rowTasks.setRowsAsTasks(db, true) }
        assertFailsWith<IllegalArgumentException> { go { a.rowTasks.bind(text, TaskRole.RECURRENCE) } }
        Unit
    }
}
