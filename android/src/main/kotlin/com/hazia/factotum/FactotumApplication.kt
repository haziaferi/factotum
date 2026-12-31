package com.hazia.factotum

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.hazia.factotum.alarm.Alarms
import com.hazia.factotum.alarm.BeforeUnlock
import com.hazia.factotum.alarm.Notice
import com.hazia.factotum.alarm.Notifier
import com.hazia.factotum.alarm.Readiness
import com.hazia.factotum.data.AndroidDataLayer
import com.hazia.factotum.data.PassReport
import com.hazia.factotum.data.sync.ContractDocuments
import com.hazia.factotum.data.sync.pathOf
import com.hazia.factotum.ui.RestoreFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The process's one data layer (SPEC:R33), opened once, off the main thread, as the process starts:
 * every screen, receiver and job awaits [data] rather than opening its own. One that did not open (a full
 * phone, SPEC:R13) is tried again each time the app comes to the foreground. An alarm can start the process before the
 * phone's first unlock (SPEC:R60): the data then opens with the unlock, and what awaits it waits till then.
 *
 * - At each start of the process it reads R206's force-stop sentinel and sets it again.
 * - Each time the app comes to the foreground, the first start included, it runs a sync pass with its
 *   backup (SPEC:R45, R216), then sets the alarms again (SPEC:R60) and reads which alarm permissions are
 *   off (SPEC:R207, R208).
 */
class FactotumApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    lateinit var data: Deferred<AndroidDataLayer>
        private set

    private val passes = MutableStateFlow<PassReport?>(null)
    private val notices = MutableStateFlow<Set<Notice>>(emptySet())
    private val forceStopped = MutableStateFlow(false)
    private val reminders = MutableStateFlow(false)
    private val outlived = MutableStateFlow(0)
    private val reading = Mutex()

    /** The last pass's report, for the screens to say what it found (an unreachable folder, a new id). */
    val lastPass: StateFlow<PassReport?> get() = passes

    /** What the app says about its alarms now (SPEC:R61, R207, R208). */
    val alarmNotices: StateFlow<Set<Notice>> get() = notices

    /** Whether a reminder is set, read at start, after each write and after each pass (SPEC:R208). */
    val hasReminders: StateFlow<Boolean> get() = reminders

    /** Counts the writes that ended after the screen that made them had gone, so the screen now up reads its list again. */
    val writesOutlived: StateFlow<Int> get() = outlived

    /** "Restore from a backup" (SPEC:R218, R219): here, as the restore runs on [scope], past a screen made again by a rotation. */
    val restoring by lazy {
        RestoreFlow(
            restore = { path, passphrase -> data.await().restoreBackup(path, passphrase) },
            // SPEC:R219, R60: a pass sends the merged rows on and sets the alarms again.
            // A restore that took back a purge owes that pass a read of every file, this device's own too (SPEC:R28).
            afterRestore = ::syncNow,
            // SPEC:R219: a provider whose ids are not paths: the picked file is found in the backup folder by its id.
            locate = { tree, document ->
                ContractDocuments(contentResolver, Uri.parse(tree)).pathOf(DocumentsContract.getDocumentId(Uri.parse(document)))
            },
        )
    }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        openData()
        // ON_START for the process: the first activity started, and each return from the background.
        if (BeforeUnlock.unlocked(this)) {
            ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) = cameToFront()
            })
        } else {
            registerActivityLifecycleCallbacks(ComingToFront(::cameToFront))
        }
    }

    internal fun cameToFront() {
        // Cancelled is what a data layer that did not open reads as: a full phone may have room by now.
        if (data.isCancelled) openData()
        syncNow()
    }

    /** Opens the data layer, then reads what the start is to say: a force-stop (SPEC:R206), a damaged database set aside (SPEC:R13). */
    private fun openData() {
        val opening = scope.async {
            unlocked()
            AndroidDataLayer.open(this@FactotumApplication)
        }
        data = opening
        scope.launch {
            val layer = opened(opening)
            if (layer?.recovered == true) {
                Log.w(TAG, "a damaged database was set aside and a new one made")
                startedAgain = true
            }
            if (layer != null) {
                runCatching { if (Readiness.forceStopped(this@FactotumApplication, layer)) forceStopped.value = true }
                    .onFailure { Log.e(TAG, "force-stop sentinel failed", it) }
            }
            readNotices(layer)
        }
    }

    /** Waits for the phone's first unlock since it started, if it has not been yet: the app's files are sealed until then (SPEC:R60). */
    private suspend fun unlocked() {
        if (BeforeUnlock.unlocked(this)) return
        val unlocked = CompletableDeferred<Unit>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { unlocked.complete(Unit) }
        }
        ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_USER_UNLOCKED), ContextCompat.RECEIVER_NOT_EXPORTED)
        try {
            // Unlocked while the receiver was being set, whose broadcast is then missed.
            if (!BeforeUnlock.unlocked(this)) unlocked.await()
        } finally {
            unregisterReceiver(receiver)
        }
    }

    /** The data layer [opening] gives, or null, logged, when it did not open. */
    private suspend fun opened(opening: Deferred<AndroidDataLayer> = data): AndroidDataLayer? = try {
        opening.await()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "the data layer did not open", e)
        null
    }

    /**
     * Whether [Notice.STARTED_AGAIN] is still to be closed. Kept in this device's own `notices` prefs (SPEC:R19): a
     * reminder's alarm can be what found the damage, with nobody looking, and the new database knows nothing of the old.
     */
    private var startedAgain: Boolean
        get() = getSharedPreferences(NOTICES, Context.MODE_PRIVATE).getBoolean(STARTED_AGAIN, false)
        set(value) = getSharedPreferences(NOTICES, Context.MODE_PRIVATE).edit().putBoolean(STARTED_AGAIN, value).apply()

    /** Closes [notice], one of those that stay until closed. */
    fun close(notice: Notice) {
        when (notice) {
            Notice.STARTED_AGAIN -> startedAgain = false
            Notice.FORCE_STOPPED -> forceStopped.value = false
            else -> return
        }
        notices.update { it - notice }
        refreshNotices()
    }

    /** [read] over the data layer, or null, logged, when it did not open or the read failed: a screen shows its defaults. */
    suspend fun <T> readOrNull(read: suspend (AndroidDataLayer) -> T): T? = try {
        read(data.await())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "a screen's read failed", e)
        null
    }

    /**
     * Reads and sets [hasReminders] and [alarmNotices] as one step: the start, a write and a pass each
     * launch one, and without [reading] an older read setting its values last would undo a newer one's.
     */
    private suspend fun readNotices(layer: AndroidDataLayer?) = reading.withLock {
        val hasReminders = try {
            layer?.hasReminders() ?: false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "reading whether a reminder is set failed", e)
            false
        }
        reminders.value = hasReminders
        notices.value = Readiness.missing(this, hasReminders) + listOfNotNull(
            Notice.NOT_OPENED.takeIf { layer == null },
            Notice.STARTED_AGAIN.takeIf { startedAgain },
            Notice.FORCE_STOPPED.takeIf { forceStopped.value },
        )
    }

    /** Reads the alarm notices again, as after the person answers a permission, without a sync pass. */
    fun refreshNotices() {
        scope.launch { readNotices(opened()) }
    }

    /**
     * Runs [work] to its end whatever becomes of the screen that asked for it: a write waits out a sync pass, and
     * leaving the screen meanwhile ends the wait for its result, not the write.
     */
    suspend fun <T> outliving(work: suspend () -> T): T {
        val running = scope.async { work() }
        try {
            return running.await()
        } catch (e: CancellationException) {
            running.invokeOnCompletion { outlived.update { it + 1 } }
            throw e
        }
    }

    /**
     * A screen's [write] through the data layer, then the alarms set again; null, logged, when it failed. Both are
     * done even if the screen is left first ([outliving]).
     */
    suspend fun <T> writeOrNull(write: suspend (AndroidDataLayer) -> T): T? = outliving { readOrNull(write)?.also { afterWrite() } }

    /** Sets the alarms again after a screen's write, which may add, move or end a reminder's item (SPEC:R60). */
    fun afterWrite() {
        scope.launch {
            try {
                val layer = data.await()
                Alarms.refresh(this@FactotumApplication, layer)
                readNotices(layer)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "alarm refresh after a write failed", e)
            }
        }
    }

    /** Runs a sync pass now, as at a start, then sets the alarms again; a running pass finishes first. */
    fun syncNow() {
        scope.launch {
            val layer = opened() ?: return@launch
            runCatching { layer.syncPass() }
                .onSuccess { passes.value = it }
                .onFailure { Log.e(TAG, "sync pass failed", it) }
            runCatching { Alarms.refresh(this@FactotumApplication, layer) }
                .onFailure { Log.e(TAG, "alarm refresh failed", it) }
            readNotices(layer)
        }
    }

    private companion object {
        const val TAG = "Factotum"
        const val NOTICES = "notices"
        const val STARTED_AGAIN = "started_again"
    }
}

/**
 * Says when the app comes to the front, in a process started before the phone's first unlock (SPEC:R60). There
 * `ProcessLifecycleOwner` starts counting the screens only at the unlock, so that of an alarm still up then would leave
 * its count one short: no later return to the app would sync (SPEC:R45). This counts from the process's start. A screen
 * made again, as by a rotation, is no return.
 */
private class ComingToFront(private val came: () -> Unit) : Application.ActivityLifecycleCallbacks {
    private var up = 0
    private var remade = false

    override fun onActivityStarted(activity: Activity) {
        if (up++ == 0 && !remade) came()
        remade = false
    }

    override fun onActivityStopped(activity: Activity) {
        up--
        remade = up == 0 && activity.isChangingConfigurations
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
