package com.hazia.factotum.data.item

import com.hazia.factotum.core.habit.Connective
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.habit.HabitTimes
import com.hazia.factotum.core.habit.RoutineWindow
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.RollUnit
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.sync.World
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SPEC:R251: a day's habits as Habits and Today's Routines zone list them, and a Log taken back. */
class HabitsDayTest {

    @get:Rule val tmp = TemporaryFolder()

    private val worlds = mutableListOf<World>()

    @After fun close() = worlds.forEach { it.close() }

    private fun device(name: String = "A") = World(tmp.root, 1).also { worlds += it }.Device(name)

    private val day = LocalDate(2026, 10, 5)

    private fun daily(vararg at: LocalTime) = HabitTimes(HabitTimes.EVERY_DAY, at.toList()).schedule()

    private fun World.Device.habit(title: String, at: List<LocalTime> = emptyList(), takes: IfChoice? = null, energy: Energy = Energy.DEFAULT): String =
        runBlocking { daily(*at.toTypedArray()).let { (time, rule) -> habits.create(title, day, at = time, recurrence = rule, energy = energy, takes = takes) } }

    private fun World.Device.habitsDay(on: LocalDate = day, filter: Energy = Energy.HIGH) = runBlocking { habits.day(on, filter) }

    private fun HabitsDay.section(id: String?) = sections.single { it.blockId == id }

    private fun HabitEntry.titles(): List<String> = when (this) {
        is HabitEntry.Single -> listOf(line.title)
        is HabitEntry.Routine -> steps.map { it.title }
    }

    @Test
    fun habitsSitInTheBlockTheirTimeFallsInAndTheRestAtAnyTime() {
        val a = device()
        a.habit("Read 10 pages", listOf(LocalTime(22, 0)))
        a.habit("Take vitamins", listOf(LocalTime(8, 30)), IfChoice.New(Connective.AFTER, "the walk"))
        a.habit("Drink a glass of water", listOf(LocalTime(7, 0)))
        a.habit("Floss")
        val d = a.habitsDay()
        assertEquals(listOf("block-morning", "block-night", null), d.sections.map { it.blockId })
        assertEquals(listOf("Drink a glass of water", "Take vitamins"), d.section("block-morning").entries.flatMap { it.titles() })
        val vitamins = (d.section("block-morning").entries[1] as HabitEntry.Single).line
        assertEquals(Cue(Connective.AFTER, "the walk"), vitamins.cue, "a lone habit's if is on its row")
        assertEquals(LocalTime(8, 30), vitamins.at)
        assertEquals(listOf("Floss"), d.section(null).entries.flatMap { it.titles() })
        assertNull((d.section(null).entries.single() as HabitEntry.Single).line.at)
        assertEquals(listOf("Drink a glass of water", "Take vitamins", "Read 10 pages", "Floss"), d.open.map { it.title }, "Today's Routines zone, in order")
    }

    /** The day's places in order, each block by its id, a time no block holds as none and any time as such, with what stands in it. */
    private fun HabitsDay.places() = sections.map { s -> (s.blockId ?: if (s.anyTime) "any time" else null) to s.entries.flatMap { it.titles() } }

    @Test
    fun aTimeNoBlockHoldsStandsAmongTheBlocksWhereItFalls_SPEC_R251() {
        val a = device()
        a.habit("Night cream", listOf(LocalTime(23, 45)))
        a.habit("Floss")
        a.habit("Read 10 pages", listOf(LocalTime(22, 0)))
        a.habit("Take vitamins", listOf(LocalTime(8, 30)))
        a.habit("Feed the cat", listOf(LocalTime(6, 15)))
        a.habit("Open the window", listOf(LocalTime(6, 0)))
        // With Midday gone, 11:00 falls in the gap it leaves; a routine sits where its window starts, its late step with it.
        runBlocking { a.habits.deleteBlock("block-midday") }
        a.habit("Stretch", listOf(LocalTime(11, 0)))
        val lunch = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(12, 30), LocalTime(14, 0))
        a.habit("Eat", listOf(LocalTime(13, 30)), IfChoice.New(Connective.WHEN, "it is noon", "Lunch", lunch))
        assertEquals(
            listOf(
                null to listOf("Open the window", "Feed the cat"),
                "block-morning" to listOf("Take vitamins"),
                null to listOf("Stretch", "Eat"),
                "block-night" to listOf("Read 10 pages"),
                null to listOf("Night cream"),
                "any time" to listOf("Floss"),
            ),
            a.habitsDay().places(),
        )

        // Blocks stand by their hours, whichever was made first, and an all-day routine at any time.
        val dawn = runBlocking { a.habits.addBlock(5 * 60, 6 * 60 + 30, "Dawn") }
        val mondays = RoutineWindow(setOf(DayOfWeek.MONDAY))
        a.habit("Clean", listOf(LocalTime(10, 0)), IfChoice.New(Connective.WHEN, "it is Monday", "Clean", mondays))
        val places = a.habitsDay().places()
        assertEquals(dawn to listOf("Open the window", "Feed the cat"), places.first())
        assertEquals("any time" to listOf("Clean", "Floss"), places.last())
    }

    /** SPEC:R251, R94: Morning starts at 06:30; in a day that starts at 07:00 it is still the first, and 01:00 comes after Night. */
    @Test
    fun aBlockTheDayStartsWithinIsAtItsHead_SPEC_R251() {
        val a = device()
        runBlocking { a.settings.set(Settings.DAY_START, LocalTime(7, 0)) }
        a.habit("Night cream", listOf(LocalTime(1, 0)))
        a.habit("Read 10 pages", listOf(LocalTime(22, 0)))
        a.habit("Take vitamins", listOf(LocalTime(8, 30)))
        assertEquals(
            listOf("block-morning" to listOf("Take vitamins"), "block-night" to listOf("Read 10 pages"), null to listOf("Night cream")),
            a.habitsDay().places(),
        )
    }

    @Test
    fun aRoutinesStepsSitUnderItsHeaderInTheBlockItsWindowStartsIn() {
        val a = device()
        val window = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(6, 45), LocalTime(8, 0))
        a.habit("Drink a glass of water", listOf(LocalTime(7, 0)), IfChoice.New(Connective.AFTER, "waking", "Morning routine", window))
        val routine = runBlocking { a.habits.ifs() }.single()
        a.habit("Stretch", listOf(LocalTime(7, 5)), IfChoice.Existing(routine.id))
        a.habit("Take vitamins", listOf(LocalTime(8, 30)))
        val entries = a.habitsDay().section("block-morning").entries
        val header = entries.first() as HabitEntry.Routine
        assertEquals("Morning routine" to Cue(Connective.AFTER, "waking"), header.name to header.cue)
        assertEquals(listOf("Drink a glass of water", "Stretch"), header.titles())
        assertTrue(header.steps.all { it.cue == null }, "a step's if is its routine's header")
        assertEquals(2 to 2, header.shown to header.total)
        assertEquals(listOf("Take vitamins"), entries.drop(1).flatMap { it.titles() })
    }

    @Test
    fun aStepTakenTwiceInARoutineIsOneStep_SPEC_R251() {
        val a = device()
        val window = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(6, 45), LocalTime(8, 0))
        a.habit("Take meds", listOf(LocalTime(7, 0), LocalTime(7, 45)), IfChoice.New(Connective.AFTER, "waking", "Morning routine", window))
        val routine = runBlocking { a.habits.ifs() }.single()
        a.habit("Run", listOf(LocalTime(7, 10)), IfChoice.Existing(routine.id), Energy.HIGH)
        fun header(filter: Energy) = a.habitsDay(filter = filter).section("block-morning").entries.single() as HabitEntry.Routine
        assertEquals(listOf("Take meds", "Run", "Take meds"), header(Energy.HIGH).titles(), "each dose is a row")
        assertEquals(2 to 2, header(Energy.HIGH).let { it.shown to it.total })
        assertEquals(1 to 2, header(Energy.MID).let { it.shown to it.total }, "2 steps, 1 shown")
    }

    @Test
    fun aHabitDueAfterItsLastLogStaysOnTheDayItIsLogged_SPEC_R251() {
        val a = device()
        val threeDays = Recurrence.Rolling(3, RollUnit.DAY)
        val plants = runBlocking { a.habits.create("Water the plants", day, recurrence = threeDays) }
        val water = runBlocking { a.habits.create("Descale", day, recurrence = threeDays) }
        val first = a.habitsDay().open.single { it.habitId == plants }
        runBlocking { a.habits.log(plants, LocalDateTime(day, LocalTime(10, 0)), occurrence = first.occurrence) }
        runBlocking { a.habits.log(water, LocalDateTime(day, LocalTime(10, 0))) }
        val logged = a.habitsDay()
        assertEquals(setOf("Water the plants", "Descale"), logged.done.map { it.title }.toSet())
        assertTrue(logged.open.isEmpty())
        // The days after are due by that Log.
        assertTrue(a.habitsDay(day.plus(1, DateTimeUnit.DAY)).let { it.open + it.done }.isEmpty())
        assertEquals(setOf("Water the plants", "Descale"), a.habitsDay(day.plus(3, DateTimeUnit.DAY)).open.map { it.title }.toSet())
        assertTrue(runBlocking { a.habits.unlog(plants, first.occurrence, timed = false) })
        assertEquals(listOf("Water the plants"), a.habitsDay().open.map { it.title })
    }

    /** SPEC:R94: its last Log is of a personal day, so one at 01:00 is due the third night after, its reminder and its routine's run with it. */
    @Test
    fun aHabitAfterMidnightDueAfterItsLastLogCountsPersonalDays_SPEC_R94() {
        val a = device()
        runBlocking { a.settings.set(Settings.DAY_START, LocalTime(4, 0)) }
        val one = LocalTime(1, 0)
        val half = LocalTime(0, 30)
        val threeDays = Recurrence.Rolling(3, RollUnit.DAY)
        val night = IfChoice.New(Connective.AFTER, "supper", "Night routine", RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(22, 0), LocalTime(1, 30)))
        val filter = runBlocking { a.habits.create("Clean the filter", day, at = one, recurrence = threeDays) }
        val pads = runBlocking { a.habits.create("Change the pads", day, at = half, recurrence = threeDays, takes = night) }
        val reminder = runBlocking { a.reminders.add(filter, 0) }
        fun date(n: Int) = day.plus(n, DateTimeUnit.DAY)
        // Both Logged at 01:05 on Tuesday, the end of Monday.
        for ((habit, at) in listOf(filter to one, pads to half)) {
            runBlocking { a.habits.log(habit, LocalDateTime(date(1), LocalTime(1, 5)), occurrence = LocalDateTime(date(1), at)) }
            val open = (1..3).associateWith { n -> a.habitsDay(date(n)).open.singleOrNull { it.habitId == habit }?.occurrence }
            assertEquals(mapOf(1 to null, 2 to null, 3 to LocalDateTime(date(4), at)), open)
        }
        assertEquals(LocalDateTime(date(4), one), runBlocking { a.reminders.firings(after = LocalDateTime(date(1), LocalTime(9, 0))) }.single { it.reminderId == reminder }.at)
        assertEquals(LocalDateTime(date(4), one), runBlocking { a.occurrences.occurrences(filter, LocalDateTime(date(1), LocalTime(9, 0)), LocalDateTime(date(6), one)) }.first().at)
    }

    /** SPEC:R94: with the day starting at 04:00, a habit at 01:00 is the last of the day before, in its week, its list and its routine's run. */
    @Test
    fun habitsAfterMidnightAreTheEndOfTheirPersonalDay_SPEC_R94() {
        val a = device()
        runBlocking { a.settings.set(Settings.DAY_START, LocalTime(4, 0)) }
        val cream = a.habit("Night cream", listOf(LocalTime(1, 0)))
        a.habit("Journal", listOf(LocalTime(23, 45)))
        val night = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(22, 0), LocalTime(1, 30))
        a.habit("Take meds", listOf(LocalTime(0, 30)), IfChoice.New(Connective.AFTER, "supper", "Night routine", night))
        val late = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(2, 0), LocalTime(3, 0))
        a.habit("Lock up", listOf(LocalTime(2, 30)), IfChoice.New(Connective.AFTER, "the last film", "Closing", late))

        val next = day.plus(1, DateTimeUnit.DAY)
        for (d in listOf(day, day.plus(6, DateTimeUnit.DAY))) {
            val after = d.plus(1, DateTimeUnit.DAY)
            assertEquals(
                listOf("Take meds" to LocalDateTime(after, LocalTime(0, 30)), "Journal" to LocalDateTime(d, LocalTime(23, 45)), "Night cream" to LocalDateTime(after, LocalTime(1, 0)), "Lock up" to LocalDateTime(after, LocalTime(2, 30))),
                a.habitsDay(d).open.map { it.title to it.occurrence }, "$d",
            )
        }
        runBlocking { a.habits.log(cream, LocalDateTime(next, LocalTime(1, 5)), occurrence = LocalDateTime(next, LocalTime(1, 0))) }
        assertEquals(listOf("Night cream"), a.habitsDay().done.map { it.title })
        assertEquals(3, a.habitsDay().open.size)
        assertEquals(4, a.habitsDay(next).open.size, "the next night's is still to do")
    }

    @Test
    fun aRoutineWithNoWindowGathersItsStepsWhereTheFirstFalls() {
        val a = device()
        a.habit("Make the bed", listOf(LocalTime(7, 0)), IfChoice.New(Connective.AFTER, "waking"))
        val made = runBlocking { a.habits.ifs() }.single()
        a.habit("Wash face", listOf(LocalTime(14, 0)), IfChoice.Existing(made.id))
        val d = a.habitsDay()
        val header = d.section("block-morning").entries.single() as HabitEntry.Routine
        assertEquals(listOf("Make the bed", "Wash face"), header.titles())
        assertTrue(d.sections.none { it.blockId == "block-afternoon" })
    }

    @Test
    fun aLoggedOccurrenceFoldsIntoDoneAndOnlyItsOwnLogIsTakenBack() {
        val a = device()
        val meds = a.habit("Take meds", listOf(LocalTime(8, 0), LocalTime(20, 0)))
        val morning = LocalDateTime(day, LocalTime(8, 0))
        val evening = LocalDateTime(day, LocalTime(20, 0))
        runBlocking { a.habits.log(meds, LocalDateTime(day, LocalTime(8, 5)), occurrence = morning) }
        runBlocking { a.habits.log(meds, LocalDateTime(day, LocalTime(20, 5)), occurrence = evening) }
        assertEquals(listOf(morning, evening), a.habitsDay().done.map { it.occurrence })
        assertTrue(runBlocking { a.habits.unlog(meds, morning, timed = true) })
        val d = a.habitsDay()
        assertEquals(listOf(morning), d.open.map { it.occurrence }, "the morning's dose is open again")
        assertEquals(listOf(evening), d.done.map { it.occurrence }, "the evening's Log stays")
        assertFalse(runBlocking { a.habits.unlog(meds, morning, timed = true) }, "nothing left to take back")
    }

    @Test
    fun takingBackALogTakesEveryLogNamingItsOccurrence() {
        // Two devices each Logged the morning dose: putting it back must take both, or the other keeps it done.
        val a = device()
        val meds = a.habit("Take meds", listOf(LocalTime(8, 0)))
        val morning = LocalDateTime(day, LocalTime(8, 0))
        runBlocking { a.habits.log(meds, LocalDateTime(day, LocalTime(8, 5)), occurrence = morning) }
        runBlocking { a.habits.log(meds, LocalDateTime(day, LocalTime(8, 6)), occurrence = morning) }
        runBlocking { a.habits.unlog(meds, morning, timed = true) }
        assertEquals(listOf(morning), a.habitsDay().open.map { it.occurrence })
    }

    @Test
    fun aLogNamingNoOccurrenceIsTakenBackForTheOccurrenceItCounted() {
        val a = device()
        val walk = a.habit("Walk")
        val occurrence = a.habitsDay().open.single().occurrence
        runBlocking { a.habits.log(walk, LocalDateTime(day, LocalTime(9, 0))) }
        // The day before's, written later: the latest Log, but not of this day.
        runBlocking { a.habits.log(walk, LocalDateTime(day.minus(1, DateTimeUnit.DAY), LocalTime(21, 0))) }
        assertTrue(a.habitsDay().open.isEmpty())
        assertTrue(runBlocking { a.habits.unlog(walk, occurrence, timed = false) })
        assertEquals(listOf("Walk"), a.habitsDay().open.map { it.title })
        assertTrue(a.habitsDay(day.minus(1, DateTimeUnit.DAY)).open.isEmpty(), "the day before's Log stays")
    }

    @Test
    fun aMovedOccurrenceIsTakenBackWhereItNowFalls() {
        // A Log naming where the dose moved to counts it (an import's, say), so taking it back must take that Log.
        val a = device()
        val meds = a.habit("Take meds", listOf(LocalTime(8, 0)))
        val morning = LocalDateTime(day, LocalTime(8, 0))
        val later = LocalDateTime(day, LocalTime(9, 0))
        runBlocking { a.occurrences.move(meds, morning, day, LocalTime(9, 0)) }
        runBlocking { a.habits.log(meds, LocalDateTime(day, LocalTime(9, 5)), occurrence = later) }
        val done = a.habitsDay().done.single()
        assertEquals(morning to later, done.occurrence to done.moved)
        assertTrue(runBlocking { a.habits.unlog(meds, morning, timed = true, moved = done.moved) })
        assertEquals(listOf(morning), a.habitsDay().open.map { it.occurrence })

        // An unnamed Log counts the day the occurrence now falls on, not the day it came from.
        val walk = a.habit("Walk")
        val next = day.plus(1, DateTimeUnit.DAY)
        val first = a.habitsDay().open.single { it.title == "Walk" }.occurrence
        runBlocking { a.occurrences.move(walk, first, next) }
        runBlocking { a.habits.log(walk, LocalDateTime(next, LocalTime(10, 0))) }
        val moved = a.habitsDay(next).done.single { it.title == "Walk" }.moved
        assertTrue(runBlocking { a.habits.unlog(walk, first, timed = false, moved = moved) })
        assertEquals(2, a.habitsDay(next).open.count { it.title == "Walk" })
    }

    @Test
    fun theEnergyFilterHidesHabitsAboveItsLevelAndARoutineSaysHowManyShow() {
        val a = device()
        val window = RoutineWindow(HabitTimes.EVERY_DAY, LocalTime(6, 45), LocalTime(8, 0))
        a.habit("Drink a glass of water", listOf(LocalTime(7, 0)), IfChoice.New(Connective.AFTER, "waking", "Morning routine", window), Energy.LOW)
        val routine = runBlocking { a.habits.ifs() }.single()
        a.habit("Run", listOf(LocalTime(7, 10)), IfChoice.Existing(routine.id), Energy.HIGH)
        a.habit("Gym", listOf(LocalTime(18, 0)), energy = Energy.HIGH)
        val mid = a.habitsDay(filter = Energy.MID)
        val header = mid.section("block-morning").entries.single() as HabitEntry.Routine
        assertEquals(listOf("Drink a glass of water"), header.titles())
        assertEquals(1 to 2, header.shown to header.total, "2 steps, 1 shown")
        assertTrue(mid.sections.none { it.blockId == "block-evening" }, "Gym is above Mid")

        runBlocking { a.habits.log(header.steps.single().habitId, LocalDateTime(day, LocalTime(7, 1)), occurrence = header.steps.single().occurrence) }
        val after = a.habitsDay(filter = Energy.MID).section("block-morning").entries.single() as HabitEntry.Routine
        assertTrue(after.steps.isEmpty())
        assertEquals(1 to 2, after.shown to after.total, "a routine whose steps the filter hides stays")
    }
}
