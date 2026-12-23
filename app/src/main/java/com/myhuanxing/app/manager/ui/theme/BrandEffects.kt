package com.myhuanxing.app.manager.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared brand visuals so the app keeps a consistent, distinctive identity instead of
 * inheriting the device wallpaper colours.
 */

/** Deep-teal → raised-teal → signal-teal gradient used by top bars and drawer headers. */
val BrandTopBarColors = listOf(InkDeep, InkRaised, BrandPrimaryLight)

/** Soft teal gradient used for active/selected surfaces (buttons, segmented tabs). */
val BrandAccentColors = listOf(BrandPrimaryLight, InkRaised)

/** Applies the signature brand gradient as a background. */
fun Modifier.brandGradient(): Modifier =
    this.background(Brush.horizontalGradient(BrandTopBarColors))

/** Applies the softer accent gradient for selected controls. */
fun Modifier.brandAccentGradient(): Modifier =
    this.background(Brush.horizontalGradient(BrandAccentColors))

/**
 * Glassy floating-surface treatment shared by the map overlays: a soft elevated shadow, a
 * hairline brand-tinted border and rounded corners, so controls read as part of the same design
 * language while staying legible over any map tile.
 */
fun Modifier.glassSurface(
    radius: Dp = 20.dp,
    elevation: Dp = 10.dp,
    borderColor: Color = SignalSoft.copy(alpha = 0.55f),
): Modifier = this
    .shadow(elevation, ambientColor = Ink.copy(alpha = 0.35f))
    .border(1.dp, borderColor, androidx.compose.foundation.shape.RoundedCornerShape(radius))

/**
 * Shared card shell for informational sections. Centralising the container colour and padding
 * keeps ModeScreen diagnostics, mode guide and similar panels visually consistent.
 */
@Composable
fun AppSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        content = {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = content,
            )
        },
    )
}

/** Compact bullet row used by in-app guides; the marker always uses the brand primary colour. */
@Composable
fun AppBulletLine(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 6.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
