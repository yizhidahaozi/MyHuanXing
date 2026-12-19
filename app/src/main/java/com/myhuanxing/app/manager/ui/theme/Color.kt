package com.myhuanxing.app.manager.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * MyHuanXing brand palette. Mirrors the launcher icon artwork in `art/generate_icons.py`:
 * deep ink teal, signal teal and an amber beacon.
 *
 * Android 12+ devices can opt into Material You dynamic colours from settings; these values are
 * the brand fallback used by default so the app keeps its own identity instead of inheriting the
 * device wallpaper colours.
 *
 * The palette is intentionally tuned for contrast in both light and dark schemes: text tokens
 * never rely on transparency, and the semantic colours (success / warning / danger) share the
 * same perceived weight so status rows read consistently everywhere.
 */

// Core brand colours
val Ink = Color(0xFF0B2F3A)
val InkRaised = Color(0xFF11525E)
val InkDeep = Color(0xFF07232C)
val Signal = Color(0xFF1FD1B0)
val SignalSoft = Color(0xFF7FE9D8)
val Beacon = Color(0xFFFFC24B)
val Paper = Color(0xFFF4FBFA)
val PaperBright = Color(0xFFE9FAF7)

// Semantic status colours (mirrored for light/dark; tuned to equal perceived weight)
val SuccessLight = Color(0xFF137A5B)
val SuccessContainerLight = Color(0xFFC8F3E2)
val WarningLight = Color(0xFF9A6600)
val WarningContainerLight = Color(0xFFFFE7B3)
val DangerLight = Color(0xFFB3261E)
val DangerContainerLight = Color(0xFFFFDAD6)
val InfoLight = Color(0xFF2E6E8E)

val SuccessDark = Color(0xFF6EE7B7)
val SuccessContainerDark = Color(0xFF114B3A)
val WarningDark = Color(0xFFFFCF66)
val WarningContainerDark = Color(0xFF5A3E00)
val DangerDark = Color(0xFFFFB4AB)
val DangerContainerDark = Color(0xFF5E1D18)
val InfoDark = Color(0xFF8FD3F4)

// Light scheme
val BrandPrimaryLight = Color(0xFF0E7C72)
val BrandOnPrimaryLight = Color.White
val BrandPrimaryContainerLight = Color(0xFFC4F5E9)
val BrandOnPrimaryContainerLight = Color(0xFF07352F)
val BrandSecondaryLight = Color(0xFF3C636B)
val BrandSecondaryContainerLight = Color(0xFFD6EBE9)
val BrandOnSecondaryContainerLight = Color(0xFF174045)
val BrandTertiaryLight = Color(0xFF8A5A00)
val BrandTertiaryContainerLight = Color(0xFFFFE4AE)
val BrandSurfaceVariantLight = Color(0xFFE3F1EE)
val BrandOnSurfaceVariantLight = Color(0xFF3D5A57)

// Dark scheme
val BrandPrimaryDark = Signal
val BrandOnPrimaryDark = Color(0xFF062B27)
val BrandPrimaryContainerDark = Color(0xFF0E5149)
val BrandOnPrimaryContainerDark = Color(0xFFC4F5E9)
val BrandSecondaryDark = Color(0xFF9AD3D0)
val BrandSecondaryContainerDark = Color(0xFF204A50)
val BrandOnSecondaryContainerDark = Color(0xFFD6EBE9)
val BrandTertiaryDark = Beacon
val BrandTertiaryContainerDark = Color(0xFF5A3E00)
val BrandSurfaceVariantDark = Color(0xFF153A40)
val BrandOnSurfaceVariantDark = Color(0xFFA9CFCA)

// Neutral surfaces used for cards / containers on top of the background.
val SurfaceLowLight = Color(0xFFF7FDFC)
val SurfaceHighLight = Color(0xFFE8F4F1)
val SurfaceLowDark = Color(0xFF0A242C)
val SurfaceHighDark = Color(0xFF12343B)
