package com.hazia.factotum.core.recurrence

import com.hazia.factotum.core.sync.Stamp
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

/** What an occurrence edit covers (ADR 11). */
enum class EditScope {
    /** One occurrence, named by the date-time the series gave it; a skip takes the added ones at that date-time too. */
    OCCURRENCE,

    /** Every occurrence now on one date. */
    DAY,

    /** Every occurrence now in one week, from its Monday, optionally only some weekdays; with `week_days`, that week's days. */
    WEEK,

    /** Every occurrence now on or after a date, optionally only some weekdays; with `week_days` or a rule, a new pattern from then. */
    FROM,

    /** An added occurrence. */
    EXTRA,
}

/**
 * The fields one edit sets, and only those (ADR 11). [movedTo] (OCCURRENCE only) keeps the
 * occurrence's time unless [time] sets one. [rule] (FROM only) repeats the item differently from
 * the edit's date, and [weekDays] on a FROM edit is the weekly pattern from then; on a WEEK edit it
 * is that week's days. [skip] takes the occurrence away; false brings back one another edit skipped,
 * as an answer that keeps a move does (SPEC:R74), and null leaves it as it is. [block] places a habit's occurrences in another time block, or in none
 * (ADR 06); it is not a schedule field, so it merges silently. [others] holds Tendril's remaining
 * habit fields (sort_order, rule_patch, pause) as raw JSON, so nothing a peer wrote is lost.
 */
data class EditChanges(
    val skip: Boolean? = null,
    val movedTo: LocalDate? = null,
    val time: LocalTime? = null,
    val durationMin: Long? = null,
    val title: String? = null,
    val rule: Recurrence? = null,
    val weekDays: Set<DayOfWeek>? = null,
    val block: Patch<String?>? = null,
    val others: Map<String, String> = emptyMap(),
) {
    /** The fields that decide when an occurrence happens (ADR 11), with their values: what a clash is about, beside a skip (SPEC:R73). */
    val schedule: Map<String, Any>
        get() = buildMap {
            movedTo?.let { put("moved_to", it) }
            time?.let { put("time", it) }
            durationMin?.let { put("duration", it) }
            rule?.let { put("rule", it) }
            weekDays?.let { put("week_days", it) }
        }
}

/** A field an edit sets, possibly to null ("no block"); a null [Patch] leaves the field alone. */
data class Patch<out T>(val value: T)

/** Where an edit applies: its scope and what the scope names. Two edits clash only on the same place. */
data class EditPlace(val scope: EditScope, val at: LocalDateTime?, val date: LocalDate?, val days: Set<DayOfWeek>)

/**
 * One row of the insert-once occurrence-edit log. [created] is its ADR 01 stamp, which orders the
 * edits. [seen] are the ids of the edits on the same place its author had seen, which tells a clash
 * from a correction exactly. [at] is the occurrence (OCCURRENCE) or the added time (EXTRA); [date] is
 * the day (DAY), the week's Monday (WEEK) or the first day (FROM); [days] narrow WEEK and FROM. [day] is
 * the personal day of the occurrence an OCCURRENCE edit names, as [OccurrenceName.day] says.
 */
data class OccurrenceEdit(
    val id: String,
    val scope: EditScope,
    val at: LocalDateTime? = null,
    val date: LocalDate? = null,
    val days: Set<DayOfWeek> = emptySet(),
    val changes: EditChanges,
    val created: Stamp,
    val seen: Set<String> = emptySet(),
    val day: String? = null,
) {
    init {
        when (scope) {
            EditScope.OCCURRENCE, EditScope.EXTRA -> require(at != null && date == null) { "$scope edits name a date-time" }
            EditScope.DAY, EditScope.WEEK, EditScope.FROM -> require(date != null && at == null) { "$scope edits name a date" }
        }
        require(scope == EditScope.WEEK || scope == EditScope.FROM || days.isEmpty()) { "only WEEK and FROM edits narrow to days" }
        require(scope == EditScope.WEEK || scope == EditScope.FROM || changes.weekDays == null) { "only WEEK and FROM edits set week_days" }
        require(scope == EditScope.OCCURRENCE || changes.movedTo == null) { "only one occurrence is moved: a moved day or week is a new pattern" }
        require(scope == EditScope.FROM || changes.rule == null) { "only a FROM edit sets a rule" }
        require(changes.rule == null || (changes.weekDays == null && days.isEmpty())) { "a new rule is the whole pattern" }
        require(day == null || scope == EditScope.OCCURRENCE) { "only an edit of one occurrence says whose day it names" }
        if (!day.isNullOrEmpty()) LocalDate.parse(day)
        require(scope != EditScope.WEEK || date?.dayOfWeek == DayOfWeek.MONDAY) { "a WEEK edit names its Monday" }
    }

    val place: EditPlace get() = EditPlace(scope, at, date, days)

    /** Whether this DAY, WEEK or FROM edit reaches an occurrence now at [now]. */
    fun reaches(now: LocalDateTime): Boolean {
        val d = now.date
        val onDays = days.isEmpty() || now.dayOfWeek in days
        return when (scope) {
            EditScope.DAY -> d == date
            EditScope.WEEK -> date != null && d >= date && d < date.plus(7, DateTimeUnit.DAY) && onDays
            EditScope.FROM -> date != null && d >= date && onDays
            EditScope.OCCURRENCE, EditScope.EXTRA -> false
        }
    }
}

/** One occurrence as shown: [original] is where the series put it (null for an added one); [block] is an edit's time block. */
data class Occurrence(val original: LocalDateTime?, val at: LocalDateTime, val title: String, val durationMin: Long?, val block: Patch<String?>? = null)

/**
 * The occurrences of a series in `[from, to)` with its live [edits] applied in stamp order, field by
 * field (ADR 11). An OCCURRENCE edit follows its occurrence when the series' time changes
 * ([Series.now], SPEC:R50). DAY, WEEK and FROM edits reach occurrences where they are at that point,
 * added ones too, as `tools/occurrence_sim.py` applies them. Each occurrence shows the series' current
 * [title] and [durationMin] except where an edit sets them, so renaming a series renames its moved
 * occurrences. A moved occurrence is one occurrence, so two concurrent moves still leave one.
 * [setTime] says whether the item has a time of its own; [lastDone] and [dayStart] are [Series]'.
 */
fun Recurrence?.occurrencesWithEdits(
    itemId: String,
    dtstart: LocalDateTime,
    title: String,
    durationMin: Long?,
    edits: List<OccurrenceEdit>,
    from: LocalDateTime,
    to: LocalDateTime,
    lastDone: LocalDate? = null,
    dayStart: LocalTime = MIDNIGHT,
    setTime: Boolean = dtstart.time != MIDNIGHT,
): List<Occurrence> = Series(itemId, this, dtstart, edits, setTime, dayStart, lastDone).occurrences(title, durationMin, from, to)

/** This series' occurrences in `[from, to)`, its edits applied, as [occurrencesWithEdits] gives them. */
fun Series.occurrences(title: String, durationMin: Long?, from: LocalDateTime, to: LocalDateTime): List<Occurrence> {
    val edits = followed
    // An occurrence moved or retimed into the window from outside it must be found too.
    val named = edits.filter { it.scope == EditScope.OCCURRENCE && (it.changes.movedTo != null || it.changes.time != null) }
        .mapNotNull { it.at }.distinct().filter { (it < from || it >= to) && gives(it) }
    // Keyed by the series' date-time; an added occurrence is keyed by its edit, so it never replaces one. The days of a
    // confirmed week are laid out with the series', so every other edit reaches them whenever it was made (Tendril).
    val shown = mutableMapOf<Any, Occurrence>()
    (originals(from, to) + named + confirmed).forEach { shown[it] = Occurrence(it, it, title, durationMin) }
    // The edit that skips each occurrence, which keeps its place meanwhile: an answer can bring it back (SPEC:R74).
    val skips = mutableMapOf<Any, OccurrenceEdit>()

    fun apply(key: Any, edit: OccurrenceEdit) {
        val c = edit.changes
        val o = shown.getValue(key)
        shown[key] = o.copy(
            at = LocalDateTime(c.movedTo ?: o.at.date, c.time ?: o.at.time),
            title = c.title ?: o.title,
            durationMin = c.durationMin ?: o.durationMin,
            block = c.block ?: o.block,
        )
        if (c.skip != null) mark(skips, key, edit)
    }

    for (edit in edits) {
        val c = edit.changes
        val at = edit.at
        when {
            edit.scope == EditScope.OCCURRENCE && at != null -> {
                if (at in shown) {
                    // A skip this edit had not seen is a question (SPEC:R73): until it is answered the later version applies.
                    val skip = skips[at]
                    if (skip != null && skip.scope == EditScope.OCCURRENCE && c.schedule.isNotEmpty() && skip.id !in edits.knownTo(edit)) skips.remove(at)
                    apply(at, edit)
                }
                // An added occurrence has no name but its date-time, by which one Done is for it too (SPEC:R72).
                if (c.skip == true) shown.entries.filter { (_, o) -> o.original == null && o.at == at }.forEach { skips[it.key] = edit }
                if (c.skip == false) skips.values.removeAll { it.scope == EditScope.OCCURRENCE && it.at == at }
            }
            edit.scope == EditScope.EXTRA && at != null -> {
                shown[edit.id] = Occurrence(null, at, c.title ?: title, c.durationMin ?: durationMin, c.block)
                if (c.skip != null) mark(skips, edit.id, edit)
            }
            // A new pattern from a date was laid out by the series; its other fields apply like any FROM edit.
            else -> for ((key, o) in shown.entries.toList()) if (edit.reaches(o.at)) apply(key, edit)
        }
    }
    return shown.filterKeys { it !in skips }.values.filter { it.at >= from && it.at < to }.sortedWith(compareBy({ it.at }, { it.title }))
}

/** Keeps in [skips] whether the occurrence at [key] is skipped, as [edit] says. */
private fun mark(skips: MutableMap<Any, OccurrenceEdit>, key: Any, edit: OccurrenceEdit) {
    if (edit.changes.skip == true) skips[key] = edit else skips.remove(key)
}

/**
 * The FROM edits that repeat the item differently from their date, in [ordered] (stamp) order: a
 * rule, or week_days as a weekly rule. Each day follows the latest-created one dated on or before
 * it; a new pattern starts afresh there.
 */
internal fun patternsOf(ordered: List<OccurrenceEdit>): List<Pair<LocalDate?, Recurrence>> = ordered.mapNotNull { e ->
    val weekly = e.changes.weekDays?.takeIf { e.scope == EditScope.FROM }
        ?.let { days -> Recurrence.Rule(RRule(Frequency.WEEKLY, byDay = days.sorted().map { WeekdayNum(null, it) })) }
    (e.changes.rule ?: weekly)?.let { e.date to it }
}

/** The rule [day] follows: the series' own, or the latest pattern a FROM edit set on or before it. */
fun Recurrence?.inForceOn(day: LocalDate, edits: List<OccurrenceEdit>): Recurrence? = patternsOf(edits.sortedBy { it.created }).ruleOn(day) ?: this

private fun List<Pair<LocalDate?, Recurrence>>.ruleOn(day: LocalDate) = lastOrNull { (start, _) -> start != null && start <= day }?.second

/**
 * Whether [this] keeps a time of its own, which a whole-day item's occurrence has only when an edit
 * gave it one: placed by that time (the planner) and fired at it (reminders).
 */
val Occurrence.ownTime: Boolean
    get() = original.let { if (it == null) at.time != MIDNIGHT else at.time != it.time }

/** Whether [o] is at a time of its own: the item's set time ([setTime]), one its day's rule sets, or an edit's. */
fun Recurrence?.timed(o: Occurrence, edits: List<OccurrenceEdit>, setTime: Boolean): Boolean =
    setTime || o.ownTime || inForceOn(o.original?.date ?: o.at.date, edits)?.setsTimes == true

/**
 * One device's version in a clash: [latest] is its newest edit on the place, [made] every edit of it the other side had
 * not seen, and [changes] the schedule fields those set, the newest of each.
 */
data class ClashSide(val latest: OccurrenceEdit, val made: Set<String>, val changes: EditChanges)

/** Two versions of one place that a person must settle (SPEC:R73); the [later] applies meanwhile. [seen] is what an edit that settles them has seen. */
data class EditClash(val earlier: ClashSide, val later: ClashSide, val seen: Set<String>)

/**
 * The live edits that clash (ADR 11, SPEC:R73): OCCURRENCE or FROM edits on the same place, made on different devices,
 * neither having seen the other, that cannot both hold ([against]). Each side is asked about once, as its latest edit
 * with all it set (SPEC:R260). An edit that has seen both settles them. A person is asked; until then the later stamp
 * applies. [edits] are a series' as it follows them ([Series.follow]), so two made on one occurrence before and after its
 * time changed meet.
 */
fun clashes(edits: List<OccurrenceEdit>): List<EditClash> =
    edits.filter { it.scope == EditScope.OCCURRENCE || it.scope == EditScope.FROM }.groupBy { it.place }.values.flatMap { here ->
        val known = here.associate { it.id to here.knownTo(it) }
        val latest = here.filter { e -> here.none { it.id != e.id && e.id in known.getValue(it.id) } }.sortedBy { it.created }
        latest.flatMapIndexed { i, a ->
            latest.drop(i + 1).mapNotNull { b ->
                val ofA = known.getValue(a.id) + a.id
                val ofB = known.getValue(b.id) + b.id
                val earlier = ClashSide(a, ofA - ofB, here.filter { it.id in ofA && it.id !in ofB }.schedule())
                val later = ClashSide(b, ofB - ofA, here.filter { it.id in ofB && it.id !in ofA }.schedule())
                if (earlier.changes.against(later.changes, a.scope) && a.created.device != b.created.device) EditClash(earlier, later, ofA + ofB) else null
            }
        }
    }

/**
 * Whether two versions of one place cannot both hold (SPEC:R73): they set a same schedule field to different values, or
 * one skips an occurrence the other moves, retimes or gives another length. Two that both skip it leave nothing to decide.
 */
private fun EditChanges.against(other: EditChanges, scope: EditScope): Boolean {
    val (x, y) = schedule to other.schedule
    val differ = (x.keys intersect y.keys).any { x[it] != y[it] }
    if (scope != EditScope.OCCURRENCE) return differ
    return when {
        skip == true && other.skip == true -> false
        skip == true -> y.isNotEmpty() || other.skip == false
        other.skip == true -> x.isNotEmpty() || skip == false
        else -> differ
    }
}

/** The ids [edit]'s author knew of on its place: those it had seen, and those the authors of these had. */
private fun List<OccurrenceEdit>.knownTo(edit: OccurrenceEdit): Set<String> {
    val byId = associateBy { it.id }
    val known = mutableSetOf<String>()
    val next = ArrayDeque(edit.seen)
    while (next.isNotEmpty()) {
        val id = next.removeFirst()
        if (known.add(id)) byId[id]?.let { next += it.seen }
    }
    return known
}

/** The skip and the schedule fields these edits set together, the newest of each; a rule and week days are each a whole pattern, so the newer replaces the other. */
fun List<OccurrenceEdit>.schedule(): EditChanges = sortedBy { it.created }.fold(EditChanges()) { set, e ->
    val c = e.changes
    set.copy(
        skip = c.skip ?: set.skip,
        movedTo = c.movedTo ?: set.movedTo,
        time = c.time ?: set.time,
        durationMin = c.durationMin ?: set.durationMin,
        rule = if (c.weekDays != null) null else c.rule ?: set.rule,
        weekDays = if (c.rule != null) null else c.weekDays ?: set.weekDays,
    )
}
