package com.peterish8.rosit.ui

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.peterish8.rosit.data.RositPreferences
import com.peterish8.rosit.design.RositFlower
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Shared by private entry points until the phone screen turns off or the process exits. */
class LockSession {
    private val unlockedState = MutableStateFlow(false)
    val unlocked = unlockedState.asStateFlow()
    private var watchingScreen = false

    fun unlock() {
        unlockedState.value = true
    }

    fun lock() {
        unlockedState.value = false
    }

    fun watchScreen(context: Context) {
        if (watchingScreen) return
        ContextCompat.registerReceiver(
            context.applicationContext,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (intent.action == Intent.ACTION_SCREEN_OFF) lock()
                }
            },
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        watchingScreen = true
    }

    companion object {
        val shared = LockSession()
    }
}

object DeviceUnlock {
    private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    fun isAvailable(context: Context): Boolean {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (keyguard?.isDeviceSecure != true) return false
        // Below API 30 canAuthenticate cannot see a PIN-only device; the keyguard answer is enough there.
        return android.os.Build.VERSION.SDK_INT < 30 ||
            BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun prompt(activity: FragmentActivity, title: String, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        if (!isAvailable(activity)) {
            onFailure("Set up a screen lock in Android settings to use app lock.")
            return
        }
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onFailure(errString.toString())
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle("Use your screen lock")
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
    }
}

/**
 * Renders [content] only when app lock is off or the session is unlocked. Null preferences mean
 * preferences are still loading: nothing private is composed until the answer is known.
 */
@Composable
fun LockGate(preferences: RositPreferences?, content: @Composable () -> Unit) {
    if (preferences == null) return
    val activity = LocalActivity.current as FragmentActivity
    val session = LockSession.shared
    val unlocked by session.unlocked.collectAsStateWithLifecycle()
    val saved = rememberSaveableStateHolder()
    val locked = preferences.appLockEnabled && !unlocked
    val secure = locked || !preferences.screenshotsAllowed

    DisposableEffect(activity, preferences.appLockEnabled, secure) {
        if (preferences.appLockEnabled) session.watchScreen(activity)
        if (secure) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { }
    }

    if (locked) LockScreen(activity, preferences.useRositPin) else saved.SaveableStateProvider("private") { content() }
}

@Composable
private fun LockScreen(activity: FragmentActivity, useRositPin: Boolean) {
    var message by remember { mutableStateOf<String?>(null) }
    fun unlock() {
        message = null
        DeviceUnlock.prompt(activity, "Unlock rosit", { LockSession.shared.unlock() }, { message = it })
    }
    LaunchedEffect(useRositPin) { if (!useRositPin) unlock() }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(RositSpace.gutter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RositSpace.m, Alignment.CenterVertically),
    ) {
        RositFlower(Modifier.size(72.dp))
        Text("rosit is locked", style = MaterialTheme.typography.titleLarge)
        if (useRositPin) {
            RositPinForm(RositPinMode.Verify, LockSession.shared::unlock)
            return@Column
        }
        message?.let { Text(it, textAlign = TextAlign.Center) }
        RositPrimaryButton("Unlock", { unlock() })
        if (!DeviceUnlock.isAvailable(activity)) {
            RositTextButton("Open security settings", {
                activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            })
        }
    }
}
