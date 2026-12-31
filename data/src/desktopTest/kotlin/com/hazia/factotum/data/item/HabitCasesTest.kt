package com.hazia.factotum.data.item

import androidx.room.execSQL
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.sqlite.execSQL
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.RollUnit
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.FixedSettings
import com.hazia.factotum.data.isConstraintViolation
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.reminder.ReminderRepository
import com.hazia.factotum.data.settings.MemorySecretStore
import com.hazia.factotum.data.settings.SettingsRepository
import com.hazia.factotum.data.sync.World
import com.hazia.factotum.data.sync.loadClock
import com.hazia.factotum.data.tracker.GoalEntity
import com.hazia.factotum.data.tracker.Progress
import com.hazia.factotum.data.tracker.TrackerRepository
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
import kotlin.test.assertTrue
import kotlin.test.fail

/** ADR 06's cases (`decisions/cases/06-habit.jsonl`) and the owner's 2026-10-02 answers, on the real database. */
class HabitCasesTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: FactotumDatabase
    private lateinit var items: ItemRepository
    private lateinit var habits: HabitRepository
    private lateinit var trackers: TrackerRepository
    private lateinit var occurrences: OccurrenceRepository
    private lateinit var reminders: ReminderRepository

    @Before fun open() {
        db = openFactotumDatabase(File(tmp.root, "habits.db")).database
        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val newId = { "id-${n++}" }
        items = ItemRepository(db, writes, newId)
        habits = HabitRepository(db, writes, newId, FixedSettings())
        trackers = TrackerRepository(db, writes, newId)
        occurrences = OccurrenceRepository(db, writes, newId, FixedSettings())
        reminders = ReminderRepository(db, writes, newId, FixedSettings())
    }

    @After fun close() = db.close()

    private val monday = LocalDate(2026, 10, 5)

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime(2026, 10, day, hour, minute)

    private fun shown(id: String, from: Int = 5, to: Int = 20) = runBlocking { occurrences.occurrences(id, at(from, 0), at(to, 0)) }.map { it.at }

    private fun everyTwoDays() = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY;INTERVAL=2")))

    private val midnight = LocalTime(0, 0)

    /** A number tracker, and its daily goal when given one. */
    private fun counter(name: String, unit: String? = null, unitLabel: String? = null, goal: Double? = null): String = runBlocking {
        trackers.create(name, TrackerType.NUMBER, unit, unitLabel, defaultNumber = 1.0).also { id -> goal?.let { trackers.addDailyGoal(id, it) } }
    }

    private fun glass(tracker: String, at: LocalDateTime, number: Double = 1.0) = runBlocking { trackers.log(tracker, at, number = number) }

    private fun progress(tracker: String, day: LocalDate = monday, dayStart: LocalTime = midnight) = runBlocking { trackers.progress(tracker, day, dayStart) }

    @Test
    fun tendrilCadenceAndTime_waterEveryTwoDaysAtEight() {
        val water = runBlocking { habits.create("water", monday, LocalTime(8, 0), everyTwoDays()) }

        assertEquals(listOf(at(5, 8), at(7, 8), at(9, 8)), shown(water, to = 10))
    }

    /** SPEC:R80, R82: what is counted is a tracker of its own, with a daily goal; it is no habit. */
    @Test
    fun tendrilCountingAndUndo_eightGlassesMeetTheDayAndUndoLeavesSeven() {
        val water = counter("water", unit = "CUSTOM", unitLabel = "glasses", goal = 8.0)
        repeat(8) { glass(water, at(5, 8 + it)) }
        assertEquals(Progress(8.0, 8.0), progress(water))

        runBlocking { trackers.undoLast(water, monday, midnight) }

        assertEquals(Progress(7.0, 8.0), progress(water))
        assertEquals(emptyList(), runBlocking { db.itemDao().liveHabits() })
    }

    @Test
    fun aHabitTakesOnlyALiveTrackerItCanLog_SPEC_R83() {
        val mood = runBlocking { trackers.create("Mood", TrackerType.CHOICE) }
        val steps = counter("Steps")
        val pain = runBlocking { trackers.create("Pain", TrackerType.RATING) }
        val old = runBlocking { trackers.create("Old", TrackerType.BOOLEAN).also { trackers.delete(it) } }
        for (bad in listOf(mood, steps, pain, old, "nowhere")) {
            assertFailsWith<IllegalArgumentException>(bad) { runBlocking { habits.create("walk", monday, trackerId = bad) } }
        }
        assertEquals(emptyList(), runBlocking { db.itemDao().liveHabits() }, "a refused habit is not made")
        val walked = runBlocking { trackers.create("Walked", TrackerType.BOOLEAN) }
        val walk = runBlocking { habits.create("walk", monday, trackerId = walked) }
        assertEquals(walked, runBlocking { db.itemDao().items(listOf(walk)) }.single().trackerId)
    }

    /**
     * SPEC:R82, R83: a number or rating habit an older version made, or one still on that version sends, is read
     * as yes/no: any Log of a day marks that day's occurrences done, whatever its value, and no reading is lost.
     */
    @Test
    fun aHabitMadeOnANumberOrARatingBeforeIsDoneOnceItHasALogThatDay_SPEC_R82() {
        val water = runBlocking { habits.create("water", monday, LocalTime(8, 0), Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY;BYHOUR=8,20;BYMINUTE=0")))) }
        val mood = runBlocking { habits.create("mood", monday, recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))) }
        val glasses = counter("glasses")
        val scale = runBlocking { trackers.create("mood", TrackerType.RATING) }
        for ((habit, tracker) in listOf(water to glasses, mood to scale)) {
            runBlocking { db.useWriterConnection { it.execSQL("UPDATE item SET tracker_id = '$tracker' WHERE id = '$habit'") } }
        }
        val reminder = runBlocking { reminders.add(water, 0) }
        fun rows(day: Int) = runBlocking { habits.day(LocalDate(2026, 10, day), Energy.HIGH) }.let { d -> d.open.map { it.title } to d.done.map { it.title } }
        assertEquals(listOf("water", "water", "mood") to emptyList(), rows(5))

        runBlocking { trackers.log(glasses, at(5, 9), number = 0.0, occurrence = at(5, 8)) }
        runBlocking { trackers.log(scale, at(5, 9), rating = 1) }

        assertEquals(emptyList<String>() to listOf("water", "water", "mood"), rows(5), "one Log of the day is enough")
        assertEquals(listOf("water", "water", "mood") to emptyList(), rows(6))
        assertEquals(at(6, 8), runBlocking { reminders.firings(after = at(5, 10)) }.single { it.reminderId == reminder }.at)
        assertEquals(1, runBlocking { habits.presence(water, monday) }.daysThisMonth)

        // Done Logs its own amount per Log and Undo takes that back; a rating has no value to write.
        val evening = runBlocking { habits.day(LocalDate(2026, 10, 6), Energy.HIGH) }.open.last { it.title == "water" }
        runBlocking { habits.log(water, at(6, 20, 5), occurrence = evening.occurrence) }
        assertEquals(1.0, progress(glasses, LocalDate(2026, 10, 6)).amount)
        assertTrue(runBlocking { habits.unlog(water, evening.occurrence, evening.timed) })
        assertEquals(listOf("water", "water", "mood") to emptyList(), rows(6))
        assertTrue(runBlocking { habits.unlog(water, at(5, 20), timed = true) }, "the Log of its day marked it done")
        assertFailsWith<IllegalArgumentException> { runBlocking { habits.log(mood, at(6, 9)) } }
        assertEquals(1, runBlocking { trackers.logs(scale) }.size)
    }

    /** SPEC:R83: two devices can each give one tracker a daily goal; both read the one edited last, as a chart's line does. */
    @Test
    fun ofTwoDailyGoalsMadeApartTheLastEditedCountsOnBothDevices_SPEC_R83() {
        for (later in listOf("A", "B")) {
            val w = World(tmp.root.resolve(later).also { it.mkdirs() }, 3)
            try {
                val a = w.Device("A")
                val b = w.Device("B")
                val water = runBlocking { a.trackers.create("Water", TrackerType.NUMBER) }
                w.settle(listOf(a, b))
                val (first, last) = if (later == "A") b to a else a to b
                runBlocking { first.trackers.addDailyGoal(water, 8.0) }
                w.syncthing.now += 60_000
                runBlocking { last.trackers.addDailyGoal(water, 3.0) }
                w.settle(listOf(a, b))
                assertEquals(2, runBlocking { a.trackers.goalsOf(water) }.size)
                for (d in listOf(a, b)) assertEquals(Progress(0.0, 3.0), runBlocking { d.trackers.progress(water, monday, midnight) }, "$later last, on ${d.name}")
            } finally {
                w.close()
            }
        }
    }

    /** SPEC:R94: a day's Logs are read from the two dates the personal day touches. */
    @Test
    fun aDaysProgressAndUndoReachItsHoursPastMidnight_SPEC_R94() {
        val four = LocalTime(4, 0)
        val water = counter("water", goal = 8.0)
        listOf(at(5, 3), at(5, 4), at(5, 23), at(6, 3, 59), at(6, 4)).forEach { glass(water, it) }
        assertEquals(3.0, progress(water, dayStart = four).amount)
        runBlocking { trackers.undoLast(water, monday, four) }
        assertEquals(listOf(1.0, 2.0, 1.0), listOf(4, 5, 6).map { progress(water, LocalDate(2026, 10, it), four).amount })
    }

    @Test
    fun tendrilPauseWindow_noOccurrencesWhilePausedAndOnlyHabitsPause() {
        val water = runBlocking { habits.create("water", monday, LocalTime(8, 0), everyTwoDays()) }

        runBlocking { habits.pause(water, LocalDate(2026, 10, 12), LocalDate(2026, 10, 14)) }

        assertEquals(listOf(at(9, 8), at(11, 8), at(15, 8), at(17, 8)), shown(water, from = 9, to = 18))
        val task = runBlocking { items.createTask("call", monday) }
        refused("UPDATE item SET pause_from = '2026-10-12' WHERE id = '$task'")
    }

    @Test
    fun chronicleTrackerPresence_threeMorningsOfYesAreThreePresences() {
        val meditate = runBlocking { habits.create("meditate", monday) }
        runBlocking { listOf(5, 6, 7).forEach { habits.log(meditate, at(it, 7)) } }

        val p = runBlocking { habits.presence(meditate, LocalDate(2026, 10, 14)) }

        assertEquals(3, p.daysThisMonth)
    }

    @Test
    fun ownerNoStreak_noStreakLastCompletedOrMissedColumnAnywhere() {
        val tables = runBlocking { db.useReaderConnection { c -> c.usePrepared("SELECT name FROM sqlite_master WHERE type = 'table'") { s -> buildList { while (s.step()) add(s.getText(0)) } } } }
        val columns = tables.flatMap { t ->
            runBlocking { db.useReaderConnection { c -> c.usePrepared("PRAGMA table_info($t)") { s -> buildList { while (s.step()) add(s.getText(1)) } } } }
        }

        // By whole words of a column's name: a notice's `dismissed_at` is not a missed day.
        assertTrue(columns.none { c -> c.split('_').let { "streak" in it || "missed" in it } || "last_completed" in c }, columns.toString())
    }

    @Test
    fun sharedOneReminderPath_aHabitsReminderIsAReminderRowAndQuietOnceLogged() {
        val water = runBlocking { habits.create("water", monday, LocalTime(8, 0), everyTwoDays()) }
        val reminder = runBlocking { reminders.add(water, 0) }
        assertEquals(at(5, 8), runBlocking { reminders.firings() }.single { it.reminderId == reminder }.at)

        runBlocking { habits.log(water, at(5, 7, 30)) }

        assertEquals(at(7, 8), runBlocking { reminders.firings() }.single { it.reminderId == reminder }.at)
    }

    @Test
    fun tendrilPlannerFields_aHabitKeepsItsBlockAndLengthAndATaskHasNoBlock() {
        val stretch = runBlocking { habits.create("stretch", monday, blockId = "block-morning", durationMin = 15) }

        val read = runBlocking { items.item(stretch) }!!
        assertEquals("block-morning", read.blockId)
        assertEquals(15L, read.durationMin)
        val task = runBlocking { items.createTask("call", monday) }
        refused("UPDATE item SET block_id = 'block-morning' WHERE id = '$task'")
    }

    @Test
    fun aHabitAndItsTrackerAreMadeTogether() {
        val water = runBlocking { habits.create("water", monday) }

        val tracker = runBlocking { db.trackerDao().trackers(listOf(items.item(water)!!.trackerId!!)) }.single()
        assertEquals("water", tracker.name)
        assertEquals("BOOLEAN", tracker.type)
    }

    @Test
    fun aHabitCanUseATrackerThatAlreadyExists() {
        val walked = runBlocking { trackers.create("walked", TrackerType.BOOLEAN) }

        val walk = runBlocking { habits.create("walk", monday, trackerId = walked) }

        assertEquals(walked, runBlocking { items.item(walk) }!!.trackerId)
        assertEquals(1, runBlocking { db.trackerDao().allTrackers() }.size)
    }

    @Test
    fun deletingATrackerDeletesItsHabitsAndDeletingAHabitKeepsTheTracker() {
        val water = runBlocking { habits.create("water", monday) }
        val tea = runBlocking { habits.create("tea", monday) }
        runBlocking { habits.log(tea, at(5, 9)) }

        runBlocking { items.delete(tea) }
        val teaTracker = runBlocking { items.item(tea) }!!.trackerId!!
        assertEquals(1, runBlocking { trackers.logs(teaTracker) }.size)

        runBlocking { trackers.delete(runBlocking { items.item(water) }!!.trackerId!!) }
        assertTrue(runBlocking { items.item(water) }!!.deleted)
    }

    @Test
    fun aRestoredTrackerBringsBackTheHabitsAndGoalsItsDeletionTook() {
        val water = runBlocking { habits.create("water", monday) }
        val tracker = runBlocking { items.item(water) }!!.trackerId!!
        val tea = runBlocking { habits.create("tea", monday, trackerId = tracker) }
        val goal = listOf("goal")
        runBlocking { db.trackerDao().putGoals(listOf(GoalEntity("goal", "TRACKER", tracker, "MONTH", 20.0, "RECURRING", "AUTO", null, null, 1, "A"))) }
        runBlocking { items.delete(tea) }
        runBlocking { trackers.delete(tracker) }
        // SPEC:R84, R30: a second delete is refused; it would stamp them again, and the restore would no longer find what the first took.
        assertFailsWith<IllegalArgumentException> { runBlocking { trackers.delete(tracker) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { items.delete(tea) } }

        assertEquals(listOf(tracker), runBlocking { trackers.trashed() }.map { it.id })
        // The habit its deletion took waits for it; the one deleted by hand before is the Trash's own.
        assertEquals(listOf(tea), runBlocking { items.trashed() }.map { it.id })
        assertFailsWith<IllegalArgumentException> { runBlocking { items.restore(water) } }

        runBlocking { trackers.restore(tracker) }
        assertEquals(listOf(tracker), runBlocking { trackers.trackers() }.map { it.id })
        assertEquals(false, runBlocking { items.item(water) }!!.deleted)
        assertEquals(true, runBlocking { items.item(tea) }!!.deleted)
        assertEquals(goal, runBlocking { db.trackerDao().goals(goal) }.filter { it.deletedAt == null }.map { it.id })
        assertEquals(emptyList(), runBlocking { trackers.trashed() })
    }

    @Test
    fun purgingATrackerPurgesItsHabits() {
        val water = runBlocking { habits.create("water", monday) }
        val tracker = runBlocking { items.item(water) }!!.trackerId!!
        assertFailsWith<IllegalArgumentException> { runBlocking { trackers.purge(tracker) } }

        runBlocking { trackers.delete(tracker) }
        runBlocking { trackers.purge(tracker) }

        assertEquals(null, runBlocking { items.item(water) })
    }

    @Test
    fun aRollingHabitIsDueTwoDaysAfterItsLastLog() {
        val water = runBlocking { habits.create("water", monday, LocalTime(8, 0), Recurrence.Rolling(2, RollUnit.DAY)) }
        val reminder = runBlocking { reminders.add(water, 0) }

        runBlocking { habits.log(water, at(8, 21)) }

        assertEquals(listOf(at(10, 8), at(11, 8), at(12, 8)), shown(water, from = 9, to = 13))
        assertEquals(at(10, 8), runBlocking { reminders.firings(after = at(8, 22)) }.single { it.reminderId == reminder }.at)
    }

    @Test
    fun aPausedHabitsReminderIsQuietUntilThePauseEnds() {
        val water = runBlocking { habits.create("water", monday, LocalTime(8, 0), everyTwoDays()) }
        val reminder = runBlocking { reminders.add(water, 0) }

        runBlocking { habits.pause(water, monday, LocalDate(2026, 10, 10)) }

        assertEquals(at(11, 8), runBlocking { reminders.firings() }.single { it.reminderId == reminder }.at)
    }

    /** SPEC:R86: both days of a pause are in it: the last is quiet and the day after is due, by the personal day. */
    @Test
    fun aHabitPausedUntilADayIsQuietOnItAndDueTheDayAfter_SPEC_R86() {
        val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
        val pill = runBlocking { habits.create("pill", monday, LocalTime(8, 0), daily) }
        val reminder = runBlocking { reminders.add(pill, 0) }
        fun next(day: Int, hour: Int) = runBlocking { reminders.firings(after = at(day, hour)) }.single { it.reminderId == reminder }.at
        fun listed(day: Int) = runBlocking { habits.day(LocalDate(2026, 10, day), Energy.HIGH) }.open.size

        runBlocking { habits.pause(pill, LocalDate(2026, 10, 12), LocalDate(2026, 10, 14)) }

        assertEquals(listOf(at(10, 8), at(11, 8), at(15, 8), at(16, 8)), shown(pill, from = 10, to = 17))
        assertEquals(at(11, 8), next(10, 9))
        assertEquals(at(15, 8), next(11, 9))
        assertEquals(listOf(1, 0, 0, 1), listOf(11, 12, 14, 15).map(::listed))

        // 01:00 is the day before's when a day starts at 04:00.
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 2_000 } })
        val late = OccurrenceRepository(db, writes, { "late" }, FixedSettings(LocalTime(4, 0)))
        runBlocking { items.reschedule(pill, monday, LocalTime(1, 0)) }
        assertEquals(listOf(at(12, 1), at(16, 1)), runBlocking { late.occurrences(pill, at(12, 0), at(17, 0)) }.map { it.at })
    }

    @Test
    fun anOpenEndedPauseHoldsUntilResumed() {
        val water = runBlocking { habits.create("water", monday, LocalTime(8, 0), everyTwoDays()) }

        runBlocking { habits.pause(water, LocalDate(2026, 10, 8)) }
        assertEquals(listOf(at(5, 8), at(7, 8)), shown(water))

        runBlocking { habits.resume(water) }
        assertEquals(8, shown(water).size)
    }

    @Test
    fun aLogAfterMidnightCountsForYesterdayWhenTheDayStartsLater() {
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 2_000 } })
        var n = 100
        val nightOwl = HabitRepository(db, writes, { "late-${n++}" }, FixedSettings(LocalTime(4, 0)))
        val read = runBlocking { nightOwl.create("read", monday) }

        runBlocking { nightOwl.log(read, at(6, 1, 30)) }

        assertEquals(LocalDate(2026, 10, 5), runBlocking { nightOwl.presence(read, LocalDate(2026, 10, 6)) }.lastDate)
    }

    @Test
    fun trackerAndReadingRulesHold() {
        val tracker = counter("water")
        val log = glass(tracker, at(5, 9))
        val tea = runBlocking { habits.create("tea", monday) }

        refused("UPDATE tracker_reading SET bool_value = 1 WHERE id = '$log'")
        refused("UPDATE tracker_reading SET number_value = NULL WHERE id = '$log'")
        refused("UPDATE tracker SET type = 'TEXT' WHERE id = '$tracker'")
        refused("UPDATE tracker SET unit = 'CUSTOM' WHERE id = '$tracker'")
        refused("UPDATE item SET tracker_id = NULL WHERE id = '$tea'")

        // SPEC:R79: a rating from 1 to 5, a unit only on a number tracker, and no default on a CHOICE tracker.
        val moodTracker = runBlocking { trackers.create("mood", TrackerType.RATING) }
        val rated = runBlocking { trackers.log(moodTracker, at(5, 9), rating = 4) }
        refused("UPDATE tracker_reading SET rating_value = 6 WHERE id = '$rated'")
        refused("UPDATE tracker_reading SET rating_value = 0 WHERE id = '$rated'")
        refused("UPDATE tracker SET default_rating = 6 WHERE id = '$moodTracker'")
        val meditate = runBlocking { items.item(habits.create("meditate", monday)) }!!.trackerId!!
        refused("UPDATE tracker SET unit = 'KM' WHERE id = '$meditate'")
        refused("UPDATE tracker SET unit = 'KM' WHERE id = '$moodTracker'")
        val colour = runBlocking { trackers.create("colour", TrackerType.CHOICE) }
        refused("UPDATE tracker SET default_number = 1.0 WHERE id = '$colour'")
        refused("UPDATE tracker SET default_bool = 1 WHERE id = '$colour'")
        refused("UPDATE tracker SET default_rating = 3 WHERE id = '$colour'")
    }

    /**
     * SPEC:R102: no tracker takes a time unit, as time is an activity's. A HOURS tracker a version
     * 27 database already holds is not migrated (owner, 2026-11-29): it keeps its unit and can
     * still be trashed and restored, but no tracker is given HOURS again.
     */
    @Test
    fun noTrackerTakesATimeUnitAndAnOldHoursTrackerIsLeftAsItIs() {
        assertFailsWith<IllegalArgumentException> { runBlocking { trackers.create("Sleep", TrackerType.NUMBER, unit = "HOURS") } }
        val km = runBlocking { trackers.create("Run", TrackerType.NUMBER, unit = "KM") }
        refused("UPDATE tracker SET unit = 'HOURS' WHERE id = '$km'")
        refused("INSERT INTO tracker (id, name, type, unit, polarity, sort_order, hlc, device) VALUES ('x', 'Sleep', 'NUMBER', 'HOURS', 'NEUTRAL', 0, 1, 'A')")

        val file = File(tmp.root, "v27.db")
        com.hazia.factotum.data.createAtVersion(file, 27) { c ->
            c.execSQL("INSERT INTO tracker (id, name, type, unit, polarity, sort_order, hlc, device) VALUES ('sleep', 'Sleep', 'NUMBER', 'HOURS', 'NEUTRAL', 0, 1, 'A')")
        }
        val upgraded = openFactotumDatabase(file).database
        try {
            val old = TrackerRepository(upgraded, LocalWrites(upgraded, runBlocking { upgraded.syncDao().loadClock("A") { 1_000 } }), { "u" })
            runBlocking { old.delete("sleep") }
            runBlocking { old.restore("sleep") }
            assertEquals("HOURS" to null, runBlocking { upgraded.trackerDao().trackers(listOf("sleep")) }.single().let { it.unit to it.deletedAt })
        } finally {
            upgraded.close()
        }
    }

    // SPEC:R83
    @Test
    fun aYesNoHabitLoggedWithAnExplicitValueKeepsIt() {
        val meditate = runBlocking { habits.create("meditate", monday) }
        val tracker = runBlocking { items.item(meditate) }!!.trackerId!!

        runBlocking { habits.log(meditate, at(5, 7), yes = false) }
        runBlocking { habits.log(meditate, at(6, 7), yes = true) }
        runBlocking { habits.log(meditate, at(7, 7)) }

        assertEquals(listOf(false, true, true), runBlocking { trackers.logs(tracker) }.sortedBy { it.at }.map { it.yes })
        assertEquals(2, runBlocking { habits.presence(meditate, LocalDate(2026, 10, 14)) }.daysThisMonth)
        assertFailsWith<IllegalArgumentException> { runBlocking { trackers.log(tracker, at(8, 7), rating = 4) } }
    }

    /** SPEC:R82: a "no" is a Log, and counts for nothing: the day's occurrence stays open and a rolling habit does not roll from it. */
    @Test
    fun aNoLeavesTheDaysOccurrenceOpen_SPEC_R82() {
        val filter = runBlocking { habits.create("filter", monday, recurrence = Recurrence.Rolling(2, RollUnit.DAY)) }

        runBlocking { habits.log(filter, at(5, 7), yes = false) }

        assertEquals(listOf("filter"), runBlocking { habits.day(monday, Energy.HIGH) }.open.map { it.title })
        assertEquals(listOf("filter"), runBlocking { habits.day(LocalDate(2026, 10, 6), Energy.HIGH) }.open.map { it.title })
        runBlocking { habits.log(filter, at(5, 8)) }
        assertEquals(listOf("filter"), runBlocking { habits.day(monday, Energy.HIGH) }.done.map { it.title })
        assertEquals(emptyList(), runBlocking { habits.day(LocalDate(2026, 10, 6), Energy.HIGH) }.open)
    }

    @Test
    fun aLogNamingNoOccurrenceQuietsOnlyOneOfTheDays() {
        val meds = runBlocking { habits.create("meds", monday, LocalTime(9, 0), Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY;BYHOUR=9,13,18;BYMINUTE=0")))) }
        val reminder = runBlocking { reminders.add(meds, 0) }

        runBlocking { habits.log(meds, at(5, 9, 5)) }

        assertEquals(at(5, 13), runBlocking { reminders.firings(after = at(5, 8)) }.single { it.reminderId == reminder }.at)
        // SPEC:R88: one dose of three Logged leaves the other two due, and the next day is untouched.
        assertEquals(at(5, 18), runBlocking { reminders.firings(after = at(5, 13)) }.single { it.reminderId == reminder }.at)
        assertEquals(at(6, 9), runBlocking { reminders.firings(after = at(5, 18)) }.single { it.reminderId == reminder }.at)
    }

    /** SPEC:R50, R88: Logged at 08:00 and set to 01:00 with the day starting at 04:00, Monday's is the one that night: Logged already. */
    @Test
    fun aLogStaysWithItsPersonalDay_SPEC_R88() {
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val settings = SettingsRepository(db, writes, MemorySecretStore())
        runBlocking { settings.set(Settings.DAY_START, LocalTime(4, 0)) }
        val owl = HabitRepository(db, writes, { "owl" }, settings)
        val alerts = ReminderRepository(db, writes, { "owl alert" }, settings)
        val pill = runBlocking { habits.create("pill", monday, LocalTime(8, 0), Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))) }
        val reminder = runBlocking { alerts.add(pill, 0) }
        runBlocking { owl.log(pill, at(5, 8, 5), occurrence = at(5, 8)) }
        runBlocking { items.reschedule(pill, monday, LocalTime(1, 0)) }
        assertEquals(at(7, 1), runBlocking { alerts.firings(after = at(5, 9)) }.single { it.reminderId == reminder }.at)
    }

    /** SPEC:R50, R88: a pill Logged at 08:00 and then set to 20:00 stays quiet that day, and its Log is still taken back. */
    @Test
    fun aLogStaysWithItsDayWhenTheTimeChanges_SPEC_R88() {
        val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
        val pill = runBlocking { habits.create("pill", monday, LocalTime(8, 0), daily) }
        val reminder = runBlocking { reminders.add(pill, 0) }
        runBlocking { habits.log(pill, at(5, 8, 5), occurrence = at(5, 8)) }
        runBlocking { items.reschedule(pill, monday, LocalTime(20, 0)) }
        fun fires() = runBlocking { reminders.firings(after = at(5, 7)) }.single { it.reminderId == reminder }.at
        assertEquals(at(6, 20), fires())
        assertEquals(listOf(true), runBlocking { habits.day(monday, Energy.HIGH) }.done.map { it.done })
        assertEquals(true, runBlocking { habits.unlog(pill, at(5, 20), timed = true) })
        assertEquals(at(5, 20), fires())
    }

    /** Habits sharing a tracker share its Logs, but one's Log for its own time does not silence another's day (SPEC:R88). */
    @Test
    fun aLogFollowsADayOnlyForItsOwnHabit_SPEC_R88() {
        val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
        val pills = runBlocking { trackers.create("Pills", TrackerType.BOOLEAN) }
        val morning = runBlocking { habits.create("morning pill", monday, LocalTime(8, 0), daily, trackerId = pills) }
        val evening = runBlocking { habits.create("evening pill", monday, LocalTime(20, 0), daily, trackerId = pills) }
        val reminder = runBlocking { reminders.add(evening, 0) }
        runBlocking { habits.log(morning, at(5, 8, 5), occurrence = at(5, 8)) }
        fun fires() = runBlocking { reminders.firings(after = at(5, 9)) }.single { it.reminderId == reminder }.at
        assertEquals(at(5, 20), fires())
        // A Log from before Schema 37 does not say whose it is, and names its time alone.
        runBlocking { db.useWriterConnection { it.execSQL("UPDATE tracker_reading SET habit_id = NULL, occurrence_day = NULL") } }
        assertEquals(at(5, 20), fires())
        assertEquals(false, runBlocking { habits.unlog(evening, at(5, 20), timed = true) })
    }

    // SPEC:R85
    @Test
    fun habitColumnsChangedOnTwoDevicesAskOnlyForTheSchedule() {
        val w = World(tmp.root, 3)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val water = runBlocking { a.habits.create("water", monday, LocalTime(8, 0), everyTwoDays(), blockId = "block-morning") }
            w.settle(listOf(a, b))

            runBlocking { a.writes.edit(ITEM, water, DETAILS) { mapOf("block_id" to "block-evening") } }
            runBlocking { b.writes.edit(ITEM, water, DETAILS) { mapOf("block_id" to "block-midday") } }
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(emptyList(), runBlocking { d.items.questions() }, d.name)
            assertEquals(runBlocking { a.items.item(water) }!!.blockId, runBlocking { b.items.item(water) }!!.blockId)

            runBlocking { a.habits.pause(water, LocalDate(2026, 10, 12)) }
            runBlocking { b.writes.edit(ITEM, water, SCHEDULE) { mapOf("duration_min" to 20L) } }
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(listOf(Question(water, SCHEDULE)), runBlocking { d.items.questions() }, d.name)
        } finally {
            w.close()
        }
    }

    @Test
    fun anOverdueRollingHabitFiresToday() {
        val clean = runBlocking { habits.create("clean", LocalDate(2026, 8, 1), LocalTime(9, 0), Recurrence.Rolling(7, RollUnit.DAY)) }
        val reminder = runBlocking { reminders.add(clean, 0) }
        runBlocking { habits.log(clean, LocalDateTime(2026, 9, 1, 10, 0)) }

        assertEquals(LocalDateTime(2026, 10, 2, 9, 0), runBlocking { reminders.firings(after = LocalDateTime(2026, 10, 2, 0, 0)) }.single { it.reminderId == reminder }.at)
    }

    @Test
    fun aHabitMadeOnATrackerDeletedElsewhereCountsAsDeleted() {
        val w = World(tmp.root, 2)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val water = runBlocking { a.habits.create("water", monday, LocalTime(8, 0), everyTwoDays()) }
            w.settle(listOf(a, b))
            val tracker = runBlocking { a.items.item(water) }!!.trackerId!!

            runBlocking { a.trackers.delete(tracker) }
            val juice = runBlocking { b.habits.create("juice", monday, LocalTime(9, 0), everyTwoDays(), trackerId = tracker) }
            runBlocking { b.reminders.add(juice, 0) }
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) {
                assertEquals(emptyList(), runBlocking { d.occurrences.occurrences(juice, at(5, 0), at(20, 0)) }, d.name)
                assertEquals(emptyList(), runBlocking { d.reminders.firings() }, d.name)
            }
        } finally {
            w.close()
        }
    }

    @Test
    fun aTrackersGoalsGoWithIt() {
        val tracker = counter("water", goal = 8.0)

        runBlocking { trackers.delete(tracker) }
        assertEquals(emptyList(), runBlocking { trackers.goalsOf(tracker) })

        runBlocking { trackers.purge(tracker) }
        assertEquals(emptyList(), runBlocking { db.trackerDao().allGoals() })
    }

    @Test
    fun aSecondDailyGoalAGoalOnAYesNoTrackerAndAValueOfTheWrongKindAreRefused() {
        val water = counter("water", goal = 8.0)
        val walked = runBlocking { trackers.create("walked", TrackerType.BOOLEAN) }

        for (attempt in listOf<suspend () -> Unit>(
            { trackers.addDailyGoal(water, 4.0) },
            { trackers.addDailyGoal(walked, 1.0) },
            { trackers.log(water, at(5, 9), yes = true) },
        )) {
            try {
                runBlocking { attempt() }
                fail("taken")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test
    fun undoTakesTheLogMadeLastNotTheLatestTime() {
        val water = counter("water")
        glass(water, at(5, 20))
        glass(water, at(5, 9), 2.0)

        runBlocking { trackers.undoLast(water, monday, midnight) }

        assertEquals(Progress(1.0, null), progress(water))
    }

    @Test
    fun aTaskWithoutAStatusIsRefused() {
        val task = runBlocking { items.createTask("call", monday) }

        refused("UPDATE item SET status = NULL WHERE id = '$task'")
    }

    @Test
    fun aHabitAndItsLogsReachAnotherDevice() {
        val w = World(tmp.root, 1)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val water = runBlocking { a.habits.create("water", monday) }
            runBlocking { repeat(3) { a.habits.log(water, at(5 + it, 8)) } }

            w.settle(listOf(a, b))

            assertEquals(3, runBlocking { b.habits.presence(water, LocalDate(2026, 10, 14)) }.daysThisMonth)
        } finally {
            w.close()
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
