package com.myhuanxing.app.manager.ui.mode

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import com.myhuanxing.app.R
import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.DEFAULT_COORDINATE_SYSTEM
import com.myhuanxing.app.data.DEFAULT_ENABLE_MOCK_LOCATION_MASK
import com.myhuanxing.app.data.DEFAULT_RUNTIME_MODE
import com.myhuanxing.app.data.MODE_MOCK_PROVIDER
import com.myhuanxing.app.data.MODE_ROOT
import com.myhuanxing.app.data.MODE_SYSTEM_HOOK
import com.myhuanxing.app.data.MODE_XPOSED_HOOK
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.mock.MockProviderEngine
import com.myhuanxing.app.manager.mock.RootModeHelper
import com.myhuanxing.app.manager.ui.navigation.Screen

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
    val maskEnabled by repository.getEnableMockLocationMaskFlow()
        .collectAsState(initial = DEFAULT_ENABLE_MOCK_LOCATION_MASK)

    var status by remember { mutableStateOf("") }
    var mockRunning by remember { mutableStateOf(MockProviderEngine.isRunning()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.screen_modes),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { navController.popBackStack() }) {
                Text(stringResource(R.string.cd_back))
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.mode_free_banner),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.mode_free_banner_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { navController.navigate(Screen.ScopeConfig.route) }) {
                Text(stringResource(R.string.mode_open_scope_config))
            }
        }

        SectionTitle(stringResource(R.string.mode_section_mode))
        ModeOption(MODE_XPOSED_HOOK, R.string.mode_xposed_title, R.string.mode_xposed_desc, mode) {
            scope.launch { repository.saveRuntimeMode(it) }
        }
        ModeOption(MODE_SYSTEM_HOOK, R.string.mode_system_title, R.string.mode_system_desc, mode) {
            scope.launch { repository.saveRuntimeMode(it) }
        }
        ModeOption(MODE_MOCK_PROVIDER, R.string.mode_mock_provider_title, R.string.mode_mock_provider_desc, mode) {
            scope.launch { repository.saveRuntimeMode(it) }
        }
        ModeOption(MODE_ROOT, R.string.mode_root_title, R.string.mode_root_desc, mode) {
            scope.launch { repository.saveRuntimeMode(it) }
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

        SectionTitle(stringResource(R.string.mode_mask_title))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.mode_mask_desc),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = maskEnabled, onCheckedChange = { enabled ->
                scope.launch { repository.saveEnableMockLocationMask(enabled) }
            })
        }

        SectionTitle(stringResource(R.string.mode_section_start))
        if (mode == MODE_MOCK_PROVIDER || mode == MODE_ROOT) {
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (MockProviderEngine.isRunning()) {
                        MockProviderEngine.stop(context)
                        mockRunning = false
                        status = context.getString(R.string.mode_mock_stop)
                    } else {
                        val point = repository.getLastClickedLocation()
                        if (point == null) {
                            status = context.getString(R.string.mode_status_no_point)
                        } else {
                            scope.launch {
                                if (mode == MODE_ROOT) {
                                    if (!RootModeHelper.hasRoot()) {
                                        status = context.getString(R.string.mode_root_no_root)
                                        return@launch
                                    }
                                    val grantError = RootModeHelper.grantMockLocationAppOp(context.packageName)
                                    if (grantError != null) {
                                        status = context.getString(R.string.mode_root_grant_failed, grantError)
                                        return@launch
                                    }
                                }
                                val error = MockProviderEngine.start(
                                    context,
                                    MockProviderEngine.Config(
                                        latitude = point.latitude,
                                        longitude = point.longitude,
                                    ),
                                )
                                mockRunning = MockProviderEngine.isRunning()
                                status = error ?: context.getString(
                                    if (mode == MODE_ROOT) R.string.mode_root_granted else R.string.mode_mock_running
                                )
                            }
                        }
                    }
                },
            ) {
                Text(stringResource(if (mockRunning) R.string.mode_mock_stop else R.string.mode_mock_start))
            }
            Hint(
                stringResource(
                    if (mode == MODE_ROOT) R.string.mode_root_hint else R.string.mode_mock_adb_hint
                )
            )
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
    selected: String,
    onSelect: (String) -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected == value, onClick = { onSelect(value) }),
        colors = CardDefaults.cardColors(
            containerColor = if (selected == value) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            RadioButton(selected = selected == value, onClick = { onSelect(value) })
            Column(modifier = Modifier.padding(start = 8.dp)) {
                Text(stringResource(titleRes), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CoordinateOption(
    value: CoordinateSystem,
    titleRes: Int,
    selectedTag: String,
    onSelect: (CoordinateSystem) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selectedTag == value.tag, onClick = { onSelect(value) })
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selectedTag == value.tag, onClick = { onSelect(value) })
        Text(stringResource(titleRes), style = MaterialTheme.typography.bodyLarge)
    }
}
