package com.hazia.factotum.core.recurrence

import com.hazia.factotum.core.sync.Stamp
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * ADR 11's cases (`decisions/cases/11-occurrence-edits.jsonl`) on the edit engine, with the
 * fixture of `tools/occurrence_sim.py`: a weekly Tuesday task, a Mon/Wed/Fri 08:00 series, and a
 * planned item with no days of its own, over three weeks from Monday 5 October 2026.
 */
class OccurrenceEditsTest {

    private val monday = LocalDate(2026, 10, 5)
    private val from = LocalDateTime(monday, LocalTime(0, 0))
    private val to = LocalDateTime(LocalDate(2026, 10, 26), LocalTime(0, 0))
    private var hlc = 0L

    private fun weekly(vararg days: String) = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=WEEKLY;BYDAY=" + days.joinToString(","))))

    private fun day(d: Int) = LocalDate(2026, 10, d)

    private fun edit(scope: EditScope, changes: EditChanges, at: LocalDateTime? = null, date: LocalDate? = null, device: String = "A", seen: Set<String> = emptySet()) =
        OccurrenceEdit("e${++hlc}", scope, at, date, changes = changes, created = Stamp(hlc, device), seen = seen)

    private fun report(edits: List<OccurrenceEdit>, title: String = "Report") =
        weekly("TU").occurrencesWithEdits("T", LocalDateTime(monday, LocalTime(9, 0)), title, null, edits, from, to)

    private fun stretch(edits: List<OccurrenceEdit>) =
        weekly("MO", "WE", "FR").occurrencesWithEdits("H", LocalDateTime(monday, LocalTime(8, 0)), "Stretch", 15, edits, from, to)

    private fun dates(o: List<Occurrence>) = o.map { it.at.date.day }

    /** The latest edits of each question's two sides. */
    private fun asked(vararg edits: OccurrenceEdit) = clashes(edits.toList()).map { it.earlier.latest to it.later.latest }

    @Test
    fun tendrilTaskMoveOne_movingOneTuesdayMovesThatOneOnly() {
        val move = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(14)), at = LocalDateTime(day(13), LocalTime(9, 0)))

        assertEquals(listOf(6, 14, 20), dates(report(listOf(move))))
    }

    @Test
    fun tendrilHabitSkipOne_skippingOneLeavesTheRest() {
        val skip = edit(EditScope.OCCURRENCE, EditChanges(skip = true), at = LocalDateTime(day(7), LocalTime(8, 0)))

        assertEquals(listOf(5, 9), dates(stretch(listOf(skip))).take(2))
    }

    @Test
    fun tendrilHabitMoveThisWeek_movingWednesdayToThursdayLeavesLaterWeeks() {
        val move = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(8)), at = LocalDateTime(day(7), LocalTime(8, 0)))

        assertEquals(listOf(5, 8, 9, 12), dates(stretch(listOf(move))).take(4))
    }

    @Test
    fun tendrilPlannerWeekConfirm_aConfirmedWeekHoldsForThatWeekOnly() {
        val confirm = edit(EditScope.WEEK, EditChanges(weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY)), date = monday)

        val swim = null.occurrencesWithEdits("P", LocalDateTime(monday, LocalTime(18, 0)), "Swim", null, listOf(confirm), from, to)

        assertEquals(listOf(5, 7, 10), dates(swim))
    }

    @Test
    fun tendrilHabitFromNowOn_sevenFromTheTwelfthAndEightBefore() {
        val fromNow = edit(EditScope.FROM, EditChanges(time = LocalTime(7, 0)), date = day(12))

        assertEquals(List(3) { LocalTime(8, 0) } + List(6) { LocalTime(7, 0) }, stretch(listOf(fromNow)).map { it.at.time })
    }

    @Test
    fun tendrilConcurrentFieldEdits_aRetimeAndARenameOfOneOccurrenceBothHold() {
        val friday = LocalDateTime(day(9), LocalTime(8, 0))
        val retime = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(7, 30)), at = friday, device = "A")
        val rename = edit(EditScope.OCCURRENCE, EditChanges(title = "Stretch, slowly"), at = friday, device = "B")

        val got = stretch(listOf(rename, retime)).single { it.original == friday }

        assertEquals(LocalDateTime(day(9), LocalTime(7, 30)), got.at)
        assertEquals("Stretch, slowly", got.title)
    }

    @Test
    fun sharedConcurrentMovesOnce_twoMovesOfOneOccurrenceLeaveItOnce() {
        val tuesday = LocalDateTime(day(13), LocalTime(9, 0))
        val toWednesday = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(14)), at = tuesday, device = "A")
        val toThursday = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(15)), at = tuesday, device = "B")

        // Applied in stamp order, the later move wins; either order leaves one occurrence.
        assertEquals(listOf(6, 15, 20), dates(report(listOf(toThursday, toWednesday))))
    }

    @Test
    fun sharedRenameReachesMoved_renamingTheSeriesRenamesAMovedOccurrence() {
        val move = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(14)), at = LocalDateTime(day(13), LocalTime(9, 0)))

        assertEquals(setOf("Weekly report"), report(listOf(move), title = "Weekly report").map { it.title }.toSet())
    }

    @Test
    fun ownerOccurrenceClashAsks_twoRetimesAskAndARetimeAgainstARenameDoesNot() {
        val friday = LocalDateTime(day(9), LocalTime(8, 0))
        val a = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(7, 30)), at = friday, device = "A")
        val b = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(6, 45)), at = friday, device = "B")
        val rename = edit(EditScope.OCCURRENCE, EditChanges(title = "Evening stretch"), at = friday, device = "B")

        assertEquals(listOf(a to b), asked(a, b))
        assertEquals(emptyList(), clashes(listOf(a, rename)))
    }

    @Test
    fun aCorrectionMadeAfterSeeingTheOtherEditIsNoClash() {
        val friday = LocalDateTime(day(9), LocalTime(8, 0))
        val a = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(7, 30)), at = friday, device = "A")
        val b = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(6, 45)), at = friday, device = "B", seen = setOf(a.id))

        assertEquals(emptyList(), clashes(listOf(a, b)))
    }

    @Test
    fun twoEditsSettingTheSameValueAreNoClash() {
        val friday = LocalDateTime(day(9), LocalTime(8, 0))
        val a = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(7, 30)), at = friday, device = "A")
        val b = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(7, 30)), at = friday, device = "B")

        assertEquals(emptyList(), clashes(listOf(a, b)))
    }

    @Test
    fun aLaterEditThatHasSeenBothSettlesTheClash() {
        val friday = LocalDateTime(day(9), LocalTime(8, 0))
        val a = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(7, 30)), at = friday, device = "A")
        val b = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(6, 45)), at = friday, device = "B")
        val answer = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(6, 45)), at = friday, device = "A", seen = setOf(a.id, b.id))

        assertEquals(emptyList(), clashes(listOf(a, b, answer)))
    }

    @Test
    fun anEditMadeWithoutSeeingAnotherClashesWithItThoughItSawALaterOne() {
        // A and E edit apart; D, which has seen only E's, edits after both: D never saw A's.
        val friday = LocalDateTime(day(9), LocalTime(8, 0))
        val a = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(7, 30)), at = friday, device = "A")
        val e = edit(EditScope.OCCURRENCE, EditChanges(title = "Stretch, slowly"), at = friday, device = "E")
        val d = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(6, 45)), at = friday, device = "D", seen = setOf(e.id))

        assertEquals(listOf(a to d), asked(a, e, d))
    }

    /** SPEC:R260: a device that changed it twice is asked about once, with all it set. */
    @Test
    fun aSideThatEditedTwiceIsOneVersion_SPEC_R260() {
        val friday = LocalDateTime(day(9), LocalTime(8, 0))
        val moved = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(10)), at = friday, device = "A")
        val b = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(11)), at = friday, device = "B")
        val retimed = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(7, 30)), at = friday, device = "A", seen = setOf(moved.id))

        val clash = clashes(listOf(moved, b, retimed)).single()
        assertEquals(b to retimed, clash.earlier.latest to clash.later.latest)
        assertEquals(EditChanges(movedTo = day(10), time = LocalTime(7, 30)), clash.later.changes)
        assertEquals(setOf(moved.id, retimed.id), clash.later.made)
        assertEquals(setOf(moved.id, retimed.id, b.id), clash.seen)

        val back = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(11)), at = friday, device = "A", seen = setOf(moved.id, retimed.id))
        assertEquals(emptyList(), asked(moved, b, retimed, back), "a move since put right was asked about")
    }

    /** Both had seen it moved; one then retimed it and the other moved it again: the first move is no question. */
    @Test
    fun whatBothSidesKnewIsNeithersVersion_SPEC_R260() {
        val friday = LocalDateTime(day(9), LocalTime(8, 0))
        val moved = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(10)), at = friday, device = "C")
        val retimed = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(7, 30)), at = friday, device = "A", seen = setOf(moved.id))
        val again = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(11)), at = friday, device = "B", seen = setOf(moved.id))

        assertEquals(emptyList(), asked(moved, retimed, again))
    }

    /** C saw B's edit, which had seen A's, before A's reached C: A's is no news to it. */
    @Test
    fun whatASeenEditHadSeenIsKnownToo_SPEC_R260() {
        val friday = LocalDateTime(day(9), LocalTime(8, 0))
        val a = edit(EditScope.OCCURRENCE, EditChanges(durationMin = 30), at = friday, device = "A")
        val b = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(6, 45)), at = friday, device = "B", seen = setOf(a.id))
        val c = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(9, 0)), at = friday, device = "C", seen = setOf(b.id)) // a had not reached C
        val d = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(10, 0)), at = friday, device = "D", seen = setOf(a.id))

        val clash = clashes(listOf(a, b, c, d)).single()

        assertEquals(setOf(b.id, c.id), clash.earlier.made)
        assertEquals(setOf(d.id), clash.later.made)
        assertEquals(null, clash.later.changes.durationMin)
    }

    /** A rule and week days are each a whole pattern: the newer one replaces the other. */
    @Test
    fun aVersionHoldsOnePattern_SPEC_R260() {
        val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
        val days = edit(EditScope.FROM, EditChanges(weekDays = setOf(DayOfWeek.FRIDAY), time = LocalTime(7, 0)), date = day(12))
        val rule = edit(EditScope.FROM, EditChanges(rule = daily), date = day(12))
        val again = edit(EditScope.FROM, EditChanges(weekDays = setOf(DayOfWeek.MONDAY)), date = day(12))

        assertEquals(EditChanges(rule = daily, time = LocalTime(7, 0)), listOf(days, rule).schedule())
        assertEquals(EditChanges(weekDays = setOf(DayOfWeek.MONDAY), time = LocalTime(7, 0)), listOf(again, rule, days).schedule())
    }

    @Test
    fun fromNowOnReachesOccurrencesWhereTheyAreNow() {
        val movedLater = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(14)), at = LocalDateTime(day(6), LocalTime(9, 0)))
        val movedEarlier = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(9)), at = LocalDateTime(day(13), LocalTime(9, 0)))
        val eleven = edit(EditScope.FROM, EditChanges(time = LocalTime(11, 0)), date = day(12))

        val got = report(listOf(movedLater, movedEarlier, eleven)).map { it.at }

        assertEquals(listOf(LocalDateTime(day(9), LocalTime(9, 0)), LocalDateTime(day(14), LocalTime(11, 0)), LocalDateTime(day(20), LocalTime(11, 0))), got)
    }

    @Test
    fun aConfirmedWeekReplacesTheSeriesDaysAndKeepsWhatWasMovedOrAddedThere() {
        // As in Tendril, where a move is a skip and an added entry, both applied after the week's days.
        val moveIn = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(13)), at = LocalDateTime(day(6), LocalTime(9, 0)))
        val extra = edit(EditScope.EXTRA, EditChanges(), at = LocalDateTime(day(15), LocalTime(9, 0)))
        val confirm = edit(EditScope.WEEK, EditChanges(weekDays = setOf(DayOfWeek.FRIDAY)), date = day(12))

        assertEquals(listOf(13, 15, 16, 20), dates(report(listOf(moveIn, extra, confirm))))
    }

    @Test
    fun aNewWeeklyPatternFromADate() {
        val pattern = edit(EditScope.FROM, EditChanges(weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)), date = day(12))

        assertEquals(listOf(6, 12, 15, 19, 22), dates(report(listOf(pattern))))
    }

    @Test
    fun onlyOneOccurrenceMoves() {
        assertFailsWith<IllegalArgumentException> { edit(EditScope.FROM, EditChanges(movedTo = day(14)), date = day(12)) }
        assertFailsWith<IllegalArgumentException> { edit(EditScope.DAY, EditChanges(movedTo = day(14)), date = day(13)) }
    }

    @Test
    fun anOccurrenceMovedInFromOutsideTheWindowShows() {
        val move = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(21)), at = LocalDateTime(day(27), LocalTime(9, 0)))

        assertEquals(listOf(6, 13, 20, 21), dates(report(listOf(move))))
    }

    @Test
    fun anAddedOccurrenceAtASeriesTimeKeepsBoth() {
        val extra = edit(EditScope.EXTRA, EditChanges(), at = LocalDateTime(day(6), LocalTime(9, 0)))

        assertEquals(listOf(6, 6, 13, 20), dates(report(listOf(extra))))
    }

    /** An added occurrence has no name but its date-time, so a skip there is for it too; one added after the skip stays. */
    @Test
    fun aSkipTakesTheAddedOccurrencesAtItsDateTime_SPEC_R72() {
        fun at(d: Int) = LocalDateTime(day(d), LocalTime(9, 0))
        val alone = edit(EditScope.EXTRA, EditChanges(), at = at(14))
        val beside = edit(EditScope.EXTRA, EditChanges(), at = at(13))
        fun skip(d: Int) = edit(EditScope.OCCURRENCE, EditChanges(skip = true), at = at(d))

        assertEquals(listOf(6, 13, 13, 20), dates(report(listOf(alone, beside, skip(14)))))
        assertEquals(listOf(6, 14, 20), dates(report(listOf(alone, beside, skip(13)))))
        assertEquals(listOf(6, 14, 20), dates(report(listOf(skip(13), skip(14), edit(EditScope.EXTRA, EditChanges(), at = at(14))))))
        val retime = edit(EditScope.OCCURRENCE, EditChanges(time = LocalTime(10, 0)), at = at(13))
        assertEquals(listOf(at(6), at(13), LocalDateTime(day(13), LocalTime(10, 0)), at(14), at(20)), report(listOf(alone, beside, retime)).map { it.at }, "only a skip reaches them")
        val moved = edit(EditScope.OCCURRENCE, EditChanges(movedTo = day(15)), at = at(13))
        assertEquals(listOf(6, 13, 15, 20), dates(report(listOf(beside, moved))))
        assertEquals(listOf(6, 20), dates(report(listOf(beside, moved, skip(13)))), "one moved from there has the same name")
    }

    private val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
    private val twiceADay = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY;BYHOUR=8,20;BYMINUTE=0")))

    /** An edit of the occurrence at [at] as a device writes it: with the day it names in [series], as it was then. */
    private fun named(series: Series, at: LocalDateTime, changes: EditChanges, device: String = "A") =
        edit(EditScope.OCCURRENCE, changes, at = at, device = device).copy(day = series.name(at).day)

    /** SPEC:R72: a daily item set from 08:00 to 20:00 keeps what was done to one day, on that day. */
    @Test
    fun anEditedDayStaysSoWhenTheTimeOfTheSeriesChanges_SPEC_R72() {
        fun morning(d: Int) = LocalDateTime(day(d), LocalTime(8, 0))
        fun evening(d: Int) = LocalDateTime(day(d), LocalTime(20, 0))
        val was = Series("D", daily, morning(5), emptyList(), true, MIDNIGHT)
        val skip = named(was, morning(6), EditChanges(skip = true))
        val move = named(was, morning(8), EditChanges(movedTo = day(9)))
        val rename = named(was, morning(10), EditChanges(title = "Slowly"))
        assertEquals(listOf("2026-10-06", "2026-10-08", "2026-10-10"), listOf(skip, move, rename).map { it.day })

        fun shown(edits: List<OccurrenceEdit>, at: LocalDateTime = evening(5), dayStart: LocalTime = MIDNIGHT, setTime: Boolean = true) =
            daily.occurrencesWithEdits("D", at, "Walk", null, edits, from, LocalDateTime(day(12), LocalTime(0, 0)), null, dayStart, setTime)
        val now = shown(listOf(skip, move, rename))
        assertEquals(listOf(5, 7, 9, 9, 10, 11).map(::evening), now.map { it.at })
        assertEquals(listOf(evening(10)), now.filter { it.title == "Slowly" }.map { it.at })
        // One whose edit does not say, from an older device, is read as its day's.
        assertEquals(now, shown(listOf(skip, move, rename).map { it.copy(day = null) }))
        // Turned into a whole-day item, and set to an hour before the day starts: its personal day is the same.
        assertEquals(listOf(5, 7, 9, 9, 10, 11), dates(shown(listOf(skip, move, rename), from, setTime = false)))
        assertEquals(listOf(6, 8), dates(shown(listOf(skip), LocalDateTime(day(6), LocalTime(1, 0)), LocalTime(4, 0))).take(2), "the night of the 6th is skipped")
    }

    /** SPEC:R50: with several a day, before the change or after it, only the times that stay keep what was done to them. */
    @Test
    fun withTwoTimesADayOnlyEditsAtATimeThatStayedHold_SPEC_R72() {
        fun at(d: Int, h: Int) = LocalDateTime(day(d), LocalTime(h, 0))
        val was = Series("D", twiceADay, at(5, 0), emptyList(), false, MIDNIGHT)
        val eight = named(was, at(6, 8), EditChanges(skip = true))
        val twenty = named(was, at(7, 20), EditChanges(skip = true))
        assertEquals(listOf<String?>("", ""), listOf(eight, twenty).map { it.day })
        fun shown(rule: Recurrence, start: LocalDateTime, edits: List<OccurrenceEdit>, setTime: Boolean) =
            rule.occurrencesWithEdits("D", start, "Pills", null, edits, from, LocalDateTime(day(8), LocalTime(0, 0)), null, MIDNIGHT, setTime).map { it.at }
        assertEquals(listOf(at(5, 20), at(6, 20)), shown(daily, at(5, 20), listOf(eight, twenty), true), "the 8:00 skipped is gone with its time")

        val once = named(Series("D", daily, at(5, 9), emptyList(), true, MIDNIGHT), at(6, 9), EditChanges(skip = true))
        assertEquals(6, shown(twiceADay, at(5, 0), listOf(once), false).size, "which of the two was it?")
    }

    /** Two records of one occurrence, made before and after its time changed, are both its own; one of another day is not. */
    @Test
    fun recordsAreFoundByTheOccurrenceTheyName_SPEC_R50() {
        fun at(d: Int, h: Int) = LocalDateTime(day(d), LocalTime(h, 0))
        val extra = edit(EditScope.EXTRA, EditChanges(), at = at(7, 8))
        val series = Series("D", daily, at(5, 20), listOf(extra), true, MIDNIGHT)
        val records = listOf(
            OccurrenceName(at(6, 8), "2026-10-06"), OccurrenceName(at(6, 20), "2026-10-06"), OccurrenceName(at(5, 8), ""),
            OccurrenceName(at(7, 8)), OccurrenceName(at(8, 8)),
        )
        val by = OccurrenceRecords(series, records) { it }
        assertEquals(listOf(records[1], records[0]), by.of(at(6, 20)))
        assertEquals(emptyList(), by.of(at(5, 20)), "one of several that day names its time alone")
        assertEquals(emptyList(), by.of(at(7, 20)), "the added one's is its own")
        assertEquals(listOf(records[3]), by.of(at(7, 8)))
        assertEquals(listOf(records[4]), by.of(at(8, 20)))
        assertEquals("" to null, series.name(at(7, 8)).day to series.name(at(9, 8)).day)
    }

    /** SPEC:R73: a skip against a move is a question, and the later version applies until it is answered. */
    @Test
    fun aSkipAgainstAMoveAsksAndTheLaterApplies_SPEC_R73() {
        val tuesday = LocalDateTime(day(13), LocalTime(9, 0))
        fun skip(device: String, seen: Set<String> = emptySet()) = edit(EditScope.OCCURRENCE, EditChanges(skip = true), at = tuesday, device = device, seen = seen)
        fun change(changes: EditChanges, seen: Set<String> = emptySet()) = edit(EditScope.OCCURRENCE, changes, at = tuesday, device = "B", seen = seen)

        for (changes in listOf(EditChanges(movedTo = day(14)), EditChanges(time = LocalTime(10, 0)), EditChanges(durationMin = 30))) {
            val first = skip("A")
            val then = change(changes)
            val last = skip("A")
            assertEquals(listOf(first to then), asked(first, then))
            assertEquals(3, report(listOf(first, then)).size, "$changes is the later")
            assertEquals(listOf(then to last), asked(then, last))
            assertEquals(2, report(listOf(then, last)).size, "the skip is the later")
            assertEquals(emptyList(), asked(first, change(changes, seen = setOf(first.id))))
            assertEquals(2, report(listOf(first, change(changes, seen = setOf(first.id)))).size, "made knowing of the skip")
        }
        assertEquals(emptyList(), asked(skip("A"), skip("B")), "both skipped it")
        val alone = skip("A")
        val renamed = change(EditChanges(title = "Report, short"))
        assertEquals(emptyList(), asked(alone, renamed), "a title is no question")
        assertEquals(2, report(listOf(alone, renamed)).size)
    }

    /** SPEC:R74: an answer that keeps the move says "not skipped", and the occurrence is back as the edits left it. */
    @Test
    fun anEditCanBringBackASkippedOccurrence_SPEC_R74() {
        val tuesday = LocalDateTime(day(13), LocalTime(9, 0))
        val beside = edit(EditScope.EXTRA, EditChanges(), at = tuesday)
        val rename = edit(EditScope.OCCURRENCE, EditChanges(title = "Report, short"), at = tuesday)
        val skip = edit(EditScope.OCCURRENCE, EditChanges(skip = true), at = tuesday)
        val late = edit(EditScope.FROM, EditChanges(time = LocalTime(11, 0)), date = day(12))
        val back = edit(EditScope.OCCURRENCE, EditChanges(skip = false), at = tuesday, seen = setOf(skip.id))
        assertEquals(listOf(6, 20), dates(report(listOf(beside, rename, skip, late))))
        val shown = report(listOf(beside, rename, skip, late, back)).filter { it.at.date == day(13) }
        assertEquals(listOf("Report" to 11, "Report, short" to 11), shown.map { it.title to it.at.hour })
    }

    @Test
    fun aNewRuleFromADateRepeatsDifferentlyFromThen() {
        val daily = edit(EditScope.FROM, EditChanges(rule = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))), date = day(19))

        assertEquals(listOf(6, 13) + (19..25).toList(), dates(report(listOf(daily))))
    }

    @Test
    fun aLaterCreatedRuleWithAnEarlierDateEndsTheEarlierCreatedOne() {
        val daily = edit(EditScope.FROM, EditChanges(rule = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))), date = day(19))
        val weeklyAgain = edit(EditScope.FROM, EditChanges(rule = weekly("TU")), date = day(12))

        assertEquals(listOf(6, 13, 20), dates(report(listOf(daily, weeklyAgain))))
    }
}
