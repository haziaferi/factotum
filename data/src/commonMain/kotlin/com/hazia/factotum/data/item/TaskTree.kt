package com.hazia.factotum.data.item

import androidx.room.ColumnInfo
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.sync.StagedStore

/** What says which task one shows under (SPEC:R51): its parent, and what takes it out from there. */
internal data class TaskLink(
    val id: String,
    @ColumnInfo(name = "parent_id") val parentId: String?,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
    val status: String?,
    @ColumnInfo(name = "recurrence_kind") val repeats: String?,
) {
    val open get() = status == TaskStatus.PENDING.name
}

/**
 * Which task each subtask shows under (SPEC:R51). The app makes one level; two devices apart can make more, and
 * every reader takes those alike from here: a subtask of a subtask goes with the top task, while tasks put under
 * each other, and one that was given a repeat meanwhile, stand on their own. [links] are the tasks with a parent
 * and those parents ([ItemDao.taskLinks]), so a task not among them has neither.
 */
internal class TaskTree(links: List<TaskLink>) {
    private val tasks = links.associateBy { it.id }
    private val parents = links.mapNotNull { t -> parentOf(t)?.let { t.id to it } }.toMap()
    private val children = parents.entries.groupBy({ it.value }, { it.key })

    private fun parentOf(t: TaskLink): String? {
        val parent = t.parentId?.takeIf { it in tasks && t.repeats == null } ?: return null
        return parent.takeUnless { generateSequence(parent) { tasks[it]?.parentId }.take(tasks.size).any { it == t.id } }
    }

    /** The task [id] is a subtask of, or null when it stands on its own whatever its row names. */
    fun parent(id: String): String? = parents[id]

    /** The tasks above [id], the nearest first. */
    private fun above(id: String): Sequence<TaskLink> = generateSequence(parents[id]) { parents[it] }.map(tasks::getValue)

    /** The top task [id] shows under, or null when it is no subtask. */
    fun top(id: String): TaskLink? = above(id).lastOrNull()

    /** Whether a task above [id] is deleted, so it reads as deleted with it (SPEC:R127). */
    fun gone(id: String): Boolean = above(id).any { it.deletedAt != null }

    /** Whether [id] shows on its own: no subtask, or an open one of a task done on another device meanwhile. */
    fun alone(id: String): Boolean = top(id).let { top -> top == null || tasks.getValue(id).open && !top.open }

    /** Every subtask under [id], at every level, deleted ones too. */
    fun under(id: String): List<TaskLink> = children[id].orEmpty().flatMap { listOf(tasks.getValue(it)) + under(it) }

    /** The live subtasks under [id], at every level, without those that went with a deleted one between. */
    fun liveUnder(id: String): List<TaskLink> =
        children[id].orEmpty().map(tasks::getValue).filter { it.deletedAt == null }.flatMap { listOf(it) + liveUnder(it.id) }

    /** The tasks whose rows name [id], or a subtask of it, as their parent though they stand on their own: a foreign key takes them all the same. */
    fun loose(id: String): List<String> {
        val inside = under(id).map { it.id }.toSet() + id
        return tasks.values.filter { it.parentId in inside && it.id !in parents && it.id != id }.map { it.id }
    }

    /** The live subtasks that show on their own as their task is done: Today places one with no day of its own by that task's. */
    fun adrift(): List<String> = parents.keys.filter { tasks.getValue(it).deletedAt == null && alone(it) && !gone(it) }
}

/** Lets task [id] out of the one its row names, on [day] when one is given: the app's own move, under [s]. */
internal fun StagedStore.letOut(id: String, s: Stamp, day: String? = null) {
    val out = requireNotNull(row(id)) { "no task $id" }.edit(DETAILS, s, mapOf("parent_id" to null, "sort_order" to null))
    put(if (day == null) out else out.edit(SCHEDULE, s, mapOf("start_date" to day)))
}

/** The tree of every task that has a parent, read in one query. */
internal suspend fun ItemDao.taskTree() = TaskTree(taskLinks())
