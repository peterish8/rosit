package com.peterish8.rosit.ui

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.peterish8.rosit.MainActivity
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.RositPreferenceStore
import com.peterish8.rosit.data.RositPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Runs the real storage path. It clears the debug app's library first. */
@OptIn(ExperimentalTestApi::class)
class FirstRunFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun freshInstall() = runBlocking {
        RositData.database(context).clearAllTables()
        RositPreferenceStore(context).update { RositPreferences() }
        Unit
    }

    private fun await(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), 10_000)

    private fun click(text: String) {
        await(text)
        compose.onNodeWithText(text).performClick()
    }

    @Test
    fun skipOpensUsableHomeWithFourDestinationsAndCapture() {
        ActivityScenario.launch(MainActivity::class.java).use {
            click("Get started")
            click("Skip for now")
            await("Your scrapbook is ready")
            await("A little guide")
            check(compose.onAllNodesWithText("See all five steps").fetchSemanticsNodes().isEmpty())
            compose.onNodeWithText("Minimize").performClick()
            compose.onNodeWithText("Next: Create a bucket").assertExists()
            compose.onNodeWithText("Show").performClick()
            listOf("Home", "Buckets", "Diary", "Keepsakes").forEach { label -> compose.onNode(hasText(label) and isSelectable()).assertExists() }
            compose.onNodeWithContentDescription("Settings").assertExists()
            compose.onNodeWithContentDescription("About Home").assertExists()
            compose.onNodeWithContentDescription("Add memory").performClick()
            listOf("Photo", "Note", "Voice").forEach { tile -> await(tile) }
        }
    }

    @Test
    fun firstNoteSurvivesRelaunchThenPersonalizationLeavesItUnfiled() {
        ActivityScenario.launch(MainActivity::class.java).use {
            click("Get started")
            click("Let’s start")
            click("Note")
            await("Save note")
            compose.onNodeWithText("Save note").assertIsNotEnabled()
            compose.onNode(hasSetTextAction() and hasText("Note")).performTextInput("Tea on the balcony")
            compose.onNodeWithText("Save note").assertIsEnabled().performClick()
            await("Your first little memory.")
            compose.onNodeWithText("Google is optional.", substring = true).assertExists()
            compose.onNodeWithText("Set up sharing with Google").performScrollTo().assertExists()
        }
        // Relaunch lands on the same receipt and creates no duplicate.
        ActivityScenario.launch(MainActivity::class.java).use {
            await("Your first little memory.")
            await("Tea on the balcony")
            click("Continue")
            click("Everyday moments")
            compose.onNodeWithText("Save choices").performScrollTo().performClick()
            await("Hello again.")
            val repo = RositData.repository(context)
            val memories = runBlocking { repo.timeline() }
            val buckets = runBlocking { repo.buckets() }
            assertEquals(1, memories.size)
            assertEquals(emptyList<String>(), memories.single().buckets)
            assertEquals(listOf("Little things"), buckets.map { it.name })
            compose.onAllNodesWithText("Tea on the balcony").fetchSemanticsNodes().also { nodes -> check(nodes.isNotEmpty()) }
        }
    }
}
