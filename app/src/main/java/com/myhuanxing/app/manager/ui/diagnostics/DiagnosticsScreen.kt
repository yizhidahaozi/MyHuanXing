package com.myhuanxing.app.manager.ui.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.myhuanxing.app.R
import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.manager.log.RunLog
import com.myhuanxing.app.manager.ui.navigation.Screen
import com.myhuanxing.app.manager.ui.theme.WarningContainerDark
import com.myhuanxing.app.manager.ui.theme.WarningContainerLight
import com.myhuanxing.app.manager.ui.theme.WarningDark
import com.myhuanxing.app.manager.ui.theme.WarningLight
import com.myhuanxing.app.manager.ui.theme.brandGradient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diagnostics screen entry point. Reports the on-device spoofing chain at a glance so a user can
 * answer "is it actually working, and if not, why?" without guessing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(
    navController: NavController,
    viewModel: DiagnosticsViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.refresh(context) }

    // Launch an external system/3rd-party intent, tolerating devices where the page is absent.
    val openExternal: (Intent) -> Unit = { intent ->
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    val openFallback: (Intent, Intent) -> Unit = { primary, fallback ->
        runCatching { context.startActivity(primary.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { context.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    val goTo: (String) -> Unit = { route -> navController.navigate(route) }

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.brandGradient(),
                title = { Text(stringResource(R.string.screen_diagnostics)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh(context) }) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.diag_refresh))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OverallStatusCard(state)

            SectionLabel(stringResource(R.string.diag_section_status))
            StatusCard(buildList {
                if (state.isDeveloperMode) {
                    add(DiagnosticItem(
                        stringResource(R.string.diag_mock_appop),
                        stringResource(if (state.mockLocationGranted) R.string.diag_granted else R.string.diag_missing),
                        if (state.mockLocationGranted) DiagnosticItem.Status.OK else DiagnosticItem.Status.OFF,
                        action = { openExternal(developerOptionsIntent()) }
                    ))
                } else {
                    add(DiagnosticItem(
                        stringResource(R.string.diag_module),
                        stringResource(if (state.moduleActive) R.string.diag_on else R.string.diag_off),
                        if (state.moduleActive) DiagnosticItem.Status.OK else DiagnosticItem.Status.OFF,
                        action = {
                            xposedManagerIntent(context)?.let(openExternal)
                                ?: openExternal(developerOptionsIntent())
                        }
                    ))
                }
                add(DiagnosticItem(
                    stringResource(R.string.diag_permission_location),
                    stringResource(if (state.locationGranted) R.string.diag_granted else R.string.diag_missing),
                    if (state.locationGranted) DiagnosticItem.Status.OK else DiagnosticItem.Status.OFF,
                    action = { openExternal(appDetailsIntent(context)) }
                ))
                add(DiagnosticItem(
                    stringResource(R.string.diag_overlay),
                    stringResource(if (state.overlayGranted) R.string.diag_granted else R.string.diag_missing),
                    if (state.overlayGranted) DiagnosticItem.Status.OK else DiagnosticItem.Status.WARN,
                    action = { openExternal(overlaySettingsIntent(context)) }
                ))
                add(DiagnosticItem(
                    stringResource(R.string.diag_notification),
                    stringResource(if (state.notificationGranted) R.string.diag_granted else R.string.diag_missing),
                    if (state.notificationGranted) DiagnosticItem.Status.OK else DiagnosticItem.Status.WARN,
                    action = { openFallback(notificationSettingsIntent(context), appDetailsIntent(context)) }
                ))
                add(DiagnosticItem(
                    stringResource(R.string.diag_battery),
                    stringResource(if (state.batteryUnrestricted) R.string.diag_unrestricted else R.string.diag_restricted),
                    if (state.batteryUnrestricted) DiagnosticItem.Status.OK else DiagnosticItem.Status.WARN,
                    action = { openFallback(batteryOptimizationIntent(context), appDetailsIntent(context)) }
                ))
            })

            SectionLabel(stringResource(R.string.diag_section_location))
            StatusCard(listOf(
                DiagnosticItem(
                    stringResource(R.string.diag_target_point),
                    state.point?.let { String.format(Locale.US, "%.5f, %.5f", it.latitude, it.longitude) }
                        ?: stringResource(R.string.diag_none),
                    if (state.point != null) DiagnosticItem.Status.OK else DiagnosticItem.Status.WARN,
                    action = { goTo(Screen.Map.route) }
                ),
                DiagnosticItem(
                    stringResource(R.string.diag_tile_datum),
                    state.tileDatum.name,
                    DiagnosticItem.Status.INFO,
                    action = { goTo(Screen.Settings.route) }
                ),
                DiagnosticItem(
                    stringResource(R.string.diag_inject_datum),
                    state.injectionTarget.name,
                    if (state.datumHealthy) DiagnosticItem.Status.OK else DiagnosticItem.Status.WARN,
                    action = { goTo(Screen.Settings.route) }
                ),
                DiagnosticItem(
                    stringResource(R.string.diag_coordinate_mode),
                    state.coordinateTag,
                    DiagnosticItem.Status.INFO,
                    action = { goTo(Screen.Settings.route) }
                ),
                DiagnosticItem(
                    stringResource(R.string.diag_running),
                    stringResource(if (state.running) R.string.diag_yes else R.string.diag_no),
                    if (state.running) DiagnosticItem.Status.OK else DiagnosticItem.Status.INFO,
                    action = { goTo(Screen.Map.route) }
                ),
            ))

            SectionLabel(stringResource(R.string.diag_section_quality))
            QualityCard(state, onOpenSettings = { goTo(Screen.Settings.route) })

            SectionLabel(stringResource(R.string.diag_section_config))
            StatusCard(buildList {
                add(DiagnosticItem(
                    stringResource(R.string.diag_runtime_mode),
                    runtimeModeLabel(state.runtimeMode),
                    DiagnosticItem.Status.INFO,
                    action = { goTo(Screen.Modes.route) }
                ))
                if (!state.isDeveloperMode) {
                    add(DiagnosticItem(
                        stringResource(R.string.diag_scope_count),
                        state.scopeCount.toString(),
                        if (state.scopeCount > 0) DiagnosticItem.Status.OK else DiagnosticItem.Status.WARN,
                        action = { goTo(Screen.TargetApps.route) }
                    ))
                }
                add(DiagnosticItem(
                    stringResource(R.string.diag_map_source),
                    state.mapSource,
                    DiagnosticItem.Status.INFO,
                    action = { goTo(Screen.Settings.route) }
                ))
                add(DiagnosticItem(
                    stringResource(R.string.diag_system_hooks),
                    stringResource(if (state.systemHooks) R.string.diag_on else R.string.diag_off),
                    if (state.systemHooks) DiagnosticItem.Status.OK else DiagnosticItem.Status.INFO,
                    action = { goTo(Screen.Settings.route) }
                ))
                add(DiagnosticItem(
                    stringResource(R.string.diag_amap_key),
                    stringResource(if (state.amapKeyConfigured) R.string.diag_configured else R.string.diag_not_configured),
                    if (state.amapKeyConfigured) DiagnosticItem.Status.OK else DiagnosticItem.Status.INFO,
                    action = { goTo(Screen.Settings.route) }
                ))
            })

            SectionLabel(stringResource(R.string.diag_section_device))
            StatusCard(listOf(
                DiagnosticItem(stringResource(R.string.diag_device), state.device, DiagnosticItem.Status.INFO),
                DiagnosticItem(
                    stringResource(R.string.diag_android),
                    "${state.androidVersion} (API ${state.sdk})",
                    DiagnosticItem.Status.INFO
                ),
                DiagnosticItem(stringResource(R.string.diag_app_version), state.appVersion, DiagnosticItem.Status.INFO),
            ))

            SectionLabel(stringResource(R.string.diag_section_tips))
            TipsCard(state, context)

            CompatibilityCard(goTo = goTo)

            SectionLabel(stringResource(R.string.diag_log_title))
            RunLogCard(context)

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

/**
 * Location-quality self-check: shows the metadata fields an app could inspect to flag a mock
 * fix. The realism tier is derived from how many of these are populated; a note explains that
 * none of them change the actual coordinates.
 */
@Composable
private fun QualityCard(state: DiagnosticsUiState, onOpenSettings: () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scoreContainer = when (state.realismTier) {
        2 -> MaterialTheme.colorScheme.primaryContainer
        1 -> if (dark) WarningContainerDark else WarningContainerLight
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val scoreContent = when (state.realismTier) {
        2 -> MaterialTheme.colorScheme.onPrimaryContainer
        1 -> if (dark) WarningDark else WarningLight
        else -> MaterialTheme.colorScheme.onErrorContainer
    }
    val scoreText = stringResource(
        when (state.realismTier) {
            2 -> R.string.diag_quality_score_good
            1 -> R.string.diag_quality_score_mid
            else -> R.string.diag_quality_score_low
        }
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = scoreContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${state.realismSignals}/7",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = scoreContent
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = stringResource(R.string.diag_quality_score),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = scoreContent
                )
                Text(scoreText, style = MaterialTheme.typography.bodySmall, color = scoreContent)
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    @Composable fun setLabel(on: Boolean) = stringResource(if (on) R.string.diag_quality_set else R.string.diag_quality_unset)
    @Composable fun onLabel(on: Boolean) = stringResource(if (on) R.string.diag_quality_on else R.string.diag_quality_off)

    StatusCard(listOf(
        DiagnosticItem(
            stringResource(R.string.diag_quality_accuracy), setLabel(state.useAccuracy),
            if (state.useAccuracy) DiagnosticItem.Status.OK else DiagnosticItem.Status.WARN,
            action = onOpenSettings
        ),
        DiagnosticItem(
            stringResource(R.string.diag_quality_vertical), setLabel(state.useVerticalAccuracy),
            if (state.useVerticalAccuracy) DiagnosticItem.Status.OK else DiagnosticItem.Status.WARN,
            action = onOpenSettings
        ),
        DiagnosticItem(
            stringResource(R.string.diag_quality_altitude), setLabel(state.useAltitude),
            if (state.useAltitude) DiagnosticItem.Status.OK else DiagnosticItem.Status.INFO,
            action = onOpenSettings
        ),
        DiagnosticItem(
            stringResource(R.string.diag_quality_speed), setLabel(state.useSpeedAccuracy),
            if (state.useSpeedAccuracy) DiagnosticItem.Status.OK else DiagnosticItem.Status.INFO,
            action = onOpenSettings
        ),
        DiagnosticItem(
            stringResource(R.string.diag_quality_jitter), onLabel(state.useRandomize),
            if (state.useRandomize) DiagnosticItem.Status.OK else DiagnosticItem.Status.INFO,
            action = onOpenSettings
        ),
        DiagnosticItem(
            stringResource(R.string.diag_quality_gnss), onLabel(state.gnssAvailable),
            if (state.gnssAvailable) DiagnosticItem.Status.OK else DiagnosticItem.Status.INFO,
            action = onOpenSettings
        ),
    ))

    Text(
        text = stringResource(R.string.diag_quality_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
    )
}

/** Overall pass/attention banner driven by the most important signals. */
@Composable
private fun OverallStatusCard(state: DiagnosticsUiState) {
    val ready = (if (state.isDeveloperMode) state.mockLocationGranted else state.moduleActive) &&
        state.locationGranted && state.point != null
    val container = if (ready) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.errorContainer
    val content = if (ready) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onErrorContainer
    val icon = if (ready) Icons.Default.CheckCircle else Icons.Default.WarningAmber

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(38.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = stringResource(if (ready) R.string.diag_ready_title else R.string.diag_attention_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = content
                )
                Text(
                    text = stringResource(if (ready) R.string.diag_ready_desc else R.string.diag_attention_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = content
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

/** Renders a group of label/value rows inside a flat tonal card. */
@Composable
private fun StatusCard(items: List<DiagnosticItem>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            items.forEachIndexed { index, item ->
                StatusRow(item)
                if (index != items.lastIndex) {
                    androidx.compose.material3.HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusRow(item: DiagnosticItem) {
    val (tint, icon) = when (item.status) {
        DiagnosticItem.Status.OK -> MaterialTheme.colorScheme.primary to Icons.Default.CheckCircle
        DiagnosticItem.Status.WARN -> (if (isSystemInDarkTheme()) WarningDark else WarningLight) to Icons.Default.WarningAmber
        DiagnosticItem.Status.OFF -> MaterialTheme.colorScheme.error to Icons.Default.ErrorOutline
        DiagnosticItem.Status.INFO -> MaterialTheme.colorScheme.onSurfaceVariant to Icons.Default.Info
    }
    val hasAction = item.action != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (hasAction) Modifier.clickable { item.action?.invoke() } else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = item.label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = item.value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = tint,
            textAlign = TextAlign.End
        )
        if (hasAction) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.diag_action_hint),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/** Context-aware troubleshooting hints. Only shows entries that actually apply. */
@Composable
private fun TipsCard(state: DiagnosticsUiState, context: android.content.Context) {
    val tips = mutableListOf<Pair<String, String>>()
    if (state.isDeveloperMode) {
        if (!state.mockLocationGranted) {
            tips += stringResource(R.string.tip_mock_appop_title) to stringResource(R.string.tip_mock_appop_body)
        }
    } else {
        if (!state.moduleActive) {
            tips += stringResource(R.string.tip_module_title) to stringResource(R.string.tip_module_body)
        }
        if (state.scopeCount == 0) {
            tips += stringResource(R.string.tip_scope_title) to stringResource(R.string.tip_scope_body)
        }
    }
    if (state.point == null) {
        tips += stringResource(R.string.tip_point_title) to stringResource(R.string.tip_point_body)
    }
    if (!state.datumHealthy) {
        tips += stringResource(R.string.tip_datum_title) to stringResource(R.string.tip_datum_body)
    }
    if (!state.batteryUnrestricted) {
        tips += stringResource(R.string.tip_battery_title) to stringResource(R.string.tip_battery_body)
    }
    if (!state.amapKeyConfigured) {
        tips += stringResource(R.string.tip_amap_title) to stringResource(R.string.tip_amap_body)
    }
    if (state.realismTier == 0) {
        tips += stringResource(R.string.tip_quality_title) to stringResource(R.string.tip_quality_body)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (tips.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.tip_all_good),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                tips.forEachIndexed { index, (title, body) ->
                    Row {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    (index + 1).toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (index != tips.lastIndex) Spacer(modifier = Modifier.height(12.dp))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.diag_open_developer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable {
                    runCatching {
                        context.startActivity(developerOptionsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            )
        }
    }
}

/**
 * Collapsible compatibility quick guide. Keeps the most common "which mode / which datum" answers
 * one tap away, without leaving the screen. Tapping a tip that maps to a setting navigates there.
 */
@Composable
private fun CompatibilityCard(goTo: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val entries = listOf(
        stringResource(R.string.diag_compat_general) to stringResource(R.string.diag_compat_general_body),
        stringResource(R.string.diag_compat_maps) to stringResource(R.string.diag_compat_maps_body),
        stringResource(R.string.diag_compat_gms) to stringResource(R.string.diag_compat_gms_body),
        stringResource(R.string.diag_compat_bounce) to stringResource(R.string.diag_compat_bounce_body),
        stringResource(R.string.diag_compat_limit) to stringResource(R.string.diag_compat_limit_body),
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.diag_compat_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        stringResource(R.string.diag_compat_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    entries.forEachIndexed { index, (title, body) ->
                        Row {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                modifier = Modifier.size(20.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        (index + 1).toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (index != entries.lastIndex) Spacer(modifier = Modifier.height(10.dp))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(
                            stringResource(R.string.screen_modes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { goTo(Screen.Modes.route) },
                        )
                        Text(
                            stringResource(R.string.screen_target_apps),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { goTo(Screen.TargetApps.route) },
                        )
                        Text(
                            stringResource(R.string.screen_settings),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { goTo(Screen.Settings.route) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Optional local run log. Toggle controls whether new events are written; the log itself is
 * plain on-device text that can be inspected, selected, copied, exported to a user-chosen file
 * and cleared here. Nothing leaves the device unless the user explicitly copies or exports it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RunLogCard(context: Context) {
    var enabled by remember { mutableStateOf(RunLog.isEnabled()) }
    var expanded by remember { mutableStateOf(false) }
    var logText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun refreshText() { logText = RunLog.readAll() }
    LaunchedEffect(Unit) { refreshText() }

    fun copyLog() {
        val text = RunLog.readAll()
        logText = text
        if (text.isBlank()) {
            Toast.makeText(context, R.string.diag_log_copy_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null) {
            Toast.makeText(context, R.string.diag_log_copy_failed, Toast.LENGTH_SHORT).show()
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("run_log", text))
        Toast.makeText(context, R.string.diag_log_copied, Toast.LENGTH_SHORT).show()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            val text = RunLog.readAll()
            logText = text
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(text.toByteArray(Charsets.UTF_8))
                        } ?: error("No output stream for $uri")
                    }.isSuccess
                }
                Toast.makeText(
                    context,
                    if (ok) R.string.diag_log_exported else R.string.diag_log_export_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun exportLog() {
        val text = RunLog.readAll()
        logText = text
        if (text.isBlank()) {
            Toast.makeText(context, R.string.diag_log_export_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        exportLauncher.launch("myhuanxing-log-$stamp.txt")
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.diag_log_enable),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        stringResource(R.string.diag_log_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = { value ->
                        enabled = value
                        RunLog.setEnabled(value)
                        refreshText()
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    stringResource(R.string.diag_log_view),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable {
                        refreshText()
                        expanded = !expanded
                    },
                )
                Text(
                    stringResource(R.string.diag_log_copy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { copyLog() },
                )
                Text(
                    stringResource(R.string.diag_log_export),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { exportLog() },
                )
                Text(
                    stringResource(R.string.diag_log_clear),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable {
                        RunLog.clear()
                        refreshText()
                        Toast.makeText(context, R.string.diag_log_cleared, Toast.LENGTH_SHORT).show()
                    },
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Text(
                        stringResource(R.string.diag_log_privacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        SelectionContainer {
                            Text(
                                text = logText.ifBlank { stringResource(R.string.diag_log_empty) },
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
