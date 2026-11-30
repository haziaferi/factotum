package com.hazia.factotum

import android.app.Application
import com.hazia.factotum.data.AndroidDataLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/**
 * The process's one data layer (SPEC:R33), opened once, off the main thread, as the process starts:
 * every screen, receiver and job awaits [data] rather than opening its own.
 */
class FactotumApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var data: Deferred<AndroidDataLayer>
        private set

    override fun onCreate() {
        super.onCreate()
        data = scope.async { AndroidDataLayer.open(this@FactotumApplication) }
    }
}
