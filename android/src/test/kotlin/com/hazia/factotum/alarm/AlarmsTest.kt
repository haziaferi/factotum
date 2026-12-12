package com.hazia.factotum.alarm

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.job.JobScheduler
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.hazia.factotum.core.settings.Settings
import com.hazia.factotum.data.AndroidDataLayer
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The plain Application: FactotumApplication would open the real database and set real alarms behind each test.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class AlarmsTest {

    @get:Rule val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(AlarmManager::class.java)

    private fun ring(id: String, at: String, kind: AlertKind = AlertKind.NOTIFICATION) =
        Ring(id, "item-$id", LocalDateTime.parse(at), "Take the bins out", kind)

    /** SPEC:R60: a missed firing rings once, late; one still to come is set, not rung. */
    @Test
    fun aMissedFiringRingsLateAndAComingOneIsSet() {
        val now = LocalDateTime.parse("2026-12-01T12:00")
        val plan = AlarmPlan.of(
            missed = listOf(ring("a", "2026-12-01T09:00"), ring("b", "2026-12-01T13:00")),
            next = listOf(ring("a", "2026-12-02T09:00"), ring("b", "2026-12-01T13:00")),
            now = now.toInstant(TimeZone.UTC),
            zone = TimeZone.UTC,
        )

        assertEquals(listOf("a"), plan.late.map { it.reminderId })
        assertEquals(listOf("2026-12-02T09:00", "2026-12-01T13:00"), plan.upcoming.map { it.at.toString() })
    }

    /**
     * The firing an alarm has just rung is not rung again as missed, and only it: another reminder's
     * firing due before it, still on its way, rings late at this refresh rather than never.
     */
    @Test
    fun onlyTheFiringJustRungIsLeftOutOfTheMissedOnes() {
        val now = LocalDateTime.parse("2026-12-01T09:05")
        val a = ring("a", "2026-12-01T09:05", AlertKind.ALARM)
        val plan = AlarmPlan.of(missed = listOf(ring("b", "2026-12-01T09:01"), a), next = emptyList(), now = now.toInstant(TimeZone.UTC), zone = TimeZone.UTC, handled = a)

        assertEquals(listOf("b"), plan.late.map { it.reminderId })
    }

    /**
     * SPEC:R60: in the hour a clock turned back repeats, a firing rings in the first pass and only
     * then: in the second, it is neither set again for a moment gone (which rings at once) nor read as
     * still to come, and the firings are read from that hour's end.
     */
    @Test
    fun aFiringInTheHourAClockTurnedBackRepeatsRingsOnce() {
        val rome = TimeZone.of("Europe/Rome")
        val firstPass = LocalDateTime.parse("2026-10-25T02:20").toInstant(rome)
        val secondPass = firstPass + 1.hours
        assertEquals(LocalDateTime.parse("2026-10-25T02:20"), secondPass.toLocalDateTime(rome))
        val rang = ring("a", "2026-10-25T02:30")

        assertEquals(LocalDateTime.parse("2026-10-25T02:20"), AlarmPlan.readFrom(firstPass, rome))
        assertEquals(listOf("a"), AlarmPlan.of(emptyList(), listOf(rang), firstPass, rome).upcoming.map { it.reminderId })

        assertEquals(LocalDateTime.parse("2026-10-25T02:59:59.999999999"), AlarmPlan.readFrom(secondPass, rome))
        assertEquals(emptyList(), AlarmPlan.of(emptyList(), listOf(rang), secondPass, rome).upcoming)
        assertEquals(LocalDateTime.parse("2026-10-25T05:20"), AlarmPlan.readFrom(secondPass + 3.hours, rome))
    }

    /** SPEC:R60: one missed in the first pass of a repeated hour, the phone off, rings late in the second, as it is past. */
    @Test
    fun aFiringMissedInTheFirstPassOfARepeatedHourRingsLateInTheSecond() {
        val rome = TimeZone.of("Europe/Rome")
        val secondPass = LocalDateTime.parse("2026-10-25T02:10").toInstant(rome) + 1.hours

        val plan = AlarmPlan.of(missed = listOf(ring("a", "2026-10-25T02:40")), next = emptyList(), now = secondPass, zone = rome)

        assertEquals(listOf("a"), plan.late.map { it.reminderId })
    }

    /**
     * SPEC:R60: a receiver lets its broadcast go after its budget, though the data layer is still held,
     * and what it was doing goes on and ends once the layer is free; work that ends first lets it go at once.
     */
    @Test
    fun aReceiverLetsItsBroadcastGoWithinItsBudgetAndItsWorkGoesOn() = runBlocking {
        val scope = kotlinx.coroutines.CoroutineScope(coroutineContext + kotlinx.coroutines.Job())
        val held = kotlinx.coroutines.CompletableDeferred<Unit>()
        var finished = false
        var worked = false
        var late = 0
        finishWithin(scope, budget = 50, finish = { finished = true }, late = { late++ }) { held.await(); worked = true }
        kotlinx.coroutines.delay(200)
        assertTrue(finished)
        assertEquals(1, late)
        assertFalse(worked)
        held.complete(Unit)
        kotlinx.coroutines.delay(50)
        assertTrue(worked)

        var quick = false
        finishWithin(scope, budget = 60_000, finish = { quick = true }, late = { late++ }) {}
        kotlinx.coroutines.delay(50)
        assertTrue(quick)
        assertEquals(1, late, "work that ended in time was taken as late")
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
    }

    /**
     * SPEC:R57: a snooze not written within the budget stops here, without putting the alarm back up,
     * and goes to a job carrying the same ring and the same moment, so it is written even if the app is
     * killed meanwhile.
     */
    @Test
    fun aSnoozeNotWrittenInTimeGoesToAJobWithTheSameMoment() = runBlocking {
        Notifier.createChannels(context)
        val notifications = shadowOf(context.getSystemService(android.app.NotificationManager::class.java))
        val alarm = ring("a", "2026-12-01T09:15", AlertKind.ALARM).copy(of = LocalDateTime.parse("2026-12-01T09:05"))
        val until = LocalDateTime.parse("2026-12-01T09:25:30")
        Notifier.post(context, alarm)
        val scope = kotlinx.coroutines.CoroutineScope(coroutineContext + kotlinx.coroutines.Job())
        var finished = false

        finishWithin(scope, budget = 50, finish = { finished = true }, late = { AlarmReceiver.handOff(context, it, alarm, until) }) {
            AlarmReceiver.snoozeShown(context, alarm) { kotlinx.coroutines.awaitCancellation() }
        }
        kotlinx.coroutines.delay(200)

        assertTrue(finished)
        assertEquals(0, notifications.allNotifications.size, "a snooze handed to the job put the alarm back up")
        val job = assertNotNull(context.getSystemService(JobScheduler::class.java).getPendingJob(SnoozeJob.id("a")))
        assertEquals(alarm to until, SnoozeJob.read(job.extras))
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
    }

    /** SPEC:R57: a ring carries the firing it stands for through its intent, so a snooze of a snooze names it. */
    @Test
    fun aRingCarriesTheFiringItStandsForThroughItsIntent() {
        val snoozed = ring("a", "2026-12-01T09:15", AlertKind.ALARM).copy(of = LocalDateTime.parse("2026-12-01T09:05"))
        val read = AlarmReceiver.ringOf(AlarmReceiver.putRing(android.content.Intent(), snoozed))

        assertEquals(snoozed, read)
    }

    /** Two firings of one reminder get ringing screens of their own: setting tomorrow's never changes today's. */
    @Test
    fun eachFiringHasARingingScreenIntentOfItsOwn() {
        val today = RingingActivity.intent(context, ring("a", "2026-12-01T09:05", AlertKind.ALARM))
        val tomorrow = RingingActivity.intent(context, ring("a", "2026-12-02T09:05", AlertKind.ALARM))

        assertFalse(today.filterEquals(tomorrow))
    }

    /** SPEC:R60: an ALARM is set as an alarm clock, which Android rings while the app is dead; a NOTIFICATION as an exact alarm. */
    @Test
    fun anAlarmIsSetAsAnAlarmClockAndANotificationAsAnExactAlarm() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Alarms.apply(context, listOf(ring("alarm", "2030-01-01T07:00", AlertKind.ALARM), ring("note", "2030-01-01T08:00")))

        val set = shadowOf(manager).scheduledAlarms
        assertEquals(2, set.size)
        assertEquals(listOf(true, false), set.sortedBy { it.triggerAtMs }.map { it.alarmClockInfo != null }, "the ALARM is an alarm clock, the NOTIFICATION is not")
    }

    /** SPEC:R207: without the exact-alarm permission (Android 12, turned off) an alarm is still set, to ring late rather than never, and the app says so. */
    @Test
    fun withoutTheExactAlarmPermissionAlarmsAreStillSetAndTheAppSaysSo() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        Alarms.apply(context, listOf(ring("alarm", "2030-01-01T07:00", AlertKind.ALARM)))

        assertEquals(1, shadowOf(manager).scheduledAlarms.size)
        assertTrue(Notice.EXACT_ALARMS_OFF in Readiness.missing(context, hasReminders = true))
    }

    /** SPEC:R208: with no reminder yet, nothing is said about permissions: the person would not know why. */
    @Test
    fun withNoReminderNothingIsSaidAboutPermissions() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertEquals(emptySet(), Readiness.missing(context, hasReminders = false))
    }

    /** A reminder that no longer fires (deleted, done, its item trashed) has its alarm taken back. */
    @Test
    fun aReminderThatNoLongerFiresHasItsAlarmCancelled() {
        Alarms.apply(context, listOf(ring("a", "2030-01-01T07:00"), ring("b", "2030-01-01T08:00")))
        Alarms.apply(context, listOf(ring("a", "2030-01-01T07:00")))

        assertEquals(1, shadowOf(manager).scheduledAlarms.size)
    }

    /**
     * Owner, 2026-11-30: an alarm shown as a heads-up offers "Snooze 10 min" and "Open", and no Dismiss;
     * it carries the ringing screen as its full-screen intent and keeps sounding until answered.
     */
    @Test
    fun anAlarmsNotificationOffersSnoozeAndOpenAndNoDismiss() {
        Notifier.createChannels(context)
        val n = Notifier.build(context, ring("a", "2026-12-01T07:00", AlertKind.ALARM))

        assertEquals(Notifier.ALARMS, n.channelId)
        assertEquals(listOf("Snooze 10 min", "Open"), n.actions.map { it.title.toString() })
        assertNotNull(n.fullScreenIntent)
        assertEquals(Notification.CATEGORY_ALARM, n.category)
        assertTrue(n.flags and Notification.FLAG_INSISTENT != 0)
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
    }

    /**
     * SPEC:R226: a heads-up snoozes by its reminder's own length, which its Snooze names, and the length
     * goes with the ring through the snooze's intent and its job; a ring set before lengths snoozes 10 minutes.
     */
    @Test
    fun aHeadsUpSnoozesByItsRemindersLength_SPEC_R226() {
        Notifier.createChannels(context)
        val pill = ring("a", "2026-12-01T07:00", AlertKind.ALARM).copy(snoozeMin = 5)

        assertEquals(listOf("Snooze 5 min", "Open"), Notifier.build(context, pill).actions.map { it.title.toString() })
        val snoozing = assertNotNull(AlarmReceiver.ringOf(AlarmReceiver.snoozeIntent(context, pill)))
        assertEquals(5, snoozing.snoozeMin)
        val until = LocalDateTime.parse("2026-12-01T07:05")
        assertEquals(pill to until, SnoozeJob.read(SnoozeJob.bundle(pill, until)))

        val before = AlarmReceiver.putRing(android.content.Intent(), pill).apply { removeExtra("snooze_min") }
        assertEquals(10, AlarmReceiver.ringOf(before)?.snoozeMin)
        val now = Alarms.localNow()
        val snoozedUntil = AlarmReceiver.snoozeUntil(snoozing.snoozeMin)
        val zone = TimeZone.currentSystemDefault()
        assertEquals(5L, (snoozedUntil.toInstant(zone) - now.toInstant(zone)).inWholeMinutes)
    }

    @Test
    fun aNotificationOpensTheAppAndOffersNoAction() {
        Notifier.createChannels(context)
        val n = Notifier.build(context, ring("a", "2026-12-01T07:00"))

        assertEquals(Notifier.REMINDERS, n.channelId)
        assertNull(n.actions)
        assertNull(n.fullScreenIntent)
        assertNotNull(n.contentIntent)
    }

    /**
     * SPEC:R206: the sentinel tells a force-stop. A first start tells nothing; a start that finds the job
     * pending tells nothing; one that finds this device's value but no job was force-stopped; a value
     * naming another device (a database copied whole) tells nothing.
     */
    @Test
    fun theSentinelTellsAForceStopAndNothingElse() = runBlocking {
        val data = AndroidDataLayer.open(context)
        try {
            assertFalse(Readiness.forceStopped(context, data), "a first start")
            assertTrue(SentinelJob.pending(context))
            assertEquals(data.device, data.get(Settings.FORCE_STOP_SENTINEL))

            assertFalse(Readiness.forceStopped(context, data), "a plain start")

            context.getSystemService(JobScheduler::class.java).cancel(SentinelJob.ID)
            assertTrue(Readiness.forceStopped(context, data), "after a force-stop")
            assertTrue(SentinelJob.pending(context), "the sentinel is set again")

            context.getSystemService(JobScheduler::class.java).cancel(SentinelJob.ID)
            data.set(Settings.FORCE_STOP_SENTINEL, "01ANOTHERDEVICE0000000000")
            assertFalse(Readiness.forceStopped(context, data), "another device's value")
        } finally {
            data.close()
        }
    }

    /**
     * SPEC:R57: a snooze silences the alarm at once, before its write, which may wait out a sync pass;
     * one that fails posts the alarm again rather than leave it silently gone.
     */
    @Test
    fun aSnoozeSilencesAtOnceAndOneThatFailsRingsAgain() = runBlocking {
        Notifier.createChannels(context)
        val notifications = shadowOf(context.getSystemService(android.app.NotificationManager::class.java))
        val alarm = ring("a", "2026-12-01T07:00", AlertKind.ALARM)
        Notifier.post(context, alarm)
        assertFailsWith<IllegalStateException> {
            AlarmReceiver.snoozeShown(context, alarm) {
                assertEquals(0, notifications.allNotifications.size, "the alarm rang on while the snooze waited")
                error("the database is closed")
            }
        }
        assertEquals(1, notifications.allNotifications.size, "a failed snooze left the alarm silently gone")

        AlarmReceiver.snoozeShown(context, alarm) {}
        assertEquals(0, notifications.allNotifications.size, "a written snooze left the alarm up")
    }

    /** The ringing screen (owner, 2026-11-30): "Snooze 10 min", and a slide that dismisses only when taken nearly to the end. */
    @Test
    fun theRingingScreenSnoozesAndASlideToTheEndDismisses() {
        var snoozed = 0
        var dismissed = 0
        compose.setContent { MaterialTheme { Ringing(ring("a", "2026-12-01T07:00", AlertKind.ALARM).copy(snoozeMin = 30), { snoozed++ }, { dismissed++ }) } }

        // SPEC:R226: the bins want 30 minutes, and the button says so.
        compose.onNodeWithText("Snooze 30 min").assertExists()
        compose.onNodeWithTag("snooze").performClick()
        compose.onNodeWithTag("slide-to-dismiss").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        compose.waitForIdle()
        assertEquals(0, dismissed, "half a slide dismissed")

        compose.onNodeWithTag("slide-to-dismiss").performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        compose.waitForIdle()
        assertEquals(1, snoozed)
        assertEquals(1, dismissed)
    }
}
