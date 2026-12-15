package com.myhuanxing.app.manager.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * MyHuanXing brand palette. Mirrors the launcher icon artwork in `art/generate_icons.py`:
 * deep ink teal, signal teal and an amber beacon.
 *
 * Android 12+ devices use Material You dynamic colours by default; these values are the
 * brand fallback used everywhere else, so the app never falls back to stock Material purple.
 */

// Core brand colours
val Ink = Color(0xFF0B2F3A)
val InkRaised = Color(0xFF11525E)
val Signal = Color(0xFF1FD1B0)
val SignalSoft = Color(0xFF7FE9D8)
val Beacon = Color(0xFFFFC24B)
val Paper = Color(0xFFF4FBFA)
val PaperBright = Color(0xFFE9FAF7)

// Light scheme
val BrandPrimaryLight = Color(0xFF0E7C72)
val BrandOnPrimaryLight = Color.White
val BrandPrimaryContainerLight = Color(0xFFC4F5E9)
val BrandOnPrimaryContainerLight = Ink
val BrandSecondaryLight = Color(0xFF3C636B)
val BrandTertiaryLight = Color(0xFF9A6600)
val BrandSurfaceVariantLight = Color(0xFFE3F1EE)
val BrandOnSurfaceVariantLight = Color(0xFF41605E)

// Dark scheme
val BrandPrimaryDark = Signal
val BrandOnPrimaryDark = Color(0xFF062B27)
val BrandPrimaryContainerDark = Color(0xFF0E5149)
val BrandOnPrimaryContainerDark = Color(0xFFC4F5E9)
val BrandSecondaryDark = Color(0xFF9AD3D0)
val BrandTertiaryDark = Beacon
val BrandSurfaceVariantDark = Color(0xFF16434A)
val BrandOnSurfaceVariantDark = Color(0xFFA9CFCA)
