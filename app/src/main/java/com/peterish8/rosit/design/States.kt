package com.peterish8.rosit.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
private fun StateColumn(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(RositSpace.l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) { content() }
}

/** [announce] makes the title a polite live region so state changes are read once. */
@Composable
private fun StateText(title: String, message: String?, announce: Boolean) {
    Text(
        withTamilFallback(title),
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center,
        color = RositTheme.colors.ink,
        modifier = Modifier.semantics { if (announce) liveRegion = LiveRegionMode.Polite },
    )
    if (message != null) {
        Text(withTamilFallback(message), textAlign = TextAlign.Center, color = RositTheme.colors.mutedInk)
    }
}

/** Reduced motion replaces the spinner with a static bar; the label carries the meaning. */
@Composable
fun RositLoadingState(label: String, modifier: Modifier = Modifier) {
    StateColumn(modifier) {
        if (LocalReducedMotion.current) {
            LinearProgressIndicator(progress = { 0.5f }, Modifier.size(width = 96.dp, height = 4.dp))
        } else {
            CircularProgressIndicator()
        }
        Text(
            label,
            textAlign = TextAlign.Center,
            color = RositTheme.colors.ink,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
fun RositEmptyState(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StateColumn(modifier) {
        RositFlower(Modifier.size(72.dp))
        StateText(title, message, announce = false)
        RositPrimaryButton(actionLabel, onAction)
    }
}

@Composable
fun RositErrorState(
    title: String,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    retryLabel: String = "Retry",
) {
    StateColumn(modifier) {
        Icon(
            painterResource(RositIcons.Warning),
            contentDescription = "Error",
            Modifier.size(40.dp),
            tint = RositTheme.colors.error,
        )
        StateText(title, message, announce = true)
        RositSecondaryButton(retryLabel, onRetry)
    }
}

/** Show only after persistence succeeds. */
@Composable
fun RositSuccessState(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    StateColumn(modifier) {
        Icon(
            painterResource(RositIcons.Check),
            contentDescription = null,
            Modifier.size(40.dp),
            tint = RositTheme.colors.success,
        )
        StateText(title, message, announce = true)
        if (actionLabel != null) RositPrimaryButton(actionLabel, onAction)
    }
}
