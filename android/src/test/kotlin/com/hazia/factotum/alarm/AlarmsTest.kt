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
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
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
        assertEquals("07:10, 2026-12-02 07:10", Notices.times(merged))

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

    /** SPEC:R60: a refresh that rang a missed firing and then could not set the alarms does not ring it again at the next. */
    @Test
    fun whatRangLateDoesNotRingAgainWhenSettingTheAlarmsFails_SPEC_R60() = withData { data ->
        data.bins(kind = AlertKind.NOTIFICATION)
        Alarms.refresh(context, data, now = at(monday, 6), zone = zone)
        val noAlarms = object : android.content.ContextWrapper(context) {
            override fun getSystemService(name: String): Any? = if (name == ALARM_SERVICE) error("too many alarms") else super.getSystemService(name)
        }

        assertFailsWith<IllegalStateException> { Alarms.refresh(noAlarms, data, now = at(monday, 8, 5), zone = zone) }
        assertEquals(1, reminderNotifications().size, "the missed firing did not ring")
        context.getSystemService(android.app.NotificationManager::class.java).cancelAll()

        Alarms.refresh(context, data, now = at(monday, 8, 6), zone = zone)
        assertEquals(emptyList(), reminderNotifications(), "the missed firing rang a second time")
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

    /** An item "Take the bins out" on [start] at [time], repeating when [recurrence] is given, with one reminder of [kind] [offset] minutes from it. */
    private suspend fun AndroidDataLayer.bins(start: LocalDate = monday, time: LocalTime = LocalTime(8, 0), recurrence: Recurrence? = daily, kind: AlertKind = AlertKind.ALARM, offset: Long = 0): Pair<String, String> {
        val item = (capture("Take the bins out") as Captured.Made).itemId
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
        assertEquals("08:00, 2030-01-08 08:00", shownNotices().single().extras.getCharSequence(Notification.EXTRA_TEXT).toString())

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
        assertEquals(emptyList(), noticeAlarms(), "today's firing, set inside its lead, got a notice")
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
