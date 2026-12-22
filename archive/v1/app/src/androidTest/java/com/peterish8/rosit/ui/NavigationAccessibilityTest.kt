package com.peterish8.rosit.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import com.peterish8.rosit.design.RositDestination
import com.peterish8.rosit.design.RositNavigationBar
import com.peterish8.rosit.design.RositTheme
import org.junit.Rule
import org.junit.Test

class NavigationAccessibilityTest {
    @get:Rule val compose = createComposeRule()

    @Test fun largeTextKeepsSelectedLabelAndEveryDestinationAccessible() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                RositTheme(darkTheme = false, reducedMotion = true) {
                    RositNavigationBar(RositDestination.Home, {}, {})
                }
            }
        }
        compose.onNodeWithText("Home").assertExists()
        listOf("Home", "Buckets", "Diary", "Keepsakes", "Add memory").forEach {
            compose.onNodeWithContentDescription(it).assertExists()
        }
    }
}
