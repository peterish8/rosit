package com.peterish8.rosit

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import com.peterish8.rosit.features.craft.QUICK_CAMERA_ACTION
import com.peterish8.rosit.features.craft.QUICK_CAMERA_ROUTE
import com.peterish8.rosit.ui.AppViewModel
import com.peterish8.rosit.ui.RositRoot
import com.peterish8.rosit.ui.RositRoutes

/** FragmentActivity is required by BiometricPrompt. */
class MainActivity : FragmentActivity() {
    private val app: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        if (savedInstanceState == null) offer(intent)
        setContent { RositRoot(app) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        offer(intent)
    }

    /** Routes are validated here and only followed once the lock gate has opened. */
    private fun offer(intent: Intent) {
        app.offerRoute(
            if (intent.action == QUICK_CAMERA_ACTION) QUICK_CAMERA_ROUTE
            else RositRoutes.parse(intent.dataString ?: intent.getStringExtra(RositRoutes.EXTRA)),
        )
    }
}
