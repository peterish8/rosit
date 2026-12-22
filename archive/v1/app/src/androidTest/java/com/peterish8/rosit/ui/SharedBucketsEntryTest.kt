package com.peterish8.rosit.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.peterish8.rosit.features.sharing.SharedAccount
import com.peterish8.rosit.MainActivity
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.RositPreferenceStore
import com.peterish8.rosit.data.RositPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class SharedBucketsEntryTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun reset() = runBlocking {
        SharedAccount(context).clearSession()
        RositData.database(context).clearAllTables()
        RositPreferenceStore(context).update { RositPreferences() }
        Unit
    }

    @Test fun sharedEntryExplainsWhatIsUploadedBeforeSignIn() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntilAtLeastOneExists(hasText("Get started"), 10000)
            compose.onNodeWithText("Get started").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Skip for now"), 10000)
            compose.onNodeWithText("Skip for now").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Your scrapbook is ready"), 10000)
            compose.onNode(hasText("Buckets") and isSelectable()).performClick()
            compose.waitUntilAtLeastOneExists(hasText("Shared buckets"), 10000)
            compose.onNodeWithText("Shared buckets").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Continue with Google"), 10000)
            compose.onNodeWithText("Continue with Google").assertExists()
            compose.onNodeWithText("Share only the memories you choose. Members can see anything added to a shared bucket; your personal library stays on this device.").assertExists()
        }
    }
}
