package com.hazia.factotum.data.search

import androidx.room.Dao
import androidx.room.Query
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.item.ItemEntity
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.MIDNIGHT
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.sync.readChunked
import com.hazia.factotum.data.item.dtstartOf
import com.hazia.factotum.data.item.taskTree
import com.hazia.factotum.data.page.PageEntity
import com.hazia.factotum.data.page.journalDate
import com.hazia.factotum.data.page.shownTitle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * One hit. [kind] is ITEM, NOTES (an item's notes), TRACKER, READING (a Log's note), SPAN (a
 * session's comment), PAGE (a page's title, with a journal day's date), BLOCK (a block's text), CARD
 * (a canvas card's or a frame's text), CELL (a database's text cell), CHECKLIST (a checklist's name)
 * or CHECKLIST_ITEM (an item's text); [id] is the row it was found in, for notes the item's; [text] is
 * what matched, with [snippet] marking the matched words between characters 2 and 3; [owner] names
 * what notes, a Log, a session, a block, a card, a cell (its row's title) or an item belongs to; [at]
 * is the hit's own time: an item's date, for its notes too, when a Log or a session was, the journal
 * day of what is on a page or, on any other page, when it was made, as a checklist item's; [done]
 * marks a finished thing, and its notes: a task or reminder done or skipped, an event that has ended
 * (owner, 2026-10-03).
 */
data class SearchHit(
    val kind: String,
    val id: String,
    val text: String,
    val snippet: String,
    val owner: String?,
    val at: LocalDateTime?,
    val done: Boolean,
)

internal class IndexHit(val kind: String, val rowKey: String, val text: String, val snippet: String)

@Dao
internal interface SearchDao {
    @Query(
        "SELECT k.kind AS kind, k.row_key AS rowKey, f.text AS text, snippet(search_fts, char(2), char(3), '…', -1, 12) AS snippet " +
            "FROM search_fts f JOIN search_key k ON k.doc = f.docid WHERE search_fts MATCH :match",
    )
    suspend fun matching(match: String): List<IndexHit>
}

/**
 * Search (ADR 10) over tasks, events, reminders, habits and activities by name and notes, trackers,
 * pages and checklists by name, Logs' notes, sessions' comments, checklists' items, and pages' blocks,
 * cards and text cells: every term a word's beginning, all terms required, case and accents folded.
 * From two letters on; names first, then text found inside, newest first (owner, 2026-10-03). Nothing
 * deleted, or under something deleted, is found; a page is while it is live itself, as in the tree,
 * where one left under a page in the Trash stands at the top (owner, 2026-12-26, SPEC:R127).
 */
internal class SearchRepository(db: FactotumDatabase) {
    private val dao = db.searchDao()
    private val items = db.itemDao()
    private val trackers = db.trackerDao()
    private val times = db.timeDao()
    private val pages = db.pageDao()
    private val canvases = db.canvasDao()
    private val databases = db.databaseDao()
    private val checklists = db.checklistDao()

    /** Hits for [query] at [now]: an event that has ended by then is marked finished. */
    suspend fun search(query: String, now: LocalDateTime): List<SearchHit> {
        val terms = WORD.findAll(query).map { it.value }.toList()
        if (terms.sumOf { it.length } < 2) return emptyList()
        // A date is one term, its numbers in their order (SPEC:R128): apart, "2026-12-20" would find 2026-01-12 too.
        val dates = DATE.findAll(query).map { "\"" + it.value.replace('-', ' ') + "*\"" }
        val hits = dao.matching((dates + WORD.findAll(DATE.replace(query, " ")).map { "${it.value}*" }).joinToString(" "))
        val byKind = hits.groupBy({ SearchKind.valueOf(it.kind) }, { it.rowKey })
        val readings = readChunked(byKind[SearchKind.READING]) { trackers.readings(it) }.associateBy { it.id }
        val spans = readChunked(byKind[SearchKind.SPAN]) { times.spans(it) }.associateBy { it.id }
        // Items, and the parents above them: what is under something deleted is not found.
        val itemRows = HashMap<String, ItemEntity>()
        var wanted = (byKind[SearchKind.ITEM].orEmpty() + byKind[SearchKind.NOTES].orEmpty() + spans.values.map { it.itemId }).toSet()
        while (wanted.isNotEmpty()) {
            readChunked(wanted.toList()) { items.items(it) }.forEach { itemRows[it.id] = it }
            wanted = itemRows.values.mapNotNull { it.parentId }.filter { it !in itemRows }.toSet()
        }
        val trackerIds = byKind[SearchKind.TRACKER].orEmpty() + readings.values.map { it.trackerId } + itemRows.values.mapNotNull { it.trackerId }
        val trackerRows = readChunked(trackerIds.distinct()) { trackers.trackers(it) }.associateBy { it.id }
        val blocks = readChunked(byKind[SearchKind.BLOCK]) { pages.blocks(it) }.associateBy { it.id }
        val cards = readChunked(byKind[SearchKind.CARD]) { canvases.nodes(it) }.associateBy { it.id }
        val cells = readChunked(byKind[SearchKind.CELL]) { databases.values(it) }.associateBy { it.id }
        val columns = readChunked(cells.values.map { it.propertyId }.distinct()) { databases.properties(it) }.associateBy { it.id }
        val checklistItems = readChunked(byKind[SearchKind.CHECKLIST_ITEM]) { checklists.items(it) }.associateBy { it.id }
        val lists = readChunked((byKind[SearchKind.CHECKLIST].orEmpty() + checklistItems.values.map { it.checklistId }).distinct()) { checklists.checklists(it) }
            .filter { it.deletedAt == null }.associateBy { it.id }
        val pageIds = byKind[SearchKind.PAGE].orEmpty() + blocks.values.map { it.pageId } + cards.values.map { it.pageId } +
            cells.values.map { it.pageId } + columns.values.map { it.databaseId }
        val pageRows = readChunked(pageIds.distinct()) { pages.pages(it) }.associateBy { it.id }
        // The page alone, not those above it: trashing a page takes its sub-pages, so a live one under it is one a sync left there (SPEC:R148).
        fun pageLive(id: String): Boolean = pageRows[id]?.let { it.deletedAt == null && it.isTemplate != true } == true
        // A column in the Trash, or one of a database there, shows its cells nowhere.
        fun columnLive(id: String): Boolean = columns[id]?.let { it.deletedAt == null && pageLive(it.databaseId) } == true
        // An item is gone when deleted, under a deleted parent (SPEC:R51), or a habit whose tracker is deleted (ADR 06).
        val tree = items.taskTree()
        fun itemLive(id: String): Boolean = itemRows[id]?.let {
            it.deletedAt == null && (it.trackerId == null || trackerRows[it.trackerId]?.deletedAt == null) && !tree.gone(id)
        } == true

        val found = hits.mapNotNull { h ->
            when (SearchKind.valueOf(h.kind)) {
                SearchKind.ITEM -> itemRows[h.rowKey]?.takeIf { itemLive(it.id) }?.let { SearchHit(h.kind, it.id, h.text, h.snippet, null, it.date(), it.finishedBy(now)) }
                SearchKind.NOTES -> itemRows[h.rowKey]?.takeIf { itemLive(it.id) }?.let { SearchHit(h.kind, it.id, h.text, h.snippet, shownTitle(it.id, it.title), it.date(), it.finishedBy(now)) }
                SearchKind.TRACKER -> trackerRows[h.rowKey]?.takeIf { it.deletedAt == null }?.let { SearchHit(h.kind, it.id, h.text, h.snippet, null, null, false) }
                SearchKind.READING -> readings[h.rowKey]?.let { r ->
                    trackerRows[r.trackerId]?.takeIf { it.deletedAt == null }?.let { t -> SearchHit(h.kind, r.id, h.text, h.snippet, shownTitle(t.id, t.name), LocalDateTime.parse(r.at), false) }
                }
                SearchKind.SPAN -> spans[h.rowKey]?.takeIf { itemLive(it.itemId) }?.let { s ->
                    SearchHit(h.kind, s.id, h.text, h.snippet, shownTitle(s.itemId, itemRows.getValue(s.itemId).title), LocalDateTime.parse(s.startedAt), false)
                }
                SearchKind.PAGE -> h.rowKey.takeIf(::pageLive)?.let { SearchHit(h.kind, it, h.text, h.snippet, null, null, false) }
                SearchKind.CHECKLIST -> lists[h.rowKey]?.let { SearchHit(h.kind, it.id, h.text, h.snippet, null, null, false) }
                SearchKind.CHECKLIST_ITEM -> checklistItems[h.rowKey]?.let { i -> lists[i.checklistId]?.let { SearchHit(h.kind, i.id, h.text, h.snippet, shownTitle(it.id, it.name), madeAt(i.madeHlc), false) } }
                SearchKind.BLOCK -> blocks[h.rowKey]?.takeIf { pageLive(it.pageId) }?.let { h.on(pageRows.getValue(it.pageId), it.id, it.madeHlc) }
                SearchKind.CARD -> cards[h.rowKey]?.takeIf { pageLive(it.pageId) }?.let { h.on(pageRows.getValue(it.pageId), it.id, it.madeHlc) }
                SearchKind.CELL -> cells[h.rowKey]?.takeIf { pageLive(it.pageId) && columnLive(it.propertyId) }?.let { h.on(pageRows.getValue(it.pageId), it.id, it.madeHlc) }
            }
        }
        val (names, inside) = found.partition { SearchKind.valueOf(it.kind).isName }
        // The blocks and cells of one journal day share its date: among them too the newest comes first.
        return names.sortedWith(NEWEST.thenBy { it.text }.thenBy { it.id }) +
            inside.sortedWith(NEWEST.thenByDescending { blocks[it.id]?.madeHlc ?: cells[it.id]?.madeHlc ?: 0L }.thenBy { it.id })
    }
}

/** A hit found inside [page], in its row [id] made at [madeHlc]: under the page's title, and dated by its journal day, or on any other page by when it was made. */
private fun IndexHit.on(page: PageEntity, id: String, madeHlc: Long) =
    SearchHit(kind, id, text, snippet, shownTitle(page.id, page.title), journalDate(page.id)?.let { LocalDateTime(it, MIDNIGHT) } ?: madeAt(madeHlc), false)

/** An item's own time: its date, or with none its deadline. */
private fun ItemEntity.date(): LocalDateTime? = startDate?.let { dtstartOf(it, startTime) } ?: dueDate?.let { LocalDateTime(LocalDate.parse(it), MIDNIGHT) }

/** A finished thing (owner, 2026-10-03): a task or reminder done or skipped, or a one-off event that has ended (a repeating one goes on). */
private fun ItemEntity.finishedBy(now: LocalDateTime): Boolean = when (kind) {
    ItemKind.EVENT.name -> repeat.kind == null && (endDate ?: startDate)?.let { LocalDateTime(LocalDate.parse(it), LocalTime.parse(endTime ?: startTime ?: "23:59")) < now } == true
    else -> status == TaskStatus.DONE.name || status == TaskStatus.SKIPPED.name
}

/** When a row was made, on the wall clock here: its stamp's milliseconds. */
private fun madeAt(hlc: Long): LocalDateTime = Instant.fromEpochMilliseconds(hlc).toLocalDateTime(TimeZone.currentSystemDefault())

/** A word as Tendril and Chronicle split one: letters and digits, with any accent written apart from its letter. */
private val WORD = Regex("[\\p{L}\\p{N}][\\p{L}\\p{N}\\p{M}]*")

/** A date as a journal day's title has it, or its beginning from the month on. */
private val DATE = Regex("(?<![\\p{L}\\p{N}\\p{M}])\\d{4}-\\d{2}(?:-\\d{1,2})?(?![\\p{L}\\p{N}\\p{M}])")

/** Newest first; what has no time of its own after what has. */
private val NEWEST = compareBy<SearchHit>({ it.at == null }).thenByDescending { it.at }
