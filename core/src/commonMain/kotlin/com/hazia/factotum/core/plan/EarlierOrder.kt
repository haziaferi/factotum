package com.hazia.factotum.core.plan

import com.hazia.factotum.core.habit.sinceDayStart
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** What a task still open from an earlier day is ordered by (SPEC:R231). */
enum class EarlierFactor { DAY, TIME, IMPORTANCE }

/**
 * The order of "Still open from earlier days" (SPEC:R231, owner 2026-12-25): the day, the time and the importance,
 * compared in the order the person chose. The first of these is the default.
 */
enum class EarlierOrder(val factors: List<EarlierFactor>) {
    DAY_TIME_IMPORTANCE(listOf(EarlierFactor.DAY, EarlierFactor.TIME, EarlierFactor.IMPORTANCE)),
    DAY_IMPORTANCE_TIME(listOf(EarlierFactor.DAY, EarlierFactor.IMPORTANCE, EarlierFactor.TIME)),
    TIME_DAY_IMPORTANCE(listOf(EarlierFactor.TIME, EarlierFactor.DAY, EarlierFactor.IMPORTANCE)),
    TIME_IMPORTANCE_DAY(listOf(EarlierFactor.TIME, EarlierFactor.IMPORTANCE, EarlierFactor.DAY)),
    IMPORTANCE_DAY_TIME(listOf(EarlierFactor.IMPORTANCE, EarlierFactor.DAY, EarlierFactor.TIME)),
    IMPORTANCE_TIME_DAY(listOf(EarlierFactor.IMPORTANCE, EarlierFactor.TIME, EarlierFactor.DAY));

    /**
     * Compares by each factor in turn: an earlier [day] first; a time before none, then an earlier [time] of the
     * personal day that starts at [dayStart] (SPEC:R94); a higher [importance] first. Equal in all three compares as 0,
     * so the caller says what then: Today's is the order they were made in.
     */
    fun <T> comparing(dayStart: LocalTime, day: (T) -> LocalDate, time: (T) -> LocalTime?, importance: (T) -> Long): Comparator<T> =
        factors.map { factor ->
            when (factor) {
                EarlierFactor.DAY -> compareBy(day)
                EarlierFactor.TIME -> compareBy { row: T -> time(row)?.sinceDayStart(dayStart) ?: Int.MAX_VALUE }
                EarlierFactor.IMPORTANCE -> compareByDescending(importance)
            }
        }.reduce { a, b -> a.then(b) }

    companion object {
        val DEFAULT = DAY_TIME_IMPORTANCE

        /** The order that compares by [factors] in turn, as a screen that lets each be moved asks for it; each is named once. */
        fun of(factors: List<EarlierFactor>): EarlierOrder =
            requireNotNull(entries.firstOrNull { it.factors == factors }) { "each of ${EarlierFactor.entries} once: $factors" }
    }
}
