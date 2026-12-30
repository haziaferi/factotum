package com.hazia.factotum.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.hazia.factotum.data.item.Answer
import com.hazia.factotum.data.item.Clash
import com.hazia.factotum.data.item.Today
import com.hazia.factotum.data.item.TodayZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A change made on two devices apart, asked about on Today (SPEC:R260). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w320dp-h800dp")
class ClashCardTest {

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private val bank = Clash("item:bank", "Call the bank", null, "Once on Tue 1 Dec at 10:30", "Once on Wed 2 Dec at 09:00", true, "1 2")
    private val report = Clash("edit:a:b", "Report", "Tue 8 Dec at 09:00", "On Wed 9 Dec at 09:00", "Skipped", false, "")
    private var waiting: List<Clash>? = listOf(bank, report)
    private var works = true
    private val answers = mutableListOf<Pair<Clash, Answer>>()
    private val refresh = mutableIntStateOf(0)

    private val empty = TodayZone(emptyList(), emptyList())

    private fun open() {
        val actions = TodayActions(
            load = { Today(LocalDate(2026, 12, 1), empty, empty, LocalDateTime(2026, 12, 2, 0, 0)) },
            tick = { false },
            untick = { },
            clashes = { waiting },
            answerClash = { c, a -> answers += c to a; works.also { if (it) waiting = waiting.orEmpty() - c } },
        )
        compose.setContent { MaterialTheme { TodayScreen(refresh = refresh.intValue, actions = actions, onCapture = { }) } }
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag, useUnmergedTree = true).performClick()
        compose.waitForIdle()
    }

    private fun shows(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).assertExists()

    private fun hides(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).assertDoesNotExist()

    @Test
    fun aClashIsARowUnderTheCaptureLineThatOpensIntoBothVersions_SPEC_R260() {
        open()
        assertTrue(compose.onNodeWithTag("clash:item:bank").getBoundsInRoot().top >= compose.onNodeWithTag("today:capture").getBoundsInRoot().bottom)
        shows("Call the bank")
        shows("Tue 8 Dec at 09:00 · Changed on two devices")
        hides(bank.mine)
        tap("clash:row:item:bank")
        // Each version under its own name, and each answer under its own words.
        for ((whose, text) in listOf(ClashWords.MINE to bank.mine, ClashWords.THEIRS to bank.theirs)) compose.onNode(hasText(whose) and hasText(text)).assertExists()
        for ((tag, words) in listOf("clash:mine" to ClashWords.KEEP_MINE, "clash:theirs" to ClashWords.TAKE_THEIRS, "clash:both" to ClashWords.KEEP_BOTH)) {
            compose.onNodeWithTag(tag).assertTextEquals(words)
        }
        for (answer in listOf("clash:mine", "clash:theirs", "clash:both")) compose.onNodeWithTag(answer).assertHeightIsAtLeast(48.dp)
        tap("clash:row:item:bank")
        hides(bank.mine)
        assertEquals(emptyList(), answers)
    }

    @Test
    fun eachAnswerIsSentForTheVersionsShownAndTakesTheCardAway_SPEC_R260() {
        open()
        for ((tag, answer) in listOf("clash:mine" to Answer.KEEP_MINE, "clash:theirs" to Answer.TAKE_THEIRS, "clash:both" to Answer.KEEP_BOTH)) {
            waiting = listOf(bank)
            answers.clear()
            compose.runOnIdle { refresh.intValue++ }
            compose.waitForIdle()
            tap("clash:row:item:bank")
            tap(tag)
            assertEquals(listOf(bank to answer), answers)
            compose.onNodeWithTag("clash:item:bank").assertDoesNotExist()
        }
    }

    @Test
    fun keepBothIsOfferedOnlyWhereItCanBeAnswered_SPEC_R260() {
        open()
        tap("clash:row:edit:a:b")
        shows("Skipped")
        compose.onNodeWithTag("clash:both").assertDoesNotExist()
    }

    /** The question changed while the card was open: nothing is settled, and the card stays open on what is asked now. */
    @Test
    fun anAnswerThatDidNotHoldLeavesTheCardOpenOnTheNewVersions_SPEC_R260() {
        open()
        tap("clash:row:item:bank")
        works = false
        waiting = listOf(bank.copy(theirs = "Once on Thu 3 Dec all day", versions = "1 3"))
        tap("clash:theirs")
        shows("Once on Thu 3 Dec all day")
        hides(bank.theirs)
    }

    @Test
    fun aFailedReadLeavesTheCardAsItWas_SPEC_R260() {
        open()
        waiting = null
        compose.runOnIdle { refresh.intValue++ }
        compose.waitForIdle()
        shows("Call the bank")
    }
}
