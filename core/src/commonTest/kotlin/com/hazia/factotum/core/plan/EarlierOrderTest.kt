package com.hazia.factotum.core.plan

import com.hazia.factotum.core.settings.Settings
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** SPEC:R231: the six orders of "Still open from earlier days", and the setting that keeps the one chosen. */
class EarlierOrderTest {

    private data class Open(val day: Int, val time: LocalTime?, val importance: Long)

    private fun EarlierOrder.of(rows: List<Open>, dayStart: LocalTime = LocalTime(0, 0)) =
        rows.sortedWith(comparing(dayStart, { LocalDate(2026, 12, it.day) }, { it.time }, { it.importance }))

    /** An earlier day against an earlier time, against a higher importance: whichever comes first in the order decides. */
    @Test
    fun eachOrderComparesByItsFactorsInTurn_SPEC_R231() {
        val first = LocalTime(9, 0)
        val later = LocalTime(17, 0)
        val dayFirst = Open(1, later, 0)
        val timeFirst = Open(2, first, 0)
        val importantFirst = Open(2, later, 5)
        val rows = listOf(importantFirst, timeFirst, dayFirst)
        val best = mapOf(EarlierFactor.DAY to dayFirst, EarlierFactor.TIME to timeFirst, EarlierFactor.IMPORTANCE to importantFirst)
        for (order in EarlierOrder.entries) {
            assertEquals(order.factors.map(best::getValue), order.of(rows), "$order")
            assertEquals(order.factors.map(best::getValue), order.of(rows.reversed()), "$order, given the other way round")
        }
    }

    /** Two rows alike in an order's first factor are told apart by its second, and alike in both by its third. */
    @Test
    fun aTieIsBrokenByTheNextFactor_SPEC_R231() {
        val base = Open(2, LocalTime(12, 0), 2)
        val better = mapOf(
            EarlierFactor.DAY to { r: Open -> r.copy(day = 1) }, EarlierFactor.TIME to { r: Open -> r.copy(time = LocalTime(8, 0)) },
            EarlierFactor.IMPORTANCE to { r: Open -> r.copy(importance = 3) },
        )
        for (order in EarlierOrder.entries) {
            val (_, second, third) = order.factors
            val wins = better.getValue(second)(base)
            val loses = better.getValue(third)(base)
            assertEquals(listOf(wins, loses, base), order.of(listOf(base, loses, wins)), "$order")
        }
    }

    @Test
    fun theDefaultIsTheDayThenTheTimeThenTheImportance_SPEC_R231() {
        assertEquals(EarlierOrder.DAY_TIME_IMPORTANCE, Settings.EARLIER_ORDER.default)
        assertEquals(listOf(EarlierFactor.DAY, EarlierFactor.TIME, EarlierFactor.IMPORTANCE), EarlierOrder.DEFAULT.factors)
    }

    @Test
    fun aTimeComesBeforeNoneAndCountsFromTheDayStart_SPEC_R231() {
        val untimed = Open(1, null, 9)
        val night = Open(1, LocalTime(1, 0), 0)
        val morning = Open(1, LocalTime(9, 0), 0)
        assertEquals(listOf(night, morning, untimed), EarlierOrder.DEFAULT.of(listOf(untimed, morning, night)))
        assertEquals(listOf(morning, night, untimed), EarlierOrder.DEFAULT.of(listOf(untimed, night, morning), dayStart = LocalTime(4, 0)), "01:00 is the end of a day that starts at 04:00")
    }

    @Test
    fun anOrderIsAskedForByItsFactorsAndKeptByItsName_SPEC_R231() {
        assertEquals(6, EarlierOrder.entries.map { it.factors }.distinct().size)
        for (order in EarlierOrder.entries) {
            assertEquals(order, EarlierOrder.of(order.factors))
            assertEquals(order, Settings.EARLIER_ORDER.decode(Settings.EARLIER_ORDER.encode(order)))
        }
        assertFailsWith<IllegalArgumentException> { EarlierOrder.of(listOf(EarlierFactor.DAY, EarlierFactor.DAY, EarlierFactor.TIME)) }
        assertEquals(null, Settings.EARLIER_ORDER.decode("DAY"))
    }
}
