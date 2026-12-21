package com.peterish8.rosit.features.craft

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.peterish8.rosit.R
import com.peterish8.rosit.data.RositPreferenceStore
import com.peterish8.rosit.design.RositSupportText
import com.peterish8.rosit.design.RositTextButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

internal const val QUICK_CAMERA_ACTION = "com.peterish8.rosit.action.QUICK_CAMERA"
internal const val QUICK_CAMERA_ROUTE = "quick-camera-shortcut"

class QuickCameraTile : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listening: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        listening?.cancel()
        listening = scope.launch {
            RositPreferenceStore(applicationContext).preferences.collect { preferences ->
                qsTile?.apply {
                    state = if (preferences.quickCameraShortcut) Tile.STATE_ACTIVE else Tile.STATE_UNAVAILABLE
                    updateTile()
                }
            }
        }
    }

    override fun onStopListening() {
        listening?.cancel()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val open = Runnable {
            scope.launch {
                if (!RositPreferenceStore(applicationContext).current().quickCameraShortcut) return@launch
                val launch = Intent(this@QuickCameraTile, QuickCaptureActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (Build.VERSION.SDK_INT >= 34) {
                    startActivityAndCollapse(PendingIntent.getActivity(
                        this@QuickCameraTile, 0, launch, PendingIntent.FLAG_IMMUTABLE,
                    ))
                } else {
                    launchBeforeAndroid14(launch)
                }
            }
        }
        if (isLocked) unlockAndRun(open) else open.run()
    }

    // Android 8–13 expose only the Intent overload. The caller uses PendingIntent on Android 14+.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun launchBeforeAndroid14(launch: Intent) = startActivityAndCollapse(launch)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

@Composable
internal fun QuickCameraTileSetup() {
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    RositSupportText("Swipe down from the top of your screen to see the tile. On Samsung, swipe down again or from the top right, then tap Edit to add Quick Camera.")
    if (Build.VERSION.SDK_INT >= 33) {
        RositTextButton("Add Quick Settings tile", {
            val manager = context.getSystemService(StatusBarManager::class.java)
            manager?.requestAddTileService(
                ComponentName(context, QuickCameraTile::class.java),
                context.getString(R.string.quick_camera_tile),
                Icon.createWithResource(context, R.drawable.ic_quick_camera_tile),
                ContextCompat.getMainExecutor(context),
            ) { result ->
                message = when (result) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED,
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Quick Camera is in Android Quick Settings."
                    else -> "Swipe down to open your panel, tap Edit, and add Quick Camera."
                }
            }
        })
        message?.let { RositSupportText(it) }
    } else {
        RositSupportText("In the swipe-down panel, tap Edit and add Quick Camera.")
    }
}
