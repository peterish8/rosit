package com.peterish8.rosit.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

private val Context.rositDataStore by preferencesDataStore(name = "rosit_preferences")

data class RositPreferences(
    val onboardingStep: String = "welcome",
    val firstSaveReceiptId: String? = null,
    val appLockEnabled: Boolean = false,
    val hidePrivateNotifications: Boolean = true,
    val reducedMotionOverride: Boolean? = null,
    val quickCameraShortcut: Boolean = false,
    val useRositPin: Boolean = false,
    val screenshotsAllowed: Boolean = false,
    val experimentalScrapbook: Boolean = false,
)

class RositPreferenceStore(private val context: Context) {
    private object Keys {
        val onboarding = stringPreferencesKey("onboarding_step")
        val receipt = stringPreferencesKey("first_save_receipt_id")
        val lock = booleanPreferencesKey("app_lock_enabled")
        val privateNotifications = booleanPreferencesKey("hide_private_notifications")
        val reducedMotion = booleanPreferencesKey("reduced_motion_override")
        val quickCamera = booleanPreferencesKey("quick_camera_shortcut")
        val useRositPin = booleanPreferencesKey("app_lock_uses_rosit_pin")
        val screenshots = booleanPreferencesKey("allow_screenshots")
        val experimental = booleanPreferencesKey("experimental_scrapbook")
    }
    private fun decode(p: Preferences) = RositPreferences(
        onboardingStep = p[Keys.onboarding] ?: "welcome",
        firstSaveReceiptId = p[Keys.receipt],
        appLockEnabled = p[Keys.lock] ?: false,
        hidePrivateNotifications = p[Keys.privateNotifications] ?: true,
        reducedMotionOverride = p[Keys.reducedMotion],
        quickCameraShortcut = p[Keys.quickCamera] ?: false,
        useRositPin = p[Keys.useRositPin] ?: false,
        screenshotsAllowed = p[Keys.screenshots] ?: false,
        experimentalScrapbook = p[Keys.experimental] ?: false,
    )
    val preferences: Flow<RositPreferences> = context.rositDataStore.data.map(::decode)
    suspend fun current(): RositPreferences = preferences.first()
    suspend fun update(block: (RositPreferences) -> RositPreferences) = context.rositDataStore.edit { p ->
        val next = block(decode(p))
        p[Keys.onboarding] = next.onboardingStep
        if (next.firstSaveReceiptId == null) p.remove(Keys.receipt) else p[Keys.receipt] = next.firstSaveReceiptId
        p[Keys.lock] = next.appLockEnabled
        p[Keys.privateNotifications] = next.hidePrivateNotifications
        p[Keys.quickCamera] = next.quickCameraShortcut
        p[Keys.useRositPin] = next.useRositPin
        p[Keys.screenshots] = next.screenshotsAllowed
        p[Keys.experimental] = next.experimentalScrapbook
        if (next.reducedMotionOverride == null) p.remove(Keys.reducedMotion) else p[Keys.reducedMotion] = next.reducedMotionOverride
    }
    suspend fun markFirstReceipt(receipt: SaveReceipt) = update { it.copy(firstSaveReceiptId = receipt.memoryId, onboardingStep = "first_save") }
}
