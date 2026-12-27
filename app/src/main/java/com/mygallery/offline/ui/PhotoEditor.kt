package com.mygallery.offline.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaScannerConnection
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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

private val Accent = Color(0xFF4A86E8)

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
        setContent { PhotoEditor(File(path)) { finish() } }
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
        if (hx == 0 || hy == 0) return c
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

private fun export(file: File, quarter: Int, mirror: Boolean, angle: Float, crop: Rect): File {
    val base = orient(load(file, 6000), quarter, mirror)
    val w = base.width.toFloat()
    val h = base.height.toFloat()
    val scale = coverScale(crop, w, h, angle)
    val out = Bitmap.createBitmap(
        max(1, (crop.width * w / scale).roundToInt()), max(1, (crop.height * h / scale).roundToInt()), Bitmap.Config.ARGB_8888,
    )
    val canvas = Canvas(out)
    canvas.scale(1 / scale, 1 / scale)
    canvas.translate(-crop.left * w, -crop.top * h)
    canvas.rotate(angle, w / 2, h / 2)
    canvas.scale(scale, scale, w / 2, h / 2)
    canvas.drawBitmap(base, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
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

@Composable
private fun PhotoEditor(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var quarter by remember { mutableIntStateOf(0) }
    var mirror by remember { mutableStateOf(false) }
    var angle by remember { mutableFloatStateOf(0f) }
    var choice by remember { mutableStateOf("Custom") }
    var crop by remember { mutableStateOf(Rect(0f, 0f, 1f, 1f)) }
    var saving by remember { mutableStateOf(false) }
    var area by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(file) {
        val loaded = withContext(Dispatchers.IO) { runCatching { load(file, 2048) }.getOrNull() }
        if (loaded == null) {
            Toast.makeText(context, "Couldn't open this photo", Toast.LENGTH_SHORT).show()
            onClose()
        } else source = loaded
    }
    val base = remember(source, quarter, mirror) { source?.let { orient(it, quarter, mirror) } }

    fun ratioOf(name: String, b: Bitmap): Float? = when (name) {
        "Original" -> b.width.toFloat() / b.height
        "1:1" -> 1f
        "3:4" -> 3f / 4f
        "4:3" -> 4f / 3f
        "9:16" -> 9f / 16f
        "16:9" -> 16f / 9f
        else -> null
    }

    Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Close", tint = Color.White) }
            IconButton(enabled = base != null && !saving, onClick = {
                saving = true
                scope.launch {
                    val saved = withContext(Dispatchers.IO) { runCatching { export(file, quarter, mirror, angle, crop) } }
                    saved.onSuccess {
                        MediaScannerConnection.scanFile(context, arrayOf(it.absolutePath), null, null)
                        Toast.makeText(context, "Saved as ${it.name}", Toast.LENGTH_SHORT).show()
                        onClose()
                    }.onFailure {
                        saving = false
                        Toast.makeText(context, "Couldn't save the photo", Toast.LENGTH_SHORT).show()
                    }
                }
            }) { Icon(Icons.Outlined.Check, "Done", tint = if (saving) Color.Gray else Accent) }
        }

        val pad = with(LocalDensity.current) { 24.dp.toPx() }
        val reach = with(LocalDensity.current) { 32.dp.toPx() }
        val frame = if (base == null || area == IntSize.Zero) null else {
            val s = min((area.width - 2 * pad) / base.width, (area.height - 2 * pad) / base.height)
            val w = base.width * s
            val h = base.height * s
            Rect((area.width - w) / 2, (area.height - h) / 2, (area.width + w) / 2, (area.height + h) / 2)
        }
        androidx.compose.foundation.Canvas(
            Modifier.weight(1f).fillMaxWidth().clipToBounds().onSizeChanged { area = it }.pointerInput(frame, choice, base) {
                if (frame == null || base == null) return@pointerInput
                var hx = 0
                var hy = 0
                var active = false
                detectDragGestures(onDragStart = { p ->
                    val l = frame.left + crop.left * frame.width
                    val r = frame.left + crop.right * frame.width
                    val t = frame.top + crop.top * frame.height
                    val b = frame.top + crop.bottom * frame.height
                    hx = if (abs(p.x - l) < reach) -1 else if (abs(p.x - r) < reach) 1 else 0
                    hy = if (abs(p.y - t) < reach) -1 else if (abs(p.y - b) < reach) 1 else 0
                    active = p.x in (l - reach)..(r + reach) && p.y in (t - reach)..(b + reach)
                }) { change, drag ->
                    change.consume()
                    if (active) {
                        val k = ratioOf(choice, base)?.let { base.width / (it * base.height) }
                        crop = dragCrop(crop, hx, hy, drag.x / frame.width, drag.y / frame.height, k)
                    }
                }
            },
        ) {
            if (frame == null || base == null) return@Canvas
            val scale = coverScale(crop, base.width.toFloat(), base.height.toFloat(), angle)
            drawIntoCanvas {
                val c = it.nativeCanvas
                c.save()
                c.rotate(angle, frame.center.x, frame.center.y)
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
            drawRect(Color.White, box.topLeft, box.size, style = Stroke(1.dp.toPx()))
            val len = 20.dp.toPx()
            for ((x, sx) in listOf(box.left to 1f, box.right to -1f)) for ((y, sy) in listOf(box.top to 1f, box.bottom to -1f)) {
                drawLine(Accent, Offset(x, y), Offset(x + sx * len, y), 4.dp.toPx())
                drawLine(Accent, Offset(x, y), Offset(x, y + sy * len), 4.dp.toPx())
            }
        }

        Text(
            "${angle.roundToInt()}°", color = Color.White, fontSize = 14.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).clickable { angle = 0f }.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                quarter = (quarter + if (mirror) 1 else 3) % 4
                source?.let { val turned = orient(it, quarter, mirror); crop = centred(ratioOf(choice, turned), turned.width, turned.height) }
            }) { Icon(Icons.Outlined.Rotate90DegreesCcw, "Rotate", tint = Color.White) }
            androidx.compose.foundation.Canvas(
                Modifier.weight(1f).height(40.dp).clipToBounds().pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dx ->
                        change.consume()
                        angle = (angle - dx / 8.dp.toPx()).coerceIn(-45f, 45f)
                    }
                },
            ) {
                for (d in -45..45 step 3) {
                    val x = center.x + (d - angle) * 8.dp.toPx()
                    drawLine(if (d % 15 == 0) Color.White else Color.Gray, Offset(x, 12.dp.toPx()), Offset(x, 28.dp.toPx()), 1.dp.toPx())
                }
                drawLine(Accent, Offset(center.x, 4.dp.toPx()), Offset(center.x, 36.dp.toPx()), 3.dp.toPx())
            }
            IconButton(onClick = {
                mirror = !mirror
                angle = -angle
                crop = Rect(1 - crop.right, crop.top, 1 - crop.left, crop.bottom)
            }) { Icon(Icons.Outlined.Flip, "Mirror", tint = Color.White) }
        }

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (name in listOf("Custom", "Original", "1:1", "3:4", "4:3", "9:16", "16:9")) {
                val shape = RoundedCornerShape(10.dp)
                Box(
                    Modifier.size(72.dp, 48.dp).background(Color(0xFF242424), shape)
                        .border(2.dp, if (choice == name) Accent else Color.Transparent, shape)
                        .clickable {
                            choice = name
                            base?.let { crop = centred(ratioOf(name, it), it.width, it.height) }
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(name, color = Color.White, fontSize = 13.sp) }
            }
        }

        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            val tools = listOf(
                "AI Retouch" to Icons.Outlined.AutoFixHigh, "Crop" to Icons.Outlined.Crop, "Doodle" to Icons.Outlined.Draw,
                "Text" to Icons.Outlined.TextFields, "Mosaic" to Icons.Outlined.BlurOn,
            )
            for ((name, icon) in tools) {
                val tint = if (name == "Crop") Accent else Color.LightGray
                Column(
                    Modifier.clickable { if (name != "Crop") Toast.makeText(context, "$name is coming later", Toast.LENGTH_SHORT).show() }.padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icon, null, tint = tint)
                    Text(name, color = tint, fontSize = 11.sp)
                }
            }
        }
    }
}
