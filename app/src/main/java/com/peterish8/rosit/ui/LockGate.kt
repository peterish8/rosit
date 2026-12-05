package com.peterish8.rosit.ui

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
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
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.peterish8.rosit.design.RositFlower
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide unlock state shared by every private entry point. A new process always starts locked.
 * Leaving the app locks it, except for a bounded window while a system picker or permission screen
 * that we opened ourselves is in front.
 */
class LockSession(private val clock: () -> Long) {
    private val unlockedState = MutableStateFlow(false)
    val unlocked = unlockedState.asStateFlow()

    private var externalSince: Long? = null
    private var lastInteraction = 0L

    /** Set while recording, so a quiet hands-off recording is not interrupted by the idle lock. */
    var busy = false

    fun unlock() {
        externalSince = null
        lastInteraction = clock()
        unlockedState.value = true
    }

    fun lock() {
        externalSince = null
        unlockedState.value = false
    }

    /** Call right before opening a picker, permission dialog or document chooser. */
    fun expectExternal() {
        externalSince = clock()
    }

    /**
     * One of our windows has focus again, so any overlay we opened is gone. Without this, a dialog
     * that never stopped the app would leave the exemption in place for the next real departure.
     */
    fun onWindowFocused() {
        externalSince = null
    }

    fun onBackground() {
        if (externalSince == null) lock()
    }

    fun onForeground() {
        val since = externalSince ?: return
        externalSince = null
        if (clock() - since > EXTERNAL_GRACE_MS) lock() else lastInteraction = clock()
    }

    fun onInteraction() {
        lastInteraction = clock()
    }

    fun lockIfIdle() {
        if (!busy && unlockedState.value && clock() - lastInteraction >= IDLE_MS) lock()
    }

    companion object {
        const val EXTERNAL_GRACE_MS = 3 * 60_000L
        const val IDLE_MS = 2 * 60_000L

        val shared: LockSession by lazy {
            LockSession(SystemClock::elapsedRealtime).also { session ->
                ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                    override fun onStart(owner: LifecycleOwner) = session.onForeground()
                    override fun onStop(owner: LifecycleOwner) = session.onBackground()
                })
            }
        }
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
        // Older devices confirm the credential on a separate screen.
        LockSession.shared.expectExternal()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
    }
}

/**
 * Renders [content] only when app lock is off or the session is unlocked. [lockEnabled] null means
 * preferences are still loading: nothing private is composed until the answer is known.
 */
@Composable
fun LockGate(lockEnabled: Boolean?, content: @Composable () -> Unit) {
    if (lockEnabled == null) return
    val activity = LocalActivity.current as FragmentActivity
    val session = LockSession.shared
    val unlocked by session.unlocked.collectAsStateWithLifecycle()
    val saved = rememberSaveableStateHolder()

    DisposableEffect(lockEnabled) {
        if (lockEnabled) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { }
    }
    LaunchedEffect(lockEnabled, unlocked) {
        while (lockEnabled && unlocked) {
            delay(5_000)
            session.lockIfIdle()
        }
    }

    if (lockEnabled && !unlocked) LockScreen(activity) else saved.SaveableStateProvider("private") { content() }
}

@Composable
private fun LockScreen(activity: FragmentActivity) {
    var message by remember { mutableStateOf<String?>(null) }
    fun unlock() {
        message = null
        DeviceUnlock.prompt(activity, "Unlock rosit", { LockSession.shared.unlock() }, { message = it })
    }
    LaunchedEffect(Unit) { unlock() }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(RositSpace.gutter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RositSpace.m, Alignment.CenterVertically),
    ) {
        RositFlower(Modifier.size(72.dp))
        Text("rosit is locked", style = MaterialTheme.typography.titleLarge)
        message?.let { Text(it, textAlign = TextAlign.Center) }
        RositPrimaryButton("Unlock", { unlock() })
        if (!DeviceUnlock.isAvailable(activity)) {
            RositTextButton("Open security settings", {
                activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            })
        }
    }
}
