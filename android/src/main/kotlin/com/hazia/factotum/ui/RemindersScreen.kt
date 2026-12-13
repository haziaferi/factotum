package com.hazia.factotum.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.hazia.factotum.data.item.RemindersList
import com.hazia.factotum.data.item.TodayRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.time.Clock

/** The Reminders list's words: T2's (`docs/screens/m1/reminders-m3-*.html`); those marked provisional are the builder's (R07). */
object ReminderListWords {
    const val TODAY = "Today"
    const val TOMORROW = "Tomorrow"
    const val THIS_WEEK = "This week"
    const val LATER = "Later"
    const val SKIP_TODAY = "Skip for today"
    /** Provisional: the toast after "Skip for today", with its Undo. */
    const val SKIPPED = "Skipped for today"
}

/** The list's headings, in order (T2, SPEC:R257). */
enum class ReminderSection(val title: String) {
    TODAY(ReminderListWords.TODAY),
    TOMORROW(ReminderListWords.TOMORROW),
    THIS_WEEK(ReminderListWords.THIS_WEEK),
    LATER(ReminderListWords.LATER),
}

/** The heading a row falls under on [day]: This week runs to Sunday, the week starting on Monday (provisional, SPEC:R257). */
fun sectionOf(on: LocalDate, day: LocalDate): ReminderSection = when {
    on <= day -> ReminderSection.TODAY
    on == day.plus(1, DateTimeUnit.DAY) -> ReminderSection.TOMORROW
    on <= day.plus(7 - day.dayOfWeek.isoDayNumber, DateTimeUnit.DAY) -> ReminderSection.THIS_WEEK
    else -> ReminderSection.LATER
}

/** A row's day over its time: the weekday under This week ("Thu"), the date under Later ("15 Dec", provisional). */
fun dayLine(on: LocalDate, section: ReminderSection): String? = when (section) {
    ReminderSection.TODAY, ReminderSection.TOMORROW -> null
    ReminderSection.THIS_WEEK -> on.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    ReminderSection.LATER -> "${on.day} ${on.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}"
}

/** Whether a row offers "Skip for today": a repeating item's occurrence under Today (SPEC:R257). */
fun skipsToday(row: TodayRow, day: LocalDate): Boolean = row.occurrence != null && sectionOf(row.day, day) == ReminderSection.TODAY

/** What the list reads and writes beyond an item's page, each through the data layer; a null read leaves the list as it was. */
class RemindersActions(
    val load: suspend () -> RemindersList?,
    /** Skips a row's occurrence; the skip's id, for Undo, or null when the write failed. */
    val skip: suspend (TodayRow) -> String? = { null },
    /** Takes a skip away, for Undo. */
    val unskip: suspend (String) -> Unit = { },
)

private fun TodayRow.listKey() = "$itemId:${occurrence ?: ""}"

/**
 * The Reminders list (T2, SPEC:R257): each reminded item at its soonest firing, under Today, Tomorrow, This week and
 * Later, "Done today · n" closing Today. A row opens its page in place as on Today, through [items]; under Today a
 * repeating row's page offers "Skip for today". Read again whenever [refresh] changes, on each return and at the day's end.
 */
@Composable
fun RemindersScreen(refresh: Any?, actions: RemindersActions, items: TodayActions, modifier: Modifier = Modifier) {
    var version by remember { mutableStateOf(0) }
    var list by remember { mutableStateOf<RemindersList?>(null) }
    LaunchedEffect(refresh, version) { actions.load()?.let { list = it } }
    LifecycleResumeEffect(Unit) {
        version++
        onPauseOrDispose { }
    }
    LaunchedEffect(list?.ends) {
        val ends = list?.ends ?: return@LaunchedEffect
        delay(ends.toInstant(TimeZone.currentSystemDefault()) - Clock.System.now())
        version++
    }
    val scope = rememberCoroutineScope()
    val sheets = rememberPageSheets(items) { version++ }
    var toast by remember { mutableStateOf<List<TodayRow>>(emptyList()) }
    LaunchedEffect(toast) {
        if (toast.isNotEmpty()) {
            delay(TOAST_MILLIS)
            toast = emptyList()
        }
    }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val skip: (TodayRow) -> Unit = { row ->
        open = null
        scope.launch {
            actions.skip(row)?.let { id -> sheets.offer(ReminderListWords.SKIPPED) { actions.unskip(id) } }
            version++
        }
    }
    val h = RowHandlers(
        tick = { row -> scope.launch { if (items.tick(row)) toast = toast + row; version++ } },
        untick = { row -> scope.launch { items.untick(row); version++ } },
        isOpen = { it.listKey() == open },
        toggle = { open = if (open == it.listKey()) null else it.listKey() },
        page = { row ->
            val day = list?.day
            ItemPage(
                row, version, items,
                onWhen = sheets::onWhen,
                onReminder = sheets::onReminder,
                onDelete = { item ->
                    open = null
                    sheets.delete(item)
                },
                underWhen = if (day != null && skipsToday(row, day)) ({ SkipForToday { skip(row) } }) else null,
            )
        },
    )
    Box(modifier.testTag("screen:REMINDERS")) {
        val l = list
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = if (toast.isEmpty() && sheets.saved == null) 16.dp else 64.dp)) {
            if (l != null && l.rows.isEmpty() && l.doneToday.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp).testTag("reminders:nothing"), contentAlignment = Alignment.Center) {
                        Text(TodayWords.NOTHING, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            if (l != null) {
                val bySection = l.rows.groupBy { sectionOf(it.row.day, l.day) }
                for (s in ReminderSection.entries) {
                    val rows = bySection[s].orEmpty()
                    val done = if (s == ReminderSection.TODAY) l.doneToday else emptyList()
                    if (rows.isEmpty() && done.isEmpty()) continue
                    item(key = "heading:${s.name}") { Box(Modifier.testTag("heading:${s.name}")) { Heading(s.title) } }
                    items(rows, key = { "row:${it.row.listKey()}" }) { RowView(it.row, h, dayLine(it.row.day, s)) }
                    // "Done today" closes the Today section (T2).
                    if (done.isNotEmpty()) item(key = "done") {
                        Column {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Fold("${TodayWords.DONE_TODAY} · ${done.size}", "reminders:done") { Column { done.forEach { RowView(it, h) } } }
                        }
                    }
                }
            }
        }
        if (toast.isNotEmpty()) {
            UndoToast(
                count = toast.size,
                onUndo = {
                    val rows = toast
                    toast = emptyList()
                    scope.launch {
                        rows.forEach { items.untick(it) }
                        version++
                    }
                },
                onGone = { toast = emptyList() },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else {
            sheets.Toast(Modifier.align(Alignment.BottomCenter))
        }
    }
    sheets.Sheets(list?.day)
}

/** "Skip for today" under When (T2): primary text, 48 dp to touch. */
@Composable
private fun SkipForToday(onSkip: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onSkip).testTag("page:skip"),
        contentAlignment = Alignment.CenterStart,
    ) { Text(ReminderListWords.SKIP_TODAY, color = MaterialTheme.colorScheme.primary) }
}
