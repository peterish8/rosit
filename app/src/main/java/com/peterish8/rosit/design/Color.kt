package com.peterish8.rosit.design

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Semantic Cherry Letters / Midnight Letters tokens. Screens use these names, never raw hex. */
@Immutable
data class RositColors(
    val isDark: Boolean,
    val canvas: Color,
    /** Colored canvas reserved for the first-run scrapbook atmosphere. */
    val onboardingCanvas: Color,
    val surface: Color,
    val softSurface: Color,
    val accent: Color,
    val onAccent: Color,
    val ink: Color,
    val mutedInk: Color,
    /** Muted helper text on colorful feature-tile backgrounds. */
    val mutedOnTint: Color,
    /** Text on [softSurface]; plain [mutedInk] misses 4.5:1 there in light theme. */
    val onSoftSurface: Color,
    /** Decorative only. Not an essential boundary. */
    val divider: Color,
    /** Essential control boundary, at least 3:1 on canvas and surface. */
    val outline: Color,
    val focus: Color,
    val error: Color,
    val success: Color,
    val rosewater: Color,
    val sage: Color,
    val buttercream: Color,
    val lavender: Color,
    val dustyBlue: Color,
    val seal: Color,
    val sealMark: Color,
    val paper: Color,
    val paperShade: Color,
)

val CherryLetters = RositColors(
    isDark = false,
    canvas = Color(0xFFFFF8F0),
    onboardingCanvas = Color(0xFFF8E8EC),
    surface = Color(0xFFFFFCF8),
    softSurface = Color(0xFFF5DCE3),
    accent = Color(0xFFA8324B),
    onAccent = Color(0xFFFFFCF8),
    ink = Color(0xFF38272E),
    mutedInk = Color(0xFF76636A),
    mutedOnTint = Color(0xFF5F4D55),
    onSoftSurface = Color(0xFF38272E),
    divider = Color(0xFFE7DAD5),
    outline = Color(0xFF8D767E),
    focus = Color(0xFF6E1E31),
    error = Color(0xFF9F1F1F),
    success = Color(0xFF3F6138),
    rosewater = Color(0xFFEAB8C6),
    sage = Color(0xFFD9E5D2),
    buttercream = Color(0xFFF7E8BB),
    lavender = Color(0xFFE7DDF2),
    dustyBlue = Color(0xFFD9E4EF),
    seal = Color(0xFFA8324B),
    sealMark = Color(0xFFF5DCE3),
    paper = Color(0xFFFFFCF8),
    paperShade = Color(0xFFF0DFD3),
)

val MidnightLetters = RositColors(
    isDark = true,
    canvas = Color(0xFF1E181C),
    onboardingCanvas = Color(0xFF2A2026),
    surface = Color(0xFF2A2026),
    softSurface = Color(0xFF502936),
    accent = Color(0xFFF0A9BC),
    onAccent = Color(0xFF1E181C),
    ink = Color(0xFFF5E8E9),
    mutedInk = Color(0xFFC0AAB3),
    mutedOnTint = Color(0xFFF5E9ED),
    onSoftSurface = Color(0xFFF5E8E9),
    divider = Color(0xFF43343C),
    outline = Color(0xFF8F7882),
    focus = Color(0xFFFFD3DE),
    error = Color(0xFFFFB4AB),
    success = Color(0xFFB4D3A8),
    rosewater = Color(0xFF8C5365),
    sage = Color(0xFF34422F),
    buttercream = Color(0xFF4A401F),
    lavender = Color(0xFF3C3150),
    dustyBlue = Color(0xFF2A3A4A),
    seal = Color(0xFFB8425C),
    sealMark = Color(0xFFFFE3EA),
    paper = Color(0xFF3A2D34),
    paperShade = Color(0xFF30242B),
)

/** WCAG 2.x contrast ratio between two opaque colours. */
fun contrastRatio(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return maxOf(x, y) / minOf(x, y)
}

internal fun RositColors.toMaterial(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = softSurface,
        onPrimaryContainer = onSoftSurface,
        secondary = accent,
        onSecondary = onAccent,
        secondaryContainer = softSurface,
        onSecondaryContainer = onSoftSurface,
        tertiary = success,
        onTertiary = surface,
        tertiaryContainer = sage,
        onTertiaryContainer = ink,
        background = canvas,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = surface,
        onSurfaceVariant = mutedInk,
        surfaceTint = accent,
        surfaceBright = surface,
        surfaceDim = canvas,
        surfaceContainerLowest = canvas,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surface,
        surfaceContainerHighest = paperShade,
        inverseSurface = ink,
        inverseOnSurface = canvas,
        inversePrimary = if (isDark) Color(0xFFA8324B) else Color(0xFFF0A9BC),
        error = error,
        onError = canvas,
        // Must differ from surface: contentColorFor would otherwise turn surface text error-red.
        errorContainer = if (isDark) Color(0xFF4A2426) else Color(0xFFFFE9E6),
        onErrorContainer = error,
        outline = outline,
        outlineVariant = divider,
    )
}
