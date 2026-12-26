package com.hazia.factotum.core.schedule

import com.hazia.factotum.core.recurrence.Frequency
import com.hazia.factotum.core.recurrence.GapUnit
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.RollUnit
import com.hazia.factotum.core.recurrence.TimeWindow
import com.hazia.factotum.core.recurrence.WeekdayNum
import com.hazia.factotum.core.recurrence.occurrences
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.DayOfWeek.FRIDAY
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.DayOfWeek.SATURDAY
import kotlinx.datetime.DayOfWeek.SUNDAY
import kotlinx.datetime.DayOfWeek.THURSDAY
import kotlinx.datetime.DayOfWeek.TUESDAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The When sentence (SPEC:R249): what it writes, what it reads back, and what it says. */
class WhenTest {

    private val id = "01JB8Z3K4Q7M2N5P6R8S9T0V1W"
    private val dec1 = LocalDate(2026, 12, 1)
    private fun t(h: Int, m: Int = 0) = LocalTime(h, m)
    private fun at(vararg times: LocalTime) = WhenTime.At(times.toList())
    private fun every(n: Int, unit: WhenUnit, start: LocalDate = dec1) = When(true, start, n, unit)
    /** The sentence as it is read on 1 December 2026. */
    private fun When.text(showStart: Boolean = false) = text(dec1, showStart)

    /** Every row of R249's table but "for [n] days", which reads back as its until, and the edges of each. */
    private val sentences: List<When> = listOf(
        When(false, dec1, time = at(t(10, 30))),
        When(false, dec1, time = WhenTime.Span(t(9), t(17))),
        When(false, dec1, time = WhenTime.Span(t(22), t(2))),
        When(false, dec1),
        When(false, dec1, lastDay = LocalDate(2026, 12, 3)),
        When(false, dec1, time = WhenTime.Span(t(18), t(12)), lastDay = LocalDate(2026, 12, 4)),
        every(1, WhenUnit.DAY).copy(time = at(t(8))),
        every(3, WhenUnit.DAY).copy(time = at(t(8)), end = WhenEnd.Count(10)),
        every(2, WhenUnit.WEEK).copy(days = setOf(MONDAY, THURSDAY), time = at(t(9)), end = WhenEnd.Until(LocalDate(2027, 6, 30))),
        every(1, WhenUnit.WEEK).copy(time = at(t(9))),
        every(1, WhenUnit.WEEK).copy(days = setOf(SATURDAY, SUNDAY)),
        every(1, WhenUnit.DAY).copy(time = at(t(8), t(13), t(20, 30))),
        every(1, WhenUnit.WEEK).copy(days = setOf(MONDAY, FRIDAY), time = at(t(7), t(19))),
        every(1, WhenUnit.MONTH).copy(monthDay = MonthDay.Day(1), time = at(t(9))),
        every(1, WhenUnit.MONTH, LocalDate(2027, 1, 31)).copy(monthDay = MonthDay.Day(31)),
        every(2, WhenUnit.MONTH).copy(monthDay = MonthDay.Day(30)),
        every(1, WhenUnit.MONTH).copy(monthDay = MonthDay.Day(-1)),
        every(1, WhenUnit.MONTH).copy(monthDay = MonthDay.Nth(2, TUESDAY), time = at(t(18))),
        every(1, WhenUnit.MONTH).copy(monthDay = MonthDay.Nth(-1, FRIDAY)),
        every(1, WhenUnit.YEAR, LocalDate(2028, 2, 29)),
        every(1, WhenUnit.YEAR).copy(time = WhenTime.Span(t(19), t(23))),
        every(1, WhenUnit.WEEK).copy(lastDay = LocalDate(2026, 12, 3)),
        every(20, WhenUnit.MINUTE).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(9), t(17))),
        every(20, WhenUnit.MINUTE).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(22), t(1))),
        every(45, WhenUnit.MINUTE).copy(days = setOf(MONDAY, TUESDAY), time = WhenTime.Span(t(9), t(12))),
        every(2, WhenUnit.HOUR).copy(days = DayOfWeek.entries.take(5).toSet(), time = WhenTime.Span(t(9), t(17)), end = WhenEnd.Until(LocalDate(2027, 1, 31))),
        every(4, WhenUnit.HOUR).copy(days = DayOfWeek.entries.toSet()),
        // Windows in which no two times share a minute past the hour, on any day and on named ones.
        every(45, WhenUnit.MINUTE).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(9), t(10, 30))),
        every(45, WhenUnit.MINUTE).copy(days = DayOfWeek.entries.take(5).toSet(), time = WhenTime.Span(t(9), t(10, 30)), end = WhenEnd.Until(LocalDate(2027, 1, 31))),
        every(3, WhenUnit.HOUR).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(9), t(12))),
        // Windows past midnight: ending at midnight or just after it, on named days, and with an end.
        every(1, WhenUnit.HOUR).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(20), t(0))),
        every(30, WhenUnit.MINUTE).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(22), t(0, 30))),
        every(45, WhenUnit.MINUTE).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(23), t(0, 30))),
        every(20, WhenUnit.MINUTE).copy(days = setOf(MONDAY), time = WhenTime.Span(t(22), t(1))),
        every(1, WhenUnit.HOUR).copy(days = setOf(SATURDAY, SUNDAY), time = WhenTime.Span(t(22), t(2)), end = WhenEnd.Until(LocalDate(2026, 12, 13))),
        every(1, WhenUnit.HOUR).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(23), t(0)), end = WhenEnd.Until(LocalDate(2026, 12, 13))),
        every(1, WhenUnit.DAY).copy(time = WhenTime.Random(1, t(9), t(17))),
        every(1, WhenUnit.WEEK).copy(days = setOf(MONDAY, THURSDAY), time = WhenTime.Random(3, t(22), t(2)), end = WhenEnd.Count(30)),
        every(1, WhenUnit.DAY).copy(time = WhenTime.Random(2, t(22), t(2)), end = WhenEnd.Until(LocalDate(2027, 3, 1))),
        every(1, WhenUnit.DAY).copy(random = 2..4, time = WhenTime.Span(t(22), t(0)), end = WhenEnd.Until(LocalDate(2027, 3, 1))),
        every(1, WhenUnit.DAY).copy(random = 2..4, time = at(t(9))),
        every(1, WhenUnit.DAY).copy(random = 2..4, time = WhenTime.Span(t(9), t(12)), end = WhenEnd.Until(LocalDate(2027, 3, 1))),
        every(1, WhenUnit.MINUTE).copy(random = 20..40, time = WhenTime.Span(t(9), t(17)), end = WhenEnd.Count(50)),
        every(1, WhenUnit.MONTH).copy(random = 1..2, time = at(t(10))),
        every(3, WhenUnit.DAY).copy(afterDone = true, time = at(t(9))),
        every(2, WhenUnit.WEEK).copy(afterDone = true),
    )

    @Test
    fun eachSentenceReadsBackFromWhatItWrites_SPEC_R249() {
        for (w in sentences) {
            val stored = w.schedule()
            val read = assertNotNull(stored.sentence(), "unread: ${w.text()} as $stored")
            assertEquals(stored, read.schedule(), w.text())
            assertEquals(w.text(), read.text(), "$stored")
        }
    }

    @Test
    fun eachSentenceIsStoredAsR62sForms_SPEC_R249() {
        val dec2 = LocalDate(2026, 12, 2)
        assertEquals(Schedule(dec1, t(22), dec2, t(2)), When(false, dec1, time = WhenTime.Span(t(22), t(2))).schedule())
        assertEquals(Schedule(dec1, t(9), null, t(17)), When(false, dec1, time = WhenTime.Span(t(9), t(17))).schedule())
        assertEquals(Schedule(dec1, endDate = LocalDate(2026, 12, 3)), When(false, dec1, lastDay = LocalDate(2026, 12, 3)).schedule())
        assertEquals(Schedule(dec1, recurrence = Recurrence.Rule(RRule(Frequency.WEEKLY))), every(1, WhenUnit.WEEK).schedule())
        assertEquals(
            Schedule(dec1, t(9), recurrence = Recurrence.Rule(RRule(
                Frequency.WEEKLY, 2, until = LocalDateTime(2027, 6, 30, 23, 59, 59),
                byDay = listOf(WeekdayNum(null, MONDAY), WeekdayNum(null, THURSDAY)),
            ))),
            every(2, WhenUnit.WEEK).copy(days = setOf(THURSDAY, MONDAY), time = at(t(9)), end = WhenEnd.Until(LocalDate(2027, 6, 30))).schedule(),
        )
        assertEquals(
            Schedule(dec1, t(8), recurrence = Recurrence.RuleSet(listOf(
                RRule(Frequency.DAILY, byHour = listOf(8), byMinute = listOf(0)),
                RRule(Frequency.DAILY, byHour = listOf(20), byMinute = listOf(30)),
            ))),
            every(1, WhenUnit.DAY).copy(time = at(t(20, 30), t(8))).schedule(),
        )
        assertEquals(
            Schedule(dec1, recurrence = Recurrence.RandomWindow(setOf(MONDAY, THURSDAY), t(22), t(2), 3, total = 30)),
            every(1, WhenUnit.WEEK).copy(days = setOf(MONDAY, THURSDAY), time = WhenTime.Random(3, t(22), t(2)), end = WhenEnd.Count(30)).schedule(),
        )
        assertEquals(
            Schedule(dec1, recurrence = Recurrence.RandomDays(20, 40, GapUnit.MINUTE, TimeWindow(t(9), t(17)), total = 50)),
            every(1, WhenUnit.MINUTE).copy(random = 20..40, time = WhenTime.Span(t(9), t(17)), end = WhenEnd.Count(50)).schedule(),
        )
        assertEquals(
            Schedule(dec1, t(9), recurrence = Recurrence.Rolling(3, RollUnit.DAY)),
            every(3, WhenUnit.DAY).copy(afterDone = true, time = at(t(9))).schedule(),
        )
        assertEquals(
            Schedule(dec1, t(9), recurrence = Recurrence.Rule(RRule(Frequency.DAILY, until = LocalDateTime(2026, 12, 7, 23, 59, 59), byHour = listOf(9, 11, 13, 15, 17), byMinute = listOf(0)))),
            every(2, WhenUnit.HOUR).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(9), t(17)), end = WhenEnd.ForDays(7)).schedule(),
        )
    }

    @Test
    fun theApprovedMockupsSentencesRead_SPEC_R249() {
        assertEquals("Once on Tue 1 Dec at 10:30", When(false, dec1, time = at(t(10, 30))).text())
        val fortnightly = every(2, WhenUnit.WEEK).copy(days = setOf(MONDAY, THURSDAY), time = at(t(9)), end = WhenEnd.Until(LocalDate(2027, 6, 30)))
        assertEquals("Every 2 weeks on Mon, Thu at 09:00, until 30 Jun", fortnightly.text())
        // when-m3.html shows "last: Mon 29 Jun", a mock date: 29 June 2027 is a Tuesday, and the even weeks from
        // Monday 30 November give Monday 28 June.
        assertEquals("Next: Thu 3 Dec 09:00 · last: Mon 28 Jun", fortnightly.readout(id, LocalDateTime(dec1, t(8))))
    }

    @Test
    fun theWordsAreTheGrammars_SPEC_R249() {
        assertEquals("Once on Tue 1 Dec all day", When(false, dec1).text())
        assertEquals("Once on Tue 1 Dec from 22:00 to 02:00 the next day", When(false, dec1, time = WhenTime.Span(t(22), t(2))).text())
        assertEquals("Once on Tue 1 Dec all day to Thu 3 Dec", When(false, dec1, lastDay = LocalDate(2026, 12, 3)).text())
        assertEquals("Every day at 08:00 and 13:00, forever", every(1, WhenUnit.DAY).copy(time = at(t(13), t(8))).text())
        assertEquals("Every week on weekends all day, 5 times in all", every(1, WhenUnit.WEEK).copy(days = setOf(SUNDAY, SATURDAY), end = WhenEnd.Count(5)).text())
        assertEquals("Every week on weekdays at 07:00, forever", every(1, WhenUnit.WEEK).copy(days = DayOfWeek.entries.take(5).toSet(), time = at(t(7))).text())
        assertEquals("Every month on the last day all day, forever", every(1, WhenUnit.MONTH).copy(monthDay = MonthDay.Day(-1)).text())
        assertEquals("Every month on the 2nd Tue at 18:00, forever", every(1, WhenUnit.MONTH).copy(monthDay = MonthDay.Nth(2, TUESDAY), time = at(t(18))).text())
        assertEquals("Every year on 1 Dec all day, forever", every(1, WhenUnit.YEAR).text())
        assertEquals(
            "Every 20 minutes on any day between 22:00 and 01:00 the next day, for 7 days",
            every(20, WhenUnit.MINUTE).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(22), t(1)), end = WhenEnd.ForDays(7)).text(),
        )
        assertEquals("Every 2–4 days at random at 09:00, forever", every(1, WhenUnit.DAY).copy(random = 4..2, time = at(t(9))).text())
        assertEquals(
            "Every day at 3 random times between 22:00 and 02:00 the next day, forever",
            every(1, WhenUnit.DAY).copy(time = WhenTime.Random(3, t(22), t(2))).text(),
        )
        assertEquals("Every 3 days after it's done at 09:00, forever", every(3, WhenUnit.DAY).copy(afterDone = true, time = at(t(9))).text())
        assertEquals("Every week on Tue all day, starting Tue 1 Dec, forever", every(1, WhenUnit.WEEK).text(showStart = true))
    }

    @Test
    fun aSentenceExpandsToTheDaysItSays_SPEC_R249() {
        fun When.first(n: Int): List<LocalDateTime> {
            val s = schedule()
            val dtstart = LocalDateTime(s.start, s.at ?: t(0))
            return s.recurrence!!.occurrences(id, dtstart, dtstart, LocalDateTime(2032, 1, 1, 0, 0)).take(n)
        }
        // Day 31 falls on the last day of shorter months.
        assertEquals(
            listOf(LocalDate(2027, 1, 31), LocalDate(2027, 2, 28), LocalDate(2027, 3, 31), LocalDate(2027, 4, 30)),
            every(1, WhenUnit.MONTH, LocalDate(2027, 1, 31)).copy(monthDay = MonthDay.Day(31)).first(4).map { it.date },
        )
        // 29 February falls on 28 February in other years.
        assertEquals(
            listOf(LocalDate(2028, 2, 29), LocalDate(2029, 2, 28), LocalDate(2030, 2, 28)),
            every(1, WhenUnit.YEAR, LocalDate(2028, 2, 29)).first(3).map { it.date },
        )
        // Minutes restart at the window's start each day, past midnight included; the first night opens at the start.
        val night = every(20, WhenUnit.MINUTE).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(22), t(1))).first(11)
        assertEquals(
            listOf(t(22), t(22, 20), t(22, 40), t(23), t(23, 20), t(23, 40), t(0), t(0, 20), t(0, 40), t(1), t(22)),
            night.map { it.time },
        )
        assertEquals(LocalDateTime(2026, 12, 1, 22, 0), night[0])
        assertEquals(LocalDateTime(2026, 12, 2, 1, 0), night[9])
        // Every 45 minutes from 09:00 to 12:00: 09:00, 09:45, 10:30, 11:15, 12:00, on the days named.
        val m45 = every(45, WhenUnit.MINUTE).copy(days = setOf(MONDAY, TUESDAY), time = WhenTime.Span(t(9), t(12))).first(6)
        assertEquals(listOf(t(9), t(9, 45), t(10, 30), t(11, 15), t(12), t(9)), m45.map { it.time })
        assertEquals(LocalDate(2026, 12, 7), m45[5].date)
        // Two times a day are both kept, on every day.
        assertEquals(
            listOf(LocalDateTime(2026, 12, 1, 8, 0), LocalDateTime(2026, 12, 1, 13, 0), LocalDateTime(2026, 12, 2, 8, 0)),
            every(1, WhenUnit.DAY).copy(time = at(t(8), t(13))).first(3),
        )
    }

    /** The dates and times of [this] sentence from its start to the end of [last]. */
    private fun When.upTo(last: LocalDate): List<LocalDateTime> {
        val s = schedule()
        val dtstart = LocalDateTime(s.start, s.at ?: t(0))
        return s.recurrence!!.occurrences(id, dtstart, dtstart, LocalDateTime(last, t(23, 59)))
    }

    @Test
    fun aNightWindowOnNamedDaysRunsIntoTheDayAfterEach_SPEC_R249() {
        val mon = LocalDate(2026, 12, 7)
        val tue = LocalDate(2026, 12, 8)
        val night = every(1, WhenUnit.HOUR).copy(days = setOf(MONDAY), time = WhenTime.Span(t(22), t(1)))
        val monday = listOf(LocalDateTime(mon, t(22)), LocalDateTime(mon, t(23)), LocalDateTime(tue, t(0)), LocalDateTime(tue, t(1)))
        assertEquals(monday, night.upTo(LocalDate(2026, 12, 13)))
        assertEquals(monday, night.copy(start = mon).upTo(LocalDate(2026, 12, 13)), "from a Monday, nothing before its own night opens")
        assertEquals("Every hour on Mon between 22:00 and 01:00 the next day, forever", assertNotNull(night.schedule().sentence()).text())
    }

    @Test
    fun aWindowPastMidnightRunsItsLastNightWhole_SPEC_R249() {
        val until = LocalDate(2026, 12, 2)
        val after = LocalDate(2026, 12, 3)
        fun lastOf(w: When) = w.copy(end = WhenEnd.Until(until)).upTo(LocalDate(2026, 12, 20)).last()
        assertEquals(LocalDateTime(after, t(1)), lastOf(every(1, WhenUnit.HOUR).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(22), t(1)))))
        assertEquals(LocalDateTime(until, t(23)), lastOf(every(1, WhenUnit.HOUR).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(22), t(23)))))
        // Random times too: the last night's second half falls past midnight, and the night after never opens.
        val random = every(1, WhenUnit.DAY).copy(time = WhenTime.Random(4, t(22), t(2)), end = WhenEnd.Until(until)).upTo(LocalDate(2026, 12, 20))
        assertEquals(8, random.size)
        assertEquals(after, random.last().date)
        val gaps = every(30, WhenUnit.MINUTE).copy(random = 30..30, time = WhenTime.Span(t(22), t(1)), end = WhenEnd.Until(until)).upTo(LocalDate(2026, 12, 20))
        assertEquals(LocalDateTime(after, t(0, 30)), gaps.last())
        assertEquals("Every day at 4 random times between 22:00 and 02:00 the next day, until 2 Dec", every(1, WhenUnit.DAY).copy(time = WhenTime.Random(4, t(22), t(2)), end = WhenEnd.Until(until)).schedule().sentence()?.text())
    }

    @Test
    fun aWindowItsStepDoesNotFillReadsBackToItsLastTime_SPEC_R249() {
        val now = LocalDateTime(dec1, t(8))
        val uneven = every(2, WhenUnit.HOUR).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(9), t(18)))
        // While it is being chosen the end stays as typed, so another step still reaches it; the readout says the last time.
        assertEquals("Every 2 hours on any day between 09:00 and 18:00, forever", uneven.text())
        assertEquals("Next: Tue 1 Dec 09:00 · each day's last at 17:00", uneven.readout(id, now))
        assertEquals("Next: Tue 1 Dec 09:00", uneven.copy(every = 3).readout(id, now))
        val read = assertNotNull(uneven.schedule().sentence())
        assertEquals("Every 2 hours on any day between 09:00 and 17:00, forever", read.text())
        assertEquals(uneven.schedule(), read.schedule())
        assertEquals("Next: Tue 1 Dec 09:00", read.readout(id, now))
        assertEquals("Next: Tue 1 Dec 22:00 · each day's last at 00:30", every(50, WhenUnit.MINUTE).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(22), t(1))).readout(id, now))
    }

    @Test
    fun aWindowHoldingOneTimeReadsAsThatTimeADay_SPEC_R249() {
        val short = every(2, WhenUnit.HOUR).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(9), t(10)))
        assertEquals("Every day at 09:00, forever", assertNotNull(short.schedule().sentence()).text())
        assertEquals("Next: Tue 1 Dec 09:00 · once a day", short.readout(id, LocalDateTime(dec1, t(8))))
        val named = short.copy(days = setOf(MONDAY, FRIDAY), end = WhenEnd.Until(LocalDate(2027, 1, 31)))
        assertEquals("Every week on Mon, Fri at 09:00, until 31 Jan", assertNotNull(named.schedule().sentence()).text())
        assertEquals("Every day at 00:00, forever", assertNotNull(every(24, WhenUnit.HOUR).copy(days = DayOfWeek.entries.toSet()).schedule().sentence()).text())
    }

    @Test
    fun setTimesReadBackAsSetTimesHoweverEvenlyTheyFall_SPEC_R249() {
        for (w in listOf(every(1, WhenUnit.DAY), every(1, WhenUnit.WEEK).copy(days = setOf(MONDAY, FRIDAY)))) {
            val even = w.copy(time = at(t(9), t(9, 45), t(10, 30)))
            assertEquals(even.text(), assertNotNull(even.schedule().sentence()).text())
        }
    }

    @Test
    fun randomTimesNeverOutnumberTheirWindowsMinutes_SPEC_R249() {
        val six = every(1, WhenUnit.DAY).copy(time = WhenTime.Random(6, t(9), t(9, 5)))
        assertEquals(WhenTime.Random(5, t(9), t(9, 5)), six.normalised().time)
        assertNotNull(six.schedule())
        assertTrue(six.readout(id, LocalDateTime(dec1, t(8))).startsWith("Next: Tue 1 Dec"))
        assertEquals(WhenTime.Random(6, t(9), t(10)), six.copy(time = WhenTime.Random(6, t(9), t(9))).normalised().time, "equal ends are an hour apart, room for six")
        assertEquals(WhenTime.Random(6, t(23, 58), t(0, 4)), six.copy(time = WhenTime.Random(6, t(23, 58), t(0, 4))).normalised().time)
    }

    @Test
    fun aScheduleTheGrammarCannotSayReadsAsItsOwnRule_SPEC_R249() {
        assertNull(Schedule(dec1, recurrence = Recurrence.Planned(2, Recurrence.Planned.Per.DAY)).sentence())
        // Cron's "the 1st, or any Monday": two rules the sentence has no word for.
        val cron = Recurrence.RuleSet(listOf(RRule(Frequency.MONTHLY, byMonthDay = listOf(1)), RRule(Frequency.WEEKLY, byDay = listOf(WeekdayNum(null, MONDAY)))))
        assertNull(Schedule(dec1, t(9), recurrence = cron).sentence())
        // A part the sentence would drop on writing back.
        assertNull(Schedule(dec1, t(9), recurrence = Recurrence.Rule(RRule(Frequency.DAILY, byMonth = listOf(6, 7)))).sentence())
        assertNull(Schedule(dec1, t(9), recurrence = Recurrence.Rule(RRule(Frequency.MINUTELY, 15))).sentence())
        // A monthly rule on the 31st that skips shorter months is not "day 31".
        assertNull(Schedule(LocalDate(2027, 1, 31), recurrence = Recurrence.Rule(RRule(Frequency.MONTHLY))).sentence())
        // Several times a day that do not share the rest of the rule.
        val mixed = Recurrence.RuleSet(listOf(RRule(Frequency.DAILY, byHour = listOf(8), byMinute = listOf(0)), RRule(Frequency.DAILY, 2, byHour = listOf(20), byMinute = listOf(0))))
        assertNull(Schedule(dec1, t(8), recurrence = mixed).sentence())
    }

    @Test
    fun aRuleNamingOnlyItsStartsOwnDayReadsAsThePlainRule_SPEC_R249() {
        val weekly = Schedule(dec1, t(9), recurrence = Recurrence.Rule(RRule(Frequency.WEEKLY, byDay = listOf(WeekdayNum(null, TUESDAY)))))
        assertEquals("Every week on Tue at 09:00, forever", assertNotNull(weekly.sentence()).text())
        val monthly = Schedule(dec1, t(9), recurrence = Recurrence.Rule(RRule(Frequency.MONTHLY, byMonthDay = listOf(1))))
        assertEquals("Every month on day 1 at 09:00, forever", assertNotNull(monthly.sentence()).text())
        // What capture's *weekly and *monthly write (R247).
        assertEquals("Every week on Tue all day, forever", assertNotNull(Schedule(dec1, recurrence = Recurrence.Rule(RRule(Frequency.WEEKLY))).sentence()).text())
    }

    @Test
    fun theOptionsNoStoredFormHoldsAreNotOffered_SPEC_R249() {
        val after = every(1, WhenUnit.DAY).copy(afterDone = true)
        assertEquals(listOf(WhenUnit.DAY, WhenUnit.WEEK, WhenUnit.MONTH), after.units())
        assertEquals(listOf(EndKind.FOREVER), after.endKinds())
        assertEquals(WhenUnit.DAY, after.copy(unit = WhenUnit.HOUR).normalised().unit)
        assertEquals(WhenEnd.Forever, after.copy(end = WhenEnd.Count(3)).normalised().end)
        assertEquals(at(t(8)), after.copy(time = at(t(8), t(20))).normalised().time)

        val random = every(1, WhenUnit.DAY).copy(random = 1..3, time = at(t(9)))
        assertFalse(WhenUnit.YEAR in random.units())
        assertEquals(listOf(TimeKind.SPAN), random.copy(unit = WhenUnit.HOUR).timeKinds())
        assertFalse(random.saysOn())

        assertFalse(TimeKind.RANDOM in every(2, WhenUnit.DAY).timeKinds())
        assertFalse(TimeKind.RANDOM in every(1, WhenUnit.MONTH).timeKinds())
        assertTrue(TimeKind.RANDOM in every(1, WhenUnit.WEEK).timeKinds())

        assertFalse(EndKind.COUNT in every(1, WhenUnit.DAY).copy(time = at(t(8), t(20))).endKinds())
        assertFalse(EndKind.COUNT in every(30, WhenUnit.MINUTE).copy(time = WhenTime.Span(t(9), t(17))).endKinds())
        assertTrue(EndKind.COUNT in every(1, WhenUnit.DAY).copy(time = at(t(8))).endKinds())
        assertTrue(EndKind.FOR_DAYS in every(30, WhenUnit.MINUTE).endKinds())
        assertFalse(EndKind.FOR_DAYS in every(1, WhenUnit.DAY).endKinds())

        assertEquals(at(t(20)), When(false, dec1, time = at(t(20), t(8))).normalised().time)
        assertEquals(listOf(TimeKind.AT, TimeKind.SPAN, TimeKind.NONE), When(false, dec1).timeKinds())
    }

    @Test
    fun anItemsKindLimitsWhatItsSentenceOffers_SPEC_R249() {
        val task = WhenLimits(ends = false, rolls = false)
        val once = When(false, dec1, time = WhenTime.Span(t(22), t(2)), lastDay = LocalDate(2026, 12, 4), limits = task)
        assertEquals(listOf(TimeKind.AT, TimeKind.NONE), once.timeKinds())
        assertEquals(Schedule(dec1, t(22)), once.schedule())
        // A window by minutes is not an end, so a task keeps it.
        assertTrue(TimeKind.SPAN in every(30, WhenUnit.MINUTE).copy(limits = task).timeKinds())
        assertEquals(Recurrence.Rule(RRule(Frequency.DAILY, 3)), every(3, WhenUnit.DAY).copy(afterDone = true, limits = task).schedule().recurrence)

        val reminder = WhenLimits(ends = false, rolls = false, timed = true)
        assertEquals(listOf(TimeKind.AT), every(1, WhenUnit.DAY).copy(limits = reminder).timeKinds())
        assertEquals(listOf(TimeKind.SPAN), every(30, WhenUnit.MINUTE).copy(limits = reminder).timeKinds())
        assertFalse(WhenUnit.MINUTE in every(1, WhenUnit.DAY).copy(random = 1..2, limits = reminder).units())
        assertNotNull(every(1, WhenUnit.DAY).copy(limits = reminder).schedule().at)
        assertNotNull(every(1, WhenUnit.MINUTE).copy(random = 20..40, limits = reminder).schedule().at)
    }

    @Test
    fun aChoiceMadeImpossibleFallsBackAndBackwardsInputIsSwapped_SPEC_R249() {
        assertEquals(2..4, every(1, WhenUnit.DAY).copy(random = 4..2, time = at(t(9))).normalised().random)
        assertEquals(WhenEnd.Until(dec1), every(1, WhenUnit.DAY).copy(end = WhenEnd.Until(LocalDate(2026, 11, 1))).normalised().end)
        assertEquals(setOf(TUESDAY), every(1, WhenUnit.WEEK).copy(days = emptySet()).normalised().days)
        // Going random keeps a window as the window the gap's time falls in.
        assertEquals(WhenTime.Span(t(9), t(12)), every(1, WhenUnit.DAY).copy(time = WhenTime.Random(1, t(9), t(12)), random = 1..2).normalised().time)
        // A span typed with equal ends lasts an hour.
        assertEquals(WhenTime.Span(t(9), t(10)), When(false, dec1, time = WhenTime.Span(t(9), t(9))).normalised().time)
        // A last day the time already implies is dropped: the next day of an overnight span, or the day itself.
        assertNull(When(false, dec1, time = WhenTime.Span(t(22), t(2)), lastDay = LocalDate(2026, 12, 2)).normalised().lastDay)
        assertNull(When(false, dec1, lastDay = dec1).normalised().lastDay)
        assertNull(When(false, dec1, time = at(t(9)), lastDay = LocalDate(2026, 12, 3)).normalised().lastDay)
    }

    @Test
    fun aDateOverAYearAwayShowsItsYear_SPEC_R249() {
        val inAYear = LocalDate(2027, 12, 1)
        val dayMore = LocalDate(2027, 12, 2)
        val yearAgo = LocalDate(2025, 12, 1)
        val dayLess = LocalDate(2025, 11, 30)
        val days = listOf(dayLess, yearAgo, inAYear, dayMore)
        assertEquals(listOf("Sun 30 Nov 2025", "Mon 1 Dec", "Wed 1 Dec", "Thu 2 Dec 2027"), days.map { day(it, dec1) })
        assertEquals(listOf("Once on Wed 1 Dec all day", "Once on Thu 2 Dec 2027 all day"), listOf(inAYear, dayMore).map { When(false, it).text() })
        val daily = every(1, WhenUnit.DAY)
        assertEquals(
            listOf("Every day all day, until 1 Dec", "Every day all day, until 2 Dec 2027", "Every day all day, until 30 Jun 2028"),
            listOf(inAYear, dayMore, LocalDate(2028, 6, 30)).map { daily.copy(end = WhenEnd.Until(it)).text() },
        )
        assertEquals("Every day all day, starting Sun 30 Nov 2025, forever", every(1, WhenUnit.DAY, dayLess).text(showStart = true))
        assertEquals("Once on Tue 1 Dec all day to Thu 2 Dec 2027", When(false, dec1, lastDay = dayMore).text())
        assertEquals("Once on Tue 1 Dec from 18:00 to 12:00 on Thu 2 Dec 2027", When(false, dec1, time = WhenTime.Span(t(18), t(12)), lastDay = dayMore).text())
        // The date a yearly repeat falls on is every year's, however far its start.
        assertEquals("Every year on 2 Dec all day, forever", every(1, WhenUnit.YEAR, dayMore).text())
        assertEquals(
            "Next: Thu 2 Dec 2027 · last: Fri 30 Jun 2028",
            every(1, WhenUnit.DAY, dayMore).copy(end = WhenEnd.Until(LocalDate(2028, 6, 30))).readout(id, LocalDateTime(dec1, t(8))),
        )
    }

    @Test
    fun theReadoutSaysTheNextAndTheLast_SPEC_R249() {
        val now = LocalDateTime(dec1, t(12))
        assertEquals("Next: none", When(false, dec1, time = at(t(10, 30))).readout(id, now))
        // A whole day is still to come all of that day.
        assertEquals("Next: Tue 1 Dec", When(false, dec1).readout(id, now))
        assertEquals("Next: Tue 1 Dec", every(1, WhenUnit.WEEK).readout(id, now))
        assertEquals("Next: Wed 2 Dec 10:30", When(false, LocalDate(2026, 12, 2), time = at(t(10, 30))).readout(id, now))
        assertEquals(
            "Next: Wed 2 Dec 08:00, Thu 3 Dec 08:00, Fri 4 Dec 08:00 · last: Thu 10 Dec",
            every(1, WhenUnit.DAY).copy(time = at(t(8)), end = WhenEnd.Count(10)).readout(id, now, count = 3),
        )
        assertEquals(
            "Next: Tue 1 Dec 12:00 · last: Mon 7 Dec",
            every(30, WhenUnit.MINUTE).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(9), t(17)), end = WhenEnd.ForDays(7)).readout(id, now),
        )
        // The last night runs past midnight, into the day after the end.
        assertEquals(
            "Next: Tue 1 Dec 22:00 · last: Thu 3 Dec",
            every(1, WhenUnit.HOUR).copy(days = DayOfWeek.entries.toSet(), time = WhenTime.Span(t(22), t(1)), end = WhenEnd.Until(LocalDate(2026, 12, 2))).readout(id, now),
        )
        val mondays = When(true, LocalDate(2026, 11, 30), 1, WhenUnit.WEEK, time = WhenTime.Random(1, t(22), t(2)), end = WhenEnd.Until(LocalDate(2026, 12, 14)))
        assertEquals("last: Tue 15 Dec", mondays.readout(id, now).substringAfter(" · "))
        assertEquals("Next: Thu 31 Dec · the last day in shorter months", every(1, WhenUnit.MONTH).copy(monthDay = MonthDay.Day(31)).readout(id, now))
        assertEquals("Next: Tue 29 Feb 2028 · 28 Feb in other years", every(1, WhenUnit.YEAR, LocalDate(2028, 2, 29)).readout(id, now))
        assertEquals("Random gaps of 2–4 days at 09:00", every(1, WhenUnit.DAY).copy(random = 2..4, time = at(t(9))).readout(id, now))
        assertEquals("3 days after each time it is marked done at 09:00", every(3, WhenUnit.DAY).copy(afterDone = true, time = at(t(9))).readout(id, now))
    }
}
