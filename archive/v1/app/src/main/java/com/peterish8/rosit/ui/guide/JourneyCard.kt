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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositSupportText
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTheme
import kotlinx.coroutines.delay

/** The host owns all navigation; every step remains independently tappable. */
@Composable
fun JourneyCard(controller: JourneyController, facts: JourneyFacts, onStep: (JourneyStep) -> Unit, modifier: Modifier = Modifier) {
    val progress = JourneyProgress(facts, controller.preferences)
    val nextStep = progress.next
    val complete = nextStep == null
    LaunchedEffect(complete, controller.visible) {
        if (complete && controller.visible) {
            delay(1_400)
            controller.finish()
        }
    }
    if (!controller.visible) return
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
                when {
                    complete -> Text(
                        "All done",
                        Modifier.fillMaxWidth().semantics { heading(); liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    controller.preferences.minimized -> {
                        Text("Next: ${nextStep?.title.orEmpty()}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 2)
                        RositTextButton("Show", controller::show)
                    }
                    else -> {
                        Column(Modifier.weight(1f)) {
                            Text("A little guide", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                            RositSupportText("${progress.completedCount} of 5", maxLines = 1)
                        }
                        RositTextButton("Minimize", controller::minimize)
                    }
                }
            }
            when {
                complete -> Unit
                controller.preferences.minimized -> RositTextButton("Remind me later", controller::remindMeLater, Modifier.fillMaxWidth())
                else -> nextStep?.let { step ->
                    Row(horizontalArrangement = Arrangement.spacedBy(RositSpace.s), verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 2.dp).size(22.dp).border(BorderStroke(2.dp, colors.accent), RoundedCornerShape(6.dp)))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
                            Text("NEXT UP", style = MaterialTheme.typography.labelSmall, color = colors.accent)
                            Text(step.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            RositSupportText(step.hint)
                        }
                    }
                    RositPrimaryButton(step.action, { onStep(step) }, Modifier.fillMaxWidth())
                }
            }
            if (nextStep == JourneyStep.AddMedia && !controller.preferences.minimized) RositTextButton("Skip photo or voice", controller::skipOptionalMedia, Modifier.fillMaxWidth())
            controller.error?.let {
                RositSupportText(it, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
