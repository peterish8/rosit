@file:OptIn(ExperimentalTextApi::class)

package com.peterish8.rosit.design

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.peterish8.rosit.R

private val Weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

private fun variableFamily(res: Int, vararg extra: FontVariation.Setting) = FontFamily(
    Weights.map { weight ->
        Font(
            resId = res,
            weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight), *extra),
        )
    },
)

val Fraunces: FontFamily = variableFamily(R.font.fraunces, FontVariation.Setting("opsz", 36f))
val DmSans: FontFamily = variableFamily(R.font.dm_sans, FontVariation.Setting("opsz", 14f))
/** Decorative captions only. Never for actions or essential content. */
val Caveat: FontFamily = variableFamily(R.font.caveat)
val NotoSansTamil: FontFamily = variableFamily(R.font.noto_sans_tamil)

private fun isTamil(c: Char) = c in '஀'..'௿'

/**
 * Applies the bundled Noto Sans Tamil to Tamil runs. Compose has no per-glyph fallback inside a
 * FontFamily, so pass user or localized text through this where bundled rendering matters.
 */
fun withTamilFallback(text: String): AnnotatedString {
    if (text.none(::isTamil)) return AnnotatedString(text)
    return buildAnnotatedString {
        var start = 0
        while (start < text.length) {
            val tamil = isTamil(text[start])
            var end = start + 1
            while (end < text.length && isTamil(text[end]) == tamil) end++
            val run = text.substring(start, end)
            if (tamil) withStyle(SpanStyle(fontFamily = NotoSansTamil)) { append(run) } else append(run)
            start = end
        }
    }
}

private fun display(size: Int, weight: FontWeight = FontWeight.Medium) = TextStyle(
    fontFamily = Fraunces, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.25f).sp,
)

private fun sans(size: Int, weight: FontWeight, line: Int) = TextStyle(
    fontFamily = DmSans, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp,
)

/**
 * displayLarge = wordmark, displaySmall = Dear You / editorial, headlineMedium = screen title,
 * titleLarge = section, titleMedium = bucket title, titleSmall = note title.
 */
internal val RositTypography = Typography(
    displayLarge = display(44, FontWeight.SemiBold),
    displayMedium = display(40),
    displaySmall = display(36),
    headlineLarge = display(32),
    headlineMedium = display(30),
    headlineSmall = display(24),
    titleLarge = display(22),
    titleMedium = display(19),
    titleSmall = sans(17, FontWeight.SemiBold, 24),
    bodyLarge = sans(16, FontWeight.Normal, 24),
    bodyMedium = sans(15, FontWeight.Normal, 22),
    bodySmall = sans(13, FontWeight.Normal, 18),
    labelLarge = sans(15, FontWeight.SemiBold, 20),
    labelMedium = sans(13, FontWeight.Medium, 18),
    labelSmall = sans(12, FontWeight.Medium, 16),
)

@Immutable
data class RositExtraType(
    val wordmark: TextStyle = RositTypography.displayLarge,
    val handwritten: TextStyle = TextStyle(fontFamily = Caveat, fontSize = 20.sp, lineHeight = 26.sp),
    val metadata: TextStyle = RositTypography.labelSmall,
)
