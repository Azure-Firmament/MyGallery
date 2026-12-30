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

private const val ERASER = -1

/** Points and width are fractions of the photo's width, so preview and export match. */
data class Doodle(val brush: Int, val color: Int, val width: Float, val points: List<PointF>)

internal fun paintDoodles(canvas: android.graphics.Canvas, doodles: List<Doodle>, w: Float, h: Float, effects: List<Shader> = emptyList()) {
    canvas.save()
    canvas.clipRect(0f, 0f, w, h)
    canvas.saveLayer(0f, 0f, w, h, null)
    for (d in doodles) {
        val path = Path()
        d.points.forEachIndexed { i, p ->
            if (i == 0) {
                path.moveTo(p.x * w, p.y * w)
                path.lineTo(p.x * w + 0.1f, p.y * w)
            } else {
                val q = d.points[i - 1]
                path.quadTo(q.x * w, q.y * w, (q.x + p.x) / 2 * w, (q.y + p.y) / 2 * w)
            }
        }
        val width = d.width * w
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = width
        paint.color = d.color
        when (d.brush) {
            ERASER -> paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            1 -> {
                // Flat marker: the same line repeated along a slanted nib, faded as one layer.
                canvas.saveLayerAlpha(0f, 0f, w, h, 215)
                paint.strokeWidth = width * 0.35f
                paint.strokeCap = Paint.Cap.BUTT
                for (k in -5..5) {
                    canvas.save()
                    canvas.translate(k * width / 9, -k * width / 9)
                    canvas.drawPath(path, paint)
                    canvas.restore()
                }
                canvas.restore()
                continue
            }
            2 -> {
                paint.strokeWidth = width * 1.8f
                paint.maskFilter = BlurMaskFilter(max(1f, width * 0.6f), BlurMaskFilter.Blur.NORMAL)
                canvas.drawPath(path, paint)
                paint.maskFilter = null
                paint.strokeWidth = width
                paint.color = android.graphics.Color.WHITE
            }
            3 -> {
                val random = Random(7)
                val pixels = IntArray(64 * 64) { if (random.nextFloat() < 0.6f) d.color else d.color and 0x00FFFFFF or 0x50000000 }
                val shader = BitmapShader(Bitmap.createBitmap(pixels, 64, 64, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                shader.setLocalMatrix(Matrix().apply { setScale(max(0.1f, width / 24), max(0.1f, width / 24)) })
                paint.shader = shader
            }
            in 10..13 -> {
                paint.shader = effects.getOrNull(d.brush - 10)
                paint.isFilterBitmap = d.brush != 11
            }
            4 -> paint.pathEffect = DashPathEffect(floatArrayOf(width * 0.7f, width * 2f), 0f)
        }
        canvas.drawPath(path, paint)
    }
    canvas.restore()
    canvas.restore()
}

internal fun withDoodles(source: Bitmap, doodles: List<Doodle>): Bitmap {
    if (doodles.isEmpty()) return source
    val out = source.copy(Bitmap.Config.ARGB_8888, true)
    paintDoodles(android.graphics.Canvas(out), doodles, out.width.toFloat(), out.height.toFloat())
    return out
}

@Composable
internal fun DoodleScreen(
    source: Bitmap, original: Bitmap, initial: List<Doodle>, accent: Color,
    place: Pair<Matrix, PointF>, onClose: () -> Unit, onDone: (List<Doodle>) -> Unit,
) {
    var doodles by remember { mutableStateOf(initial) }
    var undone by remember { mutableStateOf(listOf<Doodle>()) }
    var live by remember { mutableStateOf<Doodle?>(null) }
    var brush by remember { mutableIntStateOf(0) }
    var color by remember { mutableStateOf(Color(0xFFDA565B)) }
    var size by remember { mutableFloatStateOf(0.5f) }
    var picking by remember { mutableStateOf(false) }
    var wheel by remember { mutableStateOf(false) }
    var comparing by remember { mutableStateOf(false) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    BackHandler(onBack = onClose)

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val unit = constraints.maxWidth / 1080f
        fun px(v: Int) = with(density) { (v * unit).toDp() }
        fun at(x: Int, y: Int, w: Int, h: Int) = Modifier.offset(px(x), px(y)).size(px(w), px(h))

        Canvas(
            Modifier.offset(y = px(179)).fillMaxWidth().height(with(density) { max(0f, constraints.maxHeight - 1034 * unit).toDp() })
                .clipToBounds().onSizeChanged { area = it }.pointerInput(area, picking, unit) {
                    val (matrix, out) = place
                    val fit = min((area.width - 110 * unit) / out.x, area.height / out.y)
                    val left = (area.width - out.x * fit) / 2
                    val top = (area.height - out.y * fit) / 2
                    val screen = Matrix(matrix).apply { postScale(fit, fit); postTranslate(left, top) }
                    val inverse = Matrix()
                    if (!screen.invert(inverse)) return@pointerInput
                    fun point(p: Offset): PointF {
                        val v = floatArrayOf(p.x, p.y)
                        inverse.mapPoints(v)
                        return PointF(v[0] / source.width, v[1] / source.width)
                    }
                    fun pick(p: Offset) {
                        val q = point(p)
                        val x = (q.x * source.width).toInt().coerceIn(0, source.width - 1)
                        val y = (q.y * source.width).toInt().coerceIn(0, source.height - 1)
                        color = Color(source.getPixel(x, y))
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (picking) pick(down.position)
                        else live = Doodle(brush, color.toArgb(), (8 + size * 64) * unit / screen.mapRadius(1f) / source.width, listOf(point(down.position)))
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            if (picking) pick(change.position)
                            else live = live?.let { it.copy(points = it.points + point(change.position)) }
                        }
                        live?.let { doodles = doodles + it; undone = emptyList() }
                        live = null
                        picking = false
                    }
                },
        ) {
            if (area == IntSize.Zero) return@Canvas
            val (matrix, out) = place
            val w = if (comparing) original.width.toFloat() else out.x
            val h = if (comparing) original.height.toFloat() else out.y
            val fit = min((area.width - 110 * unit) / w, area.height / h)
            drawIntoCanvas {
                val c = it.nativeCanvas
                c.save()
                c.translate((area.width - w * fit) / 2, (area.height - h * fit) / 2)
                c.scale(fit, fit)
                c.clipRect(0f, 0f, w, h)
                if (!comparing) c.concat(matrix)
                c.drawBitmap(if (comparing) original else source, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                if (!comparing) paintDoodles(c, doodles + listOfNotNull(live), source.width.toFloat(), source.height.toFloat())
                c.restore()
            }
        }

        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(px(768))) {
            Canvas(at(72, 24, 64, 64).clickable(enabled = doodles.isNotEmpty()) { undone = undone + doodles.last(); doodles = doodles.dropLast(1) }) {
                glyph("undo", if (doodles.isEmpty()) Color(0xFF4D4D4D) else Color.White)
            }
            Canvas(at(183, 24, 64, 64).clickable(enabled = undone.isNotEmpty()) { doodles = doodles + undone.last(); undone = undone.dropLast(1) }) {
                glyph("redo", if (undone.isEmpty()) Color(0xFF4D4D4D) else Color.White)
            }
            Canvas(at(268, 24, 658, 64).pointerInput(unit) {
                awaitEachGesture {
                    var change = awaitFirstDown()
                    while (change.pressed) {
                        size = ((change.position.x - 27 * unit) / (604 * unit)).coerceIn(0f, 1f)
                        change.consume()
                        change = awaitPointerEvent().changes.first()
                    }
                }
            }) {
                val start = 27 * unit
                val thumb = start + size * 604 * unit
                drawLine(Color(0xFF2E2E2E), Offset(start, center.y), Offset(start + 604 * unit, center.y), 10 * unit, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(accent, Offset(start, center.y), Offset(thumb, center.y), 10 * unit, androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(accent, 27 * unit, Offset(thumb, center.y))
                drawCircle(Color.Black, 17 * unit, Offset(thumb, center.y))
            }
            Box(at(944, 24, 64, 64).pointerInput(Unit) {
                detectTapGestures(onPress = { comparing = true; tryAwaitRelease(); comparing = false })
            }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Compare, "Hold to See Original", tint = Color.White, modifier = Modifier.size(px(52))) }

            val swatches = listOf(0xFFF2F2F2, 0xFF000000, 0xFFDA565B, 0xFFEE9446, 0xFF83C062, 0xFF5295E8, 0xFFCA86F8).map { Color(it) }
            swatches.forEachIndexed { i, c ->
                Box(at(130 + i * 95, 189, 58, 58).clip(CircleShape).background(c).border(px(3), Color(0xFFE6E6E6), CircleShape).clickable {
                    color = c; picking = false; if (brush == ERASER) brush = 0
                }, contentAlignment = Alignment.Center) {
                    if (color == c) Icon(Icons.Outlined.Check, null, tint = if (i == 0) Color.Black else Color.White, modifier = Modifier.size(px(34)))
                }
            }
            Box(at(795, 189, 58, 58).clip(CircleShape).background(if (picking) accent else Color.White).clickable { picking = !picking; if (brush == ERASER) brush = 0 }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Colorize, "Pick from Photo", tint = Color.Black, modifier = Modifier.size(px(38)))
            }
            Box(at(890, 189, 58, 58).clip(CircleShape).background(Brush.sweepGradient(listOf(Color(0xFF9EE6B0), Color(0xFFA9B8F0), Color(0xFFE88CC0), Color(0xFFF2C070), Color(0xFFE6F080), Color(0xFF9EE6B0))))
                .clickable { wheel = true; if (brush == ERASER) brush = 0 })

            fun card(selected: Boolean) = Modifier.size(px(163))
                .border(px(6), if (selected) accent else Color.Transparent, RoundedCornerShape(px(34)))
                .padding(px(10)).background(Color(0xFF262626), RoundedCornerShape(px(24)))
            Box(Modifier.offset(px(56), px(340)).then(card(brush == ERASER)).clickable { brush = ERASER; picking = false }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.AutoFixNormal, "Eraser", tint = Color.White, modifier = Modifier.size(px(62)))
            }
            Box(at(239, 378, 4, 66).background(Color(0xFF808080)))
            Row(Modifier.offset(x = px(261), y = px(340)).width(px(819)).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(px(10))) {
                for (b in 0..4) {
                    Box(card(brush == b).clickable { brush = b; picking = false }) {
                        Canvas(Modifier.fillMaxSize()) {
                            val w = this.size.width
                            val points = listOf(0.15f to 0.65f, 0.3f to 0.52f, 0.48f to 0.38f, 0.58f to 0.55f, 0.68f to 0.65f, 0.85f to 0.5f).map { PointF(it.first, it.second) }
                            val shade = if (b == 2) color.toArgb() else android.graphics.Color.GRAY
                            drawIntoCanvas { paintDoodles(it.nativeCanvas, listOf(Doodle(b, shade, 0.09f, points)), w, w) }
                        }
                    }
                }
            }

            Box(at(63, 599, 84, 84).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Close, "Discard", tint = Color.White, modifier = Modifier.size(px(62)))
            }
            Box(at(340, 603, 400, 70), contentAlignment = Alignment.Center) {
                Text("Doodle", color = Color.White, fontSize = with(density) { (44 * unit).toSp() }, fontWeight = FontWeight.Medium)
            }
            Box(at(933, 599, 84, 84).clickable { onDone(doodles) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Check, "Apply", tint = Color.White, modifier = Modifier.size(px(68)))
            }
        }
    }
    if (wheel) ColourDialog(color, accent, { wheel = false }) { color = it; wheel = false }
}

@Composable
internal fun ColourDialog(start: Color, accent: Color, onDismiss: () -> Unit, onPick: (Color) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start.toArgb(), it) } }
    var picked by remember { mutableStateOf(start) }
    var hex by remember { mutableStateOf("%06X".format(start.toArgb() and 0xFFFFFF)) }
    fun show(c: Color) {
        picked = c
        hex = "%06X".format(c.toArgb() and 0xFFFFFF)
    }
    Dialog(onDismissRequest = onDismiss) {
        BlurWhileShown()
        Column(Modifier.background(Color(0xFF262626), RoundedCornerShape(24.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(220.dp).pointerInput(Unit) {
                awaitEachGesture {
                    var change = awaitFirstDown()
                    while (change.pressed) {
                        val dx = change.position.x - size.width / 2f
                        val dy = change.position.y - size.height / 2f
                        hsv[0] = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 360) % 360).toFloat()
                        hsv[1] = min(1f, hypot(dx, dy) / (size.width / 2f))
                        hsv[2] = 1f
                        show(Color(android.graphics.Color.HSVToColor(hsv)))
                        change.consume()
                        change = awaitPointerEvent().changes.first()
                    }
                }
            }) {
                drawCircle(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent)))
            }
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).background(picked, CircleShape))
                Text("  #", color = Color.White)
                BasicTextField(
                    value = hex,
                    onValueChange = { typed ->
                        hex = typed.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                        if (hex.length == 6) picked = Color(0xFF000000 or hex.toLong(16))
                    },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.width(90.dp),
                )
                TextButton(onClick = { onPick(picked) }) { Text("OK", color = accent) }
            }
        }
    }
}
