package com.hazia.factotum.data.time

import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.core.habit.dayOf
import com.hazia.factotum.core.time.Amount
import com.hazia.factotum.core.time.SHORTEST_COUNTED
import com.hazia.factotum.core.time.USUAL_LENGTH_SPANS
import com.hazia.factotum.core.time.runsLong
import com.hazia.factotum.core.time.secondsBetween
import com.hazia.factotum.core.time.timerLimit
import com.hazia.factotum.core.time.totalOf
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.settings.PersonalSettings
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.MIDNIGHT
import com.hazia.factotum.data.item.SCHEDULE
import com.hazia.factotum.data.item.STATUS
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.sync.StagedStore
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** One span as read back: [end] is null while it runs; [keptAt] is when a long run was last kept going. */
data class TrackedSpan(
    val id: String,
    val itemId: String,
    val start: LocalDateTime,
    val end: LocalDateTime?,
    val comment: String?,
    val plannedRun: String?,
    val keptAt: LocalDateTime? = null,
)

/** One amount as read back: untimed [seconds] on [itemId]'s personal [day] (SPEC:R102). */
data class TrackedAmount(val id: String, val itemId: String, val day: LocalDate, val seconds: Long)

/** The device's wall clock as a floating local date-time, as every Factotum time is. */
internal fun localNow(): LocalDateTime = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())

/**
 * Tracked time on tasks, habits and activities (ADR 07): timers, several at once, and spans
 * entered or edited by hand, on every owner, and an activity's untimed amounts (SPEC:R102). Totals
 * count each span for the personal day it started on (the personal day boundary) and overlapping
 * spans once, then add the day's amounts; a deleted span or amount, or one whose owner is deleted,
 * does not count.
 */
internal class TimeRepository(
    db: FactotumDatabase,
    private val writes: LocalWrites,
    private val newId: () -> String,
    /** The day boundary and the long-timer limit, read on every call (ADR 09). */
    private val personal: PersonalSettings,
    /** The wall clock as a local date-time: an amount given no day counts on the personal day it falls in. */
    private val now: () -> LocalDateTime = ::localNow,
) {
    private val dao = db.timeDao()
    private val items = db.itemDao()
    private val clock = writes.clock

    /** Starts a timer on [itemId] at [at]; another running timer keeps running. */
    suspend fun start(itemId: String, at: LocalDateTime, plannedRun: String? = null): String = add(itemId, at, null, null, plannedRun)

    /** A span entered by hand. */
    suspend fun logManual(itemId: String, start: LocalDateTime, end: LocalDateTime, comment: String? = null): String {
        require(end > start) { "a span ends after it starts: $start..$end" }
        return add(itemId, start, end, comment, null)
    }

    /** Stops [spanId] at [at]; a span already stopped or deleted is left as it is. */
    suspend fun stop(spanId: String, at: LocalDateTime) = writes.write(mapOf(TIME_SPAN to listOf(spanId))) { store ->
        endRunning(store, listOf(spanId), at, clock.tick())
    }

    /**
     * "End it at the limit": [spanId] ends its own limit after it started, or after it was last kept
     * (owner, 2026-10-02; SPEC:R106).
     */
    suspend fun stopAtLimit(spanId: String) {
        val span = requireNotNull(dao.spans(listOf(spanId)).singleOrNull()) { "no span $spanId" }
        stop(spanId, limitOf(span.toTracked(), span.limit(personal.longRun())))
    }

    /** "Keep it running": the answer to a long-running timer, asked again a full period later (owner, 2026-10-02). */
    suspend fun keep(spanId: String, at: LocalDateTime) = writes.write(mapOf(TIME_SPAN to listOf(spanId))) { store ->
        val row = requireNotNull(store.row(spanId)) { "no span $spanId" }
        require(row.value(END, "ended_at") == null && row.value(GONE, "deleted_at") == null) { "span $spanId is not running" }
        store.put(row.edit(KEPT, clock.tick(), mapOf("kept_at" to seconds(at))))
    }

    /**
     * Changes the parts of a span it is given; one left null stays as it is, so an edit begun before
     * a stop, or before another device's start time or comment arrived, does not undo it. A blank
     * [comment] takes the comment away, and [reopen] is what sets a span running again. Only what
     * differs is written, each part on its own stamp, so an edit here never undoes a deletion made on
     * another device either. A deleted span, or one whose owner is deleted, is not changed (Chronicle).
     * Unlike [logManual], [end] may equal [start]: a timer stopped as it started is such a span.
     */
    suspend fun edit(spanId: String, start: LocalDateTime? = null, end: LocalDateTime? = null, comment: String? = null) {
        change(spanId) { store, row, _ ->
            fun stored(group: String, field: String) = (row.value(group, field) as String?)?.let(LocalDateTime::parse)
            val starts = start?.let { LocalDateTime.parse(seconds(it)) } ?: requireNotNull(stored(START, "started_at"))
            val ends = end ?: stored(END, "ended_at")
            // A comment alone asks nothing of the times, which two devices' edits may have crossed (SPEC:R100).
            require((start == null && end == null) || ends == null || ends >= starts) { "a span ends no earlier than it starts: $starts..$ends" }
            val s = clock.tick()
            var edited = row
            fun set(group: String, field: String, value: Any?) {
                if (row.value(group, field) != value) edited = edited.edit(group, s, mapOf(field to value))
            }
            if (start != null) set(START, "started_at", seconds(start))
            if (end != null) set(END, "ended_at", seconds(end))
            if (comment != null) set(NOTE, "comment", comment.trim().ifEmpty { null })
            store.put(edited)
        }
    }

    /**
     * Sets a stopped span running again, from the start it had: the one way back from a stop, asked for by the person
     * (SPEC:R99). Not on a task that is done or skipped, whose timer the next import would end again (SPEC:R105).
     */
    suspend fun reopen(spanId: String) = change(spanId) { store, row, owner ->
        require(owner.value(STATUS, "status").let { it == null || it == TaskStatus.PENDING.name }) { "the task of span $spanId is finished" }
        if (row.value(END, "ended_at") != null) store.put(row.edit(END, clock.tick(), mapOf("ended_at" to null)))
    }

    /** Runs [write] on [spanId]'s row and its owner's, neither of them deleted. */
    private suspend fun change(spanId: String, write: (StagedStore, Row, owner: Row) -> Unit) {
        val ownerId = requireNotNull(dao.spans(listOf(spanId)).singleOrNull()) { "no span $spanId" }.itemId
        writes.write(mapOf(TIME_SPAN to listOf(spanId), ITEM to listOf(ownerId))) { store ->
            val row = requireNotNull(store.row(spanId))
            require(row.value(GONE, "deleted_at") == null) { "span $spanId is deleted" }
            val owner = requireNotNull(store.row(ownerId))
            require(owner.value(SCHEDULE, "deleted_at") == null) { "span $spanId is on a deleted item" }
            write(store, row, owner)
        }
    }

    /**
     * Adds [seconds] of untimed time to activity [itemId] on [day], or on today's personal day when
     * none is picked ("+1 h 45", SPEC:R102). Kept to the second, as spans are, and no longer than
     * the one day it counts on.
     */
    suspend fun addAmount(itemId: String, seconds: Long, day: LocalDate? = null): String {
        require(seconds > 0) { "an amount is more than nothing: $seconds s" }
        require(seconds <= DAY_SECONDS) { "an amount counts on one day, so it is at most 24 h: $seconds s" }
        val owner = requireNotNull(items.items(listOf(itemId)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no item $itemId" }
        require(owner.kind == ItemKind.ACTIVITY.name) { "time is an activity's: a ${owner.kind} holds no amount" }
        val on = day ?: dayOf(now(), personal.dayStart())
        val id = newId()
        writes.write(mapOf(TIME_AMOUNT to listOf(id))) { store ->
            val s = clock.tick()
            writes.merger.created(store, Row(TIME_AMOUNT, id, mapOf(
                AMOUNT to Group(s, mapOf("item_id" to itemId, "day" to on.toString(), "seconds" to seconds)),
                GONE to Group(s, mapOf("deleted_at" to null)),
            )))
        }
        return id
    }

    /** Deletes amount [amountId]; deleting it again changes nothing. */
    suspend fun deleteAmount(amountId: String) = writes.write(mapOf(TIME_AMOUNT to listOf(amountId))) { store ->
        val row = requireNotNull(store.row(amountId)) { "no amount $amountId" }
        if (row.value(GONE, "deleted_at") == null) {
            val s = clock.tick()
            store.put(row.edit(GONE, s, mapOf("deleted_at" to s.hlc)))
        }
    }

    /** The amounts that count on [day], of [itemId] or of everything: Review's untimed lines. */
    suspend fun amountsOn(day: LocalDate, itemId: String? = null): List<TrackedAmount> =
        dao.countedAmounts(day.toString(), day.toString(), itemId).map { TrackedAmount(it.id, it.itemId, LocalDate.parse(it.day), it.seconds) }

    /** Deletes [spanId]; deleting it again changes nothing. */
    suspend fun delete(spanId: String) = writes.write(mapOf(TIME_SPAN to listOf(spanId))) { store ->
        val row = requireNotNull(store.row(spanId)) { "no span $spanId" }
        if (row.value(GONE, "deleted_at") == null) {
            val s = clock.tick()
            store.put(row.edit(GONE, s, mapOf("deleted_at" to s.hlc)))
        }
    }

    /**
     * Ends at [now] the timers whose task another device finished, or an occurrence of it, or whose
     * owner it deleted: a timer stops when its task is finished (owner, 2026-10-02), here once this
     * device learns of it. Run after each import ([com.hazia.factotum.data.sync.FolderSync]'s `afterImport`).
     */
    suspend fun endFinished(now: LocalDateTime) = writes.write({ mapOf(TIME_SPAN to dao.runningOnFinished()) }) { store, targets ->
        val spans = targets.getValue(TIME_SPAN)
        if (spans.isNotEmpty()) endRunning(store, spans, now, clock.tick())
    }

    /** The timers running now, on owners not yet finished. */
    suspend fun running(): List<TrackedSpan> = dao.running().map { it.toTracked() }

    /** The running timers to ask about at [now]: past their own limit since they started or were last kept (SPEC:R106). */
    suspend fun runningLong(now: LocalDateTime): List<TrackedSpan> {
        val setting = personal.longRun()
        return dao.running().filter { runsLong(it.toSpan(), it.keptAt?.let(LocalDateTime::parse), now, it.limit(setting)) }.map { it.toTracked() }
    }

    /** The spans that count, started on [day] (the personal day), of [itemId] or of everything. */
    suspend fun spansOn(day: LocalDate, itemId: String? = null): List<TrackedSpan> = counted(listOf(day), personal.dayStart(), itemId).map { it.toTracked() }

    /**
     * [days]' total in seconds at [now], of [itemId] or of everything: overlaps once, then the day's
     * amounts, each day added (SPEC:R101). A label has no time total (owner, 2026-10-10).
     */
    suspend fun total(days: List<LocalDate>, now: LocalDateTime, itemId: String? = null): Long {
        if (days.isEmpty()) return 0
        val dayStart = personal.dayStart()
        val amounts = dao.countedAmounts(days.min().toString(), days.max().toString(), itemId).map { it.toAmount() }
        return totalOf(days, counted(days, dayStart, itemId).map { it.toSpan() }, now, dayStart, amounts)
    }

    private suspend fun counted(days: List<LocalDate>, dayStart: LocalTime, itemId: String?): List<TimeSpanEntity> {
        if (days.isEmpty()) return emptyList()
        // A personal day starting after midnight runs into the next date.
        val from = LocalDateTime(days.min(), dayStart).toString()
        val to = LocalDateTime(days.max().plus(1, DateTimeUnit.DAY), dayStart).toString()
        return dao.counted(from, to, itemId)
    }

    private suspend fun add(itemId: String, start: LocalDateTime, end: LocalDateTime?, comment: String?, plannedRun: String?): String {
        val owner = requireNotNull(items.items(listOf(itemId)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no item $itemId" }
        require(owner.kind in OWNERS) { "a ${owner.kind} is not timed" }
        // SPEC:R107, SPEC:R108: worked out once, here, and kept, so every device asks at the same moment.
        val counted = dao.lastCounted(itemId, SHORTEST_COUNTED.inWholeSeconds, USUAL_LENGTH_SPANS).map { it.toSpan().let { s -> secondsBetween(s.start, requireNotNull(s.end)) } }
        val limit = timerLimit(plannedRun, counted, owner.durationMin ?: 0, personal.longRun()).inWholeSeconds
        val id = newId()
        writes.write(mapOf(TIME_SPAN to listOf(id))) { store ->
            val s = clock.tick()
            writes.merger.created(store, Row(TIME_SPAN, id, mapOf(
                START to Group(s, mapOf("item_id" to itemId, "started_at" to seconds(start), "planned_run" to plannedRun, "run_limit" to limit)),
                END to Group(s, mapOf("ended_at" to end?.let(::seconds))),
                GONE to Group(s, mapOf("deleted_at" to null)),
                KEPT to Group(s, mapOf("kept_at" to null)),
                NOTE to Group(s, mapOf("comment" to comment?.trim()?.ifEmpty { null })),
            )))
        }
        return id
    }
}

private val OWNERS = setOf(ItemKind.TASK, ItemKind.HABIT, ItemKind.ACTIVITY).map { it.name }

/** Times are kept to the second. */
private fun seconds(t: LocalDateTime) = LocalDateTime(t.date, LocalTime(t.hour, t.minute, t.second)).toString()

private fun Row.value(group: String, field: String) = groups.getValue(group).values[field]

/** The limit kept on the span, or for a span with none, started by a version before SPEC:R107, the [setting] as it reads now (SPEC:R108). */
private fun TimeSpanEntity.limit(setting: Duration): Duration = runLimit?.seconds ?: setting

/** When a long run reaches its [limit]: that long after it started, or after it was last kept. */
internal fun limitOf(span: TrackedSpan, limit: Duration): LocalDateTime =
    maxOf(span.start, span.keptAt ?: span.start).toInstant(TimeZone.UTC).plus(limit).toLocalDateTime(TimeZone.UTC)

/**
 * Ends each of [spanIds] that still runs, at [at] or at its start if that is later, in a write
 * under way: a timer stops when its task is finished or its owner deleted (owner, 2026-10-02).
 * With [occurrence], only a timer started on or before that occurrence's date stops: resolving a
 * past occurrence of a repeating task leaves today's timer running.
 */
internal fun endRunning(store: StagedStore, spanIds: List<String>, at: LocalDateTime, s: Stamp, occurrence: LocalDate? = null) {
    for (id in spanIds) {
        val row = store.row(id) ?: continue
        if (row.value(END, "ended_at") != null || row.value(GONE, "deleted_at") != null) continue
        val started = LocalDateTime.parse(row.value(START, "started_at") as String)
        if (occurrence != null && started.date > occurrence) continue
        store.put(row.edit(END, s, mapOf("ended_at" to maxOf(started, LocalDateTime.parse(seconds(at))).toString())))
    }
}

internal fun TimeAmountEntity.toAmount() = Amount(LocalDate.parse(day), seconds)

private fun TimeSpanEntity.toTracked() =
    TrackedSpan(id, itemId, LocalDateTime.parse(startedAt), endedAt?.let(LocalDateTime::parse), comment, plannedRun, keptAt?.let(LocalDateTime::parse))
