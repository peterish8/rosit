package com.peterish8.rosit

import android.animation.ValueAnimator
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Color
import android.os.*
import android.service.quicksettings.TileService
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.peterish8.rosit.data.RositPreferenceStore
import com.peterish8.rosit.v2.*
import kotlinx.coroutines.*

open class QuickTile:TileService() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
    override fun onDestroy(){ scope.cancel(); super.onDestroy() }
    // API 26–33 lack the PendingIntent overload.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        unlockAndRun {
            scope.launch {
                if(!RositPreferenceStore(this@QuickTile).current().quickCameraShortcut) {
                    android.widget.Toast.makeText(this@QuickTile,"Turn on Quick Camera in Rosit settings.",android.widget.Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val open=Intent(this@QuickTile,QuickActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                if(Build.VERSION.SDK_INT>=34) startActivityAndCollapse(PendingIntent.getActivity(this@QuickTile,0,open,PendingIntent.FLAG_IMMUTABLE))
                else startActivityAndCollapse(open)
            }
        }
    }
}

/** A photo and a few words, without opening the library. Nothing that was kept before is ever read here. */
class QuickActivity : FragmentActivity() {
    private val app by viewModels<AppModel>()
    private val c by viewModels<CreateModel>()
    private val stage by lazy { Stage(app, c) }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        lifecycleScope.launch {
            val settings = RositPreferenceStore(this@QuickActivity).current()
            if (!settings.quickCameraShortcut) { finish(); return@launch }
            c.captureOnly = true
            if (state == null || c.state.empty) { c.begin(); app.reset("cam") }
            setContent {
                Rosit(stage, V2Store.now(this@QuickActivity).let { V2Prefs(light = 4, fast = it.fast, touch = it.touch) }, settings, settings.reducedMotionOverride == true || !ValueAnimator.areAnimatorsEnabled(), quick = true, leave = { finishAndRemoveTask() })
            }
        }
    }
    override fun onStop() {
        super.onStop()
        // A permission question or the photo picker does not stop this screen; leaving it does, and the draft is kept.
        if (!isChangingConfigurations && !isFinishing) lifecycleScope.launch { c.store(); finishAndRemoveTask() }
    }
}
