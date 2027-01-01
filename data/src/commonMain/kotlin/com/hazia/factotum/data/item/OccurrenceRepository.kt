package com.hazia.factotum.data.item

import com.hazia.factotum.core.recurrence.ClashSide
import com.hazia.factotum.core.recurrence.EditChanges
import com.hazia.factotum.core.recurrence.EditClash
import com.hazia.factotum.core.recurrence.EditPlace
import com.hazia.factotum.core.recurrence.EditScope
import com.hazia.factotum.core.recurrence.Occurrence
import com.hazia.factotum.core.recurrence.clashes
import com.hazia.factotum.core.recurrence.OccurrenceEdit
import com.hazia.factotum.core.recurrence.OccurrenceName
import com.hazia.factotum.core.recurrence.Series
import com.hazia.factotum.core.recurrence.occurrences
import com.hazia.factotum.core.recurrence.occurrencesWithEdits
import com.hazia.factotum.core.recurrence.timed
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.settings.PersonalSettings
import com.hazia.factotum.data.sync.readChunked
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

/**
 * Two devices' versions of one occurrence, or of a pattern from a day on, that a person must settle (ADR 11); the later
 * applies meanwhile. Keeping both is offered for one occurrence only, which neither version skipped: a pattern cannot be
 * in two places, and a skipped occurrence is in none (SPEC:R74).
 */
data class OccurrenceQuestion(val itemId: String, val clash: EditClash) {
    val canKeepBoth: Boolean
        get() = clash.later.latest.scope == EditScope.OCCURRENCE && clash.earlier.changes.skip != true && clash.later.changes.skip != true
}

/** The answer to an [OccurrenceQuestion]: keep the version whose latest edit is named, or keep both as two occurrences. */
sealed interface OccurrenceAnswer {
    data class Keep(val editId: String) : OccurrenceAnswer

    data object KeepBoth : OccurrenceAnswer
}

/**
 * ADR 11: changes to single occurrences, a week, a day or "from now on", kept in one insert-once
 * log for every kind of item. Undo tombstones the edit. Writes go through [writes]; [newId] makes ids.
 */
internal class OccurrenceRepository(
    db: FactotumDatabase,
    private val writes: LocalWrites,
    private val newId: () -> String,
    private val personal: PersonalSettings,
) {
    private val dao = db.itemDao()
    private val readings = db.trackerDao()
    private val clock = writes.clock

    /** Skips the occurrence named [occurrence], with any added one at that date-time (SPEC:R72). */
    suspend fun skip(itemId: String, occurrence: LocalDateTime) =
        edit(itemId, EditScope.OCCURRENCE, EditChanges(skip = true), at = occurrence)

    /** Moves one occurrence to [day], at [time] if given, else its own time. */
    suspend fun move(itemId: String, occurrence: LocalDateTime, day: LocalDate, time: LocalTime? = null) =
        edit(itemId, EditScope.OCCURRENCE, EditChanges(movedTo = day, time = time), at = occurrence)

    suspend fun change(itemId: String, occurrence: LocalDateTime, changes: EditChanges) =
        edit(itemId, EditScope.OCCURRENCE, changes, at = occurrence)

    /** "This day only": every occurrence of [itemId] on [day]. */
    suspend fun thisDay(itemId: String, day: LocalDate, changes: EditChanges) = edit(itemId, EditScope.DAY, changes, date = day)

    /** "This week" (tasks and events gain it, ADR 11): the week of [monday], or only its [days]. */
    suspend fun thisWeek(itemId: String, monday: LocalDate, changes: EditChanges, days: Set<DayOfWeek> = emptySet()) =
        edit(itemId, EditScope.WEEK, changes, date = monday, days = days)

    /** A week's confirmed days, as the planner stores them (ADR 04's PLANNED kind). */
    suspend fun confirmWeek(itemId: String, monday: LocalDate, days: Set<DayOfWeek>) =
        edit(itemId, EditScope.WEEK, EditChanges(weekDays = days), date = monday)

    /** "From now on": every occurrence from [day], or only on [days]. */
    suspend fun fromNowOn(itemId: String, day: LocalDate, changes: EditChanges, days: Set<DayOfWeek> = emptySet()) =
        edit(itemId, EditScope.FROM, changes, date = day, days = days)

    /** An occurrence the series does not have. */
    suspend fun add(itemId: String, at: LocalDateTime) = edit(itemId, EditScope.EXTRA, EditChanges(), at = at)

    /** Undoes one edit: the series underneath shows again. */
    suspend fun undo(editId: String) = writes.edit(OCCURRENCE_EDIT, editId, WHOLE) { s -> mapOf("deleted_at" to s.hlc) }

    /**
     * [itemId]'s occurrences in `[from, to)`, its live edits applied. A habit rolls from its last
     * Log and shows none while paused (ADR 06). None once the item is deleted.
     */
    suspend fun occurrences(itemId: String, from: LocalDateTime, to: LocalDateTime): List<Occurrence> {
        val item = dao.items(listOf(itemId)).singleOrNull()?.takeIf { it.deletedAt == null } ?: return emptyList()
        val start = item.dtstart() ?: return emptyList()
        val dayStart = personal.dayStart()
        val habit = item.trackerId?.let { t ->
            if (readings.trackers(listOf(t)).singleOrNull()?.deletedAt != null) return emptyList()
            habitStates(readings, listOf(HabitRef(itemId, t, item.pauseFrom, item.pauseUntil)), dayStart, from, to).getValue(itemId)
        } ?: HabitState.NONE
        val recurrence = item.recurrence()
        val edits = dao.liveEditsOf(itemId).map { it.toEdit() }
        return recurrence.occurrencesWithEdits(itemId, start, item.title, item.durationMin, edits, from, to, habit.lastDone, dayStart, item.startTime != null)
            .filter { !habit.paused(it, recurrence.timed(it, edits, item.startTime != null)) }
    }

    /** Only an item edited on two devices can hold a clash, so the series of the others are not worked out. */
    suspend fun questions(): List<OccurrenceQuestion> {
        val edits = dao.liveEdits().groupBy { it.itemId }.filterValues { rows -> rows.distinctBy { it.createdDevice }.size > 1 }
        val dayStart = personal.dayStart()
        val held = readChunked(edits.keys.toList()) { dao.items(it) }.associateBy { it.id }
        return edits.flatMap { (itemId, rows) -> clashes(followed(held.getValue(itemId), rows, dayStart)).map { OccurrenceQuestion(itemId, it) } }
    }

    /** [item]'s live edits, each on the place its series has now (SPEC:R72). */
    suspend fun editsOf(item: ItemEntity): List<OccurrenceEdit> = followed(item, dao.liveEditsOf(item.id), personal.dayStart())

    private fun followed(item: ItemEntity, live: List<OccurrenceEditEntity>, dayStart: LocalTime): List<OccurrenceEdit> {
        val edits = live.map { it.toEdit() }
        return item.series(edits, dayStart)?.follow(edits) ?: edits
    }

    /**
     * Settles a clash with a new edit on the same place that has seen both versions, so it settles them on every
     * device; a third device's edit it has not seen is asked about in turn. It leaves the occurrence as [version] says
     * (SPEC:R74); the other's title and other non-schedule fields still merge (ADR 11). Keeping both also adds an
     * occurrence where the earlier version had put it, under an id made from that version's latest edit, so two devices
     * answering alike make one; both rows are one write. Two devices answering differently make two corrections that
     * clash in turn.
     */
    suspend fun answer(question: OccurrenceQuestion, answer: OccurrenceAnswer) {
        val item = requireNotNull(dao.items(listOf(question.itemId)).singleOrNull()) { "no item ${question.itemId}" }
        val edits = editsOf(item)
        val clash = question.clash
        require(clash in clashes(edits)) { "this question is settled, or another by now" }
        val kept = when (answer) {
            is OccurrenceAnswer.Keep -> listOf(clash.earlier, clash.later).firstOrNull { it.latest.id == answer.editId }
            OccurrenceAnswer.KeepBoth -> clash.later
        }
        requireNotNull(kept) { "$answer is not in this question" }
        val place = kept.latest.place
        val settles = NewEdit(newId(), place, version(item, edits, clash, kept).changes, clash.seen)
        if (answer != OccurrenceAnswer.KeepBoth) return write(question.itemId, listOf(settles))
        require(question.canKeepBoth) { "keeping both is for one occurrence neither version skipped" }
        val there = requireNotNull(version(item, edits, clash, clash.earlier).alone) { "the earlier version leaves no occurrence" }
        val copy = EditChanges(title = there.title.takeIf { it != item.title }, durationMin = there.durationMin.takeIf { it != item.durationMin }, block = there.block)
        write(question.itemId, listOf(NewEdit("both-${clash.earlier.latest.id}", EditPlace(EditScope.EXTRA, there.at, null, emptySet()), copy, emptySet()), settles))
    }

    /**
     * What keeping a version writes ([changes]) and what it leaves: [result], the occurrence as shown once it is
     * written, and [alone], as it would be had the other side changed nothing. Both are null for a pattern, when the
     * version skips the occurrence ([skipped]), and when the series has no such one.
     */
    class Version(val changes: EditChanges, val result: Occurrence?, val alone: Occurrence?, val skipped: Boolean = false)

    /**
     * The version [kept] of [clash]: the fields that side set, and an occurrence's day, time and length set back where
     * only the other side set them (SPEC:R74), so it stands where this side had it; one only the other side skipped is
     * brought back. A length cannot be set back to none. [edits] are the item's as [editsOf] gives them.
     */
    suspend fun version(item: ItemEntity, edits: List<OccurrenceEdit>, clash: EditClash, kept: ClashSide): Version {
        val dayStart = personal.dayStart()
        val other = if (kept == clash.earlier) clash.later else clash.earlier
        // An answer is the newest edit there is, so it applies last.
        fun with(changes: EditChanges, others: List<OccurrenceEdit> = edits): Occurrence? {
            val answer = kept.latest.copy(id = ANSWER, changes = changes, created = Stamp(edits.maxOf { it.created.hlc } + 1, ANSWER), seen = clash.seen)
            return placed(item, others + answer, answer, dayStart)
        }
        if (kept.changes.skip == true) return Version(kept.changes, null, null, skipped = with(kept.changes.copy(skip = false)) != null)
        val own = if (other.changes.skip == true) kept.changes.copy(skip = false) else kept.changes
        val alone = with(own, edits.filter { it.id !in other.made })
        val merged = with(own)
        if (alone == null || merged == null) return Version(own, null, null)
        val changes = own.copy(
            movedTo = own.movedTo ?: alone.at.date.takeIf { it != merged.at.date },
            time = own.time ?: alone.at.time.takeIf { it != merged.at.time },
            durationMin = own.durationMin ?: alone.durationMin.takeIf { it != merged.durationMin },
        )
        return Version(changes, with(changes), alone)
    }

    /** The occurrence of [item] that [edit] is about, as [edits] leave it: on its own day, or a day one of them moved it to; null when there is none, or for a pattern's edit. */
    private fun placed(item: ItemEntity, edits: List<OccurrenceEdit>, edit: OccurrenceEdit, dayStart: LocalTime): Occurrence? {
        val original = edit.at ?: return null
        val series = item.series(edits, dayStart) ?: return null
        val days = listOf(original.date) + edits.filter { it.place == edit.place }.mapNotNull { it.changes.movedTo }
        return series.occurrences(
            item.title, item.durationMin,
            LocalDateTime(days.min(), LocalTime(0, 0)), LocalDateTime(days.max().plus(1, DateTimeUnit.DAY), LocalTime(0, 0)),
        ).firstOrNull { it.original == original }
    }

    /**
     * Writes one edit, which has seen every edit on the same place this device holds, live or undone. One of an
     * occurrence says whose day it names, so it follows a changed time (SPEC:R50).
     */
    private suspend fun edit(
        itemId: String,
        scope: EditScope,
        changes: EditChanges,
        at: LocalDateTime? = null,
        date: LocalDate? = null,
        days: Set<DayOfWeek> = emptySet(),
    ): String = newId().also { write(itemId, listOf(NewEdit(it, EditPlace(scope, at, date, days), changes, seen = null))) }

    /** An edit to write as [id]; [seen] null for every edit on its place this device holds. */
    private class NewEdit(val id: String, val place: EditPlace, val changes: EditChanges, val seen: Set<String>?)

    /** Writes [new] together, each with a stamp of its own, in order. */
    private suspend fun write(itemId: String, new: List<NewEdit>) {
        var held = emptyList<OccurrenceEdit>()
        var series: Series? = null
        writes.write({
            val live = dao.liveEditsOf(itemId).map { it.toEdit() }
            series = dao.items(listOf(itemId)).singleOrNull()?.series(live, personal.dayStart())
            held = dao.editsOf(itemId).map { it.toEdit() }.let { series?.follow(it) ?: it }
            mapOf(OCCURRENCE_EDIT to new.map { it.id })
        }) { store, _ ->
            for (e in new) {
                // Keep both twice, from two devices, is one occurrence: the second finds the first's row.
                if (store.row(e.id) != null) continue
                val name = e.place.at?.takeIf { e.place.scope == EditScope.OCCURRENCE }?.let { series?.name(it) ?: OccurrenceName(it) }
                // The place as the held edits are on it: one named from a screen read before its time changed has moved on.
                val place = name?.let { e.place.copy(at = series?.now(it) ?: it.at) } ?: e.place
                val seen = e.seen ?: held.filter { it.place == place }.map { it.id }.toSet()
                val s = clock.tick()
                writes.merger.created(store, Row(OCCURRENCE_EDIT, e.id, mapOf(
                    WHOLE to Group(s, mapOf(
                        "item_id" to itemId, "scope" to e.place.scope.name, "at" to e.place.at?.toString(), "date" to e.place.date?.toString(),
                        "days" to maskOf(e.place.days), "changes" to EditCodec.encode(e.changes, name?.day), "created_hlc" to s.hlc,
                        "created_device" to s.device, "seen" to seen.sorted().joinToString(","), "deleted_at" to null,
                    )),
                )))
            }
        }
    }

    private companion object {
        /** Stands for the answer while it is only worked out. */
        const val ANSWER = "answer"
    }
}
