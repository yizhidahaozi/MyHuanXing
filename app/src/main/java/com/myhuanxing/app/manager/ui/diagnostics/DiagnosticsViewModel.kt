package com.myhuanxing.app.manager.ui.diagnostics

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myhuanxing.app.BuildConfig
import com.myhuanxing.app.data.CoordinateAuto
import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.DEFAULT_RUNTIME_MODE
import com.myhuanxing.app.data.MODE_MOCK_PROVIDER
import com.myhuanxing.app.data.MODE_SYSTEM_HOOK
import com.myhuanxing.app.data.MODE_XPOSED_HOOK
import com.myhuanxing.app.data.model.LastClickedLocation
import com.myhuanxing.app.data.model.MapRenderer
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.App
import com.myhuanxing.app.manager.mock.MockProviderEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A single status row shown in the diagnostics screen.
 *
 * [action] is optional: when present the row becomes tappable and shows a chevron, letting the
 * user jump straight to the place that fixes/enables this item (system settings or an in-app
 * screen). Rows with no action remain read-only informational rows.
 */
data class DiagnosticItem(
    val label: String,
    val value: String,
    val status: Status,
    val action: (() -> Unit)? = null
) {
    enum class Status { OK, WARN, OFF, INFO }
}

/**
 * Immutable snapshot of everything the diagnostics screen reports.
 *
 * All values are read from on-device state only — preferences, Android permission APIs and the
 * live Xposed service binding. Nothing is uploaded and no account/licence is consulted.
 */
data class DiagnosticsUiState(
    val moduleActive: Boolean = false,
    val running: Boolean = false,
    val runtimeMode: String = DEFAULT_RUNTIME_MODE,
    val coordinateTag: String = CoordinateSystem.AUTO.tag,
    val mapSource: String = "AUTO",
    val mapRenderer: MapRenderer = MapRenderer.MAPLIBRE,
    val point: LastClickedLocation? = null,
    val scopeCount: Int = 0,
    val systemHooks: Boolean = false,
    val wifiIdentity: Boolean = false,
    val amapKeyConfigured: Boolean = false,
    // Location quality self-check fields
    val useAccuracy: Boolean = false,
    val useVerticalAccuracy: Boolean = false,
    val useAltitude: Boolean = false,
    val useSpeedAccuracy: Boolean = false,
    val useRandomize: Boolean = false,
    val gnssAvailable: Boolean = true,
    val locationGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val notificationGranted: Boolean = true,
    val batteryUnrestricted: Boolean = false,
    val mockLocationGranted: Boolean = false,
    val appVersion: String = BuildConfig.VERSION_NAME,
    val device: String = "",
    val androidVersion: String = "",
    val sdk: Int = 0,
) {
    /** Datum of the tiles the picked coordinate was read from. */
    val tileDatum: CoordinateSystem
        get() = CoordinateAuto.datumOfMapSource(
            mapSource,
            java.util.Locale.getDefault().language.startsWith("zh")
        )

    /** Coordinate system actually written into injected Locations. */
    val injectionTarget: CoordinateSystem
        get() = CoordinateAuto.injectionTarget(coordinateTag)

    /** Whether the current combination is likely to produce a visible offset. */
    val datumHealthy: Boolean
        get() = injectionTarget == CoordinateSystem.WGS84

    /**
     * Count of metadata signals that make an injected fix look like a real GNSS reading.
     * Mirrors the signals used by mock-location detectors (see mokong/DetectFakeLocation):
     * non-default accuracy/altitude, motion metadata, natural jitter, mock-flag masking and
     * GNSS/NMEA simulation. Range 0..7.
     */
    val realismSignals: Int
        get() = listOf(
            useAccuracy,
            useVerticalAccuracy && !isDeveloperMode,
            useAltitude,
            useSpeedAccuracy && !isDeveloperMode,
            useRandomize && !isDeveloperMode,
            mockFlagAutoHidden,
            gnssAvailable
        ).count { it }

    /** Active mode injects through the public test-provider API rather than LSPosed hooks. */
    val isDeveloperMode: Boolean
        get() = runtimeMode == MODE_MOCK_PROVIDER

    /**
     * Mock-flag masking is automatic for Hook / System mode's in-process fake locations.
     * Pure Developer mode has no LSPosed injection, so the system mock flag is still visible;
     * never award that score there.
     */
    private val mockFlagAutoHidden: Boolean
        get() = runtimeMode != MODE_MOCK_PROVIDER

    /** Coarse tier derived from [realismSignals] for the summary line. */
    val realismTier: Int
        get() = when {
            realismSignals >= 5 -> 2 // good
            realismSignals >= 2 -> 1 // basic
            else -> 0 // minimal
        }
}

/**
 * Owns the diagnostics snapshot. Reads preferences once on [refresh] and observes the live
 * Xposed service binding so the "module active" card updates without a manual reload.
 */
class DiagnosticsViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(DiagnosticsUiState())
    val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            App.serviceState.collect { service ->
                _uiState.update { it.copy(moduleActive = service != null) }
            }
        }
    }

    /** Re-reads all on-device state. Safe to call any number of times. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        val repo = PreferencesRepository(app)

        val fineGranted = ContextCompat.checkSelfPermission(
            app, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val notificationGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                app, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val power = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val unrestricted = power?.isIgnoringBatteryOptimizations(app.packageName) ?: true

        val moduleActive = _uiState.value.moduleActive || App.service != null
        viewModelScope.launch {
            val mode = repo.getRuntimeMode()
            val coordTag = repo.getCoordinateSystem()
            val mapSource = repo.getMapSource()
            val renderer = repo.getMapRenderer()
            val point = repo.getLastClickedLocation()
            val scope = repo.getTargetApps()
            val sysHooks = repo.getEnableSystemHooks()
            val wifi = repo.getEnableWifiIdentity()
            val amapKey = repo.getAmapSearchKey().isNotBlank()
            val playing = repo.getIsPlaying()
            val quality = repo.currentQualityValues()

            _uiState.update { state ->
                state.copy(
                    running = playing || MockProviderEngine.isRunning(),
                    runtimeMode = mode,
                    coordinateTag = coordTag,
                    mapSource = mapSource,
                    mapRenderer = renderer,
                    point = point,
                    scopeCount = scope.size,
                    systemHooks = sysHooks,
                    wifiIdentity = wifi,
                    amapKeyConfigured = amapKey,
                    useAccuracy = quality.useAccuracy,
                    useVerticalAccuracy = quality.useVerticalAccuracy,
                    useAltitude = repo.getUseAltitude(),
                    useSpeedAccuracy = quality.useSpeedAccuracy,
                    useRandomize = quality.useRandomize,
                    // GNSS/NMEA simulation lives in the Xposed module. Without an active module
                    // binding (pure Developer mode) the hooks are not loaded, so claiming
                    // the signal here would inflate the realism score with a false positive.
                    gnssAvailable = moduleActive,
                    locationGranted = fineGranted,
                    overlayGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        Settings.canDrawOverlays(app)
                    } else {
                        true
                    },
                    notificationGranted = notificationGranted,
                    batteryUnrestricted = unrestricted,
                    mockLocationGranted = MockProviderEngine.isMockLocationGranted(app),
                    device = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                    androidVersion = Build.VERSION.RELEASE,
                    sdk = Build.VERSION.SDK_INT,
                )
            }
        }
    }
}

/** Human-readable label for a runtime-mode constant. Resolved outside Compose for testability. */
fun runtimeModeLabel(mode: String): String = when (mode) {
    MODE_XPOSED_HOOK -> "Xposed / LSPosed Hook"
    MODE_SYSTEM_HOOK -> "System Hook"
    MODE_MOCK_PROVIDER -> "Developer mock provider"
    else -> mode
}

/** Developer-options deep link used by the diagnostics screen. */
fun developerOptionsIntent(): Intent =
    Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)

/** App details page — the entry point for location/notification permission toggles. */
fun appDetailsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }

/** Overlay ("draw over other apps") permission page, scoped to this package. */
fun overlaySettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

/** App notification settings page (API 26+). */
fun notificationSettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }

/** Battery-optimization exemption request for this package. */
fun batteryOptimizationIntent(context: Context): Intent =
    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
    }

/**
 * Attempts to open the LSPosed / Xposed manager so the user can enable this module. Returns null
 * when no known manager is installed; the caller should fall back to Developer options.
 */
fun xposedManagerIntent(context: Context): Intent? {
    val packages = listOf(
        "org.lsposed.manager",
        "com.lsposed.manager",
        "de.robv.android.xposed.installer",
        "org.meowcat.edxposed.manager",
    )
    for (pkg in packages) {
        context.packageManager.getLaunchIntentForPackage(pkg)?.let { return it }
    }
    return null
}
