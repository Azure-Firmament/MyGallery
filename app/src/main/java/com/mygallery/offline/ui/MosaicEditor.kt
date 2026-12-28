package com.mygallery.offline.ui

import android.graphics.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlin.math.*
import kotlin.random.Random

private const val FIRST = 10

private fun shrink(source: Bitmap, width: Int): Bitmap {
    var b = source
    while (b.width / 2 > width) b = Bitmap.createScaledBitmap(b, b.width / 2, max(1, b.height / 2), true)
    return Bitmap.createScaledBitmap(b, width, max(1, width * source.height / source.width), true)
}

/** Painterly streaks taken from the photo's own colours. */
private fun smear(source: Bitmap): Bitmap {
    val colours = shrink(source, 60)
    val out = shrink(source, 480).copy(Bitmap.Config.ARGB_8888, true)
    val canvas = android.graphics.Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 5f; strokeCap = Paint.Cap.ROUND }
    val random = Random(3)
    for (y in 0 until out.height step 4) for (x in 0 until out.width step 7) {
        val sx = (x + random.nextInt(9) - 4).coerceIn(0, out.width - 1) * colours.width / out.width
        val sy = (y + random.nextInt(9) - 4).coerceIn(0, out.height - 1) * colours.height / out.height
        paint.color = colours.getPixel(sx, sy)
        val length = 8f + random.nextInt(14)
        canvas.drawLine(x - length, y - length * 0.45f, x + length, y + length * 0.45f, paint)
    }
    return out
}

/** Crumpled silver foil with a few sparkles. */
private fun foil(): Bitmap {
    val out = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    canvas.drawColor(0xFFA89E94.toInt())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val random = Random(11)
    fun near(v: Float) = v + random.nextInt(91) - 45
    repeat(1100) {
        val x = random.nextInt(512).toFloat()
        val y = random.nextInt(512).toFloat()
        val tone = 70 + random.nextInt(180)
        paint.color = android.graphics.Color.rgb(tone, tone - 8, if (random.nextInt(12) == 0) 255 else tone - 18)
        val path = Path().apply { moveTo(x, y); lineTo(near(x), near(y)); lineTo(near(x), near(y)); close() }
        canvas.drawPath(path, paint)
    }
    paint.color = android.graphics.Color.WHITE
    paint.maskFilter = BlurMaskFilter(3f, BlurMaskFilter.Blur.SOLID)
    repeat(14) { canvas.drawCircle(random.nextInt(512).toFloat(), random.nextInt(512).toFloat(), 4f, paint) }
    return out
}

/** One shader per effect, in photo pixels: smear, pixels, blur, foil. */
private fun effects(source: Bitmap): List<Shader> {
    fun shader(b: Bitmap, scale: Float, mode: Shader.TileMode = Shader.TileMode.CLAMP) =
        BitmapShader(b, mode, mode).apply { setLocalMatrix(Matrix().apply { setScale(scale, scale) }) }
    val smeared = smear(source)
    val blocks = shrink(source, 28)
    val soft = shrink(source, 24)
    return listOf(
        shader(smeared, source.width / smeared.width.toFloat()),
        shader(blocks, source.width / blocks.width.toFloat()),
        shader(soft, source.width / soft.width.toFloat()),
        shader(foil(), source.width * 0.7f / 512, Shader.TileMode.MIRROR),
    )
}

internal fun withMosaic(source: Bitmap, strokes: List<Doodle>): Bitmap {
    if (strokes.isEmpty()) return source
    val out = source.copy(Bitmap.Config.ARGB_8888, true)
    paintDoodles(android.graphics.Canvas(out), strokes, out.width.toFloat(), out.height.toFloat(), effects(source))
    return out
}

@Composable
internal fun MosaicScreen(
    source: Bitmap, doodles: List<Doodle>, initial: List<Doodle>, accent: Color,
    place: Pair<Matrix, PointF>, onClose: () -> Unit, onDone: (List<Doodle>) -> Unit,
) {
    var strokes by remember { mutableStateOf(initial) }
    var undone by remember { mutableStateOf(listOf<Doodle>()) }
    var live by remember { mutableStateOf<Doodle?>(null) }
    var brush by remember { mutableIntStateOf(FIRST) }
    var weight by remember { mutableFloatStateOf(0.5f) }
    var comparing by remember { mutableStateOf(false) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val shaders = remember(source) { effects(source) }
    val tile = remember { foil() }
    val density = LocalDensity.current
    BackHandler(onBack = onClose)

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val unit = constraints.maxWidth / 1080f
        fun px(v: Int) = with(density) { (v * unit).toDp() }
        fun at(x: Int, y: Int, w: Int, h: Int) = Modifier.offset(px(x), px(y - h / 2)).size(px(w), px(h))
        fun sp(v: Int) = with(density) { (v * unit).toSp() }

        Canvas(
            Modifier.offset(y = px(132)).fillMaxWidth().height(with(density) { max(0f, constraints.maxHeight - 910 * unit).toDp() })
                .clipToBounds().onSizeChanged { area = it }.pointerInput(area, unit) {
                    val (matrix, out) = place
                    val fit = min((area.width - 110 * unit) / out.x, area.height / out.y)
                    val screen = Matrix(matrix).apply { postScale(fit, fit); postTranslate((area.width - out.x * fit) / 2, (area.height - out.y * fit) / 2) }
                    val inverse = Matrix()
                    if (!screen.invert(inverse)) return@pointerInput
                    fun point(p: Offset): PointF {
                        val v = floatArrayOf(p.x, p.y)
                        inverse.mapPoints(v)
                        return PointF(v[0] / source.width, v[1] / source.width)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        live = Doodle(brush, -16777216, (20 + weight * 120) * unit / screen.mapRadius(1f) / source.width, listOf(point(down.position)))
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            live = live?.let { it.copy(points = it.points + point(change.position)) }
                        }
                        live?.let { strokes = strokes + it; undone = emptyList() }
                        live = null
                    }
                },
        ) {
            if (area == IntSize.Zero) return@Canvas
            val (matrix, out) = place
            val w = if (comparing) source.width.toFloat() else out.x
            val h = if (comparing) source.height.toFloat() else out.y
            val fit = min((area.width - 110 * unit) / w, area.height / h)
            drawIntoCanvas {
                val c = it.nativeCanvas
                c.save()
                c.translate((area.width - w * fit) / 2, (area.height - h * fit) / 2)
                c.scale(fit, fit)
                c.clipRect(0f, 0f, w, h)
                if (!comparing) c.concat(matrix)
                c.drawBitmap(source, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                if (!comparing) {
                    val sw = source.width.toFloat()
                    val sh = source.height.toFloat()
                    paintDoodles(c, strokes + listOfNotNull(live), sw, sh, shaders)
                    paintDoodles(c, doodles, sw, sh)
                }
                c.restore()
            }
        }

        Canvas(at(72, 1696, 64, 64).clickable(enabled = strokes.isNotEmpty()) { undone = undone + strokes.last(); strokes = strokes.dropLast(1) }) {
            glyph("undo", if (strokes.isEmpty()) Color(0xFF4D4D4D) else Color.White)
        }
        Canvas(at(183, 1696, 64, 64).clickable(enabled = undone.isNotEmpty()) { strokes = strokes + undone.last(); undone = undone.dropLast(1) }) {
            glyph("redo", if (undone.isEmpty()) Color(0xFF4D4D4D) else Color.White)
        }
        Box(at(944, 1696, 64, 64).pointerInput(Unit) {
            detectTapGestures(onPress = { comparing = true; tryAwaitRelease(); comparing = false })
        }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Compare, "Hold to see original", tint = Color.White, modifier = Modifier.size(px(52))) }

        Box(at(72, 1834, 190, 60), contentAlignment = Alignment.CenterStart) { Text("Font weight", color = Color(0xFF737373), fontSize = sp(33), maxLines = 1) }
        Canvas(at(258, 1834, 786, 70).pointerInput(unit) {
            awaitEachGesture {
                var change = awaitFirstDown()
                while (change.pressed) {
                    weight = ((change.position.x - 27 * unit) / (732 * unit)).coerceIn(0f, 1f)
                    change.consume()
                    change = awaitPointerEvent().changes.first()
                }
            }
        }) {
            val start = Offset(27 * unit, center.y)
            val thumb = start + Offset(weight * 732 * unit, 0f)
            drawLine(Color(0xFF2E2E2E), start, start + Offset(732 * unit, 0f), 10 * unit, androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(accent, start, thumb, 10 * unit, androidx.compose.ui.graphics.StrokeCap.Round)
            drawCircle(accent, 27 * unit, thumb)
            drawCircle(Color.Black, 17 * unit, thumb)
        }

        fun card(selected: Boolean) = Modifier.size(px(163))
            .border(px(6), if (selected) accent else Color.Transparent, RoundedCornerShape(px(34)))
            .padding(px(10)).background(Color(0xFF262626), RoundedCornerShape(px(24)))
        Box(Modifier.offset(px(56), px(1979)).then(card(brush == -1)).clickable { brush = -1 }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.AutoFixNormal, "Eraser", tint = Color.White, modifier = Modifier.size(px(62)))
        }
        Box(at(239, 2061, 4, 66).background(Color(0xFF808080)))
        Row(Modifier.offset(px(263), px(1979)).width(px(817)).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(px(8))) {
            for (i in 0..3) {
                Box(card(brush == FIRST + i).clickable { brush = FIRST + i }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(px(90)).clip(RoundedCornerShape(px(14)))) {
                        val s = this.size.width
                        when (i) {
                            0 -> for (row in 0..8) drawLine(if (row % 2 == 0) Color.Gray else Color.DarkGray,
                                Offset(s * (0.08f + row % 3 * 0.04f), s * (0.18f + row * 0.08f)), Offset(s * (0.92f - row % 2 * 0.08f), s * (0.18f + row * 0.08f)), s * 0.07f)
                            1 -> for (x in 0..3) for (y in 0..3) drawRect(
                                listOf(Color(0xFFE6E6E6), Color(0xFF808080), Color(0xFFB4B4B4))[(x * 2 + y * y) % 3],
                                Offset(x * s / 4, y * s / 4), androidx.compose.ui.geometry.Size(s / 4, s / 4))
                            2 -> drawRect(Brush.radialGradient(listOf(Color(0xFF404040), Color(0xFF909090), Color(0xFF303030))))
                            else -> drawIntoCanvas { it.nativeCanvas.drawBitmap(tile, Rect(0, 0, 200, 200), RectF(0f, 0f, s, s), null) }
                        }
                    }
                }
            }
        }

        Box(at(63, 2281, 84, 84).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Close, "Discard", tint = Color.White, modifier = Modifier.size(px(62)))
        }
        Box(at(340, 2281, 400, 80), contentAlignment = Alignment.Center) { Text("Mosaic", color = Color.White, fontSize = sp(44), fontWeight = FontWeight.Medium) }
        Box(at(933, 2281, 84, 84).clickable { onDone(strokes) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Check, "Apply", tint = Color.White, modifier = Modifier.size(px(68)))
        }
    }
}
