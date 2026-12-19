package com.myhuanxing.app.manager.joystick.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.myhuanxing.app.R
import com.myhuanxing.app.manager.joystick.displayKmh
import com.myhuanxing.app.manager.overlay.rememberOverlayDragModifier

/**
 * Root of the floating overlay: an expanded control panel or a collapsed bubble.
 *
 * @param speedMps Current speed; a lambda so only the speed readout recomposes on every tick.
 */
@Composable
fun JoystickOverlay(
    collapsed: Boolean,
    speedMps: () -> Float,
    onInput: (x: Float, y: Float) -> Unit,
    onRelease: () -> Unit,
    onCollapsedChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    if (collapsed) {
        CollapsedBubble(onExpand = { onCollapsedChange(false) }, onDrag = onDrag, onDragEnd = onDragEnd)
    } else {
        ExpandedPanel(
            speedMps = speedMps,
            onInput = onInput,
            onRelease = onRelease,
            onCollapse = {
                onRelease()
                onCollapsedChange(true)
            },
            onClose = onClose,
            onDrag = onDrag,
            onDragEnd = onDragEnd,
        )
    }
}

@Composable
private fun ExpandedPanel(
    speedMps: () -> Float,
    onInput: (x: Float, y: Float) -> Unit,
    onRelease: () -> Unit,
    onCollapse: () -> Unit,
    onClose: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.width(232.dp).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = Icons.Default.DragIndicator,
                    contentDescription = stringResource(R.string.cd_joystick_drag),
                    modifier = Modifier.size(32.dp).then(rememberOverlayDragModifier(onDrag, onDragEnd)),
                )
                SpeedReadout(speedMps = speedMps, modifier = Modifier.weight(1f))
                IconButton(onClick = onCollapse) {
                    Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.cd_joystick_collapse))
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_joystick_close))
                }
            }
            Spacer(Modifier.height(8.dp))
            JoystickPad(onInput = onInput, onRelease = onRelease)
        }
    }
}

/** Car-style digital speedometer: whole km/h with the unit beside it. */
@Composable
private fun SpeedReadout(speedMps: () -> Float, modifier: Modifier = Modifier) {
    val kmh = displayKmh(speedMps())
    val description = stringResource(R.string.cd_joystick_speed, kmh)
    Row(
        horizontalArrangement = Arrangement.Center,
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        Text(
            text = kmh.toString(),
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.alignByBaseline(),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.unit_kilometers_per_hour),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

@Composable
private fun CollapsedBubble(onExpand: () -> Unit, onDrag: (Float, Float) -> Unit, onDragEnd: () -> Unit) {
    val expandDescription = stringResource(R.string.cd_joystick_expand)
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 6.dp,
        modifier = Modifier
            .size(56.dp)
            .then(rememberOverlayDragModifier(onDrag, onDragEnd, onTap = onExpand))
            .semantics {
                contentDescription = expandDescription
                role = Role.Button
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Default.SportsEsports, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

/**
 * Circular stick. Emits deflection in `[-1, 1]` with positive y = up (north) while touched and
 * calls [onRelease] when the finger lifts.
 */
@Composable
fun JoystickPad(
    onInput: (x: Float, y: Float) -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 160.dp,
) {
    val currentOnInput by rememberUpdatedState(onInput)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val haptic = LocalHapticFeedback.current
    // Live thumb position uses plain state so it can be written from the restricted pointer-input
    // scope without suspension. On release we animate a spring-back via a normal LaunchedEffect.
    var thumbX by remember { mutableFloatStateOf(0f) }
    var thumbY by remember { mutableFloatStateOf(0f) }
    var releaseTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(releaseTick) {
        if (releaseTick == 0) return@LaunchedEffect
        val startX = thumbX
        val startY = thumbY
        if (startX == 0f && startY == 0f) return@LaunchedEffect
        val anim = Animatable(0f)
        val spec = spring<Float>(dampingRatio = 0.65f, stiffness = 380f)
        anim.animateTo(1f, spec) {
            val t = 1f - value
            thumbX = startX * t
            thumbY = startY * t
        }
    }

    val baseColor = MaterialTheme.colorScheme.surfaceVariant
    val ringColor = MaterialTheme.colorScheme.outline
    val thumbColor = MaterialTheme.colorScheme.primary
    val activeThumbColor = MaterialTheme.colorScheme.primaryContainer

    Box(
        modifier = modifier
            .size(diameter)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val radius = size.width / 2f
                    val travel = radius * (1f - THUMB_RATIO)
                    val center = Offset(radius, size.height / 2f)
                    fun update(position: Offset) {
                        val value = clampToRadius(position - center, travel)
                        thumbX = value.x
                        thumbY = value.y
                        currentOnInput(value.x / travel, -value.y / travel)
                    }

                    val down = awaitFirstDown()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    update(down.position)
                    drag(down.id) { change ->
                        change.consume()
                        update(change.position)
                    }
                    currentOnRelease()
                    // Spring back to centre; the engine already received the release, this is
                    // purely the visual "feel" of the control.
                    releaseTick++
                }
            }
            .drawBehind {
                val radius = size.minDimension / 2f
                val centerPoint = Offset(size.width / 2f, size.height / 2f)
                drawCircle(baseColor.copy(alpha = 0.85f), radius)
                drawCircle(ringColor, radius, style = Stroke(width = 2.dp.toPx()))
                // A subtle inner ring hints at the dead zone so the stick feels predictable.
                drawCircle(
                    ringColor.copy(alpha = 0.45f),
                    radius * DEAD_ZONE_VISUAL,
                    center = centerPoint,
                    style = Stroke(width = 1.dp.toPx()),
                )
                val offset = Offset(thumbX, thumbY)
                val isDeflected = offset.getDistanceSquared() > 1f
                drawCircle(
                    if (isDeflected) activeThumbColor else thumbColor,
                    radius * THUMB_RATIO,
                    center = centerPoint + offset,
                )
            }
    )
}

private const val THUMB_RATIO = 0.35f
private const val DEAD_ZONE_VISUAL = 0.18f

private fun clampToRadius(offset: Offset, radius: Float): Offset {
    val distance = offset.getDistance()
    return if (distance <= radius) offset else offset * (radius / distance)
}