package com.peterish8.rosit.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.design.RositTheme
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue

/** Renders the welcome without clearing the user's library. */
class WelcomeMotionSmokeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun welcomeActionsRemainAvailableWithMotionDisabled() {
        compose.setContent {
            RositTheme(darkTheme = false, reducedMotion = true) {
                WelcomeScreen(lockEnabled = false, onStart = {}, onSkip = {})
            }
        }
        compose.onNodeWithText("Get started").assertIsDisplayed()
        compose.onNodeWithText("Set up App lock").assertIsDisplayed()
        compose.onNodeWithText("Get started").performClick()
        compose.onNodeWithText("Skip for now").assertIsDisplayed()
    }

    @Test fun welcomeCanContinueWhileMotionIsPlaying() {
        var continued = false
        compose.setContent {
            RositTheme(darkTheme = false, reducedMotion = false) {
                WelcomeScreen(lockEnabled = false, onStart = { continued = true }, onSkip = {})
            }
        }
        compose.onNodeWithText("Get started").performClick()
        compose.onNodeWithText("Let’s start").performClick()
        compose.runOnIdle { assertTrue(continued) }
    }

    @Test fun compactWelcomeKeepsAllActionsVisible() {
        compose.setContent {
            RositTheme(darkTheme = false, reducedMotion = true) {
                Box(Modifier.size(320.dp, 568.dp)) {
                    WelcomeScreen(lockEnabled = false, onStart = {}, onSkip = {}, onRestore = {})
                }
            }
        }
        listOf("Get started", "Set up App lock").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        compose.onNodeWithText("Get started").performClick()
        listOf("Let’s start", "Already have a library? Restore", "Skip for now", "Back").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
    }

    @Test fun largeTextKeepsAllActionsReachable() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                RositTheme(darkTheme = true, reducedMotion = true) {
                    Box(Modifier.size(320.dp, 568.dp)) {
                        WelcomeScreen(lockEnabled = false, onStart = {}, onSkip = {}, onRestore = {})
                    }
                }
            }
        }
        listOf("Get started", "Set up App lock").forEach {
            compose.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithText("Get started").performClick()
        listOf("Let’s start", "Already have a library? Restore", "Skip for now", "Back").forEach {
            compose.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
    }
}
