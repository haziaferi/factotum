package com.hazia.factotum.data.item

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** SPEC:R231: importance orders the open untimed tasks within each of Today's zones. */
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
        assertEquals(listOf("old, important", "older", "old"), t.earlier.titles())
    }
}
