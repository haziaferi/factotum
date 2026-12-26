package com.hazia.factotum.data.item

import androidx.room.execSQL
import androidx.room.useWriterConnection
import com.hazia.factotum.core.recurrence.EditChanges
import com.hazia.factotum.core.recurrence.Patch
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.data.isConstraintViolation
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
import kotlin.test.assertTrue
import kotlin.test.fail

/** ADR 11 through the real database and folder sync: edits made on two devices, then synced. */
class OccurrenceEditSyncTest {

    @get:Rule val tmp = TemporaryFolder()

    private val worlds = mutableListOf<World>()

    @After fun close() = worlds.forEach { it.close() }

    private val monday = LocalDate(2026, 10, 5)
    private val from = LocalDateTime(monday, LocalTime(0, 0))
    private val to = LocalDateTime(LocalDate(2026, 10, 26), LocalTime(0, 0))

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime(2026, 10, day, hour, minute)

    /** Two devices that both hold the item [make] creates on the first. */
    private fun pair(make: suspend World.Device.() -> String): Triple<World.Device, World.Device, String> {
        val w = World(tmp.root, 1).also { worlds += it }
        val a = w.Device("A")
        val b = w.Device("B")
        val id = runBlocking { a.make() }
        w.settle(listOf(a, b))
        return Triple(a, b, id)
    }

    private suspend fun World.Device.weeklyReport() =
        items.createTask("Report", monday, LocalTime(9, 0), recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=WEEKLY;BYDAY=TU"))))

    private suspend fun World.Device.stretch() =
        items.createEvent("Stretch", monday, LocalTime(8, 0), recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=WEEKLY;BYDAY=MO,WE,FR"))))

    private fun World.Device.shown(id: String) = runBlocking { occurrences.occurrences(id, from, to) }

    private fun settle(vararg d: World.Device) = worlds.last().settle(d.toList())

    @Test
    fun sharedConcurrentMovesOnce_twoDevicesMovingOneOccurrenceLeaveItOnceAndAreAsked() {
        val (a, b, report) = pair { weeklyReport() }
        runBlocking { a.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 14)) }
        runBlocking { b.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 15)) }
        settle(a, b)

        for (d in listOf(a, b)) {
            assertEquals(3, d.shown(report).size, d.name)
            assertEquals(1, runBlocking { d.occurrences.questions() }.size, d.name)
        }
        assertEquals(a.shown(report), b.shown(report))
    }

    @Test
    fun tendrilConcurrentFieldEdits_aRetimeAndARenameBothHoldWithoutAQuestion() {
        val (a, b, stretch) = pair { stretch() }
        runBlocking { a.occurrences.change(stretch, at(9, 8), EditChanges(time = LocalTime(7, 30))) }
        runBlocking { b.occurrences.change(stretch, at(9, 8), EditChanges(title = "Stretch, slowly")) }
        settle(a, b)

        for (d in listOf(a, b)) {
            val friday = d.shown(stretch).single { it.original == at(9, 8) }
            assertEquals(at(9, 7, 30), friday.at)
            assertEquals("Stretch, slowly", friday.title)
            assertEquals(emptyList(), runBlocking { d.occurrences.questions() })
        }
    }

    @Test
    fun ownerOccurrenceClashAsks_andKeepingOneSettlesItEverywhere() {
        val (a, b, stretch) = pair { stretch() }
        runBlocking { a.occurrences.change(stretch, at(9, 8), EditChanges(time = LocalTime(7, 30))) }
        val bEdit = runBlocking { b.occurrences.change(stretch, at(9, 8), EditChanges(time = LocalTime(6, 45))) }
        settle(a, b)
        val question = runBlocking { a.occurrences.questions() }.single()

        runBlocking { a.occurrences.answer(question, OccurrenceAnswer.Keep(bEdit)) }
        settle(a, b)

        for (d in listOf(a, b)) {
            assertEquals(emptyList(), runBlocking { d.occurrences.questions() }, d.name)
            assertEquals(at(9, 6, 45), d.shown(stretch).single { it.original == at(9, 8) }.at, d.name)
        }
    }

    /** SPEC:R74: what only the other edit set does not merge into the one kept. */
    @Test
    fun theEditKeptStandsWithoutTheOthersTimeOrDay_SPEC_R74() {
        val (a, b, report) = pair { weeklyReport() }
        val aEdit = runBlocking { a.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 14)) }
        runBlocking { b.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 15), LocalTime(7, 30)) }
        settle(a, b)
        runBlocking { b.occurrences.answer(b.occurrences.questions().single(), OccurrenceAnswer.Keep(aEdit)) }
        settle(a, b)
        for (d in listOf(a, b)) assertEquals(at(14, 9), d.shown(report).single { it.original == at(13, 9) }.at, d.name)

        val aTime = runBlocking { a.occurrences.change(report, at(20, 9), EditChanges(time = LocalTime(10, 0))) }
        runBlocking { b.occurrences.move(report, at(20, 9), LocalDate(2026, 10, 21), LocalTime(8, 0)) }
        settle(a, b)
        runBlocking { a.occurrences.answer(a.occurrences.questions().single(), OccurrenceAnswer.Keep(aTime)) }
        settle(a, b)
        for (d in listOf(a, b)) assertEquals(at(20, 10), d.shown(report).single { it.original == at(20, 9) }.at, d.name)
    }

    /** An answer is an edit of its own: keeping the earlier of two pattern changes sets its time again over the later's. */
    @Test
    fun keepingTheEarlierPatternChangeSetsItsTimeAgain_SPEC_R74() {
        val (a, b, stretch) = pair { stretch() }
        val aEdit = runBlocking { a.occurrences.fromNowOn(stretch, LocalDate(2026, 10, 12), EditChanges(time = LocalTime(7, 30))) }
        runBlocking { b.occurrences.fromNowOn(stretch, LocalDate(2026, 10, 12), EditChanges(time = LocalTime(6, 45))) }
        settle(a, b)
        runBlocking { b.occurrences.answer(b.occurrences.questions().single(), OccurrenceAnswer.Keep(aEdit)) }
        settle(a, b)
        for (d in listOf(a, b)) {
            assertEquals(listOf(LocalTime(7, 30)), d.shown(stretch).filter { it.at.date >= LocalDate(2026, 10, 12) }.map { it.at.time }.distinct(), d.name)
            assertEquals(emptyList(), runBlocking { d.occurrences.questions() }, d.name)
        }
    }

    @Test
    fun keepingBothKeepsTwoOccurrences() {
        val (a, b, report) = pair { weeklyReport() }
        runBlocking { a.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 14)) }
        runBlocking { b.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 15)) }
        settle(a, b)

        runBlocking { b.occurrences.answer(b.occurrences.questions().single(), OccurrenceAnswer.KeepBoth) }
        settle(a, b)

        for (d in listOf(a, b)) {
            assertEquals(listOf(6, 14, 15, 20), d.shown(report).map { it.at.date.day }, d.name)
            assertEquals(emptyList(), runBlocking { d.occurrences.questions() }, d.name)
        }
    }

    /** SPEC:R73, R74: a skip on one device against a move on another is asked about once, and either answer holds on both. */
    @Test
    fun aSkipAgainstAMoveAsksOnceAndKeepingTheMoveUndoesTheSkip_SPEC_R73() {
        val (a, b, report) = pair { weeklyReport() }
        val reminder = runBlocking { a.reminders.add(report, 0) }
        val skips = listOf(at(13, 9), at(20, 9)).map { runBlocking { a.occurrences.skip(report, it) } }
        worlds.last().syncthing.now += 10
        val moves = listOf(at(13, 9), at(20, 9)).map { runBlocking { b.occurrences.move(report, it, LocalDate(2026, 10, it.date.day + 1)) } }
        settle(a, b)
        for (d in listOf(a, b)) {
            assertEquals(listOf(6, 14, 21), d.shown(report).map { it.at.date.day }, "${d.name} goes on with the later version")
            assertEquals(listOf(false, false), runBlocking { d.occurrences.questions() }.map { it.canKeepBoth }, d.name)
        }
        fun question(edit: String) = runBlocking { a.occurrences.questions() }.single { it.clash.later.latest.id == edit }
        assertFailsWith<IllegalArgumentException> { runBlocking { a.occurrences.answer(question(moves[0]), OccurrenceAnswer.KeepBoth) } }
        runBlocking { a.occurrences.answer(question(moves[0]), OccurrenceAnswer.Keep(moves[0])) }
        runBlocking { a.occurrences.answer(question(moves[1]), OccurrenceAnswer.Keep(skips[1])) }
        settle(a, b)
        for (d in listOf(a, b)) {
            assertEquals(listOf(6, 14), d.shown(report).map { it.at.date.day }, d.name)
            assertEquals(emptyList(), runBlocking { d.occurrences.questions() }, d.name)
            assertEquals(at(14, 9), runBlocking { d.reminders.firings(after = at(7, 9)) }.single { it.reminderId == reminder }.at, d.name)
        }
    }

    /** The skip is the later here: it holds until it is answered, and the move kept brings the occurrence back where it was moved to. */
    @Test
    fun aLaterSkipHoldsUntilTheMoveIsKept_SPEC_R74() {
        val (a, b, report) = pair { weeklyReport() }
        val move = runBlocking { b.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 14), LocalTime(16, 0)) }
        worlds.last().syncthing.now += 10
        runBlocking { a.occurrences.skip(report, at(13, 9)) }
        settle(a, b)
        for (d in listOf(a, b)) assertEquals(listOf(6, 20), d.shown(report).map { it.at.date.day }, d.name)
        runBlocking { b.occurrences.answer(b.occurrences.questions().single(), OccurrenceAnswer.Keep(move)) }
        settle(a, b)
        for (d in listOf(a, b)) {
            assertEquals(listOf(at(6, 9), at(14, 16), at(20, 9)), d.shown(report).map { it.at }, d.name)
            assertEquals(emptyList(), runBlocking { d.occurrences.questions() }, d.name)
        }
    }

    /** SPEC:R72: an edit written before the series' time changed and one written after, on another device, are on one occurrence. */
    @Test
    fun editsOfOneOccurrenceMeetAcrossAChangeOfTime_SPEC_R72() {
        val (a, b, report) = pair { weeklyReport() }
        val move = runBlocking { a.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 14)) }
        runBlocking { a.occurrences.skip(report, at(20, 9)) }
        worlds.last().syncthing.now += 10
        runBlocking { b.items.reschedule(report, monday, LocalTime(20, 0)) }
        runBlocking { b.occurrences.move(report, at(13, 20), LocalDate(2026, 10, 15)) }
        settle(a, b)
        for (d in listOf(a, b)) assertEquals(listOf(at(6, 20), at(15, 20)), d.shown(report).map { it.at }, d.name)
        runBlocking { b.occurrences.answer(b.occurrences.questions().single(), OccurrenceAnswer.Keep(move)) }
        settle(a, b)
        for (d in listOf(a, b)) {
            assertEquals(listOf(at(6, 20), at(14, 20)), d.shown(report).map { it.at }, d.name)
            assertEquals(emptyList(), runBlocking { d.occurrences.questions() }, d.name)
        }
        // Moved again after the change, by a device that saw the first move: a correction, no question.
        runBlocking { a.occurrences.move(report, at(13, 20), LocalDate(2026, 10, 16)) }
        settle(a, b)
        for (d in listOf(a, b)) assertEquals(listOf(at(6, 20), at(16, 20)) to 0, d.shown(report).map { it.at } to runBlocking { d.occurrences.questions() }.size, d.name)
    }

    /** "Skip for today" on either of the two kept: the one skipped goes on every device, with its firing, and Undo brings it back. */
    @Test
    fun eachOccurrenceKeptByKeepBothCanBeSkipped_SPEC_R72() {
        val (a, b, report) = pair { weeklyReport() }
        val reminder = runBlocking { a.reminders.add(report, 0) }
        runBlocking { a.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 14)) }
        runBlocking { b.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 15)) }
        settle(a, b)
        runBlocking { b.occurrences.answer(b.occurrences.questions().single(), OccurrenceAnswer.KeepBoth) }
        settle(a, b)
        fun days(d: World.Device) = d.shown(report).map { it.at.date.day }
        fun nextFiring(d: World.Device) = runBlocking { d.reminders.firings(after = at(13, 12)) }.single { it.reminderId == reminder }.at

        // Each is named as its row names it: the added one by its own date-time, the other by the series'.
        val added = a.shown(report).single { it.at == at(14, 9) }
        val skip = runBlocking { a.occurrences.skip(report, added.original ?: added.at) }
        settle(a, b)
        for (d in listOf(a, b)) {
            assertEquals(listOf(6, 15, 20), days(d), d.name)
            assertEquals(at(15, 9), nextFiring(d), d.name)
        }
        runBlocking { a.occurrences.undo(skip) }
        settle(a, b)
        for (d in listOf(a, b)) assertEquals(listOf(6, 14, 15, 20) to at(14, 9), days(d) to nextFiring(d), d.name)

        val moved = b.shown(report).single { it.at == at(15, 9) }
        runBlocking { b.occurrences.skip(report, moved.original ?: moved.at) }
        settle(a, b)
        for (d in listOf(a, b)) assertEquals(listOf(6, 14, 20), days(d), d.name)
    }

    /** Two at one date-time have one name, so one Skip and one Undo are for both, as one Done is (SPEC:R50). */
    @Test
    fun anAddedOccurrenceAtTheSeriesTimeIsSkippedWithIt_SPEC_R72() {
        val (a, b, pills) = pair { items.createTask("Pills", monday, LocalTime(9, 0), recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))) }
        runBlocking { a.occurrences.move(pills, at(13, 9), LocalDate(2026, 10, 14)) }
        runBlocking { b.occurrences.move(pills, at(13, 9), LocalDate(2026, 10, 15)) }
        settle(a, b)
        runBlocking { b.occurrences.answer(b.occurrences.questions().single(), OccurrenceAnswer.KeepBoth) }
        settle(a, b)
        fun on14(d: World.Device) = d.shown(pills).count { it.at == at(14, 9) }
        assertEquals(2 to 2, on14(a) to on14(b))

        val skip = runBlocking { a.occurrences.skip(pills, at(14, 9)) }
        settle(a, b)
        assertEquals(0 to 0, on14(a) to on14(b))
        assertEquals(2, b.shown(pills).count { it.at == at(15, 9) }, "the others stay")
        runBlocking { b.occurrences.undo(skip) }
        settle(a, b)
        assertEquals(2 to 2, on14(a) to on14(b))
    }

    @Test
    fun twoDevicesAnsweringDifferentlyAreAskedAgain() {
        val (a, b, stretch) = pair { stretch() }
        val aEdit = runBlocking { a.occurrences.change(stretch, at(9, 8), EditChanges(time = LocalTime(7, 30))) }
        val bEdit = runBlocking { b.occurrences.change(stretch, at(9, 8), EditChanges(time = LocalTime(6, 45))) }
        settle(a, b)

        runBlocking { a.occurrences.answer(a.occurrences.questions().single(), OccurrenceAnswer.Keep(aEdit)) }
        runBlocking { b.occurrences.answer(b.occurrences.questions().single(), OccurrenceAnswer.Keep(bEdit)) }
        settle(a, b)

        for (d in listOf(a, b)) assertEquals(1, runBlocking { d.occurrences.questions() }.size, d.name)
        assertEquals(a.shown(stretch), b.shown(stretch))
    }

    @Test
    fun twoDevicesKeepingBothMakeOneAddedOccurrence() {
        val (a, b, report) = pair { weeklyReport() }
        runBlocking { a.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 14)) }
        runBlocking { b.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 15)) }
        settle(a, b)

        runBlocking { a.occurrences.answer(a.occurrences.questions().single(), OccurrenceAnswer.KeepBoth) }
        runBlocking { b.occurrences.answer(b.occurrences.questions().single(), OccurrenceAnswer.KeepBoth) }
        settle(a, b)

        for (d in listOf(a, b)) {
            assertEquals(listOf(6, 14, 15, 20), d.shown(report).map { it.at.date.day }, d.name)
            assertEquals(emptyList(), runBlocking { d.occurrences.questions() }, d.name)
        }
    }

    @Test
    fun keepingOneEditsTimeStillMergesTheOthersTitle() {
        val (a, b, stretch) = pair { stretch() }
        val aEdit = runBlocking { a.occurrences.change(stretch, at(9, 8), EditChanges(time = LocalTime(7, 30))) }
        runBlocking { b.occurrences.change(stretch, at(9, 8), EditChanges(time = LocalTime(6, 45), title = "Stretch, slowly")) }
        settle(a, b)

        runBlocking { a.occurrences.answer(a.occurrences.questions().single(), OccurrenceAnswer.Keep(aEdit)) }
        settle(a, b)

        val friday = b.shown(stretch).single { it.original == at(9, 8) }
        assertEquals(at(9, 7, 30), friday.at)
        assertEquals("Stretch, slowly", friday.title)
    }

    @Test
    fun anEditIsWrittenOnceAndUndoneOnce() {
        val (a, _, report) = pair { weeklyReport() }
        val skip = runBlocking { a.occurrences.skip(report, at(13, 9)) }

        refused(a, "UPDATE occurrence_edit SET changes = '{\"time\":\"11:00\"}' WHERE id = '$skip'")
        runBlocking { a.occurrences.undo(skip) }
        refused(a, "UPDATE occurrence_edit SET deleted_at = NULL WHERE id = '$skip'")
    }

    @Test
    fun twoOccurrencesOnOneDayAreResolvedApart() {
        val (a, _, meds) = pair {
            items.createTask("meds", monday, recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY;BYHOUR=8,20;BYMINUTE=0"))))
        }
        runBlocking { a.reminders.add(meds, 0) }

        runBlocking { a.items.resolve(meds, at(5, 8), Outcome.DONE) }

        assertEquals(at(5, 20), runBlocking { a.reminders.firings() }.single().at)
    }

    @Test
    fun anAddedOccurrenceOnAWholeDayItemFiresAtTheAnchor() {
        val (a, _, bins) = pair { items.createTask("bins", monday) }
        runBlocking { a.reminders.add(bins, -24 * 60, anchor = LocalTime(20, 0)) }

        runBlocking { a.occurrences.add(bins, LocalDateTime(LocalDate(2026, 10, 9), LocalTime(0, 0))) }

        assertEquals(listOf(at(4, 20), at(8, 20)), runBlocking { a.reminders.firings().map { it.at } + a.reminders.firings(after = at(4, 20)).map { it.at } })
    }

    @Test
    fun aRetimeMadeAfterSeeingTheOtherIsACorrectionNotAClash() {
        val (a, b, stretch) = pair { stretch() }
        runBlocking { a.occurrences.change(stretch, at(9, 8), EditChanges(time = LocalTime(7, 30))) }
        settle(a, b)
        runBlocking { b.occurrences.change(stretch, at(9, 8), EditChanges(time = LocalTime(6, 45))) }
        settle(a, b)

        assertEquals(emptyList(), runBlocking { a.occurrences.questions() })
        assertEquals(at(9, 6, 45), a.shown(stretch).single { it.original == at(9, 8) }.at)
    }

    @Test
    fun undoingASkipBringsTheOccurrenceBackEverywhere() {
        val (a, b, stretch) = pair { stretch() }
        val skip = runBlocking { a.occurrences.skip(stretch, at(7, 8)) }
        settle(a, b)
        assertTrue(b.shown(stretch).none { it.original == at(7, 8) })

        runBlocking { a.occurrences.undo(skip) }
        settle(a, b)

        assertTrue(b.shown(stretch).any { it.original == at(7, 8) })
    }

    @Test
    fun sharedOneMechanism_tasksEventsAndRemindersEditOneLog() {
        val (a, _, report) = pair { weeklyReport() }
        val stretch = runBlocking { a.stretch() }
        val pills = runBlocking { a.reminders.createStandalone("pills", monday, LocalTime(8, 0), recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))) }

        runBlocking {
            a.occurrences.skip(report, at(13, 9))
            a.occurrences.skip(stretch, at(7, 8))
            a.occurrences.skip(pills, at(6, 8))
        }

        assertEquals(setOf(report, stretch, pills), runBlocking { a.db.itemDao().liveEdits() }.map { it.itemId }.toSet())
    }

    @Test
    fun thisWeekAndFromNowOnWorkOnTasksToo() {
        val (a, _, report) = pair { weeklyReport() }
        runBlocking {
            a.occurrences.thisWeek(report, LocalDate(2026, 10, 12), EditChanges(time = LocalTime(11, 0)))
            a.occurrences.fromNowOn(report, LocalDate(2026, 10, 19), EditChanges(title = "Weekly report"))
        }

        val shown = a.shown(report)
        assertEquals(listOf(at(6, 9), at(13, 11), at(20, 9)), shown.map { it.at })
        assertEquals(listOf("Report", "Report", "Weekly report"), shown.map { it.title })
    }

    @Test
    fun aConfirmedWeekReplacesThatWeeksDays() {
        val (a, _, stretch) = pair { stretch() }

        runBlocking { a.occurrences.confirmWeek(stretch, monday, setOf(DayOfWeek.TUESDAY, DayOfWeek.SATURDAY)) }

        assertEquals(listOf(6, 10, 12, 14, 16), a.shown(stretch).map { it.at.date.day }.take(5))
    }

    @Test
    fun aSkippedOccurrenceDoesNotFireAndAMovedOneFiresAtItsNewTime() {
        val (a, _, report) = pair { weeklyReport() }
        val reminder = runBlocking { a.reminders.add(report, -15) }
        runBlocking {
            a.occurrences.skip(report, at(6, 9))
            a.occurrences.move(report, at(13, 9), LocalDate(2026, 10, 14), LocalTime(16, 0))
        }

        val first = runBlocking { a.reminders.firings() }.single { it.reminderId == reminder }.at
        val second = runBlocking { a.reminders.firings(after = first) }.single { it.reminderId == reminder }.at

        assertEquals(at(14, 15, 45), first)
        assertEquals(at(20, 8, 45), second)
    }

    // SPEC:R77
    @Test
    fun aRetimedOccurrenceFiresAtItsNewTimeWithoutBeingMoved() {
        val (a, _, report) = pair { weeklyReport() }
        val reminder = runBlocking { a.reminders.add(report, -15) }
        runBlocking { a.occurrences.change(report, at(13, 9), EditChanges(time = LocalTime(11, 0))) }

        val first = runBlocking { a.reminders.firings() }.single { it.reminderId == reminder }.at
        val second = runBlocking { a.reminders.firings(after = first) }.single { it.reminderId == reminder }.at
        val third = runBlocking { a.reminders.firings(after = second) }.single { it.reminderId == reminder }.at

        assertEquals(listOf(at(6, 8, 45), at(13, 10, 45), at(20, 8, 45)), listOf(first, second, third))
    }

    // SPEC:R77
    @Test
    fun anAddedOccurrenceGivenATimeOnAWholeDayItemFiresAtThatTime() {
        val (a, _, bins) = pair { items.createTask("bins", monday) }
        runBlocking { a.reminders.add(bins, -24 * 60, anchor = LocalTime(20, 0)) }

        runBlocking { a.occurrences.add(bins, LocalDateTime(LocalDate(2026, 10, 9), LocalTime(7, 30))) }

        assertEquals(listOf(at(4, 20), at(8, 7, 30)), runBlocking { a.reminders.firings().map { it.at } + a.reminders.firings(after = at(4, 20)).map { it.at } })
    }

    // SPEC:R95
    @Test
    fun anOccurrencesBlockMovedOnTwoDevicesMergesWithoutAQuestion() {
        val (a, b, stretch) = pair {
            habits.create("stretch", monday, LocalTime(8, 0), Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY"))), blockId = "block-morning")
        }
        runBlocking {
            a.occurrences.change(stretch, at(7, 8), EditChanges(block = Patch("block-evening")))
            b.occurrences.change(stretch, at(7, 8), EditChanges(time = LocalTime(7, 0)))
            a.occurrences.change(stretch, at(9, 8), EditChanges(block = Patch("block-evening")))
            b.occurrences.change(stretch, at(9, 8), EditChanges(block = Patch("block-midday")))
        }
        settle(a, b)

        for (d in listOf(a, b)) {
            assertEquals(emptyList(), runBlocking { d.occurrences.questions() }, d.name)
            val wednesday = d.shown(stretch).single { it.original == at(7, 8) }
            assertEquals(at(7, 7) to Patch("block-evening"), wednesday.at to wednesday.block, d.name)
        }
        val friday = a.shown(stretch).single { it.original == at(9, 8) }.block
        assertTrue(friday == Patch("block-evening") || friday == Patch("block-midday"), "$friday")
        assertEquals(a.shown(stretch), b.shown(stretch))
    }

    @Test
    fun anEditMustNameWhatItsScopeCovers() {
        val (a, _, report) = pair { weeklyReport() }
        fun insert(scope: String, at: String?, date: String?, days: Int) =
            "INSERT INTO occurrence_edit(id, item_id, scope, at, date, days, changes, created_hlc, created_device, seen, hlc, device) " +
                "VALUES ('bad', '$report', '$scope', ${at?.let { "'$it'" } ?: "NULL"}, ${date?.let { "'$it'" } ?: "NULL"}, $days, '{}', 1, 'A', '', 1, 'A')"

        refused(a, insert("OCCURRENCE", null, null, 0))
        refused(a, insert("MONTH", "2026-10-13T09:00", null, 0))
        refused(a, insert("OCCURRENCE", "2026-10-13T09:00", null, 3))
        refused(a, insert("FROM", "2026-10-13T09:00", "2026-10-13", 0))
    }

    @Test
    fun habitFieldsThisVersionDoesNotApplyArriveIntact() {
        val changes = EditChanges(time = LocalTime(7, 0), block = Patch("Evening"), others = mapOf("sort_order" to "2.5", "rule_patch" to """{"n":3,"days":[1,3]}"""))

        val back = EditCodec.decode(EditCodec.encode(changes))

        assertEquals(changes, back)
        val named = EditCodec.encode(changes.copy(skip = false), "2026-10-07")
        assertEquals(changes.copy(skip = false) to "2026-10-07", EditCodec.decode(named) to EditCodec.day(named))
    }

    @Test
    fun habitFieldsThisVersionDoesNotApplyReachAPeerAndComeBackAsWritten_SPEC_R76() {
        val (a, b, stretch) = pair { habits.create("stretch", monday, LocalTime(8, 0), Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))) }
        val others = mapOf("sort_order" to "2.5", "rule_patch" to """{"n":3,"days":[1,3]}""", "pause" to """{"from":"2026-10-07","until":"2026-10-09"}""")
        val changes = EditChanges(time = LocalTime(7, 0), others = others)
        val edit = runBlocking { a.occurrences.change(stretch, at(7, 8), changes) }
        fun World.Device.edit() = runBlocking { db.itemDao().edits(listOf(edit)) }.single()
        val written = a.edit().changes
        settle(a, b)
        assertEquals(changes, b.edit().toEdit().changes)
        assertEquals(at(7, 7), b.shown(stretch).single { it.original == at(7, 8) }.at)

        // The peer writes the row again as it undoes the edit, and the fields come back as they left.
        runBlocking { b.occurrences.undo(edit) }
        settle(a, b)
        for (d in listOf(a, b)) assertEquals(written to true, d.edit().let { it.changes to (it.deletedAt != null) }, d.name)
    }

    private fun refused(d: World.Device, sql: String) {
        try {
            runBlocking { d.db.useWriterConnection { it.execSQL(sql) } }
        } catch (e: Exception) {
            if (isConstraintViolation(e)) return
            throw e
        }
        fail("the database took: $sql")
    }
}
