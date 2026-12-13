package com.hazia.factotum.data.sync

import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.HybridClock
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.Factotum
import com.hazia.factotum.data.item.DETAILS
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.item.STATUS
import com.hazia.factotum.data.openFactotumDatabase
import com.hazia.factotum.data.image.DesktopImageScaler
import com.hazia.factotum.data.image.MemoryBlobStore
import com.hazia.factotum.data.settings.MemorySecretStore
import com.hazia.factotum.data.syncedTables
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import java.io.File
import kotlin.random.Random
import kotlin.test.assertEquals

/** The groups the ordinary-use workload edits: neither asks a person. */
val GROUPS = listOf(DETAILS, STATUS)

/** A table held in memory, for rows no real table has. Its saves fail once [savesLeft] runs out. */
internal class MemoryTable : RowTable {
    val rows = mutableMapOf<String, Row>()
    var savesLeft = Int.MAX_VALUE
    override suspend fun load(ids: Collection<String>) = ids.mapNotNull { rows[it] }
    override suspend fun all() = rows.values.toList()
    override suspend fun save(rows: Collection<Row>) {
        check(savesLeft-- > 0) { "disk full" }
        rows.forEach { this.rows[it.id] = it }
    }
    override suspend fun delete(ids: Collection<String>) = ids.forEach { rows.remove(it) }
    override fun fits(row: Row) = true
    override fun parents(row: Row) = emptyList<Pair<String, String>>()
}

/**
 * Devices sharing one folder through [syncthing], writing items through the real repository.
 * [truth] holds the newest version of every group any device wrote: what every device must hold
 * once sync settles (ADR 01's join).
 */
internal class World(private val dir: File, seed: Int, private val segmentBytes: Int = 16 * 1024, private val snapshotEvery: Int = 64) {
    val syncthing = SyncthingDouble(Random(seed))
    val truth = mutableMapOf<Pair<String, String>, Group>()
    private val opened = mutableListOf<FactotumDatabase>()

    /**
     * [id] is the sync identity; two devices given the same one model a cloned device id.
     * [extra] adds tables, or replaces a real one, for rows written straight into the folder.
     * [open] opens the database file, for a test that watches what the driver reads.
     * [rowIds] starts the ids of rows it makes: a device built again over the same database, under a
     * new sync identity, gives another so its rows do not reuse the ids its first build gave.
     */
    inner class Device(
        val name: String,
        val id: String = name,
        extra: Map<String, RowTable> = emptyMap(),
        open: (File) -> FactotumDatabase = { openFactotumDatabase(it).database },
        rowIds: String = name,
        schemaVersion: Int = com.hazia.factotum.data.SCHEMA_VERSION,
    ) {
        val clock = HybridClock(id, { syncthing.now })
        val db = open(File(dir, "$name.db")).also { opened += it }
        private val tables = db.syncedTables() + extra
        private var made = 0
        /** This device's secret store: a map, as the Keystore or DPAPI would hold it apart from everything else. */
        val secrets = MemorySecretStore()
        val blobs = MemoryBlobStore()
        /** The wall clock the time rules read, as a local date-time. */
        var now = LocalDateTime(2026, 10, 5, 12, 0)
        /** The production wiring, over this device's database and its copy of the folder. */
        val app = Factotum(
            db, syncthing.folder(name), id, clock, secrets, blobs, DesktopImageScaler(), { "$rowIds-${made++}" }, { syncthing.now }, { now },
            tables = tables, segmentBytes = segmentBytes, snapshotEvery = snapshotEvery, schemaVersion = schemaVersion,
        )
        val writes = app.writes
        val settings = app.settings
        val items = app.items
        val reminders = app.reminders
        val occurrences = app.occurrences
        val habits = app.habits
        val trackers = app.trackers
        val time = app.time
        val activities = app.activities
        val labels = app.labels
        val checkIns = app.checkIns
        val pages = app.pages
        val databases = app.databases
        val canvases = app.canvases
        val journal = app.journal
        val relations = app.relations
        val templates = app.templates
        val checklists = app.checklists
        val charts = app.charts
        val trash = app.trash
        val regulation = app.regulation
        val ledger = app.ledger
        val rowTasks = app.rowTasks
        val images = app.images
        val itemPictures = app.itemPictures
        val sync = app.sync

        fun create(): String = runBlocking { items.createTask("$name@${syncthing.now}") }.also(::record)

        fun edit(rowId: String, group: String) {
            runBlocking {
                when (group) {
                    DETAILS -> items.rename(rowId, "$name@${syncthing.now}")
                    STATUS -> items.setImportance(rowId, syncthing.now)
                    else -> error("the workload does not edit $group")
                }
            }
            record(rowId)
        }

        /** Delete forever as a person does it (owner, 2026-10-09): to the Trash, then out of it. A peer applies it through its import. */
        fun purge(rowId: String) = runBlocking { items.delete(rowId); items.purge(rowId) }

        private fun record(rowId: String) {
            for ((g, v) in rows().getValue(rowId).groups) {
                truth.merge(rowId to g, v) { old, new -> if (new.stamp > old.stamp) new else old }
            }
        }

        fun rows(): Map<String, Row> = runBlocking { tables.getValue(ITEM).all() }.associateBy { it.id }

        fun import() = runBlocking { app.import() }
        fun export() = runBlocking { app.export() }

        fun held(): Map<Pair<String, String>, Group> =
            rows().values.flatMap { r -> r.groups.map { (g, v) -> (r.id to g) to v } }.toMap()
    }

    /** Every device exports, every pair meets in full, and every device imports, until an import changes nothing. */
    fun settle(devices: List<Device>) {
        repeat(20) {
            devices.forEach { it.export() }
            for (a in devices) for (b in devices) if (a.name < b.name) syncthing.session(a.name, b.name)
            if (devices.sumOf { it.import().changed } == 0) return
        }
        error("sync did not settle")
    }

    fun assertJoined(devices: List<Device>) {
        for (d in devices) assertEquals(truth, d.held(), "device ${d.name} differs from the join")
    }

    fun close() = opened.forEach { it.close() }
}
