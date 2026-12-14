package com.hazia.factotum.alarm

import com.hazia.factotum.data.Ring
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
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
     */
    fun toSet(notices: List<UpcomingNotice>, now: Instant, zone: TimeZone, posted: Set<String>): List<UpcomingNotice> =
        notices.filter { n -> n.moment(zone) > now && n.first.at == n.first.of && n.members.none { it in posted } }

    /** A notice's alarm is set for its moment once the moment is this close. */
    val CLOSE: Duration = 2.minutes

    /** How long before its moment a step goes off at the latest. */
    private val MARGIN: Duration = 1.minutes

    /**
     * When a refresh at [now] sets the alarm for a notice due at [moment] (SPEC:R225). Some phones hold an exact
     * alarm back by up to three quarters of the time still to go (OxygenOS, at most an hour), so a far moment gets
     * a step instead: early enough that, held back that much, it still goes off [MARGIN] before the moment. The
     * refresh a step wakes sets the next one, and the last is asked for at most [CLOSE] ahead.
     */
    fun wakeAt(moment: Instant, now: Instant): Instant {
        val left = moment - now
        return if (left <= CLOSE) moment else now + (left - MARGIN) / 1.75
    }

    /** The notice's text: each firing's time, a later day's with its date (SPEC:R225). Provisional wording (R07). */
    fun times(notice: UpcomingNotice): String = notice.rings.joinToString(", ") { r -> clock(r.at, notice.first.at) }

    private fun clock(at: LocalDateTime, first: LocalDateTime): String =
        if (at.date == first.date) at.time.toString() else "${at.date} ${at.time}"
}
