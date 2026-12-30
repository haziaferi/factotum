package com.hazia.factotum.data.item

import com.hazia.factotum.core.recurrence.ClashSide
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.format
import com.hazia.factotum.core.recurrence.inForceOn
import com.hazia.factotum.core.recurrence.schedule
import com.hazia.factotum.core.recurrence.setsTimes
import com.hazia.factotum.core.recurrence.timed
import com.hazia.factotum.core.schedule.OWN_RULE
import com.hazia.factotum.core.schedule.WhenEnd
import com.hazia.factotum.core.schedule.day
import com.hazia.factotum.core.schedule.minutes
import com.hazia.factotum.core.schedule.moment
import com.hazia.factotum.core.schedule.patternText
import com.hazia.factotum.core.schedule.placeText
import com.hazia.factotum.core.schedule.text
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.page.pageOfRowTask
import com.hazia.factotum.data.sync.RecordCodec
import com.hazia.factotum.data.sync.readChunked
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * A change made on two devices apart that a person must settle (SPEC:R23, R260), as a card reads it: the item's [title],
 * the occurrences it is [about] when it is not the whole item (SPEC:R73), and each side's version in words.
 */
data class Clash(
    /** Names the question, whatever its two versions are. */
    val id: String,
    val title: String,
    val about: String?,
    /** This device's version: the one it holds, or for an occurrence the edit made here, else the one it shows meanwhile. */
    val mine: String,
    val theirs: String,
    /** Whether "Keep both" can be answered. */
    val canKeepBoth: Boolean,
    /** Which two versions were read, so an answer never takes one the person was not shown. */
    val versions: String,
)

/** Every clash waiting for a person, on whole items and on their occurrences, and its answer. */
internal class ClashRepository(
    db: FactotumDatabase,
    private val items: ItemRepository,
    private val occurrences: OccurrenceRepository,
    /** This device's sync identity, which names the edits made here. */
    private val device: String,
    private val now: () -> LocalDateTime,
) {
    private val dao = db.itemDao()
    private val sync = db.syncDao()

    suspend fun clashes(): List<Clash> = waiting().map { it.clash }

    /**
     * Answers [clash]; false, and nothing changed, when it is settled already or either version is another than the one
     * [clash] showed, as after a sync while the card was open.
     */
    suspend fun answer(clash: Clash, answer: Answer): Boolean {
        val now = waiting().firstOrNull { it.clash.id == clash.id && it.clash.versions == clash.versions } ?: return false
        now.settle(answer)
        return true
    }

    private class Waiting(val clash: Clash, val settle: suspend (Answer) -> Unit)

    private suspend fun waiting(): List<Waiting> = wholeItems() + ofOccurrences()

    /** An item both sides deleted, or one changed here to what the other side has, has nothing to decide and is left out. */
    private suspend fun wholeItems(): List<Waiting> {
        val asked = items.questions().filter { it.group == SCHEDULE }
        val held = readChunked(asked.map { it.itemId }) { dao.items(it) }.associateBy { it.id }
        val theirs = readChunked(asked.map { it.itemId }) { sync.asks(it) }.associate { (it.id to it.grp) to RecordCodec.decodeGroup(it.theirs) }
        return asked.mapNotNull { q ->
            val row = held.getValue(q.itemId).toRow()
            val other = theirs.getValue(q.itemId to q.group)
            val mine = row.toItemEntity().toItem()
            val their = row.copy(groups = row.groups + (SCHEDULE to other)).toItemEntity().toItem()
            if (mine.deleted && their.deleted) return@mapNotNull null
            if (row.groups.getValue(SCHEDULE).values == other.values) return@mapNotNull null
            val (mineText, theirText) = versionTexts(mine, their, now().date)
            // A copy of a version in the Trash would be one more item in the Trash, and a row's task keeps one date (SPEC:R164).
            val both = !mine.deleted && !their.deleted && pageOfRowTask(q.itemId) == null
            Waiting(Clash("item:${q.itemId}", mine.title, null, mineText, theirText, both, versions(row.groups.getValue(SCHEDULE), other))) { items.answer(q, it) }
        }
    }

    private fun versions(mine: Group, theirs: Group) = "${mine.stamp} ${theirs.stamp}"

    /**
     * One card a place, for the version made here when there is one. A question no answer to would change anything, on an
     * occurrence the series no longer has, is left out, and one on an item in the Trash until it is restored.
     */
    private suspend fun ofOccurrences(): List<Waiting> {
        val asked = occurrences.questions().groupBy { it.itemId to it.clash.later.latest.place }.values
            .map { here -> here.firstOrNull { q -> made(q.clash.earlier) || made(q.clash.later) } ?: here.first() }
        val held = readChunked(asked.map { it.itemId }.distinct()) { dao.items(it) }.filter { it.deletedAt == null }.associateBy { it.id }
        val read = now().date
        return asked.mapNotNull { q ->
            val item = held[q.itemId] ?: return@mapNotNull null
            val edits = occurrences.editsOf(item)
            val (mine, theirs) = if (made(q.clash.earlier)) q.clash.earlier to q.clash.later else q.clash.later to q.clash.earlier
            val here = edits.filter { it.place == mine.latest.place }
            // Each side as its answer leaves it, so the card never says what an answer does not do.
            val texts = listOf(mine, theirs).map { side ->
                val version = occurrences.version(item, edits, q.clash, side)
                val first = side.latest.date
                if (first != null) (here + side.latest.copy(changes = version.changes, created = Stamp(Long.MAX_VALUE, device))).schedule().patternText(first, item.dtstart()?.time.takeIf { item.startTime != null }, read)
                else if (version.skipped) SKIPPED
                else version.result?.let { it.text(item.recurrence().timed(it, edits, item.startTime != null), item.durationMin, read) } ?: return@mapNotNull null
            }
            val timed = item.startTime != null || mine.latest.at?.let { item.recurrence().inForceOn(it.date, edits)?.setsTimes } == true
            val place = mine.latest.placeText(timed, read)
            val versions = (texts + q.clash.seen.sorted()).joinToString("\n")
            Waiting(Clash("edit:${q.itemId}:${mine.latest.place}", item.title, place, texts[0], texts[1], q.canKeepBoth, versions)) { answer ->
                occurrences.answer(q, when (answer) {
                    Answer.KEEP_MINE -> OccurrenceAnswer.Keep(mine.latest.id)
                    Answer.TAKE_THEIRS -> OccurrenceAnswer.Keep(theirs.latest.id)
                    Answer.KEEP_BOTH -> OccurrenceAnswer.KeepBoth
                })
            }
        }
    }

    private fun made(side: ClashSide) = side.latest.created.device == device
}

/**
 * Both versions' schedules in words that tell them apart, as [read] on a day: what the sentence does not say is named where
 * the two differ, also when the sentences do.
 */
internal fun versionTexts(mine: Item, theirs: Item, read: LocalDate): Pair<String, String> {
    val texts = SCHEDULE_DETAIL.map { detail -> detail(mine, read) to detail(theirs, read) }
    val (a, b) = texts[maxOf(leastDetail(mine, theirs, read), texts.indexOfFirst { it.first != it.second })]
    fun Item.rest() = if (deleted) emptyList() else listOfNotNull(
        (due?.let { "due ${day(it, read)}" } ?: "no due date").takeIf { mine.due != theirs.due },
        pauseText(read).takeIf { mine.pauseText(read) != theirs.pauseText(read) },
        (durationMin?.let(::minutes) ?: "no length").takeIf { mine.durationMin != theirs.durationMin },
    )
    return (listOf(a) + mine.rest()).joinToString(", ") to (listOf(b) + theirs.rest()).joinToString(", ")
}

/** A schedule in words, said ever more fully until two versions differ: the sentence, with its start, then with its years and its rule. */
private val SCHEDULE_DETAIL = listOf<(Item, LocalDate) -> String>({ i, read -> i.scheduleText(false, read) }, { i, read -> i.scheduleText(true, read) }, { i, read -> i.fullText(read) })

/** The first of [SCHEDULE_DETAIL] that leaves out no start, year or rule of its own the two differ in. */
private fun leastDetail(mine: Item, theirs: Item, read: LocalDate): Int {
    if (mine.deleted || theirs.deleted || mine.start == null || theirs.start == null) return 0
    fun differ(of: (Item) -> Any?): Boolean = of(mine).let { a -> of(theirs).let { b -> a != null && b != null && a != b } }
    return when {
        differ { it.startLeftOut(read)?.year } || differ { it.endingLeftOut(read)?.year } || differ { it.ownRule() } -> 2
        differ { it.start } -> 1
        else -> 0
    }
}

private fun Item.scheduleText(whole: Boolean, read: LocalDate): String {
    if (deleted) return IN_TRASH
    val start = start ?: return NO_DATE
    return sentence()?.text(read, showStart = whole && recurrence != null) ?: (OWN_RULE + if (whole) ", starting ${moment(start, at, read)}" else "")
}

/** The sentence with the years of its start and end where it leaves them out, and what a rule of its own holds. */
private fun Item.fullText(read: LocalDate): String {
    if (deleted || start == null) return scheduleText(true, read)
    val years = listOfNotNull(
        startLeftOut(read)?.let { "${if (recurrence == null) "in" else "from"} ${it.year}" },
        endingLeftOut(read)?.let { "ending ${day(it)} ${it.year}" },
    )
    return (listOf(scheduleText(true, read)) + years + listOfNotNull(ownRule())).joinToString(", ")
}

/**
 * The end as the sentence says it, also one that several rules share: a window past midnight stores its last night's,
 * on the day after (SPEC:R249).
 */
private fun Item.ending(): LocalDate? = (sentence()?.end as? WhenEnd.Until)?.date ?: recurrence?.until?.date

/** The start, when the words read on [read] leave out its year: one over a year away is said with it (SPEC:R249). */
private fun Item.startLeftOut(read: LocalDate): LocalDate? = start?.takeUnless { it.saysYear(read) }

/** The end, when the words leave out its year, or the end itself as for a rule of its own. */
private fun Item.endingLeftOut(read: LocalDate): LocalDate? = ending()?.takeIf { sentence() == null || !it.saysYear(read) }

private fun LocalDate.saysYear(read: LocalDate) = day(this, read) != day(this)

private fun Item.ownRule(): String? = recurrence?.takeIf { sentence() == null }?.ownText()

private val Recurrence.until: LocalDateTime?
    get() = when (this) {
        is Recurrence.Rule -> rule.until
        is Recurrence.RandomDays -> until
        is Recurrence.RandomWindow -> until
        else -> null
    }

/** A rule the sentence cannot say, by what sets it apart: a planned habit's times, or the rule as iCalendar writes it. */
private fun Recurrence.ownText(): String = when (this) {
    is Recurrence.Planned -> text()
    is Recurrence.Rule -> rule.format()
    is Recurrence.RuleSet -> rules.joinToString(" and ") { it.format() }
    else -> toString()
}

private fun Item.pauseText(read: LocalDate) =
    pauseFrom?.let { from -> "paused from ${day(from, read)}" + (pauseUntil?.let { " to ${day(it, read)}" } ?: "") } ?: "not paused"

/** Provisional (SPEC:R07): a version that deleted the item, as the toast after Delete reads. */
internal const val IN_TRASH = "Moved to the Trash"
internal const val NO_DATE = "No date"

/** A version that skipped the occurrence (SPEC:R260). */
internal const val SKIPPED = "Skipped"
