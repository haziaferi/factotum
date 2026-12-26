package com.hazia.factotum.data.label

import com.hazia.factotum.core.label.nameKey
import com.hazia.factotum.core.label.nextColour
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.checklist.CHECKLIST
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.page.MADE
import com.hazia.factotum.data.page.automatic
import com.hazia.factotum.data.page.PAGE_LABEL
import com.hazia.factotum.data.page.pageLabelId
import com.hazia.factotum.data.page.shownTitle
import com.hazia.factotum.data.sync.StagedStore
import com.hazia.factotum.data.sync.readChunked
import com.hazia.factotum.data.tracker.TRACKER

data class Label(val id: String, val name: String, val color: Long, val sortOrder: Double)

/** What can carry a label, in the order a label's page names them (SPEC:R254). */
enum class CarrierKind { ITEM, HABIT, ACTIVITY, TRACKER, CHECKLIST, PAGE }

/** One element carrying a label: its kind, id and name. */
data class Carrier(val kind: CarrierKind, val id: String, val title: String)

/** Unicode composes one character in more than one way ("é" or "e" and an accent); names are kept, and compared, in one form. */
internal expect fun nfc(text: String): String

/** The key two label names are compared by: one Unicode form, then [nameKey]. */
internal fun labelKey(name: String): String = nameKey(nfc(name))

/**
 * Labels (ADR 08): one vocabulary for every item, trackers and checklists (amended 2026-10-09),
 * each carrying at most one, and pages (ADR 12), which carry many. Names are unique ignoring case; a sync that finds two merges them
 * ([mergeDuplicates]).
 *
 * A merged label stays as a record of where it went (`merged_into`), and whatever names it reads
 * as the label it went into ([resolver]). Nothing that carried it is rewritten, so a merge never
 * overwrites a label a person chose meanwhile on another device.
 */
internal class LabelRepository(
    db: FactotumDatabase,
    private val writes: LocalWrites,
    private val newId: () -> String,
) {
    private val dao = db.labelDao()
    private val items = db.itemDao()
    private val trackers = db.trackerDao()
    private val pages = db.pageDao()
    private val checklists = db.checklistDao()
    private val databases = db.databaseDao()
    private val clock = writes.clock

    /** A new label, last in the order, in [color] or the next colour the live labels leave free ([nextColour], SPEC:R109). */
    suspend fun create(name: String, color: Long? = null): String {
        val id = newId()
        var clean = ""
        var order = 0.0
        var free = 0L
        writes.write({
            clean = checkedName(name, except = null)
            val live = dao.liveLabels()
            order = (live.maxOfOrNull { it.sortOrder } ?: 0.0) + 1
            free = nextColour(live.map { it.color })
            mapOf(LABEL to listOf(id))
        }) { store, _ ->
            val s = clock.tick()
            writes.merger.created(store, Row(LABEL, id, mapOf(
                NAME to Group(s, mapOf("name" to clean)),
                LOOK to Group(s, mapOf("color" to (color ?: free))),
                ORDER to Group(s, mapOf("sort_order" to order)),
                GONE to Group(s, mapOf("deleted_at" to null, "merged_into" to null)),
            )))
        }
        return id
    }

    suspend fun rename(id: String, name: String) {
        var clean = ""
        change(id, NAME, check = { clean = checkedName(name, except = id) }) { mapOf("name" to clean) }
    }

    suspend fun recolor(id: String, color: Long) = change(id, LOOK) { mapOf("color" to color) }

    suspend fun setSortOrder(id: String, order: Double) = change(id, ORDER) { mapOf("sort_order" to order) }

    /**
     * Moves [id] to just before [before] in the order, or last when null (SPEC:R254): only its own order changes, unless
     * its neighbours share one (two devices each made a label last), when the labels are numbered again in order.
     */
    suspend fun move(id: String, before: String?) {
        val all = labels()
        val rest = all.filter { it.id != id }
        val at = before?.let { b -> rest.indexOfFirst { it.id == b } }?.takeIf { it >= 0 } ?: rest.size
        val prev = rest.getOrNull(at - 1)?.sortOrder
        val next = rest.getOrNull(at)?.sortOrder
        if (prev != null && next != null && prev >= next) {
            val moved = all.first { it.id == id }
            (rest.take(at) + moved + rest.drop(at)).forEachIndexed { i, l -> if (l.sortOrder != i + 1.0) setSortOrder(l.id, i + 1.0) }
            return
        }
        setSortOrder(id, when {
            prev == null && next == null -> 1.0
            prev == null -> next!! - 1
            next == null -> prev + 1
            else -> (prev + next) / 2
        })
    }

    /**
     * Moves [id] to the Trash; what carried it, or a label merged into it, carries no label, in the
     * same write (Chronicle). That is the deletion's doing, stamped as the app's just above it, so a
     * [restore] knows what to give the label back to, on any device. A page's label rows are left as
     * they are and read as none: taking them off would be an edit to every trashed page carrying it,
     * which would bring each one back (ADR 12's revive).
     */
    suspend fun delete(id: String) = writes.write({
        live(id)
        val same = dao.allLabels().let { all -> val r = resolver(all); all.map { it.id }.filter { r(it) == id } }
        mapOf(LABEL to listOf(id), ITEM to dao.itemsLabelled(same), TRACKER to dao.trackersLabelled(same), CHECKLIST to dao.checklistsLabelled(same))
    }) { store, targets ->
        val s = clock.tick()
        store.put(requireNotNull(store.row(id)).edit(GONE, s, mapOf("deleted_at" to s.hlc)))
        for (member in targets.getValue(ITEM) + targets.getValue(TRACKER) + targets.getValue(CHECKLIST)) {
            store.put(requireNotNull(store.row(member)).edit(LABELLED, automatic(s), mapOf("label_id" to null)))
        }
    }

    /**
     * Restores [id] from the Trash (owner, 2026-10-09): what its deletion took it off carries it again,
     * unless labelled otherwise since. A label whose name a live one has taken meanwhile is refused:
     * names are unique (ADR 08). A new stamp, so the restore syncs as any edit does.
     */
    suspend fun restore(id: String) = writes.write({
        val label = requireNotNull(dao.labels(listOf(id)).singleOrNull()?.takeIf { it.deletedAt != null && it.mergedInto == null }) { "label $id is not in the Trash" }
        checkedName(label.name, except = id)
        val took = automatic(Stamp(label.goneHlc, label.goneDevice))
        mapOf(
            LABEL to listOf(id),
            ITEM to dao.itemsUnlabelledBy(took.hlc, took.device),
            TRACKER to dao.trackersUnlabelledBy(took.hlc, took.device),
            CHECKLIST to dao.checklistsUnlabelledBy(took.hlc, took.device),
        )
    }) { store, targets ->
        val s = clock.tick()
        store.put(requireNotNull(store.row(id)).edit(GONE, s, mapOf("deleted_at" to null)))
        for (member in targets.getValue(ITEM) + targets.getValue(TRACKER) + targets.getValue(CHECKLIST)) {
            store.put(requireNotNull(store.row(member)).edit(LABELLED, automatic(s), mapOf("label_id" to id)))
        }
    }

    /** The labels in the Trash; one merged into another is not there, as it was never deleted by a person. */
    suspend fun trashed(): List<Label> = dao.allLabels().filter { it.deletedAt != null && it.mergedInto == null }.map { it.toLabel() }

    /**
     * "Delete forever", from the Trash (owner, 2026-10-09): the purge travels. Nothing names it by a
     * foreign key, and whatever still does reads it as none everywhere ([resolver]).
     */
    suspend fun purge(id: String) = writes.write({
        requireNotNull(dao.labels(listOf(id)).singleOrNull()?.takeIf { it.deletedAt != null && it.mergedInto == null }) { "only a label in the Trash is deleted forever" }
        mapOf(LABEL to listOf(id))
    }) { store, _ -> writes.merger.purge(store, id) }

    /** Every live label, in order: each is offered on every element (owner, 2026-10-10). */
    suspend fun labels(): List<Label> = dao.liveLabels().map { it.toLabel() }

    /**
     * How many live elements carry [labelId], or a label merged into it: items, trackers, checklists,
     * pages (a template is none) and databases by their doorway, each once. A label adds up to
     * nothing else (owner, 2026-10-10); a deleted label is carried by none.
     */
    suspend fun carrying(labelId: String): Int = carriers(labelId).size

    /**
     * What [carrying] counts, each once, with its name and kind (SPEC:R254): the items (a habit and an activity by their
     * own kind), trackers, checklists, then pages, each kind by name, and one with none by what stands for it ([shownTitle]).
     */
    suspend fun carriers(labelId: String): List<Carrier> {
        val all = dao.allLabels()
        val r = resolver(all)
        val same = all.map { it.id }.filter { r(it) == labelId }
        if (same.isEmpty()) return emptyList()
        val onPages = readChunked(same) { pages.pagesLabelled(it) }.map { it.pageId } +
            databases.allDatabases().filter { it.labelId in same }.map { it.pageId }
        val livePages = readChunked(onPages.distinct()) { pages.pages(it) }.filter { it.deletedAt == null && it.isTemplate != true }
        val itemRows = readChunked(readChunked(same) { dao.itemsLabelled(it) }.distinct()) { items.items(it) }
        val trackerRows = readChunked(readChunked(same) { dao.trackersLabelled(it) }.distinct()) { trackers.trackers(it) }
        val checklistRows = readChunked(readChunked(same) { dao.checklistsLabelled(it) }.distinct()) { checklists.checklists(it) }
        fun kindOf(kind: String) = when (kind) {
            ItemKind.HABIT.name -> CarrierKind.HABIT
            ItemKind.ACTIVITY.name -> CarrierKind.ACTIVITY
            else -> CarrierKind.ITEM
        }
        return (
            itemRows.map { Carrier(kindOf(it.kind), it.id, shownTitle(it.id, it.title)) } +
                trackerRows.map { Carrier(CarrierKind.TRACKER, it.id, shownTitle(it.id, it.name)) } +
                checklistRows.map { Carrier(CarrierKind.CHECKLIST, it.id, shownTitle(it.id, it.name)) } +
                livePages.map { Carrier(CarrierKind.PAGE, it.id, shownTitle(it.id, it.title)) }
            ).distinctBy { it.id }.sortedWith(compareBy({ it.kind.ordinal }, { it.title.lowercase() }, { it.id }))
    }

    /** The label the item [itemId] carries now: a merged one reads as the label it went into, a deleted or purged one as none. */
    suspend fun labelOf(itemId: String): String? = items.items(listOf(itemId)).singleOrNull()?.labelId.let(resolver(dao.allLabels()))

    /** The label the tracker [trackerId] carries now, read as [labelOf] reads one. */
    suspend fun trackerLabelOf(trackerId: String): String? = trackers.trackers(listOf(trackerId)).singleOrNull()?.labelId.let(resolver(dao.allLabels()))

    /** Puts the live label [labelId] on the item [itemId], or takes its label off with null; every kind carries one (ADR 08, amended 2026-10-09). */
    suspend fun label(itemId: String, labelId: String?) = writes.write({
        requireNotNull(items.items(listOf(itemId)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no item $itemId" }
        labelId?.let { live(it) }
        mapOf(ITEM to listOf(itemId))
    }) { store, _ -> setLabel(store, itemId, labelId) }

    /** Puts [labelId] on the checklist [checklistId] (ADR 08, amended 2026-10-09), or takes it off with null. */
    suspend fun labelChecklist(checklistId: String, labelId: String?) = writes.write({
        requireNotNull(checklists.checklists(listOf(checklistId)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no checklist $checklistId" }
        labelId?.let { live(it) }
        mapOf(CHECKLIST to listOf(checklistId))
    }) { store, _ -> setLabel(store, checklistId, labelId) }

    /** The label the checklist [checklistId] carries now, read as [labelOf] reads one. */
    suspend fun checklistLabelOf(checklistId: String): String? = checklists.checklists(listOf(checklistId)).singleOrNull()?.labelId.let(resolver(dao.allLabels()))

    /** Puts [labelId] on the tracker [trackerId] (Chronicle's category), or takes it off with null. */
    suspend fun labelTracker(trackerId: String, labelId: String?) = writes.write({
        requireNotNull(trackers.trackers(listOf(trackerId)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no tracker $trackerId" }
        labelId?.let { live(it) }
        mapOf(TRACKER to listOf(trackerId))
    }) { store, _ -> setLabel(store, trackerId, labelId) }

    /**
     * Puts [labelId] on the page [pageId] (ADR 08: a page carries many). One row per page and
     * label, whoever puts it there; putting it back undoes the taking off.
     */
    suspend fun labelPage(pageId: String, labelId: String) = writes.write({
        requireNotNull(pages.pages(listOf(pageId)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no page $pageId" }
        live(labelId)
        mapOf(PAGE_LABEL to listOf(pageLabelId(pageId, labelId)))
    }) { store, targets ->
        val id = targets.getValue(PAGE_LABEL).single()
        val s = clock.tick()
        val row = store.row(id)
        if (row == null) {
            writes.merger.created(store, Row(PAGE_LABEL, id, mapOf(
                MADE to Group(s, mapOf("page_id" to pageId, "label_id" to labelId)),
                GONE to Group(s, mapOf("deleted_at" to null)),
            )))
        } else if (row.groups.getValue(GONE).values["deleted_at"] != null) {
            store.put(row.edit(GONE, s, mapOf("deleted_at" to null)))
        }
    }

    /** Takes [labelId] off the page [pageId], and every label merged into it, as the page shows them as one. */
    suspend fun unlabelPage(pageId: String, labelId: String) = writes.write({
        val r = resolver(dao.allLabels())
        mapOf(PAGE_LABEL to pages.labelsOfPages(listOf(pageId)).filter { it.deletedAt == null && r(it.labelId) == labelId }.map { it.id })
    }) { store, targets ->
        val s = clock.tick()
        for (id in targets.getValue(PAGE_LABEL)) store.put(requireNotNull(store.row(id)).edit(GONE, s, mapOf("deleted_at" to s.hlc)))
    }

    /** The labels on the page [pageId], each once, read as [labelOf] reads one, in the labels' order. */
    suspend fun labelsOfPage(pageId: String): List<Label> {
        val all = dao.allLabels()
        val r = resolver(all)
        val on = pages.labelsOfPages(listOf(pageId)).filter { it.deletedAt == null }.mapNotNull { r(it.labelId) }.toSet()
        return all.filter { it.id in on }.sortedWith(compareBy({ it.sortOrder }, { it.id })).map { it.toLabel() }
    }

    /** The live pages carrying [labelId], or a label merged into it. */
    suspend fun pagesLabelled(labelId: String): List<String> {
        val all = dao.allLabels()
        val r = resolver(all)
        val on = readChunked(all.map { it.id }.filter { r(it) == labelId }) { pages.pagesLabelled(it) }.map { it.pageId }.distinct()
        return readChunked(on) { pages.pages(it) }.filter { it.deletedAt == null }.map { it.id }.sorted()
    }

    /**
     * After every import: live labels a sync left with one name (ignoring case and Unicode form)
     * merge into the one made first, whose id is the lowest, as ULIDs begin with the time; it keeps
     * its colour (owner, 2026-10-02). Every device reaches the same result.
     */
    suspend fun mergeDuplicates() {
        var into: Map<String, String> = emptyMap()
        writes.write({
            into = dao.liveLabels().groupBy { labelKey(it.name) }.values.filter { it.size > 1 }
                .flatMap { same -> val first = same.minOf { it.id }; same.filter { it.id != first }.map { it.id to first } }.toMap()
            mapOf(LABEL to into.keys.toList())
        }) { store, _ ->
            if (into.isEmpty()) return@write
            val s = clock.tick()
            for ((id, survivor) in into) store.put(requireNotNull(store.row(id)).edit(GONE, s, mapOf("deleted_at" to s.hlc, "merged_into" to survivor)))
        }
    }

    /** A checklist made before labels has no label group yet: [Row.set] adds it. */
    private fun setLabel(store: StagedStore, id: String, labelId: String?) =
        store.put(requireNotNull(store.row(id)).set(LABELLED, clock.tick(), mapOf("label_id" to labelId)))

    /** Changes one part of the live label [id], after [check], inside the write. */
    private suspend fun change(id: String, group: String, check: suspend () -> Unit = {}, values: () -> Map<String, Any?>) = writes.write({
        live(id)
        check()
        mapOf(LABEL to listOf(id))
    }) { store, _ -> store.put(requireNotNull(store.row(id)).edit(group, clock.tick(), values())) }

    private suspend fun live(id: String) = requireNotNull(dao.labels(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no label $id" }

    private suspend fun checkedName(name: String, except: String?): String {
        val clean = nfc(name.trim())
        require(clean.isNotEmpty()) { "a label needs a name" }
        require(!taken(clean, except)) { "there is already a label \"$clean\"" }
        return clean
    }

    private suspend fun taken(clean: String, except: String?) = dao.liveLabels().any { it.id != except && labelKey(it.name) == labelKey(clean) }

    /** Whether [name] can name a label, as [rename] and [restore] check it: not blank, and no live label but [except] has it. */
    suspend fun nameFree(name: String, except: String?): Boolean = nfc(name.trim()).let { it.isNotEmpty() && !taken(it, except) }
}

/**
 * Reads a label id as the live label it stands for now: itself while live, the label it was
 * merged into (followed to the end), or none once deleted or deleted forever.
 */
internal fun resolver(labels: List<LabelEntity>): (String?) -> String? {
    val byId = labels.associateBy { it.id }
    return { start ->
        generateSequence(start?.let(byId::get)) { it.mergedInto?.let(byId::get) }.take(labels.size + 1)
            .firstOrNull { it.deletedAt == null }?.id
    }
}

private fun LabelEntity.toLabel() = Label(id, name, color, sortOrder)
