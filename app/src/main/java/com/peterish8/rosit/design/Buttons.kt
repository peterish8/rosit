package com.peterish8.rosit.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
private fun ButtonLabel(text: String, @DrawableRes icon: Int?, loading: Boolean, scale: Float = 1f) {
    Row(modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }, verticalAlignment = Alignment.CenterVertically) {
        if (loading) {
            if (!LocalReducedMotion.current) {
                CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                Spacer(Modifier.width(RositSpace.xs))
            }
        } else if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp))
            Spacer(Modifier.width(RositSpace.xs))
        }
        Text(withTamilFallback(text), textAlign = TextAlign.Center)
    }
}

/** The one cherry action per screen. [loading] blocks repeat taps while work is in flight. */
@Composable
fun RositPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    @DrawableRes icon: Int? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val scale by animateFloatAsState(if (pressed && !reduced) 0.96f else 1f, RositMotion.spec(RositMotion.PRESS, reduced), label = "primaryPress")
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = RositShape.button,
        border = if (focused) BorderStroke(3.dp, RositTheme.colors.focus) else null,
        interactionSource = interaction,
        modifier = modifier
            .heightIn(min = RositSize.button)
            .semantics { if (loading) stateDescription = "In progress" },
    ) { ButtonLabel(text, icon, loading, scale) }
}

@Composable
fun RositSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = RositTheme.colors
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val scale by animateFloatAsState(if (pressed && !reduced) 0.96f else 1f, RositMotion.spec(RositMotion.PRESS, reduced), label = "secondaryPress")
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RositShape.button,
        border = BorderStroke(
            if (focused) 3.dp else 1.dp,
            when {
                focused -> colors.focus
                enabled -> colors.outline
                else -> colors.divider
            },
        ),
        interactionSource = interaction,
        modifier = modifier.heightIn(min = RositSize.button),
    ) { ButtonLabel(text, icon, loading = false, scale = scale) }
}

@Composable
fun RositTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    TextButton(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = RositSize.minTarget)) {
        Text(withTamilFallback(text), textAlign = TextAlign.Center)
    }
}

/** 48dp icon target. [label] is read by TalkBack and is required. */
@Composable
fun RositIconButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(RositSize.minTarget)) {
        Icon(painterResource(icon), contentDescription = label, Modifier.size(RositSize.icon))
    }
}
