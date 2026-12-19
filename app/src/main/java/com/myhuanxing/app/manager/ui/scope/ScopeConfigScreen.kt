package com.myhuanxing.app.manager.ui.scope

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import com.myhuanxing.app.R
import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.DEFAULT_COORDINATE_SYSTEM
import com.myhuanxing.app.data.DEFAULT_INJECTION_MODE
import com.myhuanxing.app.data.GpsNoise
import com.myhuanxing.app.data.INJECTION_CLASSIC
import com.myhuanxing.app.data.INJECTION_FAST
import com.myhuanxing.app.data.INJECTION_TWO_STAGE
import com.myhuanxing.app.data.ScopeProfile
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.ui.theme.brandGradient

/**
 * Per-app LSPosed scope configuration.
 *
 * The scope itself is still managed on the Target Apps screen; this screen only assigns
 * per-package overrides (coordinate system, randomize flag) and the hook-install timing.
 * Everything is stored in the LSPosed remote preference group so hooks in each scoped
 * process read their own profile. No account, activation or subscription is involved.
 */
@Composable
fun ScopeConfigScreen(navController: NavController) {
    val context = LocalContext.current
    val repository = remember { PreferencesRepository(context) }
    val scope = rememberCoroutineScope()

    val targets by repository.getTargetAppsFlow().collectAsState(initial = emptySet())
    val profiles by repository.getScopeProfilesFlow().collectAsState(initial = emptyMap())
    val globalCoordinate by repository.getCoordinateSystemFlow()
        .collectAsState(initial = DEFAULT_COORDINATE_SYSTEM)
    val injection by repository.getInjectionModeFlow().collectAsState(initial = DEFAULT_INJECTION_MODE)

    val followGlobal = stringResource(R.string.scope_follow_global)
    val coordinateOptions = listOf(
        null to stringResource(R.string.scope_coordinate_follow, CoordinateSystem.fromTag(globalCoordinate).tag),
        CoordinateSystem.WGS84.tag to stringResource(R.string.mode_coordinate_wgs84),
        CoordinateSystem.GCJ02.tag to stringResource(R.string.mode_coordinate_gcj02),
        CoordinateSystem.BD09.tag to stringResource(R.string.mode_coordinate_bd09),
    )
    val randomizeOptions = listOf(
        null to followGlobal,
        true to stringResource(R.string.scope_randomize_on),
        false to stringResource(R.string.scope_randomize_off),
    )
    val noiseOptions = listOf(
        null to followGlobal,
        GpsNoise.OFF.tag to stringResource(R.string.gps_noise_off),
        GpsNoise.LOW.tag to stringResource(R.string.gps_noise_low),
        GpsNoise.NORMAL.tag to stringResource(R.string.gps_noise_normal),
        GpsNoise.HIGH.tag to stringResource(R.string.gps_noise_high),
    )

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
                text = stringResource(R.string.screen_scope_config),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.weight(1f),
            )
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.scope_banner_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.scope_banner_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        SectionTitle(stringResource(R.string.scope_section_injection))
        InjectionOption(
            value = INJECTION_FAST,
            titleRes = R.string.scope_injection_fast,
            descriptionRes = R.string.scope_injection_fast_desc,
            selected = injection,
            recommended = true,
        ) { scope.launch { repository.saveInjectionMode(it) } }
        InjectionOption(
            value = INJECTION_TWO_STAGE,
            titleRes = R.string.scope_injection_two_stage,
            descriptionRes = R.string.scope_injection_two_stage_desc,
            selected = injection,
        ) { scope.launch { repository.saveInjectionMode(it) } }
        InjectionOption(
            value = INJECTION_CLASSIC,
            titleRes = R.string.scope_injection_classic,
            descriptionRes = R.string.scope_injection_classic_desc,
            selected = injection,
        ) { scope.launch { repository.saveInjectionMode(it) } }
        Hint(stringResource(R.string.scope_injection_note))

        SectionTitle(stringResource(R.string.scope_section_apps))
        Hint(stringResource(R.string.scope_apps_desc))
        if (targets.isEmpty()) {
            Hint(stringResource(R.string.scope_apps_empty))
        } else {
            targets.sorted().forEach { pkg ->
                AppProfileCard(
                    packageName = pkg,
                    profile = profiles[pkg],
                    coordinateOptions = coordinateOptions,
                    randomizeOptions = randomizeOptions,
                    noiseOptions = noiseOptions,
                    onCoordinate = { tag ->
                        scope.launch {
                            val updated = (profiles[pkg] ?: ScopeProfile()).copy(coordinateSystem = tag)
                            repository.saveScopeProfile(pkg, updated.takeUnless { it.isEmpty() })
                        }
                    },
                    onRandomize = { value ->
                        scope.launch {
                            val updated = (profiles[pkg] ?: ScopeProfile()).copy(useRandomize = value)
                            repository.saveScopeProfile(pkg, updated.takeUnless { it.isEmpty() })
                        }
                    },
                    onNoise = { tag ->
                        scope.launch {
                            val updated = (profiles[pkg] ?: ScopeProfile()).copy(gpsNoise = tag)
                            repository.saveScopeProfile(pkg, updated.takeUnless { it.isEmpty() })
                        }
                    },
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** A profile with no overrides behaves exactly like the global setting, so it can be dropped. */
private fun ScopeProfile.isEmpty(): Boolean =
    coordinateSystem == null && useRandomize == null && randomizeRadius == null && gpsNoise == null

@Suppress("DEPRECATION")
@Composable
private fun AppProfileCard(
    packageName: String,
    profile: ScopeProfile?,
    coordinateOptions: List<Pair<String?, String>>,
    randomizeOptions: List<Pair<Boolean?, String>>,
    noiseOptions: List<Pair<String?, String>>,
    onCoordinate: (String?) -> Unit,
    onRandomize: (Boolean?) -> Unit,
    onNoise: (String?) -> Unit,
) {
    val context = LocalContext.current
    val label = remember(packageName) {
        runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(
                packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.scope_coordinate_label),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                OptionMenu(
                    options = coordinateOptions,
                    selectedLabel = coordinateOptions.firstOrNull { it.first == profile?.coordinateSystem }?.second
                        ?: coordinateOptions.first().second,
                    onSelect = onCoordinate,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.scope_randomize_label),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                OptionMenu(
                    options = randomizeOptions,
                    selectedLabel = randomizeOptions.firstOrNull { it.first == profile?.useRandomize }?.second
                        ?: randomizeOptions.first().second,
                    onSelect = onRandomize,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.scope_noise_label),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                OptionMenu(
                    options = noiseOptions,
                    selectedLabel = noiseOptions.firstOrNull { it.first == profile?.gpsNoise }?.second
                        ?: noiseOptions.first().second,
                    onSelect = onNoise,
                )
            }
        }
    }
}

@Composable
private fun <T> OptionMenu(
    options: List<Pair<T, String>>,
    selectedLabel: String,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) { Text(selectedLabel) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}

@Composable
private fun InjectionOption(
    value: String,
    titleRes: Int,
    descriptionRes: Int,
    selected: String,
    recommended: Boolean = false,
    onSelect: (String) -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected == value, onClick = { onSelect(value) }),
        colors = CardDefaults.cardColors(
            containerColor = if (selected == value) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            RadioButton(selected = selected == value, onClick = { onSelect(value) })
            Column(modifier = Modifier.padding(start = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(titleRes), style = MaterialTheme.typography.titleSmall)
                    if (recommended) {
                        Text(
                            text = stringResource(R.string.scope_injection_recommended),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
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
private fun SectionTitle(text: String) {
    Spacer(modifier = Modifier.height(4.dp))
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
