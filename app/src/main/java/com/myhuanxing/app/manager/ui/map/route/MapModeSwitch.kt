package com.myhuanxing.app.manager.ui.map.route

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myhuanxing.app.R
import com.myhuanxing.app.data.model.MapMode
import com.myhuanxing.app.manager.ui.theme.BrandTopBarColors
import com.myhuanxing.app.manager.ui.theme.glassSurface

/**
 * Location / Route switch floating over the map; locked while anything plays.
 *
 * Selected segment uses the brand gradient with white content instead of Material's stock
 * lavender, so the primary control of the home screen reads as part of the app identity.
 */
@Composable
fun MapModeSwitch(
    mode: MapMode,
    enabled: Boolean,
    onModeChange: (MapMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        modifier = modifier.width(300.dp).glassSurface(radius = 24.dp, elevation = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(5.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        ) {
            MapMode.entries.forEach { entry ->
                val selected = mode == entry
                val weight by animateFloatAsState(
                    targetValue = if (selected) 1f else 0f,
                    animationSpec = tween(220),
                    label = "modeSwitchWeight"
                )
                val label = stringResource(
                    if (entry == MapMode.LOCATION) R.string.map_mode_location else R.string.map_mode_route
                )
                val icon = if (entry == MapMode.LOCATION) Icons.Default.Place else Icons.Default.Route
                val contentColor by animateColorAsState(
                    targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(220),
                    label = "modeSwitchContent"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp))
                        .then(
                            if (selected) Modifier.background(Brush.horizontalGradient(BrandTopBarColors))
                            else Modifier
                        )
                        .clickable(enabled = enabled) { onModeChange(entry) }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, contentDescription = null, tint = contentColor)
                        androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                        Text(
                            label,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = contentColor,
                            modifier = Modifier.graphicsLayer { alpha = 1f - (1f - weight) * 0.15f },
                        )
                    }
                }
            }
        }
    }
}
