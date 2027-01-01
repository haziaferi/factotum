package com.hazia.factotum.data.label

import androidx.room.execSQL
import androidx.room.useWriterConnection
import com.hazia.factotum.core.label.GUIDED_SWATCHES
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.FixedSettings
import com.hazia.factotum.data.createAtVersion
import androidx.sqlite.execSQL
import com.hazia.factotum.data.isConstraintViolation
import com.hazia.factotum.data.item.HabitRepository
import com.hazia.factotum.data.item.ItemRepository
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.reminder.ReminderRepository
import com.hazia.factotum.data.sync.World
import com.hazia.factotum.data.sync.loadClock
import com.hazia.factotum.data.time.ActivityRepository
import com.hazia.factotum.data.time.TimeRepository
import com.hazia.factotum.data.tracker.TrackerRepository
import com.hazia.factotum.core.sync.Ulid
import com.hazia.factotum.data.tracker.TrackerType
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** ADR 08's cases (`decisions/cases/08-tagging.jsonl`) that need no page, the owner's 2026-10-02 answers, and ADR 07's category total. */
class LabelCasesTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: FactotumDatabase
    private lateinit var labels: LabelRepository
    private lateinit var items: ItemRepository
    private lateinit var habits: HabitRepository
    private lateinit var trackers: TrackerRepository
    private lateinit var activities: ActivityRepository
    private lateinit var time: TimeRepository
    private lateinit var reminders: ReminderRepository

    @Before fun open() {
        db = openFactotumDatabase(File(tmp.root, "labels.db")).database
        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val newId = { "id-${n++}" }
        labels = LabelRepository(db, writes, newId)
        items = ItemRepository(db, writes, newId)
        habits = HabitRepository(db, writes, newId, FixedSettings())
        trackers = TrackerRepository(db, writes, newId)
        activities = ActivityRepository(db, writes, newId, FixedSettings())
        time = TimeRepository(db, writes, newId, FixedSettings())
        reminders = ReminderRepository(db, writes, newId, FixedSettings())
    }

    @After fun close() = db.close()

    private val monday = LocalDate(2026, 10, 5)

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime(2026, 10, day, hour, minute)

    private fun labelOf(itemId: String) = runBlocking { labels.labelOf(itemId) }

    private fun trackerLabelOf(trackerId: String) = runBlocking { labels.trackerLabelOf(trackerId) }

    @Test
    fun tendrilHabitArea_aHabitCarriesOneLabel() {
        val health = runBlocking { labels.create("Health") }
        val water = runBlocking { habits.create("water", monday) }

        runBlocking { labels.label(water, health) }

        assertEquals(health, labelOf(water))
    }

    @Test
    fun chronicleOneCategoryPerRow_aSecondLabelReplacesTheFirstOnEveryKind() {
        val leisure = runBlocking { labels.create("Leisure") }
        val study = runBlocking { labels.create("Study") }
        val reading = runBlocking { activities.create("Reading") }
        val mood = runBlocking { trackers.create("Mood", TrackerType.RATING) }

        runBlocking { labels.label(reading, leisure) }
        runBlocking { labels.label(reading, study) }
        runBlocking { labels.labelTracker(mood, leisure) }

        assertEquals(study, labelOf(reading))
        assertEquals(leisure, trackerLabelOf(mood))
        // ADR 08, amended (owner, 2026-10-09): tasks, events, reminders and checklists carry one too.
        val report = runBlocking { items.createTask("report", monday) }
        val talk = runBlocking { items.createEvent("talk", monday) }
        runBlocking { labels.label(report, leisure) }
        runBlocking { labels.label(report, study) }
        runBlocking { labels.label(talk, study) }
        assertEquals(study, labelOf(report))
        assertEquals(study, labelOf(talk))
    }

    @Test
    fun aStandaloneReminderCarriesOneLabelAndASecondReplacesTheFirst_SPEC_R111() {
        val health = runBlocking { labels.create("Health") }
        val home = runBlocking { labels.create("Home") }
        val pills = runBlocking { reminders.createStandalone("take pills", monday, LocalTime(8, 0)) }

        runBlocking { labels.label(pills, health) }
        assertEquals(health, labelOf(pills))
        runBlocking { labels.label(pills, home) }
        assertEquals(home, labelOf(pills))
        assertEquals(0 to 1, runBlocking { labels.carrying(health) to labels.carrying(home) })
    }

    @Test
    fun chronicleRenameRecolourOnce_everyMemberSeesTheChange() {
        val leisure = runBlocking { labels.create("Leisure") }
        val reading = runBlocking { activities.create("Reading") }
        val mood = runBlocking { trackers.create("Mood", TrackerType.RATING) }
        runBlocking { labels.label(reading, leisure) }
        runBlocking { labels.labelTracker(mood, leisure) }

        runBlocking { labels.rename(leisure, "Free time") }
        runBlocking { labels.recolor(leisure, 0xFF112233) }

        assertEquals(listOf(Label(leisure, "Free time", 0xFF112233, 1.0)), runBlocking { labels.labels() })
        assertEquals(leisure, labelOf(reading))
        assertEquals(leisure, trackerLabelOf(mood))
    }

    @Test
    fun chronicleDeleteKeepsMembers_theyStayWithNoLabel() {
        val leisure = runBlocking { labels.create("Leisure") }
        val reading = runBlocking { activities.create("Reading") }
        val mood = runBlocking { trackers.create("Mood", TrackerType.RATING) }
        runBlocking { labels.label(reading, leisure) }
        runBlocking { labels.labelTracker(mood, leisure) }

        runBlocking { labels.delete(leisure) }

        assertEquals(emptyList(), runBlocking { labels.labels() })
        assertNull(labelOf(reading))
        assertNull(trackerLabelOf(mood))
        assertEquals(listOf(reading), runBlocking { activities.activities() }.map { it.id })
    }

    @Test
    fun chronicleCategoryOrder_labelsListInTheirOrderAndMove() {
        val a = runBlocking { labels.create("Work") }
        val b = runBlocking { labels.create("Leisure") }
        val c = runBlocking { labels.create("Health") }

        assertEquals(listOf(a, b, c), runBlocking { labels.labels() }.map { it.id })
        runBlocking { labels.setSortOrder(c, 0.5) }
        assertEquals(listOf(c, a, b), runBlocking { labels.labels() }.map { it.id })
    }

    @Test
    fun anyLabelGoesOnAnyElementAndEveryLiveLabelIsOffered() {
        // Owner, 2026-10-10: labels are global and tie elements across screens; a label has no scope.
        val leisure = runBlocking { labels.create("Leisure") }
        val sport = runBlocking { labels.create("Sport") }
        val reading = runBlocking { activities.create("Reading") }
        val water = runBlocking { habits.create("water", monday) }
        val mood = runBlocking { trackers.create("Mood", TrackerType.RATING) }
        val report = runBlocking { items.createTask("report", monday) }

        assertEquals(listOf(leisure, sport), runBlocking { labels.labels() }.map { it.id })
        for (item in listOf(reading, water, report)) runBlocking { labels.label(item, sport) }
        runBlocking { labels.labelTracker(mood, sport) }

        assertEquals(listOf(sport, sport, sport, sport), listOf(labelOf(reading), labelOf(water), labelOf(report), trackerLabelOf(mood)))
        assertEquals(4, runBlocking { labels.carrying(sport) })
    }

    @Test
    fun sharedOneVocabulary_aHabitAndAnActivityShareOneLabel() {
        val health = runBlocking { labels.create("Health") }
        val walk = runBlocking { activities.create("Walk") }
        val stretch = runBlocking { habits.create("stretch", monday) }
        runBlocking { labels.label(walk, health) }
        runBlocking { labels.label(stretch, health) }

        runBlocking { labels.rename(health, "Wellbeing") }
        assertEquals(listOf("Wellbeing"), runBlocking { labels.labels() }.map { it.name })
        assertEquals(health to health, labelOf(walk) to labelOf(stretch))
        // Owner, 2026-10-10: a label adds up to how many elements carry it, nothing else.
        assertEquals(2, runBlocking { labels.carrying(health) })
    }

    @Test
    fun chronicleActivityTotal_40MinutesOfReadingTotal40AndItsLabelCountsElementsNotTime() {
        val leisure = runBlocking { labels.create("Leisure") }
        val reading = runBlocking { activities.create("Reading") }
        val chess = runBlocking { activities.create("Chess") }
        runBlocking { labels.label(reading, leisure) }
        runBlocking { time.logManual(reading, at(5, 20), at(5, 20, 40)) }
        runBlocking { time.logManual(chess, at(5, 21), at(5, 21, 30)) }

        assertEquals(40, runBlocking { time.total(listOf(monday), at(6, 0), itemId = reading) } / 60)
        assertEquals(1, runBlocking { labels.carrying(leisure) })

        runBlocking { labels.delete(leisure) }
        assertEquals(0, runBlocking { labels.carrying(leisure) })
    }

    @Test
    fun namesAreUniqueIgnoringCase() {
        val health = runBlocking { labels.create("  Health ") }
        runBlocking { labels.create("Work") }

        assertFailsWith<IllegalArgumentException> { runBlocking { labels.create("HEALTH") } }
        assertFailsWith<IllegalArgumentException> { runBlocking { labels.rename(health, "work") } }
        assertFailsWith<IllegalArgumentException> { runBlocking { labels.create("  ") } }
        // One name in two Unicode forms: a composed "é", and an "e" with a combining accent.
        runBlocking { labels.create("Caf\u00e9") }
        assertFailsWith<IllegalArgumentException> { runBlocking { labels.create("Cafe\u0301") } }
        runBlocking { labels.rename(health, "health") }
        assertEquals(listOf("health", "Work", "Caf\u00e9"), runBlocking { labels.labels() }.map { it.name })
    }

    /** SPEC:R109, R252: eight labels wear the guided eight in their order, a ninth the first again; one freed or given to a label is counted. */
    @Test
    fun eachNewLabelTakesTheNextFreeColour_SPEC_R109() {
        val eight = GUIDED_SWATCHES.map { it.argb }
        fun new(name: String) = runBlocking { labels.create(name) }
        fun colourOf(id: String) = runBlocking { labels.labels() }.single { it.id == id }.color
        val made = (1..9).map { new("label $it") }
        assertEquals(eight + eight[0], made.map(::colourOf))

        // The third deleted and the fifth recoloured: their colours are free, in the eight's order.
        runBlocking { labels.delete(made[2]) }
        runBlocking { labels.recolor(made[4], 0xFF123456) }
        assertEquals(listOf(eight[2], eight[4], eight[1]), (10..12).map { colourOf(new("label $it")) })
        assertEquals(0xFF123456, colourOf(made[4]))
        assertEquals(0xFF654321, colourOf(runBlocking { labels.create("mine", 0xFF654321) }), "a colour given is kept")
    }

    /** A device's labels with ids that begin with the time, as ULIDs do, so the one made first has the lowest. */
    private fun World.Device.timedLabels(w: World) = LabelRepository(db, writes) { Ulid.next(w.syncthing.now) }

    @Test
    fun aNameStoredInAnotherUnicodeFormStillCountsAsTheSameName() {
        // As a label row written by another program, or an older one, could hold it.
        runBlocking {
            db.useWriterConnection {
                it.execSQL(
                    "INSERT INTO label (id, name, name_hlc, name_device, color, look_hlc, look_device, " +
                        "sort_order, order_hlc, order_device, gone_hlc, gone_device) VALUES ('old', 'Cafe\u0301', 1, 'X', 1, 1, 'X', 1.0, 1, 'X', 1, 'X')",
                )
            }
        }

        assertFailsWith<IllegalArgumentException> { runBlocking { labels.create("Caf\u00e9") } }
    }

    @Test
    fun twoLabelsOfOneNameMadeApartMergeIntoTheOneMadeFirstWithWhatCarriedThem() {
        val w = World(tmp.root, 9)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            w.syncthing.now = 1_000
            val first = runBlocking { b.timedLabels(w).create("health", color = 0xFF000002) }
            w.syncthing.now = 2_000
            val second = runBlocking { a.timedLabels(w).create("Health", color = 0xFF000001) }
            val walk = runBlocking { a.activities.create("Walk") }
            runBlocking { a.labels.label(walk, second) }
            val mood = runBlocking { b.trackers.create("Mood", TrackerType.RATING) }
            runBlocking { b.labels.labelTracker(mood, first) }
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) {
                assertEquals(listOf(Label(first, "health", 0xFF000002, 1.0)), runBlocking { d.labels.labels() })
                assertEquals(first to first, runBlocking { d.labels.trackerLabelOf(mood) to d.labels.labelOf(walk) })
            }
        } finally {
            w.close()
        }
    }

    @Test
    fun aRenameOntoAnotherDevicesNameMergesTheSameWay() {
        val w = World(tmp.root, 13)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val fitness = runBlocking { a.labels.create("Fitness") }
            w.settle(listOf(a, b))
            val health = runBlocking { a.labels.create("Health") }
            val walk = runBlocking { a.activities.create("Walk") }
            runBlocking { a.labels.label(walk, health) }

            runBlocking { b.labels.rename(fitness, "HEALTH") }
            w.settle(listOf(a, b))

            // "Fitness" was made first, so it is the one that stays, under its new name.
            for (d in listOf(a, b)) {
                assertEquals(listOf(fitness to "HEALTH"), runBlocking { d.labels.labels() }.map { it.id to it.name })
                assertEquals(fitness, runBlocking { d.labels.labelOf(walk) })
            }
        } finally {
            w.close()
        }
    }

    @Test
    fun aMergeWritesNothingOnWhatCarriedTheMergedLabelSoAChoiceMadeMeanwhileStands() {
        val w = World(tmp.root, 14)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val first = runBlocking { a.labels.create("Health") }
            val second = runBlocking { b.labels.create("health") }
            val walk = runBlocking { b.activities.create("Walk") }
            runBlocking { b.labels.label(walk, second) }
            val written = runBlocking { b.db.itemDao().items(listOf(walk)) }.single().let { it.labelId to it.labelHlc }
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) {
                assertEquals(written, runBlocking { d.db.itemDao().items(listOf(walk)) }.single().let { it.labelId to it.labelHlc })
                assertEquals(first, runBlocking { d.labels.labelOf(walk) })
            }
        } finally {
            w.close()
        }
    }

    @Test
    fun somethingLabelledOnAPeerThatHadNotSeenTheMergeReadsAsTheSurvivor() {
        val w = World(tmp.root, 10)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val c = w.Device("C")
            val first = runBlocking { a.labels.create("Health") }
            val second = runBlocking { b.labels.create("Health") }
            w.settle(listOf(b, c))
            val walk = runBlocking { c.activities.create("Walk") }
            runBlocking { c.labels.label(walk, second) }

            w.settle(listOf(a, b))
            w.settle(listOf(a, b, c))

            for (d in listOf(a, b, c)) {
                assertEquals(listOf(first), runBlocking { d.labels.labels() }.map { it.id })
                assertEquals(first, runBlocking { d.labels.labelOf(walk) })
                assertEquals(listOf(walk), runBlocking { d.activities.activities() }.filter { it.labelId == first }.map { it.id })
            }
        } finally {
            w.close()
        }
    }

    @Test
    fun deletingASurvivorClearsWhatCarriedTheLabelsMergedIntoItAndADeadLabelIsNotEdited() {
        val w = World(tmp.root, 15)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val first = runBlocking { a.labels.create("Health") }
            val second = runBlocking { b.labels.create("Health") }
            val walk = runBlocking { b.activities.create("Walk") }
            runBlocking { b.labels.label(walk, second) }
            runBlocking { b.time.logManual(walk, at(5, 7), at(5, 7, 30)) }
            w.settle(listOf(a, b))
            assertEquals(1, runBlocking { a.labels.carrying(first) })

            runBlocking { a.labels.delete(first) }
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) {
                assertNull(runBlocking { d.labels.labelOf(walk) })
                assertEquals(null, runBlocking { d.db.itemDao().items(listOf(walk)) }.single().labelId)
            }
            assertFailsWith<IllegalArgumentException> { runBlocking { a.labels.rename(first, "Wellness") } }
            assertFailsWith<IllegalArgumentException> { runBlocking { a.labels.recolor(second, 1) } }
            assertFailsWith<IllegalArgumentException> { runBlocking { a.labels.label(walk, second) } }
        } finally {
            w.close()
        }
    }

    @Test
    fun aMergeChainReadsToItsEndAndAChainEndingInADeletedLabelReadsAsNone() {
        fun label(id: String, deleted: Boolean = false, into: String? = null) =
            LabelEntity(id, id, 0, "", 0, 0, "", 0.0, 0, "", if (deleted || into != null) 1 else null, into, 0, "")
        val read = resolver(listOf(label("x"), label("y", into = "x"), label("z", into = "y"), label("q", deleted = true), label("r", into = "q")))

        assertEquals(listOf("x", "x", "x", null, null, null), listOf("x", "y", "z", "q", "r", "unknown").map(read))
        assertNull(read(null))
    }

    @Test
    fun aRenameAndARecolourMadeApartBothSurvive() {
        val w = World(tmp.root, 11)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val leisure = runBlocking { a.labels.create("Leisure") }
            w.settle(listOf(a, b))

            runBlocking { a.labels.rename(leisure, "Free time") }
            runBlocking { b.labels.recolor(leisure, 0xFF112233) }
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) assertEquals("Free time" to 0xFF112233, runBlocking { d.labels.labels() }.single().let { it.name to it.color })
        } finally {
            w.close()
        }
    }

    @Test
    fun aLabelDeletedOnOneDeviceDoesNotReviveATrackerDeletedOnAnother() {
        val w = World(tmp.root, 12)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val body = runBlocking { a.labels.create("Body") }
            val mood = runBlocking { a.trackers.create("Mood", TrackerType.RATING) }
            runBlocking { a.labels.labelTracker(mood, body) }
            w.settle(listOf(a, b))

            runBlocking { a.labels.delete(body) }
            runBlocking { b.trackers.delete(mood) }
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) {
                val t = runBlocking { d.db.trackerDao().trackers(listOf(mood)) }.single()
                assertTrue(t.deletedAt != null)
                assertNull(t.labelId)
            }
        } finally {
            w.close()
        }
    }

    @Test
    fun aRestoredLabelIsBackOnWhatItsDeletionTookItOffAndOneDeletedForeverReadsAsNone() {
        val leisure = runBlocking { labels.create("Leisure") }
        val study = runBlocking { labels.create("Study") }
        val reading = runBlocking { activities.create("Reading") }
        val mood = runBlocking { trackers.create("Mood", TrackerType.RATING) }
        val report = runBlocking { items.createTask("report", monday) }
        runBlocking { labels.label(reading, leisure) }
        runBlocking { labels.labelTracker(mood, leisure) }
        runBlocking { labels.label(report, leisure) }

        runBlocking { labels.delete(leisure) }
        assertEquals(listOf(null, null, null), listOf(labelOf(reading), trackerLabelOf(mood), labelOf(report)))
        assertEquals(listOf(leisure), runBlocking { labels.trashed() }.map { it.id })
        // Labelled otherwise since, the report keeps its new label.
        runBlocking { labels.label(report, study) }

        runBlocking { labels.restore(leisure) }
        assertEquals(listOf(leisure, leisure, study), listOf(labelOf(reading), trackerLabelOf(mood), labelOf(report)))
        assertEquals(emptyList(), runBlocking { labels.trashed() })

        // A name taken meanwhile is refused: names are unique.
        runBlocking { labels.delete(leisure) }
        val again = runBlocking { labels.create("leisure") }
        assertFailsWith<IllegalArgumentException> { runBlocking { labels.restore(leisure) } }
        runBlocking { labels.label(reading, again) }

        assertFailsWith<IllegalArgumentException> { runBlocking { labels.purge(again) } }
        runBlocking { labels.purge(leisure) }
        assertEquals(emptyList(), runBlocking { labels.trashed() })
        assertEquals(emptyList(), runBlocking { db.labelDao().labels(listOf(leisure)) })
        assertEquals(listOf(again, null), listOf(labelOf(reading), trackerLabelOf(mood)))
        assertEquals(1, runBlocking { db.syncDao().purges() }.count { it.id == leisure })
    }

    /** SPEC:R116: deleted on two devices apart, a label goes back only to what the deletion made last took it off. */
    @Test
    fun aLabelDeletedOnTwoDevicesApartGoesBackToWhatTheLaterDeletionTookItOff_SPEC_R116() {
        for (later in listOf("A", "B")) {
            val w = World(tmp.root.resolve(later).also { it.mkdirs() }, 14)
            try {
                val a = w.Device("A")
                val b = w.Device("B")
                val leisure = runBlocking { a.labels.create("Leisure") }
                val both = runBlocking { a.activities.create("Reading") }
                runBlocking { a.labels.label(both, leisure) }
                w.settle(listOf(a, b))

                // Each labels one the other has not seen, then deletes the label.
                val (first, last) = if (later == "A") b to a else a to b
                val early = runBlocking { first.activities.create("Chess").also { first.labels.label(it, leisure) } }
                runBlocking { first.labels.delete(leisure) }
                w.syncthing.now += 60_000
                val late = runBlocking { last.activities.create("Films").also { last.labels.label(it, leisure) } }
                runBlocking { last.labels.delete(leisure) }
                w.settle(listOf(a, b))

                runBlocking { a.labels.restore(leisure) }
                w.settle(listOf(a, b))
                for (d in listOf(a, b)) {
                    val on = listOf(both, early, late).map { runBlocking { d.labels.labelOf(it) } }
                    assertEquals(listOf(leisure, null, leisure), on, "$later last, on ${d.name}")
                }
            } finally {
                w.close()
            }
        }
    }

    @Test
    fun aVersion9DatabaseKeepsItsItemsAndTrackersWhenLabelsArrive() {
        val file = File(tmp.root, "v9.db")
        createAtVersion(file, 9) { c ->
            // What a version 9 database also holds once opened: its span rule names `item`, which a
            // migration that rebuilt `item` would trip over (SQLite checks triggers on a rename).
            c.execSQL(
                "CREATE TRIGGER time_span_rules_insert BEFORE INSERT ON time_span WHEN NOT (COALESCE((SELECT kind FROM item WHERE id = NEW.item_id) " +
                    "IN ('TASK', 'HABIT', 'ACTIVITY'), 1)) BEGIN SELECT RAISE(ABORT, 'time_span: a row breaks its rules'); END",
            )
            c.execSQL(
                "INSERT INTO item (id, kind, title, details_hlc, details_device, schedule_hlc, schedule_device, importance, status_hlc, status_device, archived) " +
                    "VALUES ('walk', 'ACTIVITY', 'Walk', 1, 'A', 1, 'A', 0, 1, 'A', 0)",
            )
            c.execSQL(
                "INSERT INTO tracker (id, name, type, polarity, archived, sort_order, hlc, device) VALUES ('mood', 'Mood', 'RATING', 'NEUTRAL', 0, 0, 1, 'A')",
            )
            c.execSQL(
                "INSERT INTO time_span (id, item_id, started_at, ended_at, start_hlc, start_device, end_hlc, end_device, gone_hlc, gone_device, " +
                    "kept_hlc, kept_device, note_hlc, note_device) VALUES ('s', 'walk', '2026-10-05T07:00', '2026-10-05T07:30', 1, 'A', 1, 'A', 1, 'A', 1, 'A', 1, 'A')",
            )
        }

        val upgraded = openFactotumDatabase(file).database
        try {
            val walk = runBlocking { upgraded.itemDao().items(listOf("walk")) }.single()
            val mood = runBlocking { upgraded.trackerDao().trackers(listOf("mood")) }.single()
            assertEquals(Triple(null, 0L, ""), Triple(walk.labelId, walk.labelHlc, walk.labelDevice))
            assertEquals(Triple(null, 0L, ""), Triple(mood.labelId, mood.labelHlc, mood.labelDevice))
            assertEquals(listOf("s"), runBlocking { upgraded.timeDao().allSpans() }.map { it.id })
        } finally {
            upgraded.close()
        }
    }

    @Test
    fun aVersion23DatabaseLosesTheArchivedFlagsAndItsChecklistsTakeALabel() {
        val file = File(tmp.root, "v23.db")
        createAtVersion(file, 23) { c ->
            c.execSQL(
                "INSERT INTO item (id, kind, title, details_hlc, details_device, schedule_hlc, schedule_device, importance, status_hlc, status_device, archived) " +
                    "VALUES ('walk', 'ACTIVITY', 'Walk', 1, 'A', 1, 'A', 0, 1, 'A', 1)",
            )
            c.execSQL("INSERT INTO tracker (id, name, type, polarity, archived, sort_order, hlc, device) VALUES ('mood', 'Mood', 'RATING', 'NEUTRAL', 1, 0, 1, 'A')")
            c.execSQL(
                "INSERT INTO checklist (id, name, name_hlc, name_device, sort_key, order_hlc, order_device, run_hlc, run_device, deleted_at, gone_hlc, gone_device) " +
                    "VALUES ('morning', 'Morning', 1, 'A', 'a', 1, 'A', 1, 'A', NULL, 1, 'A')",
            )
            // A label with a scope, which version 25 drops (owner, 2026-10-10).
            c.execSQL(
                "INSERT INTO label (id, name, name_hlc, name_device, color, look_hlc, look_device, applies_to, scope_hlc, scope_device, " +
                    "sort_order, order_hlc, order_device, gone_hlc, gone_device) VALUES ('body', 'Body', 1, 'A', 1, 1, 'A', 'TRACKER', 1, 'A', 1.0, 1, 'A', 1, 'A')",
            )
        }

        val upgraded = openFactotumDatabase(file).database
        try {
            // Archive is dropped (owner, 2026-10-09): what was archived is simply live.
            assertEquals(listOf("walk"), runBlocking { upgraded.itemDao().items(listOf("walk")) }.map { it.id })
            assertEquals(listOf("mood"), runBlocking { upgraded.trackerDao().trackers(listOf("mood")) }.map { it.id })
            val writes = LocalWrites(upgraded, runBlocking { upgraded.syncDao().loadClock("A") { 1_000 } })
            val here = LabelRepository(upgraded, writes) { "new-label" }
            val leisure = runBlocking { here.create("Leisure") }
            runBlocking { here.labelChecklist("morning", leisure) }
            assertEquals(leisure, runBlocking { here.checklistLabelOf("morning") })
            // The tracker-only label of version 23 now goes on anything.
            runBlocking { here.labelChecklist("morning", "body") }
            assertEquals(listOf("body", leisure), runBlocking { here.labels() }.map { it.id })
        } finally {
            upgraded.close()
        }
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
}
