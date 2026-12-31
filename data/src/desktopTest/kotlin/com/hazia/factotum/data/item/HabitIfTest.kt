package com.hazia.factotum.data.item

import androidx.room.useWriterConnection
import androidx.room.execSQL
import androidx.sqlite.execSQL
import com.hazia.factotum.core.habit.Connective
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.habit.EnergyFilter
import com.hazia.factotum.core.habit.HabitTimes
import com.hazia.factotum.core.habit.RoutineWindow
import com.hazia.factotum.core.habit.StepTiming
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.RollUnit
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.createAtVersion
import com.hazia.factotum.data.isConstraintViolation
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.sync.FolderLayout
import com.hazia.factotum.data.sync.RecordCodec
import com.hazia.factotum.data.sync.RowRecord
import com.hazia.factotum.data.sync.World
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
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
    private val everyDay = HabitTimes(HabitTimes.EVERY_DAY, emptyList())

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

    private fun World.Device.ifs(on: LocalDate? = null) = runBlocking { habits.ifs(on) }

    private fun World.Device.routinesOf(habit: String) = runBlocking { db.itemDao().routinesOf(habit) }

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
        runBlocking { a.habits.leave(meds, routine.id) }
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
        val planned = Recurrence.Planned(2, Recurrence.Planned.Per.WEEK, setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), emptyList())
        val monday = RoutineWindow(setOf(DayOfWeek.MONDAY), LocalTime(7, 30), LocalTime(8, 30))
        assertTrue(monday.missedBy(null, planned), "a planned habit's days are read")
        assertFalse(late.missedBy(null, planned), "Friday's run reaches into Saturday")
        assertFalse(monday.missedBy(null, planned.copy(days = setOf(DayOfWeek.MONDAY))))
        val random = Recurrence.RandomWindow(setOf(DayOfWeek.FRIDAY), LocalTime(18, 0), LocalTime(21, 0))
        assertTrue(late.missedBy(null, random), "a random habit's window is read")
        assertFalse(late.missedBy(null, random.copy(end = LocalTime(22, 30))))
        assertFalse(morningWindow.missedBy(null, Recurrence.Rolling(2, RollUnit.DAY)), "an untimed roll can land on any day")
        val nth = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=MONTHLY;BYDAY=1SA")))
        assertFalse(late.missedBy(LocalTime(9, 0), nth), "a rule that cannot be told is never asked about")

        fun rule(text: String) = Recurrence.Rule(requireNotNull(RRule.parse(text)))
        assertTrue(morningWindow.missedBy(LocalTime(8, 45), rule("FREQ=DAILY;BYHOUR=8")), "its hour at the start's minute: 08:45")
        assertFalse(morningWindow.missedBy(LocalTime(7, 45), rule("FREQ=DAILY;BYHOUR=7")), "07:45, inside")
        assertTrue(morningWindow.missedBy(LocalTime(9, 10), rule("FREQ=DAILY;BYMINUTE=0")), "its minute at the start's hour: 09:00")
        assertFalse(morningWindow.missedBy(LocalTime(8, 10), rule("FREQ=DAILY;BYMINUTE=0")), "08:00, inside")
        assertFalse(monday.missedBy(LocalTime(20, 0), rule("FREQ=MINUTELY;INTERVAL=30;BYDAY=MO")), "a rule repeating within the day is not read")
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
        val asked = assertFailsWith<StepsWouldLeave> { runBlocking { a.habits.join(run, IfChoice.Existing(routine)) } }
        assertEquals(listOf(Leaving(routine, run, shownOf(daily(LocalTime(18, 0))), morningWindow)), asked.leaving, "the question shows the habit's schedule beside the window")
        assertEquals(
            "18:00 every day falls outside \u201cMorning routine\u201d (07:30 to 08:30), so it would not show in that routine's run.",
            asked.leaving.single().question("Morning routine", start).sentence, "both times, as the owner asked (SPEC:R242)",
        )
        assertEquals(emptyList(), a.routinesOf(run), "and nothing is written")
        assertFailsWith<StepsWouldLeave> { a.habit("Vitamins", IfChoice.Existing(routine), daily(LocalTime(19, 0))) }
        assertTrue(runBlocking { a.db.itemDao().liveHabits() }.none { it.title == "Vitamins" }, "a refused habit is not made")
        assertTrue(runBlocking { a.db.trackerDao().allTrackers() }.none { it.name == "Vitamins" }, "nor the tracker made in its write")

        runBlocking { a.habits.setTimes(run, daily(LocalTime(18, 30))) }
        val stale = assertFailsWith<StepsWouldLeave>("a yes to other times, as a sync can leave, is asked again") {
            runBlocking { a.habits.join(run, IfChoice.Existing(routine), asked.consent) }
        }
        runBlocking { a.habits.join(run, IfChoice.Existing(routine), stale.consent) }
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
        val asked = assertFailsWith<StepsWouldLeave> { runBlocking { a.habits.join(antibiotic, IfChoice.Existing(routine)) } }
        assertEquals(ScheduleShown(LocalTime(20, 0), course), asked.leaving.single { it.habitId == antibiotic }.schedule)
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
        assertEquals(listOf(meds), asked.leaving.map { it.habitId }, "only the step the window would miss; an untimed one, on the same days, never")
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
        assertEquals(emptyList(), runBlocking { a.db.itemDao().stepsOf(listOf(bed, face, floss)) }, "and every step row of theirs")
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

    private fun World.meet(a: World.Device, b: World.Device) {
        syncthing.now += 60_000
        settle(listOf(a, b))
        syncthing.now += 60_000
    }

    /**
     * SPEC:R221: an if every habit has left is offered as empty, last, with its words, name and window, until a habit joins
     * it or the person deletes it, forever and on every device; one a habit is a step of, in the Trash too, is not deleted.
     */
    @Test
    fun anEmptyIfStaysUntilAHabitJoinsItOrThePersonDeletesIt_SPEC_R221() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val bed = a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", "Morning", morningWindow), everyDay)
        val morning = a.ifs().single().id
        val read = a.habit("Read", IfChoice.New(Connective.BEFORE, "sleep"))
        assertFalse(runBlocking { a.habits.deleteIf(morning) }, "a habit is its step")

        runBlocking { a.habits.leave(bed, morning) }
        assertEquals(listOf(listOf(read), emptyList()), a.ifs().map { f -> f.steps.map { it.habitId } }, "the empty one comes last")
        val empty = a.ifs().last()
        assertTrue(empty.isEmpty)
        assertEquals(Triple("Morning", Connective.AFTER to "waking", morningWindow), Triple(empty.name, empty.connective to empty.premise, empty.window))
        val face = a.habit("Wash face", IfChoice.Existing(morning), everyDay)
        assertEquals(listOf(face), a.ifs().single { it.id == morning }.steps.map { it.habitId })

        runBlocking { a.items.delete(face) }
        assertTrue(a.ifs().none { it.id == morning }, "its only step is in the Trash")
        assertFalse(runBlocking { a.habits.deleteIf(morning) })
        runBlocking { a.items.restore(face); a.habits.leave(face, morning) }
        w.meet(a, b)
        assertEquals(morning, b.ifs().single { it.isEmpty }.id)

        assertTrue(runBlocking { a.habits.deleteIf(morning) })
        assertFalse(runBlocking { a.habits.deleteIf(morning) }, "gone already")
        w.meet(a, b)
        for (d in listOf(a, b)) {
            assertEquals(listOf(read), d.ifs().single().steps.map { it.habitId }, d.name)
            assertEquals(emptyList(), runBlocking { d.db.itemDao().ifs(listOf(morning)) }, d.name)
            assertEquals(emptyList(), runBlocking { d.db.itemDao().stepsIn(listOf(morning)) }, "its step rows go with it, on ${d.name}")
            assertEquals(3, runBlocking { d.db.itemDao().liveHabits() }.size, "and no habit does, on ${d.name}")
        }
    }

    /** SPEC:R221: a habit that joined an empty if on a device apart from the one that deleted it stands alone, its days and times its own. */
    @Test
    fun aHabitJoiningAnIfDeletedOnADeviceApartStandsAlone_SPEC_R221() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val bed = a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", "Morning", morningWindow), daily(LocalTime(7, 45)))
        val morning = a.ifs().single().id
        runBlocking { a.habits.leave(bed, morning) }
        w.meet(a, b)

        assertTrue(runBlocking { a.habits.deleteIf(morning) })
        w.syncthing.now += 60_000
        val meds = b.habit("Take meds", IfChoice.Existing(morning), daily(LocalTime(8, 0)))
        runBlocking { b.habits.join(bed, IfChoice.Existing(morning)) }
        w.meet(a, b)

        for (d in listOf(a, b)) {
            assertEquals(emptyList(), d.ifs(), d.name)
            assertEquals(listOf(daily(LocalTime(7, 45)), daily(LocalTime(8, 0))), listOf(bed, meds).map { d.times(it) }, d.name)
            val planned = runBlocking { d.habits.planWeek(LocalDate(2026, 10, 6)) }.days.first().let { it.outside + it.anyTime + it.blocks.flatMap { p -> p.timed } }
            assertEquals(setOf(bed, meds), planned.map { it.itemId }.toSet(), "no routine holds them, on ${d.name}")
        }
    }

    /**
     * SPEC:R221: a habit that went forever with its tracker leaves no purge of its own, so an if it joined on a device apart
     * holds a step row naming a habit no device has; the if is empty on both, and the person can delete it.
     */
    @Test
    fun anIfWhoseHabitWentWithItsTrackerOnADeviceApartIsEmpty_SPEC_R221() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val bed = a.habit("Make the bed", waking)
        val tracker = requireNotNull(runBlocking { a.db.itemDao().items(listOf(bed)) }.single().trackerId)
        w.meet(a, b)

        runBlocking { a.trackers.delete(tracker); a.trackers.purge(tracker) }
        w.syncthing.now += 60_000
        runBlocking { b.habits.join(bed, IfChoice.New(Connective.AFTER, "lunch")) }
        w.meet(a, b)

        for (d in listOf(a, b)) {
            val left = d.ifs().single()
            assertEquals("lunch" to true, left.premise to left.isEmpty, d.name)
            assertEquals(listOf(bed), runBlocking { d.db.itemDao().stepsIn(listOf(left.id)) }.map { it.habitId }, "its step row is on ${d.name}")
            assertEquals(emptyList(), runBlocking { d.db.itemDao().items(listOf(bed)) }, "and the habit is not")
        }
        assertTrue(runBlocking { a.habits.deleteIf(a.ifs().single().id) })
        w.meet(a, b)
        for (d in listOf(a, b)) assertEquals(emptyList(), d.ifs(), d.name)
    }

    /** SPEC:R221, R243: an empty routine takes no time from the others, and a habit joins it only while its window is free. */
    @Test
    fun anEmptyRoutineTakesNoTimeAndIsJoinedOnlyWhileItsWindowIsFree_SPEC_R221() {
        val a = world().Device("A")
        val bed = a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", "Morning", morningWindow))
        val morning = a.ifs().single().id
        runBlocking { a.habits.leave(bed, morning) }
        a.habit("Eat", IfChoice.New(Connective.AFTER, "breakfast", window = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(8, 0), LocalTime(9, 0))))
        val eating = a.ifs().single { !it.isEmpty }.id
        assertTrue(a.ifs().all { it.overlaps.isEmpty() })

        val refused = assertFailsWith<RoutinesOverlap> { runBlocking { a.habits.join(bed, IfChoice.Existing(morning)) } }
        assertEquals(listOf(eating), refused.others)
        assertTrue(a.ifs().single { it.id == morning }.isEmpty)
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

    /**
     * SPEC:R221, R223: a habit is a step of several routines, each occurrence going to the routine whose
     * window holds it; a day's run counts the steps it holds, and the planner leaves those to the routines.
     */
    @Test
    fun aHabitIsAStepOfSeveralRoutinesEachHoldingItsOwnOccurrences() {
        val a = world().Device("A")
        val evening = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(20, 30), LocalTime(21, 30))
        val bed = a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", "Morning", morningWindow), everyDay)
        val morning = a.ifs().single().id
        val read = a.habit("Read", IfChoice.New(Connective.BEFORE, "sleep", "Evening", evening), everyDay)
        val night = a.ifs().single { it.id != morning }.id
        val drops = a.habit("Eye drops", IfChoice.Existing(morning), daily(LocalTime(8, 0), LocalTime(21, 0)))
        runBlocking { a.habits.join(drops, IfChoice.Existing(night)) }
        assertEquals(setOf(morning, night), a.routinesOf(drops).toSet(), "the same habit, not a copy")

        val day = LocalDate(2026, 10, 6)
        val today = a.ifs(day).associateBy { it.id }
        assertEquals(listOf(bed, drops), today.getValue(morning).today?.map { it.habitId })
        assertEquals(listOf(read, drops), today.getValue(night).today?.map { it.habitId }, "an untimed step goes to the earlier routine only")
        assertEquals(2, today.getValue(night).shown(Energy.HIGH).size, "the count is the day's run")
        assertTrue(today.values.all { it.outside.isEmpty() && it.overlaps.isEmpty() })
        val plan = runBlocking { a.habits.planWeek(day) }
        val placed = plan.days.flatMap { d -> d.blocks.flatMap { it.timed + it.flexible } + d.outside + d.anyTime }.map { it.itemId }
        assertTrue(listOf(bed, read, drops).none { it in placed }, "the routines hold them, not the planner")

        runBlocking { a.habits.leave(drops, night) }
        assertEquals(listOf(morning), a.routinesOf(drops))
        assertEquals(listOf(read), a.ifs(day).single { it.id == night }.today?.map { it.habitId })
        val left = runBlocking { a.habits.planWeek(day) }.days.flatMap { d -> d.blocks.flatMap { it.timed + it.flexible } + d.outside + d.anyTime }
        assertEquals(List(7) { LocalTime(21, 0) }, left.filter { it.itemId == drops }.map { it.occurrence.at.time }, "the dose no routine holds is planned")
        runBlocking { a.habits.join(drops, IfChoice.Existing(night)) }
        assertEquals(listOf(read, drops), a.ifs().single { it.id == night }.steps.map { it.habitId }, "it joins again, last")
    }

    /** SPEC:R232, R223: a run past midnight is the day it starts on, and holds the next morning's step up to its end. */
    @Test
    fun aRunPastMidnightHoldsTheNextMorningsStep() {
        val a = world().Device("A")
        val late = RoutineWindow(setOf(DayOfWeek.FRIDAY), LocalTime(22, 0), LocalTime(1, 0))
        val read = a.habit("Read", IfChoice.New(Connective.BEFORE, "sleep", "Late", late), daily(LocalTime(22, 30)))
        val pill = a.habit("Night pill", IfChoice.Existing(a.ifs().single().id), daily(LocalTime(0, 30)))
        val friday = LocalDate(2026, 10, 9)
        assertEquals(listOf(read, pill), a.ifs(friday).single().today?.map { it.habitId })
        assertEquals(emptyList(), a.ifs(friday.plus(1, DateTimeUnit.DAY)).single().today, "Saturday has no run")
        assertEquals(emptyList(), a.ifs(LocalDate(2026, 10, 8)).single().today, "nor Thursday, whose 00:30 is before Friday's start")
    }

    /** SPEC:R243: two routines never share time: a window that would is refused; all-day routines share a day only with each other. */
    @Test
    fun routinesNeverShareTime() {
        val a = world().Device("A")
        a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", "Morning", morningWindow))
        val morning = a.ifs().single().id
        val clash = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(8, 0), LocalTime(9, 0))
        val refused = assertFailsWith<RoutinesOverlap> { a.habit("Read", IfChoice.New(Connective.AFTER, "breakfast", window = clash)) }
        assertEquals(listOf(morning), refused.others)
        assertTrue(runBlocking { a.db.itemDao().liveHabits() }.none { it.title == "Read" }, "nothing is made")
        a.habit("Read", IfChoice.New(Connective.AFTER, "breakfast", window = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(8, 30), LocalTime(9, 0))))
        val breakfast = a.ifs().single { it.id != morning }.id
        assertFailsWith<RoutinesOverlap>("a move into another's time too") { runBlocking { a.habits.setWindow(breakfast, clash) } }
        a.habit("Clean", IfChoice.New(Connective.WHEN, "it is Saturday", "Clean", RoutineWindow(setOf(DayOfWeek.SATURDAY))))
        assertFailsWith<RoutinesOverlap>("two all-day routines on a shared day") {
            a.habit("Laundry", IfChoice.New(Connective.WHEN, "home", window = RoutineWindow(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))))
        }
        a.habit("Laundry", IfChoice.New(Connective.WHEN, "home", window = RoutineWindow(setOf(DayOfWeek.SUNDAY))))
        assertEquals(4, a.ifs().size)
        assertTrue(a.ifs().all { it.overlaps.isEmpty() }, "an all-day routine sits beside timed ones")

        val bed = runBlocking { a.db.itemDao().liveHabits() }.single { it.title == "Make the bed" }.id
        runBlocking { a.items.delete(bed); a.habits.setWindow(breakfast, clash) }
        runBlocking { a.items.restore(bed) }
        assertEquals(listOf(breakfast), a.ifs().single { it.id == morning }.overlaps, "a routine back from the Trash is kept, and flagged")
    }

    /** SPEC:R243: windows set on two devices apart that share time are both kept, each routine naming the other until one moves. */
    @Test
    fun windowsSetApartThatShareTimeAreFlagged() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", "Morning"))
        a.habit("Read", IfChoice.New(Connective.AFTER, "breakfast", "Reading"))
        val (first, second) = a.ifs().map { it.id }
        a.export()
        w.syncthing.session("A", "B")
        b.import()
        runBlocking { a.habits.setWindow(first, morningWindow); b.habits.setWindow(second, RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(8, 0), LocalTime(9, 0))) }
        a.export()
        b.export()
        w.syncthing.session("A", "B")
        a.import()
        b.import()
        for (d in listOf(a, b)) assertEquals(mapOf(first to listOf(second), second to listOf(first)), d.ifs().associate { it.id to it.overlaps }, d.name)
        runBlocking { a.habits.setWindow(second, RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(8, 30), LocalTime(9, 0))) }
        assertTrue(a.ifs().all { it.overlaps.isEmpty() })
    }

    /** SPEC:R221, R242, R243: a copy of a routine has its words, steps, order and timing at another window; a step the copy misses is copied only on a yes. */
    @Test
    fun aRoutineIsDuplicatedAtAnotherWindow() {
        val a = world().Device("A")
        val face = a.habit("Wash face", IfChoice.New(Connective.AFTER, "waking", "Care", morningWindow), everyDay)
        val morning = a.ifs().single().id
        val meds = a.habit("Take meds", IfChoice.Existing(morning), daily(LocalTime(8, 0)))
        runBlocking { a.habits.setTiming(morning, meds, StepTiming.IN_ORDER) }
        assertFailsWith<IllegalArgumentException>("a copy runs at another time") { runBlocking { a.habits.duplicate(morning, morningWindow) } }
        assertFailsWith<RoutinesOverlap> { runBlocking { a.habits.duplicate(morning, RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(8, 0), LocalTime(9, 0))) } }

        val evening = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(20, 0), LocalTime(21, 0))
        val asked = assertFailsWith<StepsWouldLeave> { runBlocking { a.habits.duplicate(morning, evening) } }
        assertEquals(listOf(Leaving(NEW_ROUTINE, meds, shownOf(daily(LocalTime(8, 0))), evening)), asked.leaving)
        assertEquals(1, a.ifs().size, "nothing is made unasked")
        val copy = saidYes { a.habits.duplicate(morning, evening, consent = it) }
        val made = a.ifs().single { it.id == copy }
        assertEquals(Triple("Care", Connective.AFTER, "waking"), Triple(made.name, made.connective, made.premise))
        assertEquals(listOf(face to StepTiming.IN_ORDER, meds to StepTiming.IN_ORDER), made.steps.map { it.habitId to it.timing })
        assertEquals(evening, made.window)
        assertEquals(listOf(meds), made.outside, "the dose the copy misses is marked")
        assertEquals(setOf(morning, copy), a.routinesOf(meds).toSet())
    }

    /** SPEC:R244, R95: a timed step comes up at its time unless switched to its turn, an untimed one in its turn; steps keep the order given. */
    @Test
    fun aStepsTimingAndPlaceAreItsRoutines() {
        val a = world().Device("A")
        val face = a.habit("Wash face", IfChoice.New(Connective.AFTER, "waking", window = morningWindow))
        val routine = a.ifs().single().id
        val meds = a.habit("Take meds", IfChoice.Existing(routine), daily(LocalTime(8, 0)))
        val teeth = a.habit("Brush teeth", IfChoice.Existing(routine))
        fun steps() = a.ifs().single().steps.map { it.habitId to it.timing }
        assertEquals(listOf(face to StepTiming.IN_ORDER, meds to StepTiming.AT_TIME, teeth to StepTiming.IN_ORDER), steps())
        runBlocking { a.habits.setTiming(routine, meds, StepTiming.IN_ORDER); a.habits.moveStep(routine, teeth, face) }
        assertEquals(listOf(teeth to StepTiming.IN_ORDER, face to StepTiming.IN_ORDER, meds to StepTiming.IN_ORDER), steps())
        runBlocking { a.habits.setTiming(routine, meds, null); a.habits.moveStep(routine, teeth, null) }
        assertEquals(listOf(face to StepTiming.IN_ORDER, meds to StepTiming.AT_TIME, teeth to StepTiming.IN_ORDER), steps())
        runBlocking { a.habits.moveStep(routine, teeth, meds) }
        assertEquals(listOf(face, teeth, meds), a.ifs().single().steps.map { it.habitId }, "between two steps")
        runBlocking { a.habits.leave(teeth, routine) }
        assertFailsWith<IllegalArgumentException>("a step that left takes no timing, as it takes no place") {
            runBlocking { a.habits.setTiming(routine, teeth, StepTiming.AT_TIME) }
        }

        val step = "INSERT INTO routine_step (id, if_id, habit_id, hlc, device, member, member_hlc, member_device, sort_order, order_hlc, order_device, timing)"
        refused(a, "$step VALUES ('x:y', 'x', 'y', 1, 'A', 2, 1, 'A', 0, 1, 'A', NULL)")
        refused(a, "$step VALUES ('x:y', 'x', 'y', 1, 'A', 1, 1, 'A', 0, 1, 'A', 'SOON')")
    }

    /** SPEC:R95: two devices joining a routine at once give their steps one place, and a step moved between them lands between them. */
    @Test
    fun aStepMovedBetweenTwoJoinedAtOnceLandsBetweenThem() {
        val w = world()
        val a = w.Device("A")
        val b = w.Device("B")
        val bed = a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", window = morningWindow))
        val routine = a.ifs().single().id
        a.export()
        w.syncthing.session("A", "B")
        b.import()
        a.habit("Brush teeth", IfChoice.Existing(routine))
        b.habit("Wash face", IfChoice.Existing(routine))
        a.export(); b.export()
        w.syncthing.session("A", "B")
        a.import()
        fun orders() = runBlocking { a.db.itemDao().stepsIn(listOf(routine)) }.sortedWith(STEP_ORDER).map { it.habitId to it.sortOrder }
        val (first, second) = orders().map { it.first }.drop(1)
        assertEquals(orders()[1].second, orders()[2].second, "both joined last")

        runBlocking { a.habits.moveStep(routine, bed, second) }
        assertEquals(listOf(first, bed, second), a.ifs().single().steps.map { it.habitId })
        assertEquals(3, orders().map { it.second }.distinct().size,"each step its own place, so the order holds whatever the ids")
    }

    /** SPEC:R221: a database from before shared steps makes each habit's if its step row, in its order, under the stamp its if was set with. */
    @Test
    fun aDatabaseUpgradedFrom31MakesEachHabitsIfItsStep() {
        val file = java.io.File(tmp.root, "v31.db")
        createAtVersion(file, 31) { c ->
            c.execSQL("INSERT INTO habit_if (id, connective, premise, name, hlc, device) VALUES ('m', 'AFTER', 'waking', 'Morning', 5, 'A')")
            val columns = "id, kind, title, sort_order, details_hlc, details_device, schedule_hlc, schedule_device, importance, status_hlc, status_device, if_id, if_hlc, if_device"
            c.execSQL("INSERT INTO item ($columns) VALUES ('bed', 'HABIT', 'bed', 2.0, 1, 'A', 1, 'A', 0, 1, 'A', 'm', 7, 'A')")
            c.execSQL("INSERT INTO item ($columns) VALUES ('teeth', 'HABIT', 'teeth', NULL, 1, 'A', 1, 'A', 0, 1, 'A', 'm', 8, 'B')")
            c.execSQL("INSERT INTO item ($columns) VALUES ('loose', 'HABIT', 'loose', 1.0, 1, 'A', 1, 'A', 0, 1, 'A', NULL, NULL, NULL)")
        }
        val db = openFactotumDatabase(file).database
        try {
            val steps = runBlocking { db.itemDao().allSteps() }
            assertEquals(listOf("m:bed" to 2.0, "m:teeth" to 0.0), steps.map { it.id to it.sortOrder })
            assertEquals(listOf(7L to "A", 8L to "B"), steps.map { it.memberHlc to it.memberDevice })
            assertTrue(steps.all { it.isMember && it.timing == null })
        } finally {
            db.close()
        }
    }

    /**
     * SPEC:R221: a version before 32 names a habit's one routine in its `if` group; a line from it makes
     * the habit a step of that routine and of no other, and a step written after the line stands.
     */
    @Test
    fun anOlderVersionsIfMovesTheSteps() {
        val w = world()
        val a = w.Device("A")
        val bed = a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", "Morning"))
        val morning = a.ifs().single().id
        val meds = a.habit("Take meds", times = daily(LocalTime(8, 0)))
        val face = a.habit("Wash face", IfChoice.Existing(morning))
        val joined = runBlocking { a.db.itemDao().steps(listOf(stepId(morning, face))) }.single().memberHlc
        fun line(id: String, ifId: String?, hlc: Long) = a.rows().getValue(id).let { r ->
            RecordCodec.encode(RowRecord(r.copy(groups = r.groups + (IF to Group(Stamp(hlc, "X"), mapOf("if_id" to ifId)))))) + "\n"
        }
        val later = a.rows().getValue(face).newest.hlc + 1_000
        val lines = line(meds, morning, later) + line(bed, null, later) + line(face, null, joined - 1)
        w.syncthing.folder("A").replace(FolderLayout.segment("X", 0), lines.encodeToByteArray())
        a.import()
        assertEquals(listOf(morning), a.routinesOf(meds), "an older device's join makes the step")
        assertEquals(emptyList(), a.routinesOf(bed), "and its leave leaves it")
        assertEquals(listOf(morning), a.routinesOf(face), "a step written after the line stands")
        assertEquals(listOf(meds, face), a.ifs().single().steps.map { it.habitId })
    }

    /** SPEC:R221: an older version's line moves a step row that arrives in the same read, as one already held. */
    @Test
    fun anOlderVersionsIfMovesAStepArrivingBesideIt() {
        val w = world()
        val a = w.Device("A")
        a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", "Morning"))
        val morning = a.ifs().single().id
        a.habit("Read", IfChoice.New(Connective.AFTER, "dinner", "Evening"))
        val evening = a.ifs().single { it.id != morning }.id
        val meds = a.habit("Take meds", times = daily(LocalTime(8, 0)))
        val later = a.rows().getValue(meds).newest.hlc + 1_000
        val floss = a.habit("Floss")
        val step = RecordCodec.encode(RowRecord(stepRow(evening, meds, 5.0, Stamp(later - 500, "X")))) + "\n"
        val left = Stamp(later + 500, "X")
        val leftStep = RecordCodec.encode(RowRecord(stepRow(morning, floss, 3.0, left).set(MEMBER, left, mapOf("member" to 0L)))) + "\n"
        fun line(id: String) = a.rows().getValue(id).let { r ->
            RecordCodec.encode(RowRecord(r.copy(groups = r.groups + (IF to Group(Stamp(later, "X"), mapOf("if_id" to morning)))))) + "\n"
        }
        w.syncthing.folder("A").replace(FolderLayout.segment("X", 0), (step + line(meds) + leftStep + line(floss)).encodeToByteArray())
        a.import()
        assertEquals(listOf(morning), a.routinesOf(meds), "the later line leaves the step that came with it")
        assertEquals(emptyList(), a.routinesOf(floss), "a leave written after the line, arriving with it, stands")
    }

    /** SPEC:R221: a step row older than an older version's line, read after it in a later read, ends as it would read first. */
    @Test
    fun anOlderVersionsIfMovesAStepReadAfterIt() {
        val w = world()
        val a = w.Device("A")
        a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", "Morning"))
        val morning = a.ifs().single().id
        a.habit("Read", IfChoice.New(Connective.AFTER, "dinner", "Evening"))
        val evening = a.ifs().single { it.id != morning }.id
        val meds = a.habit("Take meds", times = daily(LocalTime(8, 0)))
        val later = a.rows().getValue(meds).newest.hlc + 1_000
        val r = a.rows().getValue(meds)
        val line = RecordCodec.encode(RowRecord(r.copy(groups = r.groups + (IF to Group(Stamp(later, "Y"), mapOf("if_id" to morning)))))) + "\n"
        w.syncthing.folder("A").replace(FolderLayout.segment("Y", 0), line.encodeToByteArray())
        a.import()
        val step = RecordCodec.encode(RowRecord(stepRow(evening, meds, 5.0, Stamp(later - 500, "Z")))) + "\n"
        w.syncthing.folder("A").replace(FolderLayout.segment("Z", 0), step.encodeToByteArray())
        a.import()
        assertEquals(listOf(morning), a.routinesOf(meds), "read in either order, the later line wins")
    }

    /** SPEC:R221, R27: an older version's line naming a routine whose step was purged after it leaves the step purged. */
    @Test
    fun anOlderVersionsIfLeavesAPurgedStepPurged() {
        val w = world()
        val a = w.Device("A")
        val bed = a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", "Morning"))
        val morning = a.ifs().single().id
        val face = a.habit("Wash face", IfChoice.Existing(morning))
        val set = a.rows().getValue(face).newest.hlc
        runBlocking { a.habits.leave(face, morning); a.items.delete(bed); a.items.purge(bed) }
        val step = stepId(morning, face)
        assertTrue(runBlocking { a.db.syncDao().purges(listOf(step)) }.isNotEmpty(), "the step went with its routine")
        val r = a.rows().getValue(face)
        val line = RecordCodec.encode(RowRecord(r.copy(groups = r.groups + (IF to Group(Stamp(set, "X"), mapOf("if_id" to morning)))))) + "\n"
        w.syncthing.folder("A").replace(FolderLayout.segment("X", 0), line.encodeToByteArray())
        a.import()
        assertEquals(emptyList(), runBlocking { a.db.itemDao().steps(listOf(step)) }, "a line older than the purge brings nothing back")
        assertEquals(emptyList(), a.routinesOf(face))
    }

    /** SPEC:R243: joining a routine with no live step brings its window back, so one that now shares time is refused. */
    @Test
    fun joiningAnEmptiedRoutineIntoAnothersTimeIsRefused() {
        val a = world().Device("A")
        val bed = a.habit("Make the bed", IfChoice.New(Connective.AFTER, "waking", "Morning", morningWindow))
        val morning = a.ifs().single().id
        runBlocking { a.items.delete(bed) }
        a.habit("Read", IfChoice.New(Connective.AFTER, "breakfast", window = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(8, 0), LocalTime(9, 0))))
        val other = a.ifs().single().id
        val refused = assertFailsWith<RoutinesOverlap> { a.habit("Wash face", IfChoice.Existing(morning)) }
        assertEquals(listOf(other), refused.others)
        val face = a.habit("Wash face")
        assertFailsWith<RoutinesOverlap> { runBlocking { a.habits.join(face, IfChoice.Existing(morning)) } }
        assertEquals(emptyList(), a.routinesOf(face))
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
