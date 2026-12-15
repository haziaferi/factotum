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
