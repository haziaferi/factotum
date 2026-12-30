package com.hazia.factotum.data.page

import androidx.room.execSQL
import androidx.room.useWriterConnection
import com.hazia.factotum.core.recurrence.Frequency
import com.hazia.factotum.core.recurrence.Interval
import com.hazia.factotum.core.recurrence.IntervalUnit
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.FixedSettings
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.label.LabelRepository
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.search.SearchRepository
import com.hazia.factotum.data.sync.World
import com.hazia.factotum.data.sync.loadClock
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Slice 12d: the journal, Road Map links, database relations and templates, with the owner's answers of 2026-10-03. */
class JournalLinksTemplatesTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: FactotumDatabase
    private lateinit var pages: PageRepository
    private lateinit var databases: DatabaseRepository
    private lateinit var canvases: CanvasRepository
    private lateinit var templates: TemplateRepository
    private lateinit var journal: JournalRepository
    private lateinit var relations: RelationRepository
    private lateinit var labels: LabelRepository

    @Before fun open() {
        db = openFactotumDatabase(File(tmp.root, "d.db")).database
        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val newId = { "id-${n++}" }
        pages = PageRepository(db, writes, newId, { 1_000 })
        databases = DatabaseRepository(db, writes, newId, pages)
        canvases = CanvasRepository(db, writes, newId, pages)
        templates = TemplateRepository(db, writes, newId)
        journal = JournalRepository(db, writes, FixedSettings(LocalTime(4, 0)))
        relations = RelationRepository(db, writes)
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

    private val day = LocalDate(2026, 10, 5)

    // The journal

    @Test
    fun twoDevicesOpeningOneDayMakeOneDayUnderOneJournal() = two(1) { a, b ->
        syncthing.now = 1_000
        val onA = go { a.journal.day(day) }
        go { a.pages.addBlock(onA, content = "from A") }
        syncthing.now = 2_000
        val onB = go { b.journal.day(day) }
        go { b.pages.addBlock(onB, content = "from B") }
        settle(listOf(a, b))

        assertEquals(onA, onB)
        for (d in listOf(a, b)) {
            assertEquals(listOf(onA), go { d.pages.children(JOURNAL_ROOT) }.map { it.id })
            assertEquals(listOf("Journal"), go { d.pages.children() }.map { it.title })
            assertEquals(setOf("from A", "from B"), go { d.pages.outline(onA) }.map { it.content }.toSet())
            assertEquals("", go { d.pages.page(onA) }!!.title)
            assertEquals(emptyList(), go { d.pages.notices(onA) })
        }
        assertEquals(day, journalDate(onA))
        assertNull(journalDate(JOURNAL_ROOT))
    }

    @Test
    fun todayIsThePersonalDayAndARenamedDayStaysTheDay() {
        val early = go { journal.today(LocalDateTime(2026, 10, 6, 3, 0)) }
        assertEquals(day, journalDate(early))
        go { pages.rename(early, "Moving day") }
        assertEquals(early, go { journal.day(day) })
        assertEquals("Moving day", go { pages.page(early) }!!.title)
    }

    @Test
    fun openingADayTrashedElsewhereLeavesItInTheTrashAndWritingInItBringsItBack() = two(2) { a, b ->
        syncthing.now = 1_000
        val page = go { a.journal.day(day) }
        go { a.pages.addBlock(page, content = "note") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.pages.trash(page) }
        syncthing.now = 3_000
        go { b.journal.day(day) }
        settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(true, go { d.pages.page(page) }!!.trashed)

        // B has never had the day, and makes it after A trashed it: making it is no edit, so the trash stands.
        val third = go { a.journal.day(day.plus(DatePeriod(days = 2))) }
        syncthing.now = 3_500
        go { a.pages.trash(third) }
        syncthing.now = 3_600
        go { b.journal.day(day.plus(DatePeriod(days = 2))) }
        settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(true, go { d.pages.page(third) }!!.trashed)

        // Written in on B before B heard of the trash: the writing is newer, and brings the day back.
        val next = go { a.journal.day(day.plus(DatePeriod(days = 1))) }
        settle(listOf(a, b))
        syncthing.now = 4_000
        go { a.pages.trash(next) }
        syncthing.now = 5_000
        go { b.pages.addBlock(go { b.journal.day(day.plus(DatePeriod(days = 1))) }, content = "more") }
        settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(false, go { d.pages.page(next) }!!.trashed)
    }

    @Test
    fun aDayDeletedForGoodAndOpenedAgainIsAPageEveryDeviceGets() = two(3) { a, b ->
        syncthing.now = 1_000
        val page = go { a.journal.day(day) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.pages.trash(page) }
        go { a.pages.purge(page) }
        settle(listOf(a, b))
        syncthing.now = 3_000
        go { b.journal.day(day) }
        go { b.pages.addBlock(page, content = "again") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertEquals(listOf("again"), go { d.pages.outline(page) }.map { it.content })
    }

    // Road Map links

    @Test
    fun aRoadMapLinkIsOnePerPairCanBeTakenOffAndComesBackWhenMadeAgain() = two(4) { a, b ->
        syncthing.now = 1_000
        val rome = go { a.pages.create("Rome") }
        val milan = go { a.pages.create("Milan") }
        settle(listOf(a, b))
        go { a.relations.relate(rome, milan) }
        go { b.relations.relate(milan, rome) }
        settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(mapOf(milan to PageState.LIVE) to mapOf(rome to PageState.LIVE), go { d.relations.related(rome) to d.relations.related(milan) })
        assertEquals(1, go { a.db.linkDao().allRelations() }.size)

        syncthing.now = 2_000
        go { a.relations.unrelate(rome, milan) }
        settle(listOf(a, b))
        assertEquals(emptyMap(), go { b.relations.related(rome) })
        syncthing.now = 3_000
        go { b.relations.relate(rome, milan) }
        settle(listOf(a, b))
        assertEquals(mapOf(milan to PageState.LIVE), go { a.relations.related(rome) })
        assertFailsWith<IllegalArgumentException> { go { a.relations.relate(rome, rome) } }
        Unit
    }

    @Test
    fun aLinkMadeToAPageTrashedElsewhereBringsItBack() = two(5) { a, b ->
        syncthing.now = 1_000
        val rome = go { a.pages.create("Rome") }
        val milan = go { a.pages.create("Milan") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.pages.trash(milan) }
        syncthing.now = 3_000
        go { b.relations.relate(rome, milan) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertEquals(false, go { d.pages.page(milan) }!!.trashed)
    }

    /** SPEC:R178: a page in the Trash is still on the map, marked, and one deleted for good takes its links with it, on every device. */
    @Test
    fun aLinkedPageInTheTrashIsMarkedAndOneDeletedForeverTakesItsLinks_SPEC_R178() = two(10) { a, b ->
        syncthing.now = 1_000
        val rome = go { a.pages.create("Rome") }
        val milan = go { a.pages.create("Milan") }
        val turin = go { a.pages.create("Turin") }
        go { a.relations.relate(rome, milan) }
        go { a.relations.relate(turin, rome) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.pages.trash(milan) }
        settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(mapOf(milan to PageState.TRASHED, turin to PageState.LIVE), go { d.relations.related(rome) }, d.name)

        syncthing.now = 3_000
        go { b.pages.restore(milan) }
        settle(listOf(a, b))
        assertEquals(mapOf(milan to PageState.LIVE, turin to PageState.LIVE), go { a.relations.related(rome) })
        syncthing.now = 4_000
        go { a.pages.trash(milan) }
        go { a.pages.purge(milan) }
        settle(listOf(a, b))
        for (d in listOf(a, b)) {
            assertEquals(mapOf(turin to PageState.LIVE), go { d.relations.related(rome) }, d.name)
            assertEquals(1, go { d.db.linkDao().allRelations() }.size, d.name)
        }
    }

    // Database relations

    @Test
    fun aRelationIsTwoColumnsReadingOneLinkAndLinksMadeApartBothStay() = two(6) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val people = go { a.databases.create("People") }
        val with = go { a.databases.addRelation(trips, "With", people) }
        val rome = go { a.pages.create("Rome", parentId = trips) }
        val ann = go { a.pages.create("Ann", parentId = people) }
        val bob = go { a.pages.create("Bob", parentId = people) }
        settle(listOf(a, b))
        val back = go { a.databases.properties(people) }.single()
        assertEquals("Trips" to PropertyType.RELATION, back.name to back.type)

        syncthing.now = 2_000
        go { a.databases.link(rome, with, ann) }
        go { b.databases.link(bob, back.id, rome) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(setOf(ann, bob), go { d.databases.cells(trips, rome) }.getValue(with).pages.toSet())
            assertEquals(listOf(rome), go { d.databases.cells(people, ann) }.getValue(back.id).pages)
            assertEquals(listOf(rome), go { d.databases.cells(people, bob) }.getValue(back.id).pages)
        }
        syncthing.now = 3_000
        go { b.databases.unlink(ann, back.id, rome) }
        settle(listOf(a, b))
        assertEquals(listOf(bob), go { a.databases.cells(trips, rome) }.getValue(with).pages)
        go { a.databases.link(rome, with, ann) }
        assertEquals(setOf(ann, bob), go { a.databases.cells(trips, rome) }.getValue(with).pages.toSet())
    }

    @Test
    fun aRelationWithinOneDatabaseReadsEachWayInItsTwoColumnsAndSaysWhatBlocks() {
        val tasks = go { databases.create("Tasks") }
        val blockedBy = go { databases.addRelation(tasks, "Blocked by", tasks) }
        val blocks = go { databases.properties(tasks) }.single { it.id != blockedBy }.id
        val paint = go { pages.create("Paint", parentId = tasks) }
        val sand = go { pages.create("Sand", parentId = tasks) }
        go { databases.link(paint, blockedBy, sand) }
        assertEquals(listOf(sand) to listOf(paint), go { databases.cells(tasks, paint).getValue(blockedBy).pages to databases.cells(tasks, sand).getValue(blocks).pages })

        go { databases.setBlockedBy(tasks, blockedBy) }
        assertEquals(setOf(paint), go { databases.blocked(tasks) })
        go { pages.trash(sand) }
        assertEquals(PageState.TRASHED, go { databases.pageStates(listOf(sand)) }.getValue(sand))
        assertEquals(emptySet(), go { databases.blocked(tasks) })
    }

    /** SPEC:R180: where the rows are tasks, a blocker done or skipped frees the row; a repeating one does once no occurrence of it is left. */
    @Test
    fun aBlockerDoneOrSkippedFreesTheRowWhereTheRowsAreTasks_SPEC_R180(): Unit = two(11) { a, _ ->
        val tasks = go { a.databases.create("Tasks") }
        val blockedBy = go { a.databases.addRelation(tasks, "Blocked by", tasks) }
        val (paint, sand, wash) = listOf("Paint", "Sand", "Wash").map { go { a.pages.create(it, parentId = tasks) } }
        go { a.databases.link(paint, blockedBy, sand) }
        go { a.databases.setBlockedBy(tasks, blockedBy) }
        go { a.rowTasks.setRowsAsTasks(tasks, true) }
        fun blocked() = go { a.databases.blocked(tasks) }
        assertEquals(setOf(paint), blocked())

        go { a.rowTasks.setDone(sand, true) }
        assertEquals(emptySet(), blocked())
        // One blocker still open is enough.
        go { a.databases.link(paint, blockedBy, wash) }
        assertEquals(setOf(paint), blocked())
        go { a.databases.unlink(paint, blockedBy, wash) }
        go { a.rowTasks.setDone(sand, false) }
        assertEquals(setOf(paint), blocked())
        val task = requireNotNull(go { a.rowTasks.taskOf(sand) })
        go { a.items.setStatus(task, TaskStatus.SKIPPED) }
        assertEquals(emptySet(), blocked())
        go { a.items.setStatus(task, TaskStatus.PENDING) }

        go { a.rowTasks.setInterval(sand, Interval(1, IntervalUnit.WEEK)) }
        go { a.rowTasks.setDone(sand, true) }
        assertEquals(setOf(paint), blocked())
        // Made to end with the occurrence just done, none is left.
        go { a.items.setRecurrence(task, Recurrence.Rule(RRule(Frequency.DAILY, count = 1))) }
        assertEquals(emptySet(), blocked())

        // With the rows no tasks, only whether the blocker is live says.
        go { a.rowTasks.setRowsAsTasks(tasks, false) }
        assertEquals(setOf(paint), blocked())
        // Nor does a task the blocker has in another database.
        val chores = go { a.databases.create("Chores") }
        val chore = go { a.labels.create("chore") }
        go { a.labels.labelPage(sand, chore) }
        go { a.databases.setDoorway(chores, chore) }
        go { a.rowTasks.setRowsAsTasks(chores, true) }
        assertEquals(task, go { a.rowTasks.taskOf(sand) })
        assertEquals(setOf(paint), blocked())
    }

    @Test
    fun aRelationNeverChangesTypeAndGoesWithItsPair() {
        val trips = go { databases.create("Trips") }
        val people = go { databases.create("People") }
        val with = go { databases.addRelation(trips, "With", people) }
        val text = go { databases.addProperty(trips, "Note", PropertyType.TEXT) }
        assertFailsWith<IllegalArgumentException> { go { databases.setType(with, PropertyType.TEXT) } }
        assertFailsWith<IllegalArgumentException> { go { databases.setType(text, PropertyType.RELATION) } }
        assertFailsWith<IllegalArgumentException> { go { databases.addProperty(trips, "R", PropertyType.RELATION) } }
        val rome = go { pages.create("Rome", parentId = trips) }
        val ann = go { pages.create("Ann", parentId = people) }
        assertFailsWith<IllegalArgumentException> { go { databases.link(rome, with, rome) } }
        go { databases.link(rome, with, ann) }

        go { databases.deleteProperty(with) }

        // Both columns go to the Trash in one stamp, their links kept for a restore, and are deleted forever together.
        assertEquals(emptyList(), go { databases.properties(people) })
        assertEquals(1, go { databases.trashedProperties(people) }.size)
        go { databases.restoreProperty(with) }
        assertEquals(listOf(ann), go { databases.cells(trips, rome) }.getValue(with).pages)
        go { databases.deleteProperty(with) }
        go { databases.purgeProperty(with) }
        assertEquals(emptyList(), go { databases.trashedProperties(people) })
        assertEquals(emptyList(), go { db.linkDao().allLinks() })
    }

    @Test
    fun aLinkToAPageDeletedForGoodReadsAsAPlaceholder() {
        val trips = go { databases.create("Trips") }
        val people = go { databases.create("People") }
        val with = go { databases.addRelation(trips, "With", people) }
        val rome = go { pages.create("Rome", parentId = trips) }
        val ann = go { pages.create("Ann", parentId = people) }
        go { databases.link(rome, with, ann) }
        go { pages.trash(ann) }
        go { pages.purge(ann) }

        assertEquals(listOf(ann), go { databases.cells(trips, rome) }.getValue(with).pages)
        assertEquals(PageState.DELETED, go { databases.pageStates(listOf(ann)) }.getValue(ann))
    }

    // Templates

    @Test
    fun aTemplateCopiesBlocksAndIsKeptOutOfTheTreeAndACopyIsIndependent() {
        val page = go { pages.create("Weekly review") }
        val head = go { pages.addBlock(page, content = "Wins", type = BlockType.HEADING_2) }
        go { pages.addBlock(page, parent = head, content = "one") }
        val template = go { templates.saveAsTemplate(page) }
        assertEquals(listOf("Weekly review"), go { pages.children() }.map { it.title })
        assertEquals(listOf(template), go { templates.templates() }.map { it.id })
        assertFailsWith<IllegalArgumentException> { go { relations.relate(page, template) } }

        val copy = go { templates.create(template, "Week 41") }
        val outline = go { pages.outline(copy) }
        assertEquals(listOf("Wins" to 0, "one" to 1), outline.map { it.content to it.depth })
        assertTrue(outline.none { b -> b.id in go { pages.outline(template) }.map { it.id } })
        go { pages.setText(go { pages.outline(template) }.first().id, "Wins!") }
        assertEquals("Wins", go { pages.outline(copy) }.first().content)
        assertFailsWith<IllegalArgumentException> { go { templates.create(page, "x") } }
    }

    @Test
    fun aDatabaseTemplateCopiesItsSchemaViewsAndColourButNoRowsOrDoorway() {
        val trips = go { databases.create("Trips") }
        val people = go { databases.create("People") }
        val status = go { databases.addProperty(trips, "Status", PropertyType.SELECT) }
        go { databases.addOption(status, "Booked") }
        go { databases.addRelation(trips, "With", people) }
        go { databases.setHue(trips, 200) }
        go { databases.setDoorway(trips, labels.create("travel")) }
        val board = go { databases.addView(trips, "Board", ViewType.BOARD) }
        go { databases.setLayout(board, ViewType.BOARD, groupBy = status) }
        go { pages.create("Rome", parentId = trips) }
        val template = go { templates.saveAsTemplate(trips) }

        val copy = go { templates.create(template, "Trips 2027") }

        val props = go { databases.properties(copy) }
        assertEquals(listOf("Status", "With"), props.map { it.name })
        val copiedStatus = props.first().id
        assertNotEquals(status, copiedStatus)
        assertEquals(listOf("Booked"), go { databases.options(copiedStatus) }.map { it.name })
        assertEquals(copiedStatus, go { databases.views(copy) }.single { it.type == ViewType.BOARD }.groupBy)
        assertEquals(emptyList(), go { databases.members(copy) })
        assertEquals(200L, go { db.databaseDao().databases(listOf(shellId(copy))) }.single().hue)
        assertNull(go { db.databaseDao().databases(listOf(shellId(copy))) }.single().labelId)
        // The relation relates to the same database, with a new matching column there, named after the copy;
        // the template itself made none (a template is kept out of every database).
        assertEquals(listOf("Trips", "Trips 2027"), go { databases.properties(people) }.map { it.name }.sorted())
    }

    @Test
    fun aCanvasTemplateCopiesTheWholeBoardMindMapIncluded() {
        val board = go { canvases.create("Plan") }
        val root = go { canvases.addText(board, 0.0, 0.0, "root") }
        val child = go { canvases.addText(board, 10.0, 0.0, "child", parent = root) }
        go { canvases.addEdge(root, child, EdgeDirection.ONE_WAY, "next") }
        val template = go { templates.saveAsTemplate(board) }

        val copy = go { templates.create(template, "Plan 2") }

        val nodes = go { canvases.nodes(copy) }
        val copiedRoot = nodes.single { it.text == "root" }
        assertEquals(copiedRoot.id, nodes.single { it.text == "child" }.parentId)
        assertEquals(listOf("next"), go { canvases.edges(copy) }.map { it.label })
        assertTrue(nodes.none { it.id == root || it.id == child })
    }

    @Test
    fun aLinkedPageDeletedForGoodIsAPlaceholderFromEitherSide() {
        val trips = go { databases.create("Trips") }
        val people = go { databases.create("People") }
        val with = go { databases.addRelation(trips, "With", people) }
        val back = go { databases.properties(people) }.single().id
        val rome = go { pages.create("Rome", parentId = trips) }
        val ann = go { pages.create("Ann", parentId = people) }
        go { databases.link(rome, with, ann) }
        go { pages.trash(rome) }
        go { pages.purge(rome) }

        assertEquals(listOf(rome), go { databases.cells(people, ann) }.getValue(back).pages)
        assertEquals(PageState.DELETED, go { databases.pageStates(listOf(rome)) }.getValue(rome))
    }

    @Test
    fun aRelationColumnKeptAfterItsPairWasDeletedElsewhereStillLinks() = two(7) { a, b ->
        syncthing.now = 1_000
        val trips = go { a.databases.create("Trips") }
        val people = go { a.databases.create("People") }
        val with = go { a.databases.addRelation(trips, "With", people) }
        val back = go { a.databases.properties(people) }.single().id
        val rome = go { a.pages.create("Rome", parentId = trips) }
        val ann = go { a.pages.create("Ann", parentId = people) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.databases.deleteProperty(with) }
        syncthing.now = 3_000
        go { b.databases.renameProperty(back, "Trips taken") }
        settle(listOf(a, b))

        go { a.databases.link(ann, back, rome) }
        assertEquals(listOf(rome), go { a.databases.cells(people, ann) }.getValue(back).pages)
    }

    @Test
    fun aLinkTakenOffAfterATrashElsewhereLeavesThePageInTheTrash() = two(8) { a, b ->
        syncthing.now = 1_000
        val rome = go { a.pages.create("Rome") }
        val milan = go { a.pages.create("Milan") }
        go { a.relations.relate(rome, milan) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.pages.trash(milan) }
        syncthing.now = 3_000
        go { b.relations.unrelate(rome, milan) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertEquals(true, go { d.pages.page(milan) }!!.trashed)
    }

    @Test
    fun choosingWhatBlocksADatabaseTrashedElsewhereBringsItBack() = two(9) { a, b ->
        syncthing.now = 1_000
        val tasks = go { a.databases.create("Tasks") }
        val blockedBy = go { a.databases.addRelation(tasks, "Blocked by", tasks) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        go { a.pages.trash(tasks) }
        syncthing.now = 3_000
        go { b.databases.setBlockedBy(tasks, blockedBy) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertEquals(false, go { d.pages.page(tasks) }!!.trashed)
    }

    @Test
    fun aTemplateIsNotFoundNorAParentAndATrashedOneIsInTheTrash() {
        val page = go { pages.create("Weekly review") }
        go { pages.addBlock(page, content = "Wins of the week") }
        val template = go { templates.saveAsTemplate(page) }
        val search = com.hazia.factotum.data.search.SearchRepository(db)
        val now = LocalDateTime(2026, 10, 5, 12, 0)
        assertEquals(setOf(page), go { search.search("review", now) }.map { it.id }.toSet())
        assertEquals(1, go { search.search("wins", now) }.size)
        assertFailsWith<IllegalArgumentException> { go { pages.create("Under", parentId = template) } }
        assertFailsWith<IllegalArgumentException> { go { databases.create("Under", parentId = template) } }
        go { pages.trash(template) }
        assertEquals(listOf(template), go { pages.trashed() }.map { it.id })
    }

    @Test
    fun aTemplateIsNoDatabaseRowAndNoBoardOffersIt_SPEC_R181() {
        val trips = go { databases.create("Trips") }
        val travel = go { labels.create("travel") }
        go { databases.setDoorway(trips, travel) }
        val rome = go { pages.create("Rome", parentId = trips) }
        val notes = go { pages.create("Packing notes") }
        go { labels.labelPage(notes, travel) }
        // One template carries the doorway label, and one was moved under the database.
        val labelled = go { templates.saveAsTemplate(notes) }
        go { labels.labelPage(labelled, travel) }
        val under = go { templates.saveAsTemplate(rome) }
        go { pages.move(under, trips) }
        assertEquals(trips, go { pages.page(under) }!!.parentId)

        assertEquals(listOf(rome, notes).sorted(), go { databases.members(trips) })
        val view = go { databases.views(trips) }.single().id
        assertEquals(setOf(rome, notes), go { databases.rows(view) }.map { it.pageId }.toSet())
        val board = go { canvases.create("Plan") }
        assertFailsWith<IllegalArgumentException> { go { canvases.addPageCard(board, labelled, 0.0, 0.0) } }
        go { canvases.addPageCard(board, notes, 0.0, 0.0) }
        assertEquals(listOf(notes), go { canvases.nodes(board) }.map { it.pageRef })
    }

    @Test
    fun aJournalDaysWritingIsFoundUnderItsDate() {
        val dayPage = go { journal.day(day) }
        go { pages.addBlock(dayPage, content = "Walked to the harbour") }
        val hit = go { com.hazia.factotum.data.search.SearchRepository(db).search("harbour", LocalDateTime(2026, 10, 5, 12, 0)) }.single()
        assertEquals("2026-10-05", hit.owner)
    }

    private fun foundPages(query: String) = go { SearchRepository(db).search(query, LocalDateTime(2026, 10, 5, 12, 0)) }.map { it.id to it.text }

    /** SPEC:R125: a day is found by its date with no title of its own and with one, which finds it too. */
    @Test
    fun aJournalDayIsFoundByItsDateRenamedOrNot_SPEC_R125() {
        val page = go { journal.day(day) }
        go { journal.day(LocalDate(2026, 11, 7)) }
        assertEquals(listOf(page to "2026-10-05"), foundPages("2026-10-05"))
        go { pages.rename(page, "Rome") }
        assertEquals(listOf(page to "Rome 2026-10-05"), foundPages("2026-10-05"))
        assertEquals(listOf(page), foundPages("rome").map { it.first })
        go { pages.trash(page) }
        assertEquals(emptyList(), foundPages("2026-10-05"))
    }

    /** SPEC:R128: a date is looked for whole, so no day with the same numbers elsewhere in its own comes with it; its month finds the month. */
    @Test
    fun aDateFindsItsOwnDayAlone_SPEC_R128() {
        val days = listOf("2026-10-05", "2026-05-10", "2026-12-20", "2026-12-01", "2026-01-12").associateWith { go { journal.day(LocalDate.parse(it)) } }
        fun found(query: String) = foundPages(query).map { it.first }
        for (date in listOf("2026-10-05", "2026-12-20", "2026-12-01")) assertEquals(listOf(days[date]), found(date), date)
        assertEquals(listOf(days["2026-12-01"], days["2026-12-20"]), found("2026-12"))
        assertEquals(listOf(days["2026-12-20"]), found("2026-12-2"))
        go { pages.rename(days.getValue("2026-12-20"), "Rome") }
        assertEquals(listOf(days["2026-12-20"]), found("2026-12-20 ro"))
    }

    /** SPEC:R128: a day's cells share its date with its blocks, and come among them by when each was made, the newest first. */
    @Test
    fun aJournalDaysCellsComeAmongItsBlocksNewestFirst_SPEC_R128() {
        val page = go { journal.day(day) }
        val trips = go { databases.create("Trips") }
        val (note, place) = listOf("Note", "Place").map { go { databases.addProperty(trips, it, PropertyType.TEXT) } }
        val travel = go { labels.create("travel") }
        go { labels.labelPage(page, travel) }
        go { databases.setDoorway(trips, travel) }

        val early = go { pages.addBlock(page, content = "harbour at dawn") }
        go { databases.setText(page, place, "harbour square") }
        val late = go { pages.addBlock(page, after = early, content = "harbour at night") }
        go { databases.setText(page, note, "harbour hotel") }

        assertEquals(listOf(valueId(page, note), late, valueId(page, place), early), foundPages("harbour").map { it.first })
    }

    /**
     * SPEC:R125: a version before the dates kept a renamed day by its title alone, so as many entries
     * as now, with other words. The first open with this one makes the index again, and the next does not.
     */
    @Test
    fun anIndexFromBeforeTheDatesIsMadeAgainOnceOnOpen_SPEC_R125() {
        val page = go { journal.day(day) }
        go { pages.rename(page, "Rome") }
        fun sql(vararg statements: String) = go { db.useWriterConnection { c -> statements.forEach { c.execSQL(it) } } }
        fun reopen() { db.close(); open() }
        sql(
            "DROP TRIGGER page_search_update",
            "CREATE TRIGGER page_search_update AFTER UPDATE OF title, deleted_at ON page BEGIN SELECT 1; END",
            "UPDATE search_fts SET text = 'Rome' WHERE docid = (SELECT doc FROM search_key WHERE row_key = '$page')",
        )
        assertEquals(emptyList(), foundPages("2026-10-05"))
        reopen()
        assertEquals(listOf(page), foundPages("2026-10-05").map { it.first })

        // A word put in by hand is still there after another open.
        sql("UPDATE search_fts SET text = 'Compass' WHERE docid = (SELECT doc FROM search_key WHERE row_key = '$page')")
        reopen()
        assertEquals(listOf(page), foundPages("compass").map { it.first })
    }
}
