package com.peterish8.rosit.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object RositSpace {
    val xxs = 4.dp
    val xs = 8.dp
    val s = 12.dp
    val m = 16.dp
    val gutter = 20.dp
    val l = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
}

object RositSize {
    val minTarget = 48.dp
    val button = 52.dp
    val icon = 24.dp
}

object RositShape {
    val photo = RoundedCornerShape(12.dp)
    val field = RoundedCornerShape(14.dp)
    val memoryCard = RoundedCornerShape(16.dp)
    val bucketCard = RoundedCornerShape(20.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val button = RoundedCornerShape(26.dp)
}

internal val RositShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RositShape.photo,
    medium = RositShape.memoryCard,
    large = RositShape.bucketCard,
    extraLarge = RoundedCornerShape(28.dp),
)
