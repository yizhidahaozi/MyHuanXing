package com.myhuanxing.app.manager.ui.mode

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import com.myhuanxing.app.R
import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.DEFAULT_COORDINATE_SYSTEM
import com.myhuanxing.app.data.DEFAULT_RUNTIME_MODE
import com.myhuanxing.app.data.MODE_MOCK_PROVIDER
import com.myhuanxing.app.data.MODE_SYSTEM_HOOK
import com.myhuanxing.app.data.MODE_XPOSED_HOOK
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.App
import com.myhuanxing.app.manager.mock.MockProviderEngine
import com.myhuanxing.app.manager.mock.SpoofEngine
import com.myhuanxing.app.manager.ui.navigation.Screen
import com.myhuanxing.app.manager.ui.theme.brandGradient

/**
 * MyHuanXing runtime-mode screen.
 *
 * Exposes the three mutually exclusive working modes, the coordinate system used when
 * building spoofed locations, the opt-in mock-location mask, and the root-free
 * test-provider controls. Everything here is local/on-device: no account, no login,
 * no activation, no subscription, no entitlement check, no remote licence server.
 */
@Composable
fun ModeScreen(navController: NavController) {
    val context = LocalContext.current
    val repository = remember { PreferencesRepository(context) }
    val scope = rememberCoroutineScope()

    val mode by repository.getRuntimeModeFlow().collectAsState(initial = DEFAULT_RUNTIME_MODE)
    val coordinateTag by repository.getCoordinateSystemFlow().collectAsState(initial = DEFAULT_COORDINATE_SYSTEM)
    // Live status for the overview card — reads the same on-device sources as Diagnostics.
    val serviceState by App.serviceState.collectAsState()
    val scopeApps by repository.getTargetAppsFlow().collectAsState(initial = emptySet())
    val point by repository.getLastClickedLocationFlow().collectAsState(initial = null)
    val moduleActive = serviceState != null
    val scopeCount = scopeApps.size
    val hasPoint = point != null

    var status by remember { mutableStateOf("") }
    var mockRunning by remember { mutableStateOf(MockProviderEngine.isRunning()) }

    // Developer-mode readiness is the two things it actually needs (precise location +
    // mock-location app-op), not the LSPosed module or a target scope. Refresh on resume so
    // returning from developer options / app details updates the status card immediately.
    val lifecycleOwner = LocalLifecycleOwner.current
    var locationGranted by remember { mutableStateOf(hasFineLocation(context)) }
    var mockLocationGranted by remember {
        mutableStateOf(MockProviderEngine.isMockLocationGranted(context))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                locationGranted = hasFineLocation(context)
                mockLocationGranted = MockProviderEngine.isMockLocationGranted(context)
                mockRunning = MockProviderEngine.isRunning()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Switching modes changes the injection path, so any in-flight spoof must stop and the shared
    // isPlaying flag must be reset. Otherwise a running Developer-mode session leaves isPlaying=true
    // after the engine is stopped, and Hook mode would start injecting immediately without the user
    // pressing Start. See SpoofEngine / ModuleEntry.onSystemServerStarting.
    val selectMode: (String) -> Unit = { selected ->
        if (selected != mode) {
            scope.launch {
                SpoofEngine.stop(context)
                mockRunning = false
                repository.saveIsPlaying(false)
                repository.saveRuntimeMode(selected)
                repository.saveEnableSystemHooks(selected == MODE_SYSTEM_HOOK)
                status = context.getString(R.string.mode_selected_hint)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .brandGradient()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Text(
                text = stringResource(R.string.screen_modes),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.weight(1f),
            )
        }

        StatusOverviewCard(
            isDeveloperMode = SpoofEngine.usesTestProvider(mode),
            moduleActive = moduleActive,
            scopeCount = scopeCount,
            locationGranted = locationGranted,
            mockLocationGranted = mockLocationGranted,
            hasPoint = hasPoint,
            onOpenDiagnostics = { navController.navigate(Screen.Diagnostics.route) },
            onOpenScope = { navController.navigate(Screen.TargetApps.route) },
        )

        SectionTitle(stringResource(R.string.mode_section_mode))
        ModeOption(MODE_XPOSED_HOOK, R.string.mode_xposed_title, R.string.mode_xposed_desc,
            R.string.mode_badge_recommended, mode, enabled = true) {
            selectMode(it)
        }
        ModeOption(MODE_SYSTEM_HOOK, R.string.mode_system_title, R.string.mode_system_desc,
            R.string.mode_badge_advanced, mode, enabled = true) {
            selectMode(it)
        }
        ModeOption(MODE_MOCK_PROVIDER, R.string.mode_mock_provider_title, R.string.mode_mock_provider_desc,
            R.string.mode_badge_no_root, mode, enabled = true) {
            selectMode(it)
        }
        Hint(stringResource(R.string.mode_note_restart))

        SectionTitle(stringResource(R.string.mode_section_coordinate))
        Hint(stringResource(R.string.mode_coordinate_desc))
        CoordinateOption(CoordinateSystem.AUTO, R.string.mode_coordinate_auto, coordinateTag) {
            scope.launch { repository.saveCoordinateSystem(it.tag) }
        }
        CoordinateOption(CoordinateSystem.WGS84, R.string.mode_coordinate_wgs84, coordinateTag) {
            scope.launch { repository.saveCoordinateSystem(it.tag) }
        }
        CoordinateOption(CoordinateSystem.GCJ02, R.string.mode_coordinate_gcj02, coordinateTag) {
            scope.launch { repository.saveCoordinateSystem(it.tag) }
        }
        CoordinateOption(CoordinateSystem.BD09, R.string.mode_coordinate_bd09, coordinateTag) {
            scope.launch { repository.saveCoordinateSystem(it.tag) }
        }

        SectionTitle(stringResource(R.string.mode_section_start))
        if (SpoofEngine.usesTestProvider(mode)) {
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (MockProviderEngine.isRunning()) {
                        SpoofEngine.stop(context)
                        mockRunning = false
                        scope.launch { repository.saveIsPlaying(false) }
                        status = context.getString(R.string.spoof_stopped)
                    } else {
                        val point = repository.getLastClickedLocation()
                        if (point == null) {
                            status = context.getString(R.string.spoof_pick_point)
                        } else {
                            scope.launch {
                                val result = SpoofEngine.start(
                                    context, mode, point.latitude, point.longitude, repository
                                )
                                if (result.cancelled) {
                                    mockRunning = MockProviderEngine.isRunning()
                                    status = context.getString(R.string.spoof_stopped)
                                    return@launch
                                }
                                status = result.error ?: context.getString(R.string.spoof_started)
                                mockRunning = MockProviderEngine.isRunning()
                                if (result.error == null) repository.saveIsPlaying(true)
                            }
                        }
                    }
                },
            ) {
                Text(stringResource(if (mockRunning) R.string.mode_mock_stop else R.string.mode_mock_start))
            }
            Hint(stringResource(R.string.mode_mock_adb_hint))
        } else {
            Hint(stringResource(R.string.mode_hook_hint))
        }
        if (status.isNotEmpty()) {
            Text(text = status, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(modifier = Modifier.height(4.dp))
    Text(text = text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ModeOption(
    value: String,
    titleRes: Int,
    descriptionRes: Int,
    badgeRes: Int,
    selected: String,
    enabled: Boolean = true,
    onSelect: (String) -> Unit,
) {
    val isSelected = selected == value
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.55f)
            .selectable(enabled = enabled, selected = isSelected, onClick = { onSelect(value) }),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
        border = if (isSelected) androidx.compose.foundation.BorderStroke(
            2.dp, MaterialTheme.colorScheme.primary
        ) else null,
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Surface(
                shape = CircleShape,
                color = if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(22.dp),
            ) {
                if (isSelected) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(3.dp),
                    )
                }
            }
            Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(titleRes),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(
                        stringResource(badgeRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusOverviewCard(
    isDeveloperMode: Boolean,
    moduleActive: Boolean,
    scopeCount: Int,
    locationGranted: Boolean,
    mockLocationGranted: Boolean,
    hasPoint: Boolean,
    onOpenDiagnostics: () -> Unit,
    onOpenScope: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.mode_status_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenDiagnostics) {
                    Text(stringResource(R.string.mode_status_open_diag))
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (isDeveloperMode) {
                // Developer mode is root-free and has no LSPosed scope: showing "module not
                // ready / scope 0" here looked like a broken prerequisite for a mode that
                // explicitly does not need either.
                StatusItem(label = stringResource(R.string.mode_status_location), ready = locationGranted)
                StatusItem(label = stringResource(R.string.mode_status_mock_appop), ready = mockLocationGranted)
            } else {
                StatusItem(label = stringResource(R.string.mode_status_module), ready = moduleActive)
                StatusItem(label = stringResource(R.string.mode_status_scope), ready = scopeCount > 0, suffix = if (scopeCount > 0) "$scopeCount" else null)
            }
            StatusItem(label = stringResource(R.string.mode_status_point), ready = hasPoint)
        }
    }
}

@Composable
private fun StatusItem(label: String, ready: Boolean, suffix: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        Icon(
            if (ready) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            suffix ?: stringResource(if (ready) R.string.mode_status_on else R.string.mode_status_off),
            style = MaterialTheme.typography.labelMedium,
            color = color,
        )
    }
}

@Composable
private fun CoordinateOption(
    value: CoordinateSystem,
    titleRes: Int,
    selectedTag: String,
    onSelect: (CoordinateSystem) -> Unit,
) {
    val isSelected = selectedTag == value.tag
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = isSelected, onClick = { onSelect(value) })
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(20.dp),
        ) {
            if (isSelected) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(2.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(titleRes),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun hasFineLocation(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
