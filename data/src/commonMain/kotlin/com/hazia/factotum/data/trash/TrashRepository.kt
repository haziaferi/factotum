package com.hazia.factotum.data.trash

import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.chart.ChartRepository
import com.hazia.factotum.data.checklist.ChecklistRepository
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.ItemRepository
import com.hazia.factotum.data.label.LabelRepository
import com.hazia.factotum.data.page.PageRepository
import com.hazia.factotum.data.page.shownTitle
import com.hazia.factotum.data.sync.readChunked
import com.hazia.factotum.data.time.ActivityRepository
import com.hazia.factotum.data.tracker.TrackerRepository

/** The Trash's groups, in the order it lists them (SPEC:R253): what M1 deletes first, then the rest. */
enum class TrashKind { ITEM, HABIT, LABEL, TRACKER, ACTIVITY, CHECKLIST, PAGE, CHART }

/** One entry of the Trash: what it is, its name or what stands for one ([shownTitle]), and when it was deleted ([deletedAt], the deletion's clock, in milliseconds). */
data class Trashed(val kind: TrashKind, val id: String, val title: String, val deletedAt: Long)

/**
 * The one Trash every deleted element waits in (SPEC:R29, R253): each kind's own Trash, listed together, with Restore,
 * Delete forever and Empty Trash going to that kind's own rules. A database's properties, options and views, a
 * canvas's cards, and a tracker's choices or a checklist's lines wait in their container's Trash, not here.
 */
internal class TrashRepository(
    db: FactotumDatabase,
    private val items: ItemRepository,
    private val labels: LabelRepository,
    private val trackers: TrackerRepository,
    private val activities: ActivityRepository,
    private val checklists: ChecklistRepository,
    private val pages: PageRepository,
    private val charts: ChartRepository,
) {
    private val itemDao = db.itemDao()
    private val labelDao = db.labelDao()
    private val trackerDao = db.trackerDao()
    private val checklistDao = db.checklistDao()
    private val pageDao = db.pageDao()
    private val chartDao = db.chartDao()

    /** Everything in the Trash: by [TrashKind], the latest deleted first in each. */
    suspend fun list(): List<Trashed> {
        val gone = items.trashed()
        val itemTimes = deletedAt(gone.map { it.id }) { ids -> readChunked(ids) { itemDao.items(it) }.map { it.id to it.deletedAt } }
        val activityList = activities.trashed()
        val activityTimes = deletedAt(activityList.map { it.id }) { ids -> readChunked(ids) { itemDao.items(it) }.map { it.id to it.deletedAt } }
        val labelList = labels.trashed()
        val labelTimes = deletedAt(labelList.map { it.id }) { ids -> readChunked(ids) { labelDao.labels(it) }.map { it.id to it.deletedAt } }
        val trackerList = trackers.trashed()
        val trackerTimes = deletedAt(trackerList.map { it.id }) { ids -> readChunked(ids) { trackerDao.trackers(it) }.map { it.id to it.deletedAt } }
        val checklistList = checklists.trashed()
        val checklistTimes = deletedAt(checklistList.map { it.id }) { ids -> readChunked(ids) { checklistDao.checklists(it) }.map { it.id to it.deletedAt } }
        val pageList = pages.trashed()
        val pageTimes = deletedAt(pageList.map { it.id }) { ids -> readChunked(ids) { pageDao.pages(it) }.map { it.id to it.deletedAt } }
        val chartList = charts.trashed()
        val chartTimes = deletedAt(chartList.map { it.id }) { ids -> readChunked(ids) { chartDao.charts(it) }.map { it.id to it.deletedAt } }
        val all = gone.map { Trashed(if (it.kind == ItemKind.HABIT) TrashKind.HABIT else TrashKind.ITEM, it.id, shownTitle(it.id, it.title), itemTimes.getValue(it.id)) } +
            // A label always has a name, and [restore] looks for another by it.
            labelList.map { Trashed(TrashKind.LABEL, it.id, it.name, labelTimes.getValue(it.id)) } +
            trackerList.map { Trashed(TrashKind.TRACKER, it.id, shownTitle(it.id, it.name), trackerTimes.getValue(it.id)) } +
            activityList.map { Trashed(TrashKind.ACTIVITY, it.id, shownTitle(it.id, it.name), activityTimes.getValue(it.id)) } +
            checklistList.map { Trashed(TrashKind.CHECKLIST, it.id, shownTitle(it.id, it.name), checklistTimes.getValue(it.id)) } +
            pageList.map { Trashed(TrashKind.PAGE, it.id, shownTitle(it.id, it.title), pageTimes.getValue(it.id)) } +
            chartList.map { Trashed(TrashKind.CHART, it.id, shownTitle(it.id, it.name.orEmpty()), chartTimes.getValue(it.id)) }
        return all.sortedWith(compareBy<Trashed> { it.kind.ordinal }.thenByDescending { it.deletedAt }.thenBy { it.id })
    }

    private suspend fun deletedAt(ids: List<String>, read: suspend (List<String>) -> List<Pair<String, Long?>>): Map<String, Long> =
        if (ids.isEmpty()) emptyMap() else read(ids).associate { (id, at) -> id to requireNotNull(at) { "$id is not deleted" } }

    /**
     * Brings [t] back, by its kind's own rule. A habit whose tracker went to the Trash after it comes back with its
     * tracker, which brings back what its own deletion took. False, and nothing restored, for a label whose name a
     * live label has taken since (names are unique, R112).
     */
    suspend fun restore(t: Trashed): Boolean {
        if (t.kind == TrashKind.LABEL && !labels.nameFree(t.title, except = t.id)) return false
        when (t.kind) {
            TrashKind.ITEM -> items.restore(t.id)
            TrashKind.HABIT -> {
                val tracker = itemDao.items(listOf(t.id)).single().trackerId?.let { trackerDao.trackers(listOf(it)).singleOrNull() }
                if (tracker?.deletedAt != null) trackers.restore(tracker.id)
                if (itemDao.items(listOf(t.id)).single().deletedAt != null) items.restore(t.id)
            }
            TrashKind.LABEL -> labels.restore(t.id)
            TrashKind.TRACKER -> trackers.restore(t.id)
            TrashKind.ACTIVITY -> activities.restore(t.id)
            TrashKind.CHECKLIST -> checklists.restore(t.id)
            TrashKind.PAGE -> pages.restore(t.id)
            TrashKind.CHART -> charts.restore(t.id)
        }
        return true
    }

    /**
     * Deletes [t] forever, by its kind's own rule, if it is still in the Trash by the deletion that was shown: one
     * purge can take another entry with it (a tracker its habits, a page the pages under it), which is then already
     * gone, and one restored and deleted again since is a deletion no one has seen. True when it purged.
     */
    suspend fun purge(t: Trashed): Boolean {
        if (!stillTrashed(t)) return false
        when (t.kind) {
            TrashKind.ITEM, TrashKind.HABIT -> items.purge(t.id)
            TrashKind.LABEL -> labels.purge(t.id)
            TrashKind.TRACKER -> trackers.purge(t.id)
            TrashKind.ACTIVITY -> activities.purge(t.id)
            TrashKind.CHECKLIST -> checklists.purge(t.id)
            TrashKind.PAGE -> pages.purge(t.id)
            TrashKind.CHART -> charts.purge(t.id)
        }
        return true
    }

    /**
     * Empty Trash: deletes forever every entry of [shown], the Trash as the person saw it when they held the button.
     * What reached the Trash since (another device's deletion, read by a sync meanwhile) stays, as no one has seen it.
     */
    suspend fun empty(shown: List<Trashed>): Int = shown.count { purge(it) }

    private suspend fun stillTrashed(t: Trashed): Boolean = when (t.kind) {
        TrashKind.ITEM, TrashKind.HABIT, TrashKind.ACTIVITY -> itemDao.items(listOf(t.id)).singleOrNull()?.deletedAt
        TrashKind.LABEL -> labelDao.labels(listOf(t.id)).singleOrNull()?.takeIf { it.mergedInto == null }?.deletedAt
        TrashKind.TRACKER -> trackerDao.trackers(listOf(t.id)).singleOrNull()?.deletedAt
        TrashKind.CHECKLIST -> checklistDao.checklists(listOf(t.id)).singleOrNull()?.deletedAt
        TrashKind.PAGE -> pageDao.pages(listOf(t.id)).singleOrNull()?.deletedAt
        TrashKind.CHART -> chartDao.charts(listOf(t.id)).singleOrNull()?.deletedAt
    } == t.deletedAt
}
