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
    val appLockEnabled: Boolean = false,
    val reducedMotionOverride: Boolean? = null,
    val quickCameraShortcut: Boolean = false,
    val useRositPin: Boolean = false,
    val screenshotsAllowed: Boolean = false,
)

class RositPreferenceStore(private val context: Context) {
    private object Keys {
        val onboarding = stringPreferencesKey("onboarding_step")
        val lock = booleanPreferencesKey("app_lock_enabled")
        val reducedMotion = booleanPreferencesKey("reduced_motion_override")
        val quickCamera = booleanPreferencesKey("quick_camera_shortcut")
        val useRositPin = booleanPreferencesKey("app_lock_uses_rosit_pin")
        val screenshots = booleanPreferencesKey("allow_screenshots")
    }
    private fun decode(p: Preferences) = RositPreferences(
        onboardingStep = p[Keys.onboarding] ?: "welcome",
        appLockEnabled = p[Keys.lock] ?: false,
        reducedMotionOverride = p[Keys.reducedMotion],
        quickCameraShortcut = p[Keys.quickCamera] ?: false,
        useRositPin = p[Keys.useRositPin] ?: false,
        screenshotsAllowed = p[Keys.screenshots] ?: false,
    )
    val preferences: Flow<RositPreferences> = context.rositDataStore.data.map(::decode)
    suspend fun current(): RositPreferences = preferences.first()
    suspend fun update(block: (RositPreferences) -> RositPreferences) = context.rositDataStore.edit { p ->
        val next = block(decode(p))
        p[Keys.onboarding] = next.onboardingStep
        p[Keys.lock] = next.appLockEnabled
        p[Keys.quickCamera] = next.quickCameraShortcut
        p[Keys.useRositPin] = next.useRositPin
        p[Keys.screenshots] = next.screenshotsAllowed
        if (next.reducedMotionOverride == null) p.remove(Keys.reducedMotion) else p[Keys.reducedMotion] = next.reducedMotionOverride
    }
}
