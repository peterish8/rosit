package com.peterish8.rosit.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.peterish8.rosit.MainActivity
import com.peterish8.rosit.data.MemoryDraft
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.RositPreferenceStore
import com.peterish8.rosit.data.RositPreferences
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * A memory with three photos opens on the cute pager saying "1 of 3", and the three dots hold every
 * action. Runs on a device because app storage there sits behind a symlink that JVM tests don't have.
 */
@OptIn(ExperimentalTestApi::class)
class MultiPhotoMemoryTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun cleanHome() = runBlocking {
        RositData.database(context).clearAllTables()
        RositPreferenceStore(context).update { RositPreferences(onboardingStep = "home") }
        Unit
    }

    @Test
    fun threePhotosSaveAndOpenInTheDetailPager() = runBlocking {
        val services = Services(context)
        val staged = (1..3).map { index ->
            val source = File(context.cacheDir, "pager-$index.png").apply {
                // Different colours, so these are three distinct photos rather than one repeated.
                val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(android.graphics.Color.rgb(index * 60, 200 - index * 40, 120 + index * 30))
                }
                outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            }
            services.media.stage(context.contentResolver, Uri.fromFile(source), "image/png")
        }
        val receipt = services.repo.save(MemoryDraft(title = "Three little things", media = staged))
        val saved = services.repo.memory(receipt.memoryId)!!.assets
        check(saved.size == 3) { "A memory kept ${saved.size} of 3 photos" }

        val intent = Intent(context, MainActivity::class.java)
            .putExtra(RositRoutes.EXTRA, "memory/${receipt.memoryId}")
        ActivityScenario.launch<MainActivity>(intent).use {
            compose.waitUntilAtLeastOneExists(hasText("1 of 3"), 10_000)
            compose.waitUntilAtLeastOneExists(hasText("Three little things"), 10_000)
            compose.onNodeWithContentDescription("More options").performClick()
            listOf(
                "Edit",
                "Put in bucket",
                "Favourite",
                "Make a postcard",
                "Tell the story",
                "Don’t remind me of this",
                "Move to trash",
            ).forEach { label -> compose.waitUntilAtLeastOneExists(hasText(label), 5_000) }
        }
        Unit
    }
}
