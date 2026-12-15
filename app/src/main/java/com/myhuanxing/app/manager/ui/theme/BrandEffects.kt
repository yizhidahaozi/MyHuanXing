package com.myhuanxing.app.manager.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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

/** Deep-teal → raised-teal → brand-green gradient used by top bars and drawer headers. */
val BrandTopBarColors = listOf(Ink, InkRaised, BrandPrimaryLight)

/** Soft teal gradient used for active/selected surfaces (buttons, segmented tabs). */
val BrandAccentColors = listOf(BrandPrimaryLight, InkRaised)

/** Applies the signature brand gradient as a background. */
fun Modifier.brandGradient(): Modifier =
    background(Brush.horizontalGradient(BrandTopBarColors))

/** Applies the softer accent gradient for selected controls. */
fun Modifier.brandAccentGradient(): Modifier =
    background(Brush.horizontalGradient(BrandAccentColors))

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
