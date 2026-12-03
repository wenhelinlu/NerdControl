package com.lm.ll.nerdcontrol.ui.theme

import androidx.compose.ui.graphics.Color

// Brand palette: deep green on graphite, a look that suits a server tool.
val GreenPrimary = Color(0xFF2E7D5B)
val GreenPrimaryDark = Color(0xFF7FD4A8)
val GreenContainer = Color(0xFFB8F0D2)
val GreenContainerDark = Color(0xFF1E5240)

val AmberSecondary = Color(0xFF8A6A00)
val AmberSecondaryDark = Color(0xFFE8C55C)
val AmberContainer = Color(0xFFF3E3B4)
val AmberContainerDark = Color(0xFF4A3D12)

val InkBlue = Color(0xFF3A5A8C)
val InkBlueDark = Color(0xFF9FBFEA)

val SurfaceLight = Color(0xFFF7FAF8)
val SurfaceDark = Color(0xFF121614)
val SurfaceVariantLight = Color(0xFFE3EBE6)
val SurfaceVariantDark = Color(0xFF2A312D)

// Neutral ink scale used for on-colors and outlines.
val Ink900 = Color(0xFF0B0F0D)
val Ink800 = Color(0xFF1B211D)
val Ink600 = Color(0xFF4A544E)
val Ink400 = Color(0xFF8A948E)
val Ink300 = Color(0xFFB4BDB7)
val Ink100 = Color(0xFFE6EBE8)
val White = Color(0xFFFFFFFF)

// Surface container scale. Material 3 fills Cards, chips and dialogs from these
// slots; leaving them unset falls back to the baseline purple, which clashes
// with the green palette.
val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
val SurfaceContainerLowLight = Color(0xFFF2F6F3)
val SurfaceContainerLight = Color(0xFFECF2EE)
val SurfaceContainerHighLight = Color(0xFFE6EDE8)
val SurfaceContainerHighestLight = Color(0xFFE0E8E3)

val SurfaceContainerLowestDark = Color(0xFF0C100E)
val SurfaceContainerLowDark = Color(0xFF161B18)
val SurfaceContainerDark = Color(0xFF1A201C)
val SurfaceContainerHighDark = Color(0xFF1F2521)
val SurfaceContainerHighestDark = Color(0xFF242B26)

val ErrorRed = Color(0xFFB3261E)
val ErrorRedDark = Color(0xFFF2B8B5)

// Status colours carry meaning, so they are fixed rather than derived from the
// palette, and each has a light and a dark value for one reason: the pill prints
// its own label in the same colour, so every one of these is really a text
// colour. They are tuned to clear 4.5:1 against the *tinted* pill background
// (the pill fills itself at 14% of the colour), on both palettes' cards — the
// Monet card is the worst case and the one these numbers are measured against.
//
// The old values only worked as fills: 0x2E9E6B reached 2.9:1 on a light card
// and 0xB3543E reached 2.0:1 on a dark one.
val StatusOnline = Color(0xFF166B45)
val StatusOnlineDark = Color(0xFF55C58E)
val StatusOffline = Color(0xFF9C422F)
val StatusOfflineDark = Color(0xFFE09B84)
val StatusUnknown = Color(0xFF5C5C5C)
val StatusUnknownDark = Color(0xFFB0B0B0)
