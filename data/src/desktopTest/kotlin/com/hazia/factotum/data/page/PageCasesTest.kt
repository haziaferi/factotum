package com.hazia.factotum.data.page

import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.room.execSQL
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.label.LabelRepository
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.search.SearchRepository
import com.hazia.factotum.data.syncedTables
import com.hazia.factotum.data.sync.FolderLayout
import com.hazia.factotum.data.sync.FolderSync
import com.hazia.factotum.data.sync.LostEntity
import com.hazia.factotum.data.sync.SyncFolder
import com.hazia.factotum.data.sync.RecordCodec
import com.hazia.factotum.data.sync.World
import com.hazia.factotum.data.sync.loadClock
import kotlinx.coroutines.runBlocking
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

/** ADR 12's cases (`decisions/cases/12-page-merge.jsonl`) for slice 12a, the owner's 2026-10-03 answers, and the page cases of ADR 08 and ADR 10. */
class PageCasesTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: FactotumDatabase
    private lateinit var pages: PageRepository
    private lateinit var labels: LabelRepository
    private var wall = 1_000L

    @Before fun open() {
        db = openFactotumDatabase(File(tmp.root, "pages.db")).database
        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { wall } })
        val newId = { "id-${n++}" }
        pages = PageRepository(db, writes, newId, { wall })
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

    private fun World.Device.texts(page: String) = runBlocking { pages.outline(page) }.map { it.content }

    @Test
    fun theLaterTextWinsAndTheEarlierIsKeptInHistoryWithOneNoticeDismissedEverywhere() = two(1) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        val hotel = runBlocking { a.pages.addBlock(page, content = "Hotel") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { a.pages.setText(hotel, "Hotel Roma") }
        syncthing.now = 3_000
        runBlocking { b.pages.setText(hotel, "Hotel Milano") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(listOf("Hotel Milano"), d.texts(page))
            val notices = runBlocking { d.pages.notices(page) }
            assertEquals(listOf(Triple(hotel, "Hotel Roma", page)), notices.map { Triple(it.rowId, it.lostText, it.pageId) })
            // tendril-loser-recoverable: the replaced text is in this device's History, linked to the notice.
            val merge = runBlocking { d.pages.revisions(page) }.single { it.reason == "MERGE" }
            assertEquals(notices.single().id, merge.noticeId)
            runBlocking { d.pages.restoreRevision(merge.id) }
            assertEquals(listOf("Hotel Roma"), d.texts(page))
        }
        settle(listOf(a, b))
        val notice = runBlocking { a.pages.notices(page) }.single().id
        runBlocking { b.pages.dismiss(notice) }
        settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(emptyList(), runBlocking { d.pages.notices(page) })
    }

    @Test
    fun aNoticeWrittenLateByTheOtherDeviceDoesNotUndoADismissal() = two(2) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { a.pages.rename(page, "Trip to Rome") }
        syncthing.now = 3_000
        runBlocking { b.pages.rename(page, "Trip to Milan") }
        // A sees B's title first, keeps its own in History, and dismisses the notice before B has seen anything.
        a.export(); b.export()
        syncthing.session("A", "B")
        a.import()
        syncthing.now = 4_000
        runBlocking { a.pages.dismiss(a.pages.notices(page).single().id) }
        // Only now does B see A's title, and write the notice itself.
        syncthing.now = 5_000
        b.import()
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals("Trip to Milan", runBlocking { d.pages.page(page) }!!.title)
            assertEquals(emptyList(), runBlocking { d.pages.notices(page) })
        }
    }

    @Test
    fun editsToDifferentBlocksBothStandWithNoNotice() = two(3) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        val flights = runBlocking { a.pages.addBlock(page, content = "Flights") }
        val budget = runBlocking { a.pages.addBlock(page, after = flights, content = "Budget") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { a.pages.setText(flights, "Flights booked") }
        runBlocking { b.pages.setText(budget, "Budget 900") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(listOf("Flights booked", "Budget 900"), d.texts(page))
            // tendril-block-uid-stable: the blocks are the ones that were made.
            assertEquals(listOf(flights, budget), runBlocking { d.pages.outline(page) }.map { it.id })
            assertEquals(emptyList(), runBlocking { d.pages.notices(page) })
        }
    }

    @Test
    fun concurrentInsertsAreBothOnThePageInOneOrderEverywhere() = two(4) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        val flights = runBlocking { a.pages.addBlock(page, content = "Flights") }
        runBlocking { a.pages.addBlock(page, after = flights, content = "Budget") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { a.pages.addBlock(page, after = flights, content = "Seats") }
        val last = runBlocking { b.pages.outline(page) }.last().id
        runBlocking { b.pages.addBlock(page, after = last, content = "Packing") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertEquals(listOf("Flights", "Seats", "Budget", "Packing"), d.texts(page))
    }

    @Test
    fun twoDevicesInsertingAtOneSpotKeepOneOrderByBlockId() = two(5) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        val flights = runBlocking { a.pages.addBlock(page, content = "Flights") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { a.pages.addBlock(page, after = flights, content = "from A") }
        runBlocking { b.pages.addBlock(page, after = flights, content = "from B") }
        settle(listOf(a, b))

        assertEquals(a.texts(page), b.texts(page))
        assertEquals(setOf("Flights", "from A", "from B"), a.texts(page).toSet())
    }

    @Test
    fun aLaterEditBringsATrashedPageBackAndAnEarlierOneDoesNot() = two(6) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        val other = runBlocking { a.pages.create("Notes") }
        val hotel = runBlocking { a.pages.addBlock(page, content = "Hotel") }
        val note = runBlocking { a.pages.addBlock(other, content = "Note") }
        settle(listOf(a, b))
        // tendril-later-edit-beats-trash: B trashes at 5, A edits at 7.
        syncthing.now = 5_000
        runBlocking { b.pages.trash(page) }
        syncthing.now = 7_000
        runBlocking { a.pages.setText(hotel, "Hotel Roma") }
        // The other way round: A edits at 8, B trashes at 9.
        syncthing.now = 8_000
        runBlocking { a.pages.setText(note, "Note 2") }
        syncthing.now = 9_000
        runBlocking { b.pages.trash(other) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(false, runBlocking { d.pages.page(page) }!!.trashed)
            assertEquals(listOf("Hotel Roma"), d.texts(page))
            assertEquals(true, runBlocking { d.pages.page(other) }!!.trashed)
        }
    }

    @Test
    fun aLaterEditBringsADeletedBlockBack() = two(7) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        val hotel = runBlocking { a.pages.addBlock(page, content = "Hotel") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { b.pages.deleteBlock(hotel) }
        syncthing.now = 3_000
        runBlocking { a.pages.setText(hotel, "Hotel Roma") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertEquals(listOf("Hotel Roma"), d.texts(page))
    }

    /** SPEC:R145: an edit made in the same millisecond as the deletion is after it when its device sorts later, and before it when it sorts earlier. */
    @Test
    fun anEditInTheMillisecondOfADeletionBringsTheBlockBackWhenItsDeviceSortsLater_SPEC_R145() = two(19) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        val hotel = runBlocking { a.pages.addBlock(page, content = "Hotel") }
        val seats = runBlocking { a.pages.addBlock(page, after = hotel, content = "Seats") }
        settle(listOf(a, b))
        syncthing.now = 5_000
        runBlocking { a.pages.deleteBlock(hotel) }
        runBlocking { b.pages.setText(hotel, "Hotel Roma") }
        syncthing.now = 6_000
        runBlocking { b.pages.deleteBlock(seats) }
        runBlocking { a.pages.setText(seats, "Seats 12") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertEquals(listOf("Hotel Roma"), d.texts(page), d.name)
    }

    @Test
    fun aLaterEditToASubPageBringsBackItsTrashedParents() = two(8) { a, b ->
        syncthing.now = 1_000
        val trip = runBlocking { a.pages.create("Trip") }
        val rome = runBlocking { a.pages.create("Rome", parentId = trip) }
        val day = runBlocking { a.pages.create("Day 1", parentId = rome) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { b.pages.trash(trip) }
        syncthing.now = 3_000
        runBlocking { a.pages.rename(day, "Day one") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            for (p in listOf(trip, rome, day)) assertEquals(false, runBlocking { d.pages.page(p) }!!.trashed, p)
        }
    }

    @Test
    fun aMoveALabelOrASubPageMadeUnderItAfterTheTrashBringsAPageBackStampedJustAboveTheTrash_SPEC_R145() = two(16) { a, b ->
        syncthing.now = 1_000
        val moved = runBlocking { a.pages.create("Moved") }
        val labelled = runBlocking { a.pages.create("Labelled") }
        val parent = runBlocking { a.pages.create("Parent") }
        val shelf = runBlocking { a.pages.create("Shelf") }
        val work = runBlocking { a.labels.create("work") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        val trashed = listOf(moved, labelled, parent).associateWith { p ->
            runBlocking { b.pages.trash(p) }
            runBlocking { b.db.pageDao().pages(listOf(p)) }.single().let { Stamp(it.goneHlc, it.goneDevice) }
        }
        syncthing.now = 3_000
        runBlocking { a.pages.move(moved, shelf) }
        runBlocking { a.labels.labelPage(labelled, work) }
        runBlocking { a.pages.create("Child", parentId = parent) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) for ((p, gone) in trashed) {
            val row = runBlocking { d.db.pageDao().pages(listOf(p)) }.single()
            assertNull(row.deletedAt, "${d.name}: ${row.title} is back")
            // A revival is stamped just above the trash it undoes: its time, its device and "~".
            assertEquals(Stamp(gone.hlc, gone.device + "~"), Stamp(row.goneHlc, row.goneDevice), "${d.name}: ${row.title}'s revival")
        }
    }

    @Test
    fun twoGroupsOfOneBlockEditedOnTwoDevicesBothStand_SPEC_R141() = two(17) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        val flights = runBlocking { a.pages.addBlock(page, content = "Flights") }
        val pack = runBlocking { a.pages.addBlock(page, after = flights, content = "Pack", type = BlockType.TODO) }
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { b.pages.setAttrs(pack, BlockAttrs(checked = true)) }
        runBlocking { b.pages.moveBlock(pack) }
        syncthing.now = 3_000
        runBlocking { a.pages.setType(pack, BlockType.BULLETED) }
        runBlocking { a.pages.setText(pack, "Pack the bags") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            val shown = runBlocking { d.pages.outline(page) }
            // B's place and attributes, A's type and text.
            assertEquals(listOf(pack, flights), shown.map { it.id }, d.name)
            assertEquals(Triple(BlockType.BULLETED, "Pack the bags", BlockAttrs(checked = true)), shown.first().let { Triple(it.type, it.content, it.attrs) }, d.name)
            assertEquals(emptyList(), runBlocking { d.pages.notices(page) }, d.name)
        }
    }

    @Test
    fun withThreeDevicesEveryReplacedTextIsKeptInAHistoryAndNoticedEverywhere_SPEC_R143() {
        val w = World(tmp.root, 18)
        try {
            val (a, b, c) = listOf("A", "B", "C").map { w.Device(it) }
            w.syncthing.now = 1_000
            val page = runBlocking { a.pages.create("Trip") }
            val hotel = runBlocking { a.pages.addBlock(page, content = "Hotel") }
            w.settle(listOf(a, b, c))
            w.syncthing.now = 2_000
            runBlocking { a.pages.setText(hotel, "Hotel Roma") }
            w.syncthing.now = 3_000
            runBlocking { b.pages.setText(hotel, "Hotel Milano") }
            w.syncthing.now = 4_000
            runBlocking { c.pages.setText(hotel, "Hotel Napoli") }
            // B and C each read A's text before they read each other's.
            a.export()
            w.syncthing.session("A", "B")
            w.syncthing.session("A", "C")
            b.import()
            c.import()
            w.settle(listOf(a, b, c))

            val replaced = setOf("Hotel Roma", "Hotel Milano")
            for (d in listOf(a, b, c)) {
                assertEquals(listOf("Hotel Napoli"), d.texts(page), d.name)
                assertEquals(replaced, runBlocking { d.pages.notices(page) }.map { it.lostText }.toSet(), d.name)
            }
            // Each replaced text is a MERGE version in at least one device's History.
            for (text in replaced) {
                val kept = listOf(a, b, c).filter { d -> runBlocking { d.db.pageDao().run { revisionsOf(page).map { requireNotNull(revision(it.id)) } } }.any { it.reason == "MERGE" && "\"$text\"" in it.blocksJson } }
                assertTrue(kept.isNotEmpty(), "$text is in no device's History")
            }
        } finally {
            w.close()
        }
    }

    @Test
    fun trashTakesSubPagesAndRestoreBringsBackOnlyThoseTrashedTogether() {
        val trip = runBlocking { pages.create("Trip") }
        val rome = runBlocking { pages.create("Rome", parentId = trip) }
        val milan = runBlocking { pages.create("Milan", parentId = trip) }
        wall = 2_000
        runBlocking { pages.trash(milan) }
        wall = 3_000
        runBlocking { pages.trash(trip) }
        assertEquals(listOf(true, true, true), listOf(trip, rome, milan).map { runBlocking { pages.page(it) }!!.trashed })
        assertEquals(listOf(trip), runBlocking { pages.trashed() }.map { it.id })

        runBlocking { pages.restore(trip) }

        assertEquals(listOf(false, false, true), listOf(trip, rome, milan).map { runBlocking { pages.page(it) }!!.trashed })
        assertEquals(listOf("Rome"), runBlocking { pages.children(trip) }.map { it.title })
    }

    @Test
    fun deleteForeverOnlyFromTheTrashAndItTakesSubPagesBlocksAndLabels() {
        val trip = runBlocking { pages.create("Trip") }
        val rome = runBlocking { pages.create("Rome", parentId = trip) }
        runBlocking { pages.addBlock(rome, content = "Colosseum") }
        val work = runBlocking { labels.create("work") }
        runBlocking { labels.labelPage(rome, work) }
        assertFailsWith<IllegalArgumentException> { runBlocking { pages.purge(trip) } }

        runBlocking { pages.trash(trip) }
        runBlocking { pages.purge(trip) }

        assertNull(runBlocking { pages.page(rome) })
        // tendril-page-delete-no-orphans
        val left = runBlocking {
            db.useReaderConnection { c ->
                c.usePrepared("SELECT (SELECT count(*) FROM block) + (SELECT count(*) FROM page_label) + (SELECT count(*) FROM page)") { it.step(); it.getLong(0) }
            }
        }
        assertEquals(0, left)
    }

    @Test
    fun aPageCannotGoUnderItself() {
        val trip = runBlocking { pages.create("Trip") }
        val rome = runBlocking { pages.create("Rome", parentId = trip) }
        assertFailsWith<IllegalArgumentException> { runBlocking { pages.move(trip, rome) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { pages.move(trip, trip) } }
        runBlocking { pages.move(rome, null) }
        assertEquals(listOf("Rome", "Trip"), runBlocking { pages.children() }.map { it.title })
    }

    @Test
    fun blocksNestAndKeepTheirOrderAfterTheKeysRunOutOfRoom() {
        val page = runBlocking { pages.create("Trip") }
        val first = runBlocking { pages.addBlock(page, content = "first") }
        val last = runBlocking { pages.addBlock(page, after = first, content = "last") }
        // Each new block goes straight after the first, halving the gap until a Double cannot hold one.
        val added = (1..80).map { runBlocking { pages.addBlock(page, after = first, content = "n$it") } }
        val child = runBlocking { pages.addBlock(page, parent = last, content = "child", type = BlockType.TODO) }

        val outline = runBlocking { pages.outline(page) }
        assertEquals(listOf("first") + (80 downTo 1).map { "n$it" } + listOf("last", "child"), outline.map { it.content })
        assertEquals(1, outline.single { it.id == child }.depth)
        assertEquals(80, added.distinct().size)
        runBlocking { pages.moveBlock(last) }
        assertEquals(listOf("last", "child", "first"), runBlocking { pages.outline(page) }.map { it.content }.take(3))
    }

    /** SPEC:R149: a block's kind and its tick are the page's content too: a change to either keeps the page as it was, as a change to its text does. */
    @Test
    fun aChangedKindOrTickKeepsThePageAsItWasFirst_SPEC_R149() {
        val page = runBlocking { pages.create("Trip") }
        val pack = runBlocking { pages.addBlock(page, content = "Pack", type = BlockType.TODO) }
        fun shown() = runBlocking { pages.outline(page) }.single().let { it.type to (it.attrs.checked == true) }
        wall += 10 * 60 * 1000
        runBlocking { pages.setAttrs(pack, BlockAttrs(checked = true)) }
        val unticked = runBlocking { pages.revisions(page) }.first()
        wall += 10 * 60 * 1000
        runBlocking { pages.setType(pack, BlockType.BULLETED) }
        val todo = runBlocking { pages.revisions(page) }.first()

        runBlocking { pages.restoreRevision(todo.id) }
        assertEquals(BlockType.TODO to true, shown())
        runBlocking { pages.restoreRevision(unticked.id) }
        assertEquals(BlockType.TODO to false, shown())

        // An icon is in no version, so a change to it keeps none.
        wall += 10 * 60 * 1000
        val kept = runBlocking { pages.revisions(page) }
        runBlocking { pages.setIcon(page, "plane") }
        assertEquals(kept, runBlocking { pages.revisions(page) })
    }

    /** SPEC:R149: versions dated ahead, kept before the clock was set back, neither stop new ones, nor let every edit keep one, nor push the new ones out. */
    @Test
    fun aClockSetBackLeavesHistoryKeepingAVersionEveryTenMinutes_SPEC_R149() {
        val ten = 10 * 60 * 1000L
        wall = 1_000 * ten
        val page = runBlocking { pages.create("Trip") }
        val hotel = runBlocking { pages.addBlock(page, content = "Hotel") }
        repeat(60) { wall += ten; runBlocking { pages.setText(hotel, "ahead $it") } }

        wall = ten
        runBlocking { pages.setText(hotel, "back 1") }
        runBlocking { pages.setText(hotel, "back 2") }
        wall += ten
        runBlocking { pages.setText(hotel, "back 3") }

        val versions = runBlocking { pages.revisions(page) }
        assertEquals(50, versions.size)
        // Newest first, in the order they were kept: "back 2" as it was, then "ahead 59", then those dated ahead.
        assertEquals(listOf(2 * ten, ten, 1_060 * ten), versions.take(3).map { it.at })
        runBlocking { pages.restoreRevision(versions.first().id) }
        assertEquals(listOf("back 2"), runBlocking { pages.outline(page) }.map { it.content })
    }

    /**
     * SPEC:R143, R149: one sync that replaces sixty texts of a page keeps all sixty, and pushes no
     * edit's version out; a replaced one goes, past fifty, only once its notice is dismissed.
     */
    @Test
    fun manyTextsReplacedByOneSyncAreAllKeptUntilTheirNoticesAreDismissed_SPEC_R149() = two(20) { a, b ->
        val ten = 10 * 60 * 1000L
        syncthing.now = ten
        val page = runBlocking { a.pages.create("Trip") }
        val blocks = (1..60).map { runBlocking { a.pages.addBlock(page, content = "n$it") } }
        settle(listOf(a, b))
        for (i in 2..4) { syncthing.now = i * ten; runBlocking { a.pages.setText(blocks[0], "draft $i") } }
        fun kept(reason: String) = runBlocking { a.pages.revisions(page) }.filter { it.reason == reason }
        settle(listOf(a, b))
        syncthing.now = 5 * ten
        blocks.forEachIndexed { i, id -> runBlocking { a.pages.setText(id, "A $i") } }
        val edits = kept("EDIT")
        syncthing.now += 1_000
        blocks.forEachIndexed { i, id -> runBlocking { b.pages.setText(id, "B $i") } }
        settle(listOf(a, b))

        assertEquals(edits, kept("EDIT"))
        val notices = runBlocking { a.pages.notices(page) }
        assertEquals(60, notices.size)
        assertEquals(notices.map { it.id }.toSet(), kept("MERGE").map { it.noticeId }.toSet())

        // The five oldest and the newest dismissed: at the next version those five go, past fifty as they are, and no other.
        val merges = kept("MERGE")
        (merges.takeLast(5) + merges.first()).forEach { m -> runBlocking { a.pages.dismiss(requireNotNull(m.noticeId)) } }
        syncthing.now += ten
        runBlocking { a.pages.setText(blocks[0], "after") }
        assertEquals(merges.dropLast(5), kept("MERGE"))
        assertEquals(edits.size + 1, kept("EDIT").size)
    }

    @Test
    fun historyKeepsAnEditAtMostEveryTenMinutesFiftyKeptAndRestores() {
        val page = runBlocking { pages.create("Trip") }
        val hotel = runBlocking { pages.addBlock(page, content = "Hotel") }
        runBlocking { pages.setText(hotel, "Hotel Roma") }
        runBlocking { pages.setText(hotel, "Hotel Roma 2") }
        assertEquals(1, runBlocking { pages.revisions(page) }.size)

        wall += 10 * 60 * 1000
        runBlocking { pages.setText(hotel, "Hotel Milano") }
        val revisions = runBlocking { pages.revisions(page) }
        assertEquals(2, revisions.size)
        runBlocking { pages.restoreRevision(revisions.first().id) }
        assertEquals(listOf("Hotel Roma 2"), runBlocking { pages.outline(page) }.map { it.content })
        assertEquals("RESTORE", runBlocking { pages.revisions(page) }.first().reason)

        repeat(60) { wall += 10 * 60 * 1000; runBlocking { pages.setText(hotel, "v$it") } }
        assertEquals(50, runBlocking { pages.revisions(page) }.size)
    }

    @Test
    fun restoringAnOlderVersionDeletesBlocksItDidNotHaveAndBringsBackOnesItDid() {
        val page = runBlocking { pages.create("Trip") }
        val hotel = runBlocking { pages.addBlock(page, content = "Hotel") }
        wall += 10 * 60 * 1000
        runBlocking { pages.deleteBlock(hotel) }
        val before = runBlocking { pages.revisions(page) }.first()
        runBlocking { pages.addBlock(page, content = "Packing") }

        runBlocking { pages.restoreRevision(before.id) }

        assertEquals(listOf(hotel), runBlocking { pages.outline(page) }.map { it.id })
    }

    @Test
    fun aPageCarriesManyLabelsAndAMergedOrDeletedLabelReadsRight() {
        val page = runBlocking { pages.create("Trip") }
        val work = runBlocking { labels.create("work") }
        val urgent = runBlocking { labels.create("urgent") }
        // tendril-page-many-labels
        runBlocking { labels.labelPage(page, work); labels.labelPage(page, urgent); labels.labelPage(page, work) }
        assertEquals(listOf("work", "urgent"), runBlocking { labels.labelsOfPage(page) }.map { it.name })
        // tendril-database-doorway: a label's pages.
        assertEquals(listOf(page), runBlocking { labels.pagesLabelled(work) })

        runBlocking { labels.unlabelPage(page, urgent) }
        assertEquals(listOf("work"), runBlocking { labels.labelsOfPage(page) }.map { it.name })
        runBlocking { labels.labelPage(page, urgent) }
        runBlocking { labels.delete(urgent) }
        assertEquals(listOf("work"), runBlocking { labels.labelsOfPage(page) }.map { it.name })
        runBlocking { pages.trash(page) }
        assertEquals(emptyList(), runBlocking { labels.pagesLabelled(work) })
    }

    @Test
    fun aLabelPutOnAPageOnTwoDevicesIsOneRowAndMergedLabelsShowOnce() = two(9) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        settle(listOf(a, b))
        val mine = runBlocking { a.labels.create("Travel") }
        syncthing.now = 2_000
        val theirs = runBlocking { b.labels.create("travel") }
        runBlocking { a.labels.labelPage(page, mine) }
        runBlocking { b.labels.labelPage(page, theirs) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertEquals(listOf("Travel"), runBlocking { d.labels.labelsOfPage(page) }.map { it.name })
    }

    @Test
    fun aPageIsFoundByATitleWordAndABodyWordAccentsFoldedAndNothingUnderTheTrash() {
        val search = SearchRepository(db)
        val now = LocalDateTime(2026, 10, 5, 12, 0)
        val trip = runBlocking { pages.create("Viaggio a Roma") }
        val rome = runBlocking { pages.create("Giorno uno", parentId = trip) }
        runBlocking { pages.addBlock(rome, content = "Perché il Colosseo") }

        // tendril-title-and-body, chronicle-accents-folded
        assertEquals(listOf("PAGE" to trip), runBlocking { search.search("viag", now) }.map { it.kind to it.id })
        val body = runBlocking { search.search("perche", now) }.single()
        assertEquals("BLOCK" to "Giorno uno", body.kind to body.owner)

        runBlocking { pages.trash(trip) }
        assertEquals(emptyList(), runBlocking { search.search("perche", now) } + runBlocking { search.search("viag", now) })
        runBlocking { pages.restore(trip) }
        assertEquals(1, runBlocking { search.search("perche", now) }.size)
    }

    /** SPEC:R127: a live page a sync left under one in the Trash is in the tree, at the top, so it is found, and what is on it too. */
    @Test
    fun aLivePageLeftUnderOneInTheTrashIsFound_SPEC_R127() {
        val search = SearchRepository(db)
        val now = LocalDateTime(2026, 10, 5, 12, 0)
        val trip = runBlocking { pages.create("Viaggio a Roma") }
        val rome = runBlocking { pages.create("Giorno a Roma", parentId = trip) }
        val block = runBlocking { pages.addBlock(rome, content = "Il Colosseo a Roma") }

        // As when another device trashed the page above before this one reached it.
        runBlocking { db.useWriterConnection { it.execSQL("UPDATE page SET deleted_at = 1 WHERE id = '$trip'") } }

        assertEquals(listOf(rome), runBlocking { pages.children() }.map { it.id })
        assertEquals(listOf("PAGE" to rome, "BLOCK" to block), runBlocking { search.search("roma", now) }.map { it.kind to it.id })
    }

    @Test
    fun aBlockStaysOnItsPage() {
        val page = runBlocking { pages.create("Trip") }
        val other = runBlocking { pages.create("Notes") }
        val hotel = runBlocking { pages.addBlock(page, content = "Hotel") }
        val failure = runCatching {
            runBlocking { db.useWriterConnection { it.execSQL("UPDATE block SET page_id = '$other' WHERE id = '$hotel'") } }
        }.exceptionOrNull()
        assertTrue(failure != null && "does not change" in failure.message.orEmpty(), failure.toString())
    }

    @Test
    fun aRenameKeepsTheIconAndAnIconOrFormatChangedApartRaisesNoNotice() = two(10) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip", icon = "plane") }
        val hotel = runBlocking { a.pages.addBlock(page, content = "Hotel") }
        runBlocking { a.pages.rename(page, "Trip to Rome") }
        assertEquals("plane", runBlocking { a.pages.page(page) }!!.icon)
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { a.pages.setIcon(page, "train") }
        runBlocking { a.pages.setText(hotel, "Hotel", spans = "[bold]") }
        syncthing.now = 3_000
        runBlocking { b.pages.setIcon(page, "car") }
        runBlocking { b.pages.setText(hotel, "Hotel", spans = "[italic]") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals("car", runBlocking { d.pages.page(page) }!!.icon)
            assertEquals(emptyList(), runBlocking { d.pages.notices(page) })
        }
    }

    @Test
    fun deletingALabelLeavesATrashedPageThatCarriedItInTheTrash() = two(11) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        val work = runBlocking { a.labels.create("work") }
        runBlocking { a.labels.labelPage(page, work) }
        syncthing.now = 2_000
        runBlocking { a.pages.trash(page) }
        syncthing.now = 3_000
        runBlocking { a.labels.delete(work) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertEquals(true, runBlocking { d.pages.page(page) }!!.trashed)
    }

    @Test
    fun placingBlocksNeverWritesOverAMoveOrADeletionMadeElsewhere() = two(12) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        val first = runBlocking { a.pages.addBlock(page, content = "first") }
        val gone = runBlocking { a.pages.addBlock(page, after = first, content = "gone") }
        val moved = runBlocking { a.pages.addBlock(page, after = gone, content = "moved") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { b.pages.deleteBlock(gone) }
        runBlocking { b.pages.moveBlock(moved, parent = first) }
        syncthing.now = 3_000
        // Sixty blocks at one spot: a Double key ran out of room here and re-keyed every sibling.
        repeat(60) { runBlocking { a.pages.addBlock(page, after = first, content = "n$it") } }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            val outline = runBlocking { d.pages.outline(page) }
            assertTrue(outline.none { it.id == gone })
            assertEquals(first, outline.single { it.id == moved }.parentId)
        }
    }

    @Test
    fun aPurgeHoldsEvenWhenTheTrashArrivedFirstAndBroughtThePageBack() = two(13) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        val hotel = runBlocking { a.pages.addBlock(page, content = "Hotel") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { a.pages.trash(page) }
        a.export()
        syncthing.session("A", "B")
        syncthing.now = 3_000
        runBlocking { a.pages.purge(page) }
        syncthing.now = 4_000
        runBlocking { b.pages.setText(hotel, "Hotel Roma") }
        // B reads the trash alone: its later edit brings the page back there.
        b.import()
        assertEquals(false, runBlocking { b.pages.page(page) }!!.trashed)
        settle(listOf(a, b))

        for (d in listOf(a, b)) assertNull(runBlocking { d.pages.page(page) })
    }

    @Test
    fun aLivePageUnderATrashedOneIsShownAtTheTopAndADeleteForeverLeavesIt() {
        val trip = runBlocking { pages.create("Trip") }
        val rome = runBlocking { pages.create("Rome", parentId = trip) }
        runBlocking { pages.trash(trip) }
        // What a revive leaves: the sub-page live again, its parent still in the trash.
        runBlocking { db.useWriterConnection { it.execSQL("UPDATE page SET deleted_at = NULL WHERE id = '$rome'") } }
        assertEquals(listOf("Rome"), runBlocking { pages.children() }.map { it.title })
        assertEquals(listOf(trip), runBlocking { pages.trashed() }.map { it.id })

        runBlocking { pages.purge(trip) }

        assertEquals(null to false, runBlocking { pages.page(rome) }!!.let { it.parentId to it.trashed })
    }

    @Test
    fun twoPagesMovedUnderEachOtherApartAreBothShownAtTheTop() = two(14) { a, b ->
        syncthing.now = 1_000
        val p = runBlocking { a.pages.create("P") }
        val q = runBlocking { a.pages.create("Q") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { a.pages.move(p, q) }
        runBlocking { b.pages.move(q, p) }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals(listOf("P", "Q"), runBlocking { d.pages.children() }.map { it.title })
            runBlocking { d.pages.trash(p) }
            assertEquals(1, runBlocking { d.pages.trashed() }.size)
        }
    }

    @Test
    fun aBlockGoesOnlyUnderALiveBlockOfItsPageAndNeverUnderItself() {
        val page = runBlocking { pages.create("Trip") }
        val other = runBlocking { pages.create("Notes") }
        val a = runBlocking { pages.addBlock(page, content = "a") }
        val a1 = runBlocking { pages.addBlock(page, parent = a, content = "a1") }
        val elsewhere = runBlocking { pages.addBlock(other, content = "x") }
        assertFailsWith<IllegalArgumentException> { runBlocking { pages.addBlock(page, parent = elsewhere) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { pages.moveBlock(a, parent = a1) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { pages.moveBlock(a, parent = a) } }
        runBlocking { pages.deleteBlock(a1) }
        assertFailsWith<IllegalArgumentException> { runBlocking { pages.addBlock(page, parent = a1) } }
    }

    @Test
    fun aPurgeUndoneByALaterEditBringsBackWhatThePurgeTookOnThisDevice() = two(15) { a, b ->
        syncthing.now = 1_000
        val page = runBlocking { a.pages.create("Trip") }
        val hotel = runBlocking { a.pages.addBlock(page, content = "Hotel") }
        settle(listOf(a, b))
        syncthing.now = 2_000
        runBlocking { a.pages.trash(page) }
        syncthing.now = 3_000
        runBlocking { a.pages.purge(page) }
        // B renames the page after the purge, before it has heard of either: the page stands (ADR 01).
        syncthing.now = 4_000
        runBlocking { b.pages.rename(page, "Trip to Rome") }
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertEquals("Trip to Rome", runBlocking { d.pages.page(page) }!!.title)
            assertEquals(listOf(hotel), runBlocking { d.pages.outline(page) }.map { it.id })
        }
    }

    /**
     * SPEC:R144: a replaced picture whose line came without its size offers nothing to bring back,
     * and the settle goes on: thrown, it would stay in `sync_lost` and stop every import's settle.
     */
    @Test
    fun aReplacedPictureWithoutItsSizeDoesNotStopTheSettle() {
        val page = runBlocking { pages.create("Trip") }
        val block = runBlocking { pages.addBlock(page, content = "Rome") }
        val sizeless = RecordCodec.encodeGroup(Group(Stamp(1, "B"), mapOf("image" to "rome.png")))
        runBlocking { db.syncDao().addLost(listOf(LostEntity(0, block, BLOCK, BLOCK_IMAGE, sizeless))) }

        runBlocking { pages.settle() }

        assertEquals(emptyList(), runBlocking { db.syncDao().lost() })
        assertEquals(emptyList(), runBlocking { pages.notices(page) })
    }

    /**
     * SPEC:R147, R148: a page a sync left live under one already in the Trash shows at the top of the
     * tree, so a trash of the page above both leaves it: taken, no restore of that page would reach it.
     */
    @Test
    fun aTrashStopsAtAPageAlreadyInTheTrash() = two(17) { a, b ->
        syncthing.now = 1_000
        val trip = runBlocking { a.pages.create("Trip") }
        val rome = runBlocking { a.pages.create("Rome", parentId = trip) }
        val hotels = runBlocking { a.pages.create("Hotels") }
        settle(listOf(a, b))
        // B's move comes before A's trash, so it does not bring Rome back (revive): it arrives after it.
        syncthing.now = 2_000
        runBlocking { b.pages.move(hotels, parentId = rome) }
        syncthing.now = 3_000
        runBlocking { a.pages.trash(rome) }
        settle(listOf(a, b))
        check(runBlocking { a.pages.page(rome) }?.trashed == true && runBlocking { a.pages.page(hotels) }?.trashed == false) {
            "a sync left Hotels live under Rome in the Trash"
        }
        syncthing.now = 4_000

        runBlocking { a.pages.trash(trip) }

        assertEquals(false, runBlocking { a.pages.page(hotels) }?.trashed)
        runBlocking { a.pages.restore(trip) }
        assertEquals(true, runBlocking { a.pages.page(rome) }?.trashed, "Rome went to the Trash on its own, before")
    }

    /**
     * SPEC:R146, R148: "delete forever" moves a live page a sync left under the purged one to the top.
     * The move is the app's: one trashed on another device meanwhile stays in the Trash.
     */
    @Test
    fun aDeleteForeverBringsBackNoPageTrashedElsewhereMeanwhile_SPEC_R146() = two(21) { a, b ->
        syncthing.now = 1_000
        val trip = runBlocking { a.pages.create("Trip") }
        val hotels = runBlocking { a.pages.create("Hotels") }
        settle(listOf(a, b))
        // B's move comes before A's trash, so it does not bring Trip back: Hotels is live under it.
        syncthing.now = 2_000
        runBlocking { b.pages.move(hotels, parentId = trip) }
        syncthing.now = 3_000
        runBlocking { a.pages.trash(trip) }
        settle(listOf(a, b))
        syncthing.now = 4_000
        runBlocking { a.pages.trash(hotels) }
        syncthing.now = 5_000
        runBlocking { b.pages.purge(trip) }
        assertEquals(null to false, runBlocking { b.pages.page(hotels) }!!.let { it.parentId to it.trashed })
        settle(listOf(a, b))

        for (d in listOf(a, b)) {
            assertNull(runBlocking { d.pages.page(trip) }, d.name)
            assertEquals(null to true, runBlocking { d.pages.page(hotels) }!!.let { it.parentId to it.trashed }, d.name)
        }
    }

    /**
     * Two purges taken back by two files, the inner one only on the read again: A's own file and
     * B's, read first, name Rome's block while Rome's purge still stands, and only B's later file
     * takes that purge back. No file after it names the block: C, which takes Trip back, never
     * had it. The block must wait for Rome, not be dropped as under a page gone for good. Every
     * line is its own segment, as lines either side of a segment's end are: a block and its page's
     * revival in one merge would meet there, and hide the order.
     */
    @Test
    fun aPurgeTakenBackOnlyByTheReadAgainBringsBackTheRowsReadBeforeIt_SPEC_R28() {
        val w = World(tmp.root, 16, segmentBytes = 1, snapshotEvery = Int.MAX_VALUE)
        try {
            val (a, b, c) = listOf("A", "B", "C").map { w.Device(it) }
            w.syncthing.now = 1_000
            val trip = runBlocking { a.pages.create("Trip") }
            val rome = runBlocking { a.pages.create("Rome", parentId = trip) }
            w.settle(listOf(a, b, c))
            w.syncthing.now = 1_500
            val hotel = runBlocking { a.pages.addBlock(rome, content = "Hotel") }
            w.settle(listOf(a, b))
            w.syncthing.now = 2_000
            runBlocking { a.pages.trash(trip) }
            w.syncthing.now = 3_000
            runBlocking { a.pages.purge(trip) }
            // B renames Rome and C renames Trip after the purge, before either has heard of it.
            w.syncthing.now = 4_000
            runBlocking { b.pages.rename(rome, "Rome in May") }
            runBlocking { c.pages.rename(trip, "Trip to Italy") }
            for (d in listOf(a, b, c)) d.export()
            // A lists B's folder before C's: the first read drops Rome under a purged Trip and takes
            // Trip back; the read again meets the block's lines, A's and B's, before B's Rome takes
            // Rome back, and C's files, read last, do not name the block.
            w.syncthing.session("A", "B")
            w.syncthing.session("A", "C")
            a.import()
            assertEquals(listOf(hotel), runBlocking { a.pages.outline(rome) }.map { it.id })

            w.settle(listOf(a, b, c))
            for (d in listOf(a, b, c)) {
                assertEquals("Rome in May", runBlocking { d.pages.page(rome) }!!.title)
                assertEquals(listOf(hotel), runBlocking { d.pages.outline(rome) }.map { it.id })
            }
        } finally {
            w.close()
        }
    }

    /**
     * SPEC:R28: an import whose read again is cut short, as a kill cuts it at the first of the
     * device's own files, leaves that read owed: the next start, a data layer built anew, does it.
     * B took Trip before A wrote the block, so only A's own files hold the block.
     */
    @Test
    fun aReadAgainCutShortByAKillIsDoneAtTheNextStart_SPEC_R28() = two(18) { a, b ->
        syncthing.now = 1_000
        val trip = runBlocking { a.pages.create("Trip") }
        settle(listOf(a, b))
        syncthing.now = 1_500
        val hotel = runBlocking { a.pages.addBlock(trip, content = "Hotel") }
        // In A's own files before the purge: a purge leaves a row it took out of the next export.
        a.export()
        syncthing.now = 2_000
        runBlocking { a.pages.trash(trip) }
        syncthing.now = 3_000
        runBlocking { a.pages.purge(trip) }
        a.export()
        syncthing.now = 4_000
        runBlocking { b.pages.rename(trip, "Trip to Rome") }
        b.export()
        syncthing.session("A", "B")
        val inner = syncthing.folder("A")
        val killed = object : SyncFolder by inner {
            override fun read(path: String): ByteArray? =
                if (path.startsWith(FolderLayout.dir("A") + "/")) throw IllegalStateException("killed at the read") else inner.read(path)
        }
        assertFailsWith<IllegalStateException>("the read again did not reach A's own files") {
            runBlocking { FolderSync(a.db, killed, "A", a.db.syncDao().loadClock("A") { syncthing.now }, a.db.syncedTables()).import() }
        }

        val started = Device("A")
        started.import()

        assertEquals("Trip to Rome", runBlocking { started.pages.page(trip) }!!.title)
        assertEquals(listOf(hotel), runBlocking { started.pages.outline(trip) }.map { it.id }, "the kill during the read again lost it")
    }

    /**
     * A purge taken back by a line that waited for its parent: B moved Rome, purged on A, under a
     * new page, and Rome's line reaches A in a file listed before the new page's. Rome waits, the
     * page arrives, and only the retry of the waiting lines, after the files, brings Rome back: its
     * block, which no file A reads names but A's own, must come back with it.
     */
    @Test
    fun aPurgeTakenBackByALineThatWaitedForItsParentBringsBackTheRowsUnderIt_SPEC_R28() {
        val w = World(tmp.root, 16)
        try {
            val (a, b) = listOf("A", "B").map { w.Device(it) }
            w.syncthing.now = 1_000
            val rome = runBlocking { a.pages.create("Rome") }
            val hotel = runBlocking { a.pages.addBlock(rome, content = "Hotel") }
            w.settle(listOf(a, b))
            w.syncthing.now = 2_000
            runBlocking { a.pages.trash(rome) }
            w.syncthing.now = 3_000
            runBlocking { a.pages.purge(rome) }
            a.export()
            // B, before it hears of the purge, puts Rome under a new page.
            w.syncthing.now = 4_000
            val italy = runBlocking { b.pages.create("Italy") }
            runBlocking { b.pages.move(rome, italy) }
            b.export()
            val bFolder = w.syncthing.folder("B")
            val bLines = bFolder.list(FolderLayout.dir("B")).flatMap { name ->
                bFolder.read("${FolderLayout.dir("B")}/$name")!!.decodeToString().lines().filter { it.isNotEmpty() }
            }
            val (romeLine, italyLine) = listOf(rome, italy).map { id -> bLines.last { "\"id\":\"$id\"" in it } }
            val aFolder = w.syncthing.folder("A")
            aFolder.replace(FolderLayout.segment("X", 0), "$romeLine\n".encodeToByteArray())
            aFolder.replace(FolderLayout.segment("Y", 0), "$italyLine\n".encodeToByteArray())

            a.import()
            assertEquals(italy, runBlocking { a.pages.page(rome) }?.parentId)
            assertEquals(listOf(hotel), runBlocking { a.pages.outline(rome) }.map { it.id })
        } finally {
            w.close()
        }
    }
}
