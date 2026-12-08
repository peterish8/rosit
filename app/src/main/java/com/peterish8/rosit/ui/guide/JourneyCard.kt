package com.peterish8.rosit.ui.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTheme

/** The host owns all navigation; every step remains independently tappable. */
@Composable
fun JourneyCard(controller: JourneyController, facts: JourneyFacts, onStep: (JourneyStep) -> Unit, modifier: Modifier = Modifier) {
    if (!controller.visible) return
    val progress = JourneyProgress(facts, controller.preferences)
    val nextStep = progress.next
    val sharingOptionsOpened = progress.next == JourneyStep.SharePostcard && controller.preferences.chooserOpened
    var minimized by rememberSaveable { mutableStateOf(false) }
    val colors = RositTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RositShape.memoryCard,
        color = colors.softSurface,
        contentColor = colors.onSoftSurface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(Modifier.padding(horizontal = RositSpace.m, vertical = RositSpace.s), verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("A little guide", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text("${progress.completedCount} of 5 steps explored", style = MaterialTheme.typography.bodySmall)
                }
                RositTextButton(if (minimized) "Show" else "Minimize", { minimized = !minimized })
            }
            if (minimized) {
                nextStep?.let { Text("Next: ${it.title}", style = MaterialTheme.typography.bodyMedium) }
                RositTextButton("Remind me later", controller::remindMeLater, Modifier.fillMaxWidth())
            } else {
                when {
                    sharingOptionsOpened -> {
                        Text("Share options opened. Delivery is unknown.", style = MaterialTheme.typography.bodyMedium)
                        Text("Android doesn’t tell rosit whether a recipient received it.", style = MaterialTheme.typography.bodySmall)
                        RositTextButton("Try sharing again", { onStep(JourneyStep.SharePostcard) }, Modifier.fillMaxWidth())
                    }
                    nextStep != null -> {
                        val step = nextStep
                        Row(horizontalArrangement = Arrangement.spacedBy(RositSpace.s), verticalAlignment = Alignment.Top) {
                            Box(Modifier.padding(top = 2.dp).size(22.dp).border(BorderStroke(2.dp, colors.accent), RoundedCornerShape(6.dp)))
                            Column(verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
                                Text("NEXT UP", style = MaterialTheme.typography.labelSmall, color = colors.accent)
                                Text(step.title, style = MaterialTheme.typography.titleSmall)
                                Text(step.hint, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        RositTextButton(step.action, { onStep(step) }, Modifier.fillMaxWidth())
                    }
                    else -> Text("You’ve explored each step.", style = MaterialTheme.typography.bodyMedium)
                }
                if (nextStep == JourneyStep.AddMedia) RositTextButton("Skip photo or voice", controller::skipOptionalMedia, Modifier.fillMaxWidth())
                controller.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                RositTextButton("Remind me later", controller::remindMeLater, Modifier.fillMaxWidth())
            }
        }
    }
}
