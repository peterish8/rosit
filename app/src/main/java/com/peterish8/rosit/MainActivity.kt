package com.peterish8.rosit

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import com.peterish8.rosit.ui.AppViewModel
import com.peterish8.rosit.ui.LockSession
import com.peterish8.rosit.ui.RositRoot
import com.peterish8.rosit.ui.RositRoutes

/** FragmentActivity is required by BiometricPrompt. */
class MainActivity : FragmentActivity() {
    private val app: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Create the session before the first stop so leaving the app always locks it.
        LockSession.shared
        if (savedInstanceState == null) offer(intent)
        setContent { RositRoot(app) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        offer(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) LockSession.shared.onWindowFocused()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        LockSession.shared.onInteraction()
    }

    /** Routes are validated here and only followed once the lock gate has opened. */
    private fun offer(intent: Intent) {
        app.offerRoute(RositRoutes.parse(intent.dataString ?: intent.getStringExtra(RositRoutes.EXTRA)))
    }
}
