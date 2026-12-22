package com.peterish8.rosit.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalRositColors = staticCompositionLocalOf { CherryLetters }
private val LocalRositType = staticCompositionLocalOf { RositExtraType() }

@Composable
fun RositTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    reducedMotion: Boolean = rememberSystemReducedMotion(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) MidnightLetters else CherryLetters
    CompositionLocalProvider(
        LocalRositColors provides colors,
        LocalRositType provides RositExtraType(),
        LocalReducedMotion provides reducedMotion,
    ) {
        MaterialTheme(
            colorScheme = colors.toMaterial(),
            typography = RositTypography,
            shapes = RositShapes,
            content = content,
        )
    }
}

object RositTheme {
    val colors: RositColors
        @Composable @ReadOnlyComposable get() = LocalRositColors.current
    val type: RositExtraType
        @Composable @ReadOnlyComposable get() = LocalRositType.current
}
