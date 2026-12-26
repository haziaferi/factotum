package com.hazia.factotum.data.item

import com.hazia.factotum.core.capture.CaptureKind
import com.hazia.factotum.core.capture.readCapture
import com.hazia.factotum.core.recurrence.EditChanges
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.label.LabelRepository
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.reminder.ReminderRepository
import com.hazia.factotum.data.settings.MemorySecretStore
import com.hazia.factotum.data.settings.SettingsRepository
import com.hazia.factotum.data.sync.loadClock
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
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A database with Today's repositories over it. Today is Wednesday 2026-12-09. */
abstract class TodayFixture {

    @get:Rule val tmp = TemporaryFolder()

    internal lateinit var db: FactotumDatabase
    internal lateinit var writes: LocalWrites
    internal lateinit var items: ItemRepository
    internal lateinit var labels: LabelRepository
    internal lateinit var settings: SettingsRepository
    internal lateinit var reminders: ReminderRepository
    internal lateinit var today: TodayRepository
    private var n = 0

    val day = LocalDate(2026, 12, 9)
    val yesterday = LocalDate(2026, 12, 8)
    val tomorrow = LocalDate(2026, 12, 10)

    @Before fun open() {
        db = openFactotumDatabase(File(tmp.root, "today.db")).database
        writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val newId = { "id-${(n++).toString().padStart(3, '0')}" }
        settings = SettingsRepository(db, writes, MemorySecretStore())
        items = ItemRepository(db, writes, newId)
        labels = LabelRepository(db, writes, newId)
        reminders = ReminderRepository(db, writes, newId, settings)
        today = TodayRepository(db, writes, items, OccurrenceRepository(db, writes, newId, settings), labels, settings)
    }

    @After fun close() = db.close()

    fun <T> go(block: suspend () -> T): T = runBlocking { block() }

    fun now() = go { today.today(day) }

    fun TodayZone.titles() = open.map { it.title }
}

/** Today's zones, ticking and the capture line (SPEC:R247, R248). */
class TodayTest : TodayFixture() {

    @Test
    fun aTaskFromAnEarlierDayStaysOpenUntilTicked() {
        val id = go { items.createTask("call the bank", yesterday) }
        val row = now().earlier.open.single()
        assertEquals(id, row.itemId)
        assertEquals(yesterday, row.day)
        go { today.tick(row) }
        assertEquals(TodayZone(emptyList(), emptyList()), now().earlier)
        go { today.untick(row) }
        assertEquals(listOf("call the bank"), now().earlier.titles())
    }

    @Test
    fun aTickedTaskFoldsIntoDoneTodayAndUndoPutsItBack() {
        go { items.createTask("post the letter", day); items.createTask("water plants", day) }
        val row = now().agenda.open.first()
        go { today.tick(row) }
        assertEquals(listOf("water plants"), now().agenda.titles())
        assertEquals(listOf("post the letter"), now().agenda.done.map { it.title })
        go { today.untick(row) }
        assertEquals(listOf("post the letter", "water plants"), now().agenda.titles())
        assertEquals(TaskStatus.PENDING, go { items.item(row.itemId) }!!.status)
    }

    @Test
    fun tickingARepeatingTaskResolvesTodaysOccurrenceAlone() {
        val id = go { items.createTask("stretch", yesterday, LocalTime(8, 0), recurrence = Recurrence.Rule(RRule.parse("FREQ=DAILY")!!)) }
        val row = now().agenda.open.single()
        assertEquals(LocalDateTime(day, LocalTime(8, 0)), row.occurrence)
        go { today.tick(row) }
        assertEquals(listOf("stretch"), now().agenda.done.map { it.title })
        assertEquals(listOf("stretch"), go { today.today(tomorrow) }.agenda.titles())
        assertEquals(TaskStatus.PENDING, go { items.item(id) }!!.status)
    }

    @Test
    fun aSecondTapOnARowAlreadyDoneWritesNothing() {
        val daily = go { items.createTask("stretch", yesterday, recurrence = Recurrence.Rule(RRule.parse("FREQ=DAILY")!!)) }
        go { items.createTask("post letter", day) }
        val (letter, stretch) = now().agenda.open.sortedBy { it.title }
        assertEquals(listOf(true, false), go { listOf(today.tick(stretch), today.tick(stretch)) })
        assertEquals(listOf(true, false), go { listOf(today.tick(letter), today.tick(letter)) })
        assertEquals(1, go { db.itemDao().completionsOf(daily) }.size)
    }

    @Test
    fun undoDeletesEveryCompletionOfTheOccurrence() {
        val id = go { items.createTask("stretch", yesterday, recurrence = Recurrence.Rule(RRule.parse("FREQ=DAILY")!!)) }
        val row = now().agenda.open.single()
        go { today.tick(row); items.resolve(id, row.occurrence!!, Outcome.DONE) }
        go { items.resolve(id, LocalDateTime(yesterday, LocalTime(0, 0)), Outcome.DONE) }
        go { today.untick(row) }
        assertEquals(listOf("stretch"), now().agenda.titles())
        assertEquals(setOf(LocalDateTime(yesterday, LocalTime(0, 0))), go { items.outcomes(id) }.keys)
        assertEquals(3, go { db.itemDao().allCompletions() }.size)
    }

    @Test
    fun anEventHasNoDoneAndShowsOnEachDayItSpans() {
        go {
            items.createEvent("conference", yesterday, endDate = tomorrow)
            items.createEvent("dentist", day, LocalTime(9, 0), endTime = LocalTime(9, 45))
            items.createEvent("last week", LocalDate(2026, 12, 1))
        }
        val t = now()
        assertEquals(listOf("dentist", "conference"), t.agenda.titles())
        assertEquals(LocalTime(9, 45), t.agenda.open.first().endTime)
        assertTrue(t.earlier.open.isEmpty())
        assertFailsWith<IllegalArgumentException> { go { today.tick(t.agenda.open.first()) } }
    }

    @Test
    fun aRepeatingEventShowsOnEachDayItsOccurrenceSpans() {
        val weekly = Recurrence.Rule(RRule.parse("FREQ=WEEKLY")!!)
        val lastTuesday = LocalDate(2026, 12, 1)
        val lastWednesday = LocalDate(2026, 12, 2)
        go {
            // This week's run of each: Tuesday to Thursday; Tuesday 22:00 to 01:00; 23:00 to midnight; Tuesday alone.
            items.createEvent("retreat", lastTuesday, endDate = LocalDate(2026, 12, 3), recurrence = weekly)
            items.createEvent("late talk", lastTuesday, LocalTime(22, 0), lastWednesday, LocalTime(1, 0), weekly)
            items.createEvent("evening class", lastTuesday, LocalTime(23, 0), lastWednesday, LocalTime(0, 0), weekly)
            items.createEvent("bin day", lastTuesday, endDate = lastTuesday, recurrence = weekly)
        }
        val t = now()
        assertEquals(listOf("late talk", "retreat"), t.agenda.titles())
        assertEquals(LocalTime(1, 0), t.agenda.open[0].endTime)
        assertEquals(tomorrow, t.agenda.open[1].endDate)
        assertEquals(listOf("retreat"), go { today.today(tomorrow) }.agenda.titles())
        assertTrue(go { today.today(LocalDate(2026, 12, 11)) }.agenda.open.isEmpty())
    }

    @Test
    fun anOccurrenceAnEditMadeLongerShowsOnEachDayItNowSpans_SPEC_R248() {
        val occurrences = OccurrenceRepository(db, writes, { "edit" }, settings)
        go {
            val class1 = items.createEvent("class", LocalDate(2026, 12, 1), LocalTime(10, 0), endTime = LocalTime(11, 0), recurrence = Recurrence.Rule(RRule.parse("FREQ=WEEKLY")!!))
            occurrences.change(class1, LocalDateTime(2026, 12, 1, 10, 0), EditChanges(durationMin = 9 * 24 * 60L))
        }
        // From Tuesday 1 to Thursday 10 December; the 8th's own hour is over.
        assertEquals(listOf(LocalDate(2026, 12, 1)), now().agenda.open.map { it.day })
        assertEquals(listOf(LocalDate(2026, 12, 1)), go { today.today(tomorrow) }.agenda.open.map { it.day })
        assertTrue(go { today.today(LocalDate(2026, 12, 11)) }.agenda.open.isEmpty())
    }

    @Test
    fun aTimedEventRunningPastMidnightStaysOnItsPersonalDay_SPEC_R94() {
        go {
            settings.set(Settings.DAY_START, LocalTime(4, 0))
            items.createEvent("party", yesterday, LocalTime(22, 0), day, LocalTime(2, 0))
            items.createEvent("night shift", yesterday, LocalTime(22, 0), day, LocalTime(6, 0))
            items.createEvent("gig", LocalDate(2026, 12, 1), LocalTime(22, 0), LocalDate(2026, 12, 2), LocalTime(2, 0), Recurrence.Rule(RRule.parse("FREQ=WEEKLY")!!))
        }
        // Each ends after midnight; only the night shift runs past today's start at 04:00.
        assertEquals(listOf("night shift"), now().agenda.titles())
        assertEquals(setOf("party", "night shift", "gig"), go { today.today(yesterday) }.agenda.titles().toSet())
    }

    @Test
    fun theDayStartsAtTheDayStartSetting_SPEC_R94() {
        go {
            settings.set(Settings.DAY_START, LocalTime(4, 0))
            items.createTask("night owl", tomorrow, LocalTime(1, 0))
            items.createTask("past midnight", day, LocalTime(1, 0))
        }
        val t = now()
        assertEquals(listOf("night owl"), t.agenda.titles())
        assertEquals(listOf("past midnight"), t.earlier.titles())
        // The screen reads Today again when the next personal day starts.
        assertEquals(LocalDateTime(tomorrow, LocalTime(4, 0)), t.ends)
    }

    @Test
    fun standaloneRemindersShowOnlyWithTheSetting() {
        go { reminders.createStandalone("take meds", day, LocalTime(21, 0)) }
        assertTrue(now().agenda.open.isEmpty())
        go { settings.set(Settings.SHOW_REMINDERS_ON_DAY, true) }
        assertEquals(listOf("take meds"), now().agenda.titles())
    }

    @Test
    fun subtasksAndDeletedItemsAreLeftOut() {
        go {
            val parent = items.createTask("move house", day)
            items.createTask("pack books", day, parentId = parent)
            items.delete(items.createTask("gone", day))
        }
        assertEquals(listOf("move house"), now().agenda.titles())
    }

    @Test
    fun aRowCarriesItsLabelFollowingAMerge() {
        go {
            val id = items.createTask("dentist", day)
            labels.label(id, labels.create("Health", 0xFF8FA782))
        }
        val label = now().agenda.open.single().label!!
        assertEquals("Health" to 0xFF8FA782, label.name to label.color)
    }

    @Test
    fun aPlainLineMakesATaskOnToday_SPEC_R247() {
        val made = go { today.capture(readCapture("buy milk", day)) }
        assertEquals(Captured.Made((made as Captured.Made).itemId, day), made)
        val row = now().agenda.open.single()
        assertEquals("buy milk" to ItemKind.TASK, row.title to row.kind)
    }

    @Test
    fun anEventLineMakesAnEventOnItsDayAndTime() {
        val made = go { today.capture(readCapture("ev dentist tomorrow 9am", day)) }
        assertEquals(tomorrow, (made as Captured.Made).day)
        val item = go { items.item(made.itemId) }!!
        assertEquals(listOf(ItemKind.EVENT, tomorrow, LocalTime(9, 0)), listOf(item.kind, item.start, item.at))
    }

    @Test
    fun aLabelIsReusedByNameOrMadeOnce() {
        go {
            today.capture(readCapture("buy milk #home", day))
            today.capture(readCapture("fix tap #Home", day))
        }
        assertEquals(listOf("home"), go { labels.labels() }.map { it.name })
        assertEquals(setOf("home"), now().agenda.open.map { it.label?.name }.toSet())
    }

    @Test
    fun aLabelIsReusedHoweverItsAccentsAreTyped_SPEC_R112() {
        go {
            labels.create("Universit\u00e0")
            today.capture(readCapture("buy a pen #universita\u0300", day))
        }
        assertEquals(listOf("Universit\u00e0"), go { labels.labels() }.map { it.name })
        assertEquals("Universit\u00e0", now().agenda.open.single().label?.name)
    }

    @Test
    fun aTimeBeforeTheDayStartIsCapturedForTonight_SPEC_R94() {
        go { settings.set(Settings.DAY_START, LocalTime(4, 0)) }
        val made = go { today.capture(readCapture("meds 1am", day, dayStart = settings.dayStart())) }
        assertEquals(day, (made as Captured.Made).day)
        val item = go { items.item(made.itemId) }!!
        assertEquals(tomorrow to LocalTime(1, 0), item.start to item.at)
        val t = now()
        assertEquals(listOf("meds"), t.agenda.titles())
        assertTrue(t.earlier.open.isEmpty())
    }

    @Test
    fun aCapturedRepeatStartsOnADayItFallsOnAndKeepsTheShorterMonths_SPEC_R247() {
        val saturday = LocalDate(2026, 12, 12)
        val gym = go { today.capture(readCapture("gym *weekdays 7am", saturday)) } as Captured.Made
        assertEquals(LocalDate(2026, 12, 14), gym.day)
        assertTrue(go { today.today(saturday) }.agenda.open.isEmpty(), "Saturday is no weekday")
        assertEquals(listOf("gym"), go { today.today(LocalDate(2026, 12, 14)) }.agenda.titles())

        go { today.capture(readCapture("pay rent *monthly", LocalDate(2027, 1, 31))) }
        assertEquals(listOf("pay rent"), go { today.today(LocalDate(2027, 2, 28)) }.agenda.titles())
        assertEquals(listOf("pay rent"), go { today.today(LocalDate(2027, 4, 30)) }.agenda.titles().filter { it != "gym" })
    }

    @Test
    fun aLineAddedAgainAfterAFailedLabelMakesItsItemOnce() {
        var failed = false
        var n = 0
        val flaky = LabelRepository(db, writes) {
            if (!failed) {
                failed = true
                error("the label's write failed")
            }
            "label-${n++}"
        }
        val capturing = TodayRepository(db, writes, items, OccurrenceRepository(db, writes, { "occ-${n++}" }, settings), flaky, settings)
        assertFailsWith<IllegalStateException> { go { capturing.capture(readCapture("buy milk #home", day)) } }
        go { capturing.capture(readCapture("buy milk #home", day)) }
        assertEquals(listOf("buy milk"), now().agenda.titles())
        assertEquals("home", now().agenda.open.single().label?.name)
    }

    @Test
    fun aRepeatMarkerRepeatsFromTheDay() {
        val made = go { today.capture(readCapture("water plants *weekly", day)) } as Captured.Made
        assertEquals(Recurrence.Rule(RRule.parse("FREQ=WEEKLY")!!), go { items.item(made.itemId) }!!.recurrence)
        assertEquals(listOf("water plants"), go { today.today(LocalDate(2026, 12, 16)) }.agenda.titles())
    }

    @Test
    fun aKindM1DoesNotBuildMakesNothing() {
        assertEquals(Captured.NotYet(CaptureKind.JOURNAL), go { today.capture(readCapture("j slept badly", day)) })
        assertEquals(Captured.NoTitle, go { today.capture(readCapture("td #home fri", day)) })
        assertTrue(now().agenda.open.isEmpty())
        assertIs<List<*>>(go { labels.labels() }.also { assertTrue(it.isEmpty()) })
    }
}
