package com.hazia.factotum.alarm

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.hazia.factotum.FactotumApplication
import com.hazia.factotum.MainActivity
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The one ringing screen and the alarms it is opened for (SPEC:R60). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = FactotumApplication::class)
class RingingActivityTest {

    @get:Rule(order = 0) val compose = createEmptyComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private val app get() = RuntimeEnvironment.getApplication() as FactotumApplication

    @Before fun opened() { runBlocking { app.data.await() } }

    /** Once what a snooze set going has ended: cut off by the closing, it would keep the alarms' lock from the tests after. */
    @After fun close() {
        runBlocking {
            withTimeout(20_000) { app.scope.coroutineContext.job.children.forEach { it.join() } }
            app.data.await().close()
        }
    }

    private fun alarm(id: String, title: String, fromNow: Duration): Ring =
        Ring(id, "item-$id", (Clock.System.now() + fromNow).toLocalDateTime(TimeZone.currentSystemDefault()), title, AlertKind.ALARM)

    private fun open(ring: Ring): ActivityController<RingingActivity> =
        Robolectric.buildActivity(RingingActivity::class.java, RingingActivity.intent(app, ring)).setup().also { compose.waitForIdle() }

    private fun shows(title: String) = compose.onNodeWithTag("ringing-title").assertTextEquals(title)

    private fun slide() {
        compose.onNodeWithTag("slide-to-dismiss").performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        compose.waitForIdle()
    }

    private fun up() = Notifier.showing(app).map { it.reminderId }

    /** An alarm that goes off while another's screen is up gets the screen; dismissed, the other comes back, and the last one closes it. */
    @Test
    fun aSecondAlarmGetsItsScreenAndTheFirstComesBack_SPEC_R60() {
        val pills = alarm("a", "Pills", -(5.minutes))
        val bins = alarm("b", "Bins", -(1.minutes))
        Notifier.post(app, pills)
        val screen = open(pills)
        shows("Pills")

        Notifier.post(app, bins)
        screen.newIntent(RingingActivity.intent(app, bins))
        compose.waitForIdle()
        shows("Bins")
        // Turned on its side, it still shows the second.
        screen.recreate()
        compose.waitForIdle()
        shows("Bins")

        slide()
        shows("Pills")
        assertEquals(listOf("a"), up(), "dismissing one alarm took down the other")
        assertFalse(screen.get().isFinishing, "the screen closed on an alarm still up")

        slide()
        assertEquals(emptyList(), up())
        assertTrue(screen.get().isFinishing)
    }

    /** With the phone in use the second shows as a heads-up and opens no screen: answering the first turns the screen to it. */
    @Test
    fun answeringOneAlarmTurnsToTheOtherStillUp_SPEC_R60() {
        val pills = alarm("a", "Pills", -(5.minutes))
        Notifier.post(app, pills)
        val screen = open(pills)
        Notifier.post(app, alarm("b", "Bins", -(1.minutes)))

        compose.onNodeWithTag("snooze").performClick()
        compose.waitForIdle()

        shows("Bins")
        assertFalse(screen.get().isFinishing)
    }

    /** Before the phone's first unlock the screen shows the alarm and its Snooze silences it at once, kept until it can be written. */
    @Test
    fun beforeTheFirstUnlockTheScreenSnoozes_SPEC_R60() {
        shadowOf(app.getSystemService(android.os.UserManager::class.java)).setUserUnlocked(false)
        val pills = alarm("a", "Pills", -(1.minutes))
        Notifier.post(app, pills)
        val screen = open(pills)
        shows("Pills")

        compose.onNodeWithTag("snooze").performClick()
        compose.waitForIdle()

        assertEquals(emptyList(), up())
        assertTrue(screen.get().isFinishing)
        runBlocking { withTimeout(20_000) { app.scope.coroutineContext.job.children.forEach { it.join() } } }
        assertEquals(listOf("a" to pills.of), BeforeUnlock.snoozed(app).map { it.reminderId to it.of })
    }

    /** An alarm whose time was up while another's screen is shown is not the next to answer (SPEC:R262). */
    @Test
    fun anAlarmThatStoppedIsNotTheNextToAnswer_SPEC_R262() {
        val pills = alarm("a", "Pills", -(20.minutes))
        val bins = alarm("b", "Bins", -(1.minutes))
        Notifier.post(app, bins)
        Notifier.postRang(app, pills, Clock.System.now() - 20.minutes, TimeZone.currentSystemDefault())
        val screen = open(bins)

        slide()

        assertTrue(screen.get().isFinishing)
        assertEquals(listOf("a"), up())
    }

    /** An alarm answered from its notification, or done on another device, does not stay on the screen. */
    @Test
    fun anAlarmTakenDownElsewhereLeavesTheScreen_SPEC_R60() {
        val pills = alarm("a", "Pills", -(5.minutes))
        Notifier.post(app, pills)
        val screen = open(pills)

        Notifier.cancel(app, "another")
        compose.waitForIdle()
        assertFalse(screen.get().isFinishing, "another reminder's going closed it")

        Notifier.cancel(app, "a")
        compose.waitForIdle()
        assertTrue(screen.get().isFinishing)
    }

    /**
     * Opened for an alarm still to come, it shows nothing to snooze, which would move the alarm from its time (SPEC:R57):
     * it opens the app. One that is up is shown whatever the clock now says, as after a flight west.
     */
    @Test
    fun anAlarmStillToComeOpensTheAppInstead_SPEC_R57() {
        val tomorrow = alarm("a", "Pills", 8.hours)
        val screen = Robolectric.buildActivity(RingingActivity::class.java, RingingActivity.intent(app, tomorrow)).create()
        assertTrue(screen.get().isFinishing)
        assertEquals(MainActivity::class.java.name, shadowOf(screen.get()).nextStartedActivity?.component?.className)

        Notifier.post(app, tomorrow)
        val ringing = open(tomorrow)
        assertFalse(ringing.get().isFinishing)
        assertNull(shadowOf(ringing.get()).nextStartedActivity)
        shows("Pills")
    }
}
