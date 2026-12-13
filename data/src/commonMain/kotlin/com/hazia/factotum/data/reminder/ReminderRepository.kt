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
import com.hazia.factotum.data.item.HabitState
import com.hazia.factotum.data.item.habitStates
import com.hazia.factotum.data.item.OccurrenceEditEntity
import com.hazia.factotum.data.item.toEdit
import com.hazia.factotum.data.item.recurrenceValues
import com.hazia.factotum.data.item.schedule
import com.hazia.factotum.core.recurrence.Occurrence
import com.hazia.factotum.core.recurrence.OccurrenceEdit
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.occurrencesWithEdits
import com.hazia.factotum.core.recurrence.inForceOn
import com.hazia.factotum.core.recurrence.timed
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
    private val clock = writes.clock

    /** A standalone reminder: an item of kind REMINDER, firing at [date] [at] and as [recurrence] repeats. Returns the item's id. */
    suspend fun createStandalone(text: String, date: LocalDate, at: LocalTime, alert: Alert = Alert(), recurrence: Recurrence? = null): String {
        val itemId = newId()
        val reminderId = newId()
        val snooze = personal.snoozeLength()
        writes.write(mapOf(ITEM to listOf(itemId), REMINDER to listOf(reminderId))) { store ->
            val s = clock.tick()
            writes.merger.created(store, itemRow(itemId, s, ItemKind.REMINDER, text, null, schedule(date, at, null, null, null) + recurrenceValues(recurrence), TaskStatus.PENDING, 0, null))
            writes.merger.created(store, reminderRow(reminderId, itemId, 0, null, alert, snooze))
        }
        return itemId
    }

    /**
     * A reminder [offsetMinutes] from [itemId]'s start (negative is before). [anchor] is the time of
     * day used when the item has no start time. An item with no start date, or a deleted one, is
     * refused: its reminder could never fire. It snoozes [snoozeMinutes], else the PERSONAL setting's
     * length (SPEC:R226).
     */
    suspend fun add(itemId: String, offsetMinutes: Long, anchor: LocalTime? = null, alert: Alert = Alert(), snoozeMinutes: Long? = null): String {
        val id = newId()
        val snooze = snoozeMinutes ?: personal.snoozeLength()
        writes.write({
            val item = requireNotNull(items.items(listOf(itemId)).singleOrNull()) { "no item $itemId" }
            require(item.startDate != null && item.deletedAt == null) { "item $itemId has no start date or is deleted, so a reminder on it could never fire" }
            mapOf(REMINDER to listOf(id))
        }) { store, _ ->
            writes.merger.created(store, reminderRow(id, itemId, offsetMinutes, anchor, alert, snooze))
        }
        return id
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
    suspend fun anySet(): Boolean = dao.firingSources().isNotEmpty()

    /**
     * When each live reminder fires next, after [after] if given. A firing is an occurrence of the
     * item (its start, or each time its recurrence gives, ADR 04) at the occurrence's time (or the
     * start of its block that day for an "n a day" habit, owner 2026-10-02; else the reminder's
     * anchor for a whole-day item, else midnight), moved by the offset in wall-clock minutes. An
     * occurrence resolved in the completion log does not fire, nor does any once the item is done,
     * skipped or deleted. A snooze replaces the one firing it snoozed. Nothing here writes, so a
     * firing leaves nothing to sync (SPEC:R36, requirement 1).
     */
    suspend fun firings(after: LocalDateTime? = null): List<Firing> {
        val sources = dao.firingSources()
        val editsByItem = items.liveEdits().groupBy { it.itemId }
        // Logs from the moment searched from: a habit's earlier Logs no longer quiet anything.
        val since = after ?: sources.minOfOrNull { dtstartOf(it.startDate, it.startTime) } ?: return emptyList()
        val habits = sources.mapNotNull { s -> s.trackerId?.let { HabitRef(s.itemId, it, s.pauseFrom, s.pauseUntil) } }.distinctBy { it.id }
        val states = habitStates(readings, habits, personal.dayStart(), LocalDateTime(since.date.plus(-2, DateTimeUnit.DAY), since.time), FAR)
        val blocks = items.liveBlocks().map { it.toBlock() }
        return sources.mapNotNull { s -> firing(s, editsByItem[s.itemId].orEmpty(), states[s.itemId] ?: HabitState.NONE, blocks, after) }
            .sortedWith(compareBy({ it.at }, { it.reminderId }))
    }

    private suspend fun firing(s: FiringSource, editRows: List<OccurrenceEditEntity>, habit: HabitState, blocks: List<TimeBlock>, after: LocalDateTime?): Firing? {
        // A row this version cannot read (a rule from a newer peer) silences its own reminder, not all of them.
        val recurrence = try {
            s.repeat.recurrence()
        } catch (_: IllegalArgumentException) {
            return null
        }
        val resolved = if (recurrence == null) emptySet() else items.completionsOf(s.itemId).map { LocalDateTime.parse(it.occurrence) }.toSet()
        return Firings(s, recurrence, editRows.map { it.toEdit() }, resolved, habit, blocks).next(after)?.let { (at, of, o) -> Firing(s.reminderId, s.itemId, at, of, o) }
    }

    /** One reminder's firings, from its item's start, [recurrence] and occurrence [edits] (ADR 11), less the [resolved] occurrence dates. */
    private class Firings(
        private val s: FiringSource,
        private val recurrence: Recurrence?,
        private val edits: List<OccurrenceEdit>,
        private val resolved: Set<LocalDateTime>,
        private val habit: HabitState,
        private val blocks: List<TimeBlock>,
    ) {
        private val dtstart = dtstartOf(s.startDate, s.startTime)
        private val order = blockOrder(blocks)
        private val anchor = s.anchorTime?.let(LocalTime::parse) ?: MIDNIGHT

        /** The first firing after [after] (from the start when null) other than [skip], and its occurrence, searched in widening windows. */
        fun first(after: LocalDateTime?, skip: LocalDateTime? = null): Pair<LocalDateTime, Occurrence>? {
            // An occurrence fires up to its offset after itself, and a whole-day one hours into its day:
            // search from the start of the day before, less the offset in whole days.
            val back = maxOf(0L, s.offsetMin).let { (it + MINUTES_PER_DAY - 1) / MINUTES_PER_DAY } + 1
            val from = after?.let { LocalDateTime(it.date.plus(-back, DateTimeUnit.DAY), MIDNIGHT) } ?: dtstart
            for (days in SEARCH_DAYS) {
                val to = LocalDateTime(from.date.plus(days, DateTimeUnit.DAY), from.time)
                habit.unlogged(recurrence.occurrencesWithEdits(s.itemId, dtstart, "", null, edits, from, to, habit.lastDone), ::timed)
                    .asSequence()
                    .filter { (it.original ?: it.at) !in resolved && !habit.paused(it, timed(it)) }
                    .map { fire(it) to it }
                    // The earliest, as firings need not follow the occurrences' order: an "n a day" habit's blocks need not.
                    .filter { (at, _) -> (after == null || at > after) && at != skip }
                    .minByOrNull { it.first }
                    ?.let { return it }
            }
            return null
        }

        /**
         * The next firing after [after], the firing it stands for, and that firing's occurrence: a snooze stands for
         * the firing it snoozed (SPEC:R57), and so for its occurrence.
         */
        fun next(after: LocalDateTime?): Triple<LocalDateTime, LocalDateTime, Occurrence?>? {
            val snoozedFrom = s.snoozedFrom?.let(LocalDateTime::parse)
            val snoozed = s.snoozedUntil?.let(LocalDateTime::parse)?.takeIf { until ->
                (after == null || until > after) && snoozedFrom != null && isDue(snoozedFrom)
            }
            val natural = first(after, skip = snoozedFrom)
            return when {
                snoozed != null && (natural == null || snoozed <= natural.first) -> {
                    val from = snoozedFrom!!
                    Triple(snoozed, from, first(secondBefore(from))?.second)
                }
                natural != null -> Triple(natural.first, natural.first, natural.second)
                else -> null
            }
        }

        /** Whether [at] is still one of this reminder's firings: a reschedule or a retime makes an old snooze stale. */
        private fun isDue(at: LocalDateTime): Boolean = first(after = secondBefore(at))?.first == at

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

    private fun reminderRow(id: String, itemId: String, offset: Long, anchor: LocalTime?, alert: Alert, snooze: Long): Row {
        val s = clock.tick()
        return Row(REMINDER, id, mapOf(
            ALERT to Group(s, mapOf("item_id" to itemId, "offset_min" to offset, "anchor_time" to anchor?.toString(), "deleted_at" to null) + alertValues(alert)),
            STATUS to Group(s, mapOf("snoozed_until" to null, "snoozed_from" to null)),
            SNOOZE to Group(s, mapOf("snooze_min" to snooze)),
        ))
    }

    private fun alertValues(a: Alert) = mapOf(
        "alert_kind" to a.kind.name, "nag_repeats" to a.nagRepeats, "nag_minutes" to a.nagMinutes, "sound" to a.sound,
        "vibration" to a.vibration, "mode" to a.mode.name, "skin" to a.skin, "exact" to a.exact,
    )
}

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

private fun secondBefore(t: LocalDateTime): LocalDateTime =
    if (t.time.toSecondOfDay() > 0) LocalDateTime(t.date, LocalTime.fromSecondOfDay(t.time.toSecondOfDay() - 1))
    else LocalDateTime(t.date.plus(-1, DateTimeUnit.DAY), LocalTime(23, 59, 59))

/** The far end of a search for Logs: the firing searches widen to years. Year 9000, so a date added to it still sorts as text. */
private val FAR = LocalDateTime(9000, 1, 1, 0, 0)

private const val SECONDS_PER_DAY = 24 * 60 * 60L
private const val MINUTES_PER_DAY = 24 * 60L

/** A minutely rule finds its next firing within a day; a 29 February one needs years. */
private val SEARCH_DAYS = listOf(2, 9, 367, 8 * 366 + 2)
