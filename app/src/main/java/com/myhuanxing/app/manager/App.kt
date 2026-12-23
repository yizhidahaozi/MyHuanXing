package com.myhuanxing.app.manager

import android.app.Application
import com.myhuanxing.app.data.model.LastClickedLocation
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.gnss.GnssOrbitRepository
import com.myhuanxing.app.manager.log.RunLog
import com.myhuanxing.app.manager.mock.SpoofEngine
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class App : Application(), XposedServiceHelper.OnServiceListener {
    companion object {
        private val _serviceState = MutableStateFlow<XposedService?>(null)
        val serviceState: StateFlow<XposedService?> = _serviceState.asStateFlow()
        val service: XposedService? get() = _serviceState.value   // keep existing callers working
    }

    /** Lives as long as the process; only runs the orbit refresh below. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var orbitRefreshJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        RunLog.init(this)
        XposedServiceHelper.registerListener(this)   // exactly once
        restoreTestProviderEngine()
    }

    /**
     * The mock-provider engine is in-memory and does not survive a process restart, while
     * `isPlaying` is persisted. Restore the engine on app start so the UI never shows "on"
     * while nothing is actually being injected in developer / ROOT mode.
     */
    private fun restoreTestProviderEngine() {
        appScope.launch {
            val repo = PreferencesRepository(this@App)
            if (!repo.getIsPlaying()) return@launch
            val mode = repo.getRuntimeMode()
            if (!SpoofEngine.usesTestProvider(mode)) return@launch // hook modes run in LSPosed
            val point: LastClickedLocation = repo.getLastClickedLocation() ?: return@launch
            val result = SpoofEngine.start(this@App, mode, point.latitude, point.longitude, repo)
            RunLog.i(
                "App",
                "restore engine mode=$mode point=${point.latitude},${point.longitude} " +
                    when {
                        result.cancelled -> "cancelled"
                        result.error == null -> "ok"
                        else -> "FAILED: ${result.error}"
                    }
            )
        }
    }

    override fun onServiceBind(service: XposedService) {
        _serviceState.value = service
        val repository = PreferencesRepository(this@App)
        // Settings made while running in Developer / ROOT mode live only in the local mirror;
        // push them across so the hooks observe the same state when the module is enabled.
        repository.syncMirrorToRemote()
        repository.migrateLegacyToastPreference()
        startOrbitRefresh()
    }

    override fun onServiceDied(service: XposedService) {
        _serviceState.value = null
        orbitRefreshJob?.cancel()
    }

    /** Refreshes satellite orbits for the GNSS hooks now and each time spoofing starts. */
    private fun startOrbitRefresh() {
        orbitRefreshJob?.cancel()
        orbitRefreshJob = appScope.launch {
            val orbits = GnssOrbitRepository(this@App)
            orbits.refreshIfStale()
            PreferencesRepository(this@App).getIsPlayingFlow()
                .distinctUntilChanged()
                .collect { playing -> if (playing) orbits.refreshIfStale() }
        }
    }
}
