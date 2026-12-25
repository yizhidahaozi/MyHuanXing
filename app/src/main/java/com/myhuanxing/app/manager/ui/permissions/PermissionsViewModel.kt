package com.myhuanxing.app.manager.ui.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myhuanxing.app.data.MODE_MOCK_PROVIDER
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.App
import com.myhuanxing.app.manager.mock.RootModeHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State for the permission center. Every entry maps to one card on screen; the granted values are
 * re-read from the system on each ON_RESUME so returning from a system settings page updates the
 * status text immediately. Android forbids an app from granting/revoking its own system
 * permissions, so the cards are status displays that jump to the matching system setting — never
 * pretend to be interactive switches.
 */
@Immutable
data class PermissionsUiState(
    val permissionsChecked: Boolean = false,
    /** Precise location (ACCESS_FINE_LOCATION). Kept as `hasPermissions` for compatibility. */
    val hasPermissions: Boolean = false,
    val permanentlyDenied: Boolean = false,
    val overlayGranted: Boolean = false,
    val notificationGranted: Boolean = false,
    val hasRoot: Boolean = false,
    val moduleActive: Boolean = false,
    /** Developer mode needs neither root nor LSPosed; hide those irrelevant cards. */
    val isDeveloperMode: Boolean = false,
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
            val developerMode = PreferencesRepository(app).getRuntimeMode() == MODE_MOCK_PROVIDER
            // Developer mode needs neither root nor LSPosed; probing `su` there can trigger a
            // root-manager prompt on every visit for no benefit.
            val root = if (developerMode) false else RootModeHelper.hasRoot()
            val module = App.service != null

            _uiState.update {
                it.copy(
                    permissionsChecked = true,
                    hasPermissions = location,
                    overlayGranted = overlay,
                    notificationGranted = notification,
                    hasRoot = root,
                    moduleActive = module,
                    isDeveloperMode = developerMode,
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
