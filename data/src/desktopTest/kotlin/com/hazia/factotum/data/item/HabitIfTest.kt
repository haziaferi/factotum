package com.hazia.factotum.data.item

import androidx.room.useWriterConnection
import androidx.room.execSQL
import com.hazia.factotum.core.habit.Connective
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.habit.EnergyFilter
import com.hazia.factotum.core.habit.HabitTimes
import com.hazia.factotum.core.habit.RoutineWindow
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.isConstraintViolation
import com.hazia.factotum.data.sync.FolderLayout
import com.hazia.factotum.data.sync.RecordCodec
import com.hazia.factotum.data.sync.RowRecord
import com.hazia.factotum.data.sync.World
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/** The habit data the Habits screen needs (track A step 6): ifs and routines, energy, the filter, several "at" times. */
class HabitIfTest {

    @get:Rule val tmp = TemporaryFolder()

    private val worlds = mutableListOf<World>()

    @After fun close() = worlds.forEach { it.close() }

    private fun world() = World(tmp.root, 1).also { worlds += it }

    private val start = LocalDate(2026, 10, 5)
    private val weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
    private val waking = IfChoice.New(Connective.AFTER, "waking")

    private fun World.Device.habit(
        title: String, takes: IfChoice? = null, times: HabitTimes? = null, energy: Energy = Energy.DEFAULT, yes: Boolean = false,
    ): String {
        val (at, rule) = times?.schedule() ?: (null to null)
        val write: suspend (LeaveConsent?) -> String = { habits.create(title, start, at = at, recurrence = rule, energy = energy, takes = takes, consent = it) }
        return if (yes) saidYes(write) else runBlocking { write(null) }
    }

    /** Writes, and when the app asks (SPEC:R242) answers yes with the consent it gave and writes again. */
    private fun <T> saidYes(write: suspend (LeaveConsent?) -> T): T = runBlocking {
        try { write(null) } catch (asked: StepsWouldLeave) { write(asked.consent) }
    }

    private fun World.Device.ifs() = runBlocking { habits.ifs() }

    private fun World.Device.times(id: String) = runBlocking { habits.timesOf(id) }

    private fun daily(vararg at: LocalTime) = HabitTimes(HabitTimes.EVERY_DAY, at.toList())

    private fun shownOf(times: HabitTimes) = times.schedule().let { (at, rule) -> ScheduleShown(at, rule) }

    /** Morning, every day from 07:30 to 08:30. */
    private val morningWindow = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(7, 30), LocalTime(8, 30))

    /** SPEC:R221: a habit's new words make an if; two habits share one only when the second takes it from the list. */
    @Test
    fun anIfIsSharedOnlyWhenTakenFromTheList() {
        val a = world().Device("A")
        val bed = a.habit("Make the bed", waking)
        val face = a.habit("Wash face", waking)
        assertEquals(2, a.ifs().size, "the same words typed again make a new if")
        assertTrue(a.ifs().none { it.isRoutine })

        val first = a.ifs().single { it.steps.single().habitId == bed }
        val teeth = a.habit("Brush teeth", IfChoice.Existing(first.id))
        val routine = a.ifs().single { it.id == first.id }
        assertEquals(listOf(bed, teeth), routine.steps.map { it.habitId }, "a step taking an if goes after its last step")
        assertTrue(routine.isRoutine)
        assertEquals(Connective.AFTER to "waking", routine.connective to routine.premise)
        assertEquals(listOf(face), a.ifs().single { it.id != first.id }.steps.map { it.habitId })
    }

    /**
     * SPEC:R221: a step keeps its own days and times, joining, changed on the Habits screen or as an
     * item, back from the Trash, and leaving; a routine's window is its own, given when it is made or later.
     */
    @Test
    fun aStepKeepsItsOwnTimesInItsRoutine() {
        val a = world().Device("A")
        val bed = a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", "Morning", morningWindow), daily(LocalTime(7, 30)))
        val routine = a.ifs().single()
        assertEquals(morningWindow, routine.window)
        val meds = a.habit("Take meds", IfChoice.Existing(routine.id), daily(LocalTime(8, 0)))
        val teeth = a.habit("Brush teeth", IfChoice.Existing(routine.id))
        assertEquals(listOf(daily(LocalTime(7, 30)), daily(LocalTime(8, 0)), null), listOf(bed, meds, teeth).map { a.times(it) })

        runBlocking { a.habits.setTimes(meds, daily(LocalTime(8, 15))) }
        val (_, weekly) = HabitTimes(weekdays, emptyList()).schedule()
        runBlocking { a.items.setRecurrence(teeth, weekly) }
        runBlocking { a.items.reschedule(bed, start, at = LocalTime(7, 45)) }
        assertEquals(
            listOf(daily(LocalTime(7, 45)), daily(LocalTime(8, 15)), HabitTimes(weekdays, emptyList())),
            listOf(bed, meds, teeth).map { a.times(it) }, "each change is that step's alone",
        )

        runBlocking { a.items.delete(meds); a.habits.setWindow(routine.id, RoutineWindow(weekdays, LocalTime(7, 0), LocalTime(9, 0))); a.items.restore(meds) }
        assertEquals(daily(LocalTime(8, 15)), a.times(meds), "a step back from the Trash keeps its own")
        runBlocking { a.habits.setIf(meds, null) }
        assertEquals(daily(LocalTime(8, 15)), a.times(meds), "and so does one leaving its routine")
        assertEquals(listOf(bed, teeth), a.ifs().single().steps.map { it.habitId })
        assertEquals(RoutineWindow(weekdays, LocalTime(7, 0), LocalTime(9, 0)), a.ifs().single().window)
        runBlocking { a.habits.setWindow(routine.id, null) }
        assertEquals(null, a.ifs().single().window, "a routine can have no window")
    }

    /** SPEC:R221: a routine holds a step's occurrences that fall in its window; one outside stands alone. */
    @Test
    fun aWindowHoldsTheOccurrencesThatFallInIt() {
        val pill = daily(LocalTime(8, 0), LocalTime(20, 0)).schedule()
        assertTrue(morningWindow.contains(DayOfWeek.MONDAY, LocalTime(8, 0)))
        assertFalse(morningWindow.contains(DayOfWeek.MONDAY, LocalTime(20, 0)), "the 20:00 dose stands alone")
        assertFalse(morningWindow.contains(DayOfWeek.MONDAY, LocalTime(8, 30)), "the window ends at its end")
        assertTrue(morningWindow.contains(DayOfWeek.MONDAY, null), "an untimed step runs in it")
        assertFalse(morningWindow.missedBy(pill.first, pill.second))

        val late = RoutineWindow(setOf(DayOfWeek.FRIDAY), LocalTime(22, 0), LocalTime(1, 0))
        assertTrue(late.contains(DayOfWeek.SATURDAY, LocalTime(0, 30)), "past midnight belongs to the day it started")
        assertFalse(late.contains(DayOfWeek.FRIDAY, LocalTime(0, 30)))
        val weekend = HabitTimes(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), listOf(LocalTime(23, 0))).schedule()
        assertTrue(late.missedBy(weekend.first, weekend.second), "no day in common")
        val planned = Recurrence.Planned(2, Recurrence.Planned.Per.WEEK, HabitTimes.EVERY_DAY, emptyList())
        assertFalse(late.missedBy(null, planned), "a rule that cannot be told is never asked about")
    }

    /**
     * SPEC:R242: joining with every occurrence outside the window asks, showing the habit's whole
     * schedule and the window; without a yes nothing is written, and a yes holds only for what it was shown.
     */
    @Test
    fun joiningARoutineThatWouldNeverHoldTheHabitAsks() {
        val a = world().Device("A")
        a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", window = morningWindow), daily(LocalTime(7, 30)))
        val routine = a.ifs().single().id
        val pill = a.habit("Take pill", IfChoice.Existing(routine), daily(LocalTime(8, 0), LocalTime(20, 0)))
        val stretch = a.habit("Stretch", IfChoice.Existing(routine))
        assertEquals(daily(LocalTime(8, 0), LocalTime(20, 0)), a.times(pill), "a habit the window holds once joins without a question, keeping both doses")

        val run = a.habit("Run", times = daily(LocalTime(18, 0)))
        val asked = assertFailsWith<StepsWouldLeave> { runBlocking { a.habits.setIf(run, IfChoice.Existing(routine)) } }
        assertEquals(mapOf(run to shownOf(daily(LocalTime(18, 0)))), asked.leaving, "the question shows the habit's schedule")
        assertEquals(morningWindow, asked.window, "beside the window")
        assertEquals(null, runBlocking { a.db.itemDao().items(listOf(run)) }.single().ifId, "and nothing is written")
        assertFailsWith<StepsWouldLeave> { a.habit("Vitamins", IfChoice.Existing(routine), daily(LocalTime(19, 0))) }
        assertTrue(runBlocking { a.db.itemDao().liveHabits() }.none { it.title == "Vitamins" }, "a refused habit is not made")
        assertTrue(runBlocking { a.db.trackerDao().allTrackers() }.none { it.name == "Vitamins" }, "nor the tracker made in its write")

        runBlocking { a.habits.setTimes(run, daily(LocalTime(18, 30))) }
        val stale = assertFailsWith<StepsWouldLeave>("a yes to other times, as a sync can leave, is asked again") {
            runBlocking { a.habits.setIf(run, IfChoice.Existing(routine), asked.consent) }
        }
        runBlocking { a.habits.setIf(run, IfChoice.Existing(routine), stale.consent) }
        assertEquals(daily(LocalTime(18, 30)), a.times(run), "on a yes it joins with its own times")
        assertEquals(listOf(pill, stretch, run), a.ifs().single().steps.map { it.habitId }.drop(1))
        a.habit("Walk", IfChoice.Existing(routine), daily(LocalTime(21, 0)), yes = true)
    }

    /** SPEC:R242: the question shows a habit's whole schedule, its end included. */
    @Test
    fun theQuestionShowsAnEndingSchedule() {
        val a = world().Device("A")
        a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", window = morningWindow), daily(LocalTime(7, 30)))
        val routine = a.ifs().single().id
        val course = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY;UNTIL=20261012")))
        val antibiotic = runBlocking { a.habits.create("Antibiotic", start, at = LocalTime(20, 0), recurrence = course) }
        val asked = assertFailsWith<StepsWouldLeave> { runBlocking { a.habits.setIf(antibiotic, IfChoice.Existing(routine)) } }
        assertEquals(ScheduleShown(LocalTime(20, 0), course), asked.leaving.getValue(antibiotic))
    }

    /**
     * SPEC:R242: moving a routine keeps its steps' clock times; a move, a shorter window, or a step's
     * new time that would leave a step it held with nothing inside asks first, and nothing is written unasked.
     */
    @Test
    fun aRoutineChangeAsksBeforeAStepItHeldFallsOutside() {
        val a = world().Device("A")
        val bed = a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", window = morningWindow))
        val routine = a.ifs().single().id
        val meds = a.habit("Take meds", IfChoice.Existing(routine), daily(LocalTime(8, 0)))

        runBlocking { a.habits.setWindow(routine, RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(7, 45), LocalTime(8, 45))) }
        assertEquals(daily(LocalTime(8, 0)), a.times(meds), "a move keeps a step's clock time")
        val later = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(8, 15), LocalTime(9, 0))
        val asked = assertFailsWith<StepsWouldLeave> { runBlocking { a.habits.setWindow(routine, later) } }
        assertEquals(setOf(meds), asked.leaving.keys, "only the step the window would miss; an untimed one never")
        assertEquals(LocalTime(7, 45), a.ifs().single().window?.start, "nothing is written unasked")
        runBlocking { a.habits.setWindow(routine, later, asked.consent) }
        assertEquals(later, a.ifs().single().window)
        assertEquals(listOf(null, daily(LocalTime(8, 0))), listOf(bed, meds).map { a.times(it) })

        runBlocking { a.habits.setTimes(meds, daily(LocalTime(10, 0))) }
        assertEquals(daily(LocalTime(10, 0)), a.times(meds), "a step already outside moves without a question")
        runBlocking { a.habits.setTimes(meds, daily(LocalTime(8, 30))) }
        assertFailsWith<StepsWouldLeave>("a step's new time outside asks") { runBlocking { a.habits.setTimes(meds, daily(LocalTime(10, 0))) } }
        assertFailsWith<StepsWouldLeave>("from the item's own When sheet too") { runBlocking { a.items.reschedule(meds, start, at = LocalTime(10, 0)) } }
        assertEquals(daily(LocalTime(8, 30)), a.times(meds))
        saidYes { a.items.reschedule(meds, start, at = LocalTime(10, 0), consent = it) }
        assertEquals(daily(LocalTime(10, 0)), a.times(meds))
        val wider = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(7, 0), LocalTime(9, 30))
        runBlocking { a.habits.setWindow(routine, wider) }
        assertEquals(wider, a.ifs().single().window, "a window that never held meds at 10:00 moves without asking about it")
    }

    /** SPEC:R221: deleting forever the last habit naming an if, alone or with its tracker, deletes the if forever too, and the purge travels. */
    @Test
    fun anIfGoesForeverWithTheLastHabitNamingIt() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val bed = a.habit("Make the bed", waking)
        val id = a.ifs().single().id
        val face = a.habit("Wash face", IfChoice.Existing(id))
        val floss = a.habit("Floss", IfChoice.New(Connective.BEFORE, "bed"))
        val alone = a.ifs().single { it.id != id }.id
        val flossTracker = requireNotNull(runBlocking { a.db.itemDao().items(listOf(floss)) }.single().trackerId)
        a.export()
        w.syncthing.session("A", "B")
        b.import()
        fun World.Device.hasIf(ifId: String) = runBlocking { db.itemDao().ifs(listOf(ifId)) }.isNotEmpty()

        runBlocking { a.items.delete(face); a.items.delete(bed); a.items.purge(bed) }
        assertTrue(a.hasIf(id), "a habit in the Trash still names it")
        runBlocking { a.items.purge(face); a.trackers.delete(flossTracker); a.trackers.purge(flossTracker) }
        assertFalse(a.hasIf(id))
        assertFalse(a.hasIf(alone))
        assertEquals(setOf(id, alone), runBlocking { a.db.syncDao().purges(listOf(id, alone)) }.map { it.id }.toSet())

        a.export()
        w.syncthing.session("A", "B")
        b.import()
        assertFalse(b.hasIf(id))
        assertFalse(b.hasIf(alone))
    }

    /** SPEC:R221: an if with no live habit is not offered, and kept, so a habit restored from the Trash finds it again. */
    @Test
    fun anIfNoLiveHabitNamesIsKeptForAHabitRestored() {
        val a = world().Device("A")
        val bed = a.habit("Make the bed", waking)
        val id = a.ifs().single().id
        runBlocking { a.items.delete(bed) }
        assertTrue(a.ifs().isEmpty())
        assertEquals(1, runBlocking { a.db.itemDao().ifs(listOf(id)) }.size)
        runBlocking { a.items.restore(bed) }
        assertEquals(listOf(bed), a.ifs().single { it.id == id }.steps.map { it.habitId })
    }

    /** SPEC:R221: an if's words and a routine's name are one row, changed for every habit naming it. */
    @Test
    fun anIfsWordsAndNameChangeForEveryStep() {
        val a = world().Device("A")
        a.habit("Make the bed", waking)
        val id = a.ifs().single().id
        a.habit("Brush teeth", IfChoice.Existing(id))
        runBlocking {
            a.habits.rewordIf(id, Connective.WHEN, "  I get up ")
            a.habits.nameIf(id, " Morning routine ")
        }
        val routine = a.ifs().single()
        assertEquals(Triple(Connective.WHEN, "I get up", "Morning routine"), Triple(routine.connective, routine.premise, routine.name))
        runBlocking { a.habits.nameIf(id, "  ") }
        assertEquals(null, a.ifs().single().name)
        assertFailsWith<IllegalArgumentException> { runBlocking { a.habits.rewordIf(id, Connective.IF, " ") } }
        assertFailsWith<IllegalArgumentException> { a.habit("Floss", IfChoice.New(Connective.IF, "")) }
    }

    /** SPEC:R221, R222: an if, its steps and their energy reach a peer, and a line from before them leaves them as they are. */
    @Test
    fun ifsAndEnergyReachAPeerAndAnOlderLineLeavesThem() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val bed = a.habit("Make the bed", waking, energy = Energy.LOW)
        val id = a.ifs().single().id
        a.habit("Brush teeth", IfChoice.Existing(id), energy = Energy.HIGH)
        runBlocking { a.habits.nameIf(id, "Morning routine"); a.habits.setWindow(id, morningWindow) }
        a.export()
        w.syncthing.session("A", "B")
        b.import()
        assertEquals(a.ifs(), b.ifs())
        assertEquals(Energy.LOW, runBlocking { b.habits.energyOf(bed) })

        // A version from before ifs and energy writes the habit with neither group, later than both.
        val old = a.rows().getValue(bed).let { r -> r.copy(groups = r.groups - IF - ENERGY) }
        val later = old.groups.getValue(DETAILS).copy(stamp = Stamp(old.newest.hlc + 1_000, "X"))
        val line = RowRecord(old.copy(groups = old.groups + (DETAILS to later)))
        w.syncthing.folder("B").replace(FolderLayout.segment("X", 0), "${RecordCodec.encode(line)}\n".encodeToByteArray())
        b.import()
        assertEquals(a.ifs(), b.ifs())
        assertEquals(Energy.LOW, runBlocking { b.habits.energyOf(bed) })
    }

    /** SPEC:R222: a habit is Mid unless set, one from before energy reads as Mid, and only a habit takes an energy or an if. */
    @Test
    fun aHabitIsMidUnlessSetAndOnlyAHabitTakesEnergyOrAnIf() {
        val a = world().Device("A")
        val bed = a.habit("Make the bed")
        assertEquals(Energy.MID, runBlocking { a.habits.energyOf(bed) })
        runBlocking { a.habits.setEnergy(bed, Energy.LOW) }
        assertEquals(Energy.LOW, runBlocking { a.habits.energyOf(bed) })
        sql(a, "UPDATE item SET energy = NULL, energy_hlc = NULL, energy_device = NULL WHERE id = '$bed'")
        assertEquals(Energy.MID, runBlocking { a.habits.energyOf(bed) })

        val task = a.create()
        refused(a, "UPDATE item SET energy = 'LOW', energy_hlc = 1, energy_device = 'A' WHERE id = '$task'")
        refused(a, "UPDATE item SET if_id = 'x', if_hlc = 1, if_device = 'A' WHERE id = '$task'")
        refused(a, "UPDATE item SET energy = 'LOUD', energy_hlc = 1, energy_device = 'A' WHERE id = '$bed'")
        refused(a, "INSERT INTO habit_if (id, connective, premise, name, hlc, device) VALUES ('i1', 'UNLESS', 'waking', NULL, 1, 'A')")
        refused(a, "INSERT INTO habit_if (id, connective, premise, name, hlc, device) VALUES ('i2', 'AFTER', '  ', NULL, 1, 'A')")
        refused(a, "INSERT INTO habit_if (id, connective, premise, hlc, device, days, window_start, window_end) VALUES ('i3', 'AFTER', 'waking', 1, 'A', 127, '08:00', '08:00')")
        refused(a, "INSERT INTO habit_if (id, connective, premise, hlc, device, days, window_start, window_end) VALUES ('i4', 'AFTER', 'waking', 1, 'A', 0, '07:30', '08:30')")
        refused(a, "INSERT INTO habit_if (id, connective, premise, hlc, device, days, window_start, window_end) VALUES ('i5', 'AFTER', 'waking', 1, 'A', 127, '25:00', '08:30')")
        refused(a, "INSERT INTO habit_if (id, connective, premise, hlc, device, days, window_start, window_end) VALUES ('i6', 'AFTER', 'waking', 1, 'A', 127, '07:30', NULL)")
        sql(a, "INSERT INTO habit_if (id, connective, premise, hlc, device, days, window_start, window_end) VALUES ('i7', 'AFTER', 'waking', 1, 'A', 31, '22:00', '01:00')")
    }

    /** SPEC:R223: the filter is one setting for the person on every device, High again the next personal day; a routine counts the steps it shows. */
    @Test
    fun theEnergyFilterFollowsThePersonAndIsHighTheNextDay() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val today = LocalDate(2026, 12, 3)
        runBlocking { a.settings.set(Settings.HABIT_ENERGY_FILTER, EnergyFilter.set(Energy.LOW, today)) }
        a.export()
        w.syncthing.session("A", "B")
        b.import()
        val filter = runBlocking { b.settings.get(Settings.HABIT_ENERGY_FILTER) }
        assertEquals(Energy.LOW, filter.on(today))
        assertEquals(Energy.HIGH, filter.on(LocalDate(2026, 12, 4)))

        a.habit("Make the bed", waking, energy = Energy.LOW)
        val id = a.ifs().single().id
        a.habit("Wash face", IfChoice.Existing(id), energy = Energy.MID)
        a.habit("Shower", IfChoice.Existing(id), energy = Energy.HIGH)
        val routine = a.ifs().single()
        assertEquals(listOf(1, 2, 3), listOf(Energy.LOW, Energy.MID, Energy.HIGH).map { routine.shown(it).size })
    }

    /** SPEC:R224: several "at" times are an occurrence each, Logged on its own. */
    @Test
    fun aHabitWithSeveralTimesHasAnOccurrenceAtEachLoggedOnItsOwn() {
        val a = world().Device("A")
        val times = HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(8, 0), LocalTime(20, 0)))
        val meds = a.habit("Take meds", times = times)
        assertEquals(times, a.times(meds))
        val day = LocalDateTime(2026, 10, 6, 0, 0)
        val next = LocalDateTime(2026, 10, 7, 0, 0)
        val occurrences = runBlocking { a.occurrences.occurrences(meds, day, next) }
        assertEquals(listOf(LocalDateTime(2026, 10, 6, 8, 0), LocalDateTime(2026, 10, 6, 20, 0)), occurrences.map { it.at })

        runBlocking { a.habits.log(meds, LocalDateTime(2026, 10, 6, 8, 5), occurrence = occurrences.first().at) }
        val habit = runBlocking { a.db.itemDao().items(listOf(meds)) }.single()
        val state = runBlocking {
            habitStates(a.db.trackerDao(), listOf(HabitRef(meds, requireNotNull(habit.trackerId), null, null)), LocalTime(0, 0), day, next)
        }.getValue(meds)
        assertEquals(listOf(LocalDateTime(2026, 10, 6, 20, 0)), state.unlogged(occurrences) { true }.map { it.at })
    }

    private fun sql(d: World.Device, statement: String) = runBlocking { d.db.useWriterConnection { it.execSQL(statement) } }

    private fun refused(d: World.Device, statement: String) {
        try {
            sql(d, statement)
        } catch (e: Exception) {
            if (isConstraintViolation(e)) return
            throw e
        }
        fail("not refused: $statement")
    }
}
