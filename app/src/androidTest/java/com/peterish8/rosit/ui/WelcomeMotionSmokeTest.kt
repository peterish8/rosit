package com.peterish8.rosit.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        compose.runOnIdle { assertTrue(continued) }
    }
}
