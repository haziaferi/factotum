package com.hazia.factotum

import android.app.Activity
import android.app.AlarmManager
import android.app.job.JobScheduler
import android.content.Intent
import android.os.Looper
import android.os.UserManager
import com.hazia.factotum.alarm.AlarmReceiver
import com.hazia.factotum.alarm.Notice
import com.hazia.factotum.alarm.SentinelJob
import com.hazia.factotum.core.schedule.Schedule
import com.hazia.factotum.data.androidDeviceFiles
import com.hazia.factotum.data.item.Captured
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.data.reminder.ItemReminder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

/** The process's data layer, what a start says about it, and a screen's writes, over the real application. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = FactotumApplication::class)
class FactotumApplicationTest {

    private val app get() = RuntimeEnvironment.getApplication() as FactotumApplication
    private val database get() = androidDeviceFiles(app).database

    @Before fun started() = settle()

    @After fun close() { settle(); runCatching { runBlocking { app.data.await().close() } } }

    /** Waits for all the application has set going, the start's own reads and writes included: closed under one, the data would leave it hanging. */
    private fun settle() = runBlocking {
        withTimeout(20_000) { while (app.scope.coroutineContext.job.children.any()) app.scope.coroutineContext.job.children.forEach { it.join() } }
    }

    private fun says(notice: Notice): Boolean { settle(); return notice in app.alarmNotices.value }

    /** Ends the process as far as the data goes, does [meanwhile] to the database file, and starts it again. */
    private fun startAgain(meanwhile: (File) -> Unit = {}) {
        close()
        meanwhile(database)
        app.onCreate()
    }

    private fun damage(file: File) {
        for (end in listOf("-wal", "-shm", "-journal")) File(file.path + end).delete()
        file.writeBytes(ByteArray(8192) { 7 })
    }

    /**
     * A write waits out a sync pass. Leaving the screen that made it ends the wait, not the write: the line is kept, the
     * alarm it brings is set, and the screen now up is told to read its list again.
     */
    @Test
    fun aWriteIsMadeThoughItsScreenIsLeftBeforeItEnds() = runBlocking {
        // Near enough to be set: a firing is looked for eight years ahead.
        val aMonthOn = Clock.System.todayIn(TimeZone.currentSystemDefault()).plus(30, DateTimeUnit.DAY)
        val pass = CompletableDeferred<Unit>()
        val waiting = CompletableDeferred<Unit>()
        val made = CompletableDeferred<String>()
        val screen = CoroutineScope(Dispatchers.Default + Job()).launch {
            app.writeOrNull {
                waiting.complete(Unit)
                pass.await()
                val item = (it.capture("call the bank") as Captured.Made).itemId
                it.setSchedule(item, Schedule(aMonthOn, LocalTime(8, 0)))
                it.addReminder(item, ItemReminder("", 0, null, AlertKind.ALARM, 10))
                made.complete(item)
            }
        }
        withTimeout(20_000) { waiting.await() }
        screen.cancelAndJoin()
        assertEquals(0, app.writesOutlived.value)
        pass.complete(Unit)

        val item = withTimeout(20_000) { made.await() }
        assertEquals("call the bank", app.data.await().item(item)?.title)
        withTimeout(20_000) { app.writesOutlived.first { it == 1 } }
        withTimeout(20_000) { app.scope.coroutineContext.job.children.forEach { it.join() } }
        // Beside its upcoming notice's.
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
        assertEquals(1, alarms.count { shadowOf(it.operation).savedIntent.action == AlarmReceiver.FIRE }, "its alarm was not set")
        // One whose screen waited for it is told by its own result.
        assertEquals("call the bank", app.writeOrNull { it.item(item)?.title })
        assertEquals(1, app.writesOutlived.value)
    }

    /** SPEC:R60: started by an alarm before the phone's first unlock, the process leaves the sealed data closed, and opens it at the unlock. */
    @Test
    fun startedBeforeTheFirstUnlockTheDataOpensAtTheUnlock_SPEC_R60() = runBlocking {
        val item = (app.data.await().capture("call the bank") as Captured.Made).itemId
        val users = shadowOf(app.getSystemService(UserManager::class.java))
        startAgain { users.setUserUnlocked(false) }
        delay(300)
        assertFalse(app.data.isCompleted, "the data was opened, or given up, while the phone was locked")

        users.setUserUnlocked(true)
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("call the bank", withTimeout(20_000) { app.data.await() }.item(item)?.title)
    }

    /**
     * SPEC:R45, R60: an alarm's screen up across the first unlock keeps no later return to the app from its pass, which sets
     * the alarms again. The library that says the app came to the front counts only from the unlock on, so on a phone it is
     * one short from then on: here a screen from before the start keeps it as silent.
     */
    @Test
    fun startedBeforeTheFirstUnlockEachReturnToTheAppStillSyncs_SPEC_R45() = runBlocking {
        fun screen() = Robolectric.buildActivity(Activity::class.java).setup()
        val before = screen()
        val item = (app.data.await().capture("call the bank") as Captured.Made).itemId
        app.data.await().setSchedule(item, Schedule(Clock.System.todayIn(TimeZone.currentSystemDefault()).plus(30, DateTimeUnit.DAY), LocalTime(8, 0)))
        app.data.await().addReminder(item, ItemReminder("", 0, null, AlertKind.ALARM, 10))
        val manager = app.getSystemService(AlarmManager::class.java)
        fun set() = shadowOf(manager).scheduledAlarms.count { shadowOf(it.operation).savedIntent.action == AlarmReceiver.FIRE }
        fun clear() = shadowOf(manager).scheduledAlarms.toList().forEach { manager.cancel(checkNotNull(it.operation)) }
        val users = shadowOf(app.getSystemService(UserManager::class.java))
        startAgain { users.setUserUnlocked(false) }
        val ringing = screen()
        users.setUserUnlocked(true)
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        shadowOf(Looper.getMainLooper()).idle()
        settle()
        assertEquals(1, set(), "the alarm's own screen brought no pass")

        ringing.pause().stop()
        clear()
        val opened = screen()
        settle()
        assertEquals(1, set(), "the app was opened and nothing synced")

        clear()
        opened.recreate()
        settle()
        assertEquals(0, set(), "a screen made again was taken for a return")
        listOf(before, ringing, opened).forEach { it.close() }
    }

    /** SPEC:R61: the force-stop message goes when closed, and stays gone. */
    @Test
    fun theForceStopMessageGoesWhenClosed_SPEC_R61() {
        app.getSystemService(JobScheduler::class.java).cancel(SentinelJob.ID)
        startAgain()
        assertTrue(says(Notice.FORCE_STOPPED))

        app.close(Notice.FORCE_STOPPED)
        assertFalse(Notice.FORCE_STOPPED in app.alarmNotices.value)
        app.refreshNotices()
        assertFalse(says(Notice.FORCE_STOPPED), "it came back once closed")
    }

    /** SPEC:R13, R34: a damaged database set aside is said at each start until it is closed: the person must choose the folder again. */
    @Test
    fun aDamagedDatabaseStartedAgainIsSaidUntilClosed_SPEC_R13() {
        assertFalse(says(Notice.STARTED_AGAIN))
        startAgain(::damage)
        assertTrue(says(Notice.STARTED_AGAIN))
        startAgain()
        assertTrue(says(Notice.STARTED_AGAIN), "not said at the next start")

        app.close(Notice.STARTED_AGAIN)
        assertFalse(says(Notice.STARTED_AGAIN))
        startAgain()
        assertFalse(says(Notice.STARTED_AGAIN), "it came back once closed")
    }

    /** SPEC:R13: a database that cannot be opened is said, and tried again at the next return to the app. */
    @Test
    fun aDatabaseThatDoesNotOpenIsSaidAndTriedAgain_SPEC_R13() {
        val kept = File(database.path + ".kept")
        startAgain { file ->
            file.renameTo(kept)
            for (end in listOf("-wal", "-shm", "-journal")) File(file.path + end).delete()
            File(file, "in the way").mkdirs()
        }
        assertTrue(says(Notice.NOT_OPENED))
        assertNull(runBlocking { app.readOrNull { it.today() } })

        database.deleteRecursively()
        kept.renameTo(database)
        app.cameToFront()
        assertFalse(says(Notice.NOT_OPENED))
        assertNotNull(runBlocking { app.readOrNull { it.today() } })
    }
}
