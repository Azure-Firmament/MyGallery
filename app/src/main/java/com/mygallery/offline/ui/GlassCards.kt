package com.mygallery.offline.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Left and right margin of the cards in Search, Clean-Up Suggestions and Settings. */
val CardMargin = 16.dp

/** One look for those cards: a faint fill with a thin rim that catches the light at the top. */
fun Modifier.glassCard(ink: Color, radius: Int = 22): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return clip(shape).background(ink.copy(alpha = 0.08f))
        .border(1.dp, Brush.verticalGradient(listOf(ink.copy(alpha = 0.18f), ink.copy(alpha = 0.07f))), shape)
}
