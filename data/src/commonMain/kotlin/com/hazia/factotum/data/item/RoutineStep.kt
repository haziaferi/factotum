package com.hazia.factotum.data.item

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.hazia.factotum.core.habit.StepTiming
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp

internal const val ROUTINE_STEP = "routine_step"

/** A step's membership group: in its routine, or left (SPEC:R221). */
internal const val MEMBER = "member"

/** A step's place in its routine's order (SPEC:R95, R221). */
internal const val ORDER = "order"

/** Whether a step comes up at its time or in its turn (SPEC:R244). */
internal const val TIMING = "timing"

/** The id of [habitId]'s step in the routine [ifId]: one per pair, so two devices adding it make one row. */
internal fun stepId(ifId: String, habitId: String) = "$ifId:$habitId"

/**
 * A habit as a step of a routine (SPEC:R221, owner 2026-12-06): a habit can be a step of several
 * routines, each of its occurrences belonging to the one whose window holds it. The pair is fixed;
 * membership, order and timing are groups of their own, so leaving, reordering and switching a
 * step's timing on two devices apart all stand. Named without foreign keys, as a habit names its if.
 */
@Entity(tableName = ROUTINE_STEP, indices = [Index("if_id"), Index("habit_id")])
internal data class RoutineStepEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "if_id") val ifId: String,
    @ColumnInfo(name = "habit_id") val habitId: String,
    val hlc: Long,
    val device: String,
    val member: Long,
    @ColumnInfo(name = "member_hlc") val memberHlc: Long,
    @ColumnInfo(name = "member_device") val memberDevice: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Double,
    @ColumnInfo(name = "order_hlc") val orderHlc: Long,
    @ColumnInfo(name = "order_device") val orderDevice: String,
    val timing: String? = null,
    @ColumnInfo(name = "timing_hlc") val timingHlc: Long? = null,
    @ColumnInfo(name = "timing_device") val timingDevice: String? = null,
) {
    val isMember: Boolean get() = member == 1L

    /** The step's timing as set, or null for its default: at its time when timed (SPEC:R244). */
    val stepTiming: StepTiming? get() = timing?.let(StepTiming::valueOf)
}

internal fun routineStepTable(dao: ItemDao) =
    EntityTable(dao::steps, dao::allSteps, dao::putSteps, dao::deleteSteps, RoutineStepEntity::toRow, Row::toStepEntity) { emptyList() }

internal fun RoutineStepEntity.toRow() = Row(ROUTINE_STEP, id, listOfNotNull(
    WHOLE to Group(Stamp(hlc, device), mapOf("if_id" to ifId, "habit_id" to habitId)),
    MEMBER to Group(Stamp(memberHlc, memberDevice), mapOf("member" to member)),
    ORDER to Group(Stamp(orderHlc, orderDevice), mapOf("sort_order" to sortOrder)),
    timingHlc?.let { TIMING to Group(Stamp(it, requireNotNull(timingDevice)), mapOf("timing" to timing)) },
).toMap())

/** Throws when [this] is not a step this version can read: a timing it does not know, or a pair its id does not name. */
internal fun Row.toStepEntity(): RoutineStepEntity {
    val w = groups.getValue(WHOLE)
    val m = groups.getValue(MEMBER)
    val o = groups.getValue(ORDER)
    val t = groups[TIMING]
    val ifId = w.values["if_id"] as String
    val habitId = w.values["habit_id"] as String
    require(id == stepId(ifId, habitId)) { "step $id does not name $ifId and $habitId" }
    val timing = t?.values?.get("timing") as String?
    require(timing == null || StepTiming.entries.any { it.name == timing }) { "not a step timing: $timing" }
    return RoutineStepEntity(
        id, ifId, habitId, w.stamp.hlc, w.stamp.device,
        (m.values["member"] as Number).toLong(), m.stamp.hlc, m.stamp.device,
        (o.values["sort_order"] as Number).toDouble(), o.stamp.hlc, o.stamp.device,
        timing, t?.stamp?.hlc, t?.stamp?.device,
    )
}

/** A new step row: [habitId] in [ifId] at [order], all its groups at [s]. */
internal fun stepRow(ifId: String, habitId: String, order: Double, s: Stamp, timing: StepTiming? = null) = Row(ROUTINE_STEP, stepId(ifId, habitId), listOfNotNull(
    WHOLE to Group(s, mapOf("if_id" to ifId, "habit_id" to habitId)),
    MEMBER to Group(s, mapOf("member" to 1L)),
    ORDER to Group(s, mapOf("sort_order" to order)),
    timing?.let { TIMING to Group(s, mapOf("timing" to it.name)) },
).toMap())
