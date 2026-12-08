package com.peterish8.rosit.ui.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTheme

/** The host owns all navigation; every step remains independently tappable. */
@Composable
fun JourneyCard(controller: JourneyController, facts: JourneyFacts, onStep: (JourneyStep) -> Unit, modifier: Modifier = Modifier) {
    if (!controller.visible) return
    val progress = JourneyProgress(facts, controller.preferences)
    val sharingOptionsOpened = progress.next == JourneyStep.SharePostcard && controller.preferences.chooserOpened
    var expanded by rememberSaveable { mutableStateOf(false) }
    Surface(modifier.fillMaxWidth(), shape = RositShape.memoryCard, color = RositTheme.colors.surface) {
        Column(Modifier.padding(RositSpace.m), verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
            Text("A little guide", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text("${progress.completedCount} of 5 steps explored", style = MaterialTheme.typography.bodySmall)
            if (sharingOptionsOpened) {
                Text("Share options opened. Choose an app to send your postcard; rosit can’t confirm delivery.", style = MaterialTheme.typography.bodyMedium)
            } else progress.next?.let { Text(it.hint, style = MaterialTheme.typography.bodyMedium) }
                ?: Text("Share options opened. Choose an app to send your postcard; rosit cannot confirm delivery.")
            val shown = if (expanded) JourneyStep.entries else listOfNotNull(progress.next)
            shown.forEach { step ->
                val index = JourneyStep.entries.indexOf(step)
                val status = when {
                    step == JourneyStep.SharePostcard && controller.preferences.chooserOpened -> "Options opened, delivery unknown"
                    step == JourneyStep.AddMedia && controller.preferences.mediaSkipped && !facts.bucketMemoryHasMedia -> "Skipped, optional"
                    progress.complete(step) -> "Complete"
                    step == JourneyStep.AddMedia -> "Optional"
                    step == progress.next -> "Next"
                    else -> "Not yet complete"
                }
                RositTextButton("${index + 1}. ${step.title} — $status", { onStep(step) },
                    Modifier.fillMaxWidth().semantics { stateDescription = status })
            }
            if (progress.next != null) RositTextButton(if (expanded) "Show less" else "See all five steps", { expanded = !expanded })
            if (progress.next == JourneyStep.AddMedia) RositTextButton("Skip photo or voice for now", controller::skipOptionalMedia)
            controller.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            val canClose = progress.next == null || sharingOptionsOpened
            RositTextButton(if (canClose) "Close guide" else "Remind me later", {
                if (canClose) controller.stop() else controller.remindMeLater()
            })
        }
    }
}
