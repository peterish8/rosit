package com.peterish8.rosit.v2

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/** What a hand feels. Android's own touch feedback, so the phone's setting for it always wins and no permission is needed. */
enum class Touch {
    /** Something was picked, or passed by. */
    Tick,
    /** Something came to rest where it belongs. */
    Land,
    /** A memory is kept. */
    Kept,
    /** Not that one. */
    No;

    fun on(view: View) = view.performHapticFeedback(when (this) {
        Tick -> HapticFeedbackConstants.CLOCK_TICK
        Land -> HapticFeedbackConstants.CONTEXT_CLICK
        Kept -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        No -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
    })
}
