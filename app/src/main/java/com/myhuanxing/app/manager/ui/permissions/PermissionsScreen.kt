package com.myhuanxing.app.manager.ui.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.myhuanxing.app.BuildConfig
import com.myhuanxing.app.R
import com.myhuanxing.app.manager.mock.RootModeHelper
import com.myhuanxing.app.manager.ui.diagnostics.appDetailsIntent
import com.myhuanxing.app.manager.ui.diagnostics.batteryOptimizationIntent
import com.myhuanxing.app.manager.ui.diagnostics.developerOptionsIntent
import com.myhuanxing.app.manager.ui.diagnostics.notificationSettingsIntent
import com.myhuanxing.app.manager.ui.diagnostics.overlaySettingsIntent
import com.myhuanxing.app.manager.ui.diagnostics.xposedManagerIntent
import com.myhuanxing.app.manager.ui.navigation.Screen
import com.myhuanxing.app.manager.ui.theme.brandGradient

/**
 * Permission center. Every permission is one tappable card with a status switch, mirroring the
 * system settings style: tap a card and it opens the exact system screen for that permission.
 *
 * When launched as the startup gate ([gate] = true) it navigates to the map once location is
 * granted. When opened from the drawer ([gate] = false) it stays put so the user can review and
 * change permissions at any time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsScreen(
    navController: NavController,
    gate: Boolean = true,
    permissionsViewModel: PermissionsViewModel = viewModel(),
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val uiState by permissionsViewModel.uiState.collectAsStateWithLifecycle()

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            permissionsViewModel.updatePermissionsStatus(granted)
            if (!granted && activity != null) {
                permissionsViewModel.checkIfPermanentlyDenied(activity)
            }
        },
    )

    // Re-read real system state whenever the screen resumes (e.g. returning from a settings page).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionsViewModel.checkPermissions(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openPage: (Intent) -> Unit = { intent ->
        val result = runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        result.exceptionOrNull()?.let { error ->
            Toast.makeText(
                context,
                context.getString(R.string.perm_open_failed, error.message ?: error.toString()),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.brandGradient(),
                title = { Text(stringResource(R.string.screen_permissions)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                navigationIcon = {
                    if (!gate) {
                        IconButton(onClick = { navController.navigateUp() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_navigate_back),
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { permissionsViewModel.checkPermissions(context) }) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.diag_refresh),
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (!uiState.permissionsChecked) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppHeader()

                // Location: runtime dialog when askable, app details when permanently denied.
                PermissionToggleCard(
                    icon = Icons.Default.LocationOn,
                    title = stringResource(R.string.perm_location_title),
                    description = stringResource(R.string.perm_location_desc),
                    granted = uiState.hasPermissions,
                    onClick = {
                        if (uiState.permanentlyDenied || activity == null) {
                            openPage(appDetailsIntent(context))
                        } else {
                            locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                    },
                )

                PermissionToggleCard(
                    icon = Icons.Default.Layers,
                    title = stringResource(R.string.perm_overlay_title),
                    description = stringResource(R.string.perm_overlay_desc),
                    granted = uiState.overlayGranted,
                    onClick = { openPage(overlaySettingsIntent(context)) },
                )

                PermissionToggleCard(
                    icon = Icons.Default.Notifications,
                    title = stringResource(R.string.perm_notification_title),
                    description = stringResource(R.string.perm_notification_desc),
                    granted = uiState.notificationGranted,
                    onClick = { openPage(notificationSettingsIntent(context)) },
                )

                PermissionToggleCard(
                    icon = Icons.Default.BatterySaver,
                    title = stringResource(R.string.perm_battery_title),
                    description = stringResource(R.string.perm_battery_desc),
                    granted = uiState.batteryUnrestricted,
                    onClick = { openPage(batteryOptimizationIntent(context)) },
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PermissionToggleCard(
                        icon = Icons.Default.Download,
                        title = stringResource(R.string.perm_install_title),
                        description = stringResource(R.string.perm_install_desc),
                        granted = uiState.installUnknownAllowed,
                        onClick = {
                            openPage(
                                Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:${context.packageName}"),
                                )
                            )
                        },
                    )
                }

                PermissionToggleCard(
                    icon = Icons.Default.Security,
                    title = stringResource(R.string.perm_root_title),
                    description = stringResource(
                        if (uiState.hasRoot) R.string.perm_root_desc_on else R.string.perm_root_desc_off
                    ),
                    granted = uiState.hasRoot,
                    onClick = { openPage(RootModeHelper.rootManagerIntent(context)) },
                )

                PermissionToggleCard(
                    icon = Icons.Default.Extension,
                    title = stringResource(R.string.perm_module_title),
                    description = stringResource(
                        if (uiState.moduleActive) R.string.perm_module_desc_on else R.string.perm_module_desc_off
                    ),
                    granted = uiState.moduleActive,
                    onClick = {
                        openPage(xposedManagerIntent(context) ?: developerOptionsIntent())
                    },
                )

                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.perm_center_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                )

                if (gate) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        onClick = {
                            navController.navigate(Screen.Map.route) {
                                popUpTo(Screen.Permissions.route) { inclusive = true }
                            }
                        },
                    ) {
                        Text(stringResource(R.string.perm_enter_app))
                    }
                }
            }
        }
    }
}

/** App icon, name and version — the same header style as the system permission screen. */
@Composable
private fun AppHeader() {
    val context = LocalContext.current
    val appIcon = remember(context.packageName) {
        context.packageManager.getApplicationIcon(context.packageName)
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AsyncImage(
            model = appIcon,
            contentDescription = null,
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(20.dp)),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = BuildConfig.VERSION_NAME,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * One system-style permission row: icon, title, description and a read-only status switch.
 * The whole card is clickable and jumps to that permission's system screen.
 */
@Composable
private fun PermissionToggleCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(10.dp))
            // Status indicator only. Drawn manually (not a Switch) so it never consumes the
            // card's touch events — tapping anywhere on the card must open the system screen.
            StatusToggle(checked = granted)
        }
    }
}

/** Non-interactive switch drawn from boxes so it never swallows the parent card's click. */
@Composable
private fun StatusToggle(checked: Boolean) {
    val track = if (checked) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    val thumb = if (checked) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.surface
    Box(
        modifier = Modifier
            .size(width = 52.dp, height = 30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(track),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(thumb),
        )
    }
}
