package com.hazia.factotum.data.reminder

import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.item.EntityTable
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.item.STATUS
import com.hazia.factotum.data.item.areMoments
import com.hazia.factotum.data.item.areTimes
import kotlinx.datetime.LocalDateTime

internal const val REMINDER = "reminder"
internal const val ALERT = "alert"
internal const val SNOOZE = "snooze"
internal const val UPCOMING = "upcoming"

internal fun reminderTable(dao: ReminderDao) =
    EntityTable(dao::reminders, dao::allReminders, dao::putReminders, dao::deleteReminders, ReminderEntity::toRow, Row::toReminderEntity, {
        areTimes(it.anchorTime)
        areMoments(it.snoozedUntil, it.snoozedFrom)
    }) {
        listOf(ITEM to it.itemId)
    }

internal fun ReminderEntity.toRow() = Row(REMINDER, id, mapOf(
    ALERT to Group(Stamp(alertHlc, alertDevice), mapOf(
        "item_id" to itemId, "offset_min" to offsetMin, "anchor_time" to anchorTime, "alert_kind" to alertKind,
        "nag_repeats" to nagRepeats, "nag_minutes" to nagMinutes, "sound" to sound, "vibration" to vibration,
        "mode" to mode, "skin" to skin, "exact" to exact, "deleted_at" to deletedAt,
    )),
    STATUS to Group(Stamp(statusHlc, statusDevice), mapOf("snoozed_until" to snoozedUntil, "snoozed_from" to snoozedFrom)),
) + listOfNotNull(
    snoozeHlc?.let { SNOOZE to Group(Stamp(it, requireNotNull(snoozeDevice)), mapOf("snooze_min" to snoozeMin)) },
    upcomingHlc?.let {
        UPCOMING to Group(Stamp(it, requireNotNull(upcomingDevice)), mapOf(
            "upcoming_on" to upcomingOn, "upcoming_lead_min" to upcomingLeadMin, "upcoming_loudness" to upcomingLoudness,
            "upcoming_merge" to upcomingMerge, "upcoming_silenced" to upcomingSilenced,
        ))
    },
))

/** Throws when [this] lacks a reminder's groups or holds a value of the wrong type. */
internal fun Row.toReminderEntity(): ReminderEntity {
    val a = groups.getValue(ALERT)
    val s = groups.getValue(STATUS)
    // A line from before snooze lengths has no such group (SPEC:R226, R41), and snoozes the default.
    val z = groups[SNOOZE]
    val snoozeMin = z?.values?.get("snooze_min") as Long?
    require(z == null || snoozeMin in SNOOZE_MINUTES) { "not a snooze length: $snoozeMin" }
    // A line from before upcoming notices has no such group (SPEC:R225, R41), and reads Upcoming.before.
    val u = groups[UPCOMING]
    val lead = u?.values?.get("upcoming_lead_min") as Long?
    val loudness = u?.values?.get("upcoming_loudness") as String?
    val silenced = u?.values?.get("upcoming_silenced") as String?
    require(u == null || u.values["upcoming_on"] is Boolean && u.values["upcoming_merge"] is Boolean) { "an upcoming group without its choices" }
    require(u == null || lead in UPCOMING_LEAD_MINUTES) { "not an upcoming lead: $lead" }
    require(u == null || Loudness.entries.any { it.name == loudness }) { "not a loudness: $loudness" }
    require(silenced == null || runCatching { LocalDateTime.parse(silenced) }.isSuccess) { "not a firing: $silenced" }
    return ReminderEntity(
        id = id,
        itemId = a.values["item_id"] as String,
        offsetMin = a.values["offset_min"] as Long,
        anchorTime = a.values["anchor_time"] as String?,
        alertKind = a.values["alert_kind"] as String,
        nagRepeats = a.values["nag_repeats"] as Long,
        nagMinutes = a.values["nag_minutes"] as Long?,
        sound = a.values["sound"] as String?,
        vibration = a.values["vibration"] as String?,
        mode = a.values["mode"] as String,
        skin = a.values["skin"] as String?,
        exact = a.values["exact"] as Boolean,
        deletedAt = a.values["deleted_at"] as Long?,
        alertHlc = a.stamp.hlc,
        alertDevice = a.stamp.device,
        snoozedUntil = s.values["snoozed_until"] as String?,
        snoozedFrom = s.values["snoozed_from"] as String?,
        statusHlc = s.stamp.hlc,
        statusDevice = s.stamp.device,
        snoozeMin = snoozeMin,
        snoozeHlc = z?.stamp?.hlc,
        snoozeDevice = z?.stamp?.device,
        upcomingOn = u?.values?.get("upcoming_on") as Boolean?,
        upcomingLeadMin = lead,
        upcomingLoudness = loudness,
        upcomingMerge = u?.values?.get("upcoming_merge") as Boolean?,
        upcomingSilenced = silenced,
        upcomingHlc = u?.stamp?.hlc,
        upcomingDevice = u?.stamp?.device,
    )
}
