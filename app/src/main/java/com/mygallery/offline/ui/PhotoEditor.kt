package com.mygallery.offline.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaScannerConnection
import android.os.Bundle
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.ui.graphics.lerp
import com.mygallery.offline.data.GalleryPreferencesRepository
import com.mygallery.offline.data.GalleryPrefs
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.*


class PhotoEditorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val path = intent.getStringExtra(EXTRA_PATH)
        if (path == null) {
            finish()
            return
        }
        setContent { Box(Modifier.fillMaxSize().dialogBlur()) { PhotoEditor(File(path)) { finish() } } }
    }

    companion object {
        const val EXTRA_PATH = "path"
    }
}

private fun load(file: File, maxSide: Int): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = min(1f, maxSide.toFloat() / max(info.size.width, info.size.height))
        decoder.setTargetSize(max(1, (info.size.width * scale).toInt()), max(1, (info.size.height * scale).toInt()))
    }

private fun orient(source: Bitmap, quarter: Int, mirror: Boolean): Bitmap {
    val m = Matrix()
    m.postRotate(quarter * 90f)
    if (mirror) m.postScale(-1f, 1f)
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
}

/** Zoom needed so the fixed frame stays filled when the picture is turned about its centre. */
private fun coverScale(crop: Rect, w: Float, h: Float, angle: Float): Float {
    val a = Math.toRadians(-angle.toDouble())
    var scale = 1f
    for (x in listOf(crop.left, crop.right)) for (y in listOf(crop.top, crop.bottom)) {
        val dx = (x - 0.5f) * w
        val dy = (y - 0.5f) * h
        val rx = (dx * cos(a) - dy * sin(a)).toFloat()
        val ry = (dx * sin(a) + dy * cos(a)).toFloat()
        scale = max(scale, max(abs(rx) / (w / 2), abs(ry) / (h / 2)))
    }
    return scale
}

private fun centred(ratio: Float?, w: Int, h: Int): Rect {
    if (ratio == null) return Rect(0f, 0f, 1f, 1f)
    val cw = min(1f, ratio * h / w)
    val ch = min(1f, w / (ratio * h))
    return Rect((1 - cw) / 2, (1 - ch) / 2, (1 + cw) / 2, (1 + ch) / 2)
}

/** handle: x and y are -1, 0 or 1 for the dragged side; both 0 moves the frame. k = height / width in 0..1 units. */
private fun dragCrop(c: Rect, hx: Int, hy: Int, dx: Float, dy: Float, k: Float?): Rect {
    val least = 0.08f
    if (hx == 0 && hy == 0) {
        val mx = dx.coerceIn(-c.left, max(-c.left, 1 - c.right))
        val my = dy.coerceIn(-c.top, max(-c.top, 1 - c.bottom))
        return c.translate(mx, my)
    }
    if (k != null) {
        if (hx == 0 || hy == 0) {
            // Side handle: the opposite side stays put and the frame stays centred on the other axis.
            val cx = c.center.x
            val cy = c.center.y
            val ax = if (hx < 0) c.right else c.left
            val ay = if (hy < 0) c.bottom else c.top
            val limit = if (hx != 0) min(if (hx < 0) ax else 1 - ax, 2 * min(cy, 1 - cy) / k)
            else min(2 * min(cx, 1 - cx), (if (hy < 0) ay else 1 - ay) / k)
            val wanted = if (hx != 0) c.width + hx * dx else (c.height + hy * dy) / k
            val width = wanted.coerceIn(min(least, limit), max(0f, limit))
            val height = width * k
            val left = if (hx < 0) ax - width else if (hx > 0) ax else cx - width / 2
            val top = if (hy < 0) ay - height else if (hy > 0) ay else cy - height / 2
            return Rect(left, top, left + width, top + height)
        }
        val ax = if (hx < 0) c.right else c.left
        val ay = if (hy < 0) c.bottom else c.top
        val limit = min(if (hx < 0) ax else 1 - ax, (if (hy < 0) ay else 1 - ay) / k)
        val width = (c.width + hx * dx).coerceIn(min(least, limit), limit)
        val height = width * k
        return Rect(
            if (hx < 0) ax - width else ax, if (hy < 0) ay - height else ay,
            if (hx < 0) ax else ax + width, if (hy < 0) ay else ay + height,
        )
    }
    var l = c.left
    var t = c.top
    var r = c.right
    var b = c.bottom
    if (hx < 0) l = (l + dx).coerceIn(0f, max(0f, r - least))
    if (hx > 0) r = (r + dx).coerceIn(min(1f, l + least), 1f)
    if (hy < 0) t = (t + dy).coerceIn(0f, max(0f, b - least))
    if (hy > 0) b = (b + dy).coerceIn(min(1f, t + least), 1f)
    return Rect(l, t, r, b)
}

/** Maps photo pixels to the cropped picture, and gives that picture's size. */
private fun placement(source: Bitmap, e: Edit): Pair<Matrix, android.graphics.PointF> {
    val m = Matrix()
    m.postRotate(e.quarter * 90f)
    if (e.mirror) m.postScale(-1f, 1f)
    val bounds = android.graphics.RectF(0f, 0f, source.width.toFloat(), source.height.toFloat())
    m.mapRect(bounds)
    m.postTranslate(-bounds.left, -bounds.top)
    val w = bounds.width()
    val h = bounds.height()
    val scale = coverScale(e.crop, w, h, e.angle)
    m.postScale(scale, scale, w / 2, h / 2)
    m.postRotate(e.angle, w / 2, h / 2)
    m.postTranslate(-e.crop.left * w, -e.crop.top * h)
    m.postScale(1 / scale, 1 / scale)
    return m to android.graphics.PointF(e.crop.width * w / scale, e.crop.height * h / scale)
}

private fun export(file: File, quarter: Int, mirror: Boolean, angle: Float, crop: Rect, doodles: List<Doodle>, labels: List<Label>, mosaics: List<Doodle>): File {
    val base = orient(withDoodles(withMosaic(load(file, 6000), mosaics), doodles), quarter, mirror)
    val w = base.width.toFloat()
    val h = base.height.toFloat()
    val scale = coverScale(crop, w, h, angle)
    val out = Bitmap.createBitmap(
        max(1, (crop.width * w / scale).roundToInt()), max(1, (crop.height * h / scale).roundToInt()), Bitmap.Config.ARGB_8888,
    )
    val canvas = android.graphics.Canvas(out)
    canvas.scale(1 / scale, 1 / scale)
    canvas.translate(-crop.left * w, -crop.top * h)
    canvas.rotate(angle, w / 2, h / 2)
    canvas.scale(scale, scale, w / 2, h / 2)
    canvas.drawBitmap(base, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
    canvas.setMatrix(Matrix())
    paintLabels(canvas, labels, out.width.toFloat(), out.height.toFloat())
    val png = file.extension.lowercase() == "png"
    val ext = if (png) "png" else "jpg"
    var n = 1
    var target = File(file.parentFile, "${file.nameWithoutExtension}_edited.$ext")
    while (target.exists()) target = File(file.parentFile, "${file.nameWithoutExtension}_edited${++n}.$ext")
    try {
        target.outputStream().use { stream ->
            check(out.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, stream))
        }
    } catch (e: Throwable) {
        target.delete()
        throw e
    }
    return target
}

private val Card = Color(0xFF262626)
private val Idle = Color(0xFFA8A8A8)

private data class Edit(val quarter: Int, val mirror: Boolean, val angle: Float, val choice: String, val crop: Rect, val doodles: List<Doodle> = emptyList(), val labels: List<Label> = emptyList(), val mosaics: List<Doodle> = emptyList())

/** Line icons drawn on a 64-unit square, in reference-screenshot pixels. */
internal fun DrawScope.glyph(name: String, color: Color) {
    val u = size.width / 64f
    val line = Stroke(5 * u)
    fun box(x: Float, y: Float, w: Float, h: Float) = drawRoundRect(color, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(4 * u), style = line)
    fun seg(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), 5 * u)
    when (name) {
        "Custom" -> for (s in listOf(7f, 26f, 45f)) {
            seg(s, 7f, s + 12, 7f); seg(s, 57f, s + 12, 57f); seg(7f, s, 7f, s + 12); seg(57f, s, 57f, s + 12)
        }
        "Original" -> { box(9f, 13f, 46f, 38f); seg(9f, 35f, 31f, 35f); seg(31f, 35f, 31f, 51f) }
        "1:1" -> box(13f, 13f, 38f, 38f)
        "3:4" -> box(14f, 4f, 36f, 56f)
        "4:3" -> box(4f, 14f, 56f, 36f)
        "9:16" -> box(17f, 4f, 30f, 56f)
        "16:9" -> box(4f, 17f, 56f, 30f)
        "rotate" -> {
            box(26f, 27f, 33f, 32f)
            drawArc(color, 180f, 90f, false, Offset(9 * u, 10 * u), Size(36 * u, 36 * u), style = line)
            seg(9f, 28f, 3f, 20f); seg(9f, 28f, 17f, 22f)
        }
        "mirror" -> {
            for (dir in listOf(-1f, 1f)) {
                val path = Path().apply {
                    moveTo((32 + dir * 5) * u, 24 * u); lineTo((32 + dir * 27) * u, 54 * u); lineTo((32 + dir * 5) * u, 54 * u); close()
                }
                drawPath(path, color, style = line)
            }
            seg(12f, 11f, 52f, 11f); seg(52f, 11f, 44f, 5f); seg(12f, 11f, 20f, 5f)
        }
        "undo", "redo" -> {
            fun x(v: Float) = if (name == "undo") v else 64 - v
            drawArc(color, if (name == "undo") -90f else 90f, 180f, false, Offset((if (name == "undo") 22f else 8f) * u, 20 * u), Size(34 * u, 34 * u), style = line)
            seg(x(39f), 20f, x(10f), 20f); seg(x(10f), 20f, x(22f), 8f); seg(x(10f), 20f, x(22f), 32f); seg(x(39f), 54f, x(22f), 54f)
        }
    }
}

@Composable
private fun PhotoEditor(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var edit by remember { mutableStateOf(Edit(0, false, 0f, "Custom", Rect(0f, 0f, 1f, 1f))) }
    var past by remember { mutableStateOf(listOf<Edit>()) }
    var future by remember { mutableStateOf(listOf<Edit>()) }
    var saving by remember { mutableStateOf(false) }
    var adjusting by remember { mutableStateOf(false) }
    val prefs by remember { GalleryPreferencesRepository(context).preferences }.collectAsState(initial = GalleryPrefs())
    // The editor is always dark: system accent with Dynamic colours on, otherwise the app's blue.
    val Accent = if (prefs.dynamicColors && Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(context).primary else Color(0xFF4A86E8)
    var root by remember { mutableStateOf(IntSize.Zero) }
    var area by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(file) {
        val loaded = withContext(Dispatchers.IO) { runCatching { load(file, 2048) }.getOrNull() }
        if (loaded == null) {
            Toast.makeText(context, "Couldn't open this photo", Toast.LENGTH_SHORT).show()
            onClose()
        } else source = loaded
    }
    val covered = remember(source, edit.mosaics) { source?.let { withMosaic(it, edit.mosaics) } }
    val shown = remember(covered, edit.doodles) { covered?.let { withDoodles(it, edit.doodles) } }
    var tiling by remember { mutableStateOf(false) }
    val base = remember(shown, edit.quarter, edit.mirror) { shown?.let { orient(it, edit.quarter, edit.mirror) } }
    var doodling by remember { mutableStateOf(false) }
    var texting by remember { mutableStateOf(false) }

    fun ratioOf(name: String, b: Bitmap): Float? = when (name) {
        "Original" -> b.width.toFloat() / b.height
        "1:1" -> 1f
        "3:4" -> 3f / 4f
        "4:3" -> 4f / 3f
        "9:16" -> 9f / 16f
        "16:9" -> 16f / 9f
        else -> null
    }
    fun record(before: Edit) {
        if (before != edit) {
            past = past + before
            future = emptyList()
        }
    }
    fun change(next: Edit) {
        val before = edit
        edit = next
        record(before)
    }

    val photo = source
    if (tiling && photo != null) {
        MosaicScreen(photo, edit.doodles, edit.mosaics, Accent, placement(photo, edit), { tiling = false }) {
            change(edit.copy(mosaics = it))
            tiling = false
        }
        return
    }
    if (doodling && photo != null && covered != null) {
        DoodleScreen(covered, photo, edit.doodles, Accent, placement(photo, edit), { doodling = false }) {
            change(edit.copy(doodles = it))
            doodling = false
        }
        return
    }

    if (texting && photo != null && shown != null) {
        val picture = remember {
            val (matrix, size) = placement(photo, edit)
            Bitmap.createBitmap(max(1, size.x.roundToInt()), max(1, size.y.roundToInt()), Bitmap.Config.ARGB_8888).also {
                android.graphics.Canvas(it).drawBitmap(shown, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
            }
        }
        val second = if (prefs.dynamicColors && Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(context).tertiary else Color(0xFF9CC0F5)
        TextScreen(picture, photo, edit.labels, Accent, second, { texting = false }) {
            change(edit.copy(labels = it))
            texting = false
        }
        return
    }

    // Everything below is measured in pixels of the 1080-wide reference screenshot.
    val unit = (if (root.width == 0) 1080 else root.width) / 1080f
    fun px(v: Int) = with(density) { (v * unit).toDp() }
    fun text(v: Int) = with(density) { (v * unit).toSp() }

    Box(Modifier.fillMaxSize().background(Color.Black).onSizeChanged { root = it }) {
        fun at(x: Int, y: Int, w: Int, h: Int) = Modifier.offset(px(x), px(y)).size(px(w), px(h))

        Box(at(55, 105, 94, 94).clip(CircleShape).background(Card).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Close, "Close", tint = Color.White, modifier = Modifier.size(px(60)))
        }
        Box(
            at(865, 105, 160, 94).clip(CircleShape).background(lerp(Color.Black, Accent, 0.4f)).clickable(enabled = base != null && !saving) {
                saving = true
                scope.launch {
                    val e = edit
                    val saved = withContext(Dispatchers.IO) { runCatching { export(file, e.quarter, e.mirror, e.angle, e.crop, e.doodles, e.labels, e.mosaics) } }
                    saved.onSuccess {
                        MediaScannerConnection.scanFile(context, arrayOf(it.absolutePath), null, null)
                        Toast.makeText(context, "Saved as ${it.name}", Toast.LENGTH_SHORT).show()
                        onClose()
                    }.onFailure {
                        saving = false
                        Toast.makeText(context, "Couldn't save the photo", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Check, "Done", tint = if (saving) Color.Gray else Color.Black, modifier = Modifier.size(px(68))) }

        // The canvas takes the space between the header (210) and the controls (718 from the bottom).
        val canvasHeight = max(0f, root.height - (210 + 718) * unit)
        val frame = if (base == null || area == IntSize.Zero) null else {
            val s = min((area.width - 110 * unit) / base.width, (area.height - 42 * unit) / base.height)
            val w = base.width * s
            val h = base.height * s
            Rect((area.width - w) / 2, (area.height - h) / 2, (area.width + w) / 2, (area.height + h) / 2)
        }
        val reach = 80 * unit
        Canvas(
            Modifier.offset(y = px(210)).fillMaxWidth().height(with(density) { canvasHeight.toDp() }).clipToBounds()
                .onSizeChanged { area = it }.pointerInput(frame, edit.choice, base) {
                    if (frame == null || base == null) return@pointerInput
                    var hx = 0
                    var hy = 0
                    var active = false
                    var start = edit
                    detectDragGestures(
                        onDragStart = { p ->
                            val l = frame.left + edit.crop.left * frame.width
                            val r = frame.left + edit.crop.right * frame.width
                            val t = frame.top + edit.crop.top * frame.height
                            val b = frame.top + edit.crop.bottom * frame.height
                            hx = if (abs(p.x - l) < reach) -1 else if (abs(p.x - r) < reach) 1 else 0
                            hy = if (abs(p.y - t) < reach) -1 else if (abs(p.y - b) < reach) 1 else 0
                            active = p.x in (l - reach)..(r + reach) && p.y in (t - reach)..(b + reach)
                            start = edit
                            adjusting = active
                        },
                        onDragEnd = { adjusting = false; record(start) },
                        onDragCancel = { adjusting = false; record(start) },
                    ) { pointer, drag ->
                        pointer.consume()
                        if (active) {
                            val k = ratioOf(edit.choice, base)?.let { base.width / (it * base.height) }
                            edit = edit.copy(crop = dragCrop(edit.crop, hx, hy, drag.x / frame.width, drag.y / frame.height, k))
                        }
                    }
                },
        ) {
            if (frame == null || base == null) return@Canvas
            val crop = edit.crop
            val scale = coverScale(crop, base.width.toFloat(), base.height.toFloat(), edit.angle)
            drawIntoCanvas {
                val c = it.nativeCanvas
                c.save()
                c.rotate(edit.angle, frame.center.x, frame.center.y)
                c.scale(scale, scale, frame.center.x, frame.center.y)
                c.drawBitmap(base, null, android.graphics.RectF(frame.left, frame.top, frame.right, frame.bottom), Paint(Paint.FILTER_BITMAP_FLAG))
                c.restore()
            }
            val box = Rect(
                frame.left + crop.left * frame.width, frame.top + crop.top * frame.height,
                frame.left + crop.right * frame.width, frame.top + crop.bottom * frame.height,
            )
            val shade = Color.Black.copy(alpha = 0.6f)
            drawRect(shade, Offset.Zero, Size(size.width, box.top))
            drawRect(shade, Offset(0f, box.bottom), Size(size.width, size.height - box.bottom))
            drawRect(shade, Offset(0f, box.top), Size(box.left, box.height))
            drawRect(shade, Offset(box.right, box.top), Size(size.width - box.right, box.height))
            drawIntoCanvas {
                val c = it.nativeCanvas
                c.save()
                c.translate(box.left, box.top)
                paintLabels(c, edit.labels, box.width, box.height)
                c.restore()
            }
            drawRect(Accent, box.topLeft, box.size, style = Stroke(3 * unit))
            if (adjusting) for (i in 1..2) {
                val gx = box.left + box.width * i / 3
                val gy = box.top + box.height * i / 3
                val line = Color.White.copy(alpha = 0.7f)
                drawLine(line, Offset(gx, box.top), Offset(gx, box.bottom), 2 * unit)
                drawLine(line, Offset(box.left, gy), Offset(box.right, gy), 2 * unit)
            }
            val t = 10 * unit
            val len = 83 * unit
            fun bar(x: Float, y: Float, w: Float, h: Float) = drawRoundRect(Accent, Offset(x, y), Size(w, h), CornerRadius(3 * unit))
            val outLeft = box.left - t
            val outTop = box.top - t
            for (x in listOf(outLeft, box.center.x - len / 2, box.right + t - len)) {
                bar(x, outTop, len, t); bar(x, box.bottom, len, t)
            }
            for (y in listOf(outTop, box.center.y - len / 2, box.bottom + t - len)) {
                bar(outLeft, y, t, len); bar(box.right, y, t, len)
            }
        }

        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(px(718))) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                // Local y = reference y - 1690.
                Canvas(at(72, 27, 64, 64).clickable(enabled = past.isNotEmpty()) {
                    future = future + edit; edit = past.last(); past = past.dropLast(1)
                }) { glyph("undo", if (past.isEmpty()) Color(0xFF4D4D4D) else Color.White) }
                Canvas(at(183, 27, 64, 64).clickable(enabled = future.isNotEmpty()) {
                    past = past + edit; edit = future.last(); future = future.dropLast(1)
                }) { glyph("redo", if (future.isEmpty()) Color(0xFF4D4D4D) else Color.White) }

                Box(at(340, 122, 400, 56).clickable { change(edit.copy(angle = 0f)) }, contentAlignment = Alignment.Center) {
                    // A hidden ° on the left keeps the number itself in the centre.
                    Row {
                        Text("°", color = Color.Transparent, fontSize = text(40), fontWeight = FontWeight.Medium)
                        Text("${edit.angle.roundToInt()}", color = Color.White, fontSize = text(40), fontWeight = FontWeight.Medium)
                        Text("°", color = Color.White, fontSize = text(40), fontWeight = FontWeight.Medium)
                    }
                }

                Box(at(83, 169, 72, 72).clip(CircleShape).background(Card).clickable {
                    source?.let {
                        val q = (edit.quarter + if (edit.mirror) 1 else 3) % 4
                        val turned = orient(it, q, edit.mirror)
                        change(edit.copy(quarter = q, crop = centred(ratioOf(edit.choice, turned), turned.width, turned.height)))
                    }
                }, contentAlignment = Alignment.Center) { Canvas(Modifier.size(px(44))) { glyph("rotate", Color.White) } }

                Canvas(at(172, 170, 736, 70).clipToBounds().pointerInput(unit) {
                    var start = edit
                    detectHorizontalDragGestures(
                        onDragStart = { start = edit; adjusting = true },
                        onDragEnd = { adjusting = false; record(start) },
                        onDragCancel = { adjusting = false; record(start) },
                    ) { pointer, dx ->
                        pointer.consume()
                        edit = edit.copy(angle = (edit.angle - dx / (24.4f * unit)).coerceIn(-45f, 45f))
                    }
                }) {
                    for (d in -45..45) {
                        val x = center.x + (d - edit.angle) * 24.4f * unit
                        val fade = ((size.width / 2 - abs(x - center.x)) / (100 * unit)).coerceIn(0.15f, 1f)
                        val tone = if (d % 5 == 0) Color.White else Color(0xFF737373)
                        drawLine(tone.copy(alpha = fade), Offset(x, 23 * unit), Offset(x, 47 * unit), 3 * unit)
                    }
                    drawLine(Accent, Offset(center.x, 8 * unit), Offset(center.x, 63 * unit), 8 * unit)
                }

                Box(at(925, 169, 72, 72).clip(CircleShape).background(Card).clickable {
                    change(edit.copy(mirror = !edit.mirror, angle = -edit.angle, crop = Rect(1 - edit.crop.right, edit.crop.top, 1 - edit.crop.left, edit.crop.bottom)))
                }, contentAlignment = Alignment.Center) { Canvas(Modifier.size(px(44))) { glyph("mirror", Color.White) } }

                Row(Modifier.offset(y = px(276)).fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = px(62), end = px(62)), horizontalArrangement = Arrangement.spacedBy(px(10))) {
                    for (name in listOf("Custom", "Original", "1:1", "3:4", "4:3", "9:16", "16:9")) {
                        val on = edit.choice == name
                        Box(
                            Modifier.size(px(213)).border(px(6), if (on) Accent else Color.Transparent, RoundedCornerShape(px(34))).clickable {
                                base?.let { change(edit.copy(choice = name, crop = centred(ratioOf(name, it), it.width, it.height))) }
                            }.padding(px(10)).background(if (on) Color(0xFF313131) else Card, RoundedCornerShape(px(24))),
                        ) {
                            Canvas(Modifier.align(Alignment.TopCenter).offset(y = px(40)).size(px(64))) { glyph(name, Color.White) }
                            Text(name, color = Color.White, fontSize = text(33), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = px(16)))
                        }
                    }
                }
            }
        }

        val tools = listOf(
            "Crop" to Icons.Outlined.CropRotate, "Doodle" to Icons.Outlined.DriveFileRenameOutline,
            "Text" to Icons.Outlined.TextFields, "Mosaic" to Icons.Outlined.BlurOn,
        )
        // SpaceEvenly makes both edge gaps equal.
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(px(188)).padding(top = px(10)),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            for ((name, icon) in tools) {
                val tint = if (name == "Crop") Accent else Idle
                Column(
                    Modifier.clickable {
                        if (name == "Doodle") doodling = source != null
                        else if (name == "Text") texting = source != null
                        else if (name == "Mosaic") tiling = source != null
                        else if (name != "Crop") Toast.makeText(context, "$name is coming later", Toast.LENGTH_SHORT).show()
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(px(70)))
                    Spacer(Modifier.height(px(10)))
                    Text(name, color = tint, fontSize = text(33), fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}
