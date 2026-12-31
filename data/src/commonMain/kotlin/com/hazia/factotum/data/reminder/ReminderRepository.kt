package com.hazia.factotum.data.reminder

import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.settings.PersonalSettings
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.SCHEDULE
import com.hazia.factotum.data.item.STATUS
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.item.itemRow
import com.hazia.factotum.data.item.dtstartOf
import com.hazia.factotum.data.item.HabitRef
import com.hazia.factotum.data.item.MIDNIGHT
import com.hazia.factotum.data.item.CompletionEntity
import com.hazia.factotum.data.item.completionsBy
import com.hazia.factotum.data.item.HabitState
import com.hazia.factotum.data.item.habitStates
import com.hazia.factotum.data.item.OccurrenceEditEntity
import com.hazia.factotum.data.item.toEdit
import com.hazia.factotum.data.item.recurrenceValues
import com.hazia.factotum.data.item.schedule
import com.hazia.factotum.data.item.taskTree
import com.hazia.factotum.data.page.pageOfRowTask
import com.hazia.factotum.data.sync.readChunked
import com.hazia.factotum.core.recurrence.Occurrence
import com.hazia.factotum.core.recurrence.OccurrenceEdit
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.OccurrenceRecords
import com.hazia.factotum.core.recurrence.Series
import com.hazia.factotum.core.recurrence.occurrences
import com.hazia.factotum.core.recurrence.inForceOn
import com.hazia.factotum.core.recurrence.timed
import com.hazia.factotum.core.habit.dayOf
import com.hazia.factotum.core.plan.TimeBlock
import com.hazia.factotum.core.plan.blockOf
import com.hazia.factotum.core.plan.blockOrder
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

/**
 * Reminders (ADR 03): rows hung off an item, at an offset from its start. A standalone reminder
 * ("take pills at 08:00") is an item of kind REMINDER with one reminder at offset 0. Writes go
 * through [writes]; [newId] makes row ids (ULIDs).
 */
internal class ReminderRepository(
    db: FactotumDatabase,
    private val writes: LocalWrites,
    private val newId: () -> String,
    private val personal: PersonalSettings,
) {
    private val dao = db.reminderDao()
    private val items = db.itemDao()
    private val readings = db.trackerDao()
    private val sync = db.syncDao()
    private val clock = writes.clock

    /**
     * A standalone reminder: an item of kind REMINDER, firing at [date] [at] and as [recurrence] repeats. With no [alert]
     * it is of the kind the setting `default_alert_kind` gives (SPEC:R53). Returns the item's id.
     */
    suspend fun createStandalone(text: String, date: LocalDate, at: LocalTime, alert: Alert? = null, recurrence: Recurrence? = null): String {
        val itemId = newId()
        val reminderId = newId()
        val alerts = alert ?: newAlert()
        val snooze = personal.snoozeLength()
        val upcoming = newUpcoming(alerts.kind)
        writes.write(mapOf(ITEM to listOf(itemId), REMINDER to listOf(reminderId))) { store ->
            val s = clock.tick()
            writes.merger.created(store, itemRow(itemId, s, ItemKind.REMINDER, text, null, schedule(date, at, null, null, null) + recurrenceValues(recurrence), TaskStatus.PENDING, 0, null))
            writes.merger.created(store, reminderRow(reminderId, itemId, 0, null, alerts, snooze, upcoming))
        }
        return itemId
    }

    /** How a new reminder alerts when nothing says: as the kind `default_alert_kind` gives (SPEC:R53). */
    private suspend fun newAlert() = Alert(kind = personal.alertKind())

    /** A new reminder's upcoming notice (SPEC:R225): on for an ALARM, at the PERSONAL settings' lead and loudness, kept apart until asked. */
    private suspend fun newUpcoming(kind: AlertKind) =
        Upcoming(on = kind == AlertKind.ALARM, leadMin = personal.upcomingLead(), loudness = personal.upcomingLoudness())

    /**
     * A reminder [offsetMinutes] from [itemId]'s start (negative is before). [anchor] is the time of
     * day used when the item has no start time. An item with no start date, or a deleted one, is
     * refused: its reminder could never fire. It alerts as [alert] says, else as the kind the setting
     * `default_alert_kind` gives (SPEC:R53), and snoozes [snoozeMinutes], else the PERSONAL setting's length (SPEC:R226).
     */
    suspend fun add(itemId: String, offsetMinutes: Long, anchor: LocalTime? = null, alert: Alert? = null, snoozeMinutes: Long? = null): String {
        val id = newId()
        val alerts = alert ?: newAlert()
        val snooze = snoozeMinutes ?: personal.snoozeLength()
        val upcoming = newUpcoming(alerts.kind)
        writes.write({
            val item = requireNotNull(items.items(listOf(itemId)).singleOrNull()) { "no item $itemId" }
            require(item.startDate != null && item.deletedAt == null) { "item $itemId has no start date or is deleted, so a reminder on it could never fire" }
            mapOf(REMINDER to listOf(id))
        }) { store, _ ->
            writes.merger.created(store, reminderRow(id, itemId, offsetMinutes, anchor, alerts, snooze, upcoming))
        }
        return id
    }

    /** [id]'s upcoming notice (SPEC:R225): its own, or what a reminder from before the group reads. */
    suspend fun upcomingOf(id: String): Upcoming? = dao.reminders(listOf(id)).singleOrNull()?.upcoming()

    /**
     * Sets [id]'s upcoming notice (SPEC:R225); a reminder from before the group gains it. A lead outside 5
     * minutes to 24 hours is refused where every reminder row is read, so here as on a peer.
     */
    suspend fun setUpcoming(id: String, upcoming: Upcoming) = writeUpcoming(listOf(id)) { e -> upcoming to e.upcomingSilenced }

    /**
     * "Skip this alarm" on a notice kept apart (SPEC:R225): [id]'s [firing] does not ring, on any device; its
     * occurrence stays due and its other firings ring. Named as a snooze names its firing (SPEC:R57).
     */
    suspend fun silence(id: String, firing: LocalDateTime) = writeUpcoming(listOf(id)) { e -> e.upcoming() to firing.toString() }

    /**
     * Whether adding a reminder left [itemId] with two or more whose notice is on, so the app asks whether
     * their notices merge (SPEC:R225).
     */
    suspend fun asksMerge(itemId: String): Boolean = dao.remindersOf(itemId).count { it.upcoming().on } >= 2

    /** The answer to "Merge their upcoming notices?", written to each of [itemId]'s reminders with its notice on, in one change (SPEC:R225). */
    suspend fun setMerge(itemId: String, merge: Boolean) {
        val on = dao.remindersOf(itemId).filter { it.upcoming().on }.map { it.id }
        writeUpcoming(on) { e -> e.upcoming().copy(merge = merge) to e.upcomingSilenced }
    }

    /** Writes the `upcoming` group of each of [ids] in one change, as [change] makes it from the reminder's row: its notice and the firing it silences. */
    private suspend fun writeUpcoming(ids: List<String>, change: (ReminderEntity) -> Pair<Upcoming, String?>) {
        if (ids.isEmpty()) return
        writes.write(mapOf(REMINDER to ids)) { store ->
            val s = clock.tick()
            for (id in ids) {
                val row = requireNotNull(store.row(id)) { "no reminder $id" }
                val (u, silenced) = change(row.toReminderEntity())
                store.put(row.set(UPCOMING, s, upcomingValues(u, silenced)))
            }
        }
    }

    /** How long [id] snoozes (SPEC:R226): its own length, or the default for a reminder from before lengths. */
    suspend fun snoozeOf(id: String): Long = dao.reminders(listOf(id)).singleOrNull()?.snoozeMin ?: DEFAULT_SNOOZE_MINUTES

    /**
     * Sets how long [id] snoozes (SPEC:R226); a reminder from before lengths gains the group. A length
     * outside 1 to 120 minutes is refused where every reminder row is read, so here as on a peer.
     */
    suspend fun setSnooze(id: String, minutes: Long) {
        writes.write(mapOf(REMINDER to listOf(id))) { store ->
            store.put(requireNotNull(store.row(id)) { "no reminder $id" }.set(SNOOZE, clock.tick(), mapOf("snooze_min" to minutes)))
        }
    }

    /**
     * Sets [r]'s timing, kind and snooze length in one change, as the item page saves it; its other
     * alert settings stay. A deleted reminder is refused: its page has closed on it.
     */
    suspend fun update(r: ItemReminder) {
        writes.write({
            require(dao.reminders(listOf(r.id)).singleOrNull()?.deletedAt == null) { "reminder ${r.id} is gone" }
            mapOf(REMINDER to listOf(r.id))
        }) { store, _ ->
            val s = clock.tick()
            val row = requireNotNull(store.row(r.id)) { "no reminder ${r.id}" }
                .edit(ALERT, s, mapOf("offset_min" to r.offsetMin, "anchor_time" to r.anchor?.toString(), "alert_kind" to r.kind.name))
            store.put(row.set(SNOOZE, s, mapOf("snooze_min" to r.snoozeMin)))
        }
    }

    /** Brings back [id] deleted from its page, as Undo does; its item must still be live. */
    suspend fun restore(id: String) = writes.write({
        val itemId = requireNotNull(dao.reminders(listOf(id)).singleOrNull()) { "no reminder $id" }.itemId
        require(items.items(listOf(itemId)).singleOrNull()?.deletedAt == null) { "item $itemId is in the Trash" }
        mapOf(REMINDER to listOf(id))
    }) { store, _ ->
        store.put(requireNotNull(store.row(id)).edit(ALERT, clock.tick(), mapOf("deleted_at" to null)))
    }

    /**
     * Brings back, for each live standalone reminder left with no live reminder, the one removed last
     * (SPEC:R59): two devices each removed one of its last two, each leaving one. Every device picks the
     * same one, so they agree. Run after each import.
     */
    suspend fun settleStandalones() {
        val back = dao.removedOfBareStandalones().groupBy { it.itemId }.values
            .map { removed -> removed.maxWith(compareBy({ it.deletedAt }, { it.id })).id }
        if (back.isEmpty()) return
        writes.write(mapOf(REMINDER to back)) { store ->
            val s = clock.tick()
            for (id in back) store.put(requireNotNull(store.row(id)).edit(ALERT, s, mapOf("deleted_at" to null)))
        }
    }

    /** [itemId]'s live reminders, as its page lists them: soonest first, then in the order they were made. */
    suspend fun of(itemId: String): List<ItemReminder> = dao.remindersOf(itemId)
        .map { ItemReminder(it.id, it.offsetMin, it.anchorTime?.let(LocalTime::parse), AlertKind.valueOf(it.alertKind), it.snoozeMin ?: DEFAULT_SNOOZE_MINUTES) }
        .sortedBy { it.offsetMin }

    suspend fun retime(id: String, offsetMinutes: Long, anchor: LocalTime? = null) =
        writes.edit(REMINDER, id, ALERT) { mapOf("offset_min" to offsetMinutes, "anchor_time" to anchor?.toString()) }

    suspend fun setAlert(id: String, alert: Alert) = writes.edit(REMINDER, id, ALERT) { alertValues(alert) }

    /**
     * Snoozes the [firing] of [id] that just rang until [until]. The snooze syncs, leaves the item's
     * schedule as it is (ADR 03), and holds only for that firing: once the item or the reminder is
     * retimed, the reminder fires at its new time.
     */
    suspend fun snooze(id: String, firing: LocalDateTime, until: LocalDateTime) =
        writes.edit(REMINDER, id, STATUS) { mapOf("snoozed_until" to until.toString(), "snoozed_from" to firing.toString()) }

    /**
     * Deletes [id]; a standalone reminder's item goes with its last reminder, or it would sit unseen, never
     * firing. With [keepItem], as an item page removes one, that last reminder is refused instead (SPEC:R250).
     */
    suspend fun delete(id: String, keepItem: Boolean = false) = writes.write({
        val itemId = requireNotNull(dao.reminders(listOf(id)).singleOrNull()) { "no reminder $id" }.itemId
        val standalone = items.items(listOf(itemId)).single().kind == ItemKind.REMINDER.name
        val last = dao.remindersOf(itemId).map { it.id } == listOf(id)
        require(!(keepItem && standalone && last)) { "reminder $id is its standalone item's last" }
        mapOf(REMINDER to listOf(id), ITEM to if (standalone && last) listOf(itemId) else emptyList())
    }) { store, targets ->
        val s = clock.tick()
        store.put(requireNotNull(store.row(id)).edit(ALERT, s, mapOf("deleted_at" to s.hlc)))
        for (itemId in targets.getValue(ITEM)) store.put(requireNotNull(store.row(itemId)).edit(SCHEDULE, s, mapOf("deleted_at" to s.hlc)))
    }

    suspend fun alertOf(id: String): Alert? = dao.reminders(listOf(id)).singleOrNull()?.toAlert()

    suspend fun remindersOf(itemId: String): List<String> = dao.remindersOf(itemId).map { it.id }

    /**
     * Whether a live reminder is set on a live, pending item: what asking for notifications waits for
     * (SPEC:R208). It reads the reminders' rows only, not when each fires, which [firings] works out
     * over up to years of a recurrence per row.
     */
    suspend fun anySet(): Boolean = sources().isNotEmpty()

    /** What can fire: not the reminder of a task under one deleted on another device, which reads as deleted with it (SPEC:R51). */
    private suspend fun sources(): List<FiringSource> = items.taskTree().let { tree -> dao.firingSources().filterNot { tree.gone(it.itemId) } }

    /**
     * When each live reminder fires next, after [after] if given. A firing is an occurrence of the
     * item (its start, or each time its recurrence gives, ADR 04) at the occurrence's time (or the
     * start of its block that day for an "n a day" habit, owner 2026-10-02; else the reminder's
     * anchor for a whole-day item, else [WHOLE_DAY_ANCHOR]), moved by the offset in wall-clock minutes. An
     * occurrence resolved in the completion log does not fire, nor does any once the item is done,
     * skipped or deleted. A snooze replaces the one firing it snoozed. Nothing here writes, so a
     * firing leaves nothing to sync (SPEC:R36, requirement 1).
     */
    suspend fun firings(after: LocalDateTime? = null): List<Firing> {
        val sources = sources()
        // Logs from the moment searched from: a habit's earlier Logs no longer quiet anything.
        val since = after ?: sources.minOfOrNull { dtstartOf(it.startDate, it.startTime) } ?: return emptyList()
        return read(sources, since).mapNotNull { (_, f) -> f.next(after)?.let(f::firing) }
            .sortedWith(compareBy({ it.at }, { it.reminderId }))
    }

    /**
     * Each live reminder's latest firing after [after] and no later than [until]: the one that counts of those the phone
     * missed (SPEC:R60). One snoozed counts at its snooze, one done, skipped, Logged or silenced not at all, as in [firings].
     */
    suspend fun missed(after: LocalDateTime, until: LocalDateTime): List<Firing> =
        read(sources(), after).mapNotNull { (_, f) -> f.latest(after, until)?.let(f::firing) }.sortedBy { it.at }

    /**
     * Each live reminder's firings after [after] and no later than [through], and the first one beyond. An upcoming notice
     * comes before its firing, so it can be due while an earlier firing of the same reminder is still to come (SPEC:R225):
     * the next of each alone would miss it. An item's reminders are read as much further as their offsets lie apart, so
     * those of one occurrence, which share a notice when they merge, are all here once the first of them is.
     */
    suspend fun coming(after: LocalDateTime, through: LocalDateTime): List<Firing> {
        val sources = sources()
        val apart = sources.groupBy { it.itemId }.mapValues { (_, of) -> of.maxOf { it.offsetMin } - of.minOf { it.offsetMin } }
        return read(sources, after).flatMap { (s, f) -> f.coming(after, shift(through.date, through.time, apart.getValue(s.itemId))).map(f::firing) }
            .sortedBy { it.at }
    }

    /**
     * Of [rung], the firings that have rung, one a reminder, the reminders with nothing left to say at [now] (SPEC:R56):
     * the reminder removed, or its item done, skipped or deleted; that occurrence done, skipped, Logged or moved; or that
     * firing silenced (SPEC:R225). A one-off moved to a time already gone is not one: nothing would ring for it again.
     */
    suspend fun answered(rung: Collection<Firing>, now: LocalDateTime): Set<String> {
        val since = rung.minOfOrNull { it.of } ?: return emptySet()
        val firing = rung.associate { it.reminderId to it.of }
        val sources = sources().filter { it.reminderId in firing }
        val live = sources.map { it.reminderId }.toSet()
        return goneOf(rung.filter { it.reminderId !in live }) +
            read(sources, since).filter { (s, f) -> f.answered(firing.getValue(s.reminderId), now) }.map { (s, _) -> s.reminderId }
    }

    /**
     * Of [quiet], reminders that fire no more, those this database can say so of: it holds the row, or a purge of its
     * item, or of the page whose row's task the item was. One it never held is no answer: the database started again
     * after a damaged one (SPEC:R13) knows nothing of an alarm still ringing.
     */
    private suspend fun goneOf(quiet: List<Firing>): Set<String> {
        val held = readChunked(quiet.map { it.reminderId }) { dao.reminders(it) }.map { it.id }.toSet()
        val purged = readChunked(quiet.flatMap { listOfNotNull(it.itemId, pageOfRowTask(it.itemId)) }) { sync.purges(it) }.map { it.id }.toSet()
        return quiet.filter { it.reminderId in held || it.itemId in purged || pageOfRowTask(it.itemId) in purged }.map { it.reminderId }.toSet()
    }

    /** Each of [sources] with what its firings are computed from, a habit's Logs from two days before [since] on. */
    private suspend fun read(sources: List<FiringSource>, since: LocalDateTime): List<Pair<FiringSource, Firings>> {
        val editsByItem = items.liveEdits().groupBy { it.itemId }
        val habits = sources.mapNotNull { s -> s.trackerId?.let { HabitRef(s.itemId, it, s.pauseFrom, s.pauseUntil) } }.distinctBy { it.id }
        val dayStart = personal.dayStart()
        val states = habitStates(readings, habits, dayStart, LocalDateTime(since.date.plus(-2, DateTimeUnit.DAY), since.time), FAR)
        val blocks = items.liveBlocks().map { it.toBlock() }
        return sources.mapNotNull { s -> firingsOf(s, editsByItem[s.itemId].orEmpty(), states[s.itemId] ?: HabitState.NONE, blocks, dayStart)?.let { s to it } }
    }

    private suspend fun firingsOf(s: FiringSource, editRows: List<OccurrenceEditEntity>, habit: HabitState, blocks: List<TimeBlock>, dayStart: LocalTime): Firings? {
        // A row this version cannot read (a rule from a newer peer) silences its own reminder, not all of them.
        val recurrence = try {
            s.repeat.recurrence()
        } catch (_: IllegalArgumentException) {
            return null
        }
        val edits = editRows.map { it.toEdit() }
        val series = Series(s.itemId, recurrence, dtstartOf(s.startDate, s.startTime), edits, s.startTime != null, dayStart, habit.lastDone)
        val resolved = completionsBy(series, if (recurrence == null) emptyList() else items.completionsOf(s.itemId))
        return Firings(s, recurrence, edits, series, resolved, habit, blocks, dayStart)
    }

    /** One reminder's firings, from its item's [series] with its occurrence [edits] applied (ADR 11), less the [resolved] occurrences (SPEC:R50). */
    private class Firings(
        private val s: FiringSource,
        private val recurrence: Recurrence?,
        private val edits: List<OccurrenceEdit>,
        private val series: Series,
        private val resolved: OccurrenceRecords<CompletionEntity>,
        private val habit: HabitState,
        private val blocks: List<TimeBlock>,
        private val dayStart: LocalTime,
    ) {
        private val dtstart = dtstartOf(s.startDate, s.startTime)
        private val order = blockOrder(blocks)
        private val anchor = s.anchorTime?.let(LocalTime::parse) ?: WHOLE_DAY_ANCHOR

        /** The first firing after [after] (from the start when null) not in [skip], and its occurrence, searched in widening windows. */
        fun first(after: LocalDateTime?, skip: Set<LocalDateTime> = emptySet()): Pair<LocalDateTime, Occurrence>? {
            val from = after?.let(::searchFrom) ?: dtstart
            for (days in SEARCH_DAYS) {
                val to = LocalDateTime(from.date.plus(days, DateTimeUnit.DAY), from.time)
                firings(from, to)
                    // The earliest, as firings need not follow the occurrences' order: an "n a day" habit's blocks need not.
                    .filter { (at, _) -> (after == null || at > after) && at !in skip }
                    .minByOrNull { it.first }
                    ?.let { return it }
            }
            return null
        }

        /** Every firing after [after] and no later than [until] not in [skip], soonest first, with its occurrence. */
        private fun within(after: LocalDateTime, until: LocalDateTime, skip: Set<LocalDateTime>): List<Pair<LocalDateTime, Occurrence>> {
            // An occurrence fires at most its offset before itself.
            val ahead = maxOf(0L, -s.offsetMin).let { (it + MINUTES_PER_DAY - 1) / MINUTES_PER_DAY } + 1
            return firings(searchFrom(after), LocalDateTime(until.date.plus(ahead, DateTimeUnit.DAY), MIDNIGHT))
                .filter { (at, _) -> at > after && at <= until && at !in skip }
                .sortedBy { it.first }.toList()
        }

        /**
         * Where the occurrences firing after [after] begin: an occurrence fires up to its offset after itself, and a
         * whole-day one hours into its day, so from the start of the day before, less the offset in whole days.
         */
        private fun searchFrom(after: LocalDateTime): LocalDateTime {
            val back = maxOf(0L, s.offsetMin).let { (it + MINUTES_PER_DAY - 1) / MINUTES_PER_DAY } + 1
            return LocalDateTime(after.date.plus(-back, DateTimeUnit.DAY), MIDNIGHT)
        }

        /** When each occurrence from [from] to [to] fires, less those that are resolved, Logged or paused. */
        private fun firings(from: LocalDateTime, to: LocalDateTime): Sequence<Pair<LocalDateTime, Occurrence>> =
            habit.unlogged(series.occurrences("", null, from, to), series, ::timed)
                .asSequence()
                .filter { !resolved.has(it) && !habit.paused(it, timed(it)) }
                .map { fire(it) to it }

        /** [due], as [next] gives one, with its reminder and its occurrence's day. */
        fun firing(due: Triple<LocalDateTime, LocalDateTime, Occurrence?>): Firing {
            val (at, of, o) = due
            // An occurrence with no time of its own is on its date, whatever hour the day starts at.
            return Firing(s.reminderId, s.itemId, at, of, o, o?.let { if (timed(it)) dayOf(it.at, dayStart) else it.at.date })
        }

        /**
         * The next firing after [after], the firing it stands for, and that firing's occurrence: a snooze stands for
         * the firing it snoozed (SPEC:R57), and so for its occurrence. A firing "Skip this alarm" silenced rings
         * neither itself nor snoozed (SPEC:R225).
         */
        fun next(after: LocalDateTime?): Triple<LocalDateTime, LocalDateTime, Occurrence?>? {
            val snoozed = snoozed(after)
            val natural = first(after, skip = setOfNotNull(snoozedFrom, silenced))
            return when {
                snoozed != null && (natural == null || snoozed <= natural.first) -> snoozedDue(snoozed)
                natural != null -> Triple(natural.first, natural.first, natural.second)
                else -> null
            }
        }

        /**
         * The latest firing after [after] and no later than [until], as [next] gives one, searched back in widening
         * windows. The snooze of a firing that came stands for it here too, still to come or not: the ones before it are
         * not the latest. That of a firing yet to come, as "Later" on its notice makes one (SPEC:R225), hides none.
         */
        fun latest(after: LocalDateTime, until: LocalDateTime): Triple<LocalDateTime, LocalDateTime, Occurrence?>? {
            val snoozed = snoozed(after)
            val starts = SEARCH_DAYS.map { LocalDateTime(until.date.plus(-it, DateTimeUnit.DAY), until.time) }.filter { it > after } + after
            val natural = starts.firstNotNullOfOrNull { within(it, until, setOfNotNull(snoozedFrom, silenced)).lastOrNull() }
            return when {
                snoozed != null && snoozed <= until && (natural == null || snoozed >= natural.first) -> snoozedDue(snoozed)
                natural != null && (snoozed == null || snoozedFrom!! > until || natural.first > snoozedFrom) -> Triple(natural.first, natural.first, natural.second)
                else -> null
            }
        }

        /**
         * The firings after [after] and no later than [through], and the first one beyond, each as [next] gives one. A
         * snooze that ends at another firing's time stands before it, as in [next] and [latest]: the two ring as one.
         */
        fun coming(after: LocalDateTime, through: LocalDateTime): List<Triple<LocalDateTime, LocalDateTime, Occurrence?>> {
            val skip = setOfNotNull(snoozedFrom, silenced)
            val natural = within(after, through, skip) + listOfNotNull(first(through, skip))
            return listOfNotNull(snoozed(after)?.let(::snoozedDue)) + natural.map { (at, o) -> Triple(at, at, o) }
        }

        private val snoozedFrom = s.snoozedFrom?.let(LocalDateTime::parse)
        private val silenced = s.silenced?.let(LocalDateTime::parse)

        /** When the firing snoozed rings again, if after [after]: none once that firing is no longer due or was silenced. */
        private fun snoozed(after: LocalDateTime?): LocalDateTime? = s.snoozedUntil?.let(LocalDateTime::parse)?.takeIf { until ->
            (after == null || until > after) && snoozedFrom != null && snoozedFrom != silenced && isDue(snoozedFrom)
        }

        /** The snooze until [until], standing for the firing it snoozed. */
        private fun snoozedDue(until: LocalDateTime): Triple<LocalDateTime, LocalDateTime, Occurrence?> {
            val from = snoozedFrom!!
            return Triple(until, from, first(secondBefore(from))?.second)
        }

        /** Whether [at] is still one of this reminder's firings: a reschedule or a retime makes an old snooze stale. */
        private fun isDue(at: LocalDateTime): Boolean = first(after = secondBefore(at))?.first == at

        /** Whether the firing [rung], which has rung, has nothing left to say at [now] ([ReminderRepository.answered]). */
        fun answered(rung: LocalDateTime, now: LocalDateTime): Boolean =
            rung == s.silenced?.let(LocalDateTime::parse) || (!isDue(rung) && (recurrence != null || first(now) != null))

        private fun timed(o: Occurrence) = recurrence.timed(o, edits, s.startTime != null)

        /**
         * A timed item fires at each occurrence's time, and so does a whole-day one whose rule sets
         * times, or whose edit gave this occurrence a time of its own; others at the anchor.
         */
        private fun fire(o: Occurrence): LocalDateTime = shift(o.at.date, if (timed(o)) o.at.time else blockStart(o) ?: anchor, s.offsetMin)

        /** An "n a day" habit's occurrence reminds at the start of its block that day (owner, 2026-10-02); none when it has no block. */
        private fun blockStart(o: Occurrence): LocalTime? {
            val rule = recurrence.inForceOn(o.original?.date ?: o.at.date, edits)
            if ((rule as? Recurrence.Planned)?.per != Recurrence.Planned.Per.DAY) return null
            val block = blockOf(o, rule, s.blockId, order)
            return blocks.firstOrNull { it.id == block }?.on(o.at.dayOfWeek)?.let { LocalTime.fromSecondOfDay(it.start * 60) }
        }
    }

    private fun reminderRow(id: String, itemId: String, offset: Long, anchor: LocalTime?, alert: Alert, snooze: Long, upcoming: Upcoming): Row {
        val s = clock.tick()
        return Row(REMINDER, id, mapOf(
            ALERT to Group(s, mapOf("item_id" to itemId, "offset_min" to offset, "anchor_time" to anchor?.toString(), "deleted_at" to null) + alertValues(alert)),
            STATUS to Group(s, mapOf("snoozed_until" to null, "snoozed_from" to null)),
            SNOOZE to Group(s, mapOf("snooze_min" to snooze)),
            UPCOMING to Group(s, upcomingValues(upcoming, null)),
        ))
    }

    private fun upcomingValues(u: Upcoming, silenced: String?) = mapOf(
        "upcoming_on" to u.on, "upcoming_lead_min" to u.leadMin, "upcoming_loudness" to u.loudness.name,
        "upcoming_merge" to u.merge, "upcoming_silenced" to silenced,
    )

    private fun alertValues(a: Alert) = mapOf(
        "alert_kind" to a.kind.name, "nag_repeats" to a.nagRepeats, "nag_minutes" to a.nagMinutes, "sound" to a.sound,
        "vibration" to a.vibration, "mode" to a.mode.name, "skin" to a.skin, "exact" to a.exact,
    )
}

/** This reminder's upcoming notice (SPEC:R225); one from before the group reads [Upcoming.before]. */
internal fun ReminderEntity.upcoming(): Upcoming =
    if (upcomingHlc == null) Upcoming.before(AlertKind.valueOf(alertKind))
    else Upcoming(upcomingOn!!, upcomingLeadMin!!, Loudness.valueOf(upcomingLoudness!!), upcomingMerge!!)

internal fun ReminderEntity.toAlert() = Alert(
    kind = AlertKind.valueOf(alertKind),
    nagRepeats = nagRepeats,
    nagMinutes = nagMinutes,
    sound = sound,
    vibration = vibration,
    mode = AlertMode.valueOf(mode),
    skin = skin,
    exact = exact,
)

/** [date] at [time], moved by [offsetMin] on the wall clock: "5 minutes before 14:00" is 13:55 on any day, whatever the time zone does. */
private fun shift(date: LocalDate, time: LocalTime, offsetMin: Long): LocalDateTime {
    val total = time.toSecondOfDay() + offsetMin * 60
    val day = total.floorDiv(SECONDS_PER_DAY)
    return LocalDateTime(date.plus(day, DateTimeUnit.DAY), LocalTime.fromSecondOfDay(total.mod(SECONDS_PER_DAY).toInt()))
}

internal fun secondBefore(t: LocalDateTime): LocalDateTime =
    if (t.time.toSecondOfDay() > 0) LocalDateTime(t.date, LocalTime.fromSecondOfDay(t.time.toSecondOfDay() - 1))
    else LocalDateTime(t.date.plus(-1, DateTimeUnit.DAY), LocalTime(23, 59, 59))

/** The far end of a search for Logs: the firing searches widen to years. Year 9000, so a date added to it still sorts as text. */
private val FAR = LocalDateTime(9000, 1, 1, 0, 0)

private const val SECONDS_PER_DAY = 24 * 60 * 60L
private const val MINUTES_PER_DAY = 24 * 60L

/** A minutely rule finds its next firing within a day; a 29 February one needs years. */
private val SEARCH_DAYS = listOf(2, 9, 367, 8 * 366 + 2)
