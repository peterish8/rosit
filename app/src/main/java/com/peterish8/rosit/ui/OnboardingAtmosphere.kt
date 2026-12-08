package com.peterish8.rosit.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.design.LocalReducedMotion
import com.peterish8.rosit.design.RositFlower
import com.peterish8.rosit.design.RositTheme

/** One quiet atmosphere remains mounted while moving between onboarding steps. */
@Composable
fun OnboardingAtmosphere(modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val dark = RositTheme.colors.isDark
    val phase = if (reduced) 0f else {
        val transition = rememberInfiniteTransition(label = "onboardingAtmosphere")
        val value by transition.animateFloat(0f, 1f,
            infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Restart), label = "flow")
        value
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val drift = kotlin.math.sin(phase * 2f * kotlin.math.PI.toFloat())
        val colors = RositTheme.colors
        val base = colors.canvas
        val rose = colors.rosewater
        Box(Modifier.fillMaxSize().background(base).background(Brush.radialGradient(
            listOf(rose.copy(alpha = if (dark) .55f else .65f), Color.Transparent),
            center = Offset(width * (.48f + .12f * drift), height * (.32f + .06f * drift)),
            radius = maxOf(width, height) * .82f,
        )))
        RositFlower(
            Modifier.align(Alignment.TopCenter).offset(y = maxHeight * .18f).size(120.dp)
                .graphicsLayer { rotationZ = phase * 360f; alpha = if (dark) .34f else .28f },
            petalColor = colors.accent,
            heartColor = colors.onAccent,
        )
    }
}
