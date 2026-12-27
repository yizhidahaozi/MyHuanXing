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
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.myhuanxing.app.R
import com.myhuanxing.app.data.repository.PreferencesRepository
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
 * spoof target it is dimmed but still tappable, so the caller can explain that a location must
 * be picked first instead of leaving the user with a dead button.
 */
@Composable
internal fun DraggableToggleFab(
    isPlaying: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val preferencesRepository = remember { PreferencesRepository(context) }
    // Drift from the Scaffold's docked position, in px. Remembered across recomposition.
    var drift by remember { mutableStateOf(Offset.Zero) }

    // The un-dragged top-left of the circle in root coordinates, plus the root size. These are
    // measured on a wrapper that is itself NOT offset, so they stay constant while drift changes.
    // Deriving the clamp from the real anchor (instead of assuming a bottom-end dock and capping
    // drift at 0) makes all four edges reachable symmetrically and adapts to any dock position,
    // screen size, nav-bar inset or orientation.
    var anchor by remember { mutableStateOf(Offset.Zero) }
    var rootWidthPx by remember { mutableStateOf(0f) }
    var rootHeightPx by remember { mutableStateOf(0f) }
    var measured by remember { mutableStateOf(false) }

    val fabSizePx = with(density) { 68.dp.toPx() }

    // Keep the whole 68dp circle inside the screen: top-left must land in
    // [0, root - size]. Before the first measurement, use a generous range so the button is
    // never stuck waiting for layout.
    val minX = if (measured) -anchor.x else -rootWidthPx
    val maxX = if (measured) rootWidthPx - fabSizePx - anchor.x else rootWidthPx
    val minY = if (measured) -anchor.y else -rootHeightPx
    val maxY = if (measured) rootHeightPx - fabSizePx - anchor.y else rootHeightPx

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

    // Outer box carries the caller's modifier (padding / nav-bar inset) and measures the
    // un-dragged anchor in root coordinates. It is NOT offset, so the anchor stays constant.
    Box(modifier = modifier.onGloballyPositioned { coords ->
        val p = coords.positionInRoot()
        val root = coords.findRootCoordinates()
        val newAnchor = Offset(p.x, p.y)
        val newRootW = root.size.width.toFloat()
        val newRootH = root.size.height.toFloat()
        val firstMeasure = !measured && newRootW > 0f && newRootH > 0f
        anchor = newAnchor
        rootWidthPx = newRootW
        rootHeightPx = newRootH
        if (firstMeasure) {
            // Restore the remembered position once, after we know the real screen geometry.
            // Stored as a 0..1 fraction so it survives rotation / different screen sizes.
            val nx = preferencesRepository.getFabPositionX()
            val ny = preferencesRepository.getFabPositionY()
            if (nx != null && ny != null) {
                val targetLeft = nx * (newRootW - fabSizePx)
                val targetTop = ny * (newRootH - fabSizePx)
                drift = Offset(targetLeft - newAnchor.x, targetTop - newAnchor.y)
            }
            measured = true
        }
    }) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        drift.x.coerceIn(minX, maxX).roundToInt(),
                        drift.y.coerceIn(minY, maxY).roundToInt(),
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = {
                            // Persist only on release, not on every drag frame.
                            val lx = drift.x.coerceIn(minX, maxX)
                            val ly = drift.y.coerceIn(minY, maxY)
                            val finalLeft = anchor.x + lx
                            val finalTop = anchor.y + ly
                            val denomX = rootWidthPx - fabSizePx
                            val denomY = rootHeightPx - fabSizePx
                            if (denomX > 0f && denomY > 0f) {
                                preferencesRepository.saveFabPosition(
                                    (finalLeft / denomX).coerceIn(0f, 1f),
                                    (finalTop / denomY).coerceIn(0f, 1f),
                                )
                            }
                        },
                    ) { change, dragAmount ->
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
                // Always clickable: MapViewModel.togglePlaying() already shows the "pick a point
                // on the map first" hint when idle without a target, and that hint was previously
                // unreachable because the disabled button swallowed taps.
                .clickable(onClick = onClick),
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
}
