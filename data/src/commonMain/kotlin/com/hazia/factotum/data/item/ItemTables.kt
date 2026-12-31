package com.hazia.factotum.data.item

import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.image.BlobName
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.sync.RowTable
import com.hazia.factotum.data.label.LABELLED
import com.hazia.factotum.data.tracker.TRACKER
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

internal const val ITEM = "item"
internal const val COMPLETION = "completion"
internal const val DETAILS = "details"
internal const val SCHEDULE = "schedule"
internal const val STATUS = "status"
internal const val WHOLE = "row"
internal const val PICTURE = "picture"
internal const val NOTES = "notes"

/** ADR 01: only an item's schedule asks a person when both sides changed it. */
internal val ASK_GROUPS = setOf(SCHEDULE)

/**
 * A synced table seen as [Row]s: [toRow] and [fromRow] map its entity [E] to ADR 01's groups and back. [readable] throws on
 * a date or a time that is none. Only an arriving line is asked (SPEC:R41): a row an earlier version stored with one is
 * written back as it is, or it could be neither ticked nor deleted, and would stop every pass.
 */
internal class EntityTable<E>(
    private val byIds: suspend (List<String>) -> List<E>,
    private val every: suspend () -> List<E>,
    private val put: suspend (List<E>) -> Unit,
    private val remove: suspend (List<String>) -> Unit,
    private val toRow: (E) -> Row,
    private val fromRow: (Row) -> E,
    private val readable: (E) -> Unit = {},
    private val parentsOf: (E) -> List<Pair<String, String>>,
) : RowTable {
    override suspend fun load(ids: Collection<String>) = byIds(ids.toList()).map(toRow)
    override suspend fun all() = every().map(toRow)
    override suspend fun save(rows: Collection<Row>) = put(rows.map(fromRow))
    override suspend fun delete(ids: Collection<String>) = remove(ids.toList())
    override fun fits(row: Row) = runCatching { readable(fromRow(row)) }.isSuccess
    override fun parents(row: Row) = parentsOf(fromRow(row))
}

internal fun itemTable(dao: ItemDao) =
    EntityTable(dao::items, dao::allItems, dao::putItems, dao::deleteItems, ItemEntity::toRow, Row::toItemEntity, {
        areDates(it.startDate, it.endDate, it.dueDate, it.pauseFrom, it.pauseUntil)
        areTimes(it.startTime, it.endTime)
    }) {
        listOfNotNull(it.parentId?.let { p -> ITEM to p }, it.trackerId?.let { t -> TRACKER to t })
    }

internal fun completionTable(dao: ItemDao) =
    EntityTable(dao::completions, dao::allCompletions, dao::putCompletions, dao::deleteCompletions, CompletionEntity::toRow, Row::toCompletionEntity, { areMoments(it.occurrence) }) {
        listOf(ITEM to it.itemId)
    }

internal fun ItemEntity.toRow() = Row(ITEM, id, mapOf(
    DETAILS to Group(Stamp(detailsHlc, detailsDevice), mapOf(
        "kind" to kind, "title" to title, "parent_id" to parentId, "tracker_id" to trackerId, "block_id" to blockId,
        "icon" to icon, "color" to color, "sort_order" to sortOrder,
    )),
    SCHEDULE to Group(
        Stamp(scheduleHlc, scheduleDevice),
        mapOf(
            "start_date" to startDate, "start_time" to startTime, "end_date" to endDate, "end_time" to endTime,
            "due_date" to dueDate, "deleted_at" to deletedAt, "pause_from" to pauseFrom, "pause_until" to pauseUntil,
            "duration_min" to durationMin,
        ) + repeat.values,
        settles = scheduleSettlesHlc?.let { Stamp(it, requireNotNull(scheduleSettlesDevice)) },
    ),
    STATUS to Group(Stamp(statusHlc, statusDevice), mapOf("status" to status, "importance" to importance, "capacity_rank" to capacityRank)),
    LABELLED to Group(Stamp(labelHlc, labelDevice), mapOf("label_id" to labelId)),
) + listOfNotNull(pictureHlc?.let {
    PICTURE to Group(Stamp(it, requireNotNull(pictureDevice)), mapOf(
        "picture" to picture, "picture_width" to pictureWidth, "picture_height" to pictureHeight,
        "picture_keep" to pictureKeep, "picture_day" to pictureDay,
    ))
}, ifHlc?.let { IF to Group(Stamp(it, requireNotNull(ifDevice)), mapOf("if_id" to ifId)) },
    energyHlc?.let { ENERGY to Group(Stamp(it, requireNotNull(energyDevice)), mapOf("energy" to energy)) },
    notesHlc?.let { NOTES to Group(Stamp(it, requireNotNull(notesDevice)), mapOf("notes" to notes)) }))

/** The dates and times a row holds as text, which every reader parses: each throws on a text that is none (SPEC:R41). */
internal fun areDates(vararg texts: String?) = texts.forEach { if (it != null) LocalDate.parse(it) }
internal fun areTimes(vararg texts: String?) = texts.forEach { if (it != null) LocalTime.parse(it) }
internal fun areMoments(vararg texts: String?) = texts.forEach { if (it != null) LocalDateTime.parse(it) }

/** Throws when [this] lacks an item's groups, holds a value of the wrong type, or a recurrence this version cannot read. */
internal fun Row.toItemEntity(): ItemEntity {
    val d = groups.getValue(DETAILS)
    val s = groups.getValue(SCHEDULE)
    val st = groups.getValue(STATUS)
    val label = groups.getValue(LABELLED)
    // An item that never had a picture has no such group (SPEC:R220), as a line from before pictures.
    val p = groups[PICTURE]
    val picture = p?.values?.get("picture") as String?
    val pictureWidth = p?.values?.get("picture_width") as Long?
    val pictureHeight = p?.values?.get("picture_height") as Long?
    val pictureKeep = p?.values?.get("picture_keep") as Boolean?
    val pictureDay = p?.values?.get("picture_day") as String?
    if (picture != null) {
        require(BlobName.isValid(picture) && pictureWidth != null && pictureWidth > 0 && pictureHeight != null && pictureHeight > 0 && pictureKeep != null) {
            "not an item picture: $picture ${pictureWidth}x$pictureHeight"
        }
        LocalDate.parse(requireNotNull(pictureDay) { "an item picture has its day" })
    }
    // A habit given no if or no energy yet has no such group (SPEC:R221, R222), as a line from before them;
    // a routine's window is on its if row, never on its steps.
    val ifGroup = groups[IF]
    val energyGroup = groups[ENERGY]
    val energy = energyGroup?.values?.get("energy") as String?
    require(energy == null || Energy.entries.any { it.name == energy }) { "not an energy level: $energy" }
    // An item never given notes has no such group (SPEC:R259), as a line from before them.
    val notesGroup = groups[NOTES]
    return ItemEntity(
        id = id,
        kind = d.values["kind"] as String,
        title = d.values["title"] as String,
        parentId = d.values["parent_id"] as String?,
        trackerId = d.values["tracker_id"] as String?,
        blockId = d.values["block_id"] as String?,
        icon = d.values["icon"] as String?,
        color = d.values["color"] as Long?,
        sortOrder = d.values["sort_order"] as Double?,
        detailsHlc = d.stamp.hlc,
        detailsDevice = d.stamp.device,
        startDate = s.values["start_date"] as String?,
        startTime = s.values["start_time"] as String?,
        endDate = s.values["end_date"] as String?,
        endTime = s.values["end_time"] as String?,
        dueDate = s.values["due_date"] as String?,
        deletedAt = s.values["deleted_at"] as Long?,
        repeat = RecurrenceColumns.read({ s.values[it] as String? }, { s.values[it] as Long? }),
        pauseFrom = s.values["pause_from"] as String?,
        pauseUntil = s.values["pause_until"] as String?,
        durationMin = s.values["duration_min"] as Long?,
        scheduleHlc = s.stamp.hlc,
        scheduleDevice = s.stamp.device,
        scheduleSettlesHlc = s.settles?.hlc,
        scheduleSettlesDevice = s.settles?.device,
        status = st.values["status"] as String?,
        importance = st.values["importance"] as Long,
        capacityRank = st.values["capacity_rank"] as Long?,
        statusHlc = st.stamp.hlc,
        statusDevice = st.stamp.device,
        labelId = label.values["label_id"] as String?,
        labelHlc = label.stamp.hlc,
        labelDevice = label.stamp.device,
        picture = picture,
        pictureWidth = pictureWidth,
        pictureHeight = pictureHeight,
        pictureKeep = pictureKeep,
        pictureDay = pictureDay,
        pictureHlc = p?.stamp?.hlc,
        pictureDevice = p?.stamp?.device,
        ifId = ifGroup?.values?.get("if_id") as String?,
        ifHlc = ifGroup?.stamp?.hlc,
        ifDevice = ifGroup?.stamp?.device,
        energy = energy,
        energyHlc = energyGroup?.stamp?.hlc,
        energyDevice = energyGroup?.stamp?.device,
        notes = notesGroup?.values?.get("notes") as String?,
        notesHlc = notesGroup?.stamp?.hlc,
        notesDevice = notesGroup?.stamp?.device,
    ).also { it.recurrence() }
}

internal fun CompletionEntity.toRow() = Row(COMPLETION, id, mapOf(
    WHOLE to Group(Stamp(hlc, device), mapOf(
        "item_id" to itemId, "occurrence" to occurrence, "occurrence_day" to occurrenceDay, "status" to status, "deleted_at" to deletedAt,
    )),
))

/** Throws when [this] lacks a completion's group, holds a value of the wrong type or names no occurrence. One written before Schema 37 has no `occurrence_day`. */
internal fun Row.toCompletionEntity(): CompletionEntity {
    val g = groups.getValue(WHOLE)
    return CompletionEntity(
        id = id,
        itemId = g.values["item_id"] as String,
        occurrence = g.values["occurrence"] as String,
        status = g.values["status"] as String,
        deletedAt = g.values["deleted_at"] as Long?,
        hlc = g.stamp.hlc,
        device = g.stamp.device,
        occurrenceDay = g.values["occurrence_day"] as String?,
    ).also { it.name() }
}
