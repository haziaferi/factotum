package com.hazia.factotum.data.time

import androidx.room.execSQL
import androidx.room.useWriterConnection
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.core.time.GoalPeriod
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.FixedSettings
import com.hazia.factotum.data.chart.ChartType
import com.hazia.factotum.data.chart.SourceKind
import com.hazia.factotum.data.isConstraintViolation
import com.hazia.factotum.data.item.COMPLETION
import com.hazia.factotum.data.item.HabitRepository
import com.hazia.factotum.data.item.ItemRepository
import com.hazia.factotum.data.item.Outcome
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.item.WHOLE
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.sync.World
import com.hazia.factotum.data.sync.loadClock
import com.hazia.factotum.data.tracker.TrackerRepository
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
import kotlin.test.fail
import kotlin.time.Duration.Companion.hours

/** ADR 07's cases (`decisions/cases/07-timelog.jsonl`) and the owner's 2026-10-02 answers, on the real database. */
class TimeCasesTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: FactotumDatabase
    private lateinit var items: ItemRepository
    private lateinit var habits: HabitRepository
    private lateinit var trackers: TrackerRepository
    private lateinit var time: TimeRepository
    private lateinit var activities: ActivityRepository
    private var now = at(5, 12)

    @Before fun open() {
        db = openFactotumDatabase(File(tmp.root, "time.db")).database
        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val newId = { "id-${n++}" }
        items = ItemRepository(db, writes, newId, now = { now })
        habits = HabitRepository(db, writes, newId, FixedSettings())
        trackers = TrackerRepository(db, writes, newId, now = { now })
        time = TimeRepository(db, writes, newId, FixedSettings())
        activities = ActivityRepository(db, writes, newId, FixedSettings(), now = { now })
    }

    @After fun close() = db.close()

    private val monday = LocalDate(2026, 10, 5)

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime(2026, 10, day, hour, minute)

    private fun minutes(days: List<LocalDate> = listOf(monday), itemId: String? = null) = runBlocking { time.total(days, now, itemId) } / 60

    private val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))

    private fun task(title: String = "write report") = runBlocking { items.createTask(title, monday) }

    @Test
    fun tendrilTimeOnTask_25MinutesOnATaskTotal25() {
        val report = task()
        runBlocking { time.logManual(report, at(5, 9), at(5, 9, 25)) }

        assertEquals(25, minutes(itemId = report))
    }

    @Test
    fun tendrilTimeOnHabit_10MinutesOnAHabitTotal10() {
        val stretch = runBlocking { habits.create("stretch", monday) }
        runBlocking { time.logManual(stretch, at(5, 7), at(5, 7, 10)) }

        assertEquals(10, minutes(itemId = stretch))
    }

    @Test
    fun tendrilExactlyOneOwner_aSpanHasOneOwnerOfAKindThatIsTimed() {
        val event = runBlocking { items.createEvent("dentist", monday) }
        assertFailsWith<IllegalArgumentException> { runBlocking { time.start(event, at(5, 9)) } }

        refused("INSERT INTO time_span (id, item_id, started_at, start_hlc, start_device, end_hlc, end_device, gone_hlc, gone_device, kept_hlc, kept_device, note_hlc, note_device) VALUES ('x', NULL, '2026-10-05T09:00', 1, 'A', 1, 'A', 1, 'A', 1, 'A', 1, 'A')")
        refused("INSERT INTO time_span (id, item_id, started_at, start_hlc, start_device, end_hlc, end_device, gone_hlc, gone_device, kept_hlc, kept_device, note_hlc, note_device) VALUES ('x', '$event', '2026-10-05T09:00', 1, 'A', 1, 'A', 1, 'A', 1, 'A', 1, 'A')")
        val report = task()
        val span = runBlocking { time.logManual(report, at(5, 9), at(5, 10)) }
        assertFailsWith<IllegalArgumentException> { runBlocking { time.edit(span, at(5, 9), at(5, 8), null) } }
        refused("UPDATE time_span SET item_id = '${task("other")}' WHERE id = '$span'")
    }

    @Test
    fun tendrilTaskDeleteCascades_deletingATaskForGoodTakesItsTime() {
        val report = task()
        runBlocking { time.logManual(report, at(5, 9), at(5, 10)) }

        runBlocking { items.delete(report) }
        runBlocking { items.purge(report) }

        assertEquals(emptyList(), runBlocking { db.timeDao().allSpans() })
    }

    @Test
    fun chronicleActivityTotals_40MinutesOfReadingTotal40() {
        // The category half of this case needs ADR 08's label, which comes with slice 08.
        val reading = runBlocking { activities.create("Reading", icon = "book", color = 0xFF336699) }
        runBlocking { time.logManual(reading, at(5, 20), at(5, 20, 40)) }

        assertEquals(40, minutes(itemId = reading))
        assertEquals(listOf(Activity(reading, "Reading", "book", 0xFF336699, null)), runBlocking { activities.activities() })
    }

    @Test
    fun chronicleCommentAndPlannedRun_aSpanKeepsBoth() {
        val reading = runBlocking { activities.create("Reading") }
        val run = "1;1500;4;1,1,1,1"
        val span = runBlocking { time.start(reading, at(5, 20), plannedRun = run) }
        runBlocking { time.stop(span, at(5, 21)) }
        runBlocking { time.edit(span, at(5, 20), at(5, 21), "  chapter 3  ") }

        assertEquals(TrackedSpan(span, reading, at(5, 20), at(5, 21), "chapter 3", run), runBlocking { time.spansOn(monday) }.single())
    }

    @Test
    fun chronicleActivityDelete_anActivityGoesToTheTrashWithItsTimeAndIsDeletedForeverOnlyFromThere() {
        val reading = runBlocking { activities.create("Reading") }
        val span = runBlocking { time.logManual(reading, at(5, 20), at(5, 20, 40)) }
        val goal = runBlocking { activities.addGoal(reading, GoalPeriod.WEEK, 180) }
        val untimed = runBlocking { activities.create("Chess") }

        // Delete forever is the Trash's, and an activity's is ActivityRepository's, which takes its goals too.
        assertFailsWith<IllegalArgumentException> { runBlocking { activities.purge(reading) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { items.purge(reading) } }

        runBlocking { activities.delete(reading) }
        // In the Trash too, ItemRepository leaves an activity's Delete forever to ActivityRepository.
        assertFailsWith<IllegalArgumentException> { runBlocking { items.purge(reading) } }
        assertTrue(runBlocking { db.timeDao().spans(listOf(span)) }.single().deletedAt != null)
        assertTrue(runBlocking { db.trackerDao().goals(listOf(goal)) }.single().deletedAt != null)
        assertEquals(listOf(untimed), runBlocking { activities.activities() }.map { it.id })
        assertEquals(listOf(reading), runBlocking { activities.trashed() }.map { it.id })

        // Restore brings back the time and goals its deletion took.
        runBlocking { activities.restore(reading) }
        assertEquals(40, minutes(itemId = reading))
        assertEquals(null, runBlocking { db.trackerDao().goals(listOf(goal)) }.single().deletedAt)

        // Owner, 2026-10-09 (reversing 2026-10-02): Delete forever takes its time and goals.
        runBlocking { activities.delete(reading) }
        runBlocking { activities.purge(reading) }
        assertEquals(emptyList(), runBlocking { db.itemDao().items(listOf(reading)) })
        assertEquals(emptyList(), runBlocking { db.timeDao().spans(listOf(span)) })
        assertEquals(emptyList(), runBlocking { db.trackerDao().goals(listOf(goal)) })
        assertEquals(emptyList(), runBlocking { activities.trashed() })
    }

    /**
     * SPEC:R104: a restore reads an activity's spans in chunks, so a long history comes back: past
     * the bound variables SQLite takes in one query (32,766 bundled here, 999 on older Android).
     */
    @Test
    fun anActivityWithAVeryLongHistoryComesBackFromTheTrash() {
        val reading = runBlocking { activities.create("Reading") }
        val span = runBlocking { time.logManual(reading, at(5, 20), at(5, 20, 1)) }
        runBlocking { activities.delete(reading) }
        val gone = runBlocking { db.timeDao().spans(listOf(span)) }.single()
        val older = 33_000
        val columns = "id, item_id, started_at, ended_at, start_hlc, start_device, end_hlc, end_device, deleted_at, gone_hlc, gone_device, kept_hlc, kept_device, note_hlc, note_device"
        runBlocking {
            db.useWriterConnection {
                it.execSQL(
                    "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < $older) INSERT INTO time_span ($columns) " +
                        "SELECT 'old-' || i, '$reading', '2020-01-01T00:00', '2020-01-01T00:01', 1, 'A', 1, 'A', ${gone.deletedAt}, ${gone.goneHlc}, '${gone.goneDevice}', 1, 'A', 1, 'A' FROM n",
                )
            }
        }

        runBlocking { activities.restore(reading) }

        assertEquals(older + 1, runBlocking { db.timeDao().allSpans() }.count { it.deletedAt == null })
    }

    @Test
    fun deletingAnActivityStopsItsRunningTimerAndARestoreBringsItBackEnded() {
        val reading = runBlocking { activities.create("Reading") }
        val span = runBlocking { time.start(reading, at(5, 9)) }
        now = at(5, 10)

        runBlocking { activities.delete(reading) }
        assertEquals(emptyList(), runBlocking { time.running() })
        now = at(5, 15)
        runBlocking { activities.restore(reading) }

        assertEquals(emptyList(), runBlocking { time.running() })
        assertEquals(at(5, 10), runBlocking { time.spansOn(monday, reading) }.single { it.id == span }.end)
        assertEquals(60, minutes(itemId = reading))
    }

    @Test
    fun chronicleActivityGoal_aWeekly3HourGoalReads40Of180() {
        val reading = runBlocking { activities.create("Reading") }
        runBlocking { time.logManual(reading, at(5, 20), at(5, 20, 25)) }
        runBlocking { time.logManual(reading, at(7, 21), at(7, 21, 15)) }
        runBlocking { time.logManual(reading, at(4, 21), at(4, 22)) }
        val goal = runBlocking { activities.addGoal(reading, GoalPeriod.WEEK, 180) }
        now = at(8, 12)

        assertEquals(TimeGoalProgress(40, 180), runBlocking { activities.progress(goal, LocalDate(2026, 10, 8), now) })
    }

    @Test
    fun sharedOneTimeHome_theDaysTotalOverEveryOwnerIsOneRead() {
        runBlocking { time.logManual(task(), at(5, 9), at(5, 9, 25)) }
        runBlocking { time.logManual(habits.create("stretch", monday), at(5, 7), at(5, 7, 10)) }
        runBlocking { time.logManual(activities.create("Reading"), at(5, 20), at(5, 20, 40)) }

        assertEquals(75, minutes())
    }

    @Test
    fun twoTimersRunAtOnceAndTheirOverlapCountsOnce() {
        val report = task()
        val reading = runBlocking { activities.create("Reading") }
        runBlocking { time.start(report, at(5, 9)) }
        runBlocking { time.start(reading, at(5, 9, 30)) }
        now = at(5, 10)

        assertEquals(2, runBlocking { time.running() }.size)
        assertEquals(60, minutes())
        assertEquals(30, minutes(itemId = reading))
    }

    @Test
    fun aTimerPastTwelveHoursIsAskedAboutUntilKept() {
        val reading = runBlocking { activities.create("Reading") }
        val span = runBlocking { time.start(reading, at(5, 8)) }

        assertEquals(emptyList(), runBlocking { time.runningLong(at(5, 20)) })
        assertEquals(listOf(span), runBlocking { time.runningLong(at(5, 21)) }.map { it.id })

        runBlocking { time.keep(span, at(5, 21)) }
        assertEquals(emptyList(), runBlocking { time.runningLong(at(6, 9)) })
        assertEquals(listOf(span), runBlocking { time.runningLong(at(6, 9, 1)) }.map { it.id })

        runBlocking { time.stop(span, at(5, 20)) }
        assertEquals(emptyList(), runBlocking { time.runningLong(at(7, 0)) })
    }

    @Test
    fun finishingOrDeletingATaskOrHabitStopsItsTimerAndALogDoesNot() {
        val done = task("done")
        val resolved = task("resolved")
        val deleted = task("deleted")
        val stretch = runBlocking { habits.create("stretch", monday) }
        val spans = listOf(done, resolved, deleted, stretch).associateWith { runBlocking { time.start(it, at(5, 9)) } }
        now = at(5, 10)

        runBlocking { items.setStatus(done, TaskStatus.DONE) }
        runBlocking { items.resolve(resolved, LocalDateTime(monday, kotlinx.datetime.LocalTime(0, 0)), Outcome.SKIPPED) }
        runBlocking { items.delete(deleted) }
        runBlocking { habits.log(stretch, at(5, 10)) }

        val ends = runBlocking { db.timeDao().spans(spans.values.toList()) }.associate { it.itemId to it.endedAt }
        assertEquals(mapOf(done to "2026-10-05T10:00", resolved to "2026-10-05T10:00", deleted to "2026-10-05T10:00", stretch to null), ends)

        now = at(5, 11)
        runBlocking { trackers.delete(requireNotNull(db.itemDao().items(listOf(stretch)).single().trackerId)) }
        assertEquals("2026-10-05T11:00", runBlocking { db.timeDao().spans(listOf(spans.getValue(stretch))) }.single().endedAt)
    }

    @Test
    fun aDeletedOwnerOrADeletedTrackersHabitDropsOutOfTotals() {
        val report = task()
        val stretch = runBlocking { habits.create("stretch", monday) }
        runBlocking { time.logManual(report, at(5, 9), at(5, 10)) }
        runBlocking { time.logManual(stretch, at(5, 7), at(5, 7, 30)) }

        runBlocking { items.delete(report) }
        runBlocking { trackers.delete(requireNotNull(db.itemDao().items(listOf(stretch)).single().trackerId)) }

        assertEquals(0, minutes())
    }

    @Test
    fun aDeletedSpanOrOneOnADeletedOwnerIsNotEditedAndDeletingTwiceChangesNothing() {
        val report = task()
        val gone = runBlocking { time.logManual(report, at(5, 9), at(5, 10)) }
        runBlocking { time.delete(gone) }
        val stamp = runBlocking { db.timeDao().spans(listOf(gone)) }.single().goneHlc
        runBlocking { time.delete(gone) }

        assertEquals(stamp, runBlocking { db.timeDao().spans(listOf(gone)) }.single().goneHlc)
        assertFailsWith<IllegalArgumentException> { runBlocking { time.edit(gone, at(5, 9), at(5, 11), null) } }

        val other = task("other")
        val kept = runBlocking { time.logManual(other, at(5, 9), at(5, 10)) }
        runBlocking { items.delete(other) }
        assertFailsWith<IllegalArgumentException> { runBlocking { time.edit(kept, at(5, 9), at(5, 11), null) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { time.logManual(report, at(5, 10), at(5, 10)) } }
    }

    @Test
    fun aCommentWrittenOnOneDeviceDoesNotReopenATimerStoppedOnAnother() {
        val w = World(tmp.root, 4)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val reading = runBlocking { a.activities.create("Reading") }
            val span = runBlocking { a.time.start(reading, at(5, 20)) }
            w.settle(listOf(a, b))

            runBlocking { a.time.stop(span, at(5, 21)) }
            runBlocking { b.db.timeDao().spans(listOf(span)) }.single().let { assertNull(it.endedAt) }
            runBlocking { b.time.edit(span, at(5, 20), null, "chapter 3") }
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) {
                val s = runBlocking { d.db.timeDao().spans(listOf(span)) }.single()
                assertEquals("2026-10-05T21:00" to "chapter 3", s.endedAt to s.comment)
            }
        } finally {
            w.close()
        }
    }

    @Test
    fun anEditBegunWhileATimerRanLeavesTheStopMadeSince_SPEC_R99() {
        val reading = runBlocking { activities.create("Reading") }
        val span = runBlocking { time.start(reading, at(5, 20)) }
        runBlocking { time.stop(span, at(5, 21)) }

        runBlocking { time.edit(span, at(5, 19, 30), null, "chapter 3") }
        assertEquals(TrackedSpan(span, reading, at(5, 19, 30), at(5, 21), "chapter 3", null), runBlocking { time.spansOn(monday) }.single())
        assertFailsWith<IllegalArgumentException>("a start after the end it has") { runBlocking { time.edit(span, at(5, 22), null, null) } }

        // Setting it running again is asked for by name.
        runBlocking { time.reopen(span) }
        assertEquals(listOf(span), runBlocking { time.running() }.map { it.id })
        val stamp = runBlocking { db.timeDao().spans(listOf(span)) }.single().endHlc
        runBlocking { time.reopen(span) }
        assertEquals(stamp, runBlocking { db.timeDao().spans(listOf(span)) }.single().endHlc, "one already running is left as it is")
    }

    /** An edit is of the parts it is given: what another device wrote to the others, held here or still to come, stands. */
    @Test
    fun anEditLeavesThePartsItIsNotGiven_SPEC_R99() {
        val w = World(tmp.root, 41)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val reading = runBlocking { a.activities.create("Reading") }
            val span = runBlocking { a.time.logManual(reading, at(5, 20), at(5, 21)) }
            w.settle(listOf(a, b))
            fun says(start: String, end: String, comment: String?) {
                w.settle(listOf(a, b))
                for (d in listOf(a, b)) {
                    val s = runBlocking { d.db.timeDao().spans(listOf(span)) }.single()
                    assertEquals(listOf("2026-10-05T$start", "2026-10-05T$end", comment), listOf(s.startedAt, s.endedAt, s.comment), d.name)
                }
            }

            runBlocking { a.time.edit(span, comment = "chapter 3") }
            says("20:00", "21:00", "chapter 3")
            runBlocking { b.time.edit(span, start = at(5, 19, 30)) }
            says("19:30", "21:00", "chapter 3")
            runBlocking { a.time.edit(span, comment = "chapters 3 and 4") }
            says("19:30", "21:00", "chapters 3 and 4")
            runBlocking { b.time.edit(span, end = at(5, 22)) }
            says("19:30", "22:00", "chapters 3 and 4")
            assertFailsWith<IllegalArgumentException>("an end before the start it has") { runBlocking { b.time.edit(span, end = at(5, 19)) } }
            runBlocking { a.time.edit(span, comment = " ") }
            says("19:30", "22:00", null)
        } finally {
            w.close()
        }
    }

    @Test
    fun aSpanOfAFinishedTaskOrADeletedOneIsNotSetRunningAgain_SPEC_R99() {
        val report = task()
        val span = runBlocking { time.logManual(report, at(5, 9), at(5, 10)) }
        runBlocking { items.setStatus(report, TaskStatus.DONE) }
        assertFailsWith<IllegalArgumentException> { runBlocking { time.reopen(span) } }
        runBlocking { items.setStatus(report, TaskStatus.PENDING) }
        runBlocking { time.delete(span) }
        assertFailsWith<IllegalArgumentException> { runBlocking { time.reopen(span) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { time.reopen("nowhere") } }
    }

    @Test
    fun aStaleKeepOrStartEditDoesNotReopenOrReviveASpan() {
        val w = World(tmp.root, 6)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val reading = runBlocking { a.activities.create("Reading") }
            val stopped = runBlocking { a.time.start(reading, at(5, 8)) }
            val deleted = runBlocking { a.time.start(reading, at(5, 9)) }
            w.settle(listOf(a, b))

            runBlocking { a.time.stop(stopped, at(5, 12)) }
            runBlocking { a.time.delete(deleted) }
            runBlocking { b.time.keep(stopped, at(5, 21)) }
            runBlocking { b.time.edit(deleted, at(5, 9, 30), null, null) }
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) {
                val (s, gone) = runBlocking { d.db.timeDao().spans(listOf(stopped, deleted)) }.sortedBy { it.id != stopped }
                assertEquals("2026-10-05T12:00", s.endedAt)
                assertTrue(gone.deletedAt != null)
                assertEquals(emptyList(), runBlocking { d.time.running() })
            }
        } finally {
            w.close()
        }
    }

    // SPEC:R99
    @Test
    fun eachOfASpansFiveGroupsWrittenOnADifferentDeviceSurvives() {
        val w = World(tmp.root, 8)
        try {
            val devices = listOf("A", "B", "C", "D", "E").map { w.Device(it) }
            val (a, b, c, d, e) = devices
            val reading = runBlocking { a.activities.create("Reading") }
            val span = runBlocking { a.time.start(reading, at(5, 20)) }
            w.settle(devices)

            runBlocking {
                a.time.edit(span, at(5, 19, 30), null, null)
                b.time.stop(span, at(5, 22))
                c.time.delete(span)
                d.time.keep(span, at(5, 21))
                e.time.edit(span, at(5, 20), null, "chapter 3")
            }
            w.settle(devices)

            for (device in devices) {
                val s = runBlocking { device.db.timeDao().spans(listOf(span)) }.single()
                assertEquals(listOf("2026-10-05T19:30", "2026-10-05T22:00", "2026-10-05T21:00", "chapter 3"), listOf(s.startedAt, s.endedAt, s.keptAt, s.comment), device.name)
                assertTrue(s.deletedAt != null, device.name)
                // The limit rides in the start group, and A's edit of the start kept it (SPEC:R107).
                assertEquals(12 * 3600L, s.runLimit, device.name)
            }
        } finally {
            w.close()
        }
    }

    // SPEC:R100
    @Test
    fun aMergedSpanEndingBeforeItStartsCountsAsNothing() {
        val w = World(tmp.root, 9)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val reading = runBlocking { a.activities.create("Reading") }
            runBlocking { a.time.logManual(reading, at(5, 9), at(5, 9, 10)) }
            val span = runBlocking { a.time.start(reading, at(5, 20)) }
            w.settle(listOf(a, b))

            // Each check passes where it is written; merged, the span ends half an hour before it starts.
            runBlocking { a.time.edit(span, at(5, 21), null, null) }
            runBlocking { b.time.stop(span, at(5, 20, 30)) }
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) {
                val s = runBlocking { d.db.timeDao().spans(listOf(span)) }.single()
                assertEquals("2026-10-05T21:00" to "2026-10-05T20:30", s.startedAt to s.endedAt, d.name)
                assertEquals(10 * 60L, runBlocking { d.time.total(listOf(monday), at(6, 12)) }, d.name)
            }
            // Its comment, which is no time, can still be written.
            runBlocking { a.time.edit(span, comment = "chapter 3") }
            assertEquals("chapter 3", runBlocking { a.db.timeDao().spans(listOf(span)) }.single().comment)
        } finally {
            w.close()
        }
    }

    // SPEC:R103
    @Test
    fun aGoalIsReachedInEachWindowThroughTheRepository() {
        val reading = runBlocking { activities.create("Reading") }
        fun log(date: LocalDate, minutes: Int) = runBlocking { time.logManual(reading, LocalDateTime(date, kotlinx.datetime.LocalTime(10, 0)), LocalDateTime(date, kotlinx.datetime.LocalTime(10, minutes))) }
        val today = LocalDate(2026, 10, 8)
        log(LocalDate(2025, 9, 3), 9) // a day before the milestone's 400
        log(LocalDate(2025, 9, 4), 7) // the milestone's first day
        log(LocalDate(2026, 9, 30), 50) // before the month
        log(LocalDate(2026, 10, 1), 20) // the month's first day
        log(LocalDate(2026, 10, 4), 10) // the Sunday before the week
        log(monday, 15)
        log(LocalDate(2026, 10, 7), 5)
        log(today, 30)
        now = at(8, 12)

        val goals = listOf(
            runBlocking { activities.addGoal(reading, GoalPeriod.DAY, 30) } to 30L,
            runBlocking { activities.addGoal(reading, GoalPeriod.WEEK, 50) } to 50L,
            runBlocking { activities.addGoal(reading, GoalPeriod.MONTH, 80) } to 80L,
            runBlocking { activities.addGoal(reading, GoalPeriod.DAY, 137, milestone = true) } to 137L,
        )

        for ((goal, minutes) in goals) {
            val progress = runBlocking { activities.progress(goal, today, now) }
            assertEquals(TimeGoalProgress(minutes, minutes), progress, goal)
            assertTrue(progress.minutes >= progress.targetMinutes, goal)
        }
    }

    @Test
    fun aTaskFinishedOnAnotherDeviceStopsTheTimerHereWhenItArrives() {
        val w = World(tmp.root, 7)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val report = runBlocking { a.items.createTask("report", monday) }
            w.settle(listOf(a, b))
            val span = runBlocking { b.time.start(report, at(5, 9)) }

            runBlocking { a.items.setStatus(report, TaskStatus.DONE) }
            // Each device ends it when it learns of the other's write: B when "done" arrives, A when the timer does.
            a.now = at(5, 11)
            b.now = at(5, 11)
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) assertEquals("2026-10-05T11:00", runBlocking { d.db.timeDao().spans(listOf(span)) }.single().endedAt)
        } finally {
            w.close()
        }
    }

    /** SPEC:R105: whatever finished or deleted the timer's owner on another device ends the timer here as it arrives. */
    @Test
    fun eachFinishOrDeletionOnAnotherDeviceStopsTheTimerHereWhenItArrives_SPEC_R105() {
        class Case(val make: suspend World.Device.() -> String, val end: suspend World.Device.(String) -> Unit, val owner: suspend World.Device.(String) -> String = { it })
        val cases = mapOf(
            "a task skipped" to Case({ items.createTask("report", monday) }, { items.setStatus(it, TaskStatus.SKIPPED) }),
            "a task deleted" to Case({ items.createTask("report", monday) }, { items.delete(it) }),
            "an occurrence resolved" to Case({ items.createTask("bins", monday, recurrence = daily) }, { items.resolve(it, at(5, 0), Outcome.DONE) }),
            "a habit deleted" to Case({ habits.create("stretch", monday) }, { items.delete(it) }),
            "a habit's tracker deleted" to Case({ habits.create("stretch", monday) }, { trackers.delete(requireNotNull(db.itemDao().items(listOf(it)).single().trackerId)) }),
            "an activity deleted" to Case({ activities.create("Reading") }, { activities.delete(it) }),
            "a row's database trashed" to Case(
                { databases.create("Chores").also { pages.create("Bins", parentId = it); rowTasks.setRowsAsTasks(it, true) } }, { pages.trash(it) },
                { requireNotNull(rowTasks.taskOf(pages.children(it).single().id)) },
            ),
        )
        for ((n, entry) in cases.entries.withIndex()) {
            val (name, case) = entry
            val w = World(tmp.root.resolve("case-$n").also { it.mkdirs() }, 20 + n)
            try {
                val a = w.Device("A")
                val b = w.Device("B")
                val made = runBlocking { case.make(a) }
                w.settle(listOf(a, b))
                val span = runBlocking { b.time.start(case.owner(b, made), at(5, 9)) }
                w.syncthing.now += 60_000
                runBlocking { case.end(a, made) }
                a.now = at(5, 11)
                b.now = at(5, 11)
                w.settle(listOf(a, b))
                for (d in listOf(a, b)) assertEquals("2026-10-05T11:00", runBlocking { d.db.timeDao().spans(listOf(span)) }.single().endedAt, "$name, on ${d.name}")
            } finally {
                w.close()
            }
        }
    }

    /** SPEC:R105: an occurrence resolved elsewhere ends only a timer it can be about. */
    @Test
    fun anOccurrenceResolvedOnAnotherDeviceLeavesALaterTimerRunning_SPEC_R105() {
        val w = World(tmp.root, 40)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val bins = runBlocking { a.items.createTask("bins", monday, recurrence = daily) }
            w.settle(listOf(a, b))
            // Monday's, ticked while B times Tuesday's.
            val tuesday = runBlocking { b.time.start(bins, at(6, 9)) }
            w.syncthing.now += 60_000
            runBlocking { a.items.resolve(bins, at(5, 0), Outcome.DONE) }
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(listOf(tuesday), runBlocking { d.time.running() }.map { it.id }, d.name)

            // Tuesday's, ticked; the timer it ended is set running again, and no later import ends it for the same tick.
            w.syncthing.now += 60_000
            runBlocking { a.items.resolve(bins, at(6, 0), Outcome.DONE) }
            b.now = at(6, 10)
            a.now = at(6, 10)
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(emptyList(), runBlocking { d.time.running() }, d.name)
            w.syncthing.now += 60_000
            runBlocking { b.time.reopen(tuesday) }
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(listOf(tuesday), runBlocking { d.time.running() }.map { it.id }, d.name)

            // A tick made before a timer, though it arrives after, is not about it; nor is one made before the person said to keep it.
            val post = runBlocking { a.items.createTask("post", monday, recurrence = daily) }
            w.settle(listOf(a, b))
            w.syncthing.now += 60_000
            runBlocking { a.items.resolve(post, at(6, 0), Outcome.DONE) }
            w.syncthing.now += 60_000
            val posting = runBlocking { b.time.start(post, at(6, 9)) }
            w.settle(listOf(a, b))
            val dishes = runBlocking { a.items.createTask("dishes", monday, recurrence = daily) }
            w.settle(listOf(a, b))
            val washing = runBlocking { b.time.start(dishes, at(6, 9)) }
            w.syncthing.now += 60_000
            runBlocking { a.items.resolve(dishes, at(6, 0), Outcome.DONE) }
            w.syncthing.now += 60_000
            runBlocking { b.time.keep(washing, at(6, 10)) }
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(setOf(tuesday, posting, washing), runBlocking { d.time.running() }.map { it.id }.toSet(), d.name)
            runBlocking { listOf(posting, washing).forEach { b.time.stop(it, at(6, 11)) } }

            // A tick taken back before the timer is known ends nothing.
            val plants = runBlocking { a.items.createTask("plants", monday, recurrence = daily) }
            w.settle(listOf(a, b))
            val watering = runBlocking { b.time.start(plants, at(6, 9)) }
            w.syncthing.now += 60_000
            runBlocking { a.items.resolve(plants, at(6, 0), Outcome.DONE).let { id -> a.writes.edit(COMPLETION, id, WHOLE) { s -> mapOf("deleted_at" to s.hlc) } } }
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(setOf(tuesday, watering), runBlocking { d.time.running() }.map { it.id }.toSet(), d.name)
        } finally {
            w.close()
        }
    }

    @Test
    fun aHabitMadeOnATrackerDeletedElsewhereDropsOutOfTotals() {
        val w = World(tmp.root, 8)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val water = runBlocking { a.habits.create("water", monday) }
            w.settle(listOf(a, b))
            val tracker = requireNotNull(runBlocking { a.db.itemDao().items(listOf(water)) }.single().trackerId)

            runBlocking { a.trackers.delete(tracker) }
            val juice = runBlocking { b.habits.create("juice", monday, trackerId = tracker) }
            runBlocking { b.time.logManual(juice, at(5, 7), at(5, 7, 30)) }
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) {
                assertEquals(null, runBlocking { d.db.itemDao().items(listOf(juice)) }.single().deletedAt)
                assertEquals(0L, runBlocking { d.time.total(listOf(monday), at(6, 0)) })
            }
        } finally {
            w.close()
        }
    }

    @Test
    fun endingAtTheLimitCountsFromTheLastKeep() {
        val reading = runBlocking { activities.create("Reading") }
        val span = runBlocking { time.start(reading, at(5, 8)) }
        runBlocking { time.keep(span, at(5, 21)) }

        runBlocking { time.stopAtLimit(span) }

        assertEquals(at(6, 9), runBlocking { time.spansOn(monday) }.single().end)
        assertFailsWith<IllegalArgumentException> { runBlocking { time.keep(span, at(6, 10)) } }
    }

    @Test
    fun resolvingAPastOccurrenceLeavesTodaysTimerRunning() {
        val report = task()
        val span = runBlocking { time.start(report, at(7, 9)) }
        now = at(7, 10)

        runBlocking { items.resolve(report, at(5, 0), Outcome.SKIPPED) }
        assertNull(runBlocking { db.timeDao().spans(listOf(span)) }.single().endedAt)

        runBlocking { items.resolve(report, at(7, 0), Outcome.DONE) }
        assertEquals("2026-10-07T10:00", runBlocking { db.timeDao().spans(listOf(span)) }.single().endedAt)
    }

    @Test
    fun aPersonalDayStartingLaterCountsAnEarlySpanForTheDayBefore() {
        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val owl = TimeRepository(db, writes, { "owl-${n++}" }, FixedSettings(kotlinx.datetime.LocalTime(4, 0)))
        val reading = runBlocking { activities.create("Reading") }
        runBlocking { owl.logManual(reading, at(6, 2), at(6, 3)) }
        runBlocking { owl.logManual(reading, at(6, 5), at(6, 6)) }

        assertEquals(60 * 60L, runBlocking { owl.total(listOf(monday), at(7, 0)) })
        assertEquals(60 * 60L, runBlocking { owl.total(listOf(LocalDate(2026, 10, 6)), at(7, 0)) })
    }

    @Test
    fun activitiesKeepTheirOrderAndTheirColumnsStayTheirs() {
        val chess = runBlocking { activities.create("Chess") }
        val reading = runBlocking { activities.create("Reading") }
        val piano = runBlocking { activities.create("Piano") }
        runBlocking { items.setSortOrder(piano, 1.0) }
        runBlocking { items.setSortOrder(reading, 1.5) }
        runBlocking { items.setSortOrder(chess, 2.0) }

        assertEquals(listOf(piano, reading, chess), runBlocking { activities.activities() }.map { it.id })
        val report = task()
        refused("UPDATE item SET icon = 'book' WHERE id = '$report'")
        refused("UPDATE item SET color = 1 WHERE id = '$report'")
        val dentist = runBlocking { items.createEvent("dentist", LocalDate(2026, 10, 5)) }
        refused("UPDATE item SET sort_order = 1.0 WHERE id = '$dentist'")
        refused("UPDATE item SET start_date = '2026-10-05' WHERE id = '$reading'")
    }

    // SPEC:R97
    @Test
    fun reorderingAnActivityMovesItBetweenItsNewNeighbours() {
        val chess = runBlocking { activities.create("Chess") }
        val reading = runBlocking { activities.create("Reading") }
        val piano = runBlocking { activities.create("Piano") }
        runBlocking { items.setSortOrder(piano, 1.0) }
        runBlocking { items.setSortOrder(reading, 2.0) }
        runBlocking { items.setSortOrder(chess, 3.0) }

        // Fractional, as Tendril's: chess goes between piano and reading without renumbering them.
        runBlocking { items.setSortOrder(chess, 1.5) }

        assertEquals(listOf(piano, chess, reading), runBlocking { activities.activities() }.map { it.id })
        assertEquals(listOf(1.0, 1.5, 2.0), runBlocking { activities.activities() }.map { it.sortOrder })
    }

    /** SPEC:R102, SPEC:R101: "Work +1 h 45" on a picked day counts on that day, beside its spans, on a peer too. */
    @Test
    fun anAmountOnAPickedDaySyncsToAPeerAndCountsInThatDaysTotal() {
        val w = World(tmp.root, 10)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val tuesday = LocalDate(2026, 10, 6)
            val work = runBlocking { a.activities.create("Work") }
            runBlocking { a.time.logManual(work, at(5, 9), at(5, 18)) }
            val overtime = runBlocking { a.time.addAmount(work, 105 * 60L, monday) }
            runBlocking { a.time.addAmount(work, 60 * 60L, tuesday) }
            val goal = runBlocking { a.activities.addGoal(work, GoalPeriod.WEEK, 11 * 60) }
            w.settle(listOf(a, b))

            assertEquals(listOf(TrackedAmount(overtime, work, monday, 105 * 60L)), runBlocking { b.time.amountsOn(monday) })
            assertEquals(9 * 3600L + 105 * 60L, runBlocking { b.time.total(listOf(monday), at(7, 0), work) })
            assertEquals(3600L, runBlocking { b.time.total(listOf(tuesday), at(7, 0)) })
            assertEquals(9 * 3600L + 165 * 60L, runBlocking { b.time.total(listOf(monday, tuesday), at(7, 0)) })
            assertEquals(TimeGoalProgress(11 * 60 + 45, 11 * 60), runBlocking { b.activities.progress(goal, tuesday, at(7, 0)) })
            val chart = runBlocking { b.charts.create(ChartType.BAR, 2, listOf(SourceKind.ACTIVITY to work)) }
            assertEquals(listOf(monday to 645.0, tuesday to 60.0), runBlocking { b.charts.series(chart, at(6, 12)) }.single().days)
        } finally {
            w.close()
        }
    }

    /** SPEC:R102: an amount given no day counts on today's personal day. */
    @Test
    fun anAmountGivenNoDayCountsOnTodaysPersonalDay() {
        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        // 02:00 on Tuesday is still Monday for a day that starts at 04:00.
        val owl = TimeRepository(db, writes, { "owl-${n++}" }, FixedSettings(kotlinx.datetime.LocalTime(4, 0)), now = { at(6, 2) })
        val reading = runBlocking { activities.create("Reading") }

        val amount = runBlocking { owl.addAmount(reading, 40 * 60L) }

        assertEquals(listOf(TrackedAmount(amount, reading, monday, 40 * 60L)), runBlocking { owl.amountsOn(monday) })
        assertEquals(40 * 60L, runBlocking { owl.total(listOf(monday), at(7, 0)) })
    }

    /** SPEC:R102: time is an activity's, so only an activity holds an amount, and an amount is more than nothing, written once. */
    @Test
    fun onlyAnActivityHoldsAnAmountOfMoreThanNothingWrittenOnce() {
        val report = task()
        val stretch = runBlocking { habits.create("stretch", monday) }
        val reading = runBlocking { activities.create("Reading") }
        assertFailsWith<IllegalArgumentException> { runBlocking { time.addAmount(report, 600, monday) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { time.addAmount(stretch, 600, monday) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { time.addAmount(reading, 0, monday) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { time.addAmount(reading, -60, monday) } }
        // "+100 h" typed for "+1 h 00": no day holds more than 24 h.
        assertFailsWith<IllegalArgumentException> { runBlocking { time.addAmount(reading, 24 * 3600L + 1, monday) } }

        val columns = "(id, item_id, day, seconds, amount_hlc, amount_device, gone_hlc, gone_device)"
        refused("INSERT INTO time_amount $columns VALUES ('x', '$report', '2026-10-05', 600, 1, 'A', 1, 'A')")
        refused("INSERT INTO time_amount $columns VALUES ('x', '$reading', '2026-10-05', 0, 1, 'A', 1, 'A')")
        refused("INSERT INTO time_amount $columns VALUES ('x', '$reading', '2026-10-05', 86401, 1, 'A', 1, 'A')")
        refused("INSERT INTO time_amount $columns VALUES ('x', '$reading', '2026-10-05', 1.5, 1, 'A', 1, 'A')")
        refused("INSERT INTO time_amount $columns VALUES ('x', '$reading', 'Monday', 600, 1, 'A', 1, 'A')")
        val amount = runBlocking { time.addAmount(reading, 600, monday) }
        refused("UPDATE time_amount SET seconds = 900 WHERE id = '$amount'")
        refused("UPDATE time_amount SET day = '2026-10-06' WHERE id = '$amount'")
        refused("UPDATE time_amount SET item_id = '${runBlocking { activities.create("Chess") }}' WHERE id = '$amount'")
        assertEquals(10, minutes(itemId = reading))
    }

    /** SPEC:R102, SPEC:R104: a deleted amount, or one on a deleted activity, does not count; a restore brings the activity's back, Delete forever takes them. */
    @Test
    fun aDeletedAmountOrOneOnATrashedActivityDoesNotCount() {
        val reading = runBlocking { activities.create("Reading") }
        val kept = runBlocking { time.addAmount(reading, 30 * 60L, monday) }
        val gone = runBlocking { time.addAmount(reading, 10 * 60L, monday) }

        runBlocking { time.deleteAmount(gone) }
        val stamp = runBlocking { db.timeDao().amounts(listOf(gone)) }.single().goneHlc
        runBlocking { time.deleteAmount(gone) }
        assertEquals(stamp, runBlocking { db.timeDao().amounts(listOf(gone)) }.single().goneHlc)
        assertEquals(30, minutes(itemId = reading))

        runBlocking { activities.delete(reading) }
        assertEquals(0, minutes())
        assertEquals(emptyList(), runBlocking { time.amountsOn(monday) })
        runBlocking { activities.restore(reading) }
        assertEquals(listOf(kept), runBlocking { time.amountsOn(monday) }.map { it.id })
        assertEquals(30, minutes())

        runBlocking { activities.delete(reading) }
        runBlocking { activities.purge(reading) }
        assertEquals(emptyList(), runBlocking { db.timeDao().allAmounts() })
    }

    private fun limitOf(span: String) = runBlocking { db.timeDao().spans(listOf(span)) }.single().runLimit

    /** SPEC:R107: 3x the median of the item's counted spans, worked out as its timer starts. */
    @Test
    fun aTimersLimitIsThreeTimesTheMedianOfItsItemsCountedSpans() {
        val reading = runBlocking { activities.create("Reading") }
        runBlocking {
            time.logManual(reading, at(1, 9), at(1, 9, 45))
            time.logManual(reading, at(2, 9), at(2, 9, 45))
            time.logManual(reading, at(3, 9), at(3, 9, 50))
            time.logManual(reading, at(4, 8), at(4, 18)) // forgotten, 600 minutes
            time.logManual(reading, at(4, 19), LocalDateTime(2026, 10, 4, 19, 0, 30)) // an accidental start
            time.delete(time.logManual(reading, at(4, 20), at(4, 20, 20)))
        }

        val span = runBlocking { time.start(reading, at(5, 9)) }

        // The middle two of 45, 45, 50 and 600 are 45 and 50: 47.5 minutes, so 142.5.
        assertEquals(8550L, limitOf(span))
        assertEquals(emptyList(), runBlocking { time.runningLong(at(5, 11, 22)) })
        assertEquals(listOf(span), runBlocking { time.runningLong(at(5, 11, 23)) }.map { it.id })
        runBlocking { time.stopAtLimit(span) }
        assertEquals(LocalDateTime(2026, 10, 5, 11, 22, 30), runBlocking { time.spansOn(monday, reading) }.single { it.id == span }.end)
    }

    /** SPEC:R107: only the last 10 counted spans by start count, whatever order they were logged in. */
    @Test
    fun onlyTheLastTenCountedSpansByStartSetTheUsualLength() {
        val reading = runBlocking { activities.create("Reading") }
        // The ten latest first, then eleven earlier and far longer ones, which would move the median to 600 minutes.
        runBlocking {
            for (d in 15..24) time.logManual(reading, at(d, 9), at(d, 9, 30))
            for (d in 1..11) time.logManual(reading, at(d, 8), at(d, 18))
        }

        assertEquals(90 * 60L, limitOf(runBlocking { time.start(reading, at(25, 9)) }))
    }

    /** SPEC:R107: a paced run whose length reads takes 3x it; one that does not falls through to the item's usual length. */
    @Test
    fun aPacedRunTakesThreeTimesItsLength() {
        val reading = runBlocking { activities.create("Reading") }
        runBlocking { for (d in 1..3) time.logManual(reading, at(d, 9), at(d, 9, 10)) }

        assertEquals(75 * 60L, limitOf(runBlocking { time.start(reading, at(5, 9), plannedRun = "1;1500;4;1,1,1,1") }))
        assertEquals(30 * 60L, limitOf(runBlocking { time.start(reading, at(5, 10), plannedRun = "a run this version cannot read") }))
    }

    /**
     * SPEC:R107: the limit is kept on the span, so a device holding other spans of its item asks at the
     * same moment; and a change to `long_run_hours` leaves a running span's limit as it was (SPEC:R108).
     */
    @Test
    fun aSpanKeepsTheLimitItStartedWithOnEveryDevice() {
        val w = World(tmp.root, 11)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val reading = runBlocking { a.activities.create("Reading") }
            val chess = runBlocking { a.activities.create("Chess") }
            w.settle(listOf(a, b))

            // B logs three hours A has not seen; A starts from its own three 10-minute spans.
            runBlocking { for (d in 1..3) b.time.logManual(reading, at(d, 20), at(d, 21)) }
            runBlocking { for (d in 1..3) a.time.logManual(reading, at(d, 9), at(d, 9, 10)) }
            val span = runBlocking { a.time.start(reading, at(5, 9)) }
            runBlocking { a.settings.set(Settings.LONG_RUN, 2.hours) }
            val first = runBlocking { a.time.start(chess, at(5, 9)) }
            runBlocking { a.settings.set(Settings.LONG_RUN, 5.hours) }
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) {
                assertEquals(listOf(30 * 60L, 2 * 3600L), runBlocking { d.db.timeDao().spans(listOf(span, first)) }.sortedBy { it.id != span }.map { it.runLimit }, d.name)
                assertEquals(emptyList(), runBlocking { d.time.runningLong(at(5, 9, 30)) }, d.name)
                assertEquals(listOf(span), runBlocking { d.time.runningLong(at(5, 9, 31)) }.map { it.id }, d.name)
                assertEquals(listOf(span, first), runBlocking { d.time.runningLong(at(5, 11, 1)) }.map { it.id }.sortedBy { it != span }, d.name)
            }
        } finally {
            w.close()
        }
    }

    /**
     * SPEC:R108: before 3 counted spans, 3x a habit's length, else the setting: a habit of 20 minutes
     * is asked about after an hour, one with no length and a new activity after 12 h, and a one-off
     * task timed three times takes its usual length on the fourth.
     */
    @Test
    fun beforeThreeSpansATimerTakesThreeTimesAHabitsLengthOrTheSetting() {
        val stretch = runBlocking { habits.create("stretch", monday, durationMin = 20) }
        val walk = runBlocking { habits.create("walk", monday) }
        val chess = runBlocking { activities.create("Chess") }
        assertEquals(3600L, limitOf(runBlocking { time.start(stretch, at(5, 7)) }))
        assertEquals(12 * 3600L, limitOf(runBlocking { time.start(walk, at(5, 7)) }))
        assertEquals(12 * 3600L, limitOf(runBlocking { time.start(chess, at(5, 7)) }))
        val dishes = task("dishes").also { runBlocking { items.setLength(it, 30) } }
        assertEquals(5400L, limitOf(runBlocking { time.start(dishes, at(5, 7)) }), "a task's own length")
        assertEquals(emptyList(), runBlocking { time.runningLong(at(5, 8)) }.map { it.itemId })
        assertEquals(listOf(stretch), runBlocking { time.runningLong(at(5, 8, 1)) }.map { it.itemId })

        val report = task()
        for (d in 1..3) {
            val timed = runBlocking { time.start(report, at(d, 9)) }
            assertEquals(12 * 3600L, limitOf(timed))
            runBlocking { time.stop(timed, at(d, 9, 20)) }
        }
        assertEquals(3600L, limitOf(runBlocking { time.start(report, at(4, 9)) }))
    }

    /** SPEC:R108: a span with no limit kept, as a version before R107 wrote it, reads the setting on each check. */
    @Test
    fun aSpanWithNoLimitKeptReadsTheSettingOnEachCheck() {
        val reading = runBlocking { activities.create("Reading") }
        val span = runBlocking { time.start(reading, at(5, 9)) }
        val row = runBlocking { db.timeDao().spans(listOf(span)) }.single().toRow()
        val old = row.copy(groups = row.groups + (START to row.groups.getValue(START).let { it.copy(values = it.values - "run_limit") }))
        assertNull(old.toSpanEntity().runLimit)
        runBlocking { db.useWriterConnection { it.execSQL("UPDATE time_span SET run_limit = NULL WHERE id = '$span'") } }

        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        fun readingWith(limit: kotlin.time.Duration) = TimeRepository(db, writes, { "x-${n++}" }, FixedSettings(limit = limit))
        assertEquals(listOf(span), runBlocking { readingWith(2.hours).runningLong(at(5, 11, 1)) }.map { it.id })
        assertEquals(emptyList(), runBlocking { readingWith(3.hours).runningLong(at(5, 11, 1)) })
        runBlocking { readingWith(2.hours).stopAtLimit(span) }
        assertEquals(at(5, 11), runBlocking { time.spansOn(monday) }.single().end)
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
