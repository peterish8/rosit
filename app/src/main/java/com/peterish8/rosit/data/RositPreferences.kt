package com.peterish8.rosit.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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
)

class RositPreferenceStore(private val context: Context) {
    private object Keys {
        val onboarding = stringPreferencesKey("onboarding_step")
        val receipt = stringPreferencesKey("first_save_receipt_id")
        val lock = booleanPreferencesKey("app_lock_enabled")
        val privateNotifications = booleanPreferencesKey("hide_private_notifications")
        val reducedMotion = booleanPreferencesKey("reduced_motion_override")
    }
    val preferences: Flow<RositPreferences> = context.rositDataStore.data.map { p ->
        RositPreferences(p[Keys.onboarding] ?: "welcome", p[Keys.receipt], p[Keys.lock] ?: false, p[Keys.privateNotifications] ?: true, p[Keys.reducedMotion])
    }
    suspend fun current(): RositPreferences = preferences.first()
    suspend fun update(block: (RositPreferences) -> RositPreferences) = context.rositDataStore.edit { p ->
        val old = RositPreferences(p[Keys.onboarding] ?: "welcome", p[Keys.receipt], p[Keys.lock] ?: false, p[Keys.privateNotifications] ?: true, p[Keys.reducedMotion])
        val next = block(old)
        p[Keys.onboarding] = next.onboardingStep
        if (next.firstSaveReceiptId == null) p.remove(Keys.receipt) else p[Keys.receipt] = next.firstSaveReceiptId
        p[Keys.lock] = next.appLockEnabled
        p[Keys.privateNotifications] = next.hidePrivateNotifications
        if (next.reducedMotionOverride == null) p.remove(Keys.reducedMotion) else p[Keys.reducedMotion] = next.reducedMotionOverride
    }
    suspend fun markFirstReceipt(receipt: SaveReceipt) = update { it.copy(firstSaveReceiptId = receipt.memoryId, onboardingStep = "first_save") }
}
