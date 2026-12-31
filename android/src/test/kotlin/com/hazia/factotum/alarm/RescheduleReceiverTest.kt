package com.hazia.factotum.alarm

import android.app.Application
import android.content.Intent
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

// The plain Application: a broadcast the receiver acted on would reach for FactotumApplication and throw.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class RescheduleReceiverTest {

    /** SPEC:R60: the receiver is open to the system's broadcasts, so one another app sends is ignored. */
    @Test
    fun anotherAppsBroadcastIsIgnored() {
        val context = RuntimeEnvironment.getApplication()
        RescheduleReceiver().onReceive(context, Intent("com.example.WAKE_UP"))
        RescheduleReceiver().onReceive(context, Intent())
    }

    /** SPEC:R60, R207: the actions acted on are the ones the manifest asks Android for, no more and no fewer. */
    @Test
    fun theActionsActedOnAreTheManifests() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val entry = manifest.substringAfter("android:name=\".alarm.RescheduleReceiver\"").substringBefore("</receiver>")
        val named = Regex("<action android:name=\"([^\"]+)\"").findAll(entry).map { it.groupValues[1] }.toSet()
        assertEquals(named, RESCHEDULE_ON)
    }

    /** SPEC:R60: before the phone's first unlock Android runs only what says it can: the alarms' two receivers and the ringing screen, and no screen that reads the data. */
    @Test
    fun onlyWhatRingsRunsBeforeTheFirstUnlock_SPEC_R60() {
        val entries = File("src/main/AndroidManifest.xml").readText().split(Regex("<(?=activity|receiver|service|provider)")).drop(1).map { it.substringBefore(">") }
        val before = entries.filter { "android:directBootAware=\"true\"" in it }.map { Regex("android:name=\"([^\"]+)\"").find(it)!!.groupValues[1] }.toSet()
        assertEquals(setOf(".alarm.RingingActivity", ".alarm.AlarmReceiver", ".alarm.RescheduleReceiver"), before)
    }
}
