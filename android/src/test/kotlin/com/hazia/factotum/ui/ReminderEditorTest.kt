package com.hazia.factotum.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.semantics.SemanticsProperties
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

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private val dec1 = LocalDate(2026, 12, 1)
    private val task = Item("bank", ItemKind.TASK, "Call the bank", null, dec1, LocalTime(10, 30), null, null, null, false, TaskStatus.PENDING, 0, null, null)

    /** The reminders as the data layer would keep them, and every write made. */
    private class Store(var live: List<ItemReminder>) {
        val removed = mutableMapOf<String, ItemReminder>()
        val log = mutableListOf<String>()
    }

    private fun show(store: Store, item: Item = task, snooze: Long = 10, kind: AlertKind = AlertKind.NOTIFICATION) {
        // The item as written: a When sheet's Done gives it its date.
        var current = item
        compose.setContent { Screen(store, item, snooze, kind, { current }, { current = it }) }
    }

    @androidx.compose.runtime.Composable
    private fun Screen(store: Store, item: Item, snooze: Long, kind: AlertKind, current: () -> Item, write: (Item) -> Unit) {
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
                    item = { current() },
                    setSchedule = { _, s -> write(current().copy(start = s?.start, at = s?.at)); store.log += "schedule ${s?.start}"; true },
                    reminders = { store.live },
                    snoozeLength = { snooze },
                    alertKind = { kind },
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

    /** Taps [tag], scrolled into view first where it sits in the sheet's scrolling part. */
    private fun tap(tag: String) {
        val node = compose.onNodeWithTag(tag)
        if (node.fetchSemanticsNode().let { n -> generateSequence(n.parent) { it.parent }.any { SemanticsProperties.VerticalScrollAxisRange in it.config } }) node.performScrollTo()
        node.performClick()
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

    /** SPEC:R250, R53: a new reminder is of the kind this device's setting gives. */
    @Test
    fun aNewReminderTakesTheKindTheSettingGives_SPEC_R250() {
        val store = Store(emptyList())
        show(store, kind = AlertKind.ALARM)
        open()
        tap("page:add-reminder")
        tap("reminder:done")
        assertEquals(listOf("add ${ItemReminder("", -10, null, AlertKind.ALARM, 10)}"), store.log)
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
    fun aStandaloneRemindersRemindersAreEqualButTheLastIsNotRemovedHere_SPEC_R250() {
        // Bins: Wednesday 07:00, and the evening before (owner, 2026-12-12: any number, all equal).
        val bins = task.copy(id = "bins", kind = ItemKind.REMINDER, title = "Bins", at = LocalTime(7, 0), status = null)
        val store = Store(listOf(ItemReminder("r1", 0, null, AlertKind.ALARM, 10)))
        show(store, bins)
        open(bins)
        tap("page:reminder:r1")
        compose.onNodeWithTag("reminder:remove").assertDoesNotExist()
        tap("reminder:cancel")
        tap("page:add-reminder")
        tap("chip:2 h before")
        tap("reminder:done")
        assertEquals(listOf("add ${ItemReminder("", -120, null, AlertKind.NOTIFICATION, 10)}"), store.log)
        tap("page:reminder:r1")
        tap("chip:15 min before")
        tap("reminder:done")
        assertEquals("update ${ItemReminder("r1", -15, null, AlertKind.ALARM, 10)}", store.log.last())
        tap("page:reminder:r1")
        tap("reminder:remove")
        assertEquals("delete r1", store.log.last())
        tap("page:reminder:new")
        compose.onNodeWithTag("reminder:remove").assertDoesNotExist()
    }

    @Test
    fun aWholeDayReminderSetWithoutATimeShowsNineAndDoneWritesNothing_SPEC_R250() {
        // Such a reminder counts from 09:00 (SPEC:R56); the sheet shows that, and Done on it writes nothing.
        val store = Store(listOf(ItemReminder("r1", -1440, null, AlertKind.NOTIFICATION, 10)))
        show(store, task.copy(at = null))
        open()
        tap("page:reminder:r1")
        compose.onNodeWithTag("chip:09:00").assertExists()
        tap("reminder:done")
        assertEquals(emptyList(), store.log)
    }

    @Test
    fun anItemWithNoDateIsGivenADateAndThenItsReminder_SPEC_R58() {
        val store = Store(emptyList())
        show(store, task.copy(start = null, at = null))
        open()
        tap("page:add-reminder")
        compose.onNodeWithTag("when-sheet").assertExists()
        compose.onNodeWithTag("reminder-sheet").assertDoesNotExist()
        tap("when:done")
        assertEquals(listOf("schedule $dec1"), store.log)
        compose.onNodeWithTag("reminder-sheet").assertExists()
        tap("reminder:done")
        assertEquals("add ${ItemReminder("", 0, LocalTime(9, 0), AlertKind.NOTIFICATION, 10)}", store.log.last())
    }

    @Test
    fun whenOpenedFromTheDateLeavesNoReminderAfter() {
        val store = Store(emptyList())
        show(store, task.copy(start = null, at = null))
        open()
        tap("page:when")
        tap("when:done")
        assertEquals(listOf("schedule $dec1"), store.log)
        compose.onNodeWithTag("reminder-sheet").assertDoesNotExist()
    }

    @Test
    fun aCustomTimeAndSnoozeAreTakenAsTyped() {
        val store = Store(emptyList())
        show(store)
        open()
        tap("page:add-reminder")
        tap("reminder:custom-when")
        compose.onNodeWithTag("number").performTextReplacement("3")
        tap("chip:${ReminderWords.DAYS}")
        tap("custom:ok")
        tap("reminder:custom-snooze")
        compose.onNodeWithTag("number").performTextReplacement("45")
        tap("custom:ok")
        compose.onNodeWithTag("chip:3 days before").assertExists()
        tap("reminder:done")
        assertEquals(listOf("add ${ItemReminder("", -4320, null, AlertKind.NOTIFICATION, 45)}"), store.log)
        compose.onNodeWithText("3 days before · Notification · snooze 45 min").assertExists()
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
        assertEquals(listOf("At the time", "5 min before", "1 h before", "90 min before", "2 h before", "1 day before", "2 days before", "7 days before", "10 min after"),
            listOf(0L, -5, -60, -90, -120, -1440, -2880, -10080, 10).map(::offsetWords))
    }
}
