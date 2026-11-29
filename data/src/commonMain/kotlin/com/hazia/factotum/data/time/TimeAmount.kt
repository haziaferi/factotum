package com.hazia.factotum.data.time

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.item.EntityTable
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.item.ItemEntity
import kotlinx.datetime.LocalDate

internal const val TIME_AMOUNT = "time_amount"

/** The longest amount: it counts on one personal day, which an amount cannot outlast. */
internal const val DAY_SECONDS = 24 * 60 * 60L

/** An amount's group written once: its activity, its day and how long. Its deletion is [GONE], written apart. */
internal const val AMOUNT = "amount"

/**
 * Untimed time on an activity (SPEC:R102): "+1 h 45" counted on a personal [day] the person picked,
 * today by default, with no start or end. It is written once and deleted apart, so a deletion on one
 * device and the amount itself never write over each other. An amount whose activity is deleted
 * does not count, and goes with it by the foreign key on Delete forever.
 */
@Entity(
    tableName = TIME_AMOUNT,
    foreignKeys = [ForeignKey(ItemEntity::class, ["id"], ["item_id"], onDelete = ForeignKey.CASCADE, deferred = true)],
    indices = [Index("item_id", "day"), Index("day")],
)
internal data class TimeAmountEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    /** The personal day it counts on, as `YYYY-MM-DD`. */
    val day: String,
    val seconds: Long,
    @ColumnInfo(name = "amount_hlc") val amountHlc: Long,
    @ColumnInfo(name = "amount_device") val amountDevice: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
    @ColumnInfo(name = "gone_hlc") val goneHlc: Long,
    @ColumnInfo(name = "gone_device") val goneDevice: String,
)

internal fun timeAmountTable(dao: TimeDao) =
    EntityTable(dao::amounts, dao::allAmounts, dao::putAmounts, dao::deleteAmounts, TimeAmountEntity::toRow, Row::toAmountEntity) {
        listOf(ITEM to it.itemId)
    }

internal fun TimeAmountEntity.toRow() = Row(TIME_AMOUNT, id, mapOf(
    AMOUNT to Group(Stamp(amountHlc, amountDevice), mapOf("item_id" to itemId, "day" to day, "seconds" to seconds)),
    GONE to Group(Stamp(goneHlc, goneDevice), mapOf("deleted_at" to deletedAt)),
))

/** Throws when [this] is not an amount this version can read. */
internal fun Row.toAmountEntity(): TimeAmountEntity {
    val amount = groups.getValue(AMOUNT)
    val gone = groups.getValue(GONE)
    return TimeAmountEntity(
        id = id,
        itemId = amount.values["item_id"] as String,
        day = (amount.values["day"] as String).also { LocalDate.parse(it) },
        seconds = amount.values["seconds"] as Long,
        amountHlc = amount.stamp.hlc,
        amountDevice = amount.stamp.device,
        deletedAt = gone.values["deleted_at"] as Long?,
        goneHlc = gone.stamp.hlc,
        goneDevice = gone.stamp.device,
    )
}
