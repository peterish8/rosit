package com.peterish8.rosit.design

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/** Small, muted supporting copy. Keep essential actions and state in primary text instead. */
@Composable
fun RositSupportText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color? = null,
    maxLines: Int = 2,
    textAlign: TextAlign? = null,
) {
    Text(
        withTamilFallback(text),
        modifier = modifier,
        style = RositTheme.type.metadata,
        color = color ?: RositTheme.colors.mutedInk,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
    )
}
