package com.hazia.factotum.data.trash

import com.hazia.factotum.core.habit.HabitTimes
import com.hazia.factotum.data.label.CarrierKind
import com.hazia.factotum.data.chart.ChartType
import com.hazia.factotum.data.chart.SourceKind
import com.hazia.factotum.data.sync.World
import com.hazia.factotum.data.tracker.TrackerType
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SPEC:R253, R254: the one Trash over every kind, and what carries a label. */
class TrashTest {

    @get:Rule val tmp = TemporaryFolder()

    private val worlds = mutableListOf<World>()

    @After fun close() = worlds.forEach { it.close() }

    private fun device(name: String = "A") = World(tmp.root, 1).also { worlds += it }.Device(name)

    private val day = LocalDate(2026, 10, 5)

    private fun <T> go(block: suspend () -> T): T = runBlocking { block() }

    private fun World.Device.habit(title: String): String =
        go { HabitTimes(HabitTimes.EVERY_DAY, emptyList()).schedule().let { (at, rule) -> habits.create(title, day, at = at, recurrence = rule) } }

    private fun World.Device.trackerOf(habit: String): String = go { db.itemDao().items(listOf(habit)).single().trackerId!! }

    @Test
    fun theTrashListsEveryKindByGroupTheLatestDeletedFirst() {
        val a = device()
        val plumber = go { a.items.createTask("Call the plumber") }
        val book = go { a.items.createTask("Return the library book") }
        val floss = a.habit("Floss")
        val errands = go { a.labels.create("Errands") }
        val notes = go { a.pages.create("Notes") }
        val packing = go { a.checklists.create("Packing") }
        val mood = go { a.trackers.create("Mood", TrackerType.RATING) }
        val reading = go { a.activities.create("Reading") }
        val hours = go { a.charts.create(ChartType.BAR, 7, listOf(SourceKind.ACTIVITY to reading), "Hours read") }
        go { a.items.delete(book) }
        go { a.labels.delete(errands) }
        go { a.items.delete(plumber) }
        go { a.items.delete(floss) }
        go { a.pages.trash(notes) }
        go { a.checklists.delete(packing) }
        go { a.charts.delete(hours) }
        go { a.activities.delete(reading) }
        go { a.trackers.delete(mood) }
        val trash = go { a.trash.list() }
        assertEquals(
            listOf(
                TrashKind.ITEM to "Call the plumber", TrashKind.ITEM to "Return the library book", TrashKind.HABIT to "Floss",
                TrashKind.LABEL to "Errands", TrashKind.TRACKER to "Mood", TrashKind.ACTIVITY to "Reading",
                TrashKind.CHECKLIST to "Packing", TrashKind.PAGE to "Notes", TrashKind.CHART to "Hours read",
            ),
            trash.map { it.kind to it.title },
        )
        val (first, second) = trash.take(2)
        assertTrue(first.deletedAt > second.deletedAt, "the plumber went after the book")
    }

    @Test
    fun emptyTrashDeletesForeverOnlyWhatTheTrashShowed() {
        // A deletion read by a sync after the Trash was drawn has not been seen: holding Empty Trash must not take it.
        val a = device()
        val plumber = go { a.items.createTask("Call the plumber") }
        val errands = go { a.labels.create("Errands") }
        val later = go { a.items.createTask("Water the plants") }
        val floss = a.habit("Floss")
        go { a.items.delete(plumber) }
        go { a.labels.delete(errands) }
        go { a.items.delete(floss) }
        val shown = go { a.trash.list() }
        go { a.items.delete(later) }
        assertEquals(3, go { a.trash.empty(shown) })
        assertTrue(go { a.db.itemDao().items(listOf(floss)) }.isEmpty(), "a habit alone is deleted forever too")
        assertEquals(listOf("Water the plants"), go { a.trash.list() }.map { it.title })
        assertTrue(go { a.db.itemDao().items(listOf(plumber)) }.isEmpty(), "the plumber is gone for good")
        assertTrue(go { a.db.labelDao().labels(listOf(errands)) }.isEmpty())
    }

    /** SPEC:R177, R253: a journal day with no name of its own is listed by its date, as Search shows it. */
    @Test
    fun aJournalDayWithNoNameIsListedByItsDate_SPEC_R253() {
        val a = device()
        val named = go { a.journal.day(LocalDate(2026, 10, 4)) }
        go { a.pages.rename(named, "The move") }
        val plain = go { a.journal.day(day) }
        go { a.pages.trash(named) }
        go { a.pages.trash(plain) }
        assertEquals(listOf("2026-10-05", "The move"), go { a.trash.list() }.map { it.title })
    }

    /** SPEC:R253: whatever else has no name is listed as "Untitled", never as an empty row: Delete forever would name nothing. */
    @Test
    fun whatHasNoNameIsListedAsUntitled_SPEC_R253() {
        val a = device()
        val reading = go { a.activities.create("Reading") }
        val page = go { a.pages.create("") }
        val task = go { a.items.createTask("") }
        val chart = go { a.charts.create(ChartType.BAR, 7, listOf(SourceKind.ACTIVITY to reading), null) }
        go { a.pages.trash(page) }
        go { a.items.delete(task) }
        go { a.charts.delete(chart) }
        assertEquals(
            listOf(TrashKind.ITEM to "Untitled", TrashKind.PAGE to "Untitled", TrashKind.CHART to "Untitled"),
            go { a.trash.list() }.map { it.kind to it.title },
        )
    }

    @Test
    fun anEntryRestoredAndDeletedAgainSinceItWasShownStays() {
        val a = device()
        val plumber = go { a.items.createTask("Call the plumber") }
        go { a.items.delete(plumber) }
        val shown = go { a.trash.list() }
        go { a.items.restore(plumber) }
        go { a.items.delete(plumber) }
        assertEquals(0, go { a.trash.empty(shown) })
        assertEquals(listOf("Call the plumber"), go { a.trash.list() }.map { it.title })
    }

    @Test
    fun anEntryAnotherPurgeTookIsNotDeletedTwice() {
        // A habit deleted by hand, then its tracker: deleting the tracker forever takes the habit by its foreign key.
        val a = device()
        val floss = a.habit("Floss")
        val tracker = a.trackerOf(floss)
        go { a.items.delete(floss) }
        go { a.trackers.delete(tracker) }
        val shown = go { a.trash.list() }
        assertEquals(setOf(TrashKind.HABIT, TrashKind.TRACKER), shown.map { it.kind }.toSet())
        assertTrue(go { a.trash.purge(shown.single { it.kind == TrashKind.TRACKER }) })
        assertFalse(go { a.trash.purge(shown.single { it.kind == TrashKind.HABIT }) }, "already gone with its tracker")
        assertTrue(go { a.trash.list() }.isEmpty())
    }

    @Test
    fun restoringAHabitWhoseTrackerWentAfterItBringsTheTrackerBack() {
        val a = device()
        val floss = a.habit("Floss")
        val tracker = a.trackerOf(floss)
        go { a.items.delete(floss) }
        go { a.trackers.delete(tracker) }
        go { a.trash.restore(go { a.trash.list() }.single { it.kind == TrashKind.HABIT }) }
        assertNull(go { a.db.itemDao().items(listOf(floss)) }.single().deletedAt)
        assertNull(go { a.db.trackerDao().trackers(listOf(tracker)) }.single().deletedAt)
        assertTrue(go { a.trash.list() }.isEmpty())
    }

    @Test
    fun restoreBringsEachKindBackByItsOwnRule() {
        val a = device()
        val plumber = go { a.items.createTask("Call the plumber") }
        val errands = go { a.labels.create("Errands") }
        go { a.labels.label(plumber, errands) }
        go { a.labels.delete(errands) }
        go { a.items.delete(plumber) }
        go { a.trash.list() }.forEach { go { a.trash.restore(it) } }
        assertTrue(go { a.trash.list() }.isEmpty())
        assertEquals(errands, go { a.labels.labelOf(plumber) }, "the label is back on what its deletion took it off")
    }

    @Test
    fun aLabelMovesBeforeAnotherOrToTheEnd() {
        val a = device()
        val (health, home, work) = listOf("Health", "Home", "Work").map { go { a.labels.create(it) } }
        go { a.labels.move(work, before = health) }
        assertEquals(listOf("Work", "Health", "Home"), go { a.labels.labels() }.map { it.name })
        go { a.labels.move(work, before = home) }
        assertEquals(listOf("Health", "Work", "Home"), go { a.labels.labels() }.map { it.name })
        go { a.labels.move(health, before = null) }
        assertEquals(listOf("Work", "Home", "Health"), go { a.labels.labels() }.map { it.name })
    }

    @Test
    fun aLabelMovesBetweenTwoThatShareAPlace() {
        // Two devices each made a label last while apart: Home and Work share 2.0.
        val a = device()
        val (health, home, work, zoo) = listOf("Health", "Home", "Work", "Zoo").map { go { a.labels.create(it) } }
        go { a.labels.setSortOrder(work, 2.0) }
        go { a.labels.move(zoo, before = work) }
        assertEquals(listOf("Health", "Home", "Zoo", "Work"), go { a.labels.labels() }.map { it.name })
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0), go { a.labels.labels() }.map { it.sortOrder })
        assertEquals(listOf(health, home, zoo, work), go { a.labels.labels() }.map { it.id })
    }

    @Test
    fun aLabelWhoseNameWasTakenSinceStaysInTheTrash() {
        val a = device()
        val errands = go { a.labels.create("Errands") }
        go { a.labels.delete(errands) }
        go { a.labels.create("errands") }
        assertFalse(go { a.trash.restore(go { a.trash.list() }.single()) })
        assertEquals(listOf("Errands"), go { a.trash.list() }.map { it.title })
    }

    @Test
    fun aLabelsCarriersAreNamedByKindAndCountedAsCarryingCountsThem() {
        val a = device()
        val health = go { a.labels.create("Health") }
        val dentist = go { a.items.createTask("Dentist") }
        val water = a.habit("Water")
        val notes = go { a.pages.create("Notes") }
        val gone = go { a.items.createTask("Old errand") }
        go { a.labels.label(dentist, health) }
        go { a.labels.label(water, health) }
        go { a.labels.labelPage(notes, health) }
        go { a.labels.label(gone, health) }
        go { a.items.delete(gone) }
        val carriers = go { a.labels.carriers(health) }
        assertEquals(listOf(CarrierKind.ITEM to "Dentist", CarrierKind.HABIT to "Water", CarrierKind.PAGE to "Notes"), carriers.map { it.kind to it.title })
        assertEquals(3, go { a.labels.carrying(health) })
    }

    /** SPEC:R254: a page with no title is named by its journal day, and any other, or a task, as "Untitled", never by nothing. */
    @Test
    fun aPageWithNoTitleIsNamedByItsJournalDayAmongALabelsCarriers_SPEC_R254() {
        val a = device()
        val health = go { a.labels.create("Health") }
        val day = go { a.journal.day(LocalDate(2026, 10, 4)) }
        val blank = go { a.pages.create("") }
        for (p in listOf(blank, day)) go { a.labels.labelPage(p, health) }
        assertEquals(listOf("2026-10-04" to day, "Untitled" to blank), go { a.labels.carriers(health) }.map { it.title to it.id })
        go { a.pages.rename(day, "Rome, day one") }
        val task = go { a.items.createTask("") }
        go { a.labels.label(task, health) }
        assertEquals(listOf("Untitled" to task, "Rome, day one" to day, "Untitled" to blank), go { a.labels.carriers(health) }.map { it.title to it.id })
    }
}
