package com.hazia.factotum

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.hazia.factotum.alarm.Alarms
import com.hazia.factotum.alarm.Notice
import com.hazia.factotum.alarm.Notifier
import com.hazia.factotum.alarm.Readiness
import com.hazia.factotum.data.AndroidDataLayer
import com.hazia.factotum.data.PassReport
import com.hazia.factotum.data.sync.ContractDocuments
import com.hazia.factotum.data.sync.pathOf
import com.hazia.factotum.ui.RestoreFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The process's one data layer (SPEC:R33), opened once, off the main thread, as the process starts:
 * every screen, receiver and job awaits [data] rather than opening its own.
 *
 * - At each start of the process it reads R206's force-stop sentinel and sets it again.
 * - Each time the app comes to the foreground, the first start included, it runs a sync pass with its
 *   backup (SPEC:R45, R216), then sets the alarms again (SPEC:R60) and reads which alarm permissions are
 *   off (SPEC:R207, R208).
 */
class FactotumApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var data: Deferred<AndroidDataLayer>
        private set

    private val passes = MutableStateFlow<PassReport?>(null)
    private val notices = MutableStateFlow<Set<Notice>>(emptySet())
    private val forceStopped = MutableStateFlow(false)
    private val reminders = MutableStateFlow(false)
    private val reading = Mutex()

    /** The last pass's report, for the screens to say what it found (an unreachable folder, a new id). */
    val lastPass: StateFlow<PassReport?> get() = passes

    /** What the app says about its alarms now (SPEC:R61, R207, R208). */
    val alarmNotices: StateFlow<Set<Notice>> get() = notices

    /** Whether a reminder is set, read at start, after each write and after each pass (SPEC:R208). */
    val hasReminders: StateFlow<Boolean> get() = reminders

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
        data = scope.async { AndroidDataLayer.open(this@FactotumApplication) }
        scope.launch {
            runCatching { forceStopped.value = Readiness.forceStopped(this@FactotumApplication, data.await()) }
                .onFailure { Log.e(TAG, "force-stop sentinel failed", it) }
            readNotices(runCatching { data.await() }.getOrNull())
        }
        // ON_START for the process: the first activity started, and each return from the background.
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                syncNow()
            }
        })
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
        notices.value = Readiness.missing(this, hasReminders) + if (forceStopped.value) setOf(Notice.FORCE_STOPPED) else emptySet()
    }

    /** Reads the alarm notices again, as after the person answers a permission, without a sync pass. */
    fun refreshNotices() {
        scope.launch {
            val layer = try {
                data.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "the data layer did not open", e)
                null
            }
            readNotices(layer)
        }
    }

    /** A screen's [write] through the data layer, then the alarms set again; null, logged, when it failed. */
    suspend fun <T> writeOrNull(write: suspend (AndroidDataLayer) -> T): T? = readOrNull(write)?.also { afterWrite() }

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
            val layer = runCatching { data.await() }.getOrElse {
                Log.e(TAG, "the data layer did not open", it)
                return@launch
            }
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
    }
}
