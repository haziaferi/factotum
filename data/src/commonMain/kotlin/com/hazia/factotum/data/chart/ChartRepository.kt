package com.hazia.factotum.data.chart

import com.hazia.factotum.core.chart.dailyGoalLine
import com.hazia.factotum.core.chart.readingValue
import com.hazia.factotum.core.habit.dayOf
import com.hazia.factotum.core.page.keyAfter
import com.hazia.factotum.core.page.keyBetween
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.core.time.GoalPeriod
import com.hazia.factotum.core.time.Span
import com.hazia.factotum.core.time.dayTotals
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.settings.PersonalSettings
import com.hazia.factotum.data.time.toAmount
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus

data class SavedChart(val id: String, val type: ChartType, val name: String?, val rangeDays: Int, val sources: List<Pair<SourceKind, String>>)

/**
 * One source's days on a chart, oldest first, null on a day with nothing logged, which is empty and
 * never 0 (owner, 2026-10-18, SPEC:R186). An activity's day is its whole minutes, each span counting
 * on the personal day it started (SPEC:R101; Chronicle cut a session at the day's edge), plus the
 * amounts added to that day (SPEC:R102); a tracker's day is the mean of its readings that day
 * (Chronicle's values; a number that adds up waits for the field that says so). A source deleted
 * since has a null [name] and draws nothing. [goalLine] is its live recurring goal as a daily value.
 */
data class ChartSeries(val kind: SourceKind, val sourceId: String, val name: String?, val days: List<Pair<LocalDate, Double?>>, val goalLine: Double?)

/**
 * Chronicle's saved charts (decision 14): a type, a name, the days back from today they show, and
 * sources that are rows of their own. A gallery has a manual order, a new chart first; a deletion
 * wins over an edit made apart, and is undone from the Trash. Days are personal days.
 */
internal class ChartRepository(
    db: FactotumDatabase,
    private val writes: LocalWrites,
    private val newId: () -> String,
    private val personal: PersonalSettings,
) {
    private val dao = db.chartDao()
    private val items = db.itemDao()
    private val trackers = db.trackerDao()
    private val times = db.timeDao()
    private val clock = writes.clock

    /** A new chart of [type] over the [rangeDays] days up to today, first in the gallery, with [sources] in order. */
    suspend fun create(type: ChartType, rangeDays: Int, sources: List<Pair<SourceKind, String>>, name: String? = null): String {
        val id = newId()
        require(rangeDays > 0) { "a chart shows at least one day" }
        require(sources.distinct().size == sources.size) { "a source is on a chart once" }
        var key = ""
        writes.write({
            sources.forEach { (kind, sourceId) -> source(kind, sourceId) }
            key = keyBetween(null, dao.allCharts().filter { it.deletedAt == null }.minOfOrNull { it.sortKey })
            mapOf(SAVED_CHART to listOf(id), CHART_SOURCE to sources.map { (k, s) -> chartSourceId(id, k, s) })
        }) { store, _ ->
            val s = clock.tick()
            writes.merger.created(store, newChartRow(id, s, type, name?.trim()?.ifEmpty { null }, rangeDays.toLong(), key))
            var last: String? = null
            for ((kind, source) in sources) {
                last = keyBetween(last, null)
                writes.merger.created(store, newSourceRow(id, kind, source, s, last))
            }
        }
        return id
    }

    suspend fun rename(id: String, name: String?) = writes.edit(SAVED_CHART, id, NAME, { live(id) }) { mapOf("name" to name?.trim()?.ifEmpty { null }) }

    suspend fun setRange(id: String, rangeDays: Int) {
        require(rangeDays > 0) { "a chart shows at least one day" }
        writes.edit(SAVED_CHART, id, RANGE, { live(id) }) { mapOf("range_days" to rangeDays.toLong()) }
    }

    /** Moves [id] after [after] in the gallery (first when null). */
    suspend fun move(id: String, after: String?) {
        var key = ""
        writes.edit(SAVED_CHART, id, ORDER, {
            live(id)
            key = keyAfter(dao.allCharts().filter { it.deletedAt == null && it.id != id }.map { it.id to it.sortKey }, after)
        }) { mapOf("sort_key" to key) }
    }

    suspend fun delete(id: String) = writes.edit(SAVED_CHART, id, GONE, { live(id) }) { s -> mapOf("deleted_at" to s.hlc) }

    suspend fun restore(id: String) = writes.edit(SAVED_CHART, id, GONE, {
        requireNotNull(dao.charts(listOf(id)).singleOrNull()?.takeIf { it.deletedAt != null }) { "chart $id is not in the Trash" }
    }) { mapOf("deleted_at" to null) }

    /** Adds a source last, or brings back one taken off. */
    suspend fun addSource(chartId: String, kind: SourceKind, sourceId: String) {
        val id = chartSourceId(chartId, kind, sourceId)
        var key = ""
        writes.write({
            live(chartId)
            source(kind, sourceId)
            key = keyBetween(dao.sourcesOf(chartId).filter { it.deletedAt == null }.maxOfOrNull { it.sortKey }, null)
            mapOf(CHART_SOURCE to listOf(id))
        }) { store, _ ->
            val s = clock.tick()
            val row = store.row(id)
            if (row == null) writes.merger.created(store, newSourceRow(chartId, kind, sourceId, s, key))
            else if (row.groups.getValue(GONE).values["deleted_at"] != null) store.put(row.edit(GONE, s, mapOf("deleted_at" to null)).edit(ORDER, s, mapOf("sort_key" to key)))
        }
    }

    suspend fun removeSource(chartId: String, kind: SourceKind, sourceId: String) =
        writes.edit(CHART_SOURCE, chartSourceId(chartId, kind, sourceId), GONE, { live(chartId) }) { s -> mapOf("deleted_at" to s.hlc) }

    /** The live charts, in gallery order. */
    suspend fun charts(): List<SavedChart> = dao.allCharts().filter { it.deletedAt == null }.sortedWith(compareBy({ it.sortKey }, { it.id })).map { it.toChart() }

    /** The charts in the Trash. */
    suspend fun trashed(): List<SavedChart> = dao.allCharts().filter { it.deletedAt != null }.sortedBy { it.id }.map { it.toChart() }

    /**
     * "Delete forever", from the Trash (owner, 2026-10-09): the purge travels, and its sources go by
     * the foreign key. What it charted is untouched.
     */
    suspend fun purge(id: String) = writes.write({
        requireNotNull(dao.charts(listOf(id)).singleOrNull()?.takeIf { it.deletedAt != null }) { "only a chart in the Trash is deleted forever" }
        mapOf(SAVED_CHART to listOf(id))
    }) { store, _ -> writes.merger.purge(store, id) }

    private suspend fun SavedChartEntity.toChart(): SavedChart {
        val sources = dao.sourcesOf(id).filter { it.deletedAt == null }.sortedWith(compareBy({ it.sortKey }, { it.id }))
        return SavedChart(id, ChartType.valueOf(chartType), name, rangeDays.toInt(), sources.map { SourceKind.valueOf(it.sourceKind) to it.sourceId })
    }

    /** Each source's days on chart [chartId] at [now]: the [SavedChart.rangeDays] personal days up to the one [now] is in. */
    suspend fun series(chartId: String, now: LocalDateTime): List<ChartSeries> {
        val c = live(chartId)
        val sources = dao.sourcesOf(chartId).filter { it.deletedAt == null }.sortedWith(compareBy({ it.sortKey }, { it.id }))
        val chart = SavedChart(c.id, ChartType.valueOf(c.chartType), c.name, c.rangeDays.toInt(), sources.map { SourceKind.valueOf(it.sourceKind) to it.sourceId })
        val dayStart = personal.dayStart()
        val today = dayOf(now, dayStart)
        val first = today.minus(DatePeriod(days = chart.rangeDays - 1))
        val days = (0 until chart.rangeDays).map { first.plus(DatePeriod(days = it)) }
        val from = LocalDateTime(first, dayStart).toString()
        val to = LocalDateTime(today.plus(DatePeriod(days = 1)), dayStart).toString()
        return chart.sources.map { (kind, sourceId) ->
            when (kind) {
                SourceKind.ACTIVITY -> {
                    val item = items.items(listOf(sourceId)).singleOrNull()?.takeIf { it.deletedAt == null }
                    val spans = if (item == null) emptyList() else times.counted(from, to, sourceId).map { Span(LocalDateTime.parse(it.startedAt), it.endedAt?.let(LocalDateTime::parse)) }
                    val amounts = if (item == null) emptyList() else times.countedAmounts(first.toString(), today.toString(), sourceId).map { it.toAmount() }
                    val seconds = dayTotals(spans, now, dayStart, amounts)
                    ChartSeries(kind, sourceId, item?.title, days.map { d -> d to seconds[d]?.takeIf { it > 0 }?.let { (it / 60).toDouble() } }, goalLine(kind, sourceId))
                }
                SourceKind.TRACKER -> {
                    val tracker = trackers.trackers(listOf(sourceId)).singleOrNull()?.takeIf { it.deletedAt == null }
                    val byDay = if (tracker == null) emptyMap() else trackers.liveReadingsBetween(listOf(sourceId), from, to)
                        .mapNotNull { r -> readingValue(r.numberValue, r.boolValue, r.ratingValue)?.let { dayOf(LocalDateTime.parse(r.at), dayStart) to it } }
                        .groupBy({ it.first }, { it.second })
                    ChartSeries(kind, sourceId, tracker?.name, days.map { d -> d to byDay[d]?.average() }, goalLine(kind, sourceId))
                }
            }
        }
    }

    /** The source's live recurring goal edited last, as a daily line (Chronicle took the first by its edit time). */
    private suspend fun goalLine(kind: SourceKind, sourceId: String): Double? =
        trackers.goalsOf(kind.name, sourceId).filter { it.kind == "RECURRING" }.maxWithOrNull(compareBy({ it.hlc }, { it.device }))
            ?.let { dailyGoalLine(GoalPeriod.valueOf(it.period), it.value) }

    private suspend fun source(kind: SourceKind, id: String) = when (kind) {
        SourceKind.ACTIVITY -> require(items.items(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null }?.kind == ItemKind.ACTIVITY.name) { "no activity $id" }
        SourceKind.TRACKER -> require(trackers.trackers(listOf(id)).singleOrNull()?.let { it.deletedAt == null } == true) { "no tracker $id" }
    }

    private suspend fun live(id: String) = requireNotNull(dao.charts(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no chart $id" }
}
