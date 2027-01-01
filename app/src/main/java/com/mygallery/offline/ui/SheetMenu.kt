package com.mygallery.offline.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Corner of the sheet itself. */
val SheetShape = RoundedCornerShape(topStart = 41.dp, topEnd = 41.dp)

/** The bar at the top of the sheet, in the accent colour. */
@Composable
fun SheetHandle(accent: Color) {
    Box(Modifier.padding(top = 9.dp, bottom = 12.dp).width(62.dp).height(4.dp).clip(RoundedCornerShape(50)).background(accent))
}

/** A rounded card of rows. A card with no rows takes no space, gap included. */
@Composable
fun SheetGroup(surface: Color, content: @Composable ColumnScope.() -> Unit) {
    val card = lerp(surface, Color.White, if (surface.luminance() > 0.5f) 0.4f else 0.06f)
    Column(
        Modifier
            .layout { measurable, constraints ->
                val placed = measurable.measure(constraints)
                val gap = if (placed.height > 0) 17.dp.toPx().roundToInt() else 0
                layout(placed.width, placed.height + gap) { placed.place(0, 0) }
            }
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(card.copy(alpha = 0.68f)),
        content = content,
    )
}

/** The line sits just above its row, so the card's clip hides it on the first one. */
private fun Modifier.rowDivider(color: Color): Modifier = drawBehind {
    val stroke = 1.dp.toPx()
    val inset = 17.dp.toPx()
    drawLine(color, Offset(inset, -stroke / 2f), Offset(size.width - inset, -stroke / 2f), stroke)
}

@Composable
fun SheetRow(
    label: String,
    icon: ImageVector,
    checked: Boolean = false,
    accent: Color = Color.Unspecified,
    tint: Color = Color.Unspecified,
    chevron: Boolean = false,
    onClick: () -> Unit,
) {
    val content = LocalContentColor.current
    val colour = if (tint == Color.Unspecified) content else tint
    Row(
        Modifier.fillMaxWidth().rowDivider(content.copy(alpha = 0.12f)).clickable(onClick = onClick)
            .heightIn(min = 47.dp).padding(horizontal = 17.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colour.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(9.dp))
        Text(label, modifier = Modifier.weight(1f), color = colour, fontSize = 16.sp)
        if (checked) Icon(Icons.Outlined.Check, "Selected", tint = if (accent == Color.Unspecified) content else accent, modifier = Modifier.size(20.dp))
        if (chevron) Icon(Icons.Outlined.ChevronRight, null, tint = content.copy(alpha = 0.7f), modifier = Modifier.size(22.dp))
    }
}

/** A label and its value, for cards that only show information. */
@Composable
fun SheetInfo(label: String, value: String, muted: Color) {
    val content = LocalContentColor.current
    Row(
        Modifier.fillMaxWidth().rowDivider(content.copy(alpha = 0.12f)).heightIn(min = 47.dp).padding(horizontal = 17.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), color = content, fontSize = 15.sp)
        Text(value, modifier = Modifier.padding(start = 12.dp), color = muted, fontSize = 14.sp)
    }
}

/** Rows dissolve under the handle once scrolled, whatever is behind the sheet. */
fun Modifier.fadeTop(scroll: ScrollState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (scroll.value > 0) {
                val fade = 20.dp.toPx()
                drawRect(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = fade),
                    size = Size(size.width, fade),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
