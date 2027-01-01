package com.mygallery.offline.ui

import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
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

/** The drag bar: in the accent colour at rest, shorter and grey while the menu is moving. */
@Composable
fun SheetHandle(accent: Color, surface: Color, moving: Boolean) {
    val grey = if (surface.luminance() > 0.5f) Color(0xFF555555) else Color(0xFFAAAAAA)
    val width by animateDpAsState(if (moving) 54.dp else 62.dp, tween(150), label = "handleWidth")
    val colour by animateColorAsState(if (moving) grey else accent, tween(150), label = "handleColour")
    Box(Modifier.padding(top = 9.dp, bottom = 12.dp).width(width).height(4.dp).clip(RoundedCornerShape(50)).background(colour))
}

/** Reports whether a finger is dragging anywhere on the sheet, without taking the gesture from it. */
fun Modifier.trackDrag(onDrag: (Boolean) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // added up step by step: the sheet moves with the finger, so its own positions barely change
        var travelled = 0f
        try {
            do {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                travelled += change.positionChangeIgnoreConsumed().getDistance()
                if (travelled > viewConfiguration.touchSlop / 2f) onDrag(true)
            } while (change.pressed)
        } finally {
            onDrag(false)
        }
    }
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
            .background(card),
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

/** Top of a sheet opened from another sheet: back arrow and the name of what was tapped. */
@Composable
fun SheetHeader(title: String, onBack: () -> Unit) {
    val content = LocalContentColor.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onBack).heightIn(min = 47.dp).padding(start = 34.dp, end = 34.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.ChevronLeft, "Back", tint = content.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, color = content.copy(alpha = 0.85f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
