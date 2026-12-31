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
import com.hazia.factotum.core.recurrence.RRule
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.schedule.Schedule
import com.hazia.factotum.data.item.Captured
import com.hazia.factotum.data.item.ItemKind
import com.hazia.factotum.data.item.TodayRow
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.ItemReminder
import com.hazia.factotum.data.reminder.Loudness
import com.hazia.factotum.data.reminder.Upcoming
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The plain Application: FactotumApplication would open the real database and set real alarms behind each test.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class AlarmsTest {

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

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
        assertEquals(listOf("2026-12-01T13:00", "2026-12-02T09:00"), plan.upcoming.map { it.at.toString() })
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
        // Waited for, not slept for: on a busy machine a sleep can end before what was due in it.
        suspend fun until(done: () -> Boolean) = kotlinx.coroutines.withTimeout(10_000) { while (!done()) kotlinx.coroutines.delay(5) }
        var finished = false
        var worked = false
        var late = 0
        finishWithin(scope, budget = 50, finish = { finished = true }, late = { late++ }) { held.await(); worked = true }
        until { finished }
        assertEquals(1, late)
        assertFalse(worked)
        held.complete(Unit)
        until { worked }

        var quick = false
        finishWithin(scope, budget = 60_000, finish = { quick = true }, late = { late++ }) {}
        until { quick }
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
        val finished = kotlinx.coroutines.CompletableDeferred<Unit>()

        finishWithin(scope, budget = 50, finish = { finished.complete(Unit) }, late = { AlarmReceiver.handOff(context, it, alarm, until) }) {
            AlarmReceiver.snoozeShown(context, alarm) { kotlinx.coroutines.awaitCancellation() }
        }
        // Until it ends, not for a fixed time: on a busy machine the work alone can outlast one.
        kotlinx.coroutines.withTimeout(10_000) { finished.await() }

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
        assertEquals<Map<String?, Boolean>>(mapOf("alarm" to true, "note" to false), set.associate { shadowOf(it.operation).savedIntent.getStringExtra("reminder") to (it.alarmClockInfo != null) }, "the ALARM is an alarm clock, the NOTIFICATION is not")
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
     * it carries the ringing screen as its full-screen intent. Its sound repeats until the notification goes: when it is
     * answered, or after the length the setting gives (SPEC:R262).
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
        assertEquals(LocalDateTime.parse("2026-12-01T07:05:30"), AlarmReceiver.snoozeUntil(snoozing.snoozeMin, LocalDateTime.parse("2026-12-01T07:00:30").toInstant(zone), zone))
    }

    /**
     * SPEC:R60: tapped in the system's clock or quick settings, the next alarm opens the app. It has not rung, and the
     * ringing screen's Snooze would move it from its time.
     */
    @Test
    fun theSystemsNextAlarmOpensTheAppAndNotTheRingingScreen_SPEC_R60() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Alarms.apply(context, listOf(ring("alarm", "2030-01-01T07:00", AlertKind.ALARM)))

        val shown = assertNotNull(shadowOf(manager).scheduledAlarms.single().alarmClockInfo?.showIntent)
        assertEquals(com.hazia.factotum.MainActivity::class.java.name, shadowOf(shown).savedIntent.component?.className)
    }

    /** Opened from a reminder or a notice, the app comes back as it was left: the running activity is not ended for a new one. */
    @Test
    fun openingTheAppFromANotificationKeepsTheRunningOne() {
        val note = ring("a", "2026-12-01T07:00")
        val notice = UpcomingNotice(listOf(note), NoticeAction.OPEN)
        for (n in listOf(Notifier.build(context, note), Notifier.buildNotice(context, notice))) {
            val flags = shadowOf(n.contentIntent).savedIntent.flags
            assertTrue(flags and android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP == 0 || flags and android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP != 0, "the running activity is ended")
        }
    }

    /** A snoozed alarm's time, kept to the fraction of a second, shows as hours and minutes wherever it shows. */
    @Test
    fun aSnoozedAlarmShowsHoursAndMinutes() {
        val snoozed = LocalDateTime.parse("2026-12-01T07:10:32.481920")
        for (kind in AlertKind.entries) {
            val n = Notifier.build(context, ring("a", "2026-12-01T07:00", kind).copy(at = snoozed))
            assertEquals("07:10", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString(), kind.name)
        }
        val merged = UpcomingNotice(listOf(ring("a", "2026-12-01T07:00"), ring("b", "2026-12-02T07:00")).map { it.copy(at = LocalDateTime(it.at.date, snoozed.time)) }, NoticeAction.OPEN)
        assertEquals("07:10, Wed 2 Dec 07:10", Notices.times(merged))

        compose.setContent { MaterialTheme { Ringing(ring("a", "2026-12-01T07:00", AlertKind.ALARM).copy(at = snoozed), {}, {}) } }
        compose.onNodeWithText("07:10").assertExists()
    }

    /**
     * SPEC:R60, owner 2026-11-30 (no one-tap dismiss in any form): from Android 14 an ongoing notification can be swiped
     * away. An alarm's then comes back, without a sound and opening nothing, still to be snoozed or dismissed by the slide.
     */
    @Test
    fun anAlarmSwipedAwayComesBackWithoutASound() = runBlocking {
        Notifier.createChannels(context)
        val alarm = ring("a", "2026-12-01T07:00", AlertKind.ALARM)
        Notifier.post(context, alarm)
        val swiped = shadowOf(assertNotNull(notifications.allNotifications.single().deleteIntent)).savedIntent
        context.getSystemService(android.app.NotificationManager::class.java).cancelAll()

        val closed = CompletableDeferred<AndroidDataLayer>().apply { completeExceptionally(IllegalStateException("no database")) }
        AlarmReceiver.handle(context, swiped.action, assertNotNull(AlarmReceiver.ringOf(swiped)), closed)

        val back = notifications.allNotifications.single()
        assertEquals(listOf(alarm), Notifier.showing(context))
        assertEquals(listOf("Snooze 10 min", "Open"), back.actions.map { it.title.toString() })
        assertEquals(Notification.GROUP_ALERT_SUMMARY, back.groupAlertBehavior, "it sounds again")
        assertNotNull(back.group)
        assertNull(back.fullScreenIntent, "it opens the ringing screen by itself")
        assertEquals(0, back.flags and Notification.FLAG_INSISTENT)
        assertNull(Notifier.build(context, ring("b", "2026-12-01T07:00")).deleteIntent, "a NOTIFICATION cannot be swiped away")
    }

    /**
     * SPEC:R60: Android refuses an app's 501st alarm with an exception. However many reminders there are, the soonest are
     * set, a sooner one takes the place of the furthest, and each refresh after a firing sets the next.
     */
    @Test
    fun noMoreAlarmsAreSetThanAndroidAllowsAndTheSoonestAre_SPEC_R60() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val start = LocalDateTime.parse("2030-01-01T07:00").toInstant(zone)
        val rings = (0 until 600).map { i ->
            ring("r$i", (start + i.hours).toLocalDateTime(zone).toString(), AlertKind.ALARM).copy(upcoming = Upcoming(on = true))
        }
        fun set() = shadowOf(manager).scheduledAlarms.map { shadowOf(it.operation).savedIntent }
        fun firing() = set().filter { it.action == AlarmReceiver.FIRE }.map { it.getStringExtra("reminder") }.toSet()
        val before = start - 24.hours

        Alarms.apply(context, rings.drop(300), before)
        Alarms.notices(context, rings.drop(300), before, zone)
        Alarms.apply(context, rings.reversed(), before)
        Alarms.notices(context, rings.reversed(), before, zone)

        assertTrue(set().size <= 500, "${set().size} alarms set")
        assertEquals(rings.take(Alarms.MOST).map { it.reminderId }.toSet(), firing(), "not the soonest")
        assertTrue(noticeAlarms().any { it.first == Notices.of(listOf(rings.first())).single().key }, "the soonest notice is not set")

        Alarms.apply(context, rings.drop(1), start)
        assertTrue("r${Alarms.MOST}" in firing(), "once the first rang, the next was not set")
    }

    /** SPEC:R60: a refresh that rang a missed firing, and listed one too late to ring, and then could not set the alarms does neither again at the next. */
    @Test
    fun whatRangLateDoesNotRingAgainWhenSettingTheAlarmsFails_SPEC_R60() = withData { data ->
        data.bins(kind = AlertKind.NOTIFICATION)
        data.bins(time = LocalTime(1, 0), title = "pill")
        Alarms.refresh(context, data, now = at(monday, 0), zone = zone)
        val noAlarms = object : android.content.ContextWrapper(context) {
            override fun getSystemService(name: String): Any? = if (name == ALARM_SERVICE) error("too many alarms") else super.getSystemService(name)
        }

        assertFailsWith<IllegalStateException> { Alarms.refresh(noAlarms, data, now = at(monday, 8, 5), zone = zone) }
        assertEquals(1, Notifier.showing(context).size, "the missed firing did not ring")
        assertNotNull(missedList())
        context.getSystemService(android.app.NotificationManager::class.java).cancelAll()

        Alarms.refresh(context, data, now = at(monday, 8, 6), zone = zone)
        assertEquals(emptyList(), reminderNotifications(), "the missed firing rang a second time, or was listed again")
    }

    /** SPEC:R60: a firing whose notification could not be posted has not rung: the next refresh rings it, as one missed. */
    @Test
    fun aFiringThatCouldNotBePostedRingsAtTheNextRefresh_SPEC_R60() = withData { data ->
        data.bins(recurrence = null)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        val ring = data.firings(LocalDateTime(monday, LocalTime(6, 0))).single()
        val noNotifications = object : android.content.ContextWrapper(context) {
            override fun getSystemService(name: String): Any? = if (name == NOTIFICATION_SERVICE) error("no answer") else super.getSystemService(name)
        }

        assertFailsWith<IllegalStateException> { AlarmReceiver.handle(noNotifications, AlarmReceiver.FIRE, ring, CompletableDeferred(data), now = at(monday, 8), zone = zone) }

        Alarms.refresh(context, data, now = at(monday, 8, 1), zone = zone)
        assertEquals(setOf("Take the bins out"), ringing())
    }

    /**
     * SPEC:R56, R60: a reminder showing goes at the next refresh once its occurrence is done, here or on another device,
     * and stays until then, a refresh for anything else included.
     */
    @Test
    fun aReminderShowingGoesOnceItsOccurrenceIsDone_SPEC_R56() = withData { data ->
        val (item, reminder) = data.bins()
        val (_, other) = data.bins(kind = AlertKind.NOTIFICATION)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        for (ring in data.firings(LocalDateTime(monday, LocalTime(6, 0)))) AlarmReceiver.handle(context, AlarmReceiver.FIRE, ring, CompletableDeferred(data), now = at(monday, 8), zone = zone)
        fun up() = Notifier.showing(context).map { it.reminderId }.toSet()

        Alarms.refresh(context, data, now = at(monday, 8, 1), zone = zone)
        assertEquals(setOf(reminder, other), up(), "a refresh took down a reminder nobody had answered")

        data.tick(TodayRow(item, ItemKind.TASK, "Take the bins out", monday, LocalTime(8, 0), null, null, LocalDateTime(monday, LocalTime(8, 0)), false, 0, null))
        Alarms.refresh(context, data, now = at(monday, 8, 2), zone = zone)
        assertEquals(setOf(other), up(), "the alarm rang on once its occurrence was done")
    }

    /**
     * SPEC:R56: an alarm ringing while a damaged database is set aside (SPEC:R13) rings on: the new database holds nothing of
     * its reminder, which is not a reminder deleted.
     */
    @Test
    fun anAlarmOfAReminderThisDatabaseNeverHeldRingsOn_SPEC_R56() = withData { data ->
        Notifier.post(context, ring("lost", "2030-01-07T08:00", AlertKind.ALARM))
        Alarms.refresh(context, data, now = at(monday, 8, 1), zone = zone)
        assertEquals(listOf("lost"), Notifier.showing(context).map { it.reminderId })
    }

    /** SPEC:R57: an alarm snoozed on another device goes here too, as it rings again when the snooze ends, and that ring stays up. */
    @Test
    fun anAlarmSnoozedOnAnotherDeviceGoesHereAndRingsAgain_SPEC_R57() = withData { data ->
        val (_, reminder) = data.bins(recurrence = null)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        val ring = data.firings(LocalDateTime(monday, LocalTime(6, 0))).single { it.reminderId == reminder }
        AlarmReceiver.handle(context, AlarmReceiver.FIRE, ring, CompletableDeferred(data), now = at(monday, 8), zone = zone)
        assertEquals(1, Notifier.showing(context).size)

        // As the import of the other device's snooze writes it.
        data.snooze(reminder, ring.of, LocalDateTime(monday, LocalTime(8, 10)))
        val again = Alarms.refresh(context, data, now = at(monday, 8, 2), zone = zone).upcoming.single { it.reminderId == reminder }
        assertEquals(emptyList(), Notifier.showing(context), "the alarm rang on here")

        AlarmReceiver.handle(context, AlarmReceiver.FIRE, again, CompletableDeferred(data), now = at(monday, 8, 10), zone = zone)
        Alarms.refresh(context, data, now = at(monday, 8, 11), zone = zone)
        assertEquals(listOf(LocalDateTime(monday, LocalTime(8, 10))), Notifier.showing(context).map { it.at }, "the snooze's end did not stay up")
    }

    /**
     * SPEC:R57: a snooze, or a notice's "Later", that ends in the second pass of the hour a clock turning back repeats is
     * kept until that hour's end. Kept as the local time it is, it would name the first pass, already gone, and the alarm
     * would never ring.
     */
    @Test
    fun aSnoozeIntoTheRepeatedHourStillRings_SPEC_R57() = withData { data ->
        val rome = TimeZone.of("Europe/Rome")
        val night = LocalDate(2030, 10, 27)
        fun local(h: Int, m: Int) = LocalDateTime(night, LocalTime(h, m))
        val firstPass = local(2, 55).toInstant(rome)
        assertEquals(local(2, 55), (firstPass + 1.hours).toLocalDateTime(rome), "the clock does not turn back that night")
        assertEquals(local(2, 30), AlarmReceiver.snoozeUntil(10, local(2, 20).toInstant(rome), rome), "within the first pass")
        assertEquals(local(3, 0), AlarmReceiver.snoozeUntil(10, local(2, 10).toInstant(rome) + 1.hours, rome), "within the second pass")
        assertEquals(local(3, 5), AlarmReceiver.snoozeUntil(10, firstPass + 1.hours, rome), "past both")

        val (_, reminder) = data.bins(start = night, time = LocalTime(2, 55), recurrence = null)
        data.snooze(reminder, local(2, 55), AlarmReceiver.snoozeUntil(10, firstPass, rome))
        assertEquals(local(3, 0), Alarms.refresh(context, data, now = firstPass, zone = rome).upcoming.single { it.reminderId == reminder }.at)

        val (_, other) = data.bins(start = night, time = LocalTime(2, 55), recurrence = null)
        val key = Notices.of(data.firings(local(1, 56)).filter { it.reminderId == other }).single().key
        Alarms.act(context, data, AlarmReceiver.NOTICE_LATER, key, now = local(1, 56).toInstant(rome), zone = rome)
        assertEquals(local(3, 0), next(data, other, local(1, 56)), "Later lost the alarm")
    }

    /** SPEC:R208: one kind of notification turned off by itself, or alarms made silent, is said; all of them off is said once. */
    @Test
    fun aKindOfNotificationTurnedOffIsSaid_SPEC_R208() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        Notifier.createChannels(context)
        // Robolectric's phone starts with every alarm silent, which is said by itself.
        context.getSystemService(android.media.AudioManager::class.java).setStreamVolume(android.media.AudioManager.STREAM_ALARM, 7, 0)
        // As the person sets them in the system's settings: the app itself can only lower one it has made.
        fun said(alarms: Int, reminders: Int): Set<Notice> {
            manager.getNotificationChannel(Notifier.ALARMS).importance = alarms
            manager.getNotificationChannel(Notifier.REMINDERS).importance = reminders
            return Readiness.missing(context, hasReminders = true) - Notice.FULL_SCREEN_OFF
        }
        val high = android.app.NotificationManager.IMPORTANCE_HIGH
        val low = android.app.NotificationManager.IMPORTANCE_LOW
        val none = android.app.NotificationManager.IMPORTANCE_NONE

        assertEquals(emptySet(), said(high, high))
        assertEquals(setOf(Notice.ALARMS_SILENT), said(none, high))
        assertEquals(setOf(Notice.ALARMS_SILENT), said(low, low), "a reminder made silent still shows")
        assertEquals(setOf(Notice.REMINDERS_OFF), said(high, none))
        shadowOf(manager).setNotificationsEnabled(false)
        assertEquals(setOf(Notice.NOTIFICATIONS_OFF), said(none, none))
    }

    /** SPEC:R208: the phone's alarm volume at 0 leaves an alarm without a sound, so it is said; the other volumes do not matter. */
    @Test
    fun anAlarmVolumeOfZeroIsSaid_SPEC_R208() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Notifier.createChannels(context)
        val audio = context.getSystemService(android.media.AudioManager::class.java)
        fun said(hasReminders: Boolean = true) = Readiness.missing(context, hasReminders) - Notice.FULL_SCREEN_OFF

        for (stream in listOf(android.media.AudioManager.STREAM_RING, android.media.AudioManager.STREAM_NOTIFICATION, android.media.AudioManager.STREAM_MUSIC)) audio.setStreamVolume(stream, 0, 0)
        audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM, 1, 0)
        assertEquals(emptySet(), said())
        audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM, 0, 0)
        assertEquals(setOf(Notice.ALARM_VOLUME_ZERO), said())
        assertEquals(emptySet(), said(hasReminders = false))
        shadowOf(context.getSystemService(android.app.NotificationManager::class.java)).setNotificationsEnabled(false)
        assertEquals(setOf(Notice.NOTIFICATIONS_OFF), said(), "with nothing shown at all, the volume is not what to fix")
    }

    /** SPEC:R61: a message about what has passed is closed by the person; one about a setting stands while it is so. */
    @Test
    fun aMessageAboutWhatHasPassedCanBeClosed_SPEC_R61() {
        val closed = mutableListOf<Notice>()
        compose.setContent { MaterialTheme { com.hazia.factotum.ui.AlarmNotices(setOf(Notice.FORCE_STOPPED, Notice.NOTIFICATIONS_OFF), onClose = { closed += it }) } }

        compose.onNodeWithTag("notice-close:NOTIFICATIONS_OFF").assertDoesNotExist()
        compose.onNodeWithTag("notice-close:FORCE_STOPPED").performClick()
        assertEquals(listOf(Notice.FORCE_STOPPED), closed)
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

    // SPEC:R225, the upcoming notification: on a real data layer, at moments in 2030 given to each refresh.

    private val zone = TimeZone.currentSystemDefault()
    private val notifications get() = shadowOf(context.getSystemService(android.app.NotificationManager::class.java))
    private val monday = LocalDate(2030, 1, 7)
    private val daily = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=DAILY")))

    private fun at(day: LocalDate, h: Int, m: Int = 0) = LocalDateTime(day, LocalTime(h, m)).toInstant(zone)

    private fun withData(test: suspend (AndroidDataLayer) -> Unit) = runBlocking {
        Notifier.createChannels(context)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val data = AndroidDataLayer.open(context)
        try {
            test(data)
        } finally {
            data.close()
        }
    }

    /** An item [title] on [start] at [time], repeating when [recurrence] is given, with one reminder of [kind] [offset] minutes from it. */
    private suspend fun AndroidDataLayer.bins(start: LocalDate = monday, time: LocalTime = LocalTime(8, 0), recurrence: Recurrence? = daily, kind: AlertKind = AlertKind.ALARM, offset: Long = 0, title: String = "Take the bins out"): Pair<String, String> {
        val item = (capture(title) as Captured.Made).itemId
        setSchedule(item, Schedule(start, time, recurrence = recurrence))
        return item to remind(item, offset, kind)
    }

    private suspend fun AndroidDataLayer.remind(item: String, offset: Long, kind: AlertKind = AlertKind.ALARM): String =
        addReminder(item, ItemReminder("", offset, null, kind, 10))

    /** The notice alarms set, soonest first: the notice each names, and when it goes off. */
    private fun noticeAlarms(): List<Pair<String, Long>> = shadowOf(manager).scheduledAlarms
        .map { shadowOf(it.operation).savedIntent to it.triggerAtMs }
        .filter { (intent, _) -> intent.action == AlarmReceiver.NOTICE }
        .map { (intent, ms) -> intent.getStringExtra("notice")!! to ms }
        .sortedBy { it.second }

    private fun shownNotices(): List<Notification> = notifications.allNotifications.filter { it.channelId.startsWith("upcoming") }

    private fun actions(n: Notification) = n.actions.map { it.title.toString() }

    /** When a refresh at [now] sets the alarms for notices due at [moments]: the first step toward each. */
    private fun setFor(now: Instant, vararg moments: Instant): List<Long> = moments.map { Steps.wakeAt(it, now).toEpochMilliseconds() }

    /**
     * Posts the notice whose alarm is set first, as its alarm does: each step goes off [late] after it was set
     * (as a phone holding it back would) and sets the next, none posting, until the moment posts it. Returns its key
     * and when it was posted.
     */
    private suspend fun postFirstNoticeAt(data: AndroidDataLayer, from: Instant, late: (Long) -> Long = { 0 }): Pair<String, Instant> {
        val key = noticeAlarms().first().first
        var now = from
        repeat(40) {
            val ms = noticeAlarms().first { it.first == key }.second
            val goes = Instant.fromEpochMilliseconds(ms + late(ms - now.toEpochMilliseconds()))
            AlarmReceiver.handleNotice(context, AlarmReceiver.NOTICE, key, data, goes, zone)
            now = goes
            if (shownNotices().isNotEmpty()) return key to now
        }
        error("the notice was never posted")
    }

    private suspend fun postFirstNotice(data: AndroidDataLayer, from: Instant = at(monday, 6)): String = postFirstNoticeAt(data, from).first

    private suspend fun next(data: AndroidDataLayer, reminder: String, after: LocalDateTime) = data.firings(after).singleOrNull { it.reminderId == reminder }?.at

    /**
     * SPEC:R225: a repeating alarm made with the defaults gets a QUIET notice an hour before it, from its own alarm,
     * with "Skip for today" and "Later"; the skip writes an occurrence skip, so the alarm does not ring today.
     */
    @Test
    fun aQuietNoticeComesAnHourBeforeARepeatingAlarmAndItsSkipKeepsItFromRinging_SPEC_R225() = withData { data ->
        val (item, reminder) = data.bins()
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        assertEquals(setFor(at(monday, 6), at(monday, 7)), noticeAlarms().map { it.second }, "the notice is not set toward an hour before")
        assertEquals(emptyList(), shownNotices(), "a notice was posted before its moment")

        val (key, posted) = postFirstNoticeAt(data, at(monday, 6))
        assertEquals(at(monday, 7), posted, "the notice was not posted at its moment")
        val n = shownNotices().single()
        assertEquals(Notifier.UPCOMING_QUIET, n.channelId)
        assertEquals(android.app.NotificationManager.IMPORTANCE_LOW, context.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel(n.channelId).importance)
        assertEquals("Take the bins out", n.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("08:00", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(listOf("Skip for today", "Later"), actions(n))

        AlarmReceiver.handleNotice(context, AlarmReceiver.NOTICE_SKIP_TODAY, key, data, at(monday, 7, 5), zone)

        assertEquals(emptyList(), shownNotices(), "the skip left the notice up")
        assertEquals(LocalDateTime(monday.plus(1, DateTimeUnit.DAY), LocalTime(8, 0)), next(data, reminder, LocalDateTime(monday, LocalTime(7, 5))), "the skipped alarm still rings today")
        val today = Alarms.refresh(context, data, now = at(monday, 7, 6), zone = zone).upcoming.single { it.reminderId == reminder }
        assertEquals(monday.plus(1, DateTimeUnit.DAY), today.at.date)
        assertEquals(item, today.itemId)
    }

    /**
     * SPEC:R225: a weekly item reminded the day before gets its notice on another day than its own, which the text and the
     * button name: Monday's button would otherwise say it skips Monday. It skips that Tuesday, and only it.
     */
    @Test
    fun aNoticeAboutAnotherDayNamesItInItsTextAndItsButton_SPEC_R225() = withData { data ->
        val tuesday = monday.plus(1, DateTimeUnit.DAY)
        val weekly = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=WEEKLY;BYDAY=TU")))
        val (_, reminder) = data.bins(start = tuesday, time = LocalTime(19, 0), recurrence = weekly, offset = -1440)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)

        val (key, posted) = postFirstNoticeAt(data, at(monday, 6))
        assertEquals(at(monday, 18), posted)
        val n = shownNotices().single()
        assertEquals("19:00, for Tue 8 Jan", text(n))
        assertEquals(listOf("Skip Tue 8 Jan", "Later"), actions(n))

        AlarmReceiver.handleNotice(context, AlarmReceiver.NOTICE_SKIP_TODAY, key, data, at(monday, 18, 5), zone)
        assertEquals(LocalDateTime(LocalDate(2030, 1, 14), LocalTime(19, 0)), next(data, reminder, LocalDateTime(monday, LocalTime(18, 5))))
    }

    /** SPEC:R225, R94: which day is another goes by the personal day: at 01:00, before a day that starts at 04:00, it is still the day before's. */
    @Test
    fun whichDayIsAnotherGoesByThePersonalDay_SPEC_R225() = withData { data ->
        data.set(Settings.DAY_START, LocalTime(4, 0))
        val tuesday = monday.plus(1, DateTimeUnit.DAY)
        data.bins(start = tuesday, time = LocalTime(1, 0))
        Alarms.refresh(context, data, now = at(monday, 22), zone = zone)

        postFirstNoticeAt(data, at(monday, 22))
        assertEquals("01:00", text(shownNotices().single()))
        assertEquals(listOf("Skip for today", "Later"), actions(shownNotices().single()))
    }

    /**
     * SPEC:R225: a daily item's merged reminders, a day before and at the time, have their next firings on two different
     * occurrences: each occurrence's notice still names both its firings.
     */
    @Test
    fun aRepeatingItemsMergedNoticeNamesBothFiringsOfItsOccurrence_SPEC_R225() = withData { data ->
        val tuesday = monday.plus(1, DateTimeUnit.DAY)
        val (item, _) = data.bins(start = tuesday)
        data.remind(item, -1440)
        data.setMerge(item, true)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        postFirstNotice(data)
        assertEquals("08:00, Tue 8 Jan 08:00, for Tue 8 Jan", text(shownNotices().single()))

        Alarms.refresh(context, data, now = at(monday, 8, 1), zone = zone)
        assertEquals(emptyList(), shownNotices())
        assertEquals(at(tuesday, 7), postFirstNoticeAt(data, at(monday, 8, 1)).second)
        assertEquals("08:00, Wed 9 Jan 08:00, for Wed 9 Jan", text(shownNotices().single()))
        assertEquals(listOf("Skip Wed 9 Jan", "Later"), actions(shownNotices().single()))
    }

    /**
     * SPEC:R225: a daily alarm with its notice 24 hours ahead: each notice is due as the alarm before it rings, which is
     * then still the reminder's next firing, and whose refresh takes nothing back.
     */
    @Test
    fun aNoticeADayAheadOfADailyAlarmIsNotMissed_SPEC_R225() = withData { data ->
        val (_, reminder) = data.bins()
        data.setUpcoming(reminder, Upcoming(on = true, leadMin = 1440))
        Alarms.refresh(context, data, now = at(monday, 7, 59), zone = zone)
        assertEquals(listOf(at(monday, 8).toEpochMilliseconds()), noticeAlarms().map { it.second })
        val key = noticeAlarms().single().first

        ringNext(data, reminder, at(monday, 7, 59))
        assertTrue(noticeAlarms().any { it.first == key }, "the alarm that rang took the notice's back")
        AlarmReceiver.handleNotice(context, AlarmReceiver.NOTICE, key, data, at(monday, 8) + 40.seconds, zone)
        assertEquals(listOf("08:00, for Tue 8 Jan"), shownNotices().map(::text))
    }

    /** SPEC:R225: a one-off's notice offers "Open", which opens the app, and "Later". */
    @Test
    fun aOneOffsNoticeOffersOpen_SPEC_R225() = withData { data ->
        data.bins(recurrence = null)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        postFirstNotice(data)

        val n = shownNotices().single()
        assertEquals(listOf("Open", "Later"), actions(n))
        assertNotNull(n.contentIntent)
    }

    /**
     * SPEC:R225: on a phone that holds each exact alarm back by three quarters of the time it was set ahead (OxygenOS,
     * found on a OnePlus 9 Pro, 2026-12-14), a notice set a day ahead still comes at most 90 seconds after its moment,
     * never before it, and no step on the way posts it.
     */
    @Test
    fun aNoticeHeldBackByThePhoneStillComesNearItsMoment_SPEC_R225() = withData { data ->
        data.bins(start = monday.plus(1, DateTimeUnit.DAY), recurrence = null)
        Alarms.refresh(context, data, now = at(monday, 7), zone = zone)
        val moment = at(monday.plus(1, DateTimeUnit.DAY), 7)

        val (_, posted) = postFirstNoticeAt(data, at(monday, 7)) { ahead -> ahead * 3 / 4 }

        assertTrue(posted >= moment, "posted at $posted, before its moment $moment")
        assertTrue(posted - moment <= 90.seconds, "posted ${posted - moment} after its moment")
        assertEquals(moment, Steps.wakeAt(moment, moment - Steps.CLOSE), "the last step is not set for the moment itself")
    }

    /**
     * SPEC:R225: before Android 12, which spaces an app's alarms that go off while idle (12 minutes on a OnePlus 6T
     * in deep Doze), a notice's alarm is set for its moment at once, with no steps to be held back by that spacing.
     */
    @Test
    @Config(sdk = [30], application = Application::class)
    fun beforeAndroid12ANoticeIsSetForItsMomentWithoutSteps_SPEC_R225() = withData { data ->
        data.bins(start = monday.plus(1, DateTimeUnit.DAY), recurrence = null)
        Alarms.refresh(context, data, now = at(monday, 7), zone = zone)
        val moment = at(monday.plus(1, DateTimeUnit.DAY), 7)
        assertEquals(listOf(moment.toEpochMilliseconds()), noticeAlarms().map { it.second }, "a step was set where alarms while idle are spaced")
        assertEquals(moment, postFirstNoticeAt(data, at(monday, 7)).second)
    }

    /** The firing alarm set for [reminder]: when it goes off, and the firing it carries. */
    private fun fireAlarm(reminder: String): Pair<Long, android.content.Intent> = shadowOf(manager).scheduledAlarms
        .map { it.triggerAtMs to shadowOf(it.operation).savedIntent }
        .single { (_, intent) -> intent.action == AlarmReceiver.FIRE && intent.getStringExtra("reminder") == reminder }

    private fun reminderNotifications(): List<Notification> = notifications.allNotifications.filterNot { it.channelId.startsWith("upcoming") }

    /**
     * SPEC:R60: on a phone that holds each exact alarm back by three quarters of the time it was set ahead (OxygenOS,
     * found on a OnePlus 9 Pro, 2026-12-14), a NOTIFICATION set a day ahead still rings at most 90 seconds after its
     * time, never before it, and no step on the way posts it.
     */
    @Test
    fun aNotificationHeldBackByThePhoneStillRingsNearItsTime_SPEC_R60() = withData { data ->
        val (_, reminder) = data.bins(start = monday.plus(1, DateTimeUnit.DAY), recurrence = null, kind = AlertKind.NOTIFICATION)
        var now = at(monday, 8)
        Alarms.refresh(context, data, now = now, zone = zone)
        val time = at(monday.plus(1, DateTimeUnit.DAY), 8)
        assertEquals(Steps.wakeAt(time, now).toEpochMilliseconds(), fireAlarm(reminder).first, "the firing is not set toward its time")

        var steps = 0
        while (reminderNotifications().isEmpty() && steps < 40) {
            val (ms, intent) = fireAlarm(reminder)
            now = Instant.fromEpochMilliseconds(ms + (ms - now.toEpochMilliseconds()) * 3 / 4)
            AlarmReceiver.handle(context, intent.action, AlarmReceiver.ringOf(intent)!!, CompletableDeferred(data), now = now, zone = zone)
            steps++
        }

        assertTrue(steps > 1, "no step was set on the way")
        assertTrue(now >= time, "rang at $now, before its time $time")
        assertTrue(now - time <= 90.seconds, "rang ${now - time} after its time")
    }

    /**
     * SPEC:R60: a refresh between a firing's time and its alarm held back by the phone rings it late; the alarm
     * arriving after posts nothing, so it does not sound twice. The next day's firing still posts anew.
     */
    @Test
    fun aFiringRungLateIsNotPostedAgainByItsOwnAlarmArrivingAfter_SPEC_R60() = withData { data ->
        val (_, reminder) = data.bins(kind = AlertKind.NOTIFICATION)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        val today = data.firings(LocalDateTime(monday, LocalTime(6, 0))).single { it.reminderId == reminder }

        Alarms.refresh(context, data, now = at(monday, 8) + 10.seconds, zone = zone)
        val rungLate = reminderNotifications().single()
        AlarmReceiver.handle(context, AlarmReceiver.FIRE, today, CompletableDeferred(data), now = at(monday, 8) + 40.seconds, zone = zone)
        assertSame(rungLate, reminderNotifications().single(), "the firing rung late was posted again by its own alarm")

        val tomorrow = data.firings(LocalDateTime(monday, LocalTime(9, 0))).single { it.reminderId == reminder }
        AlarmReceiver.handle(context, AlarmReceiver.FIRE, tomorrow, CompletableDeferred(data), now = tomorrow.at.toInstant(zone), zone = zone)
        assertNotSame(rungLate, reminderNotifications().single(), "the next day's firing was not posted while the last one showed")
    }

    /** SPEC:R60: before Android 12, where alarms that go off while idle are spaced, a NOTIFICATION is set for its time, with no steps. */
    @Test
    @Config(sdk = [30], application = Application::class)
    fun beforeAndroid12ANotificationIsSetForItsTimeWithoutSteps_SPEC_R60() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Alarms.apply(context, listOf(ring("note", "2030-01-01T08:00")), now = LocalDateTime.parse("2029-12-31T08:00").toInstant(zone))
        assertEquals(LocalDateTime.parse("2030-01-01T08:00").toInstant(zone).toEpochMilliseconds(), fireAlarm("note").first)
    }

    /** SPEC:R225: a NOTIFICATION reminder gets no notice until its notice is turned on; then one at its own lead and loudness. */
    @Test
    fun aNotificationGetsANoticeOnlyOnceTurnedOnAtItsOwnLeadAndLoudness_SPEC_R225() = withData { data ->
        val (_, reminder) = data.bins(kind = AlertKind.NOTIFICATION)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        assertEquals(emptyList(), noticeAlarms(), "a NOTIFICATION's notice is off when made")

        data.setUpcoming(reminder, Upcoming(on = true, leadMin = 15, loudness = Loudness.SOUND))
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        assertEquals(setFor(at(monday, 6), at(monday, 7, 45)), noticeAlarms().map { it.second })
        postFirstNotice(data)
        assertEquals(Notifier.UPCOMING_SOUND, shownNotices().single().channelId)
        assertEquals(android.app.NotificationManager.IMPORTANCE_DEFAULT, context.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel(Notifier.UPCOMING_SOUND).importance)
        assertEquals(android.app.NotificationManager.IMPORTANCE_HIGH, context.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel(Notifier.UPCOMING_POP_UP).importance)
    }

    /**
     * SPEC:R225: two merged alarms on one occurrence, a day before and at the time, share one notice, the earlier
     * one's lead before it, naming each time. "Later" takes it away and snoozes only the first, from its own time by
     * its snooze length; the alarm at the time the next day keeps its time, and the occurrence never moves.
     */
    @Test
    fun mergedAlarmsShareOneNoticeAndLaterSnoozesOnlyTheFirst_SPEC_R225() = withData { data ->
        val tuesday = monday.plus(1, DateTimeUnit.DAY)
        val (item, atTheTime) = data.bins(start = tuesday, recurrence = null)
        val dayBefore = data.remind(item, -1440)
        assertTrue(data.asksMerge(item))
        data.setMerge(item, true)

        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        assertEquals(setFor(at(monday, 6), at(monday, 7)), noticeAlarms().map { it.second }, "not one notice, an hour before the first")
        val key = postFirstNotice(data)
        assertEquals("08:00, Tue 8 Jan 08:00, for Tue 8 Jan", shownNotices().single().extras.getCharSequence(Notification.EXTRA_TEXT).toString())

        AlarmReceiver.handleNotice(context, AlarmReceiver.NOTICE_LATER, key, data, at(monday, 7, 2), zone)

        assertEquals(emptyList(), shownNotices(), "Later left the notice up")
        val after = LocalDateTime(monday, LocalTime(7, 2))
        assertEquals(LocalDateTime(monday, LocalTime(8, 10)), next(data, dayBefore, after), "the first alarm was not snoozed from its own time by its length")
        assertEquals(LocalDateTime(tuesday, LocalTime(8, 0)), next(data, atTheTime, after), "the alarm at the time moved")
        assertEquals(tuesday, data.item(item)?.start, "the occurrence moved")
        assertEquals(emptyList(), noticeAlarms(), "a notice was set again for a firing its notice named")
    }

    /** SPEC:R225: alarms kept apart get a notice each; "Skip this alarm" on the first silences it, and the other rings. */
    @Test
    fun alarmsKeptApartGetANoticeEachAndSkipThisAlarmSilencesOne_SPEC_R225() = withData { data ->
        val tuesday = monday.plus(1, DateTimeUnit.DAY)
        val (item, atTheTime) = data.bins(start = tuesday, recurrence = null)
        val dayBefore = data.remind(item, -1440)

        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        assertEquals(setFor(at(monday, 6), at(monday, 7), at(tuesday, 7)), noticeAlarms().map { it.second })
        val key = postFirstNotice(data)
        assertEquals(listOf("Skip this alarm", "Later"), actions(shownNotices().single()))

        AlarmReceiver.handleNotice(context, AlarmReceiver.NOTICE_SKIP_THIS, key, data, at(monday, 7, 5), zone)

        val after = LocalDateTime(monday, LocalTime(7, 5))
        assertNull(next(data, dayBefore, after), "the silenced alarm still rings")
        assertEquals(LocalDateTime(tuesday, LocalTime(8, 0)), next(data, atTheTime, after), "the other alarm was silenced too")
        assertEquals(setFor(at(monday, 7, 5), at(tuesday, 7)), noticeAlarms().map { it.second }, "the other alarm's notice went")
        assertEquals(emptyList(), shownNotices())

        // Its firing now the item's only one to come, the other is still kept apart: it skips only itself.
        postFirstNotice(data)
        assertEquals(listOf("Skip this alarm", "Later"), actions(shownNotices().single()))
    }

    /** SPEC:R225, as R57: a notice whose action cannot be written is put back up, not left silently gone. */
    @Test
    fun aNoticeWhoseActionFailsIsPutBackUp_SPEC_R225() = runBlocking {
        Notifier.createChannels(context)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val data = AndroidDataLayer.open(context)
        data.bins()
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        val key = postFirstNotice(data)
        val active = context.getSystemService(android.app.NotificationManager::class.java).activeNotifications
        assertEquals(listOf(Notifier.noticeId(key)), active.map { it.id }.filter { it == Notifier.noticeId(key) }, "the notice is not among the active ones: ${active.map { it.id }}")
        data.close()

        val failed = assertFails { AlarmReceiver.handleNotice(context, AlarmReceiver.NOTICE_LATER, key, data, at(monday, 7, 2), zone) }

        assertEquals(listOf(listOf("Skip for today", "Later")), shownNotices().map(::actions), "a failed Later (${failed::class.simpleName}) left the notice silently gone")
    }

    /** SPEC:R225: a firing set inside its lead gets no notice, nor one whose moment passed with the phone off; the firing still rings. */
    @Test
    fun noNoticeForAFiringSetInsideItsLeadOrMissedAcrossAReboot_SPEC_R225() = withData { data ->
        val (_, reminder) = data.bins()
        Alarms.refresh(context, data, now = at(monday, 7, 30), zone = zone)
        val tuesday = monday.plus(1, DateTimeUnit.DAY)
        assertEquals(setFor(at(monday, 7, 30), at(tuesday, 7)), noticeAlarms().map { it.second }, "today's firing, set inside its lead, got a notice, or tomorrow's did not")
        assertNotNull(shadowOf(manager).scheduledAlarms.singleOrNull { it.alarmClockInfo != null }, "the firing itself was not set")

        val (_, other) = data.bins(start = monday.plus(2, DateTimeUnit.DAY))
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        // The phone off from 06:30 to 07:20: the boot's refresh posts nothing late.
        Alarms.refresh(context, data, now = at(monday, 7, 20), zone = zone)
        assertEquals(emptyList(), shownNotices(), "a notice was posted late")
        assertTrue(noticeAlarms().none { it.second <= at(monday, 7, 20).toEpochMilliseconds() }, "a notice was set for a moment gone")
        assertEquals(LocalDateTime(monday, LocalTime(8, 0)), next(data, reminder, LocalDateTime(monday, LocalTime(7, 20))), "the firing no longer rings")
        assertNotNull(next(data, other, LocalDateTime(monday, LocalTime(7, 20))))
    }

    /** SPEC:R225: a notice goes when its firing rings, and at the next refresh once its occurrence is done elsewhere. */
    @Test
    fun aNoticeGoesWhenItsFiringRingsAndWhenItsOccurrenceIsDoneElsewhere_SPEC_R225() = withData { data ->
        val (item, reminder) = data.bins()
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        postFirstNotice(data)
        assertEquals(1, shownNotices().size)
        val ring = data.firings(LocalDateTime(monday, LocalTime(6, 0))).single { it.reminderId == reminder }
        Alarms.refresh(context, data, handled = ring, now = at(monday, 8, 0) + 1.seconds, zone = zone)
        assertEquals(emptyList(), shownNotices(), "the notice stayed once its firing rang")

        // Tomorrow's notice, then that occurrence done on another device, as the import writes it.
        Alarms.refresh(context, data, now = at(monday, 22), zone = zone)
        postFirstNotice(data)
        assertEquals(1, shownNotices().size)
        val tuesday = monday.plus(1, DateTimeUnit.DAY)
        data.tick(TodayRow(item, ItemKind.TASK, "Take the bins out", tuesday, LocalTime(8, 0), null, null, LocalDateTime(tuesday, LocalTime(8, 0)), false, 0, null))
        Alarms.refresh(context, data, now = at(tuesday, 7, 10), zone = zone)
        assertEquals(emptyList(), shownNotices(), "the notice stayed once its occurrence was done")
    }

    // SPEC:R60, the ALARMs missed: at most 6 hours late they ring, each reminder's latest alone.

    /** The list of the ALARMs missed too long ago to ring, when it is up. */
    private fun missedList(): Notification? =
        notifications.allNotifications.filter { it.channelId == Notifier.MISSED && text(it).startsWith("Missed: ") }.let { assertTrue(it.size <= 1, "more than one list"); it.singleOrNull() }

    private fun text(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun ringing() = Notifier.ringing(context).map { it.title }.toSet()

    private fun clearNotifications() = context.getSystemService(android.app.NotificationManager::class.java).cancelAll()

    /**
     * SPEC:R60: with the phone off, an ALARM missed by 5 hours rings, and one by exactly 6; those missed by more are
     * silent and share one quiet notification that says when each was due, and that a later one is added to. A
     * NOTIFICATION comes however late. None comes twice.
     */
    @Test
    fun aMissedAlarmRingsUpToSixHoursLateAndIsListedAfter_SPEC_R60() = withData { data ->
        for ((title, time) in listOf("call" to LocalTime(9, 0), "door" to LocalTime(9, 59), "plants" to LocalTime(10, 0), "post" to LocalTime(11, 0))) data.bins(time = time, recurrence = null, title = title)
        data.bins(time = LocalTime(9, 0), recurrence = null, kind = AlertKind.NOTIFICATION, title = "water")
        val wednesday = monday.plus(2, DateTimeUnit.DAY)
        data.bins(start = wednesday, time = LocalTime(7, 0), recurrence = null, title = "bins")
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)

        Alarms.refresh(context, data, now = at(monday, 16), zone = zone)

        assertEquals(setOf("plants", "post"), ringing())
        assertTrue(Notifier.showing(context).any { it.title == "water" }, "a NOTIFICATION missed did not come")
        val list = assertNotNull(missedList(), "nothing says which alarms did not ring")
        assertEquals("Missed: call, Mon 09:00; door, Mon 09:59", text(list))
        assertEquals(0, list.flags and Notification.FLAG_INSISTENT)
        val channel = context.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel(list.channelId)
        assertEquals(android.app.NotificationManager.IMPORTANCE_LOW, channel.importance)

        Alarms.refresh(context, data, now = at(wednesday, 15), zone = zone)
        assertEquals("Missed: call, Mon 09:00; door, Mon 09:59; bins, Wed 07:00", text(assertNotNull(missedList())), "the list still up lost what it named")

        clearNotifications()
        Alarms.refresh(context, data, now = at(wednesday, 15, 1), zone = zone)
        assertEquals(emptyList(), notifications.allNotifications, "it came twice")
    }

    /** SPEC:R60: of a daily ALARM missed for four days the latest counts: it rings once when that was 5 hours ago, and is listed once when it was 7. */
    @Test
    fun aDailyAlarmMissedForDaysCountsByItsLatest_SPEC_R60() = withData { data ->
        data.bins(time = LocalTime(11, 0), title = "pill")
        data.bins(time = LocalTime(9, 0), title = "plants")
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        val thursday = monday.plus(3, DateTimeUnit.DAY)

        Alarms.refresh(context, data, now = at(thursday, 16), zone = zone)

        assertEquals(listOf(LocalDateTime(thursday, LocalTime(11, 0))), Notifier.ringing(context).map { it.at })
        assertEquals("Missed: plants, Thu 09:00", text(assertNotNull(missedList())))
        // As it does for its own alarm, arriving this late: Android keeps one it could not deliver.
        clearNotifications()
        val old = Ring("late", "item-late", LocalDateTime(thursday, LocalTime(9, 0)), "late", AlertKind.ALARM)
        AlarmReceiver.handle(context, AlarmReceiver.FIRE, old, CompletableDeferred(data), now = at(thursday, 16, 1), zone = zone)
        assertEquals(emptySet(), ringing(), "an alarm 7 hours late rang")
    }

    /** SPEC:R60, R56: a firing in the hour a clock skips forward rings that much later, a refresh between or not, and once. */
    @Test
    fun aFiringInTheHourAClockSkipsRingsOnceAfterIt_SPEC_R56() = withData { data ->
        val rome = TimeZone.of("Europe/Rome")
        val night = LocalDate(2030, 3, 31)
        val rings = LocalDateTime(night, LocalTime(3, 30)).toInstant(rome)
        assertEquals(rings, LocalDateTime(night, LocalTime(2, 30)).toInstant(rome), "the clock does not go forward that night")
        val (_, reminder) = data.bins(start = night, time = LocalTime(2, 30), recurrence = null)

        for (now in listOf(rings - 2.hours, rings - 20.minutes)) {
            val plan = Alarms.refresh(context, data, now = now, zone = rome)
            assertEquals(listOf(reminder), plan.upcoming.map { it.reminderId }, "the alarm is no longer set at $now")
            assertEquals(emptyList(), plan.late)
        }
        Alarms.refresh(context, data, now = rings + 1.minutes, zone = rome)
        assertEquals(listOf(reminder), Notifier.ringing(context).map { it.reminderId })
        clearNotifications()
        Alarms.refresh(context, data, now = rings + 2.minutes, zone = rome)
        assertEquals(emptySet(), ringing(), "it rang twice")
    }

    // SPEC:R262, how long an alarm sounds.

    /** The alarm that ends [reminder]'s sound: when it goes off, and what it carries; null when none is set. */
    private fun stopAlarm(reminder: String): Pair<Long, android.content.Intent>? = shadowOf(manager).scheduledAlarms
        .map { it.triggerAtMs to shadowOf(it.operation).savedIntent }
        .singleOrNull { (_, intent) -> intent.action == AlarmReceiver.STOP && intent.getStringExtra("reminder") == reminder }

    /** Rings [reminder]'s next firing after [from], as its alarm does, and returns when. */
    private suspend fun ringNext(data: AndroidDataLayer, reminder: String, from: Instant): Instant {
        val ring = data.firings(from.toLocalDateTime(zone)).single { it.reminderId == reminder }
        val now = ring.at.toInstant(zone)
        AlarmReceiver.handle(context, AlarmReceiver.FIRE, ring, CompletableDeferred(data), now = now, zone = zone)
        return now
    }

    /** Lets each alarm toward the end of [reminder]'s sound go off until it no longer sounds, and returns when that was. */
    private suspend fun soundsUntil(data: AndroidDataLayer, reminder: String): Instant {
        repeat(20) {
            val (ms, intent) = assertNotNull(stopAlarm(reminder), "nothing ends the sound")
            val now = Instant.fromEpochMilliseconds(ms)
            AlarmReceiver.handle(context, intent.action, assertNotNull(AlarmReceiver.ringOf(intent)), CompletableDeferred(data), now = now, zone = zone)
            if (Notifier.ringing(context).none { it.reminderId == reminder }) return now
        }
        error("the alarm never stopped")
    }

    /** What a restart leaves: no notification, no alarm set, and the phone locked until it is unlocked. */
    private fun restart(locked: Boolean = false) {
        clearNotifications()
        shadowOf(manager).scheduledAlarms.toList().forEach { manager.cancel(checkNotNull(it.operation)) }
        shadowOf(context.getSystemService(android.os.UserManager::class.java)).setUserUnlocked(!locked)
    }

    private suspend fun booted(data: AndroidDataLayer, now: Instant) =
        RescheduleReceiver.handle(context, android.content.Intent.ACTION_BOOT_COMPLETED, CompletableDeferred(data), now, zone)

    /** SPEC:R262: with the setting as it comes, an alarm sounds until it is answered: nothing is set to end it. */
    @Test
    fun anAlarmSoundsUntilAnsweredWithTheSettingAsItComes_SPEC_R262() = withData { data ->
        val (_, reminder) = data.bins(recurrence = null)
        ringNext(data, reminder, at(monday, 6))
        assertNull(stopAlarm(reminder))
        Alarms.refresh(context, data, now = at(monday, 20), zone = zone)

        val n = reminderNotifications().single()
        assertEquals(Notifier.ALARMS, n.channelId)
        assertTrue(n.flags and Notification.FLAG_INSISTENT != 0, "it stopped sounding")
    }

    /**
     * SPEC:R262: with the setting at 5 minutes, an alarm nobody answers stops after 5: its item stays open, and one silent
     * notification says what rang and when. It counts as rung, so no refresh rings it again, and its Snooze rings it for
     * the whole length once more. The setting changed while it sounds is for the next.
     */
    @Test
    fun anAlarmNobodyAnswersStopsAfterItsLength_SPEC_R262() = withData { data ->
        data.set(Settings.ALARM_LENGTH, 5)
        val (item, reminder) = data.bins(recurrence = null)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        ringNext(data, reminder, at(monday, 6))
        data.set(Settings.ALARM_LENGTH, 30)
        Alarms.refresh(context, data, now = at(monday, 8, 1), zone = zone)

        assertEquals(at(monday, 8, 5), soundsUntil(data, reminder))

        fun stays(): Notification = reminderNotifications().single().also { n ->
            assertEquals(Notifier.MISSED, n.channelId)
            assertEquals("Take the bins out", n.extras.getString(Notification.EXTRA_TITLE))
            assertEquals("Rang at 08:00, Mon 7 Jan", text(n))
            assertEquals(0, n.flags and Notification.FLAG_INSISTENT)
            assertNull(n.fullScreenIntent)
            assertEquals(listOf("Snooze 10 min"), actions(n))
        }
        stays()
        assertEquals(com.hazia.factotum.data.item.TaskStatus.PENDING, data.item(item)?.status, "its item did not stay open")
        assertNull(stopAlarm(reminder))
        Alarms.refresh(context, data, now = at(monday, 9), zone = zone)
        val snooze = shadowOf(stays().actions.single().actionIntent).savedIntent

        AlarmReceiver.handle(context, snooze.action, assertNotNull(AlarmReceiver.ringOf(snooze)), CompletableDeferred(data), now = at(monday, 9), zone = zone)
        assertEquals(emptyList(), reminderNotifications())
        assertEquals(at(monday, 9, 10), ringNext(data, reminder, at(monday, 9, 1)))
        assertEquals(setOf("Take the bins out"), ringing())
        assertEquals(at(monday, 9, 40), soundsUntil(data, reminder), "not the whole length once more")
    }

    /** SPEC:R262: each alarm has its own length, from its own start; one answered has nothing left to end. */
    @Test
    fun twoAlarmsEachSoundForTheirOwnLength_SPEC_R262() = withData { data ->
        data.set(Settings.ALARM_LENGTH, 10)
        val (_, first) = data.bins(recurrence = null, title = "pill")
        val (_, second) = data.bins(time = LocalTime(8, 4), recurrence = null, title = "call")
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        ringNext(data, first, at(monday, 6))
        ringNext(data, second, at(monday, 8, 1))

        assertEquals(at(monday, 8, 10), soundsUntil(data, first))
        assertEquals(setOf("call"), ringing())
        Notifier.cancel(context, second)
        assertNull(stopAlarm(second), "an alarm answered is still to be stopped")
    }

    /**
     * SPEC:R262, R60: Android takes notifications and alarms down at a restart. An alarm nobody had answered sounds again
     * for what was left of its time; one whose time was up meanwhile, or that had stopped, stays named. One that sounds
     * until answered comes back up to 6 hours after its time, and one swiped away comes back as silent as it was.
     */
    @Test
    fun anAlarmNobodyAnsweredComesBackAfterARestart_SPEC_R262() = withData { data ->
        data.set(Settings.ALARM_LENGTH, 15)
        val (_, reminder) = data.bins(recurrence = null)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        ringNext(data, reminder, at(monday, 6))

        restart()
        booted(data, at(monday, 8, 5))
        assertEquals(setOf("Take the bins out"), ringing())
        assertEquals(Steps.wakeAt(at(monday, 8, 15), at(monday, 8, 5)).toEpochMilliseconds(), stopAlarm(reminder)?.first, "it does not stop when its time is up")

        restart()
        booted(data, at(monday, 8, 20))
        assertEquals(listOf("Rang at 08:00, Mon 7 Jan"), reminderNotifications().map(::text))
        restart()
        booted(data, at(monday, 8, 30))
        assertEquals(listOf("Rang at 08:00, Mon 7 Jan"), reminderNotifications().map(::text), "the one that had stopped is gone")
        // Swiped away, it is gone for good.
        val cleared = shadowOf(reminderNotifications().single().deleteIntent).savedIntent
        clearNotifications()
        AlarmReceiver.handle(context, cleared.action, assertNotNull(AlarmReceiver.ringOf(cleared)), CompletableDeferred(data), now = at(monday, 8, 31), zone = zone)
        restart()
        booted(data, at(monday, 8, 40))
        assertEquals(emptyList(), reminderNotifications())

        data.set(Settings.ALARM_LENGTH, 0)
        val (_, noon) = data.bins(time = LocalTime(12, 0), recurrence = null, title = "call")
        Alarms.refresh(context, data, now = at(monday, 9), zone = zone)
        val ring = data.firings(LocalDateTime(monday, LocalTime(9, 0))).single { it.reminderId == noon }
        ringNext(data, noon, at(monday, 9))
        AlarmReceiver.handle(context, AlarmReceiver.SWIPED, ring, CompletableDeferred(data), now = at(monday, 12, 1), zone = zone)
        restart()
        booted(data, at(monday, 13))
        assertEquals(0, reminderNotifications().single().flags and Notification.FLAG_INSISTENT, "one swiped away sounds again")
        Notifier.cancel(context, noon)

        Notifier.post(context, ring, now = at(monday, 12))
        restart()
        booted(data, at(monday, 18))
        assertEquals(setOf("call"), ringing())
        restart()
        booted(data, at(monday, 18, 1))
        assertEquals(emptySet(), ringing(), "it rang more than 6 hours after its time")
        assertEquals(listOf("Rang at 12:00, Mon 7 Jan"), reminderNotifications().map(::text))
    }

    // SPEC:R60, after a restart and before the phone's first unlock: the data layer cannot be opened, as [sealed] never is.

    private val sealed = CompletableDeferred<AndroidDataLayer>()

    /** [work] with the phone locked: work that waited for [sealed] would never end, so it fails here instead. */
    private suspend fun whileLocked(work: suspend () -> Unit) = kotlinx.coroutines.withTimeout(10_000) { work() }

    private suspend fun bootedLocked(now: Instant) {
        restart(locked = true)
        whileLocked { RescheduleReceiver.handle(context, android.content.Intent.ACTION_LOCKED_BOOT_COMPLETED, sealed, now, zone) }
    }

    /** The firing alarm set for [reminder] goes off with the phone locked. */
    private suspend fun ringLocked(reminder: String): Instant {
        val (ms, intent) = fireAlarm(reminder)
        val now = Instant.fromEpochMilliseconds(ms)
        whileLocked { AlarmReceiver.handle(context, intent.action, assertNotNull(AlarmReceiver.ringOf(intent)), sealed, now = now, zone = zone) }
        return now
    }

    private suspend fun unlock(data: AndroidDataLayer, now: Instant) {
        shadowOf(context.getSystemService(android.os.UserManager::class.java)).setUserUnlocked(true)
        booted(data, now)
    }

    /**
     * SPEC:R60, R262: after a restart an alarm rings before the phone is unlocked, with its name and for its length, and the
     * day after too. Once unlocked the refresh sets the next, and rings nothing again.
     */
    @Test
    fun anAlarmRingsWithItsNameBeforeTheFirstUnlock_SPEC_R60() = withData { data ->
        data.set(Settings.ALARM_LENGTH, 5)
        val (_, reminder) = data.bins()
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        val tuesday = monday.plus(1, DateTimeUnit.DAY)

        bootedLocked(at(monday, 7))
        assertEquals(emptyList(), notifications.allNotifications)
        assertEquals(at(monday, 8), ringLocked(reminder))
        val n = reminderNotifications().single()
        assertEquals("Take the bins out", n.extras.getString(Notification.EXTRA_TITLE))
        assertTrue(n.flags and Notification.FLAG_INSISTENT != 0)
        assertEquals(at(monday, 8, 5), soundsUntil(data, reminder))
        assertEquals(at(tuesday, 8).toEpochMilliseconds(), fireAlarm(reminder).first, "tomorrow's is not set")
        assertEquals(at(tuesday, 8), ringLocked(reminder))
        Notifier.cancel(context, reminder)

        unlock(data, at(tuesday, 8, 1))
        assertEquals(emptyList(), reminderNotifications(), "an alarm dismissed before the unlock rang again after it")
        assertEquals(at(tuesday.plus(1, DateTimeUnit.DAY), 8).toEpochMilliseconds(), fireAlarm(reminder).first)
    }

    /**
     * SPEC:R60, R57: a snooze chosen before the unlock holds at once, a restart later too, and is written after it, once: a
     * later one, from another device, is not written over by it.
     */
    @Test
    fun aSnoozeBeforeTheUnlockHoldsAndIsWrittenOnceAfterIt_SPEC_R60() = withData { data ->
        val (_, reminder) = data.bins(recurrence = null)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        bootedLocked(at(monday, 7))
        ringLocked(reminder)
        val snooze = shadowOf(reminderNotifications().single().actions.first().actionIntent).savedIntent

        whileLocked { AlarmReceiver.handle(context, snooze.action, assertNotNull(AlarmReceiver.ringOf(snooze)), sealed, now = at(monday, 8, 1), zone = zone) }
        assertEquals(emptyList(), reminderNotifications(), "the alarm rang on")
        bootedLocked(at(monday, 8, 2))
        assertEquals(at(monday, 8, 11).toEpochMilliseconds(), fireAlarm(reminder).first, "the snooze was lost")

        unlock(data, at(monday, 8, 3))
        val until = LocalDateTime(monday, LocalTime(8, 11))
        assertEquals(until, next(data, reminder, LocalDateTime(monday, LocalTime(8, 3))), "the snooze was not written")
        assertEquals(emptyList(), reminderNotifications())
        assertEquals(emptyList(), BeforeUnlock.snoozed(context), "it is still to be written")
        data.snooze(reminder, LocalDateTime(monday, LocalTime(8, 0)), LocalDateTime(monday, LocalTime(9, 0)))
        Alarms.refresh(context, data, now = at(monday, 8, 4), zone = zone)
        assertEquals(LocalDateTime(monday, LocalTime(9, 0)), next(data, reminder, LocalDateTime(monday, LocalTime(8, 4))), "it was written twice")
    }

    /** SPEC:R60: a snooze that ended before the unlock rings then, and not again once it is written. */
    @Test
    fun aSnoozeThatEndsBeforeTheUnlockRingsOnce_SPEC_R60() = withData { data ->
        val (_, reminder) = data.bins(recurrence = null)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        bootedLocked(at(monday, 7))
        ringLocked(reminder)
        val up = Notifier.showing(context).single()
        whileLocked { AlarmReceiver.handle(context, AlarmReceiver.SNOOZE, up, sealed, now = at(monday, 8, 1), zone = zone) }

        assertEquals(at(monday, 8, 11), ringLocked(reminder))
        assertEquals(listOf("08:11"), reminderNotifications().map(::text))
        Notifier.cancel(context, reminder)
        unlock(data, at(monday, 8, 12))
        assertEquals(emptyList(), reminderNotifications(), "it rang again after the unlock")
    }

    /**
     * SPEC:R60, R57: a snooze from before the unlock that never rang, the phone off over its end, and the next day's alarm
     * snoozed after the unlock before anything wrote the first: the alarm keeps the second.
     */
    @Test
    fun aSnoozeAfterTheUnlockIsNotUndoneByOneBeforeIt_SPEC_R60() = withData { data ->
        val (_, reminder) = data.bins()
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        bootedLocked(at(monday, 7))
        ringLocked(reminder)
        whileLocked { AlarmReceiver.handle(context, AlarmReceiver.SNOOZE, Notifier.showing(context).single(), sealed, now = at(monday, 8, 1), zone = zone) }

        restart()
        val tuesday = monday.plus(1, DateTimeUnit.DAY)
        val ring = data.firings(LocalDateTime(tuesday, LocalTime(7, 0))).single { it.reminderId == reminder }
        BeforeUnlock.ring(context, ring) { Notifier.post(context, ring, now = at(tuesday, 8)) }
        AlarmReceiver.handle(context, AlarmReceiver.SNOOZE, ring, CompletableDeferred(data), now = at(tuesday, 8, 1), zone = zone)

        assertEquals(LocalDateTime(tuesday, LocalTime(8, 11)), next(data, reminder, LocalDateTime(tuesday, LocalTime(8, 1))))
        assertEquals(emptyList(), reminderNotifications())
    }

    /**
     * SPEC:R60, R57: a snooze that ended and rang before the unlock is not written after it: it would be the latest word on
     * the alarm, and undo the snooze chosen on another device since, whose alarm would never ring.
     */
    @Test
    fun aSnoozeOverBeforeTheUnlockDoesNotUndoALaterOne_SPEC_R60() = withData { data ->
        val (_, reminder) = data.bins(recurrence = null)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        bootedLocked(at(monday, 7))
        ringLocked(reminder)
        whileLocked { AlarmReceiver.handle(context, AlarmReceiver.SNOOZE, Notifier.showing(context).single(), sealed, now = at(monday, 8, 1), zone = zone) }
        assertEquals(at(monday, 8, 11), ringLocked(reminder))
        Notifier.cancel(context, reminder)
        // As the import of the other device's snooze writes it.
        data.snooze(reminder, LocalDateTime(monday, LocalTime(8, 0)), LocalDateTime(monday, LocalTime(9, 0)))

        unlock(data, at(monday, 8, 35))

        assertEquals(at(monday, 9).toEpochMilliseconds(), fireAlarm(reminder).first, "the later snooze was undone")
        assertEquals(emptyList(), BeforeUnlock.snoozed(context), "it is still to be written")
        assertEquals(emptyList(), reminderNotifications())
    }

    /**
     * SPEC:R57, R60: a snooze a sync pass kept from being written goes to a job. The phone restarted before the job ran, it
     * holds before the unlock, and a refresh that comes first and after its end rings it, rather than reading past it. A
     * NOTIFICATION's waits for the unlock, as every one does.
     */
    @Test
    fun aSnoozeHandedToItsJobIsNotLostAtARestart_SPEC_R57() = withData { data ->
        val (_, alarm) = data.bins(recurrence = null)
        val (_, note) = data.bins(recurrence = null, kind = AlertKind.NOTIFICATION, title = "Water the plants")
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        for (reminder in listOf(alarm, note)) ringNext(data, reminder, at(monday, 6))
        val rung = Notifier.showing(context)
        assertEquals(setOf(alarm, note), rung.map { it.reminderId }.toSet())
        for (ring in rung) {
            AlarmReceiver.handOff(context, kotlinx.coroutines.Job(), ring, LocalDateTime(monday, LocalTime(8, 11)))
        }

        bootedLocked(at(monday, 8, 5))
        assertEquals(at(monday, 8, 11).toEpochMilliseconds(), fireAlarm(alarm).first, "the snooze is not known before the unlock")
        assertEquals(1, shadowOf(manager).scheduledAlarms.count { shadowOf(it.operation).savedIntent.action == AlarmReceiver.FIRE }, "a NOTIFICATION is set before the unlock")

        restart()
        booted(data, at(monday, 8, 30))
        assertEquals(setOf(alarm, note), Notifier.showing(context).map { it.reminderId }.toSet(), "a snoozed reminder never rang again")
    }

    /** SPEC:R57, R60: a snooze that ran out before the refresh after it read the data, held up by a sync pass, still rings. */
    @Test
    fun aSnoozeOverBeforeTheRefreshAfterItReadsRings_SPEC_R57() = withData { data ->
        val (_, reminder) = data.bins(recurrence = null)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        ringNext(data, reminder, at(monday, 6))
        val rung = Notifier.showing(context).single()
        Notifier.cancel(context, reminder)
        data.snooze(reminder, LocalDateTime(monday, LocalTime(8, 0)), LocalDateTime(monday, LocalTime(8, 2)))

        Alarms.refresh(context, data, handled = rung, now = at(monday, 8, 4), zone = zone)

        assertEquals(listOf(LocalDateTime(monday, LocalTime(8, 2))), Notifier.showing(context).map { it.at }, "the snoozed alarm never rang again")
    }

    /** SPEC:R56, R60: an alarm set for a snooze chosen before the unlock goes once its item is done, though no refresh had set it. */
    @Test
    fun aSnoozeBeforeTheUnlockIsNotRungOnceItsItemIsDone_SPEC_R56() = withData { data ->
        val (item, reminder) = data.bins(recurrence = null)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        ringNext(data, reminder, at(monday, 6))
        bootedLocked(at(monday, 8, 5))
        val up = Notifier.showing(context).single()
        whileLocked { AlarmReceiver.handle(context, AlarmReceiver.SNOOZE, up, sealed, now = at(monday, 8, 6), zone = zone) }
        assertEquals(at(monday, 8, 16).toEpochMilliseconds(), fireAlarm(reminder).first)

        assertTrue(data.tick(TodayRow(item, ItemKind.TASK, "Take the bins out", monday, LocalTime(8, 0), null, null, null, false, 0, null)))
        shadowOf(context.getSystemService(android.os.UserManager::class.java)).setUserUnlocked(true)
        Alarms.refresh(context, data, now = at(monday, 8, 7), zone = zone)

        assertEquals(emptyList(), shadowOf(manager).scheduledAlarms.map { shadowOf(it.operation).savedIntent.action }.filter { it == AlarmReceiver.FIRE }, "the alarm of a task done is still set")
    }

    /**
     * SPEC:R262, R60: a refresh asked for while a sync pass holds the data goes by the moment it can read it. An alarm it
     * rings late sounds for its whole length from then, and what rang meanwhile is not taken for a firing still to come.
     */
    @Test
    fun aRefreshHeldUpByAPassGoesByTheMomentItReads_SPEC_R262() = withData { data ->
        val here = TimeZone.currentSystemDefault()
        val due = (Clock.System.now() - 10.minutes).toLocalDateTime(here).let { LocalDateTime(it.date, LocalTime(it.hour, it.minute)) }
        data.set(Settings.ALARM_LENGTH, 5)
        data.bins(start = due.date, time = due.time, recurrence = null)
        Alarms.refresh(context, data, now = due.toInstant(here) - 1.hours)
        val held = AndroidDataLayer::class.java.getDeclaredField("lock").apply { isAccessible = true }.get(data) as Mutex

        held.lock()
        val free = coroutineScope {
            launch { Alarms.refresh(context, data) }
            delay(1500)
            Clock.System.now().also { held.unlock() }
        }

        val sounding = org.json.JSONArray(BeforeUnlock.prefs(context).getString("sounding", null)).getJSONObject(0)
        assertTrue(sounding.getLong("stop") >= (free + 5.minutes).toEpochMilliseconds(), "it sounds for less than its length")
    }

    /**
     * SPEC:R57, R60: a snooze can end as another firing of its reminder is due, as "Later" on the notice of an hourly one
     * makes it. The two ring as one, which stands for the firing snoozed: dismissed before the refresh after it has read
     * the data, it does not ring again.
     */
    @Test
    fun aSnoozeThatEndsAtTheNextFiringRingsOnceWithIt_SPEC_R60() = withData { data ->
        val (_, reminder) = data.bins(recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=HOURLY"))))
        Alarms.refresh(context, data, now = at(monday, 8, 1), zone = zone)
        data.snooze(reminder, LocalDateTime(monday, LocalTime(8, 0)), LocalDateTime(monday, LocalTime(9, 0)))
        Alarms.refresh(context, data, now = at(monday, 8, 2), zone = zone)

        val (ms, intent) = fireAlarm(reminder)
        assertEquals(at(monday, 9).toEpochMilliseconds(), ms)
        val ring = assertNotNull(AlarmReceiver.ringOf(intent))
        assertEquals(LocalDateTime(monday, LocalTime(8, 0)), ring.of, "it stands for the later firing")
        BeforeUnlock.ring(context, ring) { Notifier.post(context, ring, now = at(monday, 9)) }
        Notifier.cancel(context, reminder)
        Alarms.refresh(context, data, handled = ring, now = at(monday, 9) + 30.seconds, zone = zone)

        assertEquals(emptyList(), reminderNotifications(), "it rang a second time")
        assertEquals(at(monday, 10).toEpochMilliseconds(), fireAlarm(reminder).first)
    }

    /** SPEC:R57, R60: the snooze of an earlier firing, made on another device, can end as one rings here: it has rung with it. */
    @Test
    fun aSnoozeThatSyncsAsTheFiringItEndsAtRingsDoesNotRingAgain_SPEC_R60() = withData { data ->
        val (_, reminder) = data.bins(recurrence = Recurrence.Rule(requireNotNull(RRule.parse("FREQ=HOURLY"))))
        Alarms.refresh(context, data, now = at(monday, 8, 1), zone = zone)
        val ring = assertNotNull(AlarmReceiver.ringOf(fireAlarm(reminder).second))
        assertEquals(LocalDateTime(monday, LocalTime(9, 0)), ring.of)
        BeforeUnlock.ring(context, ring) { Notifier.post(context, ring, now = at(monday, 9)) }
        Notifier.cancel(context, reminder)

        data.snooze(reminder, LocalDateTime(monday, LocalTime(8, 0)), LocalDateTime(monday, LocalTime(9, 0)))
        Alarms.refresh(context, data, handled = ring, now = at(monday, 9) + 30.seconds, zone = zone)

        assertEquals(emptyList(), reminderNotifications(), "it rang a second time")
    }

    /**
     * SPEC:R60: with the phone off over their times, an ALARM missed by 4 hours rings at the start, still locked; one missed
     * by 7 and a NOTIFICATION wait for the unlock, the first to be listed and the other to come.
     */
    @Test
    fun whatWasMissedAcrossARestartRingsLockedOrWaitsForTheUnlock_SPEC_R60() = withData { data ->
        data.bins(time = LocalTime(12, 0), recurrence = null, title = "pill")
        data.bins(time = LocalTime(9, 0), recurrence = null, title = "call")
        data.bins(time = LocalTime(12, 0), recurrence = null, kind = AlertKind.NOTIFICATION, title = "post")
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)

        bootedLocked(at(monday, 16))
        assertEquals(setOf("pill"), Notifier.showing(context).map { it.title }.toSet())
        val rung = reminderNotifications().single()

        unlock(data, at(monday, 16, 1))
        assertSame(rung, notifications.allNotifications.single { it.channelId == Notifier.ALARMS }, "it rang again after the unlock")
        assertEquals(setOf("pill", "post"), Notifier.showing(context).map { it.title }.toSet())
        assertEquals("Missed: call, Mon 09:00", text(assertNotNull(missedList())))
    }

    /** SPEC:R60: Android seals the app's own files until the first unlock; the alarms to come are kept in the storage it does not. */
    @Test
    fun theStoreOfBeforeTheUnlockIsDeviceProtected_SPEC_R60() {
        BeforeUnlock.setLength(context, 5)
        fun length(of: android.content.Context) = of.getSharedPreferences("before_unlock", android.content.Context.MODE_PRIVATE).getInt("alarm_length", 0)
        assertEquals(5, length(context.createDeviceProtectedStorageContext()))
        assertEquals(0, length(context), "kept among the files the unlock seals")
    }

    /** SPEC:R60, R19: what can be read before the unlock is the ALARMs to come, and no more: not a NOTIFICATION, nor what is over, done or deleted. */
    @Test
    fun onlyTheAlarmsToComeCanBeReadBeforeTheUnlock_SPEC_R60() = withData { data ->
        val (_, call) = data.bins(recurrence = null, title = "call")
        val (_, pill) = data.bins(title = "pill")
        data.bins(recurrence = null, kind = AlertKind.NOTIFICATION, title = "post")
        fun kept() = BeforeUnlock.coming(context).map { it.title }.toSet()
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        assertEquals(setOf("call", "pill"), kept())
        assertFalse(BeforeUnlock.prefs(context).all.values.any { "post" in it.toString() }, "a NOTIFICATION's name can be read")

        ringNext(data, call, at(monday, 6))
        Notifier.cancel(context, call)
        Alarms.refresh(context, data, now = at(monday, 8, 1), zone = zone)
        assertEquals(setOf("pill"), kept())
        assertFalse(BeforeUnlock.prefs(context).all.values.any { "call" in it.toString() }, "the name of one that is over is kept")

        data.deleteReminder(pill)
        Alarms.refresh(context, data, now = at(monday, 8, 2), zone = zone)
        assertEquals(emptySet(), kept())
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
