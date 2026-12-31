package com.hazia.factotum.data.reminder

import androidx.room.execSQL
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.FixedSettings
import com.hazia.factotum.data.isConstraintViolation
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.ItemRepository
import com.hazia.factotum.data.item.Outcome
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.settings.MemorySecretStore
import com.hazia.factotum.data.settings.SettingsRepository
import com.hazia.factotum.data.sync.loadClock
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.sync.FolderLayout
import com.hazia.factotum.data.sync.RecordCodec
import com.hazia.factotum.data.sync.RowRecord
import com.hazia.factotum.data.sync.World
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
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

/** ADR 03's cases (`decisions/cases/03-reminder.jsonl`) against the real database and repositories. */
class ReminderCasesTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: FactotumDatabase
    private lateinit var items: ItemRepository
    private lateinit var reminders: ReminderRepository

    @Before fun open() {
        db = openFactotumDatabase(File(tmp.root, "reminders.db")).database
        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val newId = { "id-${n++}" }
        items = ItemRepository(db, writes, newId)
        reminders = ReminderRepository(db, writes, newId, FixedSettings())
    }

    @After fun close() = db.close()

    private fun firesAt(reminderId: String): LocalDateTime? = runBlocking { reminders.firings() }.singleOrNull { it.reminderId == reminderId }?.at

    @Test
    fun tendrilFollowsItem_aReminderMovesWithItsTask() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }
        assertEquals(LocalDateTime(MONDAY, LocalTime(13, 55)), firesAt(reminder))

        runBlocking { items.reschedule(task, MONDAY, LocalTime(16, 0)) }

        assertEquals(LocalDateTime(MONDAY, LocalTime(15, 55)), firesAt(reminder))
    }

    /** SPEC:R50: done at 08:00 and then set to 20:00, a daily task rings again the next day, not that evening. */
    @Test
    fun aDayDoneDoesNotRingAtItsNewTime_SPEC_R50() {
        val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
        val task = runBlocking { items.createTask("stretch", MONDAY, LocalTime(8, 0), recurrence = daily) }
        val reminder = runBlocking { reminders.add(task, 0) }
        runBlocking { items.resolve(task, LocalDateTime(MONDAY, LocalTime(8, 0)), Outcome.DONE) }
        runBlocking { items.reschedule(task, MONDAY, LocalTime(20, 0)) }
        assertEquals(LocalDateTime(TUESDAY, LocalTime(20, 0)), firesAt(reminder))
    }

    /** Set to 01:00 with the day starting at 04:00, Monday's is the one that night: done already, so Tuesday's night is next. */
    @Test
    fun aDayDoneDoesNotRingThatNight_SPEC_R50() {
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val settings = SettingsRepository(db, writes, MemorySecretStore())
        runBlocking { settings.set(Settings.DAY_START, LocalTime(4, 0)) }
        val owl = ReminderRepository(db, writes, { "owl" }, settings)
        val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
        val task = runBlocking { items.createTask("stretch", MONDAY, LocalTime(8, 0), recurrence = daily) }
        val reminder = runBlocking { owl.add(task, 0) }
        runBlocking { items.resolve(task, LocalDateTime(MONDAY, LocalTime(8, 0)), Outcome.DONE) }
        runBlocking { items.reschedule(task, MONDAY, LocalTime(1, 0)) }
        val next = runBlocking { owl.firings(after = LocalDateTime(MONDAY, LocalTime(9, 0))) }.single { it.reminderId == reminder }.at
        assertEquals(LocalDateTime(TUESDAY.plus(1, DateTimeUnit.DAY), LocalTime(1, 0)), next)
    }

    @Test
    fun tendrilAnchorDateOnly_theDayBeforeAtNine() {
        val task = runBlocking { items.createTask("tax form", MONDAY) }

        val reminder = runBlocking { reminders.add(task, -24 * 60, anchor = LocalTime(9, 0)) }

        assertEquals(LocalDateTime(LocalDate(2026, 10, 4), LocalTime(9, 0)), firesAt(reminder))
    }

    /** SPEC:R56: 09:00 stands in for the time an item no longer has, so its reminder stays in the morning, not the night before. */
    @Test
    fun aReminderOfAnItemWhoseTimeWasTakenOffCountsFromNine_SPEC_R56() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val before = runBlocking { reminders.add(task, -10) }
        val atTheTime = runBlocking { reminders.add(task, 0) }
        val own = runBlocking { reminders.add(task, 0, anchor = LocalTime(18, 0)) }

        runBlocking { items.reschedule(task, MONDAY) }

        assertEquals(LocalDateTime(MONDAY, LocalTime(8, 50)), firesAt(before))
        assertEquals(LocalDateTime(MONDAY, LocalTime(9, 0)), firesAt(atTheTime))
        assertEquals(LocalDateTime(MONDAY, LocalTime(18, 0)), firesAt(own), "its own time of day was passed over")
    }

    /** SPEC:R53, R250: a reminder made without saying how it alerts is of the kind this device's setting gives; one that says is as it says. */
    @Test
    fun aNewReminderIsOfTheKindTheSettingGives_SPEC_R53() {
        val w = World(tmp.newFolder("world"), 1)
        try {
            val a = w.Device("A")
            fun kindOf(id: String) = runBlocking { a.reminders.alertOf(id) }?.kind
            val task = runBlocking { a.items.createTask("call", MONDAY, LocalTime(14, 0)) }
            assertEquals(AlertKind.NOTIFICATION, kindOf(runBlocking { a.reminders.add(task, -5) }), "as it comes")

            runBlocking { a.settings.set(Settings.DEFAULT_ALERT_KIND, "ALARM") }

            val alarm = runBlocking { a.reminders.add(task, -10) }
            assertEquals(AlertKind.ALARM, kindOf(alarm))
            assertEquals(true, runBlocking { a.reminders.upcomingOf(alarm) }?.on, "a new ALARM's notice is on")
            val pills = runBlocking { a.reminders.createStandalone("pills", MONDAY, LocalTime(8, 0)) }
            assertEquals(AlertKind.ALARM, kindOf(runBlocking { a.reminders.remindersOf(pills) }.single()))
            assertEquals(AlertKind.NOTIFICATION, kindOf(runBlocking { a.reminders.add(task, 0, alert = Alert()) }))
        } finally {
            w.close()
        }
    }

    /**
     * SPEC:R60: of the firings a phone missed, each reminder's latest counts: one done, skipped or silenced is not one,
     * and one snoozed counts at its snooze, or not yet while that is still to come.
     */
    @Test
    fun ofTheFiringsMissedEachRemindersLatestCounts_SPEC_R60() {
        val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
        fun on(day: Int, h: Int, m: Int = 0) = LocalDateTime(MONDAY.plus(day, DateTimeUnit.DAY), LocalTime(h, m))
        val pills = runBlocking { items.createTask("pills", MONDAY, LocalTime(8, 0), recurrence = daily) }
        val r = runBlocking { reminders.add(pills, 0) }
        val once = runBlocking { reminders.add(items.createTask("call", MONDAY, LocalTime(14, 0)), -5) }
        fun missed(after: LocalDateTime, until: LocalDateTime) = runBlocking { reminders.missed(after, until) }.associate { it.reminderId to (it.at to it.of) }
        fun at(t: LocalDateTime) = t to t

        assertEquals(mapOf(r to at(on(4, 8)), once to at(on(0, 13, 55))), missed(on(0, 7), on(4, 13)))
        assertEquals(mapOf(r to at(on(400, 8)), once to at(on(0, 13, 55))), missed(on(0, 7), on(400, 8)), "the end counts")
        assertEquals(emptyMap(), missed(on(4, 8), on(4, 13)), "one already read was missed again")

        runBlocking { items.resolve(pills, on(4, 8), Outcome.DONE) }
        runBlocking { reminders.silence(r, on(3, 8)) }
        assertEquals(at(on(2, 8)), missed(on(0, 7), on(4, 13))[r], "one done or silenced was missed")

        runBlocking { reminders.snooze(r, on(2, 8), on(2, 8, 10)) }
        assertEquals(on(2, 8, 10) to on(2, 8), missed(on(0, 7), on(4, 13))[r], "the snoozed firing does not count at its snooze")
        assertEquals(null, missed(on(0, 7), on(2, 8, 5))[r], "the snoozed firing's day before was missed while the snooze is still to come")
        // "Later" on a notice snoozes a firing yet to come (SPEC:R225): one before it, missed meanwhile, still counts.
        runBlocking { reminders.snooze(r, on(3, 8), on(3, 8, 10)) }
        runBlocking { reminders.silence(r, on(5, 8)) }
        assertEquals(at(on(2, 8)), missed(on(1, 9), on(2, 9))[r], "a firing before the one snoozed ahead was lost")
    }

    /**
     * SPEC:R60, R225: the firings a phone sets ahead: each reminder's through a day, and the first beyond it; of an
     * item's reminders, those of one occurrence together, however far their offsets lie apart. Each names its
     * occurrence's day, the personal one (SPEC:R94).
     */
    @Test
    fun theFiringsToComeHoldEveryReminderOfAnOccurrence_SPEC_R225() {
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        var n = 0
        val early = ReminderRepository(db, writes, { "early-${n++}" }, FixedSettings(start = LocalTime(4, 0)))
        fun on(day: Int, h: Int, m: Int = 0) = LocalDateTime(MONDAY.plus(day, DateTimeUnit.DAY), LocalTime(h, m))
        val weekly = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=WEEKLY")))
        val bins = runBlocking { items.createTask("bins", MONDAY.plus(1, DateTimeUnit.DAY), LocalTime(1, 0), recurrence = weekly) }
        val ahead = runBlocking { early.add(bins, -3 * 1440) }
        val atTheTime = runBlocking { early.add(bins, 0) }

        // From Tuesday night, after this week's: next week's reminder is on Saturday, four days on, and its time on Tuesday, seven.
        val coming = runBlocking { early.coming(after = on(1, 2), through = on(6, 0)) }

        assertEquals(listOf(on(5, 1), on(12, 1)), coming.filter { it.reminderId == ahead }.map { it.at })
        assertEquals(listOf(on(8, 1), on(15, 1)), coming.filter { it.reminderId == atTheTime }.map { it.at }, "the occurrence's own time is missing")
        assertEquals(coming.sortedBy { it.at }, coming)
        // 01:00 on Tuesday, before the day starts at 04:00, is still Monday's.
        assertEquals(setOf(MONDAY.plus(7, DateTimeUnit.DAY)), coming.filter { it.occurrence?.at == on(8, 1) }.map { it.day }.toSet())
        val form = runBlocking { early.add(items.createTask("tax form", MONDAY), -1440) }
        assertEquals(MONDAY, runBlocking { early.firings() }.single { it.reminderId == form }.day, "a whole day is its own date")
    }

    @Test
    fun aRestoredStandaloneReminderFiresAgainWithTheReminderItsDeletionTook() {
        val pills = runBlocking { reminders.createStandalone("pills", MONDAY, LocalTime(8, 0)) }
        val reminder = runBlocking { reminders.remindersOf(pills) }.single()
        val fires = firesAt(reminder)

        // Its last reminder deleted, the item goes with it, in one stamp; restoring the item brings both back.
        runBlocking { reminders.delete(reminder) }
        assertEquals(null, firesAt(reminder))
        assertEquals(listOf(pills), runBlocking { items.trashed() }.map { it.id })
        runBlocking { items.restore(pills) }
        assertEquals(fires, firesAt(reminder))

        runBlocking { items.delete(pills) }
        assertEquals(null, firesAt(reminder))
        runBlocking { items.restore(pills) }
        assertEquals(fires, firesAt(reminder))
    }

    @Test
    fun tendrilCascade_aDeletedTaskSilencesItsReminderAndAPurgedOneRemovesIt() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }

        runBlocking { items.delete(task) }
        assertEquals(null, firesAt(reminder))

        runBlocking { items.purge(task) }
        assertEquals(null, runBlocking { reminders.alertOf(reminder) })
    }

    @Test
    fun tendrilQuietWhenDone_aDoneTasksReminderNoLongerFires() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }

        runBlocking { items.setStatus(task, TaskStatus.DONE) }

        assertEquals(null, firesAt(reminder))
    }

    @Test
    fun aSkippedTasksReminderNoLongerFires_SPEC_R56() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }

        runBlocking { items.setStatus(task, TaskStatus.SKIPPED) }
        assertEquals(null, firesAt(reminder))

        runBlocking { items.setStatus(task, TaskStatus.PENDING) }
        assertEquals(LocalDateTime(MONDAY, LocalTime(13, 55)), firesAt(reminder))
    }

    /** SPEC:R56: the offset is wall-clock minutes, on the days the clocks change too. In Rome they skip 02:00 to 03:00 on 29 March 2026 and repeat it on 25 October. */
    @Test
    fun anOffsetIsWallClockMinutesOnTheDaysTheClocksChange_SPEC_R56() {
        val spring = LocalDate(2026, 3, 29)
        val autumn = LocalDate(2026, 10, 25)
        fun fires(day: LocalDate, at: LocalTime, offset: Long) = requireNotNull(firesAt(runBlocking { reminders.add(items.createTask("call", day, at), offset) }))
        for (day in listOf(spring, autumn)) {
            assertEquals(LocalDateTime(day, LocalTime(13, 55)), fires(day, LocalTime(14, 0), -5))
            assertEquals(LocalDateTime(day, LocalTime(0, 30)), fires(day, LocalTime(4, 30), -4 * 60), "four hours by the clock's face")
        }
        // A time in the hour skipped is read as an hour later: after the start it announces.
        val skipped = fires(spring, LocalTime(3, 0), -5)
        assertEquals(LocalDateTime(spring, LocalTime(2, 55)), skipped)
        val rome = TimeZone.of("Europe/Rome")
        assertEquals(LocalDateTime(spring, LocalTime(3, 55)), skipped.toInstant(rome).toLocalDateTime(rome))
    }

    /** SPEC:R208: a reminder counts as set while it and its item are live and the item is pending, as firings count it. */
    @Test
    fun aReminderIsSetWhileItsItemIsPendingAndNotWhenDone() {
        assertEquals(false, runBlocking { reminders.anySet() })
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        runBlocking { reminders.add(task, -5) }
        assertEquals(true, runBlocking { reminders.anySet() })

        runBlocking { items.setStatus(task, TaskStatus.DONE) }

        assertEquals(false, runBlocking { reminders.anySet() })
    }

    @Test
    fun chronicleStandalone_aReminderWithNothingOnTheCalendarFiresWithItsText() {
        val pills = runBlocking { reminders.createStandalone("take pills", MONDAY, LocalTime(8, 0)) }

        val item = runBlocking { items.item(pills) }!!
        assertEquals(ItemKind.REMINDER, item.kind)
        assertEquals("take pills", item.title)
        assertEquals(listOf(LocalDateTime(MONDAY, LocalTime(8, 0))), runBlocking { reminders.firings() }.map { it.at })
    }

    @Test
    fun chronicleAlertSettings_storedPerReminderAndUnknownValuesRefused() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val alarm = Alert(AlertKind.ALARM, nagRepeats = 3, nagMinutes = 10, sound = "", vibration = "long", mode = AlertMode.ALERT, skin = "dark", exact = true)

        val reminder = runBlocking { reminders.add(task, -5, alert = alarm) }

        assertEquals(alarm, runBlocking { reminders.alertOf(reminder) })
        refused("UPDATE reminder SET alert_kind = 'SIREN' WHERE id = '$reminder'")
        refused("UPDATE reminder SET mode = 'LOUD' WHERE id = '$reminder'")
        refused("UPDATE reminder SET nag_repeats = -1 WHERE id = '$reminder'")
    }

    @Test
    fun mnemoStandaloneDone_theRowStaysAndStopsFiring() {
        val pills = runBlocking { reminders.createStandalone("take pills", MONDAY, LocalTime(8, 0)) }

        runBlocking { items.setStatus(pills, TaskStatus.DONE) }

        assertEquals(TaskStatus.DONE, runBlocking { items.item(pills) }?.status)
        assertEquals(1, runBlocking { reminders.remindersOf(pills) }.size)
        assertEquals(emptyList(), runBlocking { reminders.firings() })
    }

    @Test
    fun sharedNoHalfLink_aReminderNamingNoItemOrAMissingOneIsRefused() {
        refused(
            "INSERT INTO reminder(id, item_id, offset_min, alert_kind, nag_repeats, mode, exact, alert_hlc, alert_device, status_hlc, status_device) " +
                "VALUES ('r', NULL, 0, 'NOTIFICATION', 0, 'SCHEDULE', 0, 1, 'A', 1, 'A')",
        )
        // ADR 02's tendril-reminder-fk: the foreign key refuses a reminder on an item that is not there.
        refused(
            "INSERT INTO reminder(id, item_id, offset_min, alert_kind, nag_repeats, mode, exact, alert_hlc, alert_device, status_hlc, status_device) " +
                "VALUES ('r', 'nothing', 0, 'NOTIFICATION', 0, 'SCHEDULE', 0, 1, 'A', 1, 'A')",
        )
    }

    @Test
    fun sharedOneRecurrenceHome_theReminderTableHoldsNoRepeat() {
        val columns = runBlocking {
            db.useReaderConnection { c -> c.usePrepared("PRAGMA table_info(reminder)") { s -> buildList { while (s.step()) add(s.getText(1)) } } }
        }

        // nag_repeats counts a nag's repeats within one firing; it is not a recurrence.
        assertTrue(columns.none { it.startsWith("repeat") || "rrule" in it || "recur" in it }, columns.toString())
    }

    @Test
    fun sharedTimelineUnchanged_standaloneRemindersShowOnlyWhenAsked() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val pills = runBlocking { reminders.createStandalone("take pills", MONDAY, LocalTime(8, 0)) }

        assertEquals(listOf(task), runBlocking { items.day(MONDAY, showReminders = false) }.map { it.id })
        assertEquals(listOf(pills, task), runBlocking { items.day(MONDAY, showReminders = true) }.map { it.id })
    }

    /** SPEC:R226: a reminder takes the PERSONAL setting's snooze length when made, and keeps its own once changed. */
    @Test
    fun aReminderSnoozesByTheLengthItWasMadeWithUntilItIsChanged_SPEC_R226() {
        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val fives = ReminderRepository(db, writes, { "five-${n++}" }, FixedSettings(snooze = 5))
        val task = runBlocking { items.createTask("pills", MONDAY, LocalTime(8, 0)) }
        val pills = runBlocking { fives.add(task, 0) }
        val bins = runBlocking { reminders.add(task, -60) }
        val standalone = runBlocking { fives.remindersOf(fives.createStandalone("water", MONDAY, LocalTime(9, 0))) }.single()

        assertEquals(5, runBlocking { reminders.snoozeOf(pills) })
        assertEquals(10, runBlocking { reminders.snoozeOf(bins) })
        assertEquals(5, runBlocking { reminders.snoozeOf(standalone) })

        runBlocking { reminders.setSnooze(bins, 30) }
        assertEquals(30, runBlocking { reminders.snoozeOf(bins) })
        // The page lists them soonest first: the bins an hour before, then the pills.
        assertEquals(listOf(30L, 5L), runBlocking { reminders.of(task) }.map { it.snoozeMin })

        for (bad in listOf(0L, 121L)) {
            assertFailsWith<IllegalArgumentException> { runBlocking { reminders.setSnooze(bins, bad) } }
            assertFailsWith<IllegalArgumentException> { runBlocking { reminders.add(task, 0, snoozeMinutes = bad) } }
        }
        assertEquals(30, runBlocking { reminders.snoozeOf(bins) })
    }

    /** SPEC:R226, R41: a reminder from before snooze lengths has no snooze group, reads 10 minutes, and gains the group when set. */
    @Test
    fun aReminderFromBeforeSnoozeLengthsReadsTenMinutes_SPEC_R226() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }
        runBlocking { db.useWriterConnection { it.execSQL("UPDATE reminder SET snooze_min = NULL, snooze_hlc = NULL, snooze_device = NULL") } }

        val old = runBlocking { db.reminderDao().reminders(listOf(reminder)) }.single()
        assertEquals(null, old.toRow().groups[SNOOZE], "a line from before lengths gained a snooze group on reading")
        assertEquals(old, old.toRow().toReminderEntity())
        assertEquals(10, runBlocking { reminders.snoozeOf(reminder) })
        assertEquals(10, runBlocking { reminders.of(task) }.single().snoozeMin)

        runBlocking { reminders.setSnooze(reminder, 15) }
        assertEquals(15, runBlocking { reminders.snoozeOf(reminder) })
        assertEquals(15L, runBlocking { db.reminderDao().reminders(listOf(reminder)) }.single().toRow().groups[SNOOZE]?.values?.get("snooze_min"))
    }

    /** SPEC:R226: a length outside 1 to 120 minutes is refused by the database, and a synced line holding one does not fit. */
    @Test
    fun aSnoozeLengthOutsideItsRangeIsRefusedEverywhere_SPEC_R226() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }
        for (bad in listOf(0, 121)) {
            val e = runCatching { runBlocking { db.useWriterConnection { it.execSQL("UPDATE reminder SET snooze_min = $bad") } } }.exceptionOrNull()
            assertTrue(e != null && isConstraintViolation(e),"the database took a $bad-minute snooze")
            assertFailsWith<IllegalArgumentException> { runBlocking { reminders.setSnooze(reminder, bad.toLong()) } }
            assertFailsWith<IllegalArgumentException> { runBlocking { reminders.update(ItemReminder(reminder, -5, null, AlertKind.NOTIFICATION, bad.toLong())) } }
            assertFailsWith<IllegalArgumentException> { runBlocking { reminders.add(task, -10, snoozeMinutes = bad.toLong()) } }
        }
        val row = runBlocking { db.reminderDao().reminders(listOf(reminder)) }.single().toRow()
        val bad = row.copy(groups = row.groups + (SNOOZE to row.groups.getValue(SNOOZE).copy(values = mapOf("snooze_min" to 0L))))
        assertFailsWith<IllegalArgumentException> { bad.toReminderEntity() }
    }

    /** SPEC:R250: a page removes a standalone reminder's reminders, but never its last, which would take the item. */
    @Test
    fun aPageNeverRemovesAStandaloneRemindersLastReminder_SPEC_R250() {
        val bins = runBlocking { reminders.createStandalone("bins", MONDAY, LocalTime(7, 0)) }
        val atTheTime = runBlocking { reminders.remindersOf(bins) }.single()
        val evening = runBlocking { reminders.add(bins, -660) }
        runBlocking { reminders.delete(atTheTime, keepItem = true) }
        assertEquals(listOf(evening), runBlocking { reminders.remindersOf(bins) })
        assertFailsWith<IllegalArgumentException> { runBlocking { reminders.delete(evening, keepItem = true) } }
        assertEquals(listOf(evening), runBlocking { reminders.remindersOf(bins) })
        assertEquals(false, runBlocking { items.item(bins) }?.deleted)
    }

    /** M1 step 3: a reminder's page saves its timing, kind and length in one change, and Undo of a removal brings it back. */
    @Test
    fun aReminderIsSavedInOneChangeAndARemovedOneComesBack() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }
        val stamp = { runBlocking { db.reminderDao().reminders(listOf(reminder)) }.single().alertHlc }
        val before = stamp()

        runBlocking { reminders.update(ItemReminder(reminder, -30, null, AlertKind.ALARM, 20)) }
        assertEquals(listOf(ItemReminder(reminder, -30, null, AlertKind.ALARM, 20)), runBlocking { reminders.of(task) })
        assertTrue(stamp() > before)
        assertEquals(LocalDateTime(MONDAY, LocalTime(13, 30)), firesAt(reminder))

        runBlocking { reminders.delete(reminder) }
        assertEquals(emptyList(), runBlocking { reminders.of(task) })
        assertFailsWith<IllegalArgumentException> { runBlocking { reminders.update(ItemReminder(reminder, 0, null, AlertKind.ALARM, 20)) } }
        runBlocking { reminders.restore(reminder) }
        assertEquals(LocalDateTime(MONDAY, LocalTime(13, 30)), firesAt(reminder))
    }

    @Test
    fun aReminderOnAnItemWithNoDateIsRefused() {
        val task = runBlocking { items.createTask("someday") }

        assertFailsWith<IllegalArgumentException> { runBlocking { reminders.add(task, -5) } }
    }

    @Test
    fun aSnoozeMovesTheFiringAndLeavesTheItemsTimeAlone() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }

        runBlocking { reminders.snooze(reminder, firesAt(reminder)!!, LocalDateTime(MONDAY, LocalTime(14, 10))) }

        assertEquals(LocalDateTime(MONDAY, LocalTime(14, 10)), firesAt(reminder))
        assertEquals(LocalTime(14, 0), runBlocking { items.item(task) }?.at)
    }

    /** SPEC:R57: a snooze made on one device holds on the other, and the item's new time, set there, replaces it on both. */
    @Test
    fun aSnoozeReachesThePeerAndANewTimeThereReplacesItOnBoth_SPEC_R57() {
        val w = World(tmp.newFolder("world"), 1)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val task = runBlocking { a.items.createTask("pills", MONDAY, LocalTime(8, 0)) }
            val reminder = runBlocking { a.reminders.add(task, 0) }
            w.settle(listOf(a, b))
            fun World.Device.at() = runBlocking { reminders.firings() }.single { it.reminderId == reminder }.at

            runBlocking { a.reminders.snooze(reminder, LocalDateTime(MONDAY, LocalTime(8, 0)), LocalDateTime(MONDAY, LocalTime(8, 10))) }
            w.settle(listOf(a, b))
            assertEquals(LocalDateTime(MONDAY, LocalTime(8, 10)), b.at(), "the snooze did not reach B")
            assertEquals(LocalTime(8, 0), runBlocking { b.items.item(task) }?.at)

            w.syncthing.now = 10
            runBlocking { b.items.reschedule(task, MONDAY, LocalTime(9, 0)) }
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(LocalDateTime(MONDAY, LocalTime(9, 0)), d.at(), d.name)
        } finally {
            w.close()
        }
    }

    /** SPEC:R58: a reminder added on one device while the item lost its date on another is kept on both, silent until the item has a date again. */
    @Test
    fun aReminderWhoseItemLostItsDateElsewhereIsKeptSilent_SPEC_R58() {
        val w = World(tmp.newFolder("world"), 1)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            val task = runBlocking { a.items.createTask("pills", MONDAY, LocalTime(8, 0)) }
            w.settle(listOf(a, b))
            w.syncthing.now = 10
            runBlocking { a.items.reschedule(task, null) }
            val reminder = runBlocking { b.reminders.add(task, 0) }
            w.settle(listOf(a, b))

            for (d in listOf(a, b)) {
                assertNull(runBlocking { d.items.item(task) }?.start, d.name)
                assertEquals(listOf(reminder), runBlocking { d.reminders.of(task) }.map { it.id }, d.name)
                assertEquals(emptyList(), runBlocking { d.reminders.firings() }, d.name)
            }
            w.syncthing.now = 20
            runBlocking { a.items.reschedule(task, MONDAY, LocalTime(9, 0)) }
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) assertEquals(LocalDateTime(MONDAY, LocalTime(9, 0)), runBlocking { d.reminders.firings() }.single().at, d.name)
        } finally {
            w.close()
        }
    }

    /**
     * SPEC:R57: a snoozed firing snoozed again moves again. The snooze names the firing it stands for,
     * not the snooze time, which is no firing of the reminder and would be dropped as stale.
     */
    @Test
    fun aSnoozedFiringSnoozedAgainMovesAgain() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }
        val first = runBlocking { reminders.firings() }.single { it.reminderId == reminder }
        runBlocking { reminders.snooze(reminder, first.of, LocalDateTime(MONDAY, LocalTime(14, 10))) }

        val snoozed = runBlocking { reminders.firings() }.single { it.reminderId == reminder }
        assertEquals(LocalDateTime(MONDAY, LocalTime(14, 10)), snoozed.at)
        assertEquals(first.at, snoozed.of)

        runBlocking { reminders.snooze(reminder, snoozed.of, LocalDateTime(MONDAY, LocalTime(14, 20))) }
        assertEquals(LocalDateTime(MONDAY, LocalTime(14, 20)), firesAt(reminder))
    }

    @Test
    fun aSnoozeFromBeforeARescheduleNoLongerApplies() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }
        runBlocking { reminders.snooze(reminder, firesAt(reminder)!!, LocalDateTime(MONDAY, LocalTime(14, 10))) }

        runBlocking { items.reschedule(task, LocalDate(2026, 10, 6), LocalTime(9, 0)) }

        assertEquals(LocalDateTime(LocalDate(2026, 10, 6), LocalTime(8, 55)), firesAt(reminder))
    }

    @Test
    fun aRescheduleThatDoesNotPassTheSnoozeStillMovesTheFiring() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }
        runBlocking { reminders.snooze(reminder, firesAt(reminder)!!, LocalDateTime(LocalDate(2026, 10, 6), LocalTime(9, 0))) }

        runBlocking { items.reschedule(task, MONDAY, LocalTime(18, 0)) }

        assertEquals(LocalDateTime(MONDAY, LocalTime(17, 55)), firesAt(reminder))
        // The snooze was of the old firing: it does not ring once the new one has.
        assertEquals(emptyList(), runBlocking { reminders.firings(after = LocalDateTime(MONDAY, LocalTime(17, 55))) })
    }

    @Test
    fun aRetimedReminderDropsItsSnooze() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }
        runBlocking { reminders.snooze(reminder, firesAt(reminder)!!, LocalDateTime(MONDAY, LocalTime(14, 30))) }

        runBlocking { reminders.retime(reminder, -60) }

        assertEquals(LocalDateTime(MONDAY, LocalTime(13, 0)), firesAt(reminder))
        assertEquals(emptyList(), runBlocking { reminders.firings(after = LocalDateTime(MONDAY, LocalTime(13, 0))) })
    }

    @Test
    fun anItemWithRemindersKeepsItsStartDate() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        runBlocking { reminders.add(task, -5) }

        assertFailsWith<IllegalArgumentException> { runBlocking { items.reschedule(task, null) } }
        assertEquals(MONDAY, runBlocking { items.item(task) }?.start)
    }

    @Test
    fun aReminderOnADeletedItemIsRefused() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        runBlocking { items.delete(task) }

        assertFailsWith<IllegalArgumentException> { runBlocking { reminders.add(task, -5) } }
    }

    @Test
    fun deletingAStandaloneRemindersOnlyReminderDeletesItsItem() {
        val pills = runBlocking { reminders.createStandalone("take pills", MONDAY, LocalTime(8, 0)) }

        runBlocking { reminders.delete(runBlocking { reminders.remindersOf(pills) }.single()) }

        assertTrue(runBlocking { items.item(pills) }!!.deleted)
    }

    @Test
    fun secondsSurviveTheOffset() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0, 30)) }

        val reminder = runBlocking { reminders.add(task, -5) }

        assertEquals(LocalDateTime(MONDAY, LocalTime(13, 55, 30)), firesAt(reminder))
    }

    @Test
    fun firingsAfterTheGivenTimeLeaveOutThePast() {
        val early = runBlocking { reminders.createStandalone("early", MONDAY, LocalTime(8, 0)) }
        val late = runBlocking { reminders.createStandalone("late", MONDAY, LocalTime(20, 0)) }

        val next = runBlocking { reminders.firings(after = LocalDateTime(MONDAY, LocalTime(12, 0))) }

        assertEquals(listOf(late), next.map { it.itemId })
        assertTrue(early != late)
    }

    @Test
    fun aDeletedReminderNoLongerFires() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5) }

        runBlocking { reminders.delete(reminder) }

        assertEquals(null, firesAt(reminder))
    }

    @Test
    fun aStandaloneReminderNeedsATime() {
        val pills = runBlocking { reminders.createStandalone("take pills", MONDAY, LocalTime(8, 0)) }

        refused("UPDATE item SET start_time = NULL WHERE id = '$pills'")
    }

    /** SPEC:R225: a new ALARM's notice is on and a NOTIFICATION's off, at the PERSONAL settings' lead and loudness, kept apart. */
    @Test
    fun aNewRemindersNoticeIsOnForAnAlarmAtTheSettingsLeadAndLoudness_SPEC_R225() {
        var n = 0
        val writes = LocalWrites(db, runBlocking { db.syncDao().loadClock("A") { 1_000 } })
        val loud = ReminderRepository(db, writes, { "loud-${n++}" }, FixedSettings(lead = 30, loudness = Loudness.SOUND))
        val task = runBlocking { items.createTask("bins", MONDAY, LocalTime(7, 0)) }
        val alarm = runBlocking { loud.add(task, 0, alert = Alert(AlertKind.ALARM)) }
        val note = runBlocking { loud.add(task, -60) }
        val pills = runBlocking { loud.remindersOf(loud.createStandalone("pills", MONDAY, LocalTime(8, 0), Alert(AlertKind.ALARM))) }.single()
        val plain = runBlocking { reminders.add(task, -5, alert = Alert(AlertKind.ALARM)) }

        assertEquals(Upcoming(on = true, leadMin = 30, loudness = Loudness.SOUND, merge = false), runBlocking { reminders.upcomingOf(alarm) })
        assertEquals(Upcoming(on = false, leadMin = 30, loudness = Loudness.SOUND, merge = false), runBlocking { reminders.upcomingOf(note) })
        assertEquals(Upcoming(on = true, leadMin = 30, loudness = Loudness.SOUND), runBlocking { reminders.upcomingOf(pills) })
        assertEquals(Upcoming(on = true), runBlocking { reminders.upcomingOf(plain) }, "the defaults: an hour ahead, quiet")

        runBlocking { reminders.setUpcoming(note, Upcoming(on = true, leadMin = 1440, loudness = Loudness.POP_UP)) }
        assertEquals(Upcoming(on = true, leadMin = 1440, loudness = Loudness.POP_UP), runBlocking { reminders.upcomingOf(note) })
    }

    /** SPEC:R225, R41: a reminder from before the group reads on for an ALARM and off for a NOTIFICATION, 60 minutes, quiet, apart; and gains the group when set. */
    @Test
    fun aReminderFromBeforeTheUpcomingGroupReadsItsKindsNotice_SPEC_R225() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val alarm = runBlocking { reminders.add(task, -5, alert = Alert(AlertKind.ALARM)) }
        val note = runBlocking { reminders.add(task, -10) }
        runBlocking {
            db.useWriterConnection {
                it.execSQL(
                    "UPDATE reminder SET upcoming_on = NULL, upcoming_lead_min = NULL, upcoming_loudness = NULL, upcoming_merge = NULL, " +
                        "upcoming_silenced = NULL, upcoming_hlc = NULL, upcoming_device = NULL",
                )
            }
        }

        val old = runBlocking { db.reminderDao().reminders(listOf(alarm)) }.single()
        assertEquals(null, old.toRow().groups[UPCOMING], "a line from before the group gained it on reading")
        assertEquals(old, old.toRow().toReminderEntity())
        assertEquals(Upcoming(on = true, leadMin = 60, loudness = Loudness.QUIET, merge = false), runBlocking { reminders.upcomingOf(alarm) })
        assertEquals(Upcoming(on = false), runBlocking { reminders.upcomingOf(note) })

        runBlocking { reminders.setUpcoming(note, Upcoming(on = true, leadMin = 15)) }
        assertEquals(Upcoming(on = true, leadMin = 15), runBlocking { reminders.upcomingOf(note) })
        runBlocking { reminders.silence(alarm, LocalDateTime(MONDAY, LocalTime(13, 55))) }
        assertEquals(Upcoming(on = true), runBlocking { reminders.upcomingOf(alarm) }, "silencing a firing changed the notice of a reminder from before the group")
    }

    /** SPEC:R225: a lead outside 5 minutes to 24 hours, or an unknown loudness, is refused by the database and in a synced line. */
    @Test
    fun anUpcomingLeadOrLoudnessOutsideItsValuesIsRefusedEverywhere_SPEC_R225() {
        val task = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)) }
        val reminder = runBlocking { reminders.add(task, -5, alert = Alert(AlertKind.ALARM)) }
        for (bad in listOf(4L, 1441L)) {
            val e = runCatching { runBlocking { db.useWriterConnection { it.execSQL("UPDATE reminder SET upcoming_lead_min = $bad") } } }.exceptionOrNull()
            assertTrue(e != null && isConstraintViolation(e), "the database took a $bad-minute lead")
            assertFailsWith<IllegalArgumentException> { runBlocking { reminders.setUpcoming(reminder, Upcoming(on = true, leadMin = bad)) } }
        }
        refused("UPDATE reminder SET upcoming_loudness = 'SIREN'")
        assertEquals(Upcoming(on = true), runBlocking { reminders.upcomingOf(reminder) })
        val row = runBlocking { db.reminderDao().reminders(listOf(reminder)) }.single().toRow()
        fun with(field: String, value: Any?) = row.copy(groups = row.groups + (UPCOMING to row.groups.getValue(UPCOMING).let { it.copy(values = it.values + (field to value)) }))
        assertFailsWith<IllegalArgumentException> { with("upcoming_lead_min", 2000L).toReminderEntity() }
        assertFailsWith<IllegalArgumentException> { with("upcoming_loudness", "SIREN").toReminderEntity() }
        assertFailsWith<IllegalArgumentException> { with("upcoming_on", null).toReminderEntity() }
        assertFailsWith<IllegalArgumentException> { with("upcoming_silenced", "tomorrow").toReminderEntity() }
    }

    /**
     * SPEC:R225: the app asks "Merge their upcoming notices?" once an add leaves an item two reminders with their notice
     * on; the answer is written to each of them, in one change, and a reminder with its notice off is left as it was.
     */
    @Test
    fun theAppAsksAboutMergingWhenASecondReminderWithItsNoticeOnIsAdded_SPEC_R225() {
        val task = runBlocking { items.createTask("bins", MONDAY, LocalTime(7, 0)) }
        val evening = runBlocking { reminders.add(task, -660, alert = Alert(AlertKind.ALARM)) }
        assertEquals(false, runBlocking { reminders.asksMerge(task) }, "one reminder with its notice on")
        val note = runBlocking { reminders.add(task, -30) }
        assertEquals(false, runBlocking { reminders.asksMerge(task) }, "a NOTIFICATION's notice is off")
        val morning = runBlocking { reminders.add(task, 0, alert = Alert(AlertKind.ALARM)) }
        assertEquals(true, runBlocking { reminders.asksMerge(task) })

        runBlocking { reminders.setMerge(task, true) }

        assertEquals(listOf(true, true), listOf(evening, morning).map { runBlocking { reminders.upcomingOf(it) }!!.merge })
        assertEquals(false, runBlocking { reminders.upcomingOf(note) }!!.merge)
        val stamps = runBlocking { db.reminderDao().reminders(listOf(evening, morning)) }.map { it.upcomingHlc }
        assertEquals(1, stamps.toSet().size, "the answer was not one change")
        runBlocking { reminders.setMerge(task, false) }
        assertEquals(false, runBlocking { reminders.upcomingOf(morning) }!!.merge, "the answer cannot be changed later")
    }

    /**
     * SPEC:R225: "Skip this alarm" silences only its own firing: the reminder's next firing, and the item's other
     * reminders, ring as set, and the occurrence stays due. A snooze of the silenced firing does not ring either.
     */
    @Test
    fun skipThisAlarmSilencesOnlyItsOwnFiring_SPEC_R225() {
        val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
        val bins = runBlocking { items.createTask("bins", MONDAY, LocalTime(7, 0), recurrence = daily) }
        val dayBefore = runBlocking { reminders.add(bins, -1440, alert = Alert(AlertKind.ALARM)) }
        val atTheTime = runBlocking { reminders.add(bins, 0, alert = Alert(AlertKind.ALARM)) }
        val tuesday = LocalDateTime(MONDAY.plus(1, DateTimeUnit.DAY), LocalTime(7, 0))
        val after = LocalDateTime(MONDAY, LocalTime(7, 30))
        fun next(id: String) = runBlocking { reminders.firings(after) }.single { it.reminderId == id }.at

        assertEquals(tuesday, next(dayBefore))
        runBlocking { reminders.silence(dayBefore, tuesday) }

        assertEquals(LocalDateTime(tuesday.date.plus(1, DateTimeUnit.DAY), tuesday.time), next(dayBefore), "the silenced firing still rings")
        assertEquals(tuesday, next(atTheTime), "another reminder's firing was silenced")
        assertEquals(emptyList(), runBlocking { db.itemDao().completionsOf(bins) }, "the occurrence was resolved")

        runBlocking { reminders.snooze(dayBefore, tuesday, LocalDateTime(tuesday.date, LocalTime(7, 10))) }
        assertEquals(LocalDateTime(tuesday.date.plus(1, DateTimeUnit.DAY), tuesday.time), next(dayBefore), "a snooze of the silenced firing rang")
    }

    /** What [ReminderRepository.answered] says of [id], which rang for [firing], at [now]. */
    private fun ReminderRepository.isAnswered(id: String, firing: LocalDateTime, now: LocalDateTime = LocalDateTime(MONDAY, LocalTime(14, 5)), item: String = "unsaid"): Boolean =
        runBlocking { answered(listOf(Firing(id, item, firing)), now) } == setOf(id)

    /**
     * SPEC:R56: a one-off's reminder that has rung has nothing left to say once its item is done, skipped or deleted, or
     * the reminder removed, or moved to a time still to come, where it rings again. Until then it has, snoozed or renamed
     * too; and so has one moved to a time already gone, as nothing would ring for it again.
     */
    @Test
    fun aRungOneOffIsAnsweredOnceItsItemIsDoneSkippedOrDeleted_SPEC_R56() {
        val fired = LocalDateTime(MONDAY, LocalTime(14, 0))
        fun rung(): Pair<String, String> = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)).let { it to reminders.add(it, 0) } }

        val (kept, k) = rung()
        assertEquals(false, reminders.isAnswered(k, fired), "it has only just rung")
        runBlocking { items.rename(kept, "call the bank") }
        assertEquals(false, reminders.isAnswered(k, fired), "renaming its item answered it")
        runBlocking { reminders.snooze(k, fired, LocalDateTime(MONDAY, LocalTime(14, 10))) }
        assertEquals(false, reminders.isAnswered(k, fired, LocalDateTime(MONDAY, LocalTime(14, 11))), "a snoozed alarm ringing again was taken as answered")

        for (status in listOf(TaskStatus.DONE, TaskStatus.SKIPPED)) {
            val (task, r) = rung()
            runBlocking { items.setStatus(task, status) }
            assertEquals(true, reminders.isAnswered(r, fired), status.name)
        }
        val (deleted, d) = rung()
        runBlocking { items.delete(deleted) }
        assertEquals(true, reminders.isAnswered(d, fired), "its item was deleted")
        val (_, removed) = rung()
        runBlocking { reminders.delete(removed) }
        assertEquals(true, reminders.isAnswered(removed, fired), "the reminder was removed")

        val (moved, m) = rung()
        runBlocking { items.reschedule(moved, MONDAY, LocalTime(16, 0)) }
        assertEquals(true, reminders.isAnswered(m, fired), "it rings again at 16:00")
        runBlocking { items.reschedule(moved, MONDAY, LocalTime(13, 0)) }
        assertEquals(false, reminders.isAnswered(m, fired), "moved to a time already gone, it would never ring again")
    }

    /**
     * SPEC:R56: a reminder this database never held, as after a damaged one was set aside (SPEC:R13), is not answered: its
     * alarm rings on. One it knows was deleted for good, with its item or with the page whose row's task that was, is.
     */
    @Test
    fun anUnknownReminderIsNotAnsweredAndAPurgedOneIs_SPEC_R56() {
        val fired = LocalDateTime(MONDAY, LocalTime(14, 0))
        assertEquals(false, reminders.isAnswered("another database's", fired, item = "another database's item"))

        val (call, r) = runBlocking { items.createTask("call", MONDAY, LocalTime(14, 0)).let { it to reminders.add(it, 0) } }
        runBlocking { items.delete(call); items.purge(call) }
        assertEquals(null, runBlocking { reminders.alertOf(r) })
        assertEquals(true, reminders.isAnswered(r, fired, item = call), "its item was deleted for good")

        val w = World(tmp.newFolder("rows"), 1)
        try {
            val a = w.Device("A")
            val chores = runBlocking { a.databases.create("Chores") }
            val bins = runBlocking { a.pages.create("Bins", parentId = chores) }
            runBlocking { a.rowTasks.setRowsAsTasks(chores, true) }
            val task = requireNotNull(runBlocking { a.rowTasks.taskOf(bins) })
            runBlocking { a.items.reschedule(task, MONDAY, LocalTime(14, 0)) }
            val rowReminder = runBlocking { a.reminders.add(task, 0) }
            assertEquals(false, a.reminders.isAnswered(rowReminder, fired, item = task), "it has only just rung")
            runBlocking { a.pages.trash(bins); a.pages.purge(bins) }
            assertEquals(null, runBlocking { a.reminders.alertOf(rowReminder) })
            assertEquals(true, a.reminders.isAnswered(rowReminder, fired, item = task), "its page was deleted for good")
        } finally {
            w.close()
        }
    }

    /**
     * SPEC:R56: a repeating item's reminder that has rung is answered by its own occurrence done, skipped, Logged or
     * silenced, and by no other; each is told apart when several are asked about at once.
     */
    @Test
    fun aRungOccurrenceIsAnsweredByItsOwnResolutionOnly_SPEC_R56() {
        val w = World(tmp.newFolder("world"), 1)
        try {
            val a = w.Device("A")
            val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
            val today = LocalDateTime(MONDAY, LocalTime(8, 0))
            val tomorrow = LocalDateTime(MONDAY.plus(1, DateTimeUnit.DAY), LocalTime(8, 0))
            val now = LocalDateTime(MONDAY, LocalTime(8, 5))
            fun rung(): Pair<String, String> = runBlocking { a.items.createTask("pills", MONDAY, LocalTime(8, 0), recurrence = daily).let { it to a.reminders.add(it, 0) } }

            val (done, dr) = rung()
            runBlocking { a.items.resolve(done, tomorrow, Outcome.DONE) }
            assertEquals(false, a.reminders.isAnswered(dr, today, now), "tomorrow's done answered today's")
            runBlocking { a.items.resolve(done, today, Outcome.DONE) }
            assertEquals(true, a.reminders.isAnswered(dr, today, now), "done")

            val (skipped, sr) = rung()
            runBlocking { a.occurrences.skip(skipped, today) }
            assertEquals(true, a.reminders.isAnswered(sr, today, now), "skipped")

            val (_, silenced) = rung()
            runBlocking { a.reminders.silence(silenced, today) }
            assertEquals(true, a.reminders.isAnswered(silenced, today, now), "silenced")

            val water = runBlocking { a.habits.create("water", MONDAY, LocalTime(8, 0), daily) }
            val hr = runBlocking { a.reminders.add(water, 0) }
            assertEquals(false, a.reminders.isAnswered(hr, today, now), "not Logged yet")
            runBlocking { a.habits.log(water, now) }
            assertEquals(true, a.reminders.isAnswered(hr, today, now), "Logged")

            val (_, open) = rung()
            val asked = listOf(dr, sr, open, hr).map { Firing(it, "unsaid", today) }
            assertEquals(setOf(dr, sr, hr), runBlocking { a.reminders.answered(asked, now) })
            assertEquals(emptySet(), runBlocking { a.reminders.answered(emptyList(), now) })

            // Moved, or its series given another time, even one just gone: what rang is no firing any more, and the next rings at its time.
            fun next(id: String) = runBlocking { a.reminders.firings(after = now) }.single { it.reminderId == id }.at
            val (moved, mr) = rung()
            runBlocking { a.occurrences.move(moved, today, MONDAY, LocalTime(9, 0)) }
            assertEquals(true to LocalDateTime(MONDAY, LocalTime(9, 0)), a.reminders.isAnswered(mr, today, now) to next(mr), "moved to 09:00")
            val (retimed, tr) = rung()
            runBlocking { a.items.reschedule(retimed, MONDAY, LocalTime(7, 30)) }
            assertEquals(true to LocalDateTime(tomorrow.date, LocalTime(7, 30)), a.reminders.isAnswered(tr, today, now) to next(tr), "the series at 07:30")
        } finally {
            w.close()
        }
    }

    /**
     * SPEC:R225, R54, R41: the `upcoming` group reaches the peer and merges with an alert change there with no
     * question; a line an older version wrote without the group, its alert newer, leaves the group as it was.
     */
    @Test
    fun theUpcomingGroupReachesThePeerAndALineWithoutItKeepsIt_SPEC_R225() {
        val w = World(tmp.newFolder("world"), 1)
        try {
            val a = w.Device("A")
            val b = w.Device("B")
            runBlocking { a.settings.set(Settings.UPCOMING_LEAD, 30L) }
            w.settle(listOf(a, b))
            val task = runBlocking { b.items.createTask("pills", MONDAY, LocalTime(8, 0)) }
            val reminder = runBlocking { b.reminders.add(task, 0, alert = Alert(AlertKind.ALARM)) }
            w.settle(listOf(a, b))
            assertEquals(Upcoming(on = true, leadMin = 30), runBlocking { a.reminders.upcomingOf(reminder) }, "B's new reminder took the lead A set")

            val chosen = Upcoming(on = true, leadMin = 120, loudness = Loudness.POP_UP, merge = true)
            runBlocking { a.reminders.setUpcoming(reminder, chosen) }
            runBlocking { b.reminders.setAlert(reminder, Alert(AlertKind.ALARM, sound = "")) }
            w.settle(listOf(a, b))
            for (d in listOf(a, b)) {
                assertEquals(chosen, runBlocking { d.reminders.upcomingOf(reminder) }, d.name)
                assertEquals("", runBlocking { d.reminders.alertOf(reminder) }?.sound, d.name)
                assertEquals(emptyList(), runBlocking { d.items.questions() }, d.name)
            }

            val row = runBlocking { a.db.reminderDao().reminders(listOf(reminder)) }.single().toRow()
            val alert = row.groups.getValue(ALERT)
            val older = row.copy(groups = row.groups - UPCOMING + (ALERT to alert.copy(stamp = Stamp(row.newest.hlc + 60_000, "C"), values = alert.values + ("nag_repeats" to 2L))))
            w.syncthing.folder("A").replace(FolderLayout.segment("C", 0), "${RecordCodec.encode(RowRecord(older))}\n".encodeToByteArray())
            a.import()
            assertEquals(2L, runBlocking { a.reminders.alertOf(reminder) }?.nagRepeats, "the older line was not read")
            assertEquals(chosen, runBlocking { a.reminders.upcomingOf(reminder) }, "a line without the group took it away")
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

    private companion object {
        val MONDAY = LocalDate(2026, 10, 5)
        val TUESDAY = LocalDate(2026, 10, 6)
    }
}
