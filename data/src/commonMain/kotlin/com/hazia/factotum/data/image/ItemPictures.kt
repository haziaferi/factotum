package com.hazia.factotum.data.image

import com.hazia.factotum.core.habit.dayOf
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.item.ItemEntity
import com.hazia.factotum.data.item.OccurrenceRepository
import com.hazia.factotum.data.item.PICTURE
import com.hazia.factotum.data.item.completionsBy
import com.hazia.factotum.data.item.name
import com.hazia.factotum.data.item.series
import com.hazia.factotum.data.item.toEdit
import com.hazia.factotum.data.page.BlockImage
import com.hazia.factotum.data.settings.PersonalSettings
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus

/** An item's picture as its editor reads it (SPEC:R220): kept at every firing or until done, and whether its reminders show it now. */
data class ItemPicture(val image: BlockImage, val keep: Boolean, val shown: Boolean)

/**
 * One picture on an item, which every reminder of the item shows (SPEC:R220): stored as a page's
 * is ([ImageRepository.store]), in the item's `picture` group. Until done is read, never written:
 * the picture is hidden once an occurrence dated on or after the group's day is resolved in the
 * completion log after the group was written, so a done undone, or a picture set elsewhere as one
 * is done, reads alike on every device.
 */
internal class ItemPictureRepository(
    db: FactotumDatabase,
    private val writes: LocalWrites,
    private val images: ImageRepository,
    private val occurrences: OccurrenceRepository,
    private val personal: PersonalSettings,
    private val now: () -> LocalDateTime,
) {
    private val items = db.itemDao()

    /** Sets [itemId]'s picture from [picked], replacing any; with [keep] every firing shows it, else until done. An item in the Trash is refused. */
    suspend fun set(itemId: String, picked: ByteArray, keep: Boolean = false) {
        val image = images.store(picked)
        write(itemId, live = true) {
            mapOf("picture" to image.name, "picture_width" to image.width.toLong(), "picture_height" to image.height.toLong(), "picture_keep" to keep)
        }
    }

    /** Switches [itemId]'s picture between Keep and Until done; Until done counts from now. */
    suspend fun setKeep(itemId: String, keep: Boolean) = write(itemId, live = true) { values ->
        require(values?.get("picture") != null) { "item $itemId has no picture" }
        values!! + ("picture_keep" to keep)
    }

    /** Takes [itemId]'s picture away; its file goes as R171 rules once nothing names it. */
    suspend fun remove(itemId: String) = write(itemId, live = false) {
        mapOf("picture" to null, "picture_width" to null, "picture_height" to null, "picture_keep" to null)
    }

    suspend fun picture(itemId: String): ItemPicture? = items.items(listOf(itemId)).singleOrNull()?.let { pictureOf(it) }

    /** The picture [itemId]'s reminders show now (its notification, the ringing screen), or null. */
    suspend fun shown(itemId: String): BlockImage? = picture(itemId)?.takeIf { it.shown }?.image

    /** [image]'s bytes, or null while they have not arrived from the device that stored them. */
    fun bytes(image: BlockImage): ByteArray? = images.bytes(image)

    private suspend fun pictureOf(item: ItemEntity): ItemPicture? {
        val name = item.picture ?: return null
        val image = BlockImage(name, requireNotNull(item.pictureWidth).toInt(), requireNotNull(item.pictureHeight).toInt())
        val keep = requireNotNull(item.pictureKeep)
        return ItemPicture(image, keep, keep || !resolvedSince(item))
    }

    /**
     * Whether an occurrence of the picture's day or later was resolved after the picture group was
     * written; an occurrence's day is read by the day start, as the picture's is, so 02:00 belongs
     * to the evening before when the day starts at 04:00. A completion names its occurrence where
     * the series put it, so one named on an earlier day is read where it was moved to, as its
     * reminders fire there (ADR 11).
     */
    private suspend fun resolvedSince(item: ItemEntity): Boolean {
        val day = LocalDate.parse(requireNotNull(item.pictureDay))
        val written = Stamp(requireNotNull(item.pictureHlc), requireNotNull(item.pictureDevice))
        val dayStart = personal.dayStart()
        val after = items.completionsOf(item.id).filter { Stamp(it.hlc, it.device) > written }.ifEmpty { return false }
        if (after.any { dayOf(it.name().at, dayStart) >= day }) return true
        val earlier = completionsBy(item.series(items.liveEditsOf(item.id).map { it.toEdit() }, dayStart), after)
        // Moves into the picture's day or up to a week after today, so until the eighth day begins: one done
        // that far ahead is rare, and is read where the series put it.
        val from = LocalDateTime(day, dayStart)
        val to = LocalDateTime(dayOf(now(), dayStart).plus(MOVED_AHEAD_DAYS, DateTimeUnit.DAY), dayStart)
        return occurrences.occurrences(item.id, from, to).any { it.original != null && earlier.has(it) && dayOf(it.at, dayStart) >= day }
    }

    private companion object {
        const val MOVED_AHEAD_DAYS = 8
    }

    /** Writes [itemId]'s picture group as [values] makes it from the current one, with today's day (by the day start, SPEC:R94). */
    private suspend fun write(itemId: String, live: Boolean, values: (Map<String, Any?>?) -> Map<String, Any?>) {
        val day = dayOf(now(), personal.dayStart()).toString()
        writes.write({
            val item = requireNotNull(items.items(listOf(itemId)).singleOrNull()) { "no item $itemId" }
            require(!live || item.deletedAt == null) { "item $itemId is in the Trash" }
            mapOf(ITEM to listOf(itemId))
        }) { store, _ ->
            val row = requireNotNull(store.row(itemId))
            store.put(row.set(PICTURE, writes.clock.tick(), values(row.groups[PICTURE]?.values) + ("picture_day" to day)))
        }
    }
}
