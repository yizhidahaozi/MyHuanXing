package com.myhuanxing.app.manager.ui.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.mock.RootModeHelper
import com.myhuanxing.app.manager.ui.diagnostics.appDetailsIntent
import com.myhuanxing.app.manager.ui.diagnostics.developerOptionsIntent
import com.myhuanxing.app.manager.ui.diagnostics.notificationSettingsIntent
import com.myhuanxing.app.manager.ui.diagnostics.overlaySettingsIntent
import com.myhuanxing.app.manager.ui.diagnostics.xposedManagerIntent
import com.myhuanxing.app.manager.ui.navigation.Screen
import com.myhuanxing.app.manager.ui.theme.brandGradient

/**
 * Permission center. Every permission is one tappable card showing a plain "set / not set" status,
 * mirroring the system settings style: tap a card to open the exact system screen for that
 * permission. There is no fake switch — Android does not let an app grant or revoke its own
 * system permissions, so a switch could not actually change anything.
 *
 * When launched as the startup gate ([gate] = true) this is a one-time first-run step: tapping
 * "Enter app" marks it done so later cold starts go straight to the map. When opened from the
 * drawer ([gate] = false) it stays put so the user can review permissions at any time.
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
    val repository = remember(context) { PreferencesRepository(context.applicationContext) }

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

                // Root and LSPosed are only needed by Hook / System modes. Developer mode is
                // root-free, so those two cards are omitted there instead of showing two
                // "not set" warnings for things the active mode never uses.
                if (!uiState.isDeveloperMode) {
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
                } else {
                    Text(
                        text = stringResource(R.string.perm_dev_mode_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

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
                            // First-run onboarding is complete: remember it so later cold
                            // starts skip this page and land on the map directly.
                            repository.markPermissionsGateDone()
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
            // Plain status text, not a switch: Android forbids an app from toggling its own
            // system permissions, so a switch would be a lie. The whole card is the click
            // target and jumps to the system setting where the user can actually change it.
            StatusLabel(granted = granted)
        }
    }
}

/** Read-only "set / not set" tag. Never consumes the parent card's click. */
@Composable
private fun StatusLabel(granted: Boolean) {
    val (label, color) = if (granted) {
        stringResource(R.string.perm_status_set) to MaterialTheme.colorScheme.primary
    } else {
        stringResource(R.string.perm_status_not_set) to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
}
