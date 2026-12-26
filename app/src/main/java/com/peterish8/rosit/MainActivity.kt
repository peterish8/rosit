package com.peterish8.rosit

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.peterish8.rosit.features.keepsakes.KeepsakeWidgetProvider
import com.peterish8.rosit.v2.AppModel
import com.peterish8.rosit.v2.CreateModel
import com.peterish8.rosit.v2.Gate
import com.peterish8.rosit.v2.CHOOSE
import com.peterish8.rosit.v2.GUEST
import com.peterish8.rosit.v2.Rosit
import com.peterish8.rosit.v2.Stage
import com.peterish8.rosit.v2.V2Store

class MainActivity : FragmentActivity() {
    private val app by viewModels<AppModel>()
    private val create by viewModels<CreateModel>()
    private val stage by lazy { Stage(app, create) }
    private var incoming by mutableStateOf<Intent?>(null)
    private var unlocked by mutableStateOf(false)
    /** Goes up each time Rosit locks, so an answer to an older question opens nothing. */
    private var generation by mutableIntStateOf(0)
    private var prompt: BiometricPrompt? = null

    private val off = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            window.addFlags(FLAG_SECURE)
            // A dark screen leaves what is shared, whether or not Rosit has a lock.
            app.leaveShared()
            if (app.settings?.appLockEnabled == false) return
            create.flush()
            shut()
            stage.wipe()
        }
    }
    private fun shut() { unlocked = false; generation++; prompt?.cancelAuthentication() }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); incoming = intent }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        window.addFlags(FLAG_SECURE)
        ContextCompat.registerReceiver(this, off, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        if (savedInstanceState == null) incoming = intent
        setContent {
            val settings = app.settings ?: return@setContent
            val locked = settings.appLockEnabled && !unlocked
            val prefs by V2Store.watch(this).collectAsState()
            val private = locked || !settings.screenshotsAllowed || app.route.substringBefore('/') in setOf("pin", "screenshots", "backup", "shared", GUEST, CHOOSE)
            SideEffect { if (private) window.addFlags(FLAG_SECURE) else window.clearFlags(FLAG_SECURE) }
            // Turning the lock on does not lock the hands that just did it.
            LaunchedEffect(settings.appLockEnabled) { if (!settings.appLockEnabled) unlocked = true }
            val now = generation
            Rosit(stage, prefs, settings, settings.reducedMotionOverride == true || !ValueAnimator.areAnimatorsEnabled(),
                Gate(locked, settings.useRositPin, { answer -> ask { if (now == generation) answer(it) } }, { if (now == generation) unlocked = true }, ::shut), incoming, { incoming = null })
        }
    }

    /** The phone's own lock, for owners who chose that instead of a Rosit PIN. An empty answer means yes. */
    private fun ask(answer: (String) -> Unit) {
        prompt = BiometricPrompt(this, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = answer("")
            override fun onAuthenticationError(code: Int, reason: CharSequence) = answer(reason.toString().ifBlank { "Rosit is locked" })
        }).also { it.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Rosit").setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL).build()) }
    }

    override fun onStop() { super.onStop(); val here = applicationContext; kotlin.concurrent.thread { runCatching { KeepsakeWidgetProvider.refresh(here) } } }
    override fun onDestroy() { unregisterReceiver(off); super.onDestroy() }
}
