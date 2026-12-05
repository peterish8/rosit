package com.peterish8.rosit.design

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.peterish8.rosit.design.playground.PlaygroundActivity
import org.junit.Rule
import org.junit.Test

class PlaygroundSmokeTest {
    @get:Rule
    val compose = createAndroidComposeRule<PlaygroundActivity>()

    @Test
    fun playgroundShowsWordmarkAndSwitchesTheme() {
        compose.onNodeWithText("rosit").assertIsDisplayed()
        compose.onNodeWithText("Midnight Letters").performClick()
        compose.onNodeWithText("Reduced motion").performClick()
        compose.onNodeWithText("rosit").assertIsDisplayed()
    }
}
