package com.myhuanxing.app.manager.ui.map

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.myhuanxing.app.R
import com.myhuanxing.app.manager.ui.theme.Beacon
import com.myhuanxing.app.manager.ui.theme.Signal
import kotlin.math.roundToInt

/**
 * Draggable, icon-free circular start/stop button for the map screen.
 *
 * Replaces the docked [androidx.compose.material3.ExtendedFloatingActionButton]: the user can drag
 * the circle anywhere on screen (useful on large devices so it doesn't cover the map controls),
 * and its position is remembered for the lifetime of this composable. Colour communicates state:
 * green while spoofing is running (tap to stop), amber while idle (tap to start). When there is no
 * spoof target it is dimmed and non-interactive.
 */
@Composable
internal fun DraggableToggleFab(
    isPlaying: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    // Drift from the Scaffold's docked bottom-end position, in px. Remembered across recomposition.
    var drift by remember { mutableStateOf(Offset.Zero) }

    // Keep the circle fully on screen. The Scaffold docks it 16.dp from the end and above the
    // nav bar, so we only clamp horizontal drift to [-screenWidth, 0] and vertical to
    // [-screenHeight, 0] — enough to reach any corner without pushing it off-screen.
    val screenWpx = with(density) { config.screenWidthDp.dp.toPx() }
    val screenHpx = with(density) { config.screenHeightDp.dp.toPx() }
    val minX = -screenWpx + 96f
    val minY = -screenHpx + 240f

    // Smoothly cross-fade between the idle (amber) and running (teal) states so the state
    // change reads as intentional rather than an abrupt colour snap.
    val ringColor by animateColorAsState(
        when {
            !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
            isPlaying -> Signal.copy(alpha = 0.6f)
            else -> Beacon.copy(alpha = 0.6f)
        },
        tween(220),
    )
    val onContainer = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        isPlaying -> Color(0xFF05231F)
        else -> Color(0xFF3A2A00)
    }
    val gradient = when {
        !enabled -> listOf(
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
        )
        isPlaying -> listOf(Signal, Color(0xFF0FB79B))
        else -> listOf(Beacon, Color(0xFFF59E0B))
    }

    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    drift.x.coerceIn(minX, 0f).roundToInt(),
                    drift.y.coerceIn(minY, 0f).roundToInt(),
                )
            }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    if (enabled) {
                        change.consume()
                        drift += dragAmount
                    }
                }
            }
            .size(68.dp)
            .shadow(
                elevation = if (enabled) 14.dp else 0.dp,
                shape = CircleShape,
                ambientColor = gradient.first().copy(alpha = 0.5f),
            )
            .border(2.dp, ringColor, CircleShape)
            .background(Brush.linearGradient(gradient), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(if (isPlaying) R.string.route_stop else R.string.route_play),
            style = MaterialTheme.typography.labelLarge,
            color = onContainer,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        )
    }
}
