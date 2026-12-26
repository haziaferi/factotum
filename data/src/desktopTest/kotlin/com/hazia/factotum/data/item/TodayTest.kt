package com.hazia.factotum.data.item

import androidx.room.execSQL
import androidx.room.useWriterConnection
import androidx.sqlite.execSQL
import com.hazia.factotum.core.capture.CaptureKind
import com.hazia.factotum.core.capture.readCapture
import com.hazia.factotum.core.recurrence.EditChanges
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.createAtVersion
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
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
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
    protected var n = 0
    /** The clock every write is stamped by, in milliseconds. */
    protected var millis = 1_000L

    val day = LocalDate(2026, 12, 9)
    val yesterday = LocalDate(2026, 12, 8)
    val tomorrow = LocalDate(2026, 12, 10)

    @Before fun open() {
        db = openFactotumDatabase(File(tmp.root, "today.db")).database
        writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { millis } })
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

    /** Sets the clock to noon on [on], for what is read from a write's stamp. */
    fun noon(on: LocalDate) {
        millis = LocalDateTime(on, LocalTime(12, 0)).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    }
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

    private val daily = Recurrence.Rule(RRule.parse("FREQ=DAILY")!!)

    /** SPEC:R50: what was done, skipped or moved on a day stays so when the time changes, and Undo still finds it. */
    @Test
    fun whatWasDoneOnADayStaysWhenTheTimeChanges_SPEC_R50() {
        val occurrences = OccurrenceRepository(db, writes, { "edit-${n++}" }, settings)
        val id = go { items.createTask("stretch", yesterday, LocalTime(8, 0), recurrence = daily) }
        go {
            today.tick(now().agenda.open.single())
            occurrences.skip(id, LocalDateTime(tomorrow, LocalTime(8, 0)))
            occurrences.move(id, LocalDateTime(2026, 12, 11, 8, 0), LocalDate(2026, 12, 12))
            items.reschedule(id, yesterday, LocalTime(20, 0))
        }
        val row = now().agenda.done.single()
        assertEquals(LocalDateTime(day, LocalTime(20, 0)) to LocalTime(20, 0), row.occurrence to row.at)
        assertEquals(TodayZone(emptyList(), emptyList()), now().agenda.copy(done = emptyList()))
        assertEquals(listOf(0, 0, 2), listOf(10, 11, 12).map { d -> go { today.today(LocalDate(2026, 12, d)) }.agenda.open.size })
        assertEquals(false, go { today.tick(row) }, "done already")
        assertEquals(setOf(LocalDateTime(day, LocalTime(20, 0))), go { items.outcomes(id) }.keys)

        // One that does not say its day, from an older device, is read as its day's.
        go { db.useWriterConnection { it.execSQL("UPDATE completion SET occurrence_day = NULL") } }
        assertEquals(listOf(row), now().agenda.done)
        go { today.untick(row) }
        assertEquals(listOf("stretch"), now().agenda.titles())
        assertTrue(go { db.itemDao().completionsOf(id) }.isEmpty())
    }

    /** With two times a day, only the time that stays keeps what was done. */
    @Test
    fun withTwoTimesADayOnlyTheTimeThatStaysKeepsWhatWasDone_SPEC_R50() {
        val twice = Recurrence.Rule(RRule.parse("FREQ=DAILY;BYHOUR=8,20;BYMINUTE=0")!!)
        val morning = go { items.createTask("morning pill", yesterday, recurrence = twice) }
        val evening = go { items.createTask("evening pill", yesterday, recurrence = twice) }
        go {
            today.tick(now().agenda.open.single { it.itemId == morning && it.at == LocalTime(8, 0) })
            today.tick(now().agenda.open.single { it.itemId == evening && it.at == LocalTime(20, 0) })
            for (id in listOf(morning, evening)) {
                items.setRecurrence(id, daily)
                items.reschedule(id, yesterday, LocalTime(20, 0))
            }
        }
        assertEquals(listOf("morning pill") to listOf("evening pill"), now().agenda.titles() to now().agenda.done.map { it.title })
    }

    /** A screen drawn before the time changed on another device still ticks its day. */
    @Test
    fun aTickFromBeforeTheTimeChangedCountsForItsDay_SPEC_R50() {
        val id = go { items.createTask("stretch", yesterday, LocalTime(8, 0), recurrence = daily) }
        val drawn = now().agenda.open.single()
        go { items.reschedule(id, yesterday, LocalTime(20, 0)) }
        go { today.tick(drawn) }
        assertEquals(listOf("stretch"), now().agenda.done.map { it.title })
        assertEquals(listOf("stretch"), go { today.today(tomorrow) }.agenda.titles())
    }

    /** SPEC:R15: a database from before a completion said its day opens with what was done, which follows a changed time. */
    @Test
    fun aDatabaseFromBeforeSchema37KeepsWhatWasDone_SPEC_R50() {
        val file = File(tmp.root, "old.db")
        createAtVersion(file, 36) { c ->
            c.execSQL(
                "INSERT INTO item (id, kind, title, start_date, start_time, recurrence_kind, rrule, details_hlc, details_device, schedule_hlc, schedule_device, status, importance, status_hlc, status_device, label_hlc, label_device) " +
                    "VALUES ('walk', 'TASK', 'Walk', '2026-12-08', '08:00', 'RRULE', 'FREQ=DAILY', 1, 'A', 1, 'A', 'PENDING', 0, 1, 'A', 1, 'A')",
            )
            c.execSQL("INSERT INTO completion (id, item_id, occurrence, status, hlc, device) VALUES ('done', 'walk', '2026-12-09T08:00', 'DONE', 2, 'A')")
            c.execSQL("INSERT INTO tracker (id, name, type, polarity, sort_order, hlc, device, label_hlc, label_device) VALUES ('t', 'Pills', 'BOOLEAN', 'NEUTRAL', 0, 1, 'A', 1, 'A')")
            c.execSQL("INSERT INTO tracker_reading (id, tracker_id, at, bool_value, occurrence, hlc, device) VALUES ('log', 't', '2026-12-09T08:05', 1, '2026-12-09T08:00', 2, 'A')")
        }
        val old = openFactotumDatabase(file).database
        try {
            val held = LocalWrites(old, go { old.syncDao().loadClock("A") { 1_000 } })
            var k = 0
            val newId = { "new-${k++}" }
            val s = SettingsRepository(old, held, MemorySecretStore())
            val i = ItemRepository(old, held, newId)
            val t = TodayRepository(old, held, i, OccurrenceRepository(old, held, newId, s), LabelRepository(old, held, newId), s)
            assertEquals(listOf("Walk"), go { t.today(day) }.agenda.done.map { it.title })
            go { i.reschedule("walk", yesterday, LocalTime(20, 0)) }
            assertEquals(listOf("Walk"), go { t.today(day) }.agenda.done.map { it.title })
            val log = go { old.trackerDao().liveReadingsOf(listOf("t")) }.single()
            assertEquals(listOf("2026-12-09T08:00", null, null), listOf(log.occurrence, log.occurrenceDay, log.habitId))
        } finally {
            old.close()
        }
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

    /** SPEC:R248: whatever the setting says of the day's own, one of an earlier day waits in the earlier zone until it is Done. */
    @Test
    fun aStandaloneReminderOfAnEarlierDayWaitsUntilItIsDone_SPEC_R248() {
        noon(day)
        val meds = go { reminders.createStandalone("take meds", yesterday, LocalTime(21, 0)) }
        go { reminders.createStandalone("water plants", yesterday, LocalTime(9, 0), recurrence = daily) }
        for (shown in listOf(false, true)) {
            go { settings.set(Settings.SHOW_REMINDERS_ON_DAY, shown) }
            assertEquals(listOf("take meds"), now().earlier.titles(), "$shown")
        }
        assertTrue(go { today.tick(now().earlier.open.single()) })
        assertEquals(TaskStatus.DONE, go { items.item(meds) }?.status)
        assertEquals(emptyList(), go { reminders.firings() }.filter { it.itemId == meds })
        val row = now().earlier.done.single()
        go { today.untick(row) }
        assertEquals(listOf("take meds"), now().earlier.titles())
    }

    @Test
    fun aTaskShowsOnTheDayItIsDue_SPEC_R248() {
        go {
            items.createTask("tax form", tomorrow, LocalTime(10, 0), due = day)
            items.createTask("report", yesterday, LocalTime(9, 0), due = day)
            items.createTask("rent", day, LocalTime(8, 0), due = day)
            items.createTask("visa", due = day)
            items.createTask("passport", due = yesterday)
            items.createTask("later", due = tomorrow)
            items.createTask("stretch", tomorrow, due = day, recurrence = daily)
            items.setStatus(items.createTask("letter", due = day), TaskStatus.DONE)
        }
        val t = now()
        // Planned for another day it shows no time, which is that day's.
        assertEquals(mapOf("rent" to LocalTime(8, 0), "tax form" to null, "report" to null, "visa" to null), t.agenda.open.associate { it.title to it.at })
        assertEquals(setOf(day to true), t.agenda.open.map { it.day to it.due }.toSet())
        assertEquals(emptyList(), t.agenda.done)
        assertEquals(listOf(Triple("passport", yesterday, true)), t.earlier.open.map { Triple(it.title, it.day, it.due) })

        val next = go { today.today(tomorrow) }
        assertEquals(LocalTime(10, 0) to false, next.agenda.open.single { it.title == "tax form" }.let { it.at to it.due })
        assertEquals(true, next.agenda.open.single { it.title == "later" }.due)
        assertEquals(setOf("passport", "report", "rent", "visa"), next.earlier.titles().toSet())
    }

    /** SPEC:R248: what is ticked folds into the "Done today" of its zone, on the day it is ticked alone, so it can be put back. */
    @Test
    fun aTaskOfAnotherDayTickedTodayFoldsAndGoesBack_SPEC_R248() {
        noon(day)
        go {
            items.createTask("tax form", tomorrow, due = day)
            items.createTask("call the bank", yesterday)
            items.createTask("renew passport", LocalDate(2026, 12, 1))
        }
        now().let { t -> (t.agenda.open + t.earlier.open).forEach { go { today.tick(it) } } }
        val t = now()
        assertEquals(listOf("tax form") to listOf("renew passport", "call the bank"), t.agenda.done.map { it.title } to t.earlier.done.map { it.title })
        assertEquals(emptyList(), t.agenda.open + t.earlier.open)
        for (other in listOf(yesterday, tomorrow)) assertEquals(TodayZone(emptyList(), emptyList()), go { today.today(other) }.earlier)
        (t.agenda.done + t.earlier.done).forEach { go { today.untick(it) } }
        assertEquals(listOf("tax form") to listOf("renew passport", "call the bank"), now().let { it.agenda.titles() to it.earlier.titles() })
    }

    /** SPEC:R229: a task's length is no end time, on a repeating one's row either. */
    @Test
    fun aTasksLengthIsNoEnd_SPEC_R229() {
        go {
            items.setLength(items.createTask("report", day, LocalTime(9, 0)), 240)
            items.setLength(items.createTask("stretch", day, LocalTime(8, 0), recurrence = daily), 15)
        }
        assertEquals(listOf(null, null), now().agenda.open.map { it.endTime })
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
