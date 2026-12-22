package com.peterish8.rosit

import android.app.PendingIntent
import android.content.Intent
import android.os.*
import android.service.quicksettings.TileService
import android.view.WindowManager
import androidx.activity.compose.setContent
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

class QuickActivity:FragmentActivity() {
    private val c by viewModels<CreateModel>()
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        lifecycleScope.launch {
            if(!RositPreferenceStore(this@QuickActivity).current().quickCameraShortcut) { finish(); return@launch }
            c.captureOnly=true
            if(state==null || c.state.empty) c.begin()
            setContent {
                Sky(V2Prefs(light=4,movement=0f))
                Capture(c,null,V2Prefs()){ finishAndRemoveTask() }
            }
        }
    }
    override fun onStop() {
        super.onStop()
        if(!isChangingConfigurations && !isFinishing) {
            lifecycleScope.launch { c.store(); finishAndRemoveTask() }
        }
    }
}

