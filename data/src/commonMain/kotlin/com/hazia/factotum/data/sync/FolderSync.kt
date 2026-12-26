package com.hazia.factotum.data.sync

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import com.hazia.factotum.core.sync.HybridClock
import com.hazia.factotum.core.sync.Merger
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.SCHEMA_VERSION
import com.hazia.factotum.data.isConstraintViolation
import com.hazia.factotum.data.item.ASK_GROUPS
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.item.ROUTINE_STEP
import com.hazia.factotum.data.item.arrivingStepHabits
import com.hazia.factotum.data.item.bridgeLegacyIfs
import com.hazia.factotum.data.item.legacyStepTargets
import com.hazia.factotum.data.page.KEEP_LOSER_GROUPS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What one import did: rows and purges it changed, and folder lines it skipped: unreadable, for a
 * table this version lacks (read again once the synced tables change), refused by a table's rules,
 * or naming a purged parent.
 */
data class ImportReport(val changed: Int, val skipped: Int)

/** What a backup restore's merge did (SPEC:R219): rows and purges changed, lines skipped, and lines left out per table this version lacks. */
data class RestoreMerge(val changed: Int, val skipped: Int, val leftOut: Map<String, Int>)

/**
 * ADR 13's device-log+copies over ADR 01's merge. This device writes only `devices/<device>/`:
 * log segments it appends to, and every [snapshotEvery] segments a snapshot of its whole state
 * that replaces them. It reads every other device's files from where it last stopped, and merges
 * then deletes any `.sync-conflict-` copy, wherever it is.
 *
 * Import and export are serialised: neither runs while the other does.
 */
internal class FolderSync(
    private val db: FactotumDatabase,
    private val folder: SyncFolder,
    private val device: String,
    private val clock: HybridClock,
    private val tables: Map<String, RowTable>,
    private val segmentBytes: Int = 16 * 1024,
    private val snapshotEvery: Int = 64,
    /** This version's schema (SPEC:R41): a new one reads every file again, as a new table set does. */
    private val schemaVersion: Int = SCHEMA_VERSION,
    /**
     * Runs after every import, inside the import's lock: rules that follow from what peers wrote. It
     * runs whether or not this import changed anything, so a step a crash cut short is done next time.
     */
    private val afterImport: suspend () -> Unit = {},
) {
    /** The purges taken back since the import or restore began. */
    private val undone = mutableSetOf<String>()
    private val dao = db.syncDao()
    private val merger = Merger(clock, ASK_GROUPS, KEEP_LOSER_GROUPS)
    private val lock = Mutex()

    /**
     * Reads what peers wrote since the last import. When it takes back a purge (a row edited after
     * it, ADR 01), the rows under that row, which the purge took here through the foreign keys, are
     * in files already read: every file, this device's own too, is read again from its start, which
     * the merge takes without change for what it already holds.
     *
     * That read can take back another purge, such as a sub-page's once its page is back, and the
     * lines it passed under that one before were dropped (SPEC:R28): so it reads again until a read
     * takes back no purge the reads before it had not. Ids count, not whether any was taken back: a
     * device's own purge line, read again, takes its purge back again on every read. The lines that
     * wait for a parent are retried only once the files take back nothing new, and a purge one of
     * them takes back reads every file again too.
     *
     * The merge that takes a purge back also forgets, in its own transaction, which tables the last
     * read knew ([apply]), and a read writes them again only when it took back no purge but those in
     * [readFiles]' `seen`: so the read again is owed in the database, not in this object, and a data
     * layer built anew, or an app killed before or during that read, still does it (SPEC:R28).
     */
    suspend fun import(): ImportReport = lock.withLock {
        undone.clear()
        var seen = emptySet<String>()
        var report = readFiles(seen)
        while (true) {
            if (seen.containsAll(undone)) {
                report += retryWaiting()
                if (seen.containsAll(undone)) break
            }
            seen = undone.toSet()
            report += readFiles(seen)
        }
        report.also { afterImport() }
    }

    /**
     * Whether this device must take a new id (SPEC:R37): an import found a conflict copy in its own
     * folder, so another device writes under the same one. It stays owed, across restarts, until the
     * device runs under another id, whose first export pays it off. The shell asks at start and after
     * each import (on Windows, `syncPass`).
     */
    suspend fun newIdOwed(): Boolean = lock.withLock { dao.idOwedBy() == device }

    /** Reads the folder's files from where the last read stopped; [seen] are the purges this import took back before it. */
    private suspend fun readFiles(seen: Set<String>): ImportReport {
        val tableKey = tables.keys.sorted().joinToString(",") + ";schema $schemaVersion"
        val known = dao.knownTables()
        // A table added or removed, or a new schema, since the last import: every file is read again
        // from its start, so a group an older version read past (an item's picture) is applied now.
        if (known != tableKey) dao.clearReads()
        // A database's first import reads this device's own files too (SPEC:R34), so one made anew
        // under an id that already wrote, after a recovery or a lost file, gets back what it wrote,
        // settings included, even with no peer. The tables are marked known only once the read is
        // done, so a first import stopped part way, or a run that never reached one, reads them again.
        // A purge taken back forgets them too, for the same read (SPEC:R28).
        val own = known == null
        val held = dao.reads().associateBy { it.path }
        val present = mutableListOf<String>()
        var report = ImportReport(0, 0)
        for (owner in folder.list(FolderLayout.DEVICES)) {
            val dir = FolderLayout.dir(owner)
            val names = if (owner == device) folder.listOwn(dir) else folder.list(dir)
            // A clash in this device's own files means another device writes under the same id: the
            // winning side of the clash is then not this device's writing, so read all of it.
            val shared = owner == device && names.any(FolderLayout::isConflictCopy)
            // The new id this owes (SPEC:R37) is held before any copy is deleted: stopped in between,
            // the copy is still there and is found again.
            if (shared) dao.oweNewId(IdOwedEntity(device = device))
            for (name in names) {
                val path = "$dir/$name"
                val copy = FolderLayout.isConflictCopy(name)
                val data = FolderLayout.segmentSeq(name) != null || FolderLayout.snapshotSeq(name) != null
                if (copy || (data && shared)) {
                    report += merge(completeLines(folder.read(path) ?: continue, 0), path = null)
                    if (copy) folder.delete(path)
                } else if (data && (owner != device || own)) {
                    present += path
                    val read = held[path]
                    val from = read?.readBytes ?: 0
                    // Unchanged since the last read: a peer's snapshot is read once, not on every import.
                    if (folder.size(path) == from) continue
                    val bytes = folder.read(path) ?: continue
                    // Shorter than what was read, or no longer starting with it: rewritten under us (a torn
                    // SAF write, or a folder emptied by hand and written again under an old name); read it
                    // again from its start.
                    val head = if (from in 1..bytes.size) headHash(bytes, from.toInt()) else null
                    val start = if (head != null && head == read?.readHash) from.toInt() else 0
                    report += merge(completeLines(bytes, start), path, own = owner == device, file = bytes, from = start, fromHash = head.takeIf { start > 0 } ?: headHash(bytes, 0))
                }
            }
        }
        // Positions in files no longer in the folder are forgotten, a chunk at a time: one list of
        // every file read would pass the 999 variables SQLite allows on Android 11.
        (dao.reads().map { it.path } - present.toSet()).chunked(StagedStore.CHUNK).forEach { dao.forgetReads(it) }
        // Not after a read that took back a purge it had not seen: the read that owes is still to come.
        if (known != tableKey && seen.containsAll(undone)) dao.saveKnownTables(KnownTablesEntity(names = tableKey))
        return report
    }

    /**
     * Merges [lines] in transactions of at most [MERGE_LINES], each one also saving the clock and,
     * for a file read by position, how far into [path] it got. A crash between two only means the
     * rest is read again, and the merge takes a version it already has without change.
     *
     * Sync gives no order between files, so a line can name a parent that is not here yet: it
     * waits for it ([retryWaiting]). One whose parent was purged will never apply, and is dropped.
     */
    private suspend fun merge(
        lines: List<Line>,
        path: String?,
        own: Boolean = false,
        file: ByteArray = ByteArray(0),
        from: Int = 0,
        fromHash: Long = headHash(file, 0),
    ): ImportReport {
        var report = ImportReport(0, 0)
        // The hash of the bytes read so far, carried on from [from] chunk by chunk.
        var hash = fromHash
        var hashed = from
        for (chunk in lines.chunked(MERGE_LINES)) {
            val readable = chunk.mapNotNull { line -> readable(line.text)?.let { line.text to it } }
            val position = path?.let {
                val end = chunk.last().end
                hash = headHash(file, end, from = hashed, seed = hash)
                hashed = end
                ReadEntity(it, end.toLong(), hash)
            }
            val sorted = sortByParents(readable)
            val done = applyAll(sorted.ready, position, waiting = sorted.waiting, own = own)
            report += ImportReport(done.changed, chunk.size - readable.size + sorted.dropped.size + done.dropped)
        }
        return report
    }

    /** Lines whose parents are all here or among [lines], lines still waiting for one, and lines whose parent was purged. */
    private class ByParents(val ready: List<Pair<String, Record>>, val waiting: List<String>, val dropped: List<String>)

    /** Sorts [lines] by whether their parents are here, or among the lines themselves when they are about to go in [together]. */
    private suspend fun sortByParents(lines: List<Pair<String, Record>>, together: Boolean = true): ByParents {
        val parentsOf = lines.associate { (text, r) -> text to (if (r is RowRecord) tables.getValue(r.row.table).parents(r.row) else emptyList()) }
        val inBatch = if (together) lines.mapNotNull { (it.second as? RowRecord)?.row?.id }.toSet() else emptySet()
        val wanted = parentsOf.values.flatten().filter { it.second !in inBatch }.distinct()
        val here = wanted.groupBy({ it.first }, { it.second })
            .flatMap { (t, ids) -> ids.chunked(StagedStore.CHUNK).flatMap { tables.getValue(t).load(it) } }
            .map { it.id }.toSet()
        val missing = wanted.map { it.second }.filter { it !in here }
        val purged = missing.chunked(StagedStore.CHUNK).flatMap { dao.purges(it) }.map { it.id }.toSet()
        val ready = mutableListOf<Pair<String, Record>>()
        val waiting = mutableListOf<String>()
        val dropped = mutableListOf<String>()
        for (line in lines) {
            val absent = parentsOf.getValue(line.first).map { it.second }.filter { it !in inBatch && it !in here }
            when {
                absent.isEmpty() -> ready += line
                absent.any { it in purged } -> dropped += line.first
                else -> waiting += line.first
            }
        }
        return ByParents(ready, waiting, dropped)
    }

    /**
     * One transaction: merges [records], then saves [position], the [waiting] lines and the clock.
     * [own] marks records from this device's own files, read at a first import (SPEC:R34).
     */
    private suspend fun apply(records: List<Record>, position: ReadEntity?, waiting: List<String> = emptyList(), own: Boolean = false): Int {
        val rows = records.filterIsInstance<RowRecord>().map { it.row }
        val purges = mutableMapOf<String, Stamp>()
        // A row deleted forever twice in one read keeps the later delete (SPEC:R27): an edit between the two is gone.
        for (p in records.filterIsInstance<PurgeRecord>()) purges[p.id] = maxOf(p.stamp, purges[p.id] ?: p.stamp)
        return db.useWriterConnection { connection ->
            connection.immediateTransaction {
                // A habit's `if` from a version before 32 moves its step rows (SPEC:R221).
                val steps = db.itemDao().legacyStepTargets(rows)
                val habits = arrivingStepHabits(rows)
                val byTable = rows.groupBy({ it.table }, { it.id }).let { m ->
                    m + (ROUTINE_STEP to (m[ROUTINE_STEP].orEmpty() + steps).distinct()) + (ITEM to (m[ITEM].orEmpty() + habits).distinct())
                }
                val store = StagedStore.load(dao, tables, byTable, purges.keys)
                merger.import(store, rows, purges, own)
                bridgeLegacyIfs(store, rows, steps)
                store.flush(dao, tables)
                position?.let { dao.putRead(it) }
                dao.wait(waiting.map { WaitingEntity(line = it) })
                dao.saveClock(clock)
                // A purge taken back owes a read of every file, this device's own too (SPEC:R28): kept
                // with the merge that took it back, so no rebuild or kill after the commit loses it.
                if (store.undone.isNotEmpty()) dao.forgetKnownTables()
                undone += store.undone
                store.changed.size
            }
        }
    }

    /** What [applyAll] did: rows changed, lines that now wait, and lines dropped. */
    private class Applied(val changed: Int, val waiting: List<String>, val dropped: Int)

    /** Applies [ready] in one transaction with [position] and the [waiting] lines, or line by line when a constraint refuses it. */
    private suspend fun applyAll(ready: List<Pair<String, Record>>, position: ReadEntity?, waiting: List<String>, own: Boolean = false): Applied = try {
        Applied(apply(ready.map { it.second }, position, waiting, own), waiting, 0)
    } catch (e: Exception) {
        if (!isConstraintViolation(e)) throw e
        // A backstop: some line was refused although its parents seemed here. Apply the lines one by
        // one, and the refused ones again while that lets one in, since a line can come before its
        // parent. One still refused waits when a parent is not here (it may be another refused line,
        // or wait itself); with every parent here it breaks its table's rules, and is dropped.
        var changed = 0
        var refused = ready
        while (refused.isNotEmpty()) {
            val again = refused.filter { line -> applyOne(line.second, own)?.let { changed += it } == null }
            if (again.size == refused.size) break
            refused = again
        }
        val left = sortByParents(refused, together = false)
        changed += apply(emptyList(), position, waiting + left.waiting)
        Applied(changed, waiting + left.waiting, left.dropped.size + left.ready.size)
    }

    /** Merges one [record] in its own transaction; null when a constraint refuses it. */
    private suspend fun applyOne(record: Record, own: Boolean = false): Int? = try {
        apply(listOf(record), position = null, own = own)
    } catch (e: Exception) {
        if (!isConstraintViolation(e)) throw e
        null
    }

    /**
     * Applies the waiting lines whose parents have arrived, until a pass lets none go. A line that can
     * no longer be read, whose parent was purged, or that a rule refuses, stops waiting; one refused
     * because its parent still waits goes on waiting with it.
     */
    private suspend fun retryWaiting(): ImportReport {
        var report = ImportReport(0, 0)
        while (true) {
            val held = dao.waiting()
            val readable = held.mapNotNull { w -> readable(w.line)?.let { w.line to it } }
            val sorted = sortByParents(readable)
            val waiting = sorted.waiting.toMutableSet()
            report += ImportReport(0, held.size - readable.size + sorted.dropped.size)
            for (ready in sorted.ready.chunked(MERGE_LINES)) {
                val done = applyAll(ready, position = null, waiting = emptyList())
                waiting += done.waiting
                report += ImportReport(done.changed, done.dropped)
            }
            val gone = held.filter { it.line !in waiting }
            if (gone.isEmpty()) break
            gone.forEach { dao.stopWaiting(it.n) }
        }
        return report
    }

    /** A record this version can apply, or null: unreadable, or not a row of any table it has. */
    private fun readable(line: String): Record? {
        val record = try {
            RecordCodec.decode(line)
        } catch (_: IllegalArgumentException) {
            return null
        }
        return record.takeIf { it !is RowRecord || tables[it.row.table]?.fits(it.row) == true }
    }

    /**
     * Appends every row and purge in the outbox to this device's log, then compacts it if due. The
     * first export under a new id (SPEC:R37) instead writes a snapshot of everything it holds.
     */
    suspend fun export(): Unit = lock.withLock {
        if (dao.idOwedBy()?.let { it != device } == true) return publishAllUnderNewId()
        val pending = dao.outbox()
        if (pending.isEmpty()) return
        val dir = FolderLayout.dir(device)
        val names = folder.listOwn(dir)
        names.filter { it.startsWith(TEMP_PREFIX) }.forEach { folder.delete("$dir/$it") }
        val segments = names.mapNotNull(FolderLayout::segmentSeq).sorted()
        val snapshots = names.mapNotNull(FolderLayout::snapshotSeq)

        // With none of its files in the folder, a folder emptied by hand goes on past every name this id wrote:
        // a peer on an older version, which read an old log-000000 part way, would read a new one of that name on
        // from the same byte. A first export still starts at 0, so two devices under one id clash at once (SPEC:R37).
        val first = segments.lastOrNull() ?: snapshots.maxOrNull()?.plus(1) ?: dao.written(device)?.plus(1) ?: 0
        var seq = first
        val segment = mutableListOf(folder.read(FolderLayout.segment(device, seq)) ?: ByteArray(0))
        var size = segment.single().size
        for (line in encode(pending)) {
            if (size > 0 && size + line.size > segmentBytes) {
                folder.replace(FolderLayout.segment(device, seq++), concat(segment))
                segment.clear()
                size = 0
            }
            segment += line
            size += line.size
        }
        folder.replace(FolderLayout.segment(device, seq), concat(segment))
        wrote(seq)
        // Only once the lines are in the folder: a crash before here exports them again, harmlessly.
        dao.clearOutbox(upTo = pending.maxOf { it.n })

        val held = segments.toSet() + (first..seq)
        if (held.size >= snapshotEvery) {
            // A name no snapshot here had: after a crash mid-compaction the old snapshot can hold [seq], and a
            // peer that read it would take the new one, larger, for the old one grown and read on mid-file (SPEC:R35).
            val name = maxOf(seq, (snapshots.maxOrNull() ?: -1) + 1)
            folder.replace(FolderLayout.snapshot(device, name), snapshotOfEverything())
            wrote(name)
            held.forEach { folder.delete(FolderLayout.segment(device, it)) }
            snapshots.forEach { folder.delete(FolderLayout.snapshot(device, it)) }
        }
    }

    /**
     * What this device wrote under its old id is in no file another device reads: the clone's writing
     * won the clash, and the copy is gone. So the new folder starts with a snapshot of everything held,
     * the outbox included; only then is the debt paid off. A line written meanwhile stays queued and is
     * exported again, harmlessly.
     */
    private suspend fun publishAllUnderNewId() {
        val dir = FolderLayout.dir(device)
        val names = folder.listOwn(dir)
        names.filter { it.startsWith(TEMP_PREFIX) }.forEach { folder.delete("$dir/$it") }
        val seq = (names.mapNotNull(FolderLayout::segmentSeq) + names.mapNotNull(FolderLayout::snapshotSeq)).maxOrNull()?.plus(1) ?: 0
        val upTo = dao.outbox().maxOfOrNull { it.n }
        folder.replace(FolderLayout.snapshot(device, seq), snapshotOfEverything())
        wrote(seq)
        upTo?.let { dao.clearOutbox(it) }
        dao.clearIdOwed()
    }

    /** Raises the highest file number this id wrote to [seq]; a folder emptied in part never lowers it. */
    private suspend fun wrote(seq: Long) {
        dao.putWritten(WrittenEntity(device, maxOf(seq, dao.written(device) ?: seq)))
    }

    /** One line per id: its row if a table holds it, else its purge. An id can be queued with and without its table. */
    private suspend fun encode(pending: List<OutboxEntity>): List<ByteArray> {
        val ids = pending.map { it.id }.distinct()
        val purges = ids.chunked(StagedStore.CHUNK).flatMap { dao.purges(it) }.associate { it.id to it.stamp() }
        val rows = pending.mapNotNull { e -> e.table?.takeIf { it in tables }?.let { it to e.id } }
            .groupBy({ it.first }, { it.second })
            .flatMap { (t, tableIds) -> tableIds.distinct().chunked(StagedStore.CHUNK).flatMap { tables.getValue(t).load(it) } }
            .associateBy { it.id }
        return ids.mapNotNull { id -> rows[id]?.let { RowRecord(it) } ?: purges[id]?.let { PurgeRecord(id, it) } }.map(::line)
    }

    private suspend fun snapshotOfEverything(): ByteArray = concat(everything().map(::line))

    /** Every row of every synced table with its stamps, and every purge (SPEC:R27): a snapshot's lines, and a backup's (SPEC:R217). */
    private suspend fun everything(): List<Record> {
        val records = mutableListOf<Record>()
        tables.values.forEach { t -> t.all().forEach { records += RowRecord(it) } }
        dao.purges().forEach { records += PurgeRecord(it.id, it.stamp()) }
        return records
    }

    /** [everything] as record lines, for a backup (SPEC:R217); read under the lock, so no import is half applied. */
    suspend fun records(): List<String> = lock.withLock { everything().map(RecordCodec::encode) }

    /**
     * Merges a backup's record [lines] into what this device holds, as an import merges a peer's
     * (SPEC:R219): under their stamps, so a newer edit stays and a later purge holds (SPEC:R27). The
     * merged rows reach the outbox, as an import's do, and the after-import rules run. Lines of a
     * table this version lacks are left out and counted by table in [RestoreMerge.leftOut]. A backup
     * this device made is read as its own folder files are ([own], SPEC:R34): a version there no newer
     * than the one held is its own past, so it asks nothing and moves no base.
     */
    suspend fun restore(lines: List<String>, own: Boolean = false): RestoreMerge = lock.withLock {
        val leftOut = mutableMapOf<String, Int>()
        for (text in lines) {
            val record = try { RecordCodec.decode(text) } catch (_: IllegalArgumentException) { continue }
            if (record is RowRecord && record.row.table !in tables) leftOut.merge(record.row.table, 1, Int::plus)
        }
        undone.clear()
        var at = 0
        // A backup row edited after a purge here takes it back (SPEC:R28): the rows under it are in
        // folder files already read, so the merge that took it back owes the next import a read of
        // every file from its start, this device's own too ([apply]).
        val report = merge(lines.map { text -> Line(text, ++at) }, path = null, own = own) + retryWaiting()
        afterImport()
        RestoreMerge(report.changed, report.skipped, leftOut)
    }

    private fun line(record: Record) = (RecordCodec.encode(record) + "\n").encodeToByteArray()

    private companion object {
        const val MERGE_LINES = 2_000
    }
}

private operator fun ImportReport.plus(other: ImportReport) = ImportReport(changed + other.changed, skipped + other.skipped)

private fun concat(parts: List<ByteArray>): ByteArray {
    val out = ByteArray(parts.sumOf { it.size })
    var at = 0
    for (p in parts) {
        p.copyInto(out, at)
        at += p.size
    }
    return out
}

/**
 * FNV-1a, 64 bits, of [bytes] from [from] up to [until], carried on from [seed]: what a read position
 * holds of the bytes before it. Not cryptographic; it tells a file rewritten under its name from one grown.
 */
internal fun headHash(bytes: ByteArray, until: Int, from: Int = 0, seed: Long = FNV_OFFSET): Long {
    var h = seed
    for (i in from until until) h = (h xor (bytes[i].toLong() and 0xff)) * FNV_PRIME
    return h
}

private const val FNV_OFFSET = -0x340d631b7bdddcdbL
private const val FNV_PRIME = 0x100000001b3L

/** A line of a folder file, and the byte offset just past its newline. */
internal data class Line(val text: String, val end: Int)

/**
 * The newline-terminated lines of [bytes] from [from]. A last line with no newline yet is still
 * being written (or was torn), so it is left for a later read.
 */
internal fun completeLines(bytes: ByteArray, from: Int): List<Line> {
    val lines = mutableListOf<Line>()
    var start = from
    for (i in from until bytes.size) {
        if (bytes[i] != '\n'.code.toByte()) continue
        if (i > start) lines += Line(bytes.decodeToString(start, i), i + 1)
        start = i + 1
    }
    return lines
}

/**
 * Runs [action] once [touches] has been quiet for [quietMillis], so a burst of writes makes one export
 * (SPEC:R36, requirement 2). The exports that start elsewhere close a sync pass: the phone's (SPEC:R45) and Windows' (SPEC:R205).
 * Nothing calls it yet. An export here can come due between a restore and the next import, and its snapshot
 * would replace the files the read again needs: the caller must import first while one is owed (SPEC:R28).
 */
@OptIn(FlowPreview::class)
internal fun CoroutineScope.exportAfterQuiet(touches: Flow<Unit>, quietMillis: Long, action: suspend () -> Unit): Job =
    launch { touches.debounce(quietMillis).collect { action() } }
