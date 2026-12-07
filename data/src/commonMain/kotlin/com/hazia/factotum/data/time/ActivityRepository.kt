package com.hazia.factotum.data.time

import com.hazia.factotum.core.time.GoalPeriod
import com.hazia.factotum.core.time.goalDays
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.settings.PersonalSettings
import com.hazia.factotum.data.item.DETAILS
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.MIDNIGHT
import com.hazia.factotum.data.item.SCHEDULE
import com.hazia.factotum.data.item.WHOLE
import com.hazia.factotum.data.item.itemRow
import com.hazia.factotum.data.item.schedule
import com.hazia.factotum.data.tracker.GOAL
import com.hazia.factotum.data.label.resolver
import com.hazia.factotum.data.sync.readChunked
import com.hazia.factotum.data.tracker.goalRow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/** An activity; [labelId] is its label (Chronicle's category) as it reads now: a merged one's successor, none once deleted. */
data class Activity(val id: String, val name: String, val icon: String?, val color: Long?, val sortOrder: Double?, val labelId: String? = null)

/** A goal on an activity's time against its target, in whole minutes, as Chronicle shows it. */
data class TimeGoalProgress(val minutes: Long, val targetMinutes: Long)

/**
 * Activities (Chronicle's, ADR 07): items of kind ACTIVITY, timed through [TimeRepository], with
 * goals on their time. Deleting one moves it to the Trash with its time and goals (Chronicle), and a
 * restore brings them back; Delete forever takes them for good (owner, 2026-10-09, reversing the
 * rule of 2026-10-02 that none was ever deleted for good).
 */
internal class ActivityRepository(
    db: FactotumDatabase,
    private val writes: LocalWrites,
    private val newId: () -> String,
    private val personal: PersonalSettings,
    /** The wall clock as a local date-time: a deleted activity's running timer stops then. */
    private val now: () -> LocalDateTime = ::localNow,
) {
    private val items = db.itemDao()
    private val times = db.timeDao()
    private val goals = db.trackerDao()
    private val labelDao = db.labelDao()
    private val time = TimeRepository(db, writes, newId, personal)
    private val clock = writes.clock

    suspend fun create(name: String, icon: String? = null, color: Long? = null): String {
        val id = newId()
        writes.write(mapOf(ITEM to listOf(id))) { store ->
            val s = clock.tick()
            val row = itemRow(id, s, ItemKind.ACTIVITY, name, null, schedule(null, null, null, null, null), null, 0, null)
                .edit(DETAILS, s, mapOf("icon" to icon, "color" to color))
            writes.merger.created(store, row)
        }
        return id
    }

    /** The live activities in their manual order. */
    suspend fun activities(): List<Activity> {
        val label = resolver(labelDao.allLabels())
        return items.liveActivities().map { Activity(it.id, it.title, it.icon, it.color, it.sortOrder, label(it.labelId)) }
    }

    /**
     * Moves [id] to the Trash with its live spans and goals, in one write and one stamp (Chronicle's
     * `ActivityRepository.delete`). Its running timers stop first, as a deleted item's do (owner,
     * 2026-10-02), so a restore brings them back ended, not running.
     */
    suspend fun delete(id: String) = writes.write({
        activity(id)
        mapOf(ITEM to listOf(id), TIME_SPAN to times.liveSpansOf(listOf(id)), GOAL to goals.goalsOf(ACTIVITY, id).map { it.id })
    }) { store, targets ->
        val s = clock.tick()
        endRunning(store, targets.getValue(TIME_SPAN), now(), s)
        store.put(requireNotNull(store.row(id)) { "no activity $id" }.edit(SCHEDULE, s, mapOf("deleted_at" to s.hlc)))
        for (span in targets.getValue(TIME_SPAN)) store.put(requireNotNull(store.row(span)).edit(GONE, s, mapOf("deleted_at" to s.hlc)))
        for (goal in targets.getValue(GOAL)) store.put(requireNotNull(store.row(goal)).edit(WHOLE, s, mapOf("deleted_at" to s.hlc)))
    }

    /**
     * Restores [id] from the Trash with the spans and goals its deletion took, in that one stamp; a
     * span deleted by hand before stays deleted. A new stamp, so it syncs as any edit does.
     */
    suspend fun restore(id: String) = writes.write({
        val a = requireNotNull(items.items(listOf(id)).singleOrNull()?.takeIf { it.kind == ACTIVITY && it.deletedAt != null }) { "activity $id is not in the Trash" }
        mapOf(
            ITEM to listOf(id),
            TIME_SPAN to readChunked(times.everySpanOf(listOf(id))) { times.spans(it) }.filter { it.deletedAt == a.deletedAt }.map { it.id },
            GOAL to goals.goals(goals.everyGoalOf(ACTIVITY, id)).filter { it.deletedAt == a.deletedAt }.map { it.id },
        )
    }) { store, targets ->
        val s = clock.tick()
        store.put(requireNotNull(store.row(id)).edit(SCHEDULE, s, mapOf("deleted_at" to null)))
        for (span in targets.getValue(TIME_SPAN)) store.put(requireNotNull(store.row(span)).edit(GONE, s, mapOf("deleted_at" to null)))
        for (goal in targets.getValue(GOAL)) store.put(requireNotNull(store.row(goal)).edit(WHOLE, s, mapOf("deleted_at" to null)))
    }

    /** The activities in the Trash. */
    suspend fun trashed(): List<Activity> {
        val label = resolver(labelDao.allLabels())
        return items.deletedItems().filter { it.kind == ACTIVITY }.map { Activity(it.id, it.title, it.icon, it.color, it.sortOrder, label(it.labelId)) }
    }

    /**
     * "Delete forever", from the Trash (owner, 2026-10-09): the purge travels; its spans go by the
     * foreign key, so its labels' time totals shrink, and its goals, which name it without one
     * (Chronicle), are purged with it.
     */
    suspend fun purge(id: String) = writes.write({
        requireNotNull(items.items(listOf(id)).singleOrNull()?.takeIf { it.kind == ACTIVITY && it.deletedAt != null }) { "only an activity in the Trash is deleted forever" }
        mapOf(ITEM to listOf(id), GOAL to goals.everyGoalOf(ACTIVITY, id))
    }) { store, targets ->
        writes.merger.purge(store, id)
        targets.getValue(GOAL).forEach { writes.merger.purge(store, it) }
    }

    /** A goal on [activityId]'s time: [minutes] a [period], or once within the last 400 days for a [milestone]. */
    suspend fun addGoal(activityId: String, period: GoalPeriod, minutes: Long, milestone: Boolean = false): String {
        activity(activityId)
        val id = newId()
        writes.write(mapOf(GOAL to listOf(id))) { store ->
            writes.merger.created(store, goalRow(id, clock.tick(), ACTIVITY, activityId, period.name, minutes.toDouble(), if (milestone) "MILESTONE" else "RECURRING"))
        }
        return id
    }

    /** [goalId]'s progress on [today] at [now]: the time its window's days hold, overlaps once. */
    suspend fun progress(goalId: String, today: LocalDate, now: LocalDateTime): TimeGoalProgress {
        val goal = requireNotNull(goals.goals(listOf(goalId)).singleOrNull()?.takeIf { it.targetType == ACTIVITY && it.deletedAt == null }) { "no activity goal $goalId" }
        val days = goalDays(GoalPeriod.valueOf(goal.period), goal.kind == "MILESTONE", today)
        return TimeGoalProgress(time.total(days, now, goal.targetId) / 60, goal.value.toLong())
    }

    private suspend fun activity(id: String) =
        requireNotNull(items.items(listOf(id)).singleOrNull()?.takeIf { it.kind == ACTIVITY && it.deletedAt == null }) { "no activity $id" }
}

private val ACTIVITY = ItemKind.ACTIVITY.name
