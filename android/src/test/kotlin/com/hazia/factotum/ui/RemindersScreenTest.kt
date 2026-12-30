package com.hazia.factotum.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.data.item.Item
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.ReminderRow
import com.hazia.factotum.data.item.RemindersList
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.item.Today
import com.hazia.factotum.data.item.TodayRow
import com.hazia.factotum.data.item.TodayZone
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.ItemReminder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Reminders list (SPEC:R257), shown on Wednesday 2026-12-09. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w412dp-h1600dp")
class RemindersScreenTest {

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private val dec9 = LocalDate(2026, 12, 9)
    private val dec10 = LocalDate(2026, 12, 10)
    private val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))

    private fun row(id: String, title: String, on: LocalDate, at: LocalTime, repeats: Boolean = false, done: Boolean = false) =
        TodayRow(id, ItemKind.TASK, title, on, at, null, null, if (repeats) LocalDateTime(on, at) else null, done, 0, null)

    private fun item(r: TodayRow) = Item(
        r.itemId, ItemKind.TASK, r.title, null, if (r.occurrence != null) LocalDate(2026, 12, 1) else r.day, r.at, null, null, null, false, TaskStatus.PENDING, 0, null,
        if (r.occurrence != null) daily else null,
    )

    private fun remindersList(rows: List<TodayRow>, done: List<TodayRow>) =
        RemindersList(dec9, rows.map { ReminderRow(it, it.occurrence ?: LocalDateTime(it.day, it.at!!)) }, done, LocalDateTime(dec10, LocalTime(0, 0)))

    private fun showList(rows: List<TodayRow>, done: List<TodayRow> = emptyList(), skip: suspend (TodayRow) -> String? = { null }, unskip: suspend (String) -> Unit = { }) {
        val all = rows + done
        compose.setContent {
            MaterialTheme {
                RemindersScreen(
                    refresh = 0,
                    actions = RemindersActions(load = { remindersList(rows, done) }),
                    items = TodayActions(
                        load = { null }, tick = { false }, untick = { }, item = { id -> all.firstOrNull { it.itemId == id }?.let(::item) },
                        skipToday = skip, unskip = unskip,
                    ),
                )
            }
        }
        compose.waitForIdle()
    }

    private fun top(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot().top

    @Test
    fun theRowsFallUnderTodayTomorrowThisWeekAndLaterWithTheirDays() {
        showList(listOf(
            row("bank", "Call the bank", dec9, LocalTime(10, 30)),
            row("vitamins", "Take vitamins", dec10, LocalTime(8, 0)),
            row("fine", "Pay the fine", LocalDate(2026, 12, 11), LocalTime(9, 0)),
            row("passport", "Renew the passport", LocalDate(2026, 12, 15), LocalTime(12, 0)),
        ))
        val headings = ReminderSection.entries.map { top("heading:${it.name}") }
        assertEquals(headings.sorted(), headings)
        assertTrue(top("title:bank") < top("heading:TOMORROW") && top("title:vitamins") < top("heading:THIS_WEEK"))
        assertTrue(top("title:fine") < top("heading:LATER") && top("heading:LATER") < top("title:passport"))
        listOf("Today", "Tomorrow", "This week", "Later").forEach { compose.onNodeWithText(it).assertExists() }
        // The day is drawn over the time, and the screen reader says it with the row.
        listOf("Fri", "15 Dec").forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertExists() }
        compose.onNodeWithContentDescription("Pay the fine, Fri, 09:00").assertExists()
        compose.onNodeWithContentDescription("Renew the passport, 15 Dec, 12:00").assertExists()
        // A day widens every row's left column alike, so the titles line up.
        assertEquals(1, listOf("bank", "vitamins", "fine", "passport").map { compose.onNodeWithTag("title:$it").getBoundsInRoot().left }.distinct().size)
    }

    /** A Done circle says what it does and to which task, on the Reminders list as on Today, whose rows are the same. */
    @Test
    fun theDoneCircleNamesItsTaskForTheScreenReader() {
        showList(
            listOf(row("bank", "Call the bank", dec9, LocalTime(10, 30)), row("fine", "Pay the fine", dec10, LocalTime(9, 0))),
            done = listOf(row("bins", "Bins", dec9, LocalTime(7, 0), done = true)),
        )
        compose.onNodeWithTag("done:bank").assertContentDescriptionEquals("Done, Call the bank, 10:30")
        compose.onNodeWithTag("done:fine").assertContentDescriptionEquals("Done, Pay the fine, 09:00")
        compose.onNodeWithTag("reminders:done").performClick()
        compose.onNodeWithTag("done:bins").assertContentDescriptionEquals("Done, Bins, 07:00")
    }

    @Test
    fun thisWeekRunsToSundayAndLaterFollows() {
        assertEquals(ReminderSection.TODAY, sectionOf(LocalDate(2026, 12, 8), dec9))
        assertEquals(ReminderSection.THIS_WEEK, sectionOf(LocalDate(2026, 12, 13), dec9))
        assertEquals(ReminderSection.LATER, sectionOf(LocalDate(2026, 12, 14), dec9))
        // On a Saturday, Sunday is tomorrow and Monday is later.
        assertEquals(ReminderSection.TOMORROW, sectionOf(LocalDate(2026, 12, 13), LocalDate(2026, 12, 12)))
        assertEquals(ReminderSection.LATER, sectionOf(LocalDate(2026, 12, 14), LocalDate(2026, 12, 12)))
        assertEquals("Thu", dayLine(LocalDate(2026, 12, 10), ReminderSection.THIS_WEEK))
        assertEquals(null, dayLine(dec10, ReminderSection.TOMORROW))
    }

    @Test
    fun doneTodayClosesTheTodaySection() {
        showList(
            listOf(row("stretch", "Stretch", dec9, LocalTime(18, 0)), row("vitamins", "Take vitamins", dec10, LocalTime(8, 0))),
            done = listOf(row("bank", "Call the bank", dec9, LocalTime(10, 30), done = true)),
        )
        compose.onNodeWithText("${TodayWords.DONE_TODAY} · 1").assertExists()
        assertTrue(top("title:stretch") < top("reminders:done") && top("reminders:done") < top("heading:TOMORROW"))
    }

    @Test
    fun aRowOpensInPlaceAsOnToday() {
        showList(listOf(row("fine", "Pay the fine", LocalDate(2026, 12, 11), LocalTime(9, 0))))
        compose.onNodeWithTag("title:fine").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("page:fine").assertExists()
        compose.onNodeWithText("Once on Fri 11 Dec at 09:00").assertExists()
        compose.onNodeWithText(ItemWords.ADD_REMINDER).assertExists()
    }

    @Test
    fun skipForTodayIsOfferedOnlyOnARepeatingRowUnderToday() {
        showList(listOf(
            row("stretch", "Stretch", dec9, LocalTime(7, 0), repeats = true),
            row("bank", "Call the bank", dec9, LocalTime(10, 30)),
            row("vitamins", "Take vitamins", dec10, LocalTime(8, 0), repeats = true),
        ))
        for ((id, offered) in listOf("stretch" to true, "bank" to false, "vitamins" to false)) {
            compose.onNodeWithTag("title:$id").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("page:$id").assertExists()
            if (offered) compose.onNodeWithTag("page:skip").assertExists() else compose.onNodeWithTag("page:skip").assertDoesNotExist()
            compose.onNodeWithTag("title:$id").performClick()
            compose.waitForIdle()
        }
    }

    @Test
    fun skipForTodaySkipsThatOccurrenceAndUndoTakesTheSkipAway() {
        val skipped = mutableListOf<TodayRow>()
        val unskipped = mutableListOf<String>()
        val stretch = row("stretch", "Stretch", dec9, LocalTime(7, 0), repeats = true)
        showList(listOf(stretch), skip = { skipped += it; "edit-1" }, unskip = { unskipped += it })
        compose.onNodeWithTag("title:stretch").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("page:skip").performClick()
        compose.waitForIdle()
        assertEquals(listOf(stretch), skipped)
        compose.onNodeWithText(ItemWords.SKIPPED).assertExists()
        compose.onNodeWithTag("toast:undo").performClick()
        compose.waitForIdle()
        assertEquals(listOf("edit-1"), unskipped)
    }

    private val two = listOf(row("bank", "Call the bank", dec9, LocalTime(10, 30)), row("fine", "Pay the fine", dec9, LocalTime(11, 0)))

    /** Ticks both rows of [screen], taps "Undo all", and leaves while the first is still being unticked: both are. */
    private fun undoAllIsWhole(screen: @Composable (TodayActions) -> Unit) {
        val gate = CompletableDeferred<Unit>()
        val background = CoroutineScope(Dispatchers.Unconfined)
        val unticked = mutableListOf<String>()
        val actions = TodayActions(
            load = { Today(dec9, TodayZone(emptyList(), emptyList()), TodayZone(two, emptyList()), LocalDateTime(dec10, LocalTime(0, 0))) },
            tick = { true }, untick = { gate.await(); unticked += it.itemId },
            outliving = { change -> background.launch { change() }.join() },
        )
        var shown by mutableStateOf(true)
        compose.setContent { MaterialTheme { if (shown) screen(actions) } }
        for (tag in listOf("done:bank", "done:fine", "toast:undo")) {
            compose.onNodeWithTag(tag).performClick()
            compose.waitForIdle()
        }
        shown = false
        compose.waitForIdle()
        compose.runOnUiThread { gate.complete(Unit) }
        compose.waitForIdle()
        assertEquals(listOf("bank", "fine"), unticked)
    }

    @Test
    fun undoAllUnticksEveryRowThoughTheListIsLeft_SPEC_R257() = undoAllIsWhole {
        RemindersScreen(refresh = 0, actions = RemindersActions(load = { remindersList(two, emptyList()) }), items = it)
    }

    @Test
    fun undoAllUnticksEveryRowThoughTodayIsLeft_SPEC_R248() = undoAllIsWhole { TodayScreen(refresh = 0, actions = it, onCapture = { }) }

    @Test
    fun aReminderRemovedFromAListRowsPageComesBackWithUndoButAStandalonesLastIsNotRemoved() {
        val log = mutableListOf<String>()
        var live = listOf(ItemReminder("r1", 0, null, AlertKind.ALARM, 10))
        val bank = row("bank", "Call the bank", dec9, LocalTime(10, 30))
        val bins = TodayRow("bins", ItemKind.REMINDER, "Bins", dec10, LocalTime(7, 0), null, null, null, false, 0, null)
        compose.setContent {
            MaterialTheme {
                RemindersScreen(
                    refresh = 0,
                    actions = RemindersActions(load = { remindersList(listOf(bank, bins), emptyList()) }),
                    items = TodayActions(
                        load = { null }, tick = { false }, untick = { },
                        item = { id -> if (id == "bins") item(bins).copy(kind = ItemKind.REMINDER, status = null) else item(bank) },
                        reminders = { live },
                        deleteReminder = { id -> log += "delete $id"; live = emptyList(); true },
                        restoreReminder = { id -> log += "restore $id"; live = listOf(ItemReminder("r1", 0, null, AlertKind.ALARM, 10)); true },
                    ),
                )
            }
        }
        val tap = { tag: String -> compose.onNodeWithTag(tag).performClick(); compose.waitForIdle() }
        tap("title:bins")
        tap("page:reminder:r1")
        compose.onNodeWithTag("reminder:remove").assertDoesNotExist()
        tap("reminder:cancel")
        tap("title:bins")
        tap("title:bank")
        tap("page:reminder:r1")
        tap("reminder:remove")
        assertEquals(listOf("delete r1"), log)
        compose.onNodeWithText(ReminderWords.REMOVED).assertExists()
        tap("toast:undo")
        assertEquals("restore r1", log.last())
    }

    @Test
    fun anEmptyListSaysSo() {
        showList(emptyList())
        compose.onNodeWithTag("reminders:nothing").assertExists()
    }
}
