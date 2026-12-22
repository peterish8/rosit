package com.peterish8.rosit.design

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/** Semantic events only. Fire Confirm after persistence succeeds, never on tap. */
enum class RositHaptic { Selection, Pickup, Drop, Confirm, Reject, RecordStart, RecordStop }

/** Uses View.performHapticFeedback so system haptic settings apply; no VIBRATE permission. */
class RositHaptics internal constructor(private val view: View) {
    fun perform(event: RositHaptic) {
        val modern = Build.VERSION.SDK_INT >= 30
        val constant = when (event) {
            RositHaptic.Selection -> HapticFeedbackConstants.CLOCK_TICK
            RositHaptic.Pickup -> HapticFeedbackConstants.LONG_PRESS
            RositHaptic.Drop ->
                if (modern) HapticFeedbackConstants.GESTURE_END else HapticFeedbackConstants.CONTEXT_CLICK
            RositHaptic.Confirm ->
                if (modern) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK
            RositHaptic.Reject ->
                if (modern) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
            RositHaptic.RecordStart, RositHaptic.RecordStop -> HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(constant)
    }
}

@Composable
fun rememberRositHaptics(): RositHaptics {
    val view = LocalView.current
    return remember(view) { RositHaptics(view) }
}
