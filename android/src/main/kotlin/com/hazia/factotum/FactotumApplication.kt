package com.hazia.factotum

import android.app.Application
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.hazia.factotum.data.AndroidDataLayer
import com.hazia.factotum.data.PassReport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The process's one data layer (SPEC:R33), opened once, off the main thread, as the process starts:
 * every screen, receiver and job awaits [data] rather than opening its own. Each time the app comes to
 * the foreground, the first start included, it runs a sync pass with its backup (SPEC:R45, R216).
 */
class FactotumApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var data: Deferred<AndroidDataLayer>
        private set

    private val passes = MutableStateFlow<PassReport?>(null)

    /** The last pass's report, for the screens to say what it found (an unreachable folder, a new id). */
    val lastPass: StateFlow<PassReport?> get() = passes

    override fun onCreate() {
        super.onCreate()
        data = scope.async { AndroidDataLayer.open(this@FactotumApplication) }
        // ON_START for the process: the first activity started, and each return from the background.
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                syncNow()
            }
        })
    }

    /** Runs a sync pass now, as at a start; a running one finishes first. */
    fun syncNow() {
        scope.launch {
            runCatching { data.await().syncPass() }
                .onSuccess { passes.value = it }
                .onFailure { Log.e(TAG, "sync pass failed", it) }
        }
    }

    private companion object {
        const val TAG = "Factotum"
    }
}
