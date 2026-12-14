package com.myqinglu.app.manager.ui.theme

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush

/**
 * Shared brand visuals so the app keeps a consistent, distinctive identity instead of
 * inheriting the device wallpaper colours.
 */

/** Deep-teal → raised-teal → brand-green gradient used by top bars and drawer headers. */
val BrandTopBarColors = listOf(Ink, InkRaised, BrandPrimaryLight)

/** Applies the signature brand gradient as a background. */
fun Modifier.brandGradient(): Modifier =
    background(Brush.horizontalGradient(BrandTopBarColors))
