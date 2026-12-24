package com.myhuanxing.app.manager.ui.scenes

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.myhuanxing.app.R
import com.myhuanxing.app.data.Scene
import com.myhuanxing.app.data.SceneValues
import com.myhuanxing.app.data.Scenes
import com.myhuanxing.app.data.model.JoystickMode
import com.myhuanxing.app.data.model.JoystickPreset
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.mock.SpoofEngine
import com.myhuanxing.app.manager.ui.theme.SignalSoft
import com.myhuanxing.app.manager.ui.theme.brandGradient
import com.myhuanxing.app.manager.ui.theme.glassSurface
import kotlinx.coroutines.launch

/**
 * Scene presets screen: a handful of one-tap configurations for the most common ways people use
 * a location simulator. A scene is a pure bundle of existing settings; it never touches the
 * active marker and never starts playback. The active scene is derived from the current values so
 * manual edits elsewhere correctly show "Custom".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScenesScreen(navController: NavController) {
    val context = LocalContext.current
    val repository = remember { PreferencesRepository(context) }
    val scope = rememberCoroutineScope()

    var activeScene by remember { mutableStateOf(Scenes.detect(repository.currentSceneValues())) }
    var applying by remember { mutableStateOf<Scene?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.brandGradient(),
                title = { Text(stringResource(R.string.screen_scenes)) },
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
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val appliedMsg = stringResource(R.string.scene_toast_applied)
            fun apply(scene: Scene, values: SceneValues, label: String) {
                scope.launch {
                    applying = scene
                    // A scene that changes the runtime mode also changes the injection path, so
                    // stop any in-flight spoof and reset isPlaying first — otherwise switching
                    // to/from the test-provider scene leaves a stale isPlaying or double-injects.
                    if (values.runtimeMode != repository.getRuntimeMode()) {
                        SpoofEngine.stop(context)
                        repository.saveIsPlaying(false)
                    }
                    repository.applyScene(values)
                    activeScene = Scenes.detect(repository.currentSceneValues())
                    applying = null
                    Toast.makeText(context, appliedMsg.format(label), Toast.LENGTH_SHORT).show()
                }
            }

            IntroCard()
            Scenes.ALL.forEach { (scene, values) ->
                val label = sceneLabel(scene)
                SceneCard(
                    scene = scene,
                    values = values,
                    title = label,
                    description = sceneDescription(scene),
                    icon = sceneIcon(scene),
                    isCurrent = activeScene == scene,
                    isApplying = applying == scene,
                    onApply = { apply(scene, values, label) },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun IntroCard() {
    Card(
        modifier = Modifier.fillMaxWidth().glassSurface(radius = 20.dp, elevation = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                Icon(
                    Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(10.dp).size(22.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    stringResource(R.string.scenes_intro_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.scenes_intro_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun SceneCard(
    scene: Scene,
    values: SceneValues,
    title: String,
    description: String,
    icon: ImageVector,
    isCurrent: Boolean,
    isApplying: Boolean,
    onApply: () -> Unit,
) {
    val container by animateColorAsState(
        targetValue = if (isCurrent) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
        label = "sceneCardContainer"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isCurrent) SignalSoft else MaterialTheme.colorScheme.outlineVariant,
        label = "sceneCardBorder"
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isApplying, onClick = onApply),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = container),
        border = BorderStroke(if (isCurrent) 2.dp else 1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = if (isCurrent) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(12.dp).size(24.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        modeLabel(values.runtimeMode),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (isCurrent) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = stringResource(R.string.scene_current),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(6.dp).size(16.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailChip(stringResource(R.string.scene_detail_quality) + " · " + qualityLabel(values.quality))
                DetailChip(stringResource(R.string.scene_detail_motion) + " · " + motionLabel(values))
            }

            Spacer(Modifier.height(12.dp))
            if (isCurrent) {
                OutlinedButton(
                    onClick = onApply,
                    enabled = !isApplying,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.scene_applied))
                }
            } else {
                Button(
                    onClick = onApply,
                    enabled = !isApplying,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(stringResource(R.string.scene_apply))
                }
            }
        }
    }
}

@Composable
private fun DetailChip(text: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun sceneLabel(scene: Scene): String = when (scene) {
    Scene.COMMUTE -> stringResource(R.string.scene_commute)
    Scene.OUTDOOR -> stringResource(R.string.scene_outdoor)
    Scene.DRIVING -> stringResource(R.string.scene_driving)
    Scene.COMPATIBILITY -> stringResource(R.string.scene_compatibility)
    Scene.CUSTOM -> stringResource(R.string.scene_custom)
}

@Composable
private fun sceneDescription(scene: Scene): String = when (scene) {
    Scene.COMMUTE -> stringResource(R.string.scene_commute_desc)
    Scene.OUTDOOR -> stringResource(R.string.scene_outdoor_desc)
    Scene.DRIVING -> stringResource(R.string.scene_driving_desc)
    Scene.COMPATIBILITY -> stringResource(R.string.scene_compatibility_desc)
    Scene.CUSTOM -> ""
}

@Composable
private fun sceneIcon(scene: Scene): ImageVector = when (scene) {
    Scene.COMMUTE -> Icons.Default.DirectionsWalk
    Scene.OUTDOOR -> Icons.Default.FitnessCenter
    Scene.DRIVING -> Icons.Default.DirectionsCar
    Scene.COMPATIBILITY -> Icons.Default.VerifiedUser
    Scene.CUSTOM -> Icons.Default.VerifiedUser
}

@Composable
private fun modeLabel(mode: String): String = when (mode) {
    "XPOSED_HOOK" -> stringResource(R.string.mode_xposed_title)
    "SYSTEM_HOOK" -> stringResource(R.string.mode_system_title)
    "MOCK_PROVIDER" -> stringResource(R.string.mode_mock_provider_title)
    else -> mode
}

@Composable
private fun qualityLabel(preset: com.myhuanxing.app.data.QualityPreset): String = when (preset) {
    com.myhuanxing.app.data.QualityPreset.ECO -> stringResource(R.string.setting_quality_eco)
    com.myhuanxing.app.data.QualityPreset.BALANCED -> stringResource(R.string.setting_quality_balanced)
    com.myhuanxing.app.data.QualityPreset.REALISTIC -> stringResource(R.string.setting_quality_realistic)
    com.myhuanxing.app.data.QualityPreset.CUSTOM -> stringResource(R.string.scene_custom)
}

@Composable
private fun motionLabel(values: SceneValues): String {
    val preset = when (values.joystickPreset) {
        JoystickPreset.WALK -> stringResource(R.string.setting_joystick_walk_label)
        JoystickPreset.RUN -> stringResource(R.string.setting_joystick_run_label)
        JoystickPreset.BIKE -> stringResource(R.string.setting_joystick_bike_label)
        JoystickPreset.DRIVE -> stringResource(R.string.setting_joystick_drive_label)
    }
    val kind = if (values.joystickMode == JoystickMode.CONSTANT)
        stringResource(R.string.setting_joystick_constant_mode_title)
    else stringResource(R.string.setting_joystick_dynamic_mode_title)
    return "$preset · $kind"
}
