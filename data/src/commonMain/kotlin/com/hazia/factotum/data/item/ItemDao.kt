package com.hazia.factotum.data.item

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.hazia.factotum.data.tracker.TrackerEntity

/**
 * ADR 02's one `item` table, in groups each with its own stamp ([toRow]):
 * - details: `kind`, `title`, `parent_id`, `sort_order`, and a habit's `tracker_id` and `block_id`;
 * - schedule (asks a person on a clash): dates, times, `due_date`, `deleted_at`, and ADR 04's
 *   recurrence columns ([recurrenceValues]), a habit's pause, and a habit's or a task's `duration_min`;
 * - status: `status`, `importance`, `capacity_rank`;
 * - labelled: `label_id`;
 * - picture, a habit's `if` (from versions before 32) and its energy, each once first set.
 *
 * Room cannot declare CHECK constraints, so the kind rules are triggers ([SchemaTriggers]).
 * The parent key is deferred: a sync import may bring a subtask before its parent.
 */
@Entity(
    tableName = "item",
    foreignKeys = [
        ForeignKey(ItemEntity::class, ["id"], ["parent_id"], onDelete = ForeignKey.CASCADE, deferred = true),
        // A habit goes with its tracker (owner, 2026-10-02).
        ForeignKey(TrackerEntity::class, ["id"], ["tracker_id"], onDelete = ForeignKey.CASCADE, deferred = true),
    ],
    indices = [Index("kind", "start_date", name = "item_kind_date"), Index("parent_id"), Index("tracker_id"), Index("label_id")],
)
internal data class ItemEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val title: String,
    @ColumnInfo(name = "parent_id") val parentId: String?,
    /** A HABIT's tracker, which its Logs are readings on (ADR 06); required on a habit, absent elsewhere. */
    @ColumnInfo(name = "tracker_id") val trackerId: String?,
    /** A HABIT's default time block (ADR 06, amended): where the planner places it. */
    @ColumnInfo(name = "block_id") val blockId: String?,
    /** An ACTIVITY's icon and colour (ADR 07); absent elsewhere. */
    val icon: String?,
    val color: Long?,
    /** The manual order of activities, of habits inside a time block (ADR 07) and of a bundle's tasks (SPEC:R263); fractional, as Tendril's, to fit one between two. */
    @ColumnInfo(name = "sort_order") val sortOrder: Double?,
    @ColumnInfo(name = "details_hlc") val detailsHlc: Long,
    @ColumnInfo(name = "details_device") val detailsDevice: String,
    @ColumnInfo(name = "start_date") val startDate: String?,
    @ColumnInfo(name = "start_time") val startTime: String?,
    @ColumnInfo(name = "end_date") val endDate: String?,
    @ColumnInfo(name = "end_time") val endTime: String?,
    @ColumnInfo(name = "due_date") val dueDate: String?,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
    @Embedded val repeat: RecurrenceColumns,
    /** A HABIT's pause; no end means until resumed (Tendril). */
    @ColumnInfo(name = "pause_from") val pauseFrom: String?,
    @ColumnInfo(name = "pause_until") val pauseUntil: String?,
    /** A HABIT's length, which the planner balances days by (ADR 06, amended), or a TASK's, which says how much of a day it takes (SPEC:R229). */
    @ColumnInfo(name = "duration_min") val durationMin: Long?,
    @ColumnInfo(name = "schedule_hlc") val scheduleHlc: Long,
    @ColumnInfo(name = "schedule_device") val scheduleDevice: String,
    @ColumnInfo(name = "schedule_settles_hlc") val scheduleSettlesHlc: Long?,
    @ColumnInfo(name = "schedule_settles_device") val scheduleSettlesDevice: String?,
    val status: String?,
    val importance: Long,
    @ColumnInfo(name = "capacity_rank") val capacityRank: Long?,
    @ColumnInfo(name = "status_hlc") val statusHlc: Long,
    @ColumnInfo(name = "status_device") val statusDevice: String,
    /**
     * An item's label (ADR 08, amended 2026-10-09: every kind carries one), in a group of its own.
     * No foreign key: readers take a deleted, purged or merged one as none or its successor (as
     * Tendril's habit label had none).
     */
    @ColumnInfo(name = "label_id") val labelId: String? = null,
    @ColumnInfo(name = "label_hlc", defaultValue = "0") val labelHlc: Long = 0,
    @ColumnInfo(name = "label_device", defaultValue = "''") val labelDevice: String = "",
    /**
     * The item's picture (SPEC:R220), which its reminders show, in a group of its own that exists
     * once a picture was first set ([pictureHlc] not null): its blob name and size, whether it is
     * kept at every firing or only until done, and the day the group was last written.
     */
    val picture: String? = null,
    @ColumnInfo(name = "picture_width") val pictureWidth: Long? = null,
    @ColumnInfo(name = "picture_height") val pictureHeight: Long? = null,
    @ColumnInfo(name = "picture_keep") val pictureKeep: Boolean? = null,
    @ColumnInfo(name = "picture_day") val pictureDay: String? = null,
    @ColumnInfo(name = "picture_hlc") val pictureHlc: Long? = null,
    @ColumnInfo(name = "picture_device") val pictureDevice: String? = null,
    /**
     * A habit's one if as a version before 32 named it (SPEC:R221), in a group of its own ([ifHlc]
     * not null once set): the `habit_if` row, without a foreign key. Since 32 a habit's routines are
     * its `routine_step` rows; this group is read only by the upgrade and by [bridgeLegacyIfs].
     */
    @ColumnInfo(name = "if_id") val ifId: String? = null,
    @ColumnInfo(name = "if_hlc") val ifHlc: Long? = null,
    @ColumnInfo(name = "if_device") val ifDevice: String? = null,
    /** A habit's energy level (SPEC:R222), in a group of its own; none reads as MID. */
    val energy: String? = null,
    @ColumnInfo(name = "energy_hlc") val energyHlc: Long? = null,
    @ColumnInfo(name = "energy_device") val energyDevice: String? = null,
    /** What a person wrote about the item (SPEC:R259), in a group of its own; null for none. */
    val notes: String? = null,
    @ColumnInfo(name = "notes_hlc") val notesHlc: Long? = null,
    @ColumnInfo(name = "notes_device") val notesDevice: String? = null,
)

/**
 * One resolved occurrence of a recurring task (ADR 02): an append-only log, one group. [occurrence] and
 * [occurrenceDay] name it, as [com.hazia.factotum.core.recurrence.OccurrenceName] says (SPEC:R50).
 */
@Entity(
    tableName = "completion",
    foreignKeys = [ForeignKey(ItemEntity::class, ["id"], ["item_id"], onDelete = ForeignKey.CASCADE, deferred = true)],
    indices = [Index("item_id")],
)
internal data class CompletionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    val occurrence: String,
    val status: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
    val hlc: Long,
    val device: String,
    @ColumnInfo(name = "occurrence_day") val occurrenceDay: String? = null,
)

/** Equipoise's G04 day: today's pending top-level tasks by capacity rank, at most N. Kept here so a test can read its plan. */
internal const val CAPACITY_QUERY =
    "SELECT * FROM item WHERE kind = 'TASK' AND start_date = :date AND status = 'PENDING' AND parent_id IS NULL " +
        "AND deleted_at IS NULL ORDER BY capacity_rank IS NULL, capacity_rank LIMIT :n"

@Dao
internal interface ItemDao {
    @Query("SELECT * FROM item WHERE id IN (:ids)")
    suspend fun items(ids: List<String>): List<ItemEntity>

    /** Parents before their subtasks, so a peer reading a snapshot meets a parent first. */
    @Query("SELECT * FROM item ORDER BY parent_id IS NOT NULL, id")
    suspend fun allItems(): List<ItemEntity>

    @Upsert
    suspend fun putItems(items: List<ItemEntity>)

    @Query("DELETE FROM item WHERE id IN (:ids)")
    suspend fun deleteItems(ids: List<String>)

    /** Every task that has a parent, and those parents, deleted ones too: what [TaskTree] is read from. */
    @Query(
        "SELECT id, parent_id, deleted_at, status, recurrence_kind FROM item " +
            "WHERE parent_id IS NOT NULL OR id IN (SELECT parent_id FROM item WHERE parent_id IS NOT NULL)",
    )
    suspend fun taskLinks(): List<TaskLink>

    /** Every item that names a picture (SPEC:R220), in the Trash too: what [com.hazia.factotum.data.image.BlobSync] and a backup carry. */
    @Query("SELECT * FROM item WHERE picture IS NOT NULL")
    suspend fun pictured(): List<ItemEntity>

    /** Everything in the Trash; [ItemRepository.trashed] picks what is shown there by itself. */
    @Query("SELECT * FROM item WHERE deleted_at IS NOT NULL ORDER BY id")
    suspend fun deletedItems(): List<ItemEntity>

    @Query("SELECT * FROM item WHERE tracker_id = :trackerId")
    suspend fun habitsOf(trackerId: String): List<ItemEntity>

    @Query("SELECT id FROM item WHERE tracker_id = :trackerId AND deleted_at IS NULL")
    suspend fun liveHabitsOf(trackerId: String): List<String>

    /**
     * What Today may show for the days to [to] (SPEC:R248), subtasks too, as some stand on their own (SPEC:R51): the
     * live tasks, events and standalone reminders that start by [to] and repeat or end on [from] or later; and the
     * one-off tasks and reminders from before, by their due date when they have no start, or due on [day], that are
     * open or had their status written from [since], in the clock's milliseconds, on.
     */
    @Query(
        "SELECT * FROM item WHERE deleted_at IS NULL AND kind IN ('TASK', 'EVENT', 'REMINDER') AND (" +
            "(start_date <= :to AND (recurrence_kind IS NOT NULL OR COALESCE(end_date, start_date) >= :from)) " +
            "OR (recurrence_kind IS NULL AND (status = 'PENDING' OR status_hlc >= :since) AND (COALESCE(start_date, due_date) <= :to OR due_date = :day)))",
    )
    suspend fun todayCandidates(from: String, to: String, day: String, since: Long): List<ItemEntity>

    /** One day's timeline: timed items in time order, then the whole-day ones; standalone reminders only when asked (ADR 03). */
    @Query(
        "SELECT * FROM item WHERE start_date = :date AND deleted_at IS NULL AND (kind <> 'REMINDER' OR :showReminders) " +
            "ORDER BY start_time IS NULL, start_time, id",
    )
    suspend fun day(date: String, showReminders: Boolean): List<ItemEntity>

    @Query(CAPACITY_QUERY)
    suspend fun capacity(date: String, n: Int): List<ItemEntity>

    @Query("SELECT * FROM completion WHERE id IN (:ids)")
    suspend fun completions(ids: List<String>): List<CompletionEntity>

    @Query("SELECT * FROM completion ORDER BY id")
    suspend fun allCompletions(): List<CompletionEntity>

    /** The tasks rows of databases are (rows as tasks), live or not. */
    @Query("SELECT * FROM item WHERE id LIKE 'rowtask:%'")
    suspend fun rowTasks(): List<ItemEntity>

    @Query("SELECT * FROM completion WHERE item_id = :itemId AND deleted_at IS NULL ORDER BY occurrence")
    suspend fun completionsOf(itemId: String): List<CompletionEntity>

    @Query("SELECT * FROM completion WHERE item_id IN (:itemIds) AND deleted_at IS NULL ORDER BY occurrence")
    suspend fun completionsOfItems(itemIds: List<String>): List<CompletionEntity>

    @Upsert
    suspend fun putCompletions(completions: List<CompletionEntity>)

    @Query("DELETE FROM completion WHERE id IN (:ids)")
    suspend fun deleteCompletions(ids: List<String>)

    @Query("SELECT * FROM occurrence_edit WHERE id IN (:ids)")
    suspend fun edits(ids: List<String>): List<OccurrenceEditEntity>

    @Query("SELECT * FROM occurrence_edit ORDER BY created_hlc, created_device")
    suspend fun allEdits(): List<OccurrenceEditEntity>

    @Upsert
    suspend fun putEdits(edits: List<OccurrenceEditEntity>)

    @Query("DELETE FROM occurrence_edit WHERE id IN (:ids)")
    suspend fun deleteEdits(ids: List<String>)

    /** Undone edits too: a new edit has seen every one on its place this device holds, live or not (SPEC:R73). */
    @Query("SELECT * FROM occurrence_edit WHERE item_id = :itemId")
    suspend fun editsOf(itemId: String): List<OccurrenceEditEntity>

    @Query("SELECT * FROM occurrence_edit WHERE item_id = :itemId AND deleted_at IS NULL")
    suspend fun liveEditsOf(itemId: String): List<OccurrenceEditEntity>

    @Query("SELECT * FROM occurrence_edit WHERE item_id IN (:itemIds) AND deleted_at IS NULL")
    suspend fun liveEditsOfItems(itemIds: List<String>): List<OccurrenceEditEntity>

    @Query("SELECT * FROM occurrence_edit WHERE deleted_at IS NULL")
    suspend fun liveEdits(): List<OccurrenceEditEntity>

    /** Live activities in their manual order (ADR 07). */
    @Query("SELECT * FROM item WHERE kind = 'ACTIVITY' AND deleted_at IS NULL ORDER BY sort_order IS NULL, sort_order, id")
    suspend fun liveActivities(): List<ItemEntity>

    @Query("SELECT * FROM habit_block WHERE id IN (:ids)")
    suspend fun blocks(ids: List<String>): List<HabitBlockEntity>

    @Query("SELECT * FROM habit_block ORDER BY id")
    suspend fun allBlocks(): List<HabitBlockEntity>

    @Upsert
    suspend fun putBlocks(rows: List<HabitBlockEntity>)

    @Query("DELETE FROM habit_block WHERE id IN (:ids)")
    suspend fun deleteBlocks(ids: List<String>)

    @Query("SELECT * FROM habit_block WHERE deleted_at IS NULL ORDER BY position, id")
    suspend fun liveBlocks(): List<HabitBlockEntity>

    @Query("SELECT * FROM habit_if WHERE id IN (:ids)")
    suspend fun ifs(ids: List<String>): List<HabitIfEntity>

    @Query("SELECT * FROM habit_if ORDER BY id")
    suspend fun allIfs(): List<HabitIfEntity>

    @Upsert
    suspend fun putIfs(rows: List<HabitIfEntity>)

    @Query("DELETE FROM habit_if WHERE id IN (:ids)")
    suspend fun deleteIfs(ids: List<String>)

    @Query("SELECT * FROM routine_step WHERE id IN (:ids)")
    suspend fun steps(ids: List<String>): List<RoutineStepEntity>

    @Query("SELECT * FROM routine_step ORDER BY id")
    suspend fun allSteps(): List<RoutineStepEntity>

    @Upsert
    suspend fun putSteps(rows: List<RoutineStepEntity>)

    @Query("DELETE FROM routine_step WHERE id IN (:ids)")
    suspend fun deleteSteps(ids: List<String>)

    /** Every step row of the routines [ifIds], members or left (SPEC:R221). */
    @Query("SELECT * FROM routine_step WHERE if_id IN (:ifIds) ORDER BY id")
    suspend fun stepsIn(ifIds: List<String>): List<RoutineStepEntity>

    /** Every step row of the habits [habitIds], members or left (SPEC:R221). */
    @Query("SELECT * FROM routine_step WHERE habit_id IN (:habitIds) ORDER BY id")
    suspend fun stepsOf(habitIds: List<String>): List<RoutineStepEntity>

    /** The step rows that are members (SPEC:R221). */
    @Query("SELECT * FROM routine_step WHERE member = 1 ORDER BY id")
    suspend fun memberSteps(): List<RoutineStepEntity>

    /** Live habits whose tracker is live too: a habit on a deleted tracker reads as deleted (ADR 06). */
    @Query(
        "SELECT i.* FROM item i JOIN tracker t ON t.id = i.tracker_id " +
            "WHERE i.kind = 'HABIT' AND i.deleted_at IS NULL AND t.deleted_at IS NULL AND i.start_date IS NOT NULL ORDER BY i.id",
    )
    suspend fun liveHabits(): List<ItemEntity>
}
