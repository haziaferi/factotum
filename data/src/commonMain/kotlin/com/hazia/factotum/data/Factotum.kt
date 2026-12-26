package com.hazia.factotum.data

import com.hazia.factotum.core.sync.HybridClock
import com.hazia.factotum.data.chart.ChartRepository
import com.hazia.factotum.data.checkin.CheckInRepository
import com.hazia.factotum.data.checkin.LedgerRepository
import com.hazia.factotum.data.checkin.RegulationRepository
import com.hazia.factotum.data.checklist.ChecklistRepository
import com.hazia.factotum.data.image.BlobStore
import com.hazia.factotum.data.image.BlobSync
import com.hazia.factotum.data.image.ImageRepository
import com.hazia.factotum.data.image.ImageScaler
import com.hazia.factotum.data.image.ItemPictureRepository
import com.hazia.factotum.data.item.ClashRepository
import com.hazia.factotum.data.item.HabitRepository
import com.hazia.factotum.data.item.ItemRepository
import com.hazia.factotum.data.item.OccurrenceRepository
import com.hazia.factotum.data.item.TodayRepository
import com.hazia.factotum.data.label.LABEL
import com.hazia.factotum.data.label.LabelRepository
import com.hazia.factotum.data.page.CanvasRepository
import com.hazia.factotum.data.page.DatabaseRepository
import com.hazia.factotum.data.page.JournalRepository
import com.hazia.factotum.data.page.PAGE
import com.hazia.factotum.data.page.PAGE_DATABASE
import com.hazia.factotum.data.page.PAGE_LABEL
import com.hazia.factotum.data.page.PageRepository
import com.hazia.factotum.data.page.RelationRepository
import com.hazia.factotum.data.page.RowTaskRepository
import com.hazia.factotum.data.page.TemplateRepository
import com.hazia.factotum.data.reminder.ReminderRepository
import com.hazia.factotum.data.settings.SecretStore
import com.hazia.factotum.data.settings.SettingsRepository
import com.hazia.factotum.data.sync.FolderSync
import com.hazia.factotum.data.sync.ImportReport
import com.hazia.factotum.data.sync.RowTable
import com.hazia.factotum.data.sync.SyncFolder
import com.hazia.factotum.data.time.ActivityRepository
import com.hazia.factotum.data.time.TimeRepository
import com.hazia.factotum.data.tracker.TrackerRepository
import com.hazia.factotum.data.trash.TrashRepository
import kotlinx.datetime.LocalDateTime

/**
 * The data layer as one device runs it (SPEC:R33): every repository over one database, and sync over
 * one folder, wired in the one order the rules need. Each shell builds this from its own database,
 * folder, secret store, picture store and scaler: once at start, and again only under a new device
 * id (SPEC:R37); tests build it the same way. Until the screens (SPEC:R187), the Windows app builds it
 * only for one sync pass (`syncPass`, SPEC:R205).
 *
 * - [export] publishes the pictures the logs will name, then writes the logs (SPEC:R170).
 * - [import] reads the logs and settles what peers wrote, then fetches and collects pictures.
 * - [newIdOwed] says this device's id was found cloned and must be replaced (SPEC:R37).
 * - A local write that can change which pages are rows of a database (a page made, moved, trashed or
 *   restored, a label put on, taken off or deleted, a doorway set) is followed at once by their tasks
 *   (SPEC:R167): no caller has to ask.
 */
internal class Factotum(
    val db: FactotumDatabase,
    folder: SyncFolder,
    device: String,
    clock: HybridClock,
    secrets: SecretStore,
    /** This device's own copy of every picture (SPEC:R170), which a backup carries (SPEC:R217). */
    val blobs: BlobStore,
    scaler: ImageScaler,
    newId: () -> String,
    /** The wall clock, in milliseconds: History's times and how long a picture has gone unused. */
    wallMillis: () -> Long,
    /** The wall clock as a local date-time, for the rules that read the day (time, rows as tasks). */
    private val now: () -> LocalDateTime,
    tables: Map<String, RowTable> = db.syncedTables(),
    segmentBytes: Int = 16 * 1024,
    snapshotEvery: Int = 64,
    /** This version's schema; a test passes an older one to play a device before an upgrade (SPEC:R41). */
    schemaVersion: Int = SCHEMA_VERSION,
) {
    val writes = LocalWrites(db, clock)
    val settings = SettingsRepository(db, writes, secrets)
    val items = ItemRepository(db, writes, newId, now)
    val reminders = ReminderRepository(db, writes, newId, settings)
    val occurrences = OccurrenceRepository(db, writes, newId, settings)
    val clashes = ClashRepository(db, items, occurrences, device, now)
    val trackers = TrackerRepository(db, writes, newId)
    val habits = HabitRepository(db, writes, newId, settings, trackers)
    val time = TimeRepository(db, writes, newId, settings)
    val activities = ActivityRepository(db, writes, newId, settings, now)
    val labels = LabelRepository(db, writes, newId)
    val today = TodayRepository(db, writes, items, occurrences, labels, settings)
    val checkIns = CheckInRepository(db, writes, newId, settings)
    val pages = PageRepository(db, writes, newId, wallMillis, now)
    val databases = DatabaseRepository(db, writes, newId, pages)
    val canvases = CanvasRepository(db, writes, newId, pages)
    val journal = JournalRepository(db, writes, settings)
    val relations = RelationRepository(db, writes)
    val templates = TemplateRepository(db, writes, newId)
    val checklists = ChecklistRepository(db, writes, newId)
    val charts = ChartRepository(db, writes, newId, settings)
    val trash = TrashRepository(db, items, labels, trackers, activities, checklists, pages, charts)
    val regulation = RegulationRepository(db, writes, newId, settings)
    val ledger = LedgerRepository(db, writes, newId, settings)
    val rowTasks = RowTaskRepository(db, writes, items, occurrences, databases, settings, now)
    val images = ImageRepository(pages, blobs, scaler)
    val itemPictures = ItemPictureRepository(db, writes, images, occurrences, settings, now)
    private val blobSync = BlobSync(db, folder, blobs, wallMillis)

    /**
     * The rules that follow from what peers wrote, after every import, in this order: duplicate
     * labels merge (ADR 08); a tracker's choices come back or merge into the first (SPEC:R203);
     * finished timers end (ADR 07); a row task's clash with its page's trash is settled before
     * revive reads it; pages keep what a sync replaced and revive; options and cards settle; rows'
     * tasks follow their rows; standalone reminders settle (SPEC:R59).
     */
    val sync = FolderSync(db, folder, device, clock, tables, segmentBytes, snapshotEvery, schemaVersion, afterImport = {
        settling = true
        try {
            labels.mergeDuplicates()
            trackers.settleChoices()
            time.endFinished(now())
            rowTasks.settleClashes()
            pages.settle()
            databases.settle()
            canvases.settle()
        } finally {
            settling = false
        }
        rowTasks.settle()
        reminders.settleStandalones()
    })

    /** True while the rules before [rowTasks]' own run after an import: what they write leaves the tasks to it, in its order. */
    @kotlin.concurrent.Volatile private var settling = false

    init {
        writes.afterWrite = { touched -> if (!settling && touched.any { it in ROW_TABLES }) rowTasks.settleIfOn() }
    }

    suspend fun export() {
        blobSync.exchange()
        sync.export()
    }

    suspend fun import(): ImportReport = sync.import().also { blobSync.exchange() }

    /**
     * Whether this device must take a new id (SPEC:R37). The shell (on Windows, `syncPass`) asks at
     * start and after each import; when it must, it writes a new id with `renewDeviceId` and builds this again over the
     * same database and folder, with a clock loaded for the new id.
     */
    suspend fun newIdOwed(): Boolean = sync.newIdOwed()

    private companion object {
        /** The tables that say which pages are a database's rows: its pages, the labels they carry, and its doorway. */
        val ROW_TABLES = setOf(PAGE, PAGE_LABEL, LABEL, PAGE_DATABASE)
    }
}
