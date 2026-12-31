package com.hazia.factotum.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hazia.factotum.core.recurrence.Frequency
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.WeekdayNum
import com.hazia.factotum.core.schedule.Schedule
import kotlinx.datetime.DayOfWeek
import com.hazia.factotum.core.schedule.Slot
import com.hazia.factotum.core.schedule.When
import com.hazia.factotum.core.schedule.WhenTime
import com.hazia.factotum.core.schedule.WhenUnit
import com.hazia.factotum.core.schedule.text
import com.hazia.factotum.data.item.Item
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.RowLabel
import com.hazia.factotum.data.item.TaskStatus
import com.hazia.factotum.data.item.Today
import com.hazia.factotum.data.item.TodayRow
import com.hazia.factotum.data.item.TodayZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The item's page in place on Today and its When sheet (M1 step 2, SPEC:R249). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w412dp-h1600dp")
class ItemPageTest {

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private val dec1 = LocalDate(2026, 12, 1)
    private val row = TodayRow("bank", ItemKind.TASK, "Call the bank", dec1, LocalTime(10, 30), null, null, null, false, 0, RowLabel("home", "Home", 0xFF8E4B10))
    private val item = Item(
        "bank", ItemKind.TASK, "Call the bank", null, dec1, LocalTime(10, 30), null, null, null, false, TaskStatus.PENDING, 0, null, null,
    )

    /** What Delete and its Undo wrote, in order: "delete:<id>" and "restore:<id>". */
    private val deletes = mutableListOf<String>()

    private fun showToday(written: MutableList<Pair<String, Schedule?>>, item: Item = this.item, deleteWorks: Boolean = true) = compose.setContent {
        MaterialTheme {
            TodayScreen(
                refresh = 0,
                actions = TodayActions(
                    load = { Today(dec1, TodayZone(emptyList(), emptyList()), TodayZone(listOf(row), emptyList()), LocalDateTime(2026, 12, 2, 0, 0)) },
                    tick = { false },
                    untick = { },
                    item = { item },
                    setSchedule = { id, s -> written += id to s; true },
                    deleteItem = { id -> deletes += "delete:$id"; deleteWorks },
                    restoreItem = { id -> deletes += "restore:$id"; true },
                ),
                onCapture = { },
            )
        }
    }

    @Test
    fun aTapOnTheTitleOpensTheItemsFieldsAndAnotherClosesThem() {
        showToday(mutableListOf())
        compose.onNodeWithTag("title:bank").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("page:bank").assertExists()
        compose.onNodeWithText("Once on Tue 1 Dec at 10:30").assertExists()
        compose.onNodeWithText(ItemWords.ADD_REMINDER).assertExists()
        compose.onNodeWithText("Home").assertExists()
        compose.onNodeWithText(ItemWords.ADD_NOTE).assertExists()
        compose.onNodeWithTag("title:bank").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("page:bank").assertDoesNotExist()
    }

    @Test
    fun deleteMovesTheItemToTheTrashOnceAndUndoBringsItBack_SPEC_R256() {
        showToday(mutableListOf())
        compose.onNodeWithTag("title:bank").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(ItemWords.DELETE).performClick()
        compose.waitForIdle()
        assertEquals(listOf("delete:bank"), deletes)
        compose.onNodeWithTag("page:bank").assertDoesNotExist()
        compose.onNodeWithText(ItemWords.DELETED).assertExists()
        compose.onNodeWithText(TodayWords.UNDO).performClick()
        compose.waitForIdle()
        assertEquals(listOf("delete:bank", "restore:bank"), deletes)
    }

    @Test
    fun aDeleteThatFailedOffersNoUndo_SPEC_R256() {
        showToday(mutableListOf(), deleteWorks = false)
        compose.onNodeWithTag("title:bank").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("page:delete").performClick()
        compose.waitForIdle()
        assertEquals(listOf("delete:bank"), deletes)
        compose.onNodeWithText(ItemWords.DELETED).assertDoesNotExist()
    }

    @Test
    fun aRepeatingItemsDeleteSaysItTakesEveryRepeat_SPEC_R256() {
        val weekly = Recurrence.Rule(RRule(Frequency.WEEKLY, byDay = listOf(WeekdayNum(null, DayOfWeek.TUESDAY))))
        showToday(mutableListOf(), item.copy(recurrence = weekly))
        compose.onNodeWithTag("title:bank").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(ItemWords.DELETE_SERIES).assertExists()
        compose.onNodeWithText(ItemWords.DELETE).assertDoesNotExist()
    }

    @Test
    fun skipForTodayIsOnTodaysPageOfARepeatingItemsOpenOccurrenceAndUndoTakesItAway_SPEC_R257() {
        val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))
        fun repeating(id: String, on: LocalDate, done: Boolean = false) =
            TodayRow(id, ItemKind.TASK, id, on, LocalTime(7, 0), null, null, LocalDateTime(on, LocalTime(7, 0)), done, 0, null)
        val stretch = repeating("stretch", dec1)
        val walk = repeating("walk", LocalDate(2026, 11, 30))
        val log = mutableListOf<String>()
        compose.setContent {
            MaterialTheme {
                TodayScreen(
                    refresh = 0,
                    actions = TodayActions(
                        load = { Today(dec1, TodayZone(listOf(walk), emptyList()), TodayZone(listOf(stretch, row), emptyList()), LocalDateTime(2026, 12, 2, 0, 0)) },
                        tick = { false },
                        untick = { },
                        item = { id -> if (id == "bank") item else item.copy(id = id, title = id, start = LocalDate(2026, 11, 1), at = LocalTime(7, 0), recurrence = daily) },
                        skipToday = { r -> log += "skip:${r.itemId}@${r.occurrence}"; "edit-1" },
                        unskip = { id -> log += "unskip:$id" },
                    ),
                    onCapture = { },
                )
            }
        }
        // Not on a one-off, nor on an occurrence still open from an earlier day.
        compose.onNodeWithText("${TodayWords.EARLIER} · 1").performClick()
        compose.waitForIdle()
        for (id in listOf("bank", "walk")) {
            compose.onNodeWithTag("title:$id").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("page:$id").assertExists()
            compose.onNodeWithTag("page:skip").assertDoesNotExist()
            compose.onNodeWithTag("title:$id").performClick()
            compose.waitForIdle()
        }
        assertEquals(false, skipsToday(stretch.copy(done = true), dec1))
        compose.onNodeWithTag("title:stretch").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(ItemWords.SKIP_TODAY).performClick()
        compose.waitForIdle()
        assertEquals(listOf("skip:stretch@2026-12-01T07:00"), log)
        compose.onNodeWithTag("page:stretch").assertDoesNotExist()
        compose.onNodeWithText(ItemWords.SKIPPED).assertExists()
        compose.onNodeWithText(TodayWords.UNDO).performClick()
        compose.waitForIdle()
        assertEquals(listOf("skip:stretch@2026-12-01T07:00", "unskip:edit-1"), log)
    }

    @Test
    fun whenOpensTheSheetAndDoneWithNoChangeWritesNothing_SPEC_R249() {
        val written = mutableListOf<Pair<String, Schedule?>>()
        showToday(written)
        compose.onNodeWithTag("title:bank").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("page:when").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("when-sheet").assertExists()
        compose.onNodeWithTag("when:done").performClick()
        compose.waitForIdle()
        assertEquals(emptyList<Pair<String, Schedule?>>(), written)
    }

    @Test
    fun doneOnARuleTheSentenceCannotSayLeavesItAsItWas_SPEC_R249() {
        // Cron's "the 1st, or any Monday": the page reads it as its own rule, and the sheet opens on a Once.
        val cron = Recurrence.RuleSet(listOf(RRule(Frequency.MONTHLY, byMonthDay = listOf(1)), RRule(Frequency.WEEKLY, byDay = listOf(WeekdayNum(null, DayOfWeek.MONDAY)))))
        val written = mutableListOf<Pair<String, Schedule?>>()
        showToday(written, item.copy(recurrence = cron))
        compose.onNodeWithTag("title:bank").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(ItemWords.OWN_RULE).assertExists()
        compose.onNodeWithTag("page:when").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("when:done").performClick()
        compose.waitForIdle()
        assertEquals(emptyList<Pair<String, Schedule?>>(), written)
    }

    @Test
    fun doneOnAnItemWithNoDateGivesItTheDateShown_SPEC_R249() {
        val written = mutableListOf<Pair<String, Schedule?>>()
        showToday(written, item.copy(start = null, at = null))
        compose.onNodeWithTag("title:bank").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(ItemWords.ADD_DATE).assertExists()
        compose.onNodeWithTag("page:when").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("when:done").performClick()
        compose.waitForIdle()
        assertEquals(listOf<Pair<String, Schedule?>>("bank" to Schedule(dec1)), written)
    }

    @Test
    fun everyChangeInTheSheetIsOneUndoStepAndDoneHandsBackTheSentence_SPEC_R249() {
        var done: When? = null
        val weekly = When(true, dec1, unit = WhenUnit.WEEK, time = WhenTime.At(listOf(LocalTime(9, 0))))
        compose.setContent {
            MaterialTheme {
                WhenSheet(weekly, "bank", LocalDateTime(dec1, LocalTime(8, 0)), onDone = { done = it }, onCancel = { }, entry = Slot.INTERVAL)
            }
        }
        compose.onNodeWithTag("when:undo").assertIsNotEnabled()
        compose.onNodeWithTag("chip:2").performClick()
        compose.onNodeWithTag("chip:days").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("when:undo").assertIsEnabled()
        compose.onNodeWithTag("when:undo").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("when:redo").assertIsEnabled()
        compose.onNodeWithTag("when:done").performClick()
        compose.waitForIdle()
        assertEquals("Every 2 weeks on Tue at 09:00, forever", done?.text(dec1))
    }

    @Test
    fun cancelHandsBackNothing() {
        var done: When? = null
        var cancelled = false
        compose.setContent {
            MaterialTheme {
                WhenSheet(When(false, dec1), "bank", LocalDateTime(dec1, LocalTime(8, 0)), onDone = { done = it }, onCancel = { cancelled = true })
            }
        }
        compose.onNodeWithTag("when:cancel").performClick()
        compose.waitForIdle()
        assertNull(done)
        assertEquals(true, cancelled)
    }
}
