package com.hazia.factotum.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.hazia.factotum.core.habit.Connective
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.habit.HabitTimes
import com.hazia.factotum.data.item.Cue
import com.hazia.factotum.data.item.HabitEntry
import com.hazia.factotum.data.item.HabitIf
import com.hazia.factotum.data.item.HabitLine
import com.hazia.factotum.data.item.HabitSection
import com.hazia.factotum.data.item.HabitsDay
import com.hazia.factotum.data.item.IfChoice
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.Step
import com.hazia.factotum.data.item.Today
import com.hazia.factotum.data.item.TodayRow
import com.hazia.factotum.data.item.TodayZone
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.DayOfWeek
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

/** The Habits screen and the New habit sheet (M1 step 4, SPEC:R251). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w412dp-h1600dp")
class HabitsScreenTest {

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private val day = LocalDate(2026, 10, 5)
    private val waking = Cue(Connective.AFTER, "waking")
    private val stretch = HabitLine("stretch", "Stretch", LocalDateTime(2026, 10, 5, 7, 0), LocalTime(7, 0), true, null, false, Energy.LOW)
    private val pills = HabitLine("pills", "Take pills", LocalDateTime(2026, 10, 5, 7, 10), LocalTime(7, 10), true, null, false, Energy.MID)
    private val read = HabitLine("read", "Read", LocalDateTime(2026, 10, 5, 0, 0), null, false, Cue(Connective.BEFORE, "bed"), false, Energy.MID)
    private val water = HabitLine("water", "Water the plants", LocalDateTime(2026, 10, 5, 13, 0), LocalTime(13, 0), true, null, false, Energy.LOW)
    private val walked = HabitLine("walk", "Walk", LocalDateTime(2026, 10, 5, 8, 0), LocalTime(8, 0), true, null, true, Energy.MID)

    private fun habitsDay(filter: Energy = Energy.HIGH) = HabitsDay(
        day, filter,
        listOf(
            HabitSection("block-morning", null, listOf(HabitEntry.Routine("morning", "Morning routine", waking, listOf(stretch, pills), 2, 3))),
            HabitSection("block-midday", null, listOf(HabitEntry.Single(water))),
            HabitSection(null, null, listOf(HabitEntry.Single(read))),
        ),
        listOf(walked),
    )

    private class Calls {
        val logged = mutableListOf<HabitLine>()
        val unlogged = mutableListOf<HabitLine>()
        val filters = mutableListOf<Energy>()
        val created = mutableListOf<List<Any?>>()
        val deleted = mutableListOf<String>()
    }

    private fun show(calls: Calls, ifs: List<HabitIf> = emptyList(), added: suspend () -> Added? = { Added.Made("new") }) =
        compose.setContent {
            MaterialTheme {
                HabitsScreen(
                    0,
                    HabitActions(
                        load = { habitsDay() },
                        log = { calls.logged += it; true },
                        unlog = { calls.unlogged += it; true },
                        setFilter = { calls.filters += it },
                        ifs = { ifs },
                        create = { title, takes, times, energy -> calls.created += listOf(title, takes, times, energy); added() },
                        delete = { calls.deleted += it },
                    ),
                )
            }
        }

    @Test
    fun sectionsTakeTheDefaultBlockNamesAndARoutineShowsItsNameOverItsIf() {
        show(Calls())
        compose.onNodeWithText("Morning").assertIsDisplayed()
        compose.onNodeWithText("Midday").assertIsDisplayed()
        compose.onNodeWithText("Any time").assertIsDisplayed()
        compose.onNodeWithText("Morning routine").assertIsDisplayed()
        compose.onNodeWithText("After waking").assertIsDisplayed()
        // The filter hides one of the routine's three steps.
        compose.onNodeWithTag("routine:morning:shown", useUnmergedTree = true).assertTextEquals("2 of 3 steps")
        // A lone habit's if sits above its title.
        compose.onNodeWithText("Before bed").assertIsDisplayed()
    }

    @Test
    fun theDoneCircleLogsTheOccurrenceAndUndoTakesItBack() {
        val calls = Calls()
        show(calls)
        compose.onNodeWithTag("done:${stretch.habitId}:${stretch.occurrence}").performClick()
        compose.waitForIdle()
        assertEquals(listOf(stretch), calls.logged)
        compose.onNodeWithTag("toast:undo").performClick()
        compose.waitForIdle()
        assertEquals(listOf(stretch), calls.unlogged)
    }

    @Test
    fun doneHabitsFoldIntoDoneTodayAndATapOnTheirCircleTakesTheLogBack() {
        val calls = Calls()
        show(calls)
        compose.onNodeWithText("Done today · 1").assertIsDisplayed()
        compose.onNodeWithTag("habits:done").performClick()
        compose.onNodeWithTag("done:${walked.habitId}:${walked.occurrence}").performClick()
        compose.waitForIdle()
        assertEquals(listOf(walked), calls.unlogged)
    }

    /** A Done circle says what it does and to which habit, with its time, as a habit can have several in a day. */
    @Test
    fun theDoneCircleNamesItsHabitForTheScreenReader() {
        show(Calls())
        compose.onNodeWithTag("done:${stretch.key()}").assertContentDescriptionEquals("Done, Stretch, 07:00")
        compose.onNodeWithTag("habits:done").performClick()
        compose.onNodeWithTag("done:${walked.key()}").assertContentDescriptionEquals("Done, Walk, 08:00")
    }

    @Test
    fun todaysRoutinesZoneListsTheDaysOpenHabitsFlatAndLogsThem() {
        val calls = Calls()
        compose.setContent {
            MaterialTheme {
                TodayScreen(
                    0,
                    TodayActions(
                        load = { Today(day, TodayZone(emptyList(), emptyList()), TodayZone(emptyList(), emptyList()), LocalDateTime(2026, 10, 6, 0, 0)) },
                        tick = { false },
                        untick = { },
                        item = { null },
                        setSchedule = { _, _ -> false },
                    ),
                    onCapture = { },
                    habits = HabitActions(load = { habitsDay() }, log = { calls.logged += it; true }),
                )
            }
        }
        compose.onNodeWithText("Routines").assertIsDisplayed()
        // Flat: the routine's steps without its header, then the rest in the screen's order.
        compose.onNodeWithText("Morning routine").assertDoesNotExist()
        compose.onNodeWithTag("habit:${pills.key()}").assertIsDisplayed()
        compose.onNodeWithTag("habit:${read.key()}").assertIsDisplayed()
        compose.onNodeWithText("Done today · 1").assertIsDisplayed()
        compose.onNodeWithTag("done:${pills.key()}").performClick()
        compose.waitForIdle()
        assertEquals(listOf(pills), calls.logged)
    }

    /** SPEC:R251: habits at a time no block holds stand under no heading, in more than one place of the day. */
    @Test
    fun habitsAtATimeNoBlockHoldsStandUnderNoHeading_SPEC_R251() {
        val loose = HabitsDay(
            day, Energy.HIGH,
            listOf(
                HabitSection(null, null, listOf(HabitEntry.Single(stretch)), anyTime = false),
                HabitSection("block-midday", null, listOf(HabitEntry.Single(water))),
                HabitSection(null, null, listOf(HabitEntry.Single(pills)), anyTime = false),
            ),
            emptyList(),
        )
        compose.setContent { MaterialTheme { HabitsScreen(0, HabitActions(load = { loose })) } }
        listOf("Stretch", "Midday", "Water the plants", "Take pills").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onAllNodesWithText("Any time").assertCountEquals(0)
        // A line ends Midday above the pills, and the first has nothing above it to end.
        compose.onAllNodesWithTag("habits:loose").assertCountEquals(1)
        val line = compose.onNodeWithTag("habits:loose").getUnclippedBoundsInRoot().top
        assertTrue(line > compose.onNodeWithText("Water the plants").getUnclippedBoundsInRoot().top)
        assertTrue(line < compose.onNodeWithText("Take pills").getUnclippedBoundsInRoot().top)
    }

    /** SPEC:R72: an occurrence added at the series' own time, as "Keep both" can leave one, has a row beside the series'. */
    @Test
    fun twoOccurrencesAtOneTimeAreTwoRowsOnTodayAndInHabits_SPEC_R72() {
        val both = HabitsDay(
            day, Energy.HIGH,
            listOf(HabitSection("block-morning", null, listOf(HabitEntry.Routine("morning", "Morning routine", waking, listOf(stretch, stretch), 1, 1), HabitEntry.Single(pills), HabitEntry.Single(pills)))),
            emptyList(),
        )
        val bins = TodayRow("bins", ItemKind.TASK, "Bins", day, LocalTime(9, 0), null, null, LocalDateTime(2026, 10, 5, 9, 0), false, 0, null)
        var today by mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                val habits = HabitActions(load = { both })
                if (today) {
                    TodayScreen(
                        0,
                        TodayActions(
                            load = { Today(day, TodayZone(emptyList(), emptyList()), TodayZone(listOf(bins, bins), emptyList()), LocalDateTime(2026, 10, 6, 0, 0)) },
                            tick = { false }, untick = { }, item = { null }, setSchedule = { _, _ -> false },
                        ),
                        onCapture = { }, habits = habits,
                    )
                } else {
                    HabitsScreen(0, habits)
                }
            }
        }
        compose.onAllNodesWithText("Bins").assertCountEquals(2)
        compose.onAllNodesWithText("Take pills").assertCountEquals(2)
        today = false
        compose.waitForIdle()
        compose.onAllNodesWithText("Take pills").assertCountEquals(2)
        compose.onAllNodesWithText("Stretch").assertCountEquals(2)
    }

    @Test
    fun theEnergyChipsSetTheFilter() {
        val calls = Calls()
        show(calls)
        compose.onNodeWithTag("energy:LOW").performClick()
        compose.waitForIdle()
        assertEquals(listOf(Energy.LOW), calls.filters)
    }

    @Test
    fun theSheetAddsAHabitUnderANewIfOnceBothBlanksAreWritten() {
        val calls = Calls()
        show(calls)
        compose.onNodeWithTag("habits:add").performClick()
        compose.onNodeWithTag("habit:add").assertDoesNotExist()
        compose.onNodeWithTag("habit:premise").performTextInput("breakfast")
        compose.onNodeWithTag("habit:title").performTextInput("Floss")
        compose.onNodeWithText("A new if, with this one habit").assertIsDisplayed()
        compose.onNodeWithTag("habit:connective").performClick()
        compose.onNodeWithText("After").performClick()
        compose.onNodeWithTag("habit:add").performClick()
        compose.waitForIdle()
        val (title, takes, times, energy) = calls.created.single()
        assertEquals("Floss", title)
        assertEquals(IfChoice.New(Connective.AFTER, "breakfast"), takes)
        assertEquals(HabitTimes(HabitTimes.EVERY_DAY, emptyList()), times)
        assertEquals(Energy.DEFAULT, energy)
        compose.onNodeWithText("Habit added").assertIsDisplayed()
    }

    @Test
    fun aChosenIfIsJoinedAndTheReadoutSaysWhichStepItBecomes() {
        val calls = Calls()
        val morning = HabitIf("morning", Connective.AFTER, "waking", "Morning routine", listOf(Step("stretch", Energy.LOW), Step("pills", Energy.MID)))
        show(calls, ifs = listOf(morning))
        compose.onNodeWithTag("habits:add").performClick()
        compose.onNodeWithText("Available ifs · 1").assertIsDisplayed()
        compose.onNodeWithTag("if:morning").performClick()
        compose.onNodeWithText("Joins “Morning routine” as step 3").assertIsDisplayed()
        compose.onNodeWithTag("habit:title").performTextInput("Make the bed")
        compose.onNodeWithTag("habit:add").performClick()
        compose.waitForIdle()
        assertEquals(IfChoice.Existing("morning"), calls.created.single()[1])
    }

    @Test
    fun undoAndRedoStepThroughTheSentence() {
        show(Calls())
        compose.onNodeWithTag("habits:add").performClick()
        compose.onNodeWithTag("habit:days").performClick()
        compose.onNodeWithTag("day:${DayOfWeek.MONDAY.name}").performClick()
        compose.onNodeWithText("Mon,").assertIsDisplayed()
        compose.onNodeWithTag("habit:undo").performClick()
        compose.onNodeWithText("every day,").assertIsDisplayed()
        compose.onNodeWithTag("habit:redo").performClick()
        compose.onNodeWithText("Mon,").assertIsDisplayed()
    }

    @Test
    fun aRoutineThatWouldMissTheStepAsksAndAddsWithTheConsent() {
        val calls = Calls()
        val morning = HabitIf("morning", Connective.AFTER, "waking", "Morning routine", listOf(Step("stretch", Energy.LOW), Step("pills", Energy.MID)))
        var anyway = 0
        show(calls, ifs = listOf(morning)) { Added.Asks("Morning routine") { anyway++; "new" } }
        compose.onNodeWithTag("habits:add").performClick()
        compose.onNodeWithTag("if:morning").performClick()
        compose.onNodeWithTag("habit:title").performTextInput("Run")
        compose.onNodeWithTag("habit:add").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Its times fall outside “Morning routine”, so it would not show in that routine's run.").assertIsDisplayed()
        compose.onNodeWithTag("habit:anyway").performClick()
        compose.waitForIdle()
        assertEquals(1, calls.created.size)
        assertEquals(1, anyway)
        compose.onNodeWithText("Habit added").assertIsDisplayed()
    }

    @Test
    fun noToTheRoutinesQuestionKeepsTheSheetAsWritten() {
        val morning = HabitIf("morning", Connective.AFTER, "waking", "Morning routine", listOf(Step("stretch", Energy.LOW), Step("pills", Energy.MID)))
        show(Calls(), ifs = listOf(morning)) { Added.Asks("Morning routine") { "new" } }
        compose.onNodeWithTag("habits:add").performClick()
        compose.onNodeWithTag("if:morning").performClick()
        compose.onNodeWithTag("habit:title").performTextInput("Run")
        compose.onNodeWithTag("habit:add").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("habit:not-anyway").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("habit:anyway").assertDoesNotExist()
        compose.onNodeWithTag("habit:title").assertTextEquals("the habit", "Run")
        compose.onNodeWithText("Joins “Morning routine” as step 3").assertIsDisplayed()
    }

    @Test
    fun aSecondTapOnAddWhileTheFirstSavesMakesNoSecondHabit() {
        val calls = Calls()
        val saved = CompletableDeferred<Added?>()
        show(calls) { saved.await() }
        compose.onNodeWithTag("habits:add").performClick()
        compose.onNodeWithTag("habit:premise").performTextInput("breakfast")
        compose.onNodeWithTag("habit:title").performTextInput("Floss")
        compose.onNodeWithTag("habit:add").performClick()
        compose.onNodeWithTag("habit:add").performClick()
        compose.waitForIdle()
        saved.complete(Added.Made("new"))
        compose.waitForIdle()
        assertEquals(1, calls.created.size)
    }

    /** An add can wait out a sync pass: Cancel meanwhile takes back what it makes, and leaves a sheet opened since alone. */
    @Test
    fun cancelWhileTheAddIsSavingTakesTheHabitBack() {
        val calls = Calls()
        val saved = CompletableDeferred<Added?>()
        show(calls) { saved.await() }
        compose.onNodeWithTag("habits:add").performClick()
        compose.onNodeWithTag("habit:premise").performTextInput("breakfast")
        compose.onNodeWithTag("habit:title").performTextInput("Floss")
        compose.onNodeWithTag("habit:add").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("habit:cancel").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("habits:add").performClick()
        compose.waitForIdle()
        saved.complete(Added.Made("new"))
        compose.waitForIdle()
        assertEquals(listOf("new"), calls.deleted)
        compose.onNodeWithText("Habit added").assertDoesNotExist()
        compose.onNodeWithTag("habit:title").assertExists()
    }

    /** The write goes on in the app's own scope when the screen is left; so does taking it back. */
    @Test
    fun cancelTakesTheHabitBackThoughTheScreenIsLeftBeforeTheAddEnds() {
        val app = CoroutineScope(Dispatchers.Default)
        val saved = CompletableDeferred<Added?>()
        val deleted = CompletableDeferred<String>()
        var here by mutableStateOf(true)
        val actions = HabitActions(
            load = { habitsDay() }, create = { _, _, _, _ -> saved.await() }, delete = { deleted.complete(it) },
            outliving = { change -> app.async { change() }.await() },
        )
        compose.setContent { MaterialTheme { if (here) HabitsScreen(0, actions) } }
        compose.onNodeWithTag("habits:add").performClick()
        compose.onNodeWithTag("habit:premise").performTextInput("breakfast")
        compose.onNodeWithTag("habit:title").performTextInput("Floss")
        compose.onNodeWithTag("habit:add").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("habit:cancel").performClick()
        compose.waitForIdle()
        here = false
        compose.waitForIdle()
        saved.complete(Added.Made("new"))
        assertEquals("new", runBlocking { withTimeout(5_000) { deleted.await() } })
        app.cancel()
    }

    @Test
    fun anAddThatDidNotSaveKeepsTheSheetAsWritten() {
        val calls = Calls()
        show(calls) { null }
        compose.onNodeWithTag("habits:add").performClick()
        compose.onNodeWithTag("habit:premise").performTextInput("breakfast")
        compose.onNodeWithTag("habit:title").performTextInput("Floss")
        compose.onNodeWithTag("habit:add").performClick()
        compose.waitForIdle()
        assertEquals(1, calls.created.size)
        compose.onNodeWithTag("habit:title").assertTextEquals("the habit", "Floss")
        compose.onNodeWithText("Habit added").assertDoesNotExist()
    }
}
