package com.hazia.factotum.data.image

import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.item.COMPLETION
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.item.Outcome
import com.hazia.factotum.data.item.PICTURE
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.item.WHOLE
import com.hazia.factotum.data.item.toItemEntity
import com.hazia.factotum.data.sync.World
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A picture on an item, which every reminder of it shows (SPEC:R220). */
class ItemPictureTest {

    @get:Rule val tmp = TemporaryFolder()

    private val day = 24 * 60 * 60 * 1000L
    private val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))

    private fun <T> go(block: suspend () -> T): T = runBlocking { block() }

    private fun <T> two(seed: Int, body: World.(World.Device, World.Device) -> T): T {
        val w = World(tmp.root, seed)
        try {
            return w.body(w.Device("A"), w.Device("B"))
        } finally {
            w.close()
        }
    }

    private fun jpg(color: Color): ByteArray = ByteArrayOutputStream().also {
        ImageIO.write(BufferedImage(16, 12, BufferedImage.TYPE_INT_RGB).apply { createGraphics().apply { this.color = color; fillRect(0, 0, 16, 12); dispose() } }, "jpg", it)
    }.toByteArray()

    private fun World.Device.dishes(): String = go { items.createTask("Wash the dishes", LocalDate(2026, 10, 1), LocalTime(18, 0), recurrence = daily) }
        .also { go { reminders.add(it, 0) } }

    private fun World.Device.shown(item: String) = go { itemPictures.shown(item) }

    private fun World.Device.resolve(item: String, day: Int, outcome: Outcome = Outcome.DONE) = go { items.resolve(item, LocalDateTime(2026, 10, day, 18, 0), outcome) }

    private fun World.blobsIn(device: String) = syncthing.paths(device).filter { it.startsWith("blobs/") }.map { it.removePrefix("blobs/") }.toSet()

    @Test
    fun untilDoneHidesThePictureOnceAnOccurrenceFromItsDayIsResolvedAfterItAndKeepShowsItAlways_SPEC_R220() = two(1) { a, _ ->
        syncthing.now = day
        a.now = LocalDateTime(2026, 10, 5, 8, 0)
        val dishes = a.dishes()
        go { a.itemPictures.set(dishes, jpg(Color.GRAY)) }
        val sink = assertNotNull(go { a.itemPictures.picture(dishes) })
        assertFalse(sink.keep, "Until done is the default")
        assertEquals(16 to 12, sink.image.width to sink.image.height)
        assertEquals(sink.image, a.shown(dishes))
        assertNotNull(a.itemPictures.bytes(sink.image))

        // Last week's dishes, done after it, are not the sink in the picture.
        a.resolve(dishes, 4)
        assertEquals(sink.image, a.shown(dishes))
        // Today's done hides it; the picture stays on the item, and undoing the done brings it back.
        val done = a.resolve(dishes, 5)
        assertNull(a.shown(dishes))
        assertEquals(false, go { a.itemPictures.picture(dishes) }?.shown)
        go { a.writes.edit(COMPLETION, done, WHOLE) { s -> mapOf("deleted_at" to s.hlc) } }
        assertEquals(sink.image, a.shown(dishes))
        // Skipped is resolved too, and so is a later occurrence.
        a.resolve(dishes, 5, Outcome.SKIPPED)
        assertNull(a.shown(dishes))

        // A new picture starts over: what was resolved before it hides nothing.
        go { a.itemPictures.set(dishes, jpg(Color.RED)) }
        val fresh = assertNotNull(a.shown(dishes))
        assertNotEquals(sink.image, fresh)

        // Keep shows it whatever is done; switching back to Until done counts from then.
        a.now = LocalDateTime(2026, 10, 6, 8, 0)
        go { a.itemPictures.setKeep(dishes, true) }
        a.resolve(dishes, 6)
        assertEquals(fresh, a.shown(dishes))
        assertEquals(true, go { a.itemPictures.picture(dishes) }?.keep)
        go { a.itemPictures.setKeep(dishes, false) }
        assertEquals(fresh, a.shown(dishes))
        a.resolve(dishes, 7)
        assertNull(a.shown(dishes))

        go { a.itemPictures.remove(dishes) }
        assertNull(go { a.itemPictures.picture(dishes) })
        assertFailsWith<IllegalArgumentException> { go { a.itemPictures.setKeep(dishes, true) } }
        Unit
    }

    @Test
    fun thePicturesDayIsReadByTheDayStartAOneOffShowsItWhenDoneAndAnItemInTheTrashTakesNone_SPEC_R220() = two(2) { a, _ ->
        syncthing.now = day
        go { a.settings.set(Settings.DAY_START, LocalTime(4, 0)) }
        // 02:00 on the 6th is still the 5th by a 04:00 day start: the 5th's dishes are the sink in the picture.
        a.now = LocalDateTime(2026, 10, 6, 2, 0)
        val dishes = a.dishes()
        go { a.itemPictures.set(dishes, jpg(Color.GRAY)) }
        a.resolve(dishes, 5)
        assertNull(a.shown(dishes))

        // An occurrence's day is read by the day start too: the 02:00 bins on the 6th are the 5th's,
        // so done after a picture set later on the 6th they leave it; the 7th's 02:00 are the 6th's.
        a.now = LocalDateTime(2026, 10, 6, 10, 0)
        val bins = go { a.items.createTask("Put the bins out", LocalDate(2026, 10, 1), LocalTime(2, 0), recurrence = daily) }
        go { a.itemPictures.set(bins, jpg(Color.GREEN)) }
        go { a.items.resolve(bins, LocalDateTime(2026, 10, 6, 2, 0), Outcome.DONE) }
        assertNotNull(a.shown(bins))
        go { a.items.resolve(bins, LocalDateTime(2026, 10, 7, 2, 0), Outcome.DONE) }
        assertNull(a.shown(bins))

        // A one-off item is never in the completion log; its reminders go quiet when it is done.
        val bill = go { a.items.createTask("Pay the bill", LocalDate(2026, 10, 12)) }
        go { a.itemPictures.set(bill, jpg(Color.BLUE)) }
        go { a.items.setStatus(bill, TaskStatus.DONE) }
        assertNotNull(a.shown(bill))

        go { a.items.delete(bill) }
        assertFailsWith<IllegalArgumentException> { go { a.itemPictures.set(bill, jpg(Color.RED)) } }
        assertFailsWith<IllegalArgumentException> { go { a.itemPictures.setKeep(bill, true) } }
        go { a.itemPictures.remove(bill) }
        assertNull(go { a.itemPictures.picture(bill) })
    }

    @Test
    fun aPictureTravelsToAPeerAndOneReplacedOrUnnamedLeavesTheFolderAfter30Days_SPEC_R220() = two(3) { a, b ->
        syncthing.now = day
        a.now = LocalDateTime(2026, 10, 5, 8, 0)
        b.now = a.now
        val dishes = a.dishes()
        go { a.itemPictures.set(dishes, jpg(Color.GRAY)) }
        settle(listOf(a, b))
        val first = assertNotNull(b.shown(dishes))
        assertContentEquals(a.blobs.read(first.name), b.itemPictures.bytes(first))
        // Done on one device, hidden on both.
        b.resolve(dishes, 5)
        settle(listOf(a, b))
        assertNull(a.shown(dishes))

        syncthing.now = 2 * day
        go { a.itemPictures.set(dishes, jpg(Color.RED)) }
        settle(listOf(a, b))
        val second = assertNotNull(b.shown(dishes))
        syncthing.now = 20 * day
        settle(listOf(a, b))
        assertTrue(first.name in blobsIn("A"), "within the 30 days the replaced picture stays in the folder")
        syncthing.now = 33 * day
        settle(listOf(a, b))
        assertFalse(first.name in blobsIn("A"))
        assertTrue(second.name in blobsIn("A"))
        for (d in listOf(a, b)) assertNull(d.blobs.read(first.name), d.name)

        // An item in the Trash keeps its picture on each device, not in the folder.
        go { a.items.delete(dishes) }
        settle(listOf(a, b))
        syncthing.now = 64 * day
        settle(listOf(a, b))
        assertFalse(second.name in blobsIn("A"))
        for (d in listOf(a, b)) assertNotNull(d.blobs.read(second.name), d.name)
        // Deleted forever, nothing names it, and 30 days later it is gone here too.
        go { a.items.purge(dishes) }
        settle(listOf(a, b))
        syncthing.now = 95 * day
        settle(listOf(a, b))
        for (d in listOf(a, b)) assertNull(d.blobs.read(second.name), d.name)
    }

    @Test
    fun aPictureSetOnTwoDevicesAtOnceKeepsTheLater_SPEC_R220() = two(4) { a, b ->
        syncthing.now = day
        val dishes = a.dishes()
        settle(listOf(a, b))
        syncthing.now = 2 * day
        go { a.itemPictures.set(dishes, jpg(Color.BLUE)) }
        syncthing.now = 2 * day + 1
        go { b.itemPictures.set(dishes, jpg(Color.GREEN), keep = true) }
        val later = assertNotNull(go { b.itemPictures.picture(dishes) })
        settle(listOf(a, b))
        for (d in listOf(a, b)) assertEquals(later, go { d.itemPictures.picture(dishes) }, d.name)
    }

    /** A completion names its occurrence where the series put it: one moved from an earlier day counts where it was moved to. */
    @Test
    fun aDoneOccurrenceMovedFromAnEarlierDayCountsWhereItWasMovedTo_SPEC_R220() = two(7) { a, _ ->
        syncthing.now = day
        a.now = LocalDateTime(2026, 10, 7, 8, 0)
        val dishes = a.dishes()
        go { a.itemPictures.set(dishes, jpg(Color.GRAY)) }
        // The 4th's dishes moved to the 6th, the day before the picture's, and done after it: not the sink in the picture.
        go { a.occurrences.move(dishes, LocalDateTime(2026, 10, 4, 18, 0), LocalDate(2026, 10, 6)) }
        a.resolve(dishes, 4)
        assertNotNull(a.shown(dishes))
        // The 5th's moved to today and done today: they are.
        go { a.occurrences.move(dishes, LocalDateTime(2026, 10, 5, 18, 0), LocalDate(2026, 10, 7)) }
        a.resolve(dishes, 5)
        assertNull(a.shown(dishes))
    }

    /** A peer on a version before pictures writes the item without the group: its later edit keeps the picture here. */
    @Test
    fun anOlderPeersLineWithoutThePictureKeepsIt_SPEC_R220() = two(6) { a, _ ->
        syncthing.now = day
        val dishes = a.dishes()
        go { a.itemPictures.set(dishes, jpg(Color.GRAY)) }
        val picture = assertNotNull(go { a.itemPictures.picture(dishes) })
        val row = a.rows().getValue(dishes)
        val details = row.groups.getValue(com.hazia.factotum.data.item.DETAILS)
        val older = row.copy(groups = row.groups - PICTURE + (com.hazia.factotum.data.item.DETAILS to com.hazia.factotum.core.sync.Group(
            com.hazia.factotum.core.sync.Stamp(details.stamp.hlc + 10 * day, "C"), details.values + ("title" to "Wash up"),
        )))
        syncthing.folder("A").replace(com.hazia.factotum.data.sync.FolderLayout.segment("C", 0),
            "${com.hazia.factotum.data.sync.RecordCodec.encode(com.hazia.factotum.data.sync.RowRecord(older))}\n".encodeToByteArray())
        a.import()
        assertEquals("Wash up", go { a.items.item(dishes) }?.title)
        assertEquals(picture, go { a.itemPictures.picture(dishes) })
    }

    @Test
    fun anItemLineWithNoPictureGroupIsReadAndABrokenPictureIsNot_SPEC_R220() = two(5) { a, _ ->
        syncthing.now = day
        val dishes = a.dishes()
        val plain = a.rows().getValue(dishes)
        assertFalse(PICTURE in plain.groups, "an item that never had a picture writes no picture group, as a line from before pictures")
        assertNull(plain.toItemEntity().picture)

        go { a.itemPictures.set(dishes, jpg(Color.GRAY)) }
        val row = a.rows().getValue(dishes)
        val group = row.groups.getValue(PICTURE)
        assertEquals(ITEM, row.table)
        assertNotNull(row.toItemEntity().picture)
        for (broken in listOf("picture" to "not-a-name", "picture_width" to 0L, "picture_keep" to null, "picture_day" to null, "picture_day" to "Monday")) {
            val bad = row.copy(groups = row.groups + (PICTURE to group.copy(values = group.values + broken)))
            assertFailsWith<RuntimeException>(broken.toString()) { bad.toItemEntity() }
        }
        Unit
    }
}
