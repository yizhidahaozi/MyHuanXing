package com.myhuanxing.app.manager.ui.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myhuanxing.app.manager.App
import com.myhuanxing.app.manager.mock.RootModeHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State for the permission center. Every entry maps to one card on screen; [granted] values are
 * re-read from the system on each ON_RESUME so returning from a system settings page updates the
 * switch immediately.
 */
@Immutable
data class PermissionsUiState(
    val permissionsChecked: Boolean = false,
    /** Precise location (ACCESS_FINE_LOCATION). Kept as `hasPermissions` for compatibility. */
    val hasPermissions: Boolean = false,
    val permanentlyDenied: Boolean = false,
    val overlayGranted: Boolean = false,
    val notificationGranted: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val installUnknownAllowed: Boolean = false,
    val hasRoot: Boolean = false,
    val moduleActive: Boolean = false,
)

class PermissionsViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(PermissionsUiState())
    val uiState: StateFlow<PermissionsUiState> = _uiState.asStateFlow()

    /**
     * Reads the real state of every permission/switch the center shows.
     * `su` probing is the only slow call and [RootModeHelper.hasRoot] already offloads it to IO.
     */
    fun checkPermissions(context: Context) {
        viewModelScope.launch {
            val app = context.applicationContext
            val pkg = app.packageName
            val location = ContextCompat.checkSelfPermission(
                app, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val overlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(app)
            } else {
                true
            }
            val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    app, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                NotificationManagerCompat.from(app).areNotificationsEnabled()
            }
            val battery = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.isIgnoringBatteryOptimizations(pkg) ?: true
            } else {
                true
            }
            val install = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                app.packageManager.canRequestPackageInstalls()
            } else {
                true
            }
            val root = RootModeHelper.hasRoot()
            val module = App.service != null

            _uiState.update {
                it.copy(
                    permissionsChecked = true,
                    hasPermissions = location,
                    overlayGranted = overlay,
                    notificationGranted = notification,
                    batteryUnrestricted = battery,
                    installUnknownAllowed = install,
                    hasRoot = root,
                    moduleActive = module,
                )
            }
        }
    }

    /** Updates the location grant state after the system permission dialog returns. */
    fun updatePermissionsStatus(granted: Boolean) {
        _uiState.update { it.copy(hasPermissions = granted) }
    }

    /** Records whether the location dialog should still show a rationale. */
    fun checkIfPermanentlyDenied(activity: Activity) {
        val shouldShowRationale = activity.shouldShowRequestPermissionRationale(
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        _uiState.update { it.copy(permanentlyDenied = !shouldShowRationale) }
    }
}
