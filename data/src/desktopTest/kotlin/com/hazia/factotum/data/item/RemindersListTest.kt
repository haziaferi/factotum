package com.hazia.factotum.data.item

import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The Reminders list (SPEC:R257), read on Wednesday 2026-12-09. */
class RemindersListTest : TodayFixture() {

    private var edits = 0
    private val occurrences by lazy { OccurrenceRepository(db, writes, { "edit-${edits++}" }, settings) }
    private val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
    private val dec1 = LocalDate(2026, 12, 1)

    private fun list() = go { today.reminders(day) { reminders.firings(it) } }

    private fun RemindersList.row(title: String) = rows.single { it.row.title == title }

    @Test
    fun eachRemindedItemIsListedOnceBySoonestFiringFromTheDaysStart() {
        go {
            reminders.add(items.createTask("stretch", dec1, LocalTime(7, 0), recurrence = daily), 0)
            val bank = items.createTask("call the bank", day, LocalTime(8, 0))
            reminders.add(bank, 0)
            reminders.add(bank, -10)
            reminders.add(items.createTask("pay the fine", tomorrow, LocalTime(9, 0)), -60)
            items.createTask("post the letter", day, LocalTime(9, 0))
        }
        val l = list()
        // 07:00 is listed whatever the time now: the list reads from the day's start.
        assertEquals(listOf("stretch", "call the bank", "pay the fine"), l.rows.map { it.row.title })
        assertEquals(LocalDateTime(day, LocalTime(7, 0)), l.row("stretch").row.occurrence)
        assertEquals(LocalDateTime(day, LocalTime(7, 50)), l.row("call the bank").fires)
        assertNull(l.row("call the bank").row.occurrence)
        assertEquals(tomorrow, l.row("pay the fine").row.day)
        assertEquals(LocalDateTime(tomorrow, LocalTime(8, 0)), l.row("pay the fine").fires)
    }

    @Test
    fun aFiringAtTheMomentTheDayStartsIsTheDaysOwn() {
        go {
            reminders.add(items.createTask("vitamins", dec1, recurrence = daily), 0, anchor = LocalTime(0, 0))
            reminders.add(items.createTask("backup", dec1, LocalTime(0, 0), recurrence = daily), 0)
        }
        for (title in listOf("vitamins", "backup")) {
            assertEquals(LocalDateTime(day, LocalTime(0, 0)), list().row(title).fires, title)
            assertEquals(day, list().row(title).row.day, title)
        }
        go { today.tick(list().row("vitamins").row) }
        assertEquals(tomorrow, list().row("vitamins").row.day)
    }

    @Test
    fun aTickedOrSkippedOccurrenceGivesWayToItsNextOne() {
        val walk = go {
            reminders.add(items.createTask("vitamins", dec1, LocalTime(8, 0), recurrence = daily), 0)
            reminders.add(items.createTask("call the bank", day, LocalTime(10, 0)), 0)
            items.createTask("walk", dec1, LocalTime(18, 0), recurrence = daily).also { reminders.add(it, 0) }
        }
        go { today.tick(list().row("vitamins").row) }
        assertEquals(LocalDateTime(tomorrow, LocalTime(8, 0)), list().row("vitamins").row.occurrence)
        go { today.tick(list().row("call the bank").row) }
        assertEquals(listOf("vitamins", "walk"), list().rows.map { it.row.title }.sorted())
        assertEquals(listOf("call the bank", "vitamins"), list().doneToday.map { it.title }.sorted())

        val skip = go { occurrences.skip(walk, LocalDateTime(day, LocalTime(18, 0))) }
        assertEquals(LocalDateTime(tomorrow, LocalTime(18, 0)), list().row("walk").row.occurrence)
        assertEquals(listOf("call the bank", "vitamins"), list().doneToday.map { it.title }.sorted())
        go { occurrences.undo(skip) }
        assertEquals(LocalDateTime(day, LocalTime(18, 0)), list().row("walk").row.occurrence)
    }

    @Test
    fun aMovedOccurrenceIsKeyedByWhereItWasSoTickingItFromTheListTakesItAway() {
        val pills = go { items.createTask("pills", dec1, LocalTime(7, 0), recurrence = daily).also { reminders.add(it, 0) } }
        go { occurrences.move(pills, LocalDateTime(day, LocalTime(7, 0)), day, LocalTime(12, 0)) }
        val moved = list().row("pills")
        assertEquals(LocalDateTime(day, LocalTime(7, 0)), moved.row.occurrence)
        assertEquals(LocalTime(12, 0), moved.row.at)
        assertEquals(LocalDateTime(day, LocalTime(12, 0)), moved.fires)
        go { today.tick(moved.row) }
        assertEquals(LocalDateTime(tomorrow, LocalTime(7, 0)), list().row("pills").row.occurrence)
    }

    @Test
    fun aSnoozedReminderStandsForTheOccurrenceItSnoozed() {
        val reminder = go { reminders.add(items.createTask("meds", dec1, LocalTime(8, 0), recurrence = daily), 0) }
        go { reminders.snooze(reminder, LocalDateTime(day, LocalTime(8, 0)), LocalDateTime(day, LocalTime(8, 10))) }
        val meds = list().row("meds")
        assertEquals(LocalDateTime(day, LocalTime(8, 10)), meds.fires)
        assertEquals(LocalDateTime(day, LocalTime(8, 0)), meds.row.occurrence)
    }

    @Test
    fun aDeletedReminderAndADeletedItemAreLeftOut() {
        val (gone, item) = go {
            val a = items.createTask("water the plants", day, LocalTime(10, 0))
            val b = items.createTask("book the dentist", day, LocalTime(11, 0))
            reminders.add(b, 0)
            reminders.add(a, 0) to b
        }
        go { reminders.delete(gone, keepItem = true) }
        go { items.delete(item) }
        // A task done today with no reminder is Today's, not the list's.
        go { today.tick(now().agenda.open.single { it.title == "water the plants" }) }
        val l = list()
        assertEquals(emptyList(), l.rows)
        assertEquals(emptyList(), l.doneToday)
    }

    /** SPEC:R257: a standalone reminder is marked Done from the list and put back, though Today does not show the day's. */
    @Test
    fun aStandaloneReminderIsDoneAndPutBack_SPEC_R257() {
        go {
            reminders.createStandalone("take meds", day, LocalTime(8, 0))
            reminders.createStandalone("water plants", dec1, LocalTime(9, 0), recurrence = daily)
        }
        go { list().rows.forEach { today.tick(it.row) } }
        val l = list()
        assertEquals(listOf(LocalDateTime(tomorrow, LocalTime(9, 0))), l.rows.map { it.row.occurrence })
        assertEquals(listOf("take meds", "water plants"), l.doneToday.map { it.title }.sorted())

        go { l.doneToday.forEach { today.untick(it) } }
        assertEquals(listOf("take meds", "water plants"), list().rows.map { it.row.title }.sorted())
        assertEquals(LocalDateTime(day, LocalTime(9, 0)), list().row("water plants").row.occurrence)
        assertEquals(emptyList(), list().doneToday)
    }

    @Test
    fun aOneOffWhoseRemindersAllFiredBeforeTheDayStaysListedFirstUntilDone() {
        go {
            reminders.add(items.createTask("call the bank", day, LocalTime(8, 0)), 0)
            reminders.add(items.createTask("renew passport", tomorrow, LocalTime(9, 0)), -3 * 24 * 60)
            reminders.add(items.createTask("overdue bill", LocalDate(2026, 12, 7), LocalTime(9, 0)), 0)
        }
        val l = list()
        // An overdue one is Today's earlier zone, not the list's.
        assertEquals(listOf("renew passport", "call the bank"), l.rows.map { it.row.title })
        assertEquals(tomorrow, l.row("renew passport").row.day)
        go { today.tick(l.row("renew passport").row) }
        assertEquals(listOf("call the bank"), list().rows.map { it.row.title })
    }
}
