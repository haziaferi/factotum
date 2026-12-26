package com.hazia.factotum.data.item

import com.hazia.factotum.core.plan.EarlierOrder
import com.hazia.factotum.core.settings.Settings
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** SPEC:R231: the order of Today's zones: the agenda as a timeline, the earlier days in the order the person chose. */
class TodayOrderTest : TodayFixture() {

    @Test
    fun aZonesOpenUntimedTasksComeByImportanceThenTheirOrder() {
        go {
            items.createTask("plain", day)
            items.createTask("important", day, importance = 2)
            items.createTask("late, important", day, LocalTime(17, 0), importance = 3)
            items.createTask("morning", day, LocalTime(9, 0))
            items.createTask("old", LocalDate(2026, 12, 1))
            items.createTask("old, important", LocalDate(2026, 12, 7), importance = 5)
            items.createTask("older", LocalDate(2026, 11, 30))
        }
        val t = now()
        assertEquals(listOf("morning", "late, important", "important", "plain"), t.agenda.titles())
        assertEquals(listOf("older", "old", "old, important"), t.earlier.titles())
    }

    private fun earlier() = go {
        items.createTask("made last, alike", LocalDate(2026, 12, 7), LocalTime(9, 0))
        items.createTask("bank", LocalDate(2026, 12, 7), LocalTime(9, 0), importance = 1)
        items.createTask("tax", LocalDate(2026, 12, 7), importance = 5)
        items.createTask("call", LocalDate(2026, 12, 1), LocalTime(17, 0))
        items.createTask("letter", LocalDate(2026, 12, 1), importance = 1)
        items.createTask("alike", LocalDate(2026, 12, 7), LocalTime(9, 0))
    }

    @Test
    fun theEarlierDaysAreOrderedByDayThenTimeThenImportanceUnlessThePersonChose_SPEC_R231() {
        earlier()
        assertEquals(listOf("call", "letter", "bank", "made last, alike", "alike", "tax"), now().earlier.titles())
        go { settings.set(Settings.EARLIER_ORDER, EarlierOrder.IMPORTANCE_DAY_TIME) }
        assertEquals(listOf("tax", "letter", "bank", "call", "made last, alike", "alike"), now().earlier.titles())
        go { settings.set(Settings.EARLIER_ORDER, EarlierOrder.TIME_IMPORTANCE_DAY) }
        assertEquals(listOf("bank", "made last, alike", "alike", "call", "tax", "letter"), now().earlier.titles())
    }

    @Test
    fun theOrderChosenIsKeptWhenTheAppIsOpenedAgain_SPEC_R231() {
        earlier()
        go { settings.set(Settings.EARLIER_ORDER, EarlierOrder.IMPORTANCE_DAY_TIME) }
        close()
        open()
        assertEquals(EarlierOrder.IMPORTANCE_DAY_TIME, go { settings.get(Settings.EARLIER_ORDER) })
        assertEquals("tax", now().earlier.titles().first())
    }

    @Test
    fun theAgendaRunsFromTheDayStartAnEventStillRunningFirst_SPEC_R231() {
        go {
            settings.set(Settings.DAY_START, LocalTime(4, 0))
            items.createTask("lights out", tomorrow, LocalTime(1, 0), importance = 9)
            items.createTask("stand-up", day, LocalTime(9, 0))
            items.createEvent("night shift", yesterday, LocalTime(22, 0), day, LocalTime(6, 0))
            items.createEvent("fair", yesterday, LocalTime(23, 0), day, LocalTime(18, 0))
            items.createEvent("conference", yesterday, endDate = tomorrow)
            items.createTask("groceries", day, importance = 1)
        }
        assertEquals(listOf("night shift", "fair", "stand-up", "lights out", "groceries", "conference"), now().agenda.titles())
    }
}
