package com.hazia.factotum.data.item

import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.data.page.rowTaskId
import com.hazia.factotum.data.sync.World
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A bundle of tasks (SPEC:R263), made on Wednesday 2026-12-09. */
class BundleTest : TodayFixture() {

    private fun bundle(title: String, vararg ids: String, on: LocalDate? = day) = go { items.bundle(title, ids.toList(), on) } as Bundled.Made

    private fun item(id: String) = go { items.item(id) }!!

    private fun entity(id: String) = go { db.itemDao().items(listOf(id)) }.single()

    /** The three errands of the rule: one with a time and a reminder, one of yesterday, one with no day. */
    private fun errands() = go {
        listOf(
            items.createTask("grocery shopping", day, LocalTime(10, 0)).also { reminders.add(it, 0) },
            items.createTask("look for new jeans", yesterday),
            items.createTask("buy the same shoes as last year"),
        )
    }

    @Test
    fun tasksGatheredStandAsOneAndKeepWhatIsTheirs_SPEC_R263() {
        val errands = errands()
        val (groceries, jeans, shoes) = errands
        go {
            val home = labels.create("home")
            errands.forEach { labels.label(it, home) }
            items.setNotes(jeans, "size 32")
            items.setLength(shoes, 30)
        }
        val before = errands.map { entity(it) }

        val trip = bundle("  Shopping trip ", shoes, groceries, jeans)

        val t = now()
        val row = (t.earlier.open + t.earlier.done + t.agenda.open + t.agenda.done).single()
        assertEquals(listOf(trip.itemId, "Shopping trip", day, "home", 3, 0), row.let { listOf(it.itemId, it.title, it.day, it.label?.name, it.subtasks, it.subtasksDone) })
        assertEquals(listOf(shoes, groceries, jeans), go { items.subtasks(trip.itemId) }.map { it.id })
        // Nothing of a gathered task changes but where it stands, and its reminder still fires.
        assertEquals(before, errands.map { id -> entity(id).let { e -> before.single { it.id == id }.let { b -> e.copy(parentId = null, sortOrder = null, detailsHlc = b.detailsHlc) } } })
        assertEquals(listOf(LocalDateTime(day, LocalTime(10, 0))), go { reminders.firings() }.filter { it.itemId == groceries }.map { it.at })
    }

    @Test
    fun whatCannotGoInIsNamedAndNothingIsMade_SPEC_R263() {
        val plain = go { items.createTask("plain", day) }
        val cannot = go {
            val house = items.createTask("move house", day)
            items.createTask("kitchen", parentId = house)
            writes.write(mapOf(ITEM to listOf(rowTaskId("page")))) { store ->
                writes.merger.created(store, itemRow(rowTaskId("page"), writes.clock.tick(), ItemKind.TASK, "row", null, schedule(day, null, null, null, null), TaskStatus.PENDING, 0, null))
            }
            mapOf(
                items.createTask("bins", day, recurrence = Recurrence.Rule(RRule.parse("FREQ=DAILY")!!)) to BundleRefusal.REPEATS,
                house to BundleRefusal.HAS_SUBTASKS,
                items.createEvent("dentist", day) to BundleRefusal.NOT_A_TASK,
                reminders.createStandalone("take meds", day, LocalTime(9, 0)) to BundleRefusal.NOT_A_TASK,
                rowTaskId("page") to BundleRefusal.DATABASE_ROW,
                items.createTask("done", day).also { items.setStatus(it, TaskStatus.DONE) } to BundleRefusal.NOT_OPEN,
                items.createTask("gone", day).also { items.delete(it) } to BundleRefusal.GONE,
            )
        }
        val before = go { db.itemDao().allItems() }

        assertEquals(cannot, go { items.bundleRefusals(listOf(plain) + cannot.keys) })
        assertEquals(Bundled.Refused(cannot), go { items.bundle("Trip", listOf(plain) + cannot.keys, day) })
        assertFailsWith<IllegalArgumentException> { go { items.bundle(" ", listOf(plain), day) } }
        assertEquals(before, go { db.itemDao().allItems() })
    }

    @Test
    fun undoTakesEverythingBack_SPEC_R263() {
        val (groceries, jeans, shoes) = errands()
        val old = bundle("Friday", shoes, jeans)
        val trip = bundle("Shopping trip", groceries, jeans)
        assertEquals(listOf(1, 2), listOf(old, trip).map { go { items.subtasks(it.itemId) }.size })

        go { items.undoMoves(trip.moves, trip.itemId) }

        assertEquals(listOf(trip.itemId), go { items.trashed() }.map { it.id })
        assertEquals(listOf(shoes, jeans), go { items.subtasks(old.itemId) }.map { it.id })
        assertEquals(listOf(null, day, LocalTime(10, 0)), item(groceries).let { listOf(it.parentId, it.start, it.at) })
        assertEquals(setOf("Friday", "grocery shopping"), now().agenda.titles().toSet())
    }

    @Test
    fun aTaskTakenOutStandsOnItsOwnDay_SPEC_R263() {
        val (groceries, jeans, shoes) = errands()
        val trip = bundle("Shopping trip", groceries, jeans, shoes)

        val moves = go { listOf(jeans, shoes).map { items.setParent(it, null)!! } }

        assertEquals(listOf(yesterday, day), listOf(jeans, shoes).map { item(it).start })
        assertEquals(listOf("look for new jeans"), now().earlier.titles())
        assertEquals(1, now().agenda.open.single { it.itemId == trip.itemId }.subtasks)
        go { items.undoMoves(moves) }
        assertEquals(listOf(groceries, jeans, shoes), go { items.subtasks(trip.itemId) }.map { it.id })
        assertNull(item(shoes).start)

        // The last one out leaves a task like any other, and one put in goes last.
        go { listOf(groceries, jeans, shoes).forEach { items.setParent(it, null) } }
        assertEquals(0, now().agenda.open.single { it.itemId == trip.itemId }.subtasks)
        val friday = bundle("Friday", shoes)
        go { items.setParent(groceries, friday.itemId) }
        assertEquals(listOf(shoes, groceries), go { items.subtasks(friday.itemId) }.map { it.id })
    }

    @Test
    fun aBundlesDoneMarksItsOpenTasksAndUndoBringsBackThose_SPEC_R263() {
        val errands = errands()
        val trip = bundle("Shopping trip", *errands.toTypedArray())
        fun statuses() = errands.map { item(it).status }
        val (open, done) = TaskStatus.PENDING to TaskStatus.DONE

        go { items.setStatus(errands[0], done) }
        assertEquals(listOf(3, 1), now().agenda.open.single().let { listOf(it.subtasks, it.subtasksDone) })
        go { today.tick(now().agenda.open.single()) }
        assertEquals(listOf(done, done, done), statuses())
        go { today.untick(now().agenda.done.single()) }
        assertEquals(listOf(done, open, open), statuses())

        // The last one ticked leaves the bundle open until it is ticked itself.
        go { errands.drop(1).forEach { items.setStatus(it, done) } }
        assertEquals(listOf(trip.itemId, 3, 3), now().agenda.open.single().let { listOf(it.itemId, it.subtasks, it.subtasksDone) })
    }

    /** SPEC:R263: from a list of several days a bundle is for the earliest among its tasks, or for none; it has a label only when they all have one. */
    @Test
    fun aBundleOfSeveralDaysIsForTheEarliest_SPEC_R263() {
        val (groceries, jeans, shoes) = errands()
        go { labels.label(groceries, labels.create("home")) }
        val dayless = bundle("Some day", shoes, on = null)
        assertNull(item(dayless.itemId).start)
        val several = bundle("Trip", groceries, jeans, on = null)
        assertEquals(yesterday, item(several.itemId).start)
        assertNull(go { labels.labelOf(several.itemId) })
        // One with only a day it is due is seen on that, so its bundle is too (SPEC:R248), and none of them is lost from sight.
        val (visa, form) = go { listOf(items.createTask("visa", due = day), items.createTask("form", tomorrow, due = yesterday)) }
        assertEquals(day, item(bundle("Papers", form, visa, on = null).itemId).start)
        assertEquals(listOf("Papers"), now().agenda.titles())
    }

    @Test
    fun aTaskPutInTwoBundlesApartStaysInTheLater_SPEC_R263() {
        val w = World(tmp.root, 1)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val jeans = go { a.items.createTask("jeans", day) }
            val shoes = go { a.items.createTask("shoes", day) }
            w.settle(listOf(a, b))
            w.syncthing.now = 10
            val trip = go { b.items.bundle("Trip", listOf(jeans, shoes), day) } as Bundled.Made
            w.syncthing.now = 20
            val friday = go { a.items.bundle("Friday", listOf(jeans), day) } as Bundled.Made
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) {
                assertEquals(mapOf("Trip" to 1, "Friday" to 1), go { d.app.today.today(day) }.agenda.open.associate { it.title to it.subtasks }, d.name)
                assertEquals(listOf(listOf(shoes), listOf(jeans)), listOf(trip, friday).map { t -> go { d.items.subtasks(t.itemId) }.map { it.id } }, d.name)
                assertTrue(go { d.items.questions() }.isEmpty(), d.name)
            }
        } finally {
            w.close()
        }
    }
}
