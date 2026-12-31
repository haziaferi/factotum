package com.hazia.factotum.data.item

import com.hazia.factotum.core.recurrence.EditChanges
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.schedule.When
import com.hazia.factotum.core.schedule.WhenEnd
import com.hazia.factotum.core.schedule.WhenTime
import com.hazia.factotum.core.schedule.WhenUnit
import com.hazia.factotum.core.schedule.schedule
import com.hazia.factotum.core.schedule.text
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
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What waits for a person after two devices changed one thing apart, in words, and the answers (SPEC:R260). */
class ClashesTest {

    @get:Rule val tmp = TemporaryFolder()

    private val worlds = mutableListOf<World>()

    @After fun close() = worlds.forEach { it.close() }

    private val tue = LocalDate(2026, 12, 1)
    private val wed = LocalDate(2026, 12, 2)
    private val thu = LocalDate(2026, 12, 3)

    /** Two devices that both hold what [make] creates on the first; then each makes its change apart, A first, and they sync. */
    private fun apart(make: suspend World.Device.() -> String, onA: suspend World.Device.(String) -> Unit, onB: suspend World.Device.(String) -> Unit): Triple<World.Device, World.Device, String> {
        val w = World(tmp.root, 1).also { worlds += it }
        val a = w.Device("A")
        val b = w.Device("B")
        val id = runBlocking { a.make() }
        w.settle(listOf(a, b))
        w.syncthing.now += 10
        runBlocking { a.onA(id) }
        w.syncthing.now += 10
        runBlocking { b.onB(id) }
        w.settle(listOf(a, b))
        return Triple(a, b, id)
    }

    private fun moved() = apart({ items.createTask("Call the bank", LocalDate(2026, 11, 30)) }, { items.reschedule(it, tue, LocalTime(10, 30)) }, { items.reschedule(it, wed, LocalTime(9, 0)) })

    private fun World.Device.clashes() = runBlocking { app.clashes.clashes() }

    private fun World.Device.answer(clash: Clash, answer: Answer) = runBlocking { app.clashes.answer(clash, answer) }

    private fun World.Device.task(id: String) = runBlocking { items.item(id) }!!

    private fun settle(vararg d: World.Device) = worlds.last().settle(d.toList())

    @Test
    fun eachDeviceReadsItsOwnVersionFirst_SPEC_R260() {
        val (a, b) = moved()
        val onA = a.clashes().single()
        assertEquals("Call the bank" to null, onA.title to onA.about)
        assertEquals("Once on Tue 1 Dec at 10:30" to "Once on Wed 2 Dec at 09:00", onA.mine to onA.theirs)
        assertTrue(onA.canKeepBoth)
        val onB = b.clashes().single()
        assertEquals("Once on Wed 2 Dec at 09:00" to "Once on Tue 1 Dec at 10:30", onB.mine to onB.theirs)
    }

    @Test
    fun eachAnswerKeepsWhatItSaysOnBothDevices_SPEC_R260() {
        for ((answer, kept) in listOf(Answer.KEEP_MINE to listOf(tue), Answer.TAKE_THEIRS to listOf(wed), Answer.KEEP_BOTH to listOf(tue, wed))) {
            tmp.root.listFiles()?.forEach { it.deleteRecursively() }
            val (a, b) = moved()
            assertTrue(a.answer(a.clashes().single(), answer))
            settle(a, b)
            for (d in listOf(a, b)) {
                assertEquals(kept, d.rows().keys.map { d.task(it).start!! }.sorted(), "$answer on ${d.name}")
                assertEquals(emptyList(), d.clashes(), "$answer on ${d.name}")
            }
            worlds.removeLast().close()
        }
    }

    /** The other device changes it again while the card is open: the version the person never saw is not taken. */
    @Test
    fun anAnswerToAnotherVersionThanTheOneShownChangesNothing_SPEC_R260() {
        val (a, b, id) = moved()
        val shown = a.clashes().single()
        worlds.last().syncthing.now += 10
        runBlocking { b.items.reschedule(id, thu) }
        settle(a, b)

        assertFalse(a.answer(shown, Answer.TAKE_THEIRS))
        assertEquals(tue, a.task(id).start)
        val now = a.clashes().single()
        assertEquals("Once on Thu 3 Dec all day", now.theirs)
        assertTrue(a.answer(now, Answer.TAKE_THEIRS))
        assertEquals(thu, a.task(id).start)
        assertFalse(a.answer(now, Answer.KEEP_MINE), "a settled question was answered again")
    }

    @Test
    fun aVersionThatDeletedTheItemSaysSoAndOffersNoKeepBoth_SPEC_R260() {
        val (a, b, id) = apart({ items.createTask("Call the bank", tue) }, { items.delete(it) }, { items.reschedule(it, wed) })
        val onA = a.clashes().single()
        assertEquals("Moved to the Trash" to "Once on Wed 2 Dec all day", onA.mine to onA.theirs)
        assertFalse(onA.canKeepBoth)
        assertFalse(b.clashes().single().canKeepBoth)
        assertTrue(b.answer(b.clashes().single(), Answer.TAKE_THEIRS))
        settle(a, b)
        assertEquals(listOf(true, true), listOf(a, b).map { it.task(id).deleted })
    }

    @Test
    fun anItemDeletedOnBothDevicesAsksNothing_SPEC_R260() {
        val (a, b) = apart({ items.createTask("Call the bank", tue) }, { items.delete(it) }, { items.delete(it) })
        assertEquals(emptyList(), a.clashes() + b.clashes())
    }

    /** Set by hand to what the other device has, there is nothing left to choose; moved on from there, there is again. */
    @Test
    fun anItemSetToTheOthersVersionAsksNothing_SPEC_R260() {
        val (a, b, id) = moved()
        val shown = a.clashes().single()
        runBlocking { a.items.reschedule(id, wed, LocalTime(9, 0)) }
        assertEquals(emptyList(), a.clashes())
        assertFalse(a.answer(shown, Answer.KEEP_BOTH), "an exact copy was made")
        runBlocking { a.items.reschedule(id, thu, LocalTime(9, 0)) }
        assertEquals("Once on Thu 3 Dec at 09:00", a.clashes().single().mine)
        runBlocking { a.items.reschedule(id, wed, LocalTime(9, 0)) }
        settle(a, b)
        assertEquals(emptyList(), a.clashes() + b.clashes())
        assertEquals(listOf(wed, wed), listOf(a, b).map { it.task(id).start })
    }

    @Test
    fun oneOccurrenceMovedTwiceIsNamedAndAnswered_SPEC_R260() {
        val at = LocalDateTime(2026, 12, 8, 9, 0)
        val (a, b, id) = apart(
            { items.createTask("Report", tue, LocalTime(9, 0), recurrence = weekly) },
            { occurrences.move(it, at, LocalDate(2026, 12, 9)) },
            { occurrences.move(it, at, LocalDate(2026, 12, 10), LocalTime(7, 30)) },
        )
        val onA = a.clashes().single()
        assertEquals("Report" to "Tue 8 Dec at 09:00", onA.title to onA.about)
        assertEquals("On Wed 9 Dec at 09:00" to "On Thu 10 Dec at 07:30", onA.mine to onA.theirs)
        val onB = b.clashes().single()
        assertEquals("On Thu 10 Dec at 07:30" to "On Wed 9 Dec at 09:00", onB.mine to onB.theirs)

        assertTrue(a.answer(onA, Answer.KEEP_MINE))
        settle(a, b)
        for (d in listOf(a, b)) {
            val days = runBlocking { d.occurrences.occurrences(id, LocalDateTime(2026, 12, 7, 0, 0), LocalDateTime(2026, 12, 14, 0, 0)) }.map { it.at }
            assertEquals(listOf(LocalDateTime(2026, 12, 9, 9, 0)), days, d.name)
            assertEquals(emptyList(), d.clashes(), d.name)
        }
    }

    private val weekly = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=WEEKLY;BYDAY=TU")))
    private val eighth = LocalDateTime(2026, 12, 8, 9, 0)

    private suspend fun World.Device.report(at: LocalTime? = LocalTime(9, 0)) = items.createTask("Report", tue, at, recurrence = weekly)

    /** Where the occurrence of the 8th, and any added that week, stands. */
    private fun World.Device.week(id: String) =
        runBlocking { occurrences.occurrences(id, LocalDateTime(2026, 12, 7, 0, 0), LocalDateTime(2026, 12, 14, 0, 0)) }

    /** Moved twice here and once there: one card, for where each side left it, and the answer puts it there. */
    @Test
    fun aSideThatMovedItTwiceIsAskedAboutOnceAndKeptWhereItLeftIt_SPEC_R260() {
        val (a, b, id) = apart(
            { report() },
            { occurrences.move(it, eighth, wed.plus(7, DateTimeUnit.DAY)); occurrences.move(it, eighth, LocalDate(2026, 12, 11)) },
            { occurrences.move(it, eighth, LocalDate(2026, 12, 10)) },
        )
        val card = a.clashes().single()
        assertEquals("On Fri 11 Dec at 09:00" to "On Thu 10 Dec at 09:00", card.mine to card.theirs)
        assertTrue(a.answer(card, Answer.KEEP_MINE))
        settle(a, b)
        for (d in listOf(a, b)) {
            assertEquals(listOf(LocalDateTime(2026, 12, 11, 9, 0)), d.week(id).map { it.at }, d.name)
            assertEquals(emptyList(), d.clashes(), d.name)
        }
    }

    /** A third device's version is asked about in its turn, never settled by an answer it was not part of. */
    @Test
    fun aThirdDevicesVersionIsAskedAboutAfterTheFirstTwo_SPEC_R260() {
        val w = World(tmp.root, 1).also { worlds += it }
        val (a, b, c) = listOf("A", "B", "C").map { w.Device(it) }
        val id = runBlocking { a.report() }
        settle(a, b, c)
        for ((d, day) in listOf(a to 9, b to 10, c to 11)) {
            w.syncthing.now += 10
            runBlocking { d.occurrences.move(id, eighth, LocalDate(2026, 12, day)) }
        }
        settle(a, b, c)
        for (d in listOf(a, b, c)) assertEquals(1, d.clashes().size, d.name)
        assertEquals("On Fri 11 Dec at 09:00", c.clashes().single().mine, "C is asked about its own version first")
        val first = a.clashes().single()
        assertEquals("On Wed 9 Dec at 09:00" to "On Thu 10 Dec at 09:00", first.mine to first.theirs)
        assertTrue(a.answer(first, Answer.TAKE_THEIRS))
        val second = a.clashes().single()
        assertEquals("On Thu 10 Dec at 09:00" to "On Fri 11 Dec at 09:00", second.mine to second.theirs)
        assertEquals(first.id, second.id, "the card closed on the next version")
        assertTrue(a.answer(second, Answer.TAKE_THEIRS))
        settle(a, b, c)
        for (d in listOf(a, b, c)) {
            assertEquals(listOf(LocalDateTime(2026, 12, 11, 9, 0)), d.week(id).map { it.at }, d.name)
            assertEquals(emptyList(), d.clashes(), d.name)
        }
    }

    @Test
    fun anAnswerToAnOccurrencesOldVersionChangesNothing_SPEC_R260() {
        val (a, b, id) = apart({ report() }, { }, { })
        runBlocking { a.occurrences.move(id, eighth, LocalDate(2026, 12, 9)) }
        // B's moves reach A; A's is not sent, so B moves it again without knowing of it.
        fun moveOnB(day: Int) {
            worlds.last().syncthing.now += 10
            runBlocking { b.occurrences.move(id, eighth, LocalDate(2026, 12, day)) }
            b.export()
            worlds.last().syncthing.session("A", "B")
            a.import()
        }
        moveOnB(10)
        val shown = a.clashes().single()
        moveOnB(11)

        assertFalse(a.answer(shown, Answer.KEEP_MINE))
        assertEquals(listOf(LocalDate(2026, 12, 11)), a.week(id).map { it.at.date })
        val now = a.clashes().single()
        assertEquals(shown.id to "On Fri 11 Dec at 09:00", now.id to now.theirs)
    }

    /** On a whole-day item, and on one with a length: what only the other side set goes with it. */
    @Test
    fun theOthersTimeAndLengthGoWithIt_SPEC_R74() {
        val (a, b, id) = apart({ report(null) }, { occurrences.move(it, LocalDateTime(2026, 12, 8, 0, 0), LocalDate(2026, 12, 9)) },
            { occurrences.move(it, LocalDateTime(2026, 12, 8, 0, 0), LocalDate(2026, 12, 10), LocalTime(7, 30)) })
        val card = a.clashes().single()
        assertEquals("On Wed 9 Dec all day" to "On Thu 10 Dec at 07:30", card.mine to card.theirs)
        assertTrue(a.answer(card, Answer.KEEP_MINE))
        settle(a, b)
        for (d in listOf(a, b)) assertEquals(LocalDateTime(2026, 12, 9, 0, 0), d.week(id).single().at, d.name)
        worlds.removeLast().close()
        tmp.root.listFiles()?.forEach { it.deleteRecursively() }

        val length: suspend World.Device.(String, Int, Long?) -> Unit = { item, day, min -> occurrences.change(item, eighth, EditChanges(movedTo = LocalDate(2026, 12, day), durationMin = min)) }
        val (x, y, walk) = apart({ habits.create("Walk", tue, LocalTime(9, 0), weekly, durationMin = 30) }, { length(it, 9, null) }, { length(it, 10, 45) })
        val habit = x.clashes().single()
        assertEquals("On Wed 9 Dec at 09:00" to "On Thu 10 Dec at 09:00, 45 minutes", habit.mine to habit.theirs)
        assertTrue(x.answer(habit, Answer.KEEP_MINE))
        settle(x, y)
        for (d in listOf(x, y)) assertEquals(30L, d.week(walk).single().durationMin, d.name)
    }

    /** An edit cannot take a length away from an item with none of its own (SPEC:R74, Not): the card says it stays. */
    @Test
    fun aLengthThatStaysIsOnTheCard_SPEC_R260() {
        val (a, _, id) = apart({ report() }, { occurrences.move(it, eighth, LocalDate(2026, 12, 9)) },
            { occurrences.change(it, eighth, EditChanges(movedTo = LocalDate(2026, 12, 10), durationMin = 45)) })
        val card = a.clashes().single()
        assertEquals("On Wed 9 Dec at 09:00, 45 minutes" to "On Thu 10 Dec at 09:00, 45 minutes", card.mine to card.theirs)
        assertTrue(a.answer(card, Answer.KEEP_MINE))
        assertEquals(45L, a.week(id).single().durationMin)
    }

    @Test
    fun keepBothKeepsEachVersionsLengthAndTheTitleSet_SPEC_R74() {
        val (a, b, id) = apart({ report() },
            { occurrences.change(it, eighth, EditChanges(movedTo = LocalDate(2026, 12, 9), durationMin = 30, title = "Report, short")) },
            { occurrences.change(it, eighth, EditChanges(movedTo = LocalDate(2026, 12, 10), durationMin = 45)) })
        assertTrue(a.answer(a.clashes().single(), Answer.KEEP_BOTH))
        settle(a, b)
        for (d in listOf(a, b)) assertEquals(listOf(9 to 30L, 10 to 45L), d.week(id).map { it.at.date.day to it.durationMin }, d.name)
        // A title one version set is the occurrence's, whichever day is kept (SPEC:R73).
        for (d in listOf(a, b)) assertEquals(listOf("Report, short", "Report, short"), d.week(id).map { it.title }, d.name)
        assertEquals(emptyList(), a.clashes() + b.clashes())
    }

    /** Skipped on both sides, or no longer in the series: no answer would change what shows. A changed time takes the question along (SPEC:R72). */
    @Test
    fun anOccurrenceSkippedOnBothOrGoneAsksNothing_SPEC_R260() {
        val (a, b) = apart({ report() }, { occurrences.skip(it, eighth) }, { occurrences.move(it, eighth, wed); occurrences.skip(it, eighth) })
        assertEquals(emptyList(), a.clashes() + b.clashes())
        worlds.removeLast().close()
        tmp.root.listFiles()?.forEach { it.deleteRecursively() }

        val (x, y, id) = apart({ report() }, { occurrences.move(it, eighth, LocalDate(2026, 12, 9)) }, { occurrences.move(it, eighth, LocalDate(2026, 12, 10)) })
        runBlocking { x.items.reschedule(id, tue, LocalTime(11, 0)) }
        settle(x, y)
        assertEquals(listOf("On Wed 9 Dec at 11:00", "On Thu 10 Dec at 11:00"), listOf(x, y).map { it.clashes().single().mine })
        runBlocking { x.items.setRecurrence(id, Recurrence.Rule(requireNotNull(RRule.parse("FREQ=WEEKLY;BYDAY=FR")))) }
        settle(x, y)
        assertEquals(emptyList(), x.clashes() + y.clashes())
    }

    /** One device skipped it, the other moved it: the card reads "Skipped", offers no "Keep both", and each answer holds on both. */
    @Test
    fun aSkipAgainstAMoveIsAskedAbout_SPEC_R260() {
        for ((answer, left) in listOf(Answer.KEEP_MINE to emptyList<LocalDateTime>(), Answer.TAKE_THEIRS to listOf(LocalDateTime(2026, 12, 10, 9, 0)))) {
            val (a, b, id) = apart({ report() }, { occurrences.skip(it, eighth) }, { occurrences.move(it, eighth, LocalDate(2026, 12, 10)) })
            val card = a.clashes().single()
            assertEquals(listOf("Tue 8 Dec at 09:00", "Skipped", "On Thu 10 Dec at 09:00"), listOf(card.about, card.mine, card.theirs))
            assertEquals("On Thu 10 Dec at 09:00" to "Skipped", b.clashes().single().let { it.mine to it.theirs })
            assertFalse(card.canKeepBoth || b.clashes().single().canKeepBoth)
            assertTrue(a.answer(card, answer))
            settle(a, b)
            for (d in listOf(a, b)) assertEquals(left to emptyList<Clash>(), d.week(id).map { it.at } to d.clashes(), "$answer on ${d.name}")
            worlds.removeLast().close()
            tmp.root.listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    /** A clash on an occurrence of an item in this device's Trash waits there, and is asked once the item is restored. */
    @Test
    fun aClashOnAnItemInTheTrashIsAskedOnceItIsRestored_SPEC_R260() {
        val (a, b, id) = apart({ report() }, { occurrences.move(it, eighth, LocalDate(2026, 12, 9)) }, { occurrences.skip(it, eighth) })
        runBlocking { a.items.delete(id) }
        settle(a, b)
        assertEquals(emptyList(), a.clashes() + b.clashes())
        runBlocking { b.items.restore(id) }
        settle(a, b)
        assertEquals(listOf("On Wed 9 Dec at 09:00" to "Skipped", "Skipped" to "On Wed 9 Dec at 09:00"), listOf(a, b).map { d -> d.clashes().single().let { it.mine to it.theirs } })
    }

    /**
     * Whatever two or three devices did to an occurrence and the days around it, the card's words are what the answer
     * leaves: 24 weeks of random edits, each answered and read back.
     */
    @Test
    fun theCardSaysWhatEachAnswerLeaves_SPEC_R260() {
        val random = Random(260)
        for ((names, answer) in listOf(listOf("A", "B") to Answer.KEEP_MINE, listOf("A", "B", "C") to Answer.TAKE_THEIRS)) {
            val w = World(tmp.newFolder(), 1).also { worlds += it }
            val devices = names.map { w.Device(it) }
            val a = devices.first()
            val id = runBlocking { a.report() }
            w.settle(devices)
            val weeks = (0 until 24).map { LocalDateTime(tue.plus(7 * it, DateTimeUnit.DAY), LocalTime(9, 0)) }
            for (round in 1..2) for (d in devices.shuffled(random)) for (at in weeks) runBlocking {
                w.syncthing.now += 1
                when (random.nextInt(6)) {
                    0, 1 -> d.occurrences.move(id, at, at.date.plus(random.nextInt(1, 5), DateTimeUnit.DAY), LocalTime(random.nextInt(7, 12), 0).takeIf { random.nextBoolean() })
                    2 -> d.occurrences.change(id, at, EditChanges(time = LocalTime(random.nextInt(7, 12), 30), title = "Report $round".takeIf { random.nextBoolean() }))
                    4 -> d.occurrences.skip(id, at)
                    3 -> d.occurrences.thisDay(id, at.date.plus(random.nextInt(0, 5), DateTimeUnit.DAY), EditChanges(time = LocalTime(18, 0)))
                }
            }
            w.settle(devices)
            var answered = 0
            var skipped = 0
            var cards = a.clashes()
            while (cards.isNotEmpty()) {
                for (card in cards) {
                    val at = weeks.single { "at=$it," in card.id }
                    assertTrue(a.answer(card, answer))
                    val shown = runBlocking { a.occurrences.occurrences(id, LocalDateTime(at.date, LocalTime(0, 0)), LocalDateTime(at.date.plus(7, DateTimeUnit.DAY), LocalTime(0, 0))) }.singleOrNull { it.original == at }
                    assertEquals(if (answer == Answer.KEEP_MINE) card.mine else card.theirs, shown?.text(true, null, a.now.date) ?: "Skipped", card.id)
                    answered++
                    if ("Skipped" in listOf(card.mine, card.theirs)) skipped++
                    // Each device made one version a week at most, so more cards than that is a question asked again without end.
                    assertTrue(answered <= weeks.size * devices.size, "asked again: ${card.id}")
                }
                cards = a.clashes()
            }
            // Every week is one of the series, so a question left here is one no card asked.
            assertEquals(emptyList(), runBlocking { a.occurrences.questions() }.map { it.clash.later.latest.at }, "not asked about")
            assertTrue(answered >= 12, "only $answered cards")
            assertTrue(skipped >= 3, "only $skipped of them on a skip")
        }
    }

    /** A device that made neither version reads the later first, as that is the one it shows. */
    @Test
    fun aDeviceThatMadeNeitherVersionReadsTheLaterFirst_SPEC_R260() {
        val w = World(tmp.root, 1).also { worlds += it }
        val devices = listOf("A", "B", "C").map { w.Device(it) }
        val (a, b, c) = devices
        val id = runBlocking { a.report() }
        w.settle(devices)
        w.syncthing.now += 10
        runBlocking { a.occurrences.move(id, eighth, LocalDate(2026, 12, 9)) }
        w.syncthing.now += 10
        runBlocking { b.occurrences.move(id, eighth, LocalDate(2026, 12, 10)) }
        w.settle(devices)
        val card = c.clashes().single()
        assertEquals("On Thu 10 Dec at 09:00" to "On Wed 9 Dec at 09:00", card.mine to card.theirs)
        assertEquals(LocalDate(2026, 12, 10), c.week(id).single().at.date)
    }

    /** An item timed by its rule, not by a time of its own, still has the occurrence's time in the card's heading. */
    @Test
    fun anOccurrenceTimedByItsRuleIsNamedWithItsTime_SPEC_R260() {
        val twice = Recurrence.RuleSet(listOf(8, 20).map { requireNotNull(RRule.parse("FREQ=DAILY;BYHOUR=$it;BYMINUTE=0")) })
        val evening = LocalDateTime(2026, 12, 8, 20, 0)
        val (a) = apart({ habits.create("Stretch", tue, null, twice) }, { occurrences.move(it, evening, LocalDate(2026, 12, 9)) }, { occurrences.move(it, evening, LocalDate(2026, 12, 10)) })
        assertEquals("Tue 8 Dec at 20:00", a.clashes().single().about)
    }

    @Test
    fun aPatternChangedFromADayOnIsNamed_SPEC_R260() {
        val (a) = apart(
            { items.createTask("Report", tue, LocalTime(9, 0), recurrence = weekly) },
            { occurrences.fromNowOn(it, LocalDate(2026, 12, 7), EditChanges(weekDays = setOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY))) },
            { occurrences.fromNowOn(it, LocalDate(2026, 12, 7), EditChanges(weekDays = setOf(DayOfWeek.THURSDAY), time = LocalTime(8, 0))) },
        )
        val c = a.clashes().single()
        assertEquals("From Mon 7 Dec", c.about)
        // The other's time stays with either answer (SPEC:R74, Not), and the card says so.
        assertEquals("On Mon, Fri at 08:00" to "On Thu at 08:00", c.mine to c.theirs)
        assertFalse(c.canKeepBoth)
    }

    /** Two versions the sentence reads alike are told apart by what differs. */
    @Test
    fun versionsTheSentenceReadsAlikeAreToldApart_SPEC_R260() {
        val task = Item("t", ItemKind.TASK, "Report", null, tue, null, null, null, null, false, TaskStatus.PENDING, 0, null, null)
        assertEquals("Once on Tue 1 Dec all day, due Thu 3 Dec" to "Once on Tue 1 Dec all day, no due date", versionTexts(task.copy(due = thu), task, tue))
        val daily = task.copy(recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY"))))
        assertEquals(
            "Every day all day, starting Tue 1 Dec, forever" to "Every day all day, starting Wed 2 Dec, forever",
            versionTexts(daily, daily.copy(start = wed), tue),
        )
        assertEquals(
            "paused from Tue 1 Dec to Thu 3 Dec" to "not paused",
            versionTexts(daily.copy(pauseFrom = tue, pauseUntil = thu), daily, tue).let { (x, y) -> x.substringAfterLast("forever, ") to y.substringAfterLast("forever, ") },
        )
        assertEquals("Once on Tue 1 Dec all day, 30 minutes" to "Once on Tue 1 Dec all day, no length", versionTexts(task.copy(durationMin = 30), task, tue))
        assertEquals("No date" to "Once on Tue 1 Dec all day", versionTexts(task.copy(start = null), task, tue))
        fun until(year: Int) = daily.copy(recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY;UNTIL=${year}1231T235959"))))
        // The sentence says a year over a year away itself (SPEC:R249); two dates within a year each way of the reading need it added.
        assertEquals("Every day all day, until 31 Dec" to "Every day all day, until 31 Dec 2027", versionTexts(until(2026), until(2027), tue))
        val summer = LocalDate(2027, 6, 1)
        assertEquals("ending Thu 31 Dec 2026" to "ending Fri 31 Dec 2027", versionTexts(until(2026), until(2027), summer).let { (x, y) -> x.substringAfterLast(", ") to y.substringAfterLast(", ") })
        // A window past midnight ends on its last night, which its rule stores a day later (SPEC:R249).
        fun nights(year: Int) = When(true, tue, 1, WhenUnit.HOUR, days = DayOfWeek.entries.toSet(), time = WhenTime.Span(LocalTime(22, 0), LocalTime(1, 0)), end = WhenEnd.Until(LocalDate(year, 12, 31)))
            .schedule().let { daily.copy(at = it.at, recurrence = it.recurrence) }
        assertEquals("ending Thu 31 Dec 2026" to "ending Fri 31 Dec 2027", versionTexts(nights(2026), nights(2027), summer).let { (x, y) -> x.substringAfterLast(", ") to y.substringAfterLast(", ") })
        fun twice(year: Int) = daily.copy(recurrence = Recurrence.RuleSet(listOf(8, 20).map { requireNotNull(RRule.parse("FREQ=DAILY;UNTIL=${year}0630T235959;BYHOUR=$it;BYMINUTE=0")) }), at = LocalTime(8, 0))
        assertEquals("ending Wed 30 Jun 2027" to "ending Fri 30 Jun 2028", versionTexts(twice(2027), twice(2028), LocalDate(2027, 12, 1)).let { (x, y) -> x.substringAfterLast(", ") to y.substringAfterLast(", ") })
        fun planned(n: Int) = daily.copy(recurrence = Recurrence.Planned(n, Recurrence.Planned.Per.WEEK, setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.FRIDAY)))
        assertEquals("1 time a week on Mon, Tue, Fri" to "3 times a week on Mon, Tue, Fri", versionTexts(planned(1), planned(3), tue).let { (x, y) -> x.substringAfter("2026, ") to y.substringAfter("2026, ") })
        // A year the sentence shows is not said again.
        val later = LocalDate(2028, 6, 1)
        assertEquals(
            "Repeats by its own rule, starting Tue 1 Dec 2026 all day, 1 time a week on Mon, Tue, Fri" to "Repeats by its own rule, starting Tue 1 Dec 2026 all day, 3 times a week on Mon, Tue, Fri",
            versionTexts(planned(1), planned(3), later),
        )
        assertEquals("Once on Tue 1 Dec 2026 all day, due Thu 3 Dec 2026" to "Once on Tue 1 Dec 2026 all day, no due date", versionTexts(task.copy(due = thu), task, later))
        // One rule of its own from one day: only the time tells them apart, and "own rule" does not say it.
        assertEquals(
            "Tue 1 Dec at 10:00" to "Tue 1 Dec at 09:00",
            versionTexts(planned(3).copy(at = LocalTime(10, 0)), planned(3).copy(at = LocalTime(9, 0)), tue).let { (x, y) -> x.substringAfter("starting ") to y.substringAfter("starting ") },
        )
    }

    /** One difference the sentences show does not hide another they leave out: a start moved, a year on, a rule of its own. */
    @Test
    fun aDifferenceInTheSentencesHidesNoOther_SPEC_R260() {
        val task = Item("t", ItemKind.TASK, "Report", null, tue, null, null, null, null, false, TaskStatus.PENDING, 0, null, null)
        val daily = task.copy(recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY"))), at = LocalTime(9, 0))
        assertEquals(
            "Every day at 10:00, starting Tue 1 Dec, forever" to "Every day at 09:00, starting Thu 3 Dec, forever",
            versionTexts(daily.copy(at = LocalTime(10, 0)), daily.copy(start = thu), tue),
        )
        assertEquals("Every day at 10:00, forever" to "Every day at 09:00, forever", versionTexts(daily.copy(at = LocalTime(10, 0)), daily, tue))
        val nextYear = LocalDate(2027, 12, 1)
        assertEquals("Once on Tue 1 Dec at 10:00, in 2026" to "Once on Wed 1 Dec all day, in 2027", versionTexts(task.copy(at = LocalTime(10, 0)), task.copy(start = nextYear), tue))
        fun until(year: Int, hour: Int) = daily.copy(recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY;UNTIL=${year}1231T235959"))), at = LocalTime(hour, 0))
        assertEquals("ending Thu 31 Dec 2026" to "ending Fri 31 Dec 2027", versionTexts(until(2026, 9), until(2027, 10), LocalDate(2027, 6, 1)).let { (x, y) -> x.substringAfterLast(", ") to y.substringAfterLast(", ") })
        fun planned(n: Int, from: LocalDate) = daily.copy(start = from, recurrence = Recurrence.Planned(n, Recurrence.Planned.Per.WEEK, setOf(DayOfWeek.MONDAY)))
        assertEquals("1 time a week on Mon" to "3 times a week on Mon", versionTexts(planned(1, tue), planned(3, wed), tue).let { (x, y) -> x.substringAfter("2026, ") to y.substringAfter("2026, ") })
        assertEquals("Moved to the Trash" to "Once on Wed 1 Dec all day", versionTexts(task.copy(deleted = true), task.copy(start = nextYear), tue))
    }
}
