package com.hazia.factotum.data.item

import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.RollUnit
import com.hazia.factotum.core.schedule.MonthDay
import com.hazia.factotum.core.schedule.TimeKind
import com.hazia.factotum.core.schedule.When
import com.hazia.factotum.core.schedule.WhenEnd
import com.hazia.factotum.core.schedule.WhenTime
import com.hazia.factotum.core.schedule.WhenUnit
import com.hazia.factotum.core.schedule.schedule
import com.hazia.factotum.core.schedule.sentence
import com.hazia.factotum.core.schedule.text
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.sync.loadClock
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** A When sentence written to an item and read back from it (SPEC:R249). */
class WhenWriteTest {

    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun aSentenceWrittenToAnItemReadsBackAndKeepsItsDueDate_SPEC_R249() = runBlocking {
        val db = openFactotumDatabase(File(tmp.root, "when.db")).database
        try {
            var n = 0
            val items = ItemRepository(db, LocalWrites(db, db.syncDao().loadClock("A") { 1_000 }), { "id-${n++}" })
            val start = LocalDate(2026, 12, 1)
            val due = LocalDate(2026, 12, 20)
            val id = items.createTask("Call the bank", start, LocalTime(10, 30), due = due)
            assertEquals("Once on Tue 1 Dec at 10:30", items.item(id)!!.schedule()!!.sentence()!!.text(start))

            val fortnightly = When(
                true, start, 2, WhenUnit.WEEK, days = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY),
                time = WhenTime.At(listOf(LocalTime(9, 0), LocalTime(18, 0))), end = WhenEnd.Until(LocalDate(2027, 6, 30)),
            )
            items.setSchedule(id, fortnightly.schedule())
            val read = items.item(id)!!
            assertEquals(fortnightly.schedule(), read.schedule())
            assertEquals(fortnightly.text(start), read.schedule()!!.sentence()!!.text(start))
            assertEquals(due, read.due)

            val monthly = When(true, LocalDate(2027, 1, 31), unit = WhenUnit.MONTH, monthDay = MonthDay.Day(31))
            items.setSchedule(id, monthly.schedule())
            assertEquals("Every month on day 31 all day, forever", items.item(id)!!.schedule()!!.sentence()!!.text(start))

            // A task has no end of its own and does not roll: its sentence offers neither, and a span becomes its start.
            val task = items.item(id)!!.sentence()!!
            val asked = task.copy(repeats = false, time = WhenTime.Span(LocalTime(22, 0), LocalTime(2, 0)))
            assertFalse(TimeKind.SPAN in asked.timeKinds())
            assertFalse(task.afterDoneOffered())
            items.setSchedule(id, asked.schedule())
            val once = items.item(id)!!
            assertNull(once.recurrence)
            assertEquals(LocalTime(22, 0), once.at)
            assertNull(once.endDate)
            assertEquals(due, once.due)

            // An event's overnight span is its own end, on the next day.
            val event = items.createEvent("Gig", start, LocalTime(20, 0))
            val gig = items.item(event)!!.sentence()!!.copy(time = WhenTime.Span(LocalTime(22, 0), LocalTime(2, 0)))
            items.setSchedule(event, gig.schedule())
            assertEquals("Once on Tue 1 Dec from 22:00 to 02:00 the next day", items.item(event)!!.sentence()!!.text(start))
            assertEquals(LocalDate(2026, 12, 2), items.item(event)!!.endDate)

            // Undo of a first date takes it away again, in one change.
            val undated = items.createTask("Buy stamps")
            items.setSchedule(undated, When(false, start).schedule())
            items.setSchedule(undated, null)
            assertNull(items.item(undated)!!.start)
        } finally {
            db.close()
        }
    }

    @Test
    fun nothingIsOfferedAfterItsDoneButAHabitThatRollsReadsSo_SPEC_R87() {
        val start = LocalDate(2026, 12, 1)
        for (kind in ItemKind.entries) assertFalse(When(false, start, limits = kind.whenLimits).afterDoneOffered(), "$kind")
        val daily = Item("h", ItemKind.HABIT, "Water", null, start, LocalTime(9, 0), null, null, null, false, null, 0, null, Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY"))))
        assertFalse(daily.sentence()!!.afterDoneOffered())
        val rolling = daily.copy(recurrence = Recurrence.Rolling(3, RollUnit.DAY))
        assertEquals("Every 3 days after it's done at 09:00, forever", rolling.sentence()!!.text(start))
        assertEquals(rolling.schedule(), rolling.sentence()!!.schedule())
    }
}
