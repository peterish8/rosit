package com.peterish8.rosit.features.craft

import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.peterish8.rosit.data.RositPreferenceStore
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.ui.EditorViewModel
import com.peterish8.rosit.ui.LockSession

/** A private, capture-only entry point. It never opens the library or existing drafts. */
class QuickCaptureActivity : FragmentActivity() {
    private val editor: EditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        editor.openFreshCapture()
        setContent {
            val context = LocalContext.current
            val store = remember(context) { RositPreferenceStore(context.applicationContext) }
            val preferences by store.preferences.collectAsStateWithLifecycle(initialValue = null)
            val settings = preferences ?: return@setContent
            val unlocked by LockSession.shared.unlocked.collectAsStateWithLifecycle()
            SideEffect {
                if (settings.screenshotsAllowed && (!settings.appLockEnabled || unlocked)) {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            RositTheme(darkTheme = isSystemInDarkTheme(), reducedMotion = settings.reducedMotionOverride == true ||
                com.peterish8.rosit.design.rememberSystemReducedMotion()) {
                QuickCameraScreen(editor, onClose = {
                    editor.closeFreshCapture { finish() }
                }, onSaved = {
                    Toast.makeText(applicationContext, "Memory saved", Toast.LENGTH_SHORT).show()
                    finish()
                })
            }
        }
    }
}
