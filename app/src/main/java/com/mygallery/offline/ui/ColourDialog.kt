package com.mygallery.offline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.*

/** The full colour at this hue and strength, before the slider darkens or lightens it. */
private fun pureColour(hue: Float, saturation: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, 1f)))

/** Slider: black at 0, the full colour in the middle, white at 1. */
private fun shaded(pure: Color, at: Float): Color = if (at <= 0.5f) {
    val k = at * 2f
    Color(pure.red * k, pure.green * k, pure.blue * k)
} else {
    val k = (at - 0.5f) * 2f
    Color(pure.red + (1f - pure.red) * k, pure.green + (1f - pure.green) * k, pure.blue + (1f - pure.blue) * k)
}

@Composable
internal fun ColourDialog(start: Color, accent: Color, onDismiss: () -> Unit, onEyedrop: () -> Unit, onPick: (Color) -> Unit) {
    val first = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(first[0]) }
    var saturation by remember { mutableFloatStateOf(first[1]) }
    var shade by remember { mutableFloatStateOf(first[2] / 2f) }
    var picked by remember { mutableStateOf(start) }
    var hex by remember { mutableStateOf("%06X".format(start.toArgb() and 0xFFFFFF)) }
    fun show(c: Color) {
        picked = c
        hex = "%06X".format(c.toArgb() and 0xFFFFFF)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BlurWhileShown()
        val shape = RoundedCornerShape(32.dp)
        Column(
            Modifier.padding(horizontal = 28.dp).widthIn(max = 380.dp).fillMaxWidth()
                .clip(shape).background(Color(0xD9262626)).border(1.dp, Color.White.copy(alpha = 0.2f), shape)
                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // pulling the bar down closes the window
            Box(
                Modifier.fillMaxWidth().height(30.dp).pointerInput(Unit) {
                    var moved = 0f
                    detectVerticalDragGestures(onDragStart = { moved = 0f }, onDragEnd = { if (moved > 40.dp.toPx()) onDismiss() }) { change, amount ->
                        change.consume()
                        moved += amount
                    }
                },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(42.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.35f))) }
            Text("Choose Colour", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium)

            Canvas(Modifier.padding(vertical = 22.dp).widthIn(max = 260.dp).fillMaxWidth().aspectRatio(1f).pointerInput(Unit) {
                awaitEachGesture {
                    var change = awaitFirstDown()
                    while (change.pressed) {
                        val dx = change.position.x - size.width / 2f
                        val dy = change.position.y - size.height / 2f
                        hue = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 360) % 360).toFloat()
                        saturation = min(1f, hypot(dx, dy) / (size.width / 2f))
                        // from black or white the wheel would seem dead
                        if (shade < 0.08f || shade > 0.92f) shade = 0.5f
                        show(shaded(pureColour(hue, saturation), shade))
                        change.consume()
                        change = awaitPointerEvent().changes.first()
                    }
                }
            }) {
                drawCircle(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent)))
                val angle = Math.toRadians(hue.toDouble())
                val reach = saturation * size.width / 2f
                val mark = center + Offset(cos(angle).toFloat() * reach, sin(angle).toFloat() * reach)
                drawCircle(picked, 17.dp.toPx(), mark)
                drawCircle(Color.White.copy(alpha = 0.8f), 17.dp.toPx(), mark, style = Stroke(3.dp.toPx()))
                val inner = 12.dp.toPx()
                val outer = 24.dp.toPx()
                listOf(Offset(1f, 0f), Offset(-1f, 0f), Offset(0f, 1f), Offset(0f, -1f)).forEach {
                    drawLine(Color.Black.copy(alpha = 0.35f), mark + it * inner, mark + it * outer, 1.5.dp.toPx())
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .padding(start = 5.dp, top = 5.dp, bottom = 5.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(picked).border(2.dp, Color.White.copy(alpha = 0.55f), CircleShape))
                    Text("  #", color = Color.White, fontSize = 15.sp)
                    BasicTextField(
                        value = hex,
                        onValueChange = { typed ->
                            hex = typed.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                            if (hex.length == 6) {
                                picked = Color(0xFF000000 or hex.toLong(16))
                                val parts = FloatArray(3)
                                android.graphics.Color.colorToHSV(picked.toArgb(), parts)
                                hue = parts[0]
                                saturation = parts[1]
                                shade = parts[2] / 2f
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.width(62.dp),
                    )
                    Box(Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onEyedrop), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Colorize, "Pick from Photo", tint = accent, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.clip(CircleShape).clickable(onClick = onDismiss).padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Text("Cancel", color = accent, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
                Box(Modifier.padding(start = 4.dp).clip(CircleShape).background(accent).clickable { onPick(picked) }.padding(horizontal = 20.dp, vertical = 10.dp)) {
                    Text("OK", color = if (accent.luminance() > 0.35f) Color(0xFF14161C) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }

            Canvas(Modifier.padding(top = 12.dp).fillMaxWidth().height(36.dp).pointerInput(Unit) {
                awaitEachGesture {
                    var change = awaitFirstDown()
                    while (change.pressed) {
                        val edge = 14.dp.toPx()
                        shade = ((change.position.x - edge) / (size.width - 2 * edge)).coerceIn(0f, 1f)
                        show(shaded(pureColour(hue, saturation), shade))
                        change.consume()
                        change = awaitPointerEvent().changes.first()
                    }
                }
            }) {
                val edge = 14.dp.toPx()
                val from = Offset(edge, center.y)
                val to = Offset(size.width - edge, center.y)
                drawLine(Brush.horizontalGradient(listOf(Color.Black, pureColour(hue, saturation), Color.White), from.x, to.x), from, to, 10.dp.toPx(), StrokeCap.Round)
                val thumb = Offset(from.x + (to.x - from.x) * shade, center.y)
                drawCircle(picked, edge, thumb)
                drawCircle(Color.White, edge - 1.5.dp.toPx(), thumb, style = Stroke(3.dp.toPx()))
            }
        }
    }
}
