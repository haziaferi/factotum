package com.hazia.factotum.data.page

import androidx.room.execSQL
import androidx.room.immediateTransaction
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.label.LabelRepository
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.search.SearchRepository
import com.hazia.factotum.data.sync.World
import com.hazia.factotum.data.sync.loadClock
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ADR 12's database cases (`decisions/cases/12-page-merge.jsonl`) and the owner's answers on databases, 2026-10-03 (slice 12b). */
class DatabaseCasesTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: FactotumDatabase
    private lateinit var pages: PageRepository
    private lateinit var databases: DatabaseRepository
    private lateinit var labels: LabelRepository

    @Before fun open() {
        db = openFactotumDatabase(File(tmp.root, "databases.db")).database
        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val newId = { "id-${n++}" }
        pages = PageRepository(db, writes, newId, { 1_000 })
        databases = DatabaseRepository(db, writes, newId, pages)
        labels = LabelRepository(db, writes, newId)
    }

    @After fun close() = db.close()

    private fun <T> two(seed: Int, body: World.(World.Device, World.Device) -> T): T {
        val w = World(tmp.root, seed)
        try {
            return w.body(w.Device("A"), w.Device("B"))
        } finally {
            w.close()
        }
    }

    private fun <T> go(block: suspend () -> T): T = runBlocking { block() }

    @Test
    fun aCellAndTheBodyEditedApartBothStand() = two(1) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val status = go { a.databases.addProperty(trips, "Status", PropertyType.TEXT) }
        val rome = go { a.pages.create("Rome", parentId = trips) }
        val hotel = go { a.pages.addBlock(rome, content = "Hotel") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.databases.setText(rome, status, "Booked") }
        go { b.pages.setText(hotel, "Hotel Roma") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals("Booked", go { d.databases.cells(trips, rome) }.getValue(status).text)
            assertEquals(listOf("Hotel Roma"), go { d.pages.outline(rome) }.map { it.content })
        }
    }

    @Test
    fun aCellSetApartKeepsTheLaterAndTheEarlierIsInHistoryWithANotice() = two(2) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val status = go { a.databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val booked = go { a.databases.addOption(status, "Booked") }
        val cancelled = go { a.databases.addOption(status, "Cancelled") }
        val rome = go { a.pages.create("Rome", parentId = trips) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.databases.setOption(rome, status, booked) }
        syncthing.now = 3_000
        go { b.databases.setOption(rome, status, cancelled) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(listOf(cancelled), go { d.databases.cells(trips, rome) }.getValue(status).options)
            // shared-cell-loser-recoverable
            assertEquals(listOf("Booked"), go { d.pages.notices(rome) }.map { it.lostText })
        }
        val merge = go { a.pages.revisions(rome) }.single { it.reason == "MERGE" }
        go { a.pages.restoreRevision(merge.id) }
        assertEquals(listOf(booked), go { a.databases.cells(trips, rome) }.getValue(status).options)
    }

    @Test
    fun aDeletedOptionReadsAsEmptyKeepsThePickAndComesBackWhenPickedLaterElsewhere() = two(3) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val status = go { a.databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val booked = go { a.databases.addOption(status, "Booked") }
        val rome = go { a.pages.create("Rome", parentId = trips) }
        val milan = go { a.pages.create("Milan", parentId = trips) }
        go { a.databases.setOption(rome, status, booked) }
        val board = go { a.databases.addView(trips, "Board", ViewType.BOARD) }
        go { a.databases.setLayout(board, ViewType.BOARD, groupBy = status) }
        settle(listOf(a, b))

        syncthing.now = 2_000
        go { a.databases.deleteOption(booked) }
        assertEquals(emptyList(), go { a.databases.cells(trips, rome) }.getValue(status).options)
        assertEquals(listOf<String?>(null), go { a.databases.board(board) }!!.map { it.optionId })
        assertEquals(setOf(rome, milan), go { a.databases.board(board) }!!.single().rows.map { it.pageId }.toSet())

        syncthing.now = 3_000
        go { b.databases.setOption(milan, status, booked) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(listOf("Booked"), go { d.databases.options(status) }.map { it.name })
            // The pick kept through the deletion reads again too.
            assertEquals(listOf(booked), go { d.databases.cells(trips, rome) }.getValue(status).options)
        }
    }

    @Test
    fun aTypeChangeRewritesNoValueAndChangingBackReadsAsBefore() {
        val trips = go { databases.create("Trips") }
        val status = go { databases.addProperty(trips, "Status", PropertyType.TEXT) }
        val nights = go { databases.addProperty(trips, "Nights", PropertyType.NUMBER) }
        val rome = go { pages.create("Rome", parentId = trips) }
        val milan = go { pages.create("Milan", parentId = trips) }
        go { databases.setText(rome, status, "Booked") }
        go { databases.setText(milan, status, "booked") }
        go { databases.setNumber(rome, nights, 3.0) }
        val stamps = { go { db.databaseDao().allValues() }.map { it.cellHlc } }
        val before = stamps()

        go { databases.setType(status, PropertyType.SELECT) }
        go { databases.setType(nights, PropertyType.TEXT) }

        assertEquals(before, stamps())
        val booked = go { databases.options(status) }.single()
        assertEquals("Booked", booked.name)
        assertEquals(listOf(booked.id), go { databases.cells(trips, milan) }.getValue(status).options)
        assertEquals("3", go { databases.cells(trips, rome) }.getValue(nights).text)
        go { databases.setType(status, PropertyType.TEXT) }
        go { databases.setType(nights, PropertyType.NUMBER) }
        assertEquals("Booked" to 3.0, go { databases.cells(trips, rome) }.let { it.getValue(status).text to it.getValue(nights).number })
    }

    @Test
    fun aSortAndAFilterChangedApartBothStand() = two(4) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val nights = go { a.databases.addProperty(trips, "Nights", PropertyType.NUMBER) }
        val view = go { a.databases.views(trips) }.single().id
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.databases.setSort(view, nights, descending = true) }
        go { b.databases.setFilter(view, nights, FilterOp.IS_NOT_EMPTY) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            val v = go { d.databases.views(trips) }.single()
            assertEquals(Triple(nights, true, FilterOp.IS_NOT_EMPTY), Triple(v.sortProperty, v.sortDescending, v.filterOp))
        }
    }

    @Test
    fun aPropertyOptionAndViewRenamedOnTwoDevicesTakeTheLaterNameSilentlyAndShownColumnsSync_SPEC_R155() = two(12) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val status = go { a.databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val nights = go { a.databases.addProperty(trips, "Nights", PropertyType.NUMBER) }
        val todo = go { a.databases.addOption(status, "To do") }
        val view = go { a.databases.views(trips) }.single().id
        val rome = go { a.pages.create("Rome", parentId = trips) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.databases.renameProperty(status, "State") }
        go { a.databases.renameOption(todo, "Open") }
        go { a.databases.renameView(view, "All trips") }
        go { a.databases.setShown(view, listOf(nights, status)) }
        syncthing.now = 3_000
        go { b.databases.renameProperty(status, "Phase") }
        go { b.databases.renameOption(todo, "Planned") }
        go { b.databases.renameView(view, "Every trip") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(mapOf(status to "Phase", nights to "Nights"), go { d.databases.properties(trips) }.associate { it.id to it.name }, d.name)
            assertEquals(listOf("Planned"), go { d.databases.options(status) }.map { it.name }, d.name)
            val v = go { d.databases.views(trips) }.single()
            assertEquals("Every trip" to listOf(nights, status), v.name to v.shown, d.name)
            assertEquals(emptyList(), go { d.pages.notices(trips) } + go { d.pages.notices(rome) }, d.name)
            assertEquals(emptyList(), go { d.items.questions() }, d.name)
        }
    }

    @Test
    fun aSelectSortsByItsOptionsOrderTextIgnoresCaseAndADateFilterReadsDates_SPEC_R157() {
        val trips = go { databases.create("Trips") }
        val status = go { databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val note = go { databases.addProperty(trips, "Note", PropertyType.TEXT) }
        val start = go { databases.addProperty(trips, "Start", PropertyType.TEXT) }
        // Option order To do, Doing, Done; by name it would be Doing, Done, To do.
        val todo = go { databases.addOption(status, "To do") }
        val doing = go { databases.addOption(status, "Doing") }
        val done = go { databases.addOption(status, "Done") }
        listOf("Rome", "Milan", "Bari", "Pisa").forEach { t -> go { pages.create(t, parentId = trips) } }
        // In the rows' own order, so a sort that did nothing would leave them as they are.
        val rows = go { databases.members(trips) }
        val title = go { rows.associateWith { pages.page(it)!!.title } }
        listOf(done, todo, doing).zip(rows).forEach { (o, p) -> go { databases.setOption(p, status, o) } }
        listOf("cherry", "Banana", "apple").zip(rows).forEach { (t, p) -> go { databases.setText(p, note, t) } }
        // Typed in as text, then made a Date column: one cell reads as no date.
        listOf("2026-11-02", "next week", "2026-10-30").zip(rows).forEach { (t, p) -> go { databases.setText(p, start, t) } }
        go { databases.setType(start, PropertyType.DATE) }
        val view = go { databases.views(trips) }.single().id
        val titles = { go { databases.rows(view) }.map { it.title } }
        val names = { order: List<Int> -> order.map { title.getValue(rows[it]) } }

        go { databases.setSort(view, status) }
        assertEquals(names(listOf(1, 2, 0, 3)), titles())
        go { databases.moveOption(done, null) }
        assertEquals(names(listOf(0, 1, 2, 3)), titles())
        go { databases.setSort(view, note) }
        assertEquals(names(listOf(2, 1, 0, 3)), titles())
        go { databases.setSort(view, note, descending = true) }
        assertEquals(names(listOf(0, 1, 2, 3)), titles())

        // Text ignores case in a filter too: "is" and "contains", typed in capitals.
        go { databases.setFilter(view, note, FilterOp.EQUALS, "BANANA") }
        assertEquals(names(listOf(1)), titles())
        go { databases.setFilter(view, note, FilterOp.CONTAINS, "APP") }
        assertEquals(names(listOf(2)), titles())

        go { databases.setFilter(view, start, FilterOp.EQUALS, "2026-11-02") }
        assertEquals(names(listOf(0)), titles())
        go { databases.setFilter(view, start, FilterOp.IS_EMPTY) }
        assertEquals(setOf(rows[1], rows[3]), go { databases.rows(view) }.map { it.pageId }.toSet())
    }

    @Test
    fun multiSelectPicksMadeApartBothStay() = two(5) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val tags = go { a.databases.addProperty(trips, "Tags", PropertyType.MULTI_SELECT) }
        val urgent = go { a.databases.addOption(tags, "urgent") }
        val work = go { a.databases.addOption(tags, "work") }
        val home = go { a.databases.addOption(tags, "home") }
        val rome = go { a.pages.create("Rome", parentId = trips) }
        go { a.databases.pick(rome, tags, home) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.databases.pick(rome, tags, urgent) }
        go { b.databases.pick(rome, tags, work) }
        go { b.databases.unpick(rome, tags, home) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(setOf(urgent, work), go { d.databases.cells(trips, rome) }.getValue(tags).options.toSet())
            assertEquals(emptyList(), go { d.pages.notices(rome) })
        }
    }

    @Test
    fun theRowsAreThePagesMadeInItAndThePagesCarryingItsLabel() {
        val trips = go { databases.create("Trips") }
        val rome = go { pages.create("Rome", parentId = trips) }
        val notes = go { pages.create("Packing notes") }
        val travel = go { labels.create("travel") }
        go { labels.labelPage(notes, travel) }
        assertEquals(listOf(rome), go { databases.members(trips) })

        go { databases.setDoorway(trips, travel) }
        assertEquals(listOf(rome, notes).sorted(), go { databases.members(trips) })
        go { labels.unlabelPage(notes, travel) }
        assertEquals(listOf(rome), go { databases.members(trips) })
        go { labels.labelPage(notes, travel) }
        go { labels.delete(travel) }
        assertEquals(listOf(rome), go { databases.members(trips) })
        val status = go { databases.addProperty(trips, "Status", PropertyType.TEXT) }
        assertFailsWith<IllegalArgumentException> { go { databases.setText(notes, status, "x") } }
        assertFailsWith<IllegalArgumentException> { go { databases.setNumber(rome, status, 1.0) } }
    }

    @Test
    fun twoOptionsOfOneNameMadeApartMergeIntoTheFirst() = two(6) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val status = go { a.databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val rome = go { a.pages.create("Rome", parentId = trips) }
        settle(listOf(a, b))
        val first = go { a.databases.addOption(status, "Done") }
        syncthing.now = 2_000
        val second = go { b.databases.addOption(status, "done") }
        go { b.databases.setOption(rome, status, second) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(listOf(first), go { d.databases.options(status) }.map { it.id })
            assertEquals(listOf(first), go { d.databases.cells(trips, rome) }.getValue(status).options)
        }
    }

    @Test
    fun aViewSortsByTypeWithEmptyLastAndFiltersByType() {
        val trips = go { databases.create("Trips") }
        val nights = go { databases.addProperty(trips, "Nights", PropertyType.NUMBER) }
        val start = go { databases.addProperty(trips, "Start", PropertyType.DATE) }
        val name = go { databases.addProperty(trips, "Note", PropertyType.TEXT) }
        val ids = listOf("Rome", "Milan", "Bari", "Pisa").map { t -> go { pages.create(t, parentId = trips) } }
        listOf(9.0, 10.0, null, 2.5).zip(ids).forEach { (n, p) -> go { databases.setNumber(p, nights, n) } }
        go { databases.setDate(ids[0], start, LocalDate(2026, 11, 2)) }
        go { databases.setDate(ids[1], start, LocalDate(2026, 10, 30)) }
        go { databases.setText(ids[3], name, "Leaning tower") }
        val view = go { databases.views(trips) }.single().id
        val titles = { go { databases.rows(view) }.map { it.title } }

        go { databases.setSort(view, nights) }
        assertEquals(listOf("Pisa", "Rome", "Milan", "Bari"), titles())
        go { databases.setSort(view, nights, descending = true) }
        assertEquals(listOf("Milan", "Rome", "Pisa", "Bari"), titles())
        go { databases.setSort(view, start) }
        assertEquals(listOf("Milan", "Rome"), titles().take(2))

        go { databases.setFilter(view, nights, FilterOp.EQUALS, "10") }
        assertEquals(listOf("Milan"), titles())
        go { databases.setFilter(view, name, FilterOp.CONTAINS, "TOWER") }
        assertEquals(listOf("Pisa"), titles())
        go { databases.setFilter(view, nights, FilterOp.IS_EMPTY) }
        assertEquals(listOf("Bari"), titles())
        // A setting naming a property deleted since reads as none.
        go { databases.deleteProperty(nights) }
        assertEquals(4, titles().size)
    }

    @Test
    fun aBoardHasANoneColumnFirstThenTheOptionsInOrderAndMovingACardIsAPick() {
        val trips = go { databases.create("Trips") }
        val status = go { databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val date = go { databases.addProperty(trips, "When", PropertyType.DATE) }
        val todo = go { databases.addOption(status, "To do") }
        val done = go { databases.addOption(status, "Done") }
        go { databases.moveOption(done, null) }
        val rome = go { pages.create("Rome", parentId = trips) }
        val board = go { databases.addView(trips, "Board", ViewType.BOARD) }
        assertNull(go { databases.board(board) })
        assertFailsWith<IllegalArgumentException> { go { databases.setLayout(board, ViewType.BOARD, groupBy = date) } }
        go { databases.setLayout(board, ViewType.BOARD, groupBy = status) }

        go { databases.setOption(rome, status, todo) }
        assertEquals(listOf(null to emptyList(), done to emptyList(), todo to listOf(rome)), go { databases.board(board) }!!.map { it.optionId to it.rows.map { r -> r.pageId } })
        assertFailsWith<IllegalArgumentException> { go { databases.addOption(status, " to DO ") } }
    }

    @Test
    fun aCellOrASchemaEditAfterATrashBringsThePageBack() = two(7) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val status = go { a.databases.addProperty(trips, "Status", PropertyType.TEXT) }
        val rome = go { a.pages.create("Rome", parentId = trips) }
        val other = go { a.databases.create("Books") }
        val author = go { a.databases.addProperty(other, "Author", PropertyType.TEXT) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.pages.trash(rome) }
        go { a.pages.trash(other) }
        syncthing.now = 3_000
        go { b.databases.setText(rome, status, "Booked") }
        go { b.databases.renameProperty(author, "Writer") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(false, go { d.pages.page(rome) }!!.trashed)
            assertEquals(false, go { d.pages.page(other) }!!.trashed)
        }
    }

    @Test
    fun trashingADatabaseTakesItsRowsAndDeletingItForeverTakesEverything() {
        val trips = go { databases.create("Trips") }
        val status = go { databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val booked = go { databases.addOption(status, "Booked") }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.setOption(rome, status, booked) }
        go { pages.trash(trips) }
        assertEquals(true, go { pages.page(rome) }!!.trashed)
        go { pages.restore(trips) }
        assertEquals(false, go { pages.page(rome) }!!.trashed)

        go { pages.trash(trips) }
        go { pages.purge(trips) }

        val left = go {
            db.useReaderConnection { c ->
                c.usePrepared(
                    "SELECT (SELECT count(*) FROM page) + (SELECT count(*) FROM page_database) + (SELECT count(*) FROM property) + " +
                        "(SELECT count(*) FROM property_option) + (SELECT count(*) FROM property_value) + (SELECT count(*) FROM page_view)",
                ) { it.step(); it.getLong(0) }
            }
        }
        assertEquals(0, left)
    }

    @Test
    fun aDeletedPropertyGoesToTheTrashWithItsValuesAndIsDeletedForeverFromThere() {
        val trips = go { databases.create("Trips") }
        val status = go { databases.addProperty(trips, "Status", PropertyType.TEXT) }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.setText(rome, status, "Booked") }

        // Owner, 2026-10-09: a database's columns go to the Trash too (ADR 12 had purged them at once).
        go { databases.deleteProperty(status) }
        assertEquals(emptyList(), go { databases.properties(trips) })
        assertEquals(listOf(Property(status, "Status", PropertyType.TEXT)), go { databases.trashedProperties(trips) })
        assertEquals(null, go { databases.cells(trips, rome) }[status])
        assertFailsWith<IllegalArgumentException> { go { databases.renameProperty(status, "State") } }

        go { databases.restoreProperty(status) }
        assertEquals("Booked", go { databases.cells(trips, rome) }.getValue(status).text)
        assertEquals(emptyList(), go { databases.trashedProperties(trips) })

        assertFailsWith<IllegalArgumentException> { go { databases.purgeProperty(status) } }
        go { databases.deleteProperty(status) }
        go { databases.purgeProperty(status) }
        assertEquals(emptyList(), go { databases.properties(trips) })
        assertEquals(emptyList(), go { databases.trashedProperties(trips) })
        assertEquals(emptyList(), go { db.databaseDao().allValues() })
        assertEquals(1, go { db.syncDao().purges() }.count { it.id == status })
    }

    @Test
    fun optionsAndViewsGoToTheTrashAndComeBackOrAreDeletedForever() {
        val trips = go { databases.create("Trips") }
        val status = go { databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val todo = go { databases.addOption(status, "To do") }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.setOption(rome, status, todo) }

        go { databases.deleteOption(todo) }
        assertEquals(emptyList(), go { databases.cells(trips, rome) }.getValue(status).options)
        assertEquals(listOf(todo), go { databases.trashedOptions(status) }.map { it.id })
        go { databases.restoreOption(todo) }
        assertEquals(listOf(todo), go { databases.cells(trips, rome) }.getValue(status).options)

        // A name a live option took meanwhile is refused, as names are unique in a property.
        go { databases.deleteOption(todo) }
        val again = go { databases.addOption(status, "to do") }
        assertFailsWith<IllegalArgumentException> { go { databases.restoreOption(todo) } }
        go { databases.purgeOption(todo) }
        assertEquals(emptyList(), go { databases.trashedOptions(status) })
        assertEquals(listOf(again), go { databases.options(status) }.map { it.id })
        assertEquals(emptyList(), go { databases.cells(trips, rome) }.getValue(status).options)

        val first = go { databases.views(trips) }.single().id
        val board = go { databases.addView(trips, "Board", ViewType.BOARD) }
        go { databases.deleteView(board) }
        assertEquals(listOf(first), go { databases.views(trips) }.map { it.id })
        assertEquals(listOf(board), go { databases.trashedViews(trips) }.map { it.id })
        go { databases.restoreView(board) }
        assertEquals(listOf(first, board), go { databases.views(trips) }.map { it.id })
        go { databases.deleteView(board) }
        go { databases.purgeView(board) }
        assertEquals(emptyList(), go { databases.trashedViews(trips) })
        assertEquals(emptyList(), go { db.databaseDao().views(listOf(board)) })
    }

    @Test
    fun aCellStaysOnItsPageAndProperty() {
        val trips = go { databases.create("Trips") }
        val status = go { databases.addProperty(trips, "Status", PropertyType.TEXT) }
        val rome = go { pages.create("Rome", parentId = trips) }
        val milan = go { pages.create("Milan", parentId = trips) }
        go { databases.setText(rome, status, "Booked") }
        val failure = runCatching {
            go { db.useWriterConnection { it.execSQL("UPDATE property_value SET page_id = '$milan'") } }
        }.exceptionOrNull()
        assertTrue(failure != null && "does not change" in failure.message.orEmpty(), failure.toString())
    }

    @Test
    fun anOptionMergeIsNoEditThatBringsATrashedDatabaseBack() = two(8) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val status = go { a.databases.addProperty(trips, "Status", PropertyType.SELECT) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.databases.addOption(status, "Red") }
        go { b.databases.addOption(status, "red") }
        syncthing.now = 3_000
        go { a.pages.trash(trips) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertEquals(true, go { d.pages.page(trips) }!!.trashed)
    }

    @Test
    fun aRevivedDatabaseBringsBackTheRowsTrashedWithIt() = two(9) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val status = go { a.databases.addProperty(trips, "Status", PropertyType.TEXT) }
        val rome = go { a.pages.create("Rome", parentId = trips) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.pages.trash(trips) }
        syncthing.now = 3_000
        go { b.databases.renameProperty(status, "State") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertEquals(false to false, go { d.pages.page(trips)!!.trashed to d.pages.page(rome)!!.trashed })
    }

    @Test
    fun clearingACellNoOneFilledHereWritesNothingOverAValueFilledElsewhere() = two(10) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val city = go { a.databases.addProperty(trips, "City", PropertyType.TEXT) }
        val rome = go { a.pages.create("Rome", parentId = trips) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { b.databases.setText(rome, city, "Paris") }
        syncthing.now = 3_000
        go { a.databases.setText(rome, city, " ") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals("Paris", go { d.databases.cells(trips, rome) }.getValue(city).text)
            assertEquals(emptyList(), go { d.pages.notices(rome) })
        }
    }

    @Test
    fun picksReadFromAnotherTypesValueCanBeTakenOutAndAMultiSelectReadsAsASelect() {
        val trips = go { databases.create("Trips") }
        val tags = go { databases.addProperty(trips, "Tags", PropertyType.TEXT) }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.setText(rome, tags, "Red, Blue") }
        go { databases.setType(tags, PropertyType.MULTI_SELECT) }
        val (red, blue) = go { databases.options(tags) }.map { it.id }
        assertEquals(setOf(red, blue), go { databases.cells(trips, rome) }.getValue(tags).options.toSet())

        go { databases.unpick(rome, tags, red) }
        assertEquals(listOf(blue), go { databases.cells(trips, rome) }.getValue(tags).options)

        val milan = go { pages.create("Milan", parentId = trips) }
        go { databases.pick(milan, tags, red) }
        go { databases.setType(tags, PropertyType.SELECT) }
        assertEquals(listOf(red), go { databases.cells(trips, milan) }.getValue(tags).options)
    }

    @Test
    fun aFilterOnAnOptionMergedSinceStillMatches() = two(11) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val status = go { a.databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val rome = go { a.pages.create("Rome", parentId = trips) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        val first = go { a.databases.addOption(status, "Done") }
        val second = go { b.databases.addOption(status, "done") }
        go { b.databases.setOption(rome, status, second) }
        val view = go { b.databases.views(trips) }.single().id
        go { b.databases.setFilter(view, status, FilterOp.EQUALS, second) }
        settle(listOf(a, b))

        assertEquals(first to listOf(rome), go { a.databases.options(status).single().id to a.databases.rows(view).map { it.pageId } })
    }

    @Test
    fun historyGivesBackAMultiSelectsPicks() {
        val trips = go { databases.create("Trips") }
        val tags = go { databases.addProperty(trips, "Tags", PropertyType.MULTI_SELECT) }
        val red = go { databases.addOption(tags, "Red") }
        val blue = go { databases.addOption(tags, "Blue") }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.pick(rome, tags, red) }
        val before = go { pages.revisions(rome) }.size
        // The snapshot before the next change, ten minutes on, holds Red.
        go { db.useWriterConnection { it.execSQL("UPDATE page_revision SET at = at - 600000") } }
        go { databases.unpick(rome, tags, red) }
        go { databases.pick(rome, tags, blue) }
        val kept = go { pages.revisions(rome) }.first()
        assertTrue(go { pages.revisions(rome) }.size > before)

        go { pages.restoreRevision(kept.id) }

        assertEquals(listOf(red), go { databases.cells(trips, rome) }.getValue(tags).options)
    }

    /** SPEC:R149: a Multi-select emptied in a version is emptied again when that version comes back. */
    @Test
    fun historyEmptiesAMultiSelectThatWasEmptyInTheVersion() {
        val trips = go { databases.create("Trips") }
        val tags = go { databases.addProperty(trips, "Tags", PropertyType.MULTI_SELECT) }
        val red = go { databases.addOption(tags, "Red") }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.pick(rome, tags, red) }
        go { databases.unpick(rome, tags, red) }
        // The snapshot before the next change, ten minutes on, holds the emptied cell.
        go { db.useWriterConnection { it.execSQL("UPDATE page_revision SET at = at - 600000") } }
        go { databases.pick(rome, tags, red) }
        val kept = go { pages.revisions(rome) }.first()

        go { pages.restoreRevision(kept.id) }

        assertEquals(emptyList(), go { databases.cells(trips, rome) }.getValue(tags).options)
    }

    /** SPEC:R145, R153: deleting a column of a database trashed elsewhere is an edit after the trash, so the database comes back. */
    @Test
    fun deletingAColumnAfterATrashBringsTheDatabaseBack() = two(19) { a, b ->
        syncthing.now = 1_000
        val books = go { a.databases.create("Books") }
        val author = go { a.databases.addProperty(books, "Author", PropertyType.TEXT) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.pages.trash(books) }
        syncthing.now = 3_000
        go { b.databases.deleteProperty(author) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertEquals(false, go { d.pages.page(books) }!!.trashed)
    }

    /** SPEC:R149: a version whose Multi-select was deleted for good since still comes back, without its picks. */
    @Test
    fun historyGivesBackAVersionWhosePropertyWasDeletedForGood() {
        val trips = go { databases.create("Trips") }
        val tags = go { databases.addProperty(trips, "Tags", PropertyType.MULTI_SELECT) }
        val red = go { databases.addOption(tags, "Red") }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.pick(rome, tags, red) }
        // The snapshot before the next change, ten minutes on, holds Red.
        go { db.useWriterConnection { it.execSQL("UPDATE page_revision SET at = at - 600000") } }
        go { pages.rename(rome, "Rome in May") }
        val kept = go { pages.revisions(rome) }.first()
        go { databases.deleteProperty(tags) }
        go { databases.purgeProperty(tags) }

        go { pages.restoreRevision(kept.id) }

        assertEquals("Rome", go { pages.page(rome) }?.title)
        assertEquals(emptyList(), go { db.databaseDao().picksOfPages(listOf(rome)) })
    }

    @Test
    fun aDeletedOptionsNameIsFreeForATypeChange() {
        val trips = go { databases.create("Trips") }
        val status = go { databases.addProperty(trips, "Status", PropertyType.SELECT) }
        go { databases.deleteOption(databases.addOption(status, "Red")) }
        go { databases.setType(status, PropertyType.TEXT) }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.setText(rome, status, "Red") }
        go { databases.setType(status, PropertyType.SELECT) }

        assertEquals("Red", go { databases.cells(trips, rome) }.getValue(status).text)
    }

    @Test
    fun aDatabaseKeepsOneViewAndATrashedOnesSchemaIsNotEdited() {
        val trips = go { databases.create("Trips") }
        val status = go { databases.addProperty(trips, "Status", PropertyType.TEXT) }
        val table = go { databases.views(trips) }.single().id
        assertFailsWith<IllegalArgumentException> { go { databases.deleteView(table) } }
        assertFailsWith<IllegalArgumentException> { go { databases.setShown(table, listOf(status, status)) } }
        assertFailsWith<IllegalArgumentException> { go { databases.addView(trips, " ", ViewType.TABLE) } }
        go { databases.addView(trips, "Board", ViewType.BOARD) }
        go { databases.deleteView(table) }
        val board = go { databases.views(trips) }.single().id
        go { pages.trash(trips) }
        assertFailsWith<IllegalArgumentException> { go { databases.renameProperty(status, "State") } }
        // Taking a sort or a filter off is an edit of the view too, though it names no column.
        assertFailsWith<IllegalArgumentException> { go { databases.setSort(board, null) } }
        assertFailsWith<IllegalArgumentException> { go { databases.setFilter(board, null) } }
    }

    /** SPEC:R157, R146: two devices that each delete one of a database's last two views leave none; the one deleted last comes back, the same row on both. */
    @Test
    fun theLastTwoViewsDeletedOnTwoDevicesLeaveTheOneDeletedLast_SPEC_R157() = two(20) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val table = go { a.databases.views(trips) }.single().id
        val board = go { a.databases.addView(trips, "Board", ViewType.BOARD) }
        val other = go { a.databases.create("Films") }
        val list = go { a.databases.addView(other, "Board", ViewType.BOARD) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.databases.deleteView(table) }
        go { a.databases.deleteView(list) }
        syncthing.now = 3_000
        go { b.databases.deleteView(board) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(listOf(board), go { d.databases.views(trips) }.map { it.id }, d.name)
            assertEquals(listOf(table), go { d.databases.trashedViews(trips) }.map { it.id }, d.name)
            assertEquals(Stamp(3_000, "B~"), go { d.db.databaseDao().views(listOf(board)) }.single().let { Stamp(it.goneHlc, it.goneDevice) }, d.name)
            // A database that still has a view keeps the other in the Trash.
            assertEquals(listOf(list), go { d.databases.trashedViews(other) }.map { it.id }, d.name)
        }
    }

    /** SPEC:R149: no version holds a relation's links, so linking two rows or parting them keeps none of either; a rename then does. */
    @Test
    fun aRelationsLinksKeepNoVersionOfEitherPage_SPEC_R149() {
        val trips = go { databases.create("Trips") }
        val cities = go { databases.create("Cities") }
        val stops = go { databases.addRelation(trips, "Stops", cities) }
        val may = go { pages.create("May", parentId = trips) }
        val rome = go { pages.create("Rome", parentId = cities) }
        for (page in listOf(may, rome)) go { pages.addBlock(page, content = "Notes") }
        // More than ten minutes on, any change a version holds would keep one.
        go { db.useWriterConnection { it.execSQL("UPDATE page_revision SET at = at - 600000") } }
        fun kept() = listOf(may, rome).map { go { pages.revisions(it) }.size }
        val before = kept()

        go { databases.link(may, stops, rome) }
        go { databases.unlink(may, stops, rome) }

        assertEquals(before, kept())
        for (page in listOf(may, rome)) go { pages.rename(page, "Later") }
        assertEquals(before.map { it + 1 }, kept())
    }

    /** SPEC:R157, R146: two devices that each delete one of a database's last two views forever leave none to give back: each makes the same Table on opening it, again if that one went so too. */
    @Test
    fun aDatabaseWhoseLastTwoViewsAreDeletedForeverGetsOneTableTheSameEverywhere_SPEC_R157() = two(21) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        settle(listOf(a, b))
        // The second time, the view that goes is the one made here.
        val made = (1..2).map { round ->
            syncthing.now += 1_000
            val table = go { a.databases.views(trips) }.single().id
            val board = go { a.databases.addView(trips, "Board", ViewType.BOARD) }
            settle(listOf(a, b))
            syncthing.now += 1_000
            go { a.databases.deleteView(table) }
            go { a.databases.purgeView(table) }
            go { b.databases.deleteView(board) }
            go { b.databases.purgeView(board) }
            settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(emptyList(), go { d.db.databaseDao().viewsOf(trips) }, "${d.name}, time $round")

            val (here, there) = listOf(a, b).map { go { it.databases.views(trips) } }
            assertEquals(listOf("Table" to ViewType.TABLE), here.map { it.name to it.type }, "time $round")
            assertEquals(here, there, "time $round")
            settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(here, go { d.databases.views(trips) }, "${d.name}, time $round")
            here.single().id
        }
        // A device that joins later reads it too, not only the deletion before it.
        val c = Device("C")
        settle(listOf(a, b, c))
        assertEquals(listOf(made.last()), go { c.db.databaseDao().viewsOf(trips) }.map { it.id })
    }

    /** SPEC:R157: a database that was in the Trash when its last two views' deletions met shows, once restored, the one deleted last, with no sync in between. */
    @Test
    fun aRestoredDatabaseWithAllItsViewsDeletedShowsTheOneDeletedLast_SPEC_R157() = two(22) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val table = go { a.databases.views(trips) }.single().id
        val board = go { a.databases.addView(trips, "Board", ViewType.BOARD) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.databases.deleteView(table) }
        syncthing.now = 3_000
        go { b.databases.deleteView(board) }
        syncthing.now = 4_000
        go { a.pages.trash(trips) }
        settle(listOf(a, b))
        assertEquals(emptyList(), go { a.databases.views(trips) })
        syncthing.now = 5_000

        go { a.pages.restore(trips) }

        assertEquals(listOf(board), go { a.databases.views(trips) }.map { it.id })
        settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(listOf(board), go { d.databases.views(trips) }.map { it.id }, d.name)
    }

    /** SPEC:R151, R154: a value written over what a Multi-select left takes its picks out too, so an old one does not show again once the new option is deleted. */
    @Test
    fun aValueWrittenOverAMultiSelectsPicksLeavesNoneUnderIt_SPEC_R151() {
        val trips = go { databases.create("Trips") }
        val tags = go { databases.addProperty(trips, "Tags", PropertyType.MULTI_SELECT) }
        val red = go { databases.addOption(tags, "Red") }
        val blue = go { databases.addOption(tags, "Blue") }
        val rome = go { pages.create("Rome", parentId = trips) }
        fun cell() = go { databases.cells(trips, rome) }.getValue(tags)
        go { databases.pick(rome, tags, red) }
        go { databases.setType(tags, PropertyType.SELECT) }
        assertEquals(listOf(red), cell().options)

        go { databases.setOption(rome, tags, blue) }
        go { databases.deleteOption(blue) }

        assertEquals(emptyList(), cell().options)
        go { databases.setType(tags, PropertyType.MULTI_SELECT) }
        assertEquals(emptyList(), cell().options)
    }

    /** SPEC:R149, R151: a version that held a cell by its picks alone shows them again, not the value written over them since; a cell it never held stays. */
    @Test
    fun aVersionsPicksComeBackInPlaceOfAValueWrittenSince_SPEC_R149() {
        val trips = go { databases.create("Trips") }
        val tags = go { databases.addProperty(trips, "Tags", PropertyType.MULTI_SELECT) }
        val note = go { databases.addProperty(trips, "Note", PropertyType.TEXT) }
        val red = go { databases.addOption(tags, "Red") }
        val blue = go { databases.addOption(tags, "Blue") }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.pick(rome, tags, red) }
        go { databases.setType(tags, PropertyType.SELECT) }
        // The version kept before the next change, ten minutes on, shows Red.
        go { db.useWriterConnection { it.execSQL("UPDATE page_revision SET at = at - 600000") } }
        go { databases.setOption(rome, tags, blue) }
        go { databases.setText(rome, note, "By train") }

        go { pages.restoreRevision(pages.revisions(rome).first().id) }

        val cells = go { databases.cells(trips, rome) }
        assertEquals(listOf(red), cells.getValue(tags).options)
        assertEquals("By train", cells.getValue(note).text)
    }

    /** SPEC:R151: a type that can show nothing of a Multi-select's picks has no text of them either, so a filter finds no row by what no cell shows. */
    @Test
    fun aColumnThatShowsNoneOfAMultiSelectsPicksIsNotFilteredOnThem_SPEC_R151() {
        val trips = go { databases.create("Trips") }
        val tags = go { databases.addProperty(trips, "Tags", PropertyType.MULTI_SELECT) }
        val red = go { databases.addOption(tags, "Red") }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.pick(rome, tags, red) }
        val view = go { databases.views(trips) }.single().id
        go { databases.setFilter(view, tags, FilterOp.CONTAINS, "red") }

        for (type in listOf(PropertyType.NUMBER, PropertyType.DATE, PropertyType.CHECKBOX, PropertyType.INTERVAL)) {
            go { databases.setType(tags, type) }
            assertNull(go { databases.cells(trips, rome) }.getValue(tags).text, type.name)
            assertEquals(emptyList(), go { databases.rows(view) }.map { it.pageId }, type.name)
        }
        go { databases.setType(tags, PropertyType.TEXT) }
        assertEquals(listOf(rome), go { databases.rows(view) }.map { it.pageId })
    }

    /** SPEC:R151: a cell cleared under another type takes out the picks a Multi-select left there, which it would go on showing; History has them. */
    @Test
    fun aCellClearedAfterAMultiSelectBecameAnotherTypeIsEmptyAndStaysEmpty_SPEC_R151() {
        val trips = go { databases.create("Trips") }
        val tags = go { databases.addProperty(trips, "Tags", PropertyType.MULTI_SELECT) }
        val red = go { databases.addOption(tags, "Red") }
        val blue = go { databases.addOption(tags, "Blue") }
        val (rome, milan) = listOf("Rome", "Milan").map { go { pages.create(it, parentId = trips) } }
        for (row in listOf(rome, milan)) { go { databases.pick(row, tags, red) }; go { databases.pick(row, tags, blue) } }
        fun cell(row: String) = go { databases.cells(trips, row) }.getValue(tags)

        go { databases.setType(tags, PropertyType.SELECT) }
        val board = go { databases.addView(trips, "Board", ViewType.BOARD) }
        go { databases.setLayout(board, ViewType.BOARD, groupBy = tags) }
        assertEquals(listOf(red), cell(rome).options)
        go { db.useWriterConnection { it.execSQL("UPDATE page_revision SET at = at - 600000") } }
        go { databases.setOption(rome, tags, null) }
        assertEquals(emptyList(), cell(rome).options)
        assertEquals(listOf(null to listOf(rome), red to listOf(milan), blue to emptyList()), go { databases.board(board) }!!.map { it.optionId to it.rows.map { r -> r.pageId } })
        go { databases.setType(tags, PropertyType.MULTI_SELECT) }
        assertEquals(emptyList(), cell(rome).options)
        assertEquals(setOf(red, blue), cell(milan).options.toSet())
        go { pages.restoreRevision(pages.revisions(rome).first().id) }
        assertEquals(setOf(red, blue), cell(rome).options.toSet())

        // A text column shows them by name; a number shows none, so clearing it takes nothing out.
        go { databases.setType(tags, PropertyType.TEXT) }
        assertEquals("Red, Blue", cell(rome).text)
        go { databases.setText(rome, tags, null) }
        assertNull(cell(rome).text)
        go { databases.setType(tags, PropertyType.NUMBER) }
        go { databases.setNumber(milan, tags, null) }
        go { databases.setType(tags, PropertyType.MULTI_SELECT) }
        assertEquals(emptyList(), cell(rome).options)
        assertEquals(setOf(red, blue), cell(milan).options.toSet())
    }

    /** SPEC:R156: a page that only carries the label is a row and not a sub-page, so it stays where it is when the database goes. */
    @Test
    fun aPageThatOnlyCarriesTheLabelStaysWhenItsDatabaseIsTrashedAndDeletedForever_SPEC_R156() {
        val trips = go { databases.create("Trips") }
        val rome = go { pages.create("Rome", parentId = trips) }
        val notes = go { pages.create("Packing notes") }
        val travel = go { labels.create("travel") }
        go { labels.labelPage(notes, travel) }
        go { databases.setDoorway(trips, travel) }
        assertEquals(listOf(rome, notes).sorted(), go { databases.members(trips) })

        go { pages.trash(trips) }
        assertEquals(listOf(true, false), listOf(rome, notes).map { go { pages.page(it) }!!.trashed })
        go { pages.purge(trips) }
        assertEquals(listOf(null, false), listOf(rome, notes).map { go { pages.page(it) }?.trashed })
        assertEquals(listOf("travel"), go { labels.labelsOfPage(notes) }.map { it.name })
    }

    // Search

    private fun found(query: String, d: FactotumDatabase = db) = go { SearchRepository(d).search(query, LocalDateTime(2026, 10, 5, 12, 0)) }.filter { it.kind == "CELL" }

    /** SPEC:R125: a text, link, e-mail or phone cell is found under its row's title; SPEC:R127: one of a deleted column, or of a database in the Trash, is not. */
    @Test
    fun aTextCellIsFoundUnderItsRowUntilItsColumnItsRowOrItsDatabaseIsInTheTrash_SPEC_R125() {
        val trips = go { databases.create("Trips") }
        val rome = go { pages.create("Rome", parentId = trips) }
        val texts = listOf(PropertyType.TEXT to "harbour hotel", PropertyType.URL to "https://harbour.example/rooms", PropertyType.EMAIL to "desk@harbour.example", PropertyType.PHONE to "06 harbour 555")
            .associate { (type, text) -> go { databases.addProperty(trips, type.name, type) }.also { go { databases.setText(rome, it, text) } } to text }
        val nights = go { databases.addProperty(trips, "Nights", PropertyType.NUMBER) }
        go { databases.setNumber(rome, nights, 555.0) }

        assertEquals(texts.map { (column, text) -> Triple(valueId(rome, column), text, "Rome") }.toSet(), found("harbour").map { Triple(it.id, it.text, it.owner) }.toSet())
        val (note, link) = texts.keys.toList()
        val phone = texts.keys.last()
        assertEquals(listOf(valueId(rome, phone)), found("555").map { it.id })

        go { databases.setText(rome, note, "old town") }
        assertEquals(3 to 1, found("harbour").size to found("town").size)
        go { databases.setText(rome, link, null) }
        assertEquals(2, found("harbour").size)
        go { databases.deleteProperty(note) }
        assertEquals(emptyList(), found("town"))
        go { databases.restoreProperty(note) }
        assertEquals(1, found("town").size)
        go { pages.trash(rome) }
        assertEquals(emptyList(), found("town"))
        go { pages.restore(rome) }

        // A row that only carries the label stays live when the database goes, and its cells go with the database.
        val packing = go { pages.create("Packing notes") }
        val travel = go { labels.create("travel") }
        go { labels.labelPage(packing, travel) }
        go { databases.setDoorway(trips, travel) }
        go { databases.setText(packing, note, "town map") }
        assertEquals(setOf("Rome", "Packing notes"), found("town").map { it.owner }.toSet())
        go { pages.trash(trips) }
        assertEquals(false, go { pages.page(packing) }!!.trashed)
        assertEquals(emptyList(), found("town"))
    }

    /** SPEC:R125: a column's cells are in the index while its type holds text, and read there as the cell shows them. */
    @Test
    fun aCellIsFoundWhileItsColumnHoldsText_SPEC_R125() {
        val trips = go { databases.create("Trips") }
        val status = go { databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val booked = go { databases.addOption(status, "Booked") }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.setOption(rome, status, booked) }
        assertEquals(emptyList(), found("booked"))

        // A Select made text shows its option's name, and its cell still holds the option's id.
        go { databases.setType(status, PropertyType.TEXT) }
        assertEquals(listOf("Booked"), found("booked").map { it.text })
        go { databases.renameOption(booked, "Reserved") }
        assertEquals(0 to 1, found("booked").size to found("reserved").size)
        go { databases.deleteOption(booked) }
        assertNull(go { databases.cells(trips, rome) }.getValue(status).text)
        assertEquals(emptyList(), found("reserved"))
        go { databases.setText(rome, status, "harbour") }
        assertEquals(1, found("harbour").size)
        go { databases.setType(status, PropertyType.NUMBER) }
        assertEquals(emptyList(), found("harbour"))
        go { databases.setType(status, PropertyType.PHONE) }
        assertEquals(1, found("harbour").size)
    }

    /** SPEC:R125: two options of one name became one, so a cell that picked the other shows, and is found by, the name the one left has now. */
    @Test
    fun aCellWhoseOptionWasMergedIsFoundByTheNameOfTheOneLeft_SPEC_R125() = two(24) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val status = go { a.databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val rome = go { a.pages.create("Rome", parentId = trips) }
        settle(listOf(a, b))
        val first = go { a.databases.addOption(status, "Booked") }
        syncthing.now = 2_000
        val second = go { b.databases.addOption(status, "booked") }
        go { b.databases.setOption(rome, status, second) }
        settle(listOf(a, b))
        syncthing.now = 3_000
        go { a.databases.setType(status, PropertyType.TEXT) }
        go { a.databases.renameOption(first, "Reserved") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals("Reserved", go { d.databases.cells(trips, rome) }.getValue(status).text, d.name)
            assertEquals(listOf("Reserved"), found("reserved", d.db).map { it.text }, d.name)
            assertEquals(emptyList(), found("booked", d.db), d.name)
        }
    }

    /**
     * SPEC:R125: a third device's option of the same name leaves a merged one merged again, and the cell
     * that picked the first shows the last one's name, or nothing once that one is in the Trash.
     */
    @Test
    fun aCellWhoseOptionWasMergedTwiceIsFoundByTheNameOfTheOneLeft_SPEC_R125() = two(25) { a, b ->
        val c = Device("C")
        val all = listOf(a, b, c)
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val status = go { a.databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val rome = go { a.pages.create("Rome", parentId = trips) }
        settle(all)
        val first = go { a.databases.addOption(status, "Booked") }
        syncthing.now = 2_000
        val second = go { b.databases.addOption(status, "booked") }
        syncthing.now = 3_000
        val third = go { c.databases.addOption(status, "BOOKED") }
        go { c.databases.setOption(rome, status, third) }
        // The two later ones meet first, and the first made reaches them after.
        settle(listOf(b, c))
        settle(all)
        for (d in all) assertEquals(listOf(second, first), go { d.db.databaseDao().options(listOf(third, second)) }.sortedByDescending { it.id }.map { it.mergedInto }, d.name)
        syncthing.now = 4_000
        go { a.databases.setType(status, PropertyType.TEXT) }
        go { a.databases.renameOption(first, "Reserved") }
        settle(all)

        for (d in all) {
            assertEquals("Reserved", go { d.databases.cells(trips, rome) }.getValue(status).text, d.name)
            assertEquals(1 to 0, found("reserved", d.db).size to found("booked", d.db).size, d.name)
        }
        syncthing.now = 5_000
        go { a.databases.deleteOption(first) }
        settle(all)
        for (d in all) {
            assertNull(go { d.databases.cells(trips, rome) }.getValue(status).text, d.name)
            assertEquals(emptyList(), found("reserved", d.db) + found("booked", d.db), d.name)
        }
    }

    /** SPEC:R125, R126: an import can bring an option after the cell that picked it, whose column is text by then. */
    @Test
    fun aCellIsFoundByItsOptionsNameThoughTheOptionIsWrittenAfterIt_SPEC_R125() {
        val trips = go { databases.create("Trips") }
        val status = go { databases.addProperty(trips, "Status", PropertyType.SELECT) }
        val booked = go { databases.addOption(status, "Booked") }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.setOption(rome, status, booked) }
        go { databases.setType(status, PropertyType.TEXT) }
        fun sql(vararg statements: String) = go { db.useWriterConnection { c -> c.immediateTransaction { statements.forEach { execSQL(it) } } } }

        sql("CREATE TABLE late AS SELECT * FROM property_option", "DELETE FROM property_option")
        assertEquals(emptyList(), found("booked"))
        sql("INSERT INTO property_option SELECT * FROM late", "DROP TABLE late")
        assertEquals(listOf("Booked"), found("booked").map { it.text })
    }

    /** SPEC:R125, R126: a merge can write a cell before its column, and a column's new type reaches the cells already here. */
    @Test
    fun aCellFromAnotherDeviceIsFoundWhicheverOfItAndItsColumnIsWrittenFirst_SPEC_R125() {
        val trips = go { databases.create("Trips") }
        val note = go { databases.addProperty(trips, "Note", PropertyType.TEXT) }
        val rome = go { pages.create("Rome", parentId = trips) }
        go { databases.setText(rome, note, "harbour") }
        go {
            db.useWriterConnection { c ->
                c.immediateTransaction {
                    execSQL("CREATE TEMP TABLE cell AS SELECT * FROM property_value")
                    execSQL("CREATE TEMP TABLE col AS SELECT * FROM property WHERE id = '$note'")
                    execSQL("DELETE FROM property WHERE id = '$note'")
                    execSQL("INSERT INTO property_value SELECT * FROM cell")
                    execSQL("INSERT INTO property SELECT * FROM col")
                }
            }
        }
        assertEquals(listOf("harbour"), found("harbour").map { it.text })

        two(23) { a, b ->
            syncthing.now = 1_000
            val plans = go { a.databases.create("Plans") }
            val count = go { a.databases.addProperty(plans, "Count", PropertyType.NUMBER) }
            val row = go { a.pages.create("Milan", parentId = plans) }
            go { a.databases.setNumber(row, count, 555.0) }
            settle(listOf(a, b))
            assertEquals(emptyList(), found("555", b.db))
            syncthing.now = 2_000
            go { a.databases.setType(count, PropertyType.TEXT) }
            settle(listOf(a, b))
            assertEquals(listOf(valueId(row, count)), found("555", b.db).map { it.id })
        }
    }
}
