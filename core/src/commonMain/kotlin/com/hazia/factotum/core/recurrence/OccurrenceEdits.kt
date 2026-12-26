package com.hazia.factotum.core.recurrence

import com.hazia.factotum.core.sync.Stamp
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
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
 * is that week's days. [block] places a habit's occurrences in another time block, or in none
 * (ADR 06); it is not a schedule field, so it merges silently. [others] holds Tendril's remaining
 * habit fields (sort_order, rule_patch, pause) as raw JSON, so nothing a peer wrote is lost.
 */
data class EditChanges(
    val skip: Boolean = false,
    val movedTo: LocalDate? = null,
    val time: LocalTime? = null,
    val durationMin: Long? = null,
    val title: String? = null,
    val rule: Recurrence? = null,
    val weekDays: Set<DayOfWeek>? = null,
    val block: Patch<String?>? = null,
    val others: Map<String, String> = emptyMap(),
) {
    /** The fields that decide when an occurrence happens (ADR 11), with their values: what a clash is about. */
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
 * the day (DAY), the week's Monday (WEEK) or the first day (FROM); [days] narrow WEEK and FROM.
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
 * field (ADR 11). DAY, WEEK and FROM edits reach occurrences where they are at that point, added
 * ones too, as `tools/occurrence_sim.py` applies them. Each occurrence shows the series' current
 * [title] and [durationMin] except where an edit sets them, so renaming a series renames its moved
 * occurrences. A moved occurrence is one occurrence, so two concurrent moves still leave one.
 * [lastDone] and [dayStart] are [occurrences]'.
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
    dayStart: LocalTime? = null,
): List<Occurrence> {
    val ordered = edits.sortedBy { it.created }
    val patterns = patternsOf(ordered)
    fun series(a: LocalDateTime, b: LocalDateTime): List<LocalDateTime> {
        val segments = listOf<Pair<LocalDate?, Recurrence?>>(null to this) + patterns
        return segments.flatMapIndexed { i, (start, rule) ->
            val begin = start?.let { LocalDateTime(it, dtstart.time) } ?: dtstart
            val end = segments.drop(i + 1).mapNotNull { it.first }.minOrNull()?.let { LocalDateTime(it, MIDNIGHT) }
            val lo = maxOf(a, begin)
            val hi = minOf(b, end ?: b)
            if (lo >= hi) emptyList()
            else rule?.occurrences(itemId, begin, lo, hi, lastDone, dayStart) ?: listOf(begin).filter { it >= lo && it < hi }
        }.distinct().sorted()
    }

    // An occurrence moved or retimed into the window from outside it must be found too.
    val named = ordered.filter { it.scope == EditScope.OCCURRENCE && (it.changes.movedTo != null || it.changes.time != null) }
        .mapNotNull { it.at }.filter { it < from || it >= to }
        .filter { at -> series(at, LocalDateTime(at.date.plus(1, DateTimeUnit.DAY), at.time)).firstOrNull() == at }
    // Keyed by the series' date-time; an added occurrence is keyed by its edit, so it never replaces one.
    val shown: MutableMap<Any, Occurrence?> = (series(from, to) + named).distinct()
        .associateWith<LocalDateTime, Occurrence?> { Occurrence(it, it, title, durationMin) }.toMutableMap()

    // A confirmed week (the latest WEEK edit with week_days for it) is those days at the series'
    // time, in place of what the series gave, from the start on and, for a planned rule, on its own
    // days. It is laid out first, so every other edit reaches it whenever it was made (Tendril).
    for (confirm in ordered.filter { it.scope == EditScope.WEEK && it.changes.weekDays != null }.associateBy { it.date }.values) {
        val monday = requireNotNull(confirm.date)
        shown.entries.filter { (_, o) -> o != null && confirm.reaches(o.at) }.forEach { shown.remove(it.key) }
        for (day in requireNotNull(confirm.changes.weekDays)) {
            val confirmed = LocalDateTime(monday.plus(day.isoDayNumber - 1, DateTimeUnit.DAY), dtstart.time)
            val rule = patterns.ruleOn(confirmed.date) ?: this
            if (confirmed >= dtstart && (rule !is Recurrence.Planned || day in rule.days)) shown[confirmed] = Occurrence(confirmed, confirmed, title, durationMin)
        }
    }

    fun change(o: Occurrence, c: EditChanges): Occurrence? = if (c.skip) null else o.copy(
        at = LocalDateTime(c.movedTo ?: o.at.date, c.time ?: o.at.time),
        title = c.title ?: o.title,
        durationMin = c.durationMin ?: o.durationMin,
        block = c.block ?: o.block,
    )

    for (edit in ordered) {
        val c = edit.changes
        val at = edit.at
        when {
            edit.scope == EditScope.OCCURRENCE && at != null -> {
                shown[at]?.let { shown[at] = change(it, c) }
                // An added occurrence has no name but its date-time, by which one Done is for it too (SPEC:R72).
                if (c.skip) shown.entries.filter { (_, o) -> o != null && o.original == null && o.at == at }.forEach { shown[it.key] = null }
            }
            edit.scope == EditScope.EXTRA && at != null -> shown[edit.id] = if (c.skip) null else Occurrence(null, at, c.title ?: title, c.durationMin ?: durationMin, c.block)
            // A new pattern from a date was laid out by series(); its other fields apply like any FROM edit.
            else -> for ((key, o) in shown.entries.toList()) {
                if (o != null && edit.reaches(o.at)) shown[key] = change(o, c)
            }
        }
    }
    return shown.values.filterNotNull().filter { it.at >= from && it.at < to }.sortedWith(compareBy({ it.at }, { it.title }))
}

/**
 * The FROM edits that repeat the item differently from their date, in [ordered] (stamp) order: a
 * rule, or week_days as a weekly rule. Each day follows the latest-created one dated on or before
 * it; a new pattern starts afresh there.
 */
private fun patternsOf(ordered: List<OccurrenceEdit>): List<Pair<LocalDate?, Recurrence>> = ordered.mapNotNull { e ->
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
 * neither having seen the other, that set a same schedule field to different values. Each side is asked about once, as
 * its latest edit with all it set (SPEC:R260). An edit that has seen both settles them. A person is asked; until then
 * the later stamp applies.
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
                val (x, y) = earlier.changes.schedule to later.changes.schedule
                val differ = (x.keys intersect y.keys).any { x[it] != y[it] }
                if (differ && a.created.device != b.created.device) EditClash(earlier, later, ofA + ofB) else null
            }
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

/** The schedule fields these edits set together, the newest of each; a rule and week days are each a whole pattern, so the newer replaces the other. */
fun List<OccurrenceEdit>.schedule(): EditChanges = sortedBy { it.created }.fold(EditChanges()) { set, e ->
    val c = e.changes
    set.copy(
        movedTo = c.movedTo ?: set.movedTo,
        time = c.time ?: set.time,
        durationMin = c.durationMin ?: set.durationMin,
        rule = if (c.weekDays != null) null else c.rule ?: set.rule,
        weekDays = if (c.rule != null) null else c.weekDays ?: set.weekDays,
    )
}
