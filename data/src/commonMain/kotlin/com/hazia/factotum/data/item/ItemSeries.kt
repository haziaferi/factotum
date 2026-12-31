package com.hazia.factotum.data.item

import com.hazia.factotum.core.recurrence.OccurrenceEdit
import com.hazia.factotum.core.recurrence.OccurrenceName
import com.hazia.factotum.core.recurrence.OccurrenceRecords
import com.hazia.factotum.core.recurrence.Series
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.settings.settingId
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/**
 * This item's series with its live [edits], by which its completions, Logs and edits are matched to its occurrences
 * (SPEC:R50). Null when it has no start, or a rule this version cannot read.
 */
internal fun ItemEntity.series(edits: List<OccurrenceEdit>, dayStart: LocalTime, lastDone: LocalDate? = null): Series? {
    val start = dtstart() ?: return null
    val rule = runCatching { recurrence() }.getOrElse { return null }
    return Series(id, rule, start, edits, startTime != null, dayStart, lastDone)
}

/** The occurrence this completion names. */
internal fun CompletionEntity.name() = OccurrenceName(LocalDateTime.parse(occurrence), occurrenceDay)

/** The [completions] of one item, by the occurrence of [series] each names (SPEC:R50). */
internal fun completionsBy(series: Series?, completions: List<CompletionEntity>) = OccurrenceRecords(series, completions, CompletionEntity::name)

/** This item's completions and its live edits, read together. */
internal suspend fun ItemDao.completionsBy(item: ItemEntity, dayStart: LocalTime): OccurrenceRecords<CompletionEntity> =
    completionsBy(item.series(liveEditsOf(item.id).map { it.toEdit() }, dayStart), completionsOf(item.id))

/** When a personal day starts (SPEC:R94), for a reader that holds no settings. */
internal suspend fun FactotumDatabase.dayStart(): LocalTime =
    settingDao().settings(listOf(settingId(Settings.DAY_START.key))).singleOrNull()?.value?.let(Settings.DAY_START.decode) ?: Settings.DAY_START.default
