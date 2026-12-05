package com.peterish8.rosit.features.craft

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.peterish8.rosit.design.LocalReducedMotion
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositTheme
import kotlinx.coroutines.launch

/** Save action must return true only after repository commit; failure never announces success. */
@Composable
fun PhotoTuck(onCommit: suspend () -> Boolean, onDone: () -> Unit) {
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val reduced = LocalReducedMotion.current
    val scale by animateFloatAsState(if (saved && !reduced) 0.92f else 1f, spring(), label = "photo-tuck")
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }, verticalArrangement = Arrangement.spacedBy(com.peterish8.rosit.design.RositSpace.s)) {
        Text(when { saved -> "Tucked safely into your memories"; failed -> "It didn’t save yet. Your photo is still here."; else -> "Ready to keep this moment?" }, Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, color = RositTheme.colors.ink)
        RositPrimaryButton(if (saved) "Done" else "Save memory", {
            if (saved) onDone() else if (!saving) scope.launch {
                saving = true; failed = false
                val committed = runCatching { onCommit() }.getOrDefault(false)
                saving = false
                if (committed) saved = true else failed = true
            }
        }, Modifier.fillMaxWidth(), enabled = !saving, loading = saving)
    }
}
