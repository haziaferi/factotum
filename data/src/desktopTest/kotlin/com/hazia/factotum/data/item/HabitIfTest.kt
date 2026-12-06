package com.hazia.factotum.data.item

import androidx.room.useWriterConnection
import androidx.room.execSQL
import com.hazia.factotum.core.habit.Connective
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.habit.EnergyFilter
import com.hazia.factotum.core.habit.HabitTimes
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
        val write: suspend (TimesConsent?) -> String = { habits.create(title, start, at = at, recurrence = rule, energy = energy, takes = takes, consent = it) }
        return if (yes) saidYes(write) else runBlocking { write(null) }
    }

    /** Writes, and when the app asks (SPEC:R242) answers yes with the consent it gave and writes again. */
    private fun <T> saidYes(write: suspend (TimesConsent?) -> T): T = runBlocking {
        try { write(null) } catch (asked: TimesWouldChange) { write(asked.consent) }
    }

    private fun World.Device.ifs() = runBlocking { habits.ifs() }

    private fun World.Device.times(id: String) = runBlocking { habits.timesOf(id) }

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

    /** SPEC:R221: a step takes its routine's days and times; a change to one step's writes every step; a habit leaving keeps its own. */
    @Test
    fun aRoutinesDaysAndTimesAreEveryStepsOwn() {
        val a = world().Device("A")
        val early = HabitTimes(weekdays, listOf(LocalTime(7, 30)))
        val bed = a.habit("Make the bed", waking, early)
        val routine = a.ifs().single().id
        val teeth = a.habit("Brush teeth", IfChoice.Existing(routine))
        val meds = a.habit("Take meds", IfChoice.Existing(routine), HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(12, 0))), yes = true)
        assertEquals(listOf(early, early, early), listOf(bed, teeth, meds).map { a.times(it) })

        val twice = HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(8, 0), LocalTime(9, 0)))
        runBlocking { a.habits.setTimes(teeth, twice) }
        assertEquals(listOf(twice, twice, twice), listOf(bed, teeth, meds).map { a.times(it) })

        runBlocking { a.habits.setIf(meds, null) }
        assertEquals(twice, a.times(meds), "a habit leaving its if keeps its days and times")
        runBlocking { a.habits.setTimes(bed, early) }
        assertEquals(listOf(early, early, twice), listOf(bed, teeth, meds).map { a.times(it) })
        assertEquals(listOf(bed, teeth), a.ifs().single().steps.map { it.habitId })
    }

    /** SPEC:R242: joining a routine never replaces a habit's own days and times unasked; on a yes it takes the routine's. */
    @Test
    fun joiningARoutineAsksBeforeReplacingAHabitsOwnTimes() {
        val a = world().Device("A")
        val morning = HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(8, 0)))
        val pills = HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(8, 0), LocalTime(20, 0)))
        val bed = a.habit("Make the bed", waking, morning)
        val routine = a.ifs().single().id
        val shownMorning = morning.schedule().let { (at, rule) -> ScheduleShown(at, rule) }
        assertEquals(shownMorning, runBlocking { a.habits.routineTimes(routine) })

        val pill = a.habit("Take pill", times = pills)
        val asked = assertFailsWith<TimesWouldChange> { runBlocking { a.habits.setIf(pill, IfChoice.Existing(routine)) } }
        assertEquals(mapOf(pill to pills.schedule().let { (at, rule) -> ScheduleShown(at, rule) }), asked.replaced, "the question shows the pill's own")
        assertEquals(shownMorning, asked.taken, "beside the routine's")
        assertEquals(pills, a.times(pill), "the 20:00 dose stays when nobody said yes")
        assertEquals(listOf(bed), a.ifs().single { it.id == routine }.steps.map { it.habitId }, "and the pill did not join")
        assertFailsWith<TimesWouldChange> { a.habit("Vitamins", IfChoice.Existing(routine), pills) }
        assertTrue(runBlocking { a.db.itemDao().liveHabits() }.none { it.title == "Vitamins" }, "a refused habit is not made")
        assertTrue(runBlocking { a.db.trackerDao().allTrackers() }.none { it.name == "Vitamins" }, "nor the tracker made in its write")

        val same = a.habit("Water", IfChoice.Existing(routine), morning)
        val none = a.habit("Stretch", IfChoice.Existing(routine))
        assertEquals(listOf(morning, morning), listOf(same, none).map { a.times(it) }, "the same times, or none of its own, join without asking")

        val evening = HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(20, 0)))
        runBlocking { a.habits.setTimes(pill, evening) }
        val stale = assertFailsWith<TimesWouldChange>("a yes to other times, as a sync can leave, is asked again") {
            runBlocking { a.habits.setIf(pill, IfChoice.Existing(routine), asked.consent) }
        }
        assertEquals(evening, a.times(pill))

        runBlocking { a.habits.setIf(pill, IfChoice.Existing(routine), stale.consent) }
        assertEquals(morning, a.times(pill), "on a yes it takes the routine's")
        assertEquals(listOf(bed, same, none, pill), a.ifs().single { it.id == routine }.steps.map { it.habitId })
    }

    /** SPEC:R242: the question shows a habit's whole schedule, its end included, so a course of pills is not cut unseen. */
    @Test
    fun theQuestionShowsAnEndingSchedule() {
        val a = world().Device("A")
        a.habit("Make the bed", waking, HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(8, 0))))
        val routine = a.ifs().single().id
        val course = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY;UNTIL=20261012")))
        val antibiotic = runBlocking { a.habits.create("Antibiotic", start, at = LocalTime(8, 0), recurrence = course) }
        val asked = assertFailsWith<TimesWouldChange> { runBlocking { a.habits.setIf(antibiotic, IfChoice.Existing(routine)) } }
        assertEquals(ScheduleShown(LocalTime(8, 0), course), asked.replaced.getValue(antibiotic))
    }

    /** SPEC:R242: a routine with no live step is not joined, so a step restored later does not take a newcomer's times. */
    @Test
    fun aRoutineWithNoLiveStepIsNotJoined() {
        val a = world().Device("A")
        val bed = a.habit("Make the bed", waking, HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(7, 30))))
        val routine = a.ifs().single().id
        runBlocking { a.items.delete(bed) }
        val run = a.habit("Run", times = HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(18, 0))))
        assertFailsWith<IllegalArgumentException> { runBlocking { a.habits.setIf(run, IfChoice.Existing(routine)) } }
        assertEquals(null, runBlocking { a.db.itemDao().items(listOf(run)) }.single().ifId)
    }

    /** SPEC:R242: a step a sync left with times of its own is asked about before a routine change replaces them. */
    @Test
    fun aRoutineChangeAsksAboutAStepWithTimesOfItsOwn() {
        val a = world().Device("A")
        val morning = HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(8, 0)))
        val pills = HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(8, 0), LocalTime(20, 0)))
        val nine = HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(9, 0)))
        val bed = a.habit("Make the bed", waking, morning)
        val routine = a.ifs().single().id
        val water = a.habit("Water", IfChoice.Existing(routine))
        val pill = a.habit("Take pill", IfChoice.New(Connective.AFTER, "breakfast"), pills)
        runBlocking { a.writes.edit(ITEM, pill, IF) { mapOf("if_id" to routine) } }

        val asked = assertFailsWith<TimesWouldChange> { runBlocking { a.habits.setTimes(bed, nine) } }
        assertEquals(setOf(pill), asked.replaced.keys, "only the step whose times differ is asked about")
        assertFailsWith<TimesWouldChange>("from the item's own When sheet too") { runBlocking { a.items.reschedule(water, start, at = LocalTime(9, 0)) } }
        assertEquals(listOf(morning, morning, pills), listOf(bed, water, pill).map { a.times(it) }, "nothing is written unasked")

        saidYes { a.habits.setTimes(bed, nine, it) }
        assertEquals(listOf(nine, nine, nine), listOf(bed, water, pill).map { a.times(it) })
        runBlocking { a.habits.setTimes(water, morning) }
        assertEquals(listOf(morning, morning, morning), listOf(bed, water, pill).map { a.times(it) }, "steps alike change without a question")
    }

    /** SPEC:R221: a step's repeat or set time changed from the item's own When sheet is every step's too; a lone habit's stays its own. */
    @Test
    fun aStepsTimesChangedAsAnItemsAreEveryStepsToo() {
        val a = world().Device("A")
        val bed = a.habit("Make the bed", waking, HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(7, 30))))
        val teeth = a.habit("Brush teeth", IfChoice.Existing(a.ifs().single().id))
        val lone = a.habit("Floss", times = HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(7, 30))))

        val (_, weekly) = HabitTimes(weekdays, emptyList()).schedule()
        runBlocking { a.items.setRecurrence(teeth, weekly) }
        assertEquals(listOf(HabitTimes(weekdays, listOf(LocalTime(7, 30)))), listOf(bed, teeth).map { a.times(it) }.distinct())
        runBlocking { a.items.reschedule(bed, start, at = LocalTime(9, 0)) }
        assertEquals(listOf(HabitTimes(weekdays, listOf(LocalTime(9, 0)))), listOf(bed, teeth).map { a.times(it) }.distinct())
        assertEquals(HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(7, 30))), a.times(lone), "a habit in no routine changes alone")
    }

    /** SPEC:R221: a step back from the Trash, alone or with its tracker, takes the days and times its routine has now. */
    @Test
    fun aStepRestoredTakesItsRoutinesTimesNow() {
        val a = world().Device("A")
        val early = HabitTimes(HabitTimes.EVERY_DAY, listOf(LocalTime(7, 30)))
        val later = HabitTimes(weekdays, listOf(LocalTime(8, 0), LocalTime(9, 0)))
        val bed = a.habit("Make the bed", waking, early)
        val id = a.ifs().single().id
        val teeth = a.habit("Brush teeth", IfChoice.Existing(id))
        val face = a.habit("Wash face", IfChoice.Existing(id))
        val faceTracker = requireNotNull(runBlocking { a.db.itemDao().items(listOf(face)) }.single().trackerId)

        runBlocking {
            a.items.delete(teeth)
            a.trackers.delete(faceTracker)
            a.habits.setTimes(bed, later)
            a.items.restore(teeth)
            a.trackers.restore(faceTracker)
        }
        assertEquals(listOf(later, later, later), listOf(bed, teeth, face).map { a.times(it) })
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
        runBlocking { a.habits.nameIf(id, "Morning routine") }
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
