package com.peterish8.rosit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.design.rositPaper

/** Shared tinted paper backdrop; the flower lives in the welcome layout, never behind text. */
@Composable
fun OnboardingAtmosphere(modifier: Modifier = Modifier) {
    val colors = RositTheme.colors
    Box(modifier.fillMaxSize().rositPaper(colors, colors.onboardingCanvas))
}
