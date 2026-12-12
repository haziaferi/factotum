package com.hazia.factotum.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hazia.factotum.data.item.Item
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.item.Today
import com.hazia.factotum.data.item.TodayRow
import com.hazia.factotum.data.item.TodayZone
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.ItemReminder
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Reminder field on an item's page and its sheet (M1 step 3, SPEC:R226). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ReminderEditorTest {

    @get:Rule val compose = createComposeRule()

    private val dec1 = LocalDate(2026, 12, 1)
    private val task = Item("bank", ItemKind.TASK, "Call the bank", null, dec1, LocalTime(10, 30), null, null, null, false, TaskStatus.PENDING, 0, null, null)

    /** The reminders as the data layer would keep them, and every write made. */
    private class Store(var live: List<ItemReminder>) {
        val removed = mutableMapOf<String, ItemReminder>()
        val log = mutableListOf<String>()
    }

    private fun show(store: Store, item: Item = task, snooze: Long = 10) = compose.setContent {
        MaterialTheme {
            TodayScreen(
                refresh = 0,
                actions = TodayActions(
                    load = {
                        val row = TodayRow(item.id, item.kind, item.title, item.start ?: dec1, item.at, null, null, null, false, 0, null)
                        Today(dec1, TodayZone(emptyList(), emptyList()), TodayZone(listOf(row), emptyList()), LocalDateTime(2026, 12, 2, 0, 0))
                    },
                    tick = { false },
                    untick = { },
                    item = { item },
                    reminders = { store.live },
                    snoozeLength = { snooze },
                    addReminder = { _, r -> store.live = store.live + r.copy(id = "new"); store.log += "add $r"; "new" },
                    updateReminder = { r -> store.live = store.live.map { if (it.id == r.id) r else it }; store.log += "update $r"; true },
                    deleteReminder = { id ->
                        store.live.first { it.id == id }.let { store.removed[id] = it }
                        store.live = store.live.filter { it.id != id }; store.log += "delete $id"; true
                    },
                    restoreReminder = { id -> store.live = store.live + store.removed.getValue(id); store.log += "restore $id"; true },
                ),
                onCapture = { },
            )
        }
    }

    private fun open(item: Item = task) {
        compose.onNodeWithTag("title:${item.id}").performClick()
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    @Test
    fun aNewReminderTakesTheSnoozeSettingAndUndoRemovesIt_SPEC_R226() {
        val store = Store(emptyList())
        show(store, snooze = 20)
        open()
        tap("page:add-reminder")
        compose.onNodeWithTag("reminder-sheet").assertExists()
        compose.onNodeWithTag("reminder:remove").assertDoesNotExist()
        tap("chip:${ReminderWords.ALARM}")
        tap("reminder:done")
        assertEquals(listOf("add ${ItemReminder("", -10, null, AlertKind.ALARM, 20)}"), store.log)
        compose.onNodeWithText("10 min before · Alarm · snooze 20 min").assertExists()
        compose.onNodeWithText(ReminderWords.ADDED).assertExists()
        tap("toast:undo")
        assertEquals("delete new", store.log.last())
        compose.onNodeWithText("10 min before · Alarm · snooze 20 min").assertDoesNotExist()
    }

    @Test
    fun anEditIsOneChangeAndUndoPutsTheReminderBack_SPEC_R226() {
        val was = ItemReminder("r1", -10, null, AlertKind.NOTIFICATION, 10)
        val store = Store(listOf(was))
        show(store)
        open()
        tap("page:reminder:r1")
        tap("chip:30 min before")
        tap("chip:15 min")
        tap("reminder:done")
        val now = ItemReminder("r1", -30, null, AlertKind.NOTIFICATION, 15)
        assertEquals(listOf("update $now"), store.log)
        compose.onNodeWithText("30 min before · Notification · snooze 15 min").assertExists()
        tap("toast:undo")
        assertEquals("update $was", store.log.last())
        compose.onNodeWithText("10 min before · Notification · snooze 10 min").assertExists()
    }

    @Test
    fun doneWithNoChangeWritesNothing() {
        val store = Store(listOf(ItemReminder("r1", -10, null, AlertKind.NOTIFICATION, 10)))
        show(store)
        open()
        tap("page:reminder:r1")
        tap("reminder:done")
        assertEquals(emptyList(), store.log)
    }

    @Test
    fun aRemovedReminderComesBackWithUndo() {
        val store = Store(listOf(ItemReminder("r1", 0, null, AlertKind.ALARM, 10)))
        show(store)
        open()
        tap("page:reminder:r1")
        tap("reminder:remove")
        assertEquals(listOf("delete r1"), store.log)
        compose.onNodeWithText(ReminderWords.REMOVED).assertExists()
        tap("toast:undo")
        assertEquals("restore r1", store.log.last())
        compose.onNodeWithText("At the time · Alarm · snooze 10 min").assertExists()
    }

    @Test
    fun aStandaloneRemindersOneReminderIsNeitherRetimedNorRemovedHere_SPEC_R59() {
        val standalone = task.copy(id = "pills", kind = ItemKind.REMINDER, title = "Pills", status = null)
        val store = Store(listOf(ItemReminder("r1", 0, null, AlertKind.ALARM, 10)))
        show(store, standalone)
        open(standalone)
        compose.onNodeWithTag("page:add-reminder").assertDoesNotExist()
        tap("page:reminder:r1")
        compose.onNodeWithTag("chip:${ReminderWords.AT_THE_TIME}").assertDoesNotExist()
        compose.onNodeWithTag("reminder:remove").assertDoesNotExist()
        tap("chip:5 min")
        tap("reminder:done")
        assertEquals(listOf("update ${ItemReminder("r1", 0, null, AlertKind.ALARM, 5)}"), store.log)
    }

    @Test
    fun aStandaloneReminderWithNoneLeftIsOfferedNoOther_SPEC_R59() {
        // Adding one and taking it back with Undo would delete its last reminder, and so the item.
        val standalone = task.copy(id = "pills", kind = ItemKind.REMINDER, title = "Pills", status = null)
        show(Store(emptyList()), standalone)
        open(standalone)
        compose.onNodeWithTag("page:${standalone.id}").assertExists()
        compose.onNodeWithTag("page:add-reminder").assertDoesNotExist()
    }

    @Test
    fun aWholeDayReminderSetWithoutATimeIsLeftAtMidnight() {
        // Such a reminder fires at midnight; the sheet shows that, and Done on it writes nothing.
        val store = Store(listOf(ItemReminder("r1", -1440, null, AlertKind.NOTIFICATION, 10)))
        show(store, task.copy(at = null))
        open()
        tap("page:reminder:r1")
        compose.onNodeWithTag("chip:00:00").assertExists()
        tap("reminder:done")
        assertEquals(emptyList(), store.log)
    }

    @Test
    fun anItemWithNoDateIsGivenADateBeforeAReminder_SPEC_R58() {
        val store = Store(emptyList())
        show(store, task.copy(start = null, at = null))
        open()
        tap("page:add-reminder")
        compose.onNodeWithTag("when-sheet").assertExists()
        compose.onNodeWithTag("reminder-sheet").assertDoesNotExist()
    }

    @Test
    fun aWholeDayItemsReminderTakesATimeOfDay() {
        val store = Store(emptyList())
        show(store, task.copy(at = null))
        open()
        tap("page:add-reminder")
        tap("chip:1 day before")
        tap("reminder:done")
        assertEquals(listOf("add ${ItemReminder("", -1440, LocalTime(9, 0), AlertKind.NOTIFICATION, 10)}"), store.log)
        compose.onNodeWithText("1 day before, at 09:00 · Notification · snooze 10 min").assertExists()
    }

    @Test
    fun anOffsetIsReadInMinutesHoursOrDays() {
        assertEquals(listOf("At the time", "5 min before", "1 h before", "90 min before", "1 day before", "2 days before", "10 min after"),
            listOf(0L, -5, -60, -90, -1440, -2880, 10).map(::offsetWords))
    }
}
