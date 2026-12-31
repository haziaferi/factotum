package com.hazia.factotum.alarm

import com.hazia.factotum.core.habit.dayOf
import com.hazia.factotum.core.schedule.day
import com.hazia.factotum.data.Ring
import com.hazia.factotum.ui.hhmm
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** What an upcoming notice offers besides "Later" (SPEC:R225). */
enum class NoticeAction { SKIP_TODAY, OPEN, SKIP_THIS }

/**
 * One upcoming notice (SPEC:R225): [rings] are the firings it names, soonest first, one for a lone notice or a
 * notice kept apart, one or more for merged reminders on one occurrence. It comes the soonest one's lead before
 * that firing, as loud as that reminder says.
 */
data class UpcomingNotice(val rings: List<Ring>, val action: NoticeAction) {
    val first: Ring get() = rings.first()

    /** Its firings as "reminder@firing", the way a snooze names a firing (SPEC:R57): what it was posted for. */
    val members: List<String> get() = rings.map(::member)

    /** The notice's own name: the same firings make the same notice, on every refresh. */
    val key: String get() = members.joinToString(",")

    fun moment(zone: TimeZone): Instant = first.at.toInstant(zone) - first.upcoming.leadMin.minutes
}

/** A firing as a notice names it: its reminder and the firing it stands for, which a snooze keeps (SPEC:R57). */
fun member(ring: Ring): String = "${ring.reminderId}@${ring.of}"

object Notices {
    /**
     * The notices [upcoming] firings carry (SPEC:R225). A reminder whose notice is off has none. A reminder kept
     * apart, on an item with another reminder whose notice is on, gets its own with "Skip this alarm", whether or
     * not the other's firing is among these. The rest of an item's, the one reminder with its notice on or those
     * that merge, share one notice per occurrence, which offers "Skip for today" on a repeating item and "Open" on
     * a one-off.
     */
    fun of(upcoming: List<Ring>): List<UpcomingNotice> {
        val (apart, shared) = upcoming.filter { it.upcoming.on }.partition { it.keptApart }
        return (
            apart.map { UpcomingNotice(listOf(it), NoticeAction.SKIP_THIS) } +
                shared.groupBy { it.itemId to it.occurrence }.values.map { rings ->
                    UpcomingNotice(rings.sortedWith(compareBy({ r -> r.at }, { r -> r.reminderId })), if (rings.first().repeats) NoticeAction.SKIP_TODAY else NoticeAction.OPEN)
                }
            ).sortedWith(compareBy({ it.first.at }, { it.key }))
    }

    /**
     * The notices whose alarm a refresh at [now] sets: those whose moment is still to come, so a firing set or
     * synced inside its lead, or one whose moment passed while the phone was off, gets none (SPEC:R225). One
     * naming a firing a notice was already posted for is not set again: a merged notice's later firings, a skip
     * undone, a firing snoozed with "Later". Nor is one for a snoozed firing, which has rung or had its notice.
     *
     * Of an item's, or of a reminder's kept apart, only the next, as the refresh its alarm wakes sets the one after;
     * and those so soon after it that an alarm held back by the phone could pass over them.
     */
    fun toSet(notices: List<UpcomingNotice>, now: Instant, zone: TimeZone, posted: Set<String>): List<UpcomingNotice> =
        notices.filter { n -> n.moment(zone) > now && n.first.at == n.first.of && n.members.none { it in posted } }
            .groupBy { if (it.action == NoticeAction.SKIP_THIS) it.first.reminderId else it.first.itemId }.values
            .flatMap { of -> of.minOf { it.moment(zone) }.let { next -> of.filter { it.moment(zone) <= next + Steps.CLOSE } } }

    /** The day of the occurrence [notice] is about when it is not [today], both by the personal day that starts at [dayStart] (SPEC:R225, R94). */
    fun otherDay(notice: UpcomingNotice, today: LocalDate, dayStart: LocalTime): LocalDate? =
        (notice.first.day ?: dayOf(notice.first.at, dayStart)).takeIf { it != today }

    /**
     * The notice's text, posted on [today]: each firing's time, and the occurrence's day when that is another
     * (SPEC:R225): "19:00, for Tue 15 Dec". A firing on another day than today has its date, unless it is the only one and
     * the occurrence's day says it. Provisional wording (R07).
     */
    fun times(notice: UpcomingNotice, today: LocalDate = notice.first.at.date, dayStart: LocalTime = LocalTime(0, 0)): String {
        val other = otherDay(notice, today, dayStart)
        val times = notice.rings.joinToString(", ") { r ->
            val on = dayOf(r.at, dayStart)
            if (on == today || notice.rings.size == 1 && on == other) r.at.time.hhmm() else "${day(r.at.date)} ${r.at.time.hhmm()}"
        }
        return if (other == null) times else "$times, for ${day(other)}"
    }
}
