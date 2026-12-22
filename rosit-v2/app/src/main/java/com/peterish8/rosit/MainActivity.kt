package com.peterish8.rosit

import android.content.*
import android.os.Bundle
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.peterish8.rosit.v2.*

class MainActivity : FragmentActivity() {
    private val app by viewModels<AppModel>()
    private var incoming by mutableStateOf<Intent?>(null)
    private var unlocked by mutableStateOf(false)
    private var generation by mutableIntStateOf(0)
    private val off = object: BroadcastReceiver() {
        override fun onReceive(context:Context, intent:Intent) {
            window.addFlags(FLAG_SECURE)
            unlocked=false
            generation++
        }
    }

    override fun onNewIntent(intent:Intent) {
        super.onNewIntent(intent)
        incoming=intent
    }

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle=androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        window.addFlags(FLAG_SECURE)
        ContextCompat.registerReceiver(this,off,IntentFilter(Intent.ACTION_SCREEN_OFF),ContextCompat.RECEIVER_NOT_EXPORTED)
        if(savedInstanceState==null) incoming=intent
        setContent {
            val s=app.settings ?: return@setContent
            val locked=s.appLockEnabled && !unlocked
            val p by V2Store.watch(this).collectAsState()
            val secure=locked || !s.screenshotsAllowed || app.route in listOf("pin","screenshots","backup")
            SideEffect { if(secure) window.addFlags(FLAG_SECURE) else window.clearFlags(FLAG_SECURE) }
            CompositionLocalProvider(Quiet provides (s.reducedMotionOverride==true || !android.animation.ValueAnimator.areAnimatorsEnabled())) {
                if(locked) key(generation) {
                    val token=generation
                    Sky(p)
                    Unlock(this,s.useRositPin) { if(token==generation) unlocked=true }
                } else {
                    Rosit(app,viewModel(),p,incoming) { incoming=null }
                }
            }
        }
    }

    override fun onDestroy() { unregisterReceiver(off); super.onDestroy() }
}

