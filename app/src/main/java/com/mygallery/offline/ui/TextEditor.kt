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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlin.math.*

data class Label(
    val text: String = "", val x: Float = 0.5f, val y: Float = 0.5f, val size: Float = 0.064f, val turn: Float = 0f,
    val colors: List<Int> = listOf(-1, 0, 0, 0), val alphas: List<Float> = listOf(1f, 1f, 1f, 1f),
    val strokeWeight: Float = 0.4f, val shadeWeight: Float = 0.3f, val blur: Float = 0.3f, val distance: Float = 0.3f, val angle: Float = 0.125f,
    val vertical: Boolean = false, val align: Int = 1, val letter: Int = 0, val line: Int = 0,
)

private class Glyph(val text: String, val x: Float, val y: Float)

private fun textPaint(l: Label, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textSize = l.size * w
    if (!l.vertical) letterSpacing = l.letter / 100f
}

/** Glyph positions around the label's centre, plus the block's width and height. */
private fun layOut(l: Label, w: Float, placeholder: Boolean): Triple<List<Glyph>, Float, Float> {
    val p = textPaint(l, w)
    val size = p.textSize
    val lines = (if (l.text.isEmpty() && placeholder) "Tap to Enter" else l.text).split("\n")
    val gap = size * (1.2f + l.line / 100f)
    val step = size * (1.05f + l.letter / 100f)
    val glyphs = mutableListOf<Glyph>()
    if (l.vertical) {
        val columns = lines.map { line -> line.codePoints().toArray().map { String(Character.toChars(it)) } }
        val width = size + gap * (lines.size - 1)
        val height = size + step * max(0, columns.maxOf { it.size } - 1)
        columns.forEachIndexed { i, chars ->
            val own = size + step * max(0, chars.size - 1)
            val top = -height / 2 + (height - own) * l.align / 2
            chars.forEachIndexed { j, c ->
                glyphs.add(Glyph(c, -width / 2 + size / 2 + gap * i - p.measureText(c) / 2, top + step * j + size * 0.85f))
            }
        }
        return Triple(glyphs, width, height)
    }
    val width = lines.maxOf { p.measureText(it) }
    val height = size + gap * (lines.size - 1)
    lines.forEachIndexed { i, s ->
        glyphs.add(Glyph(s, -width / 2 + (width - p.measureText(s)) * l.align / 2, -height / 2 + gap * i + size * 0.85f))
    }
    return Triple(glyphs, width, height)
}

private fun halfBox(l: Label, w: Float): Offset {
    val (_, bw, bh) = layOut(l, w, true)
    val size = l.size * w
    return Offset(max(bw / 2 + size * 0.8f, size * 2.5f), bh / 2 + size * 0.7f)
}

internal fun paintLabels(canvas: android.graphics.Canvas, labels: List<Label>, w: Float, h: Float, placeholder: Boolean = false) {
    for (l in labels) {
        val (glyphs, bw, bh) = layOut(l, w, placeholder)
        val p = textPaint(l, w)
        val size = p.textSize
        fun use(i: Int): Boolean {
            p.color = l.colors[i]
            p.alpha = (l.alphas[i] * 255).toInt()
            return l.colors[i] != 0
        }
        canvas.save()
        canvas.translate(l.x * w, l.y * h)
        canvas.rotate(l.turn)
        if (use(3)) {
            val pad = size * 0.3f
            canvas.drawRoundRect(-bw / 2 - pad, -bh / 2 - pad, bw / 2 + pad, bh / 2 + pad, pad, pad, p)
        }
        if (use(2)) {
            // Drawn as a path so that the blur also works on screen.
            val path = Path()
            for (g in glyphs) {
                val part = Path()
                p.getTextPath(g.text, 0, g.text.length, g.x, g.y, part)
                path.addPath(part)
            }
            p.style = Paint.Style.FILL_AND_STROKE
            p.strokeWidth = l.shadeWeight * size * 0.2f
            if (l.blur > 0f) p.maskFilter = BlurMaskFilter(l.blur * size * 0.4f + 0.1f, BlurMaskFilter.Blur.NORMAL)
            val radians = l.angle * 2 * PI.toFloat()
            path.offset(cos(radians) * l.distance * size * 0.5f, sin(radians) * l.distance * size * 0.5f)
            canvas.drawPath(path, p)
            p.maskFilter = null
        }
        if (use(1)) {
            p.style = Paint.Style.STROKE
            p.strokeJoin = Paint.Join.ROUND
            p.strokeWidth = l.strokeWeight * size * 0.3f
            for (g in glyphs) canvas.drawText(g.text, g.x, g.y, p)
        }
        p.style = Paint.Style.FILL
        if (use(0)) for (g in glyphs) canvas.drawText(g.text, g.x, g.y, p)
        canvas.restore()
    }
}

private fun turned(v: Offset, degrees: Float): Offset {
    val r = Math.toRadians(degrees.toDouble())
    return Offset((v.x * cos(r) - v.y * sin(r)).toFloat(), (v.x * sin(r) + v.y * cos(r)).toFloat())
}

/** If an edge or centre reaches a mark during this step, returns the step that lands on it. */
private fun snap(anchors: List<Pair<Float, List<Float>>>, step: Float, near: Float): Float? {
    for ((from, marks) in anchors) for (mark in marks) {
        val before = from - mark
        val after = before + step
        if (abs(before) > 1f && (before * after <= 0 || (abs(after) < near && abs(after) < abs(before)))) return -before
    }
    return null
}

@Composable
internal fun TextScreen(
    picture: Bitmap, original: Bitmap, initial: List<Label>, accent: Color, second: Color,
    onClose: () -> Unit, onDone: (List<Label>) -> Unit,
) {
    var labels by remember { mutableStateOf(initial.ifEmpty { listOf(Label()) }) }
    var chosen by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var moving by remember { mutableStateOf(false) }
    var comparing by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var wheel by remember { mutableStateOf(false) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    BackHandler(onBack = onClose)
    val label = labels.getOrNull(chosen)
    fun update(change: (Label) -> Label) {
        labels = labels.mapIndexed { i, l -> if (i == chosen) change(l) else l }
    }
    val slot = min(tab, 3)
    fun paintWith(c: Int) = update { it.copy(colors = it.colors.toMutableList().also { list -> list[slot] = c }) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val unit = constraints.maxWidth / 1080f
        fun px(v: Int) = with(density) { (v * unit).toDp() }
        fun at(x: Int, y: Int, w: Int, h: Int) = Modifier.offset(px(x), px(y - h / 2)).size(px(w), px(h))
        fun sp(v: Int) = with(density) { (v * unit).toSp() }
        val top = 132 * unit
        val fit = if (area == IntSize.Zero) 0f else min((area.width - 110 * unit) / picture.width, area.height.toFloat() / picture.height)
        val fw = picture.width * fit
        val fh = picture.height * fit
        val origin = Offset((area.width - fw) / 2, (area.height - fh) / 2)
        fun centre(l: Label) = origin + Offset(l.x * fw, l.y * fh)
        fun corner(l: Label, sx: Int, sy: Int): Offset {
            val half = halfBox(l, fw)
            return centre(l) + turned(Offset(half.x * sx, half.y * sy), l.turn)
        }

        Canvas(
            Modifier.offset(y = px(132)).fillMaxWidth().height(with(density) { max(0f, constraints.maxHeight - top - 913 * unit).toDp() })
                .onSizeChanged { area = it }.pointerInput(area, picking) {
                    if (fit == 0f) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val at = down.position
                        if (picking) {
                            val x = ((at.x - origin.x) / fit).toInt().coerceIn(0, picture.width - 1)
                            val y = ((at.y - origin.y) / fit).toInt().coerceIn(0, picture.height - 1)
                            paintWith(picture.getPixel(x, y))
                            picking = false
                            return@awaitEachGesture
                        }
                        val current = labels.getOrNull(chosen)
                        fun on(sx: Int, sy: Int) = current != null && (at - corner(current, sx, sy)).getDistance() < 50 * unit
                        if (current != null && on(-1, -1)) {
                            labels = labels.filterIndexed { i, _ -> i != chosen }
                            chosen = -1
                            return@awaitEachGesture
                        }
                        if (current != null && on(1, -1)) {
                            labels = labels + current.copy(y = (current.y + 0.12f).coerceAtMost(0.95f))
                            chosen = labels.lastIndex
                            return@awaitEachGesture
                        }
                        val sizing = on(1, 1)
                        if (!sizing) {
                            val hit = labels.indexOfLast {
                                val v = turned(at - centre(it), -it.turn)
                                val half = halfBox(it, fw)
                                abs(v.x) <= half.x && abs(v.y) <= half.y
                            }
                            if (hit < 0) {
                                if (chosen >= 0) chosen = -1
                                else {
                                    labels = labels + Label(x = (at.x - origin.x) / fw, y = (at.y - origin.y) / fh)
                                    chosen = labels.lastIndex
                                }
                                return@awaitEachGesture
                            }
                            chosen = hit
                        }
                        val start = labels[chosen]
                        var last = at
                        var holdUntil = 0L
                        var dragged = false
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            if (!dragged && (change.position - at).getDistance() < viewConfiguration.touchSlop) continue
                            dragged = true
                            if (sizing) {
                                val a = at - centre(start)
                                val b = change.position - centre(start)
                                val degrees = Math.toDegrees((atan2(b.y, b.x) - atan2(a.y, a.x)).toDouble()).toFloat()
                                val size = (start.size * b.getDistance() / max(1f, a.getDistance())).coerceIn(0.025f, 0.3f)
                                update { it.copy(turn = start.turn + degrees, size = size) }
                                continue
                            }
                            val step = change.position - last
                            last = change.position
                            moving = true
                            if (change.uptimeMillis < holdUntil) continue
                            val now = labels[chosen]
                            fun extent(l: Label): Offset {
                                val half = halfBox(l, fw)
                                val x = turned(Offset(half.x, 0f), l.turn)
                                val y = turned(Offset(0f, half.y), l.turn)
                                return Offset(abs(x.x) + abs(y.x), abs(x.y) + abs(y.y))
                            }
                            val c = centre(now)
                            val e = extent(now)
                            val others = labels.filterIndexed { i, _ -> i != chosen }.map { centre(it) to extent(it) }
                            val xs = others.flatMap { listOf(it.first.x - it.second.x, it.first.x + it.second.x) }
                            val ys = others.flatMap { listOf(it.first.y - it.second.y, it.first.y + it.second.y) }
                            val sx = snap(listOf(c.x to listOf(origin.x + fw / 2), c.x - e.x to xs, c.x + e.x to xs), step.x, 8 * unit)
                            val sy = snap(listOf(c.y to listOf(origin.y + fh / 2), c.y - e.y to ys, c.y + e.y to ys), step.y, 8 * unit)
                            if (sx != null || sy != null) holdUntil = change.uptimeMillis + 250
                            update { it.copy(x = (it.x + (sx ?: step.x) / fw).coerceIn(0f, 1f), y = (it.y + (sy ?: step.y) / fh).coerceIn(0f, 1f)) }
                        }
                        moving = false
                        if (!dragged && !sizing) typing = true
                    }
                },
        ) {
            if (fit == 0f) return@Canvas
            drawIntoCanvas {
                val c = it.nativeCanvas
                c.save()
                c.translate(origin.x, origin.y)
                c.clipRect(0f, 0f, fw, fh)
                if (comparing) {
                    val k = min(fw / original.width, fh / original.height)
                    val left = (fw - original.width * k) / 2
                    val upper = (fh - original.height * k) / 2
                    c.drawBitmap(original, null, RectF(left, upper, fw - left, fh - upper), Paint(Paint.FILTER_BITMAP_FLAG))
                }
                else {
                    c.drawBitmap(picture, null, RectF(0f, 0f, fw, fh), Paint(Paint.FILTER_BITMAP_FLAG))
                    paintLabels(c, labels, fw, fh, true)
                }
                c.restore()
            }
            if (moving) for (i in 1..2) {
                val gx = origin.x + fw * i / 3
                val gy = origin.y + fh * i / 3
                drawLine(Color.Black.copy(alpha = 0.6f), Offset(gx, origin.y), Offset(gx, origin.y + fh), 2 * unit)
                drawLine(Color.Black.copy(alpha = 0.6f), Offset(origin.x, gy), Offset(origin.x + fw, gy), 2 * unit)
            }
            if (moving) {
                drawLine(second, Offset(origin.x + fw / 2, origin.y), Offset(origin.x + fw / 2, origin.y + fh), 2 * unit)
                drawLine(second, Offset(origin.x, origin.y + fh / 2), Offset(origin.x + fw, origin.y + fh / 2), 2 * unit)
            }
            val l = label
            if (l != null && !comparing) {
                val points = listOf(corner(l, -1, -1), corner(l, 1, -1), corner(l, 1, 1), corner(l, -1, 1))
                for (i in 0..3) drawLine(Color.White, points[i], points[(i + 1) % 4], 3 * unit)
                for (i in 0..2) drawCircle(Color(0xFFF7F7F7), 33 * unit, points[i])
            }
        }
        if (label != null && !comparing && fit > 0f) {
            val icons = listOf(Icons.Outlined.Close, Icons.Outlined.FilterNone, Icons.Outlined.Cached)
            listOf(-1 to -1, 1 to -1, 1 to 1).forEachIndexed { i, (sx, sy) ->
                val p = corner(label, sx, sy)
                Icon(icons[i], null, tint = Color.Black, modifier = Modifier.offset(
                    with(density) { (p.x - 23 * unit).toDp() }, with(density) { (p.y + top - 23 * unit).toDp() }).size(px(46)))
            }
        }

        Box(at(944, 1561, 64, 64).pointerInput(Unit) {
            detectTapGestures(onPress = { comparing = true; tryAwaitRelease(); comparing = false })
        }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Compare, "Hold to See Original", tint = Color.White, modifier = Modifier.size(px(52))) }

        // Text entry screen: opened by tapping a box.
        var editTab by remember { mutableIntStateOf(0) }
        val keyboard = LocalSoftwareKeyboardController.current
        val focus = LocalFocusManager.current
        val field = remember { FocusRequester() }
        var before by remember { mutableStateOf<Label?>(null) }
        fun finish() {
            keyboard?.hide()
            focus.clearFocus()
            picking = false
            typing = false
        }
        BackHandler(enabled = typing) {
            before?.let { old -> update { old } }
            finish()
        }
        LaunchedEffect(typing) {
            if (typing) {
                editTab = 0
                before = labels.getOrNull(chosen)
            }
        }
        if (typing && label != null) {
            Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } })
            val lifted = max(0f, label.y * fh - 870 * unit)
            Canvas(Modifier.offset(y = px(132)).fillMaxWidth().height(px(1045)).clipToBounds().pointerInput(picking, lifted) {
                detectTapGestures { p ->
                    if (picking && fit > 0f) {
                        val x = ((p.x - origin.x) / fit).toInt().coerceIn(0, picture.width - 1)
                        val y = ((p.y + lifted) / fit).toInt().coerceIn(0, picture.height - 1)
                        paintWith(picture.getPixel(x, y))
                        picking = false
                    }
                }
            }) {
                drawIntoCanvas {
                    val c = it.nativeCanvas
                    c.save()
                    c.translate(origin.x, -lifted)
                    c.clipRect(0f, 0f, fw, fh)
                    c.drawBitmap(picture, null, RectF(0f, 0f, fw, fh), Paint(Paint.FILTER_BITMAP_FLAG))
                    c.drawColor(0x80000000.toInt())
                    paintLabels(c, labels, fw, fh, true)
                    c.restore()
                }
            }
            Box(at(55, 116, 84, 84).clickable {
                before?.let { old -> update { old } }
                finish()
            }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.ArrowBackIosNew, "Back", tint = Color.White, modifier = Modifier.size(px(48))) }
            Box(at(72, 1266, 772, 96).background(Color(0xFF262626), RoundedCornerShape(px(24)))) {
                Box(Modifier.align(Alignment.CenterStart).padding(start = px(26), end = px(100))) {
                    if (label.text.isEmpty()) Text("Tap to Enter", color = Color(0xFFE6E6E6), fontSize = sp(40))
                    BasicTextField(
                        value = label.text, onValueChange = { typed -> update { it.copy(text = typed) } }, maxLines = 2,
                        textStyle = TextStyle(color = Color.White, fontSize = sp(40)), cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth().focusRequester(field).onFocusChanged { if (it.isFocused) editTab = 0 },
                    )
                }
                Box(Modifier.align(Alignment.CenterEnd).padding(end = px(33)).size(px(44)).clip(CircleShape).background(Color(0xFF474747))
                    .clickable { update { it.copy(text = "") } }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, "Clear", tint = Color(0xFFBDBDBD), modifier = Modifier.size(px(30)))
                }
            }
            Box(at(876, 1268, 160, 96).clickable { finish() }, contentAlignment = Alignment.Center) {
                Text("Done", color = accent, fontSize = sp(44), fontWeight = FontWeight.Medium)
            }
            listOf("Keyboards" to 454, "Style" to 681).forEachIndexed { i, (name, x) ->
                Box(at(x - 115, 1420, 230, 90).clickable {
                    editTab = i
                    if (i == 0) {
                        field.requestFocus()
                        keyboard?.show()
                    } else {
                        keyboard?.hide()
                        focus.clearFocus()
                    }
                }, contentAlignment = Alignment.Center) {
                    Text(name, color = if (editTab == i) Color.White else Color(0xFF737373), fontSize = sp(44), fontWeight = FontWeight.Medium)
                }
                if (editTab == i) Box(at(x - if (i == 0) 75 else 40, 1457, if (i == 0) 150 else 80, 8).background(accent, CircleShape))
            }
            // Composed after the field, so the focus request has a target.
            LaunchedEffect(Unit) {
                field.requestFocus()
                keyboard?.show()
            }
        }

        // The style panel sits 133 px higher on the text entry screen.
        if (!typing || editTab == 1) Box(Modifier.fillMaxSize().offset(y = px(if (typing) -133 else 0))) {
        @Composable
        fun word(name: String, x: Int, y: Int, w: Int, on: Boolean, big: Int, action: () -> Unit) {
            Box(at(x - w / 2, y, w, 80).clickable(onClick = action), contentAlignment = Alignment.Center) {
                Text(name, color = if (on) Color.White else Color(0xFF737373), fontSize = sp(big), maxLines = 1)
            }
        }
        listOf("Text" to 157, "Stroke" to 315, "Shade" to 489, "Background" to 707, "Align" to 915).forEachIndexed { i, (name, x) ->
            word(name, x, 1671, if (i == 3) 230 else 160, tab == i, 36) { tab = i; picking = false }
        }

        @Composable
        fun slider(y: Int, from: Int, to: Int, value: Float, onValue: (Float) -> Unit) {
            val latest by rememberUpdatedState(onValue)
            Canvas(at(from - 27, y, to - from + 54, 70).pointerInput(unit) {
                awaitEachGesture {
                    var change = awaitFirstDown()
                    while (change.pressed) {
                        latest(((change.position.x - 27 * unit) / ((to - from) * unit)).coerceIn(0f, 1f))
                        change.consume()
                        change = awaitPointerEvent().changes.first()
                    }
                }
            }) {
                val start = Offset(27 * unit, center.y)
                val length = (to - from) * unit
                val thumb = start + Offset(value * length, 0f)
                drawLine(Color(0xFF2E2E2E), start, start + Offset(length, 0f), 10 * unit, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(accent, start, thumb, 10 * unit, androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(accent, 27 * unit, thumb)
                drawCircle(Color.Black, 17 * unit, thumb)
            }
        }
        val l = label ?: Label()
        if (tab < 4) {
            Row(at(78, 1800, 1002, 70).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(px(37)), verticalAlignment = Alignment.CenterVertically) {
                val round = Modifier.size(px(58)).clip(CircleShape)
                Box(round.background(if (picking) accent else Color.White).clickable { picking = !picking }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Colorize, "Pick from Photo", tint = Color.Black, modifier = Modifier.size(px(38)))
                }
                Box(round.background(Brush.sweepGradient(listOf(Color(0xFF9EE6B0), Color(0xFFA9B8F0), Color(0xFFE88CC0), Color(0xFFF2C070), Color(0xFFE6F080), Color(0xFF9EE6B0)))).clickable { wheel = true })
                Box(Modifier.size(px(3), px(34)).background(Color(0xFF737373)))
                for (value in listOf(0xFFE6E6E6, 0xFF000000, 0xFFDA565B, 0xFFEE9446, 0xFF83C062, 0xFF5295E8, 0xFFCA86F8, 0xFFF6D3BA, 0xFFB8C4F8, 0xFFBDE9FF)) {
                    val argb = value.toInt()
                    val on = l.colors[slot] == argb
                    // Tapping the chosen colour again removes that layer (not for the text itself).
                    Box(round.background(Color(value)).border(px(3), Color(0xFFE6E6E6), CircleShape).clickable { paintWith(if (on && slot > 0) 0 else argb) }, contentAlignment = Alignment.Center) {
                        if (on) Icon(Icons.Outlined.Check, null, tint = if (argb == 0xFF000000.toInt()) Color.White else Color.Black, modifier = Modifier.size(px(34)))
                    }
                }
            }
            val rows = mutableListOf<Triple<String, Float, (Float) -> Unit>>()
            if (tab == 1) rows.add(Triple("Weight", l.strokeWeight) { v -> update { it.copy(strokeWeight = v) } })
            if (tab == 2) {
                rows.add(Triple("Weight", l.shadeWeight) { v -> update { it.copy(shadeWeight = v) } })
                rows.add(Triple("Blur", l.blur) { v -> update { it.copy(blur = v) } })
                rows.add(Triple("Distance", l.distance) { v -> update { it.copy(distance = v) } })
                rows.add(Triple("Angle", l.angle) { v -> update { it.copy(angle = v) } })
            }
            rows.add(Triple("Opacity", l.alphas[slot]) { v -> update { it.copy(alphas = it.alphas.toMutableList().also { a -> a[slot] = v }) } })
            rows.forEachIndexed { i, (name, value, set) ->
                val y = if (rows.size == 5) 1900 + i * 78 else 1954 + i * 100
                Box(at(91, y, 140, 60), contentAlignment = Alignment.CenterStart) { Text(name, color = Color(0xFF737373), fontSize = sp(33), maxLines = 1) }
                key(name) { slider(y, 232, 1007, value, set) }
            }
        } else {
            listOf("Landscape", "Vertical", "Left", "Centre", "Right").forEachIndexed { i, name ->
                val on = if (i < 2) l.vertical == (i == 1) else l.align == i - 2
                val back = if (i < 2 || on) lerp(Color.Black, accent, 0.25f) else Color(0xFF262626)
                val x = listOf(72, 245, 513, 686, 859)[i]
                Box(at(x, 1818, 143, 118).background(back, RoundedCornerShape(px(24))).clickable {
                    update { if (i < 2) it.copy(vertical = i == 1) else it.copy(align = i - 2) }
                }) {
                    val icon = if (on) second else Color(0xFFA8A8A8)
                    Canvas(Modifier.fillMaxSize()) {
                        fun bar(x0: Int, y0: Int, x1: Int, y1: Int) = drawLine(icon, Offset(x0 * unit, y0 * unit), Offset(x1 * unit, y1 * unit), 5 * unit)
                        when (i) {
                            0 -> { bar(48, 19, 95, 19); bar(56, 33, 87, 33); bar(48, 47, 95, 47) }
                            1 -> { bar(57, 12, 57, 56); bar(71, 19, 71, 49); bar(85, 12, 85, 56) }
                            else -> for (row in 0..3) {
                                val length = if (row % 2 == 0) 46 else 30
                                val begin = 49 + (46 - length) * (i - 2) / 2
                                bar(begin, 14 + row * 13, begin + length, 14 + row * 13)
                            }
                        }
                    }
                    Text(name, color = if (on) accent else Color(0xFF737373), fontSize = sp(27), maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = px(8)))
                }
            }
            Box(at(449, 1818, 3, 55).background(Color(0xFF737373)))
            for ((name, y, value) in listOf(Triple("Letter Spacing", 1949, l.letter), Triple("Line Spacing", 2097, l.line))) {
                val letters = y == 1949
                Box(at(72, y, 500, 60), contentAlignment = Alignment.CenterStart) { Text(name, color = Color(0xFF737373), fontSize = sp(36)) }
                Box(at(908, y, 100, 60), contentAlignment = Alignment.CenterEnd) { Text("$value", color = Color(0xFF737373), fontSize = sp(36)) }
                key(name) {
                    slider(y + 63, 55, 1025, (value + 50) / 100f) { v ->
                        val n = (v * 100).roundToInt() - 50
                        update { if (letters) it.copy(letter = n) else it.copy(line = n) }
                    }
                }
            }
        }

        }

        if (!typing) {
        Box(at(63, 2281, 84, 84).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Close, "Discard", tint = Color.White, modifier = Modifier.size(px(62)))
        }
        Box(at(340, 2281, 400, 80), contentAlignment = Alignment.Center) { Text("Text", color = Color.White, fontSize = sp(44), fontWeight = FontWeight.Medium) }
        Box(at(933, 2281, 84, 84).clickable { onDone(labels.filter { it.text.isNotBlank() }) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Check, "Apply", tint = Color.White, modifier = Modifier.size(px(68)))
        }
        }
    }
    if (wheel) ColourDialog(Color.White, accent, { wheel = false }, onEyedrop = { wheel = false; picking = true }) { paintWith(it.toArgb()); wheel = false }
}
