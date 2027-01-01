package com.hazia.factotum.core.chart

import com.hazia.factotum.core.time.GoalPeriod

/**
 * A trailing moving average over a daily series, oldest first (Chronicle's `movingAverageByDays`):
 * point i is the mean of the last [windowDays] days ending at it, the first days averaging over what
 * there is, so there is one point per day. A day with no value is left out, never counted as 0 (owner,
 * 2026-10-18, SPEC:R186), and a point with none in its window has none.
 */
fun movingAverageByDays(values: List<Double?>, windowDays: Int): List<Double?> {
    if (windowDays <= 0) return emptyList()
    return values.indices.map { i ->
        val logged = values.subList(maxOf(0, i - windowDays + 1), i + 1).filterNotNull()
        if (logged.isEmpty()) null else logged.average()
    }
}

/** A recurring goal as a daily line on a chart (Chronicle's `recurringLineFor`): a day's value, a week's over 7, a month's over 30. */
fun dailyGoalLine(period: GoalPeriod, value: Double): Double = when (period) {
    GoalPeriod.DAY -> value
    GoalPeriod.WEEK -> value / 7.0
    GoalPeriod.MONTH -> value / 30.0
}

/**
 * One tracker reading as a number to chart (Chronicle's): a number as it is, a rating as its
 * stars, a yes as 1 and a no as 0; a choice has none.
 */
fun readingValue(number: Double?, yes: Boolean?, rating: Long?): Double? = number ?: rating?.toDouble() ?: yes?.let { if (it) 1.0 else 0.0 }
