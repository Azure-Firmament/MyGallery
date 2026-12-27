package com.mygallery.offline.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Point
import android.graphics.SurfaceTexture
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.imageLoader
import coil.request.ImageRequest
import com.mygallery.offline.data.LiveEdit
import com.mygallery.offline.data.MediaTypes
import com.mygallery.offline.data.setLiveWallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

private val Handle = Color(0xFFF5D247)

private class Media(
    val width: Int,
    val height: Int,
    val still: Bitmap? = null,
    val animated: Drawable? = null,
    val durationMs: Int = 0,
) {
    val isVideo: Boolean get() = still == null && animated == null
}

class WallpaperActivity : ComponentActivity() {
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
        setContent { WallpaperEditor(File(path)) { finish() } }
    }

    companion object {
        const val EXTRA_PATH = "path"
    }
}

@Suppress("DEPRECATION")
private fun screenSize(context: Context): Point {
    val manager = context.getSystemService(WindowManager::class.java)
    return if (Build.VERSION.SDK_INT >= 30) {
        val bounds = manager.maximumWindowMetrics.bounds
        Point(bounds.width(), bounds.height())
    } else {
        Point().also { manager.defaultDisplay.getRealSize(it) }
    }
}

private suspend fun loadMedia(context: Context, file: File): Media? = withContext(Dispatchers.IO) {
    runCatching {
        val extension = file.extension.lowercase()
        if (MediaTypes.isVideo(extension)) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.path)
                fun number(key: Int) = retriever.extractMetadata(key)?.toIntOrNull() ?: 0
                val w = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                val h = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                val turned = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
                val duration = number(MediaMetadataRetriever.METADATA_KEY_DURATION)
                if (w <= 0 || h <= 0) null else Media(if (turned) h else w, if (turned) w else h, durationMs = duration)
            } finally {
                retriever.release()
            }
        } else {
            val moving = if (Build.VERSION.SDK_INT >= 28 && (extension == "gif" || extension == "webp")) {
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) as? AnimatedImageDrawable
            } else {
                null
            }
            if (moving != null) {
                Media(moving.intrinsicWidth, moving.intrinsicHeight, animated = moving)
            } else {
                val request = ImageRequest.Builder(context).data(file).size(4096).allowHardware(false).build()
                val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
                bitmap?.let { Media(it.width, it.height, still = it) }
            }
        }
    }.getOrNull()
}

/** A video's frame at the middle line, or the frame a paused GIF/WebP is holding. */
private suspend fun takeFrame(file: File, media: Media, atMs: Int): Bitmap? {
    val moving = media.animated
    if (moving != null) {
        // the drawable belongs to the main thread
        return runCatching {
            val bitmap = Bitmap.createBitmap(media.width, media.height, Bitmap.Config.ARGB_8888)
            moving.setBounds(0, 0, media.width, media.height)
            moving.draw(android.graphics.Canvas(bitmap))
            bitmap
        }.getOrNull()
    }
    return withContext(Dispatchers.IO) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.path)
                retriever.getFrameAtTime(atMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
            } finally {
                retriever.release()
            }
        }.getOrNull()
    }
}

/** The largest centred crop of the given shape, in fractions of the picture. */
private fun largestCrop(media: Media, ratio: Float): Rect {
    val own = media.width.toFloat() / media.height
    val w = if (own > ratio) ratio / own else 1f
    val h = if (own > ratio) 1f else own / ratio
    return Rect((1f - w) / 2f, (1f - h) / 2f, (1f + w) / 2f, (1f + h) / 2f)
}

private fun applyStill(context: Context, source: Bitmap, crop: Rect, which: Int): Boolean = runCatching {
    val screen = screenSize(context)
    val x = (crop.left * source.width).roundToInt().coerceIn(0, source.width - 1)
    val y = (crop.top * source.height).roundToInt().coerceIn(0, source.height - 1)
    val w = (crop.width * source.width).roundToInt().coerceIn(1, source.width - x)
    val h = (crop.height * source.height).roundToInt().coerceIn(1, source.height - y)
    val cut = Bitmap.createBitmap(source, x, y, w, h)
    val outW = (screen.y * w.toFloat() / h).roundToInt().coerceAtLeast(1)
    val result = Bitmap.createScaledBitmap(cut, outW, screen.y, true)
    val manager = WallpaperManager.getInstance(context)
    // some phones refuse the size hint; the wallpaper is still set
    runCatching { manager.suggestDesiredDimensions(outW, screen.y) }
    manager.setBitmap(result, null, false, which)
}.isSuccess

@Composable
private fun WallpaperEditor(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val screen = remember { screenSize(context) }
    val tall = screen.x.toFloat() / screen.y
    var media by remember { mutableStateOf<Media?>(null) }
    // live media only: "Still frame" chosen in the bar, then the frame once taken
    var stillMode by remember { mutableStateOf(false) }
    var frame by remember { mutableStateOf<Media?>(null) }
    var crop by remember { mutableStateOf(Rect(0f, 0f, 1f, 1f)) }
    var wide by remember { mutableStateOf(false) }
    var target by remember { mutableIntStateOf(WallpaperManager.FLAG_SYSTEM) }
    var start by remember { mutableIntStateOf(0) }
    var end by remember { mutableIntStateOf(0) }
    var position by remember { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    // the frame under the trim handle being dragged
    var peek by remember { mutableIntStateOf(-1) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(file) {
        val loaded = loadMedia(context, file)
        if (loaded == null) {
            Toast.makeText(context, "Could not open this file", Toast.LENGTH_SHORT).show()
            onClose()
        } else {
            crop = largestCrop(loaded, tall)
            end = loaded.durationMs
            media = loaded
        }
    }

    val current = frame ?: media
    val still = current?.still
    val live = current != null && still == null
    val fromLive = frame != null

    fun back() {
        if (frame != null) {
            frame = null
            wide = false
            media?.let { crop = largestCrop(it, tall) }
            busy = false
        } else {
            onClose()
        }
    }
    BackHandler(enabled = fromLive) { back() }
    val ratio = if (current != null && wide) minOf(current.width.toFloat() / current.height, tall * 2f) else tall

    fun setNow() {
        val item = frame ?: media ?: return
        if (busy) return
        busy = true
        if (item.still == null && stillMode) {
            val at = position
            scope.launch {
                val taken = takeFrame(file, item, at)
                if (taken == null) {
                    Toast.makeText(context, "Could not take that frame", Toast.LENGTH_SHORT).show()
                } else {
                    frame = Media(taken.width, taken.height, still = taken)
                }
                busy = false
            }
            return
        }
        val picture = item.still
        if (picture != null) {
            val chosen = target
            val area = crop
            scope.launch {
                val done = withContext(Dispatchers.IO) { applyStill(context, picture, area, chosen) }
                Toast.makeText(context, if (done) "Wallpaper set" else "Could not set the wallpaper", Toast.LENGTH_SHORT).show()
                if (done) onClose() else busy = false
            }
        } else {
            val edit = LiveEdit(item.isVideo, crop.left, crop.top, crop.right, crop.bottom, start, if (end >= item.durationMs) 0 else end)
            setLiveWallpaper(context, file, edit) { opened -> if (opened) onClose() else busy = false }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(72.dp)) {
            Box(Modifier.align(Alignment.CenterStart).padding(start = 11.dp).size(48.dp).clickable { back() }, Alignment.Center) {
                Icon(Icons.Filled.Close, "Cancel", tint = Color(0xFFD0D0D0), modifier = Modifier.size(28.dp))
            }
            Text("Crop", color = Color(0xFFDDDDDD), fontSize = 19.sp, fontWeight = FontWeight.Medium, modifier = Modifier.align(Alignment.Center))
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 11.dp).size(48.dp).clickable(enabled = current != null && !busy) { setNow() }, Alignment.Center) {
                Icon(Icons.Filled.Check, "Set wallpaper", tint = Color(0xFFD0D0D0), modifier = Modifier.size(30.dp))
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 22.dp, vertical = 28.dp)) {
            if (current != null) {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val own = current.width.toFloat() / current.height
                    val boxRatio = constraints.maxWidth.toFloat() / constraints.maxHeight
                    val widthPx = if (own > boxRatio) constraints.maxWidth.toFloat() else constraints.maxHeight * own
                    val heightPx = widthPx / own
                    val density = LocalDensity.current
                    Box(Modifier.size(with(density) { widthPx.toDp() }, with(density) { heightPx.toDp() })) {
                        val moving = current.animated
                        LaunchedEffect(moving, stillMode) {
                            // stopping holds the frame that "Still frame" will use
                            val animation = moving as? android.graphics.drawable.Animatable
                            if (stillMode) animation?.stop() else animation?.start()
                        }
                        if (still != null) {
                            val shown: ImageBitmap = remember(still) { still.asImageBitmap() }
                            Image(shown, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                        } else if (moving != null) {
                            AndroidView(
                                factory = { ctx ->
                                    ImageView(ctx).apply {
                                        scaleType = ImageView.ScaleType.FIT_XY
                                        setImageDrawable(moving)
                                        (moving as? android.graphics.drawable.Animatable)?.start()
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            TrimPreview(file, start, end, if (peek >= 0) peek else position, scrubbing || stillMode) { position = it }
                        }
                        CropBox(current, crop, ratio) { crop = it }
                    }
                }
            }
            if (current != null && still != null) {
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 21.dp).clip(RoundedCornerShape(3.dp))) {
                    ShapeButton(selected = wide, upright = false) {
                        wide = true
                        crop = largestCrop(current, minOf(current.width.toFloat() / current.height, tall * 2f))
                    }
                    ShapeButton(selected = !wide, upright = true) {
                        wide = false
                        crop = largestCrop(current, tall)
                    }
                }
            }
            if (current != null && current.isVideo && current.durationMs > 0) {
                TrimTimeline(
                    file.path, current.durationMs, position, start, end, handles = !stillMode,
                    onScrub = {
                        scrubbing = it
                        if (!it) peek = -1
                    },
                    onPosition = { position = it },
                    onStart = {
                        start = it
                        peek = it
                    },
                    onEnd = {
                        end = it
                        peek = it
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
        if (live) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF2A2A2A)))
            Row(Modifier.fillMaxWidth().height(65.dp)) {
                TargetTab(Icons.Filled.PlayArrow, "Live wallpaper", !stillMode) { stillMode = false }
                TargetTab(Icons.Filled.Image, "Still frame", stillMode) { stillMode = true }
            }
        }
        if (current != null && !live) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF2A2A2A)))
            Row(Modifier.fillMaxWidth().height(65.dp)) {
                TargetTab(Icons.Filled.Image, "Home screen wallpaper", target == WallpaperManager.FLAG_SYSTEM) { target = WallpaperManager.FLAG_SYSTEM }
                TargetTab(Icons.Filled.Lock, "Lock screen wallpaper", target == WallpaperManager.FLAG_LOCK) { target = WallpaperManager.FLAG_LOCK }
                val both = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                TargetTab(Icons.AutoMirrored.Filled.ExitToApp, "Set as both", target == both) { target = both }
            }
        }
    }
    // covers the editor while the phone applies the picture
    if (busy) Box(Modifier.fillMaxSize().background(Color(0xCC000000)).pointerInput(Unit) { detectTapGestures { } }, Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.material3.CircularProgressIndicator(color = Color.White)
            Text("Setting wallpaper…", color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(top = 16.dp))
        }
    }
}

@Composable
private fun RowScope.TargetTab(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).fillMaxHeight().clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = if (selected) Color(0xFF4E8CE0) else Color(0xFFA6A6A6), modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, color = if (selected) Color(0xFFF5B5B8) else Color(0xFF7A8078), fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun ShapeButton(selected: Boolean, upright: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(50.dp, 30.dp).background(if (selected) Color(0xFF737373) else Color(0x66FFFFFF)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(16.dp)) {
            val s = size.width
            val line = 1.3.dp.toPx()
            fun stroke(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(Color.White, Offset(x1 * s, y1 * s), Offset(x2 * s, y2 * s), line, StrokeCap.Round)
            rotate(if (upright) 90f else 0f) {
                // top and bottom of the frame, with a double arrow between them
                stroke(.15f, .12f, .85f, .12f); stroke(.15f, .12f, .15f, .28f); stroke(.85f, .12f, .85f, .28f)
                stroke(.15f, .88f, .85f, .88f); stroke(.15f, .88f, .15f, .72f); stroke(.85f, .88f, .85f, .72f)
                stroke(0f, .5f, 1f, .5f)
                stroke(0f, .5f, .18f, .34f); stroke(0f, .5f, .18f, .66f)
                stroke(1f, .5f, .82f, .34f); stroke(1f, .5f, .82f, .66f)
            }
        }
    }
}

/** Drag inside to move the crop, drag a corner to resize it. Its shape stays fixed. */
@Composable
private fun CropBox(media: Media, crop: Rect, ratio: Float, onCrop: (Rect) -> Unit) {
    val latest by rememberUpdatedState(crop)
    val report by rememberUpdatedState(onCrop)
    Canvas(
        Modifier.fillMaxSize().pointerInput(media, ratio) {
            var corner = -1
            var moving = false
            var finger = Offset.Zero
            var from = Rect(0f, 0f, 1f, 1f)
            detectDragGestures(
                onDragStart = { down ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    from = Rect(latest.left * w, latest.top * h, latest.right * w, latest.bottom * h)
                    finger = down
                    val corners = listOf(from.topLeft, from.topRight, from.bottomLeft, from.bottomRight)
                    corner = corners.indexOfFirst { (it - down).getDistance() < 36.dp.toPx() }
                    moving = corner < 0 && from.contains(down)
                },
            ) { change, amount ->
                change.consume()
                finger += amount
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                if (moving) {
                    val x = (latest.left * w + amount.x).coerceIn(0f, (w - latest.width * w).coerceAtLeast(0f))
                    val y = (latest.top * h + amount.y).coerceIn(0f, (h - latest.height * h).coerceAtLeast(0f))
                    report(Rect(x / w, y / h, x / w + latest.width, y / h + latest.height))
                } else if (corner >= 0) {
                    val leftSide = corner == 0 || corner == 2
                    val topSide = corner == 0 || corner == 1
                    val anchorX = if (leftSide) from.right else from.left
                    val anchorY = if (topSide) from.bottom else from.top
                    val room = minOf(
                        if (leftSide) anchorX else w - anchorX,
                        (if (topSide) anchorY else h - anchorY) * ratio,
                    )
                    val wanted = maxOf(abs(finger.x - anchorX), abs(finger.y - anchorY) * ratio)
                    val newW = wanted.coerceIn(minOf(64.dp.toPx(), room), room)
                    val newH = newW / ratio
                    val x = if (leftSide) anchorX - newW else anchorX
                    val y = if (topSide) anchorY - newH else anchorY
                    report(Rect(x / w, y / h, (x + newW) / w, (y + newH) / h))
                }
            }
        },
    ) {
        val box = Rect(crop.left * size.width, crop.top * size.height, crop.right * size.width, crop.bottom * size.height)
        val dim = Color(0x99000000)
        drawRect(dim, Offset.Zero, Size(size.width, box.top))
        drawRect(dim, Offset(0f, box.bottom), Size(size.width, size.height - box.bottom))
        drawRect(dim, Offset(0f, box.top), Size(box.left, box.height))
        drawRect(dim, Offset(box.right, box.top), Size(size.width - box.right, box.height))
        drawRect(Handle, box.topLeft, box.size, style = Stroke(1.dp.toPx()))
        val thick = 3.dp.toPx()
        val long = 27.dp.toPx()
        for (leftSide in listOf(true, false)) {
            for (topSide in listOf(true, false)) {
                val x = if (leftSide) box.left - thick else box.right + thick
                val y = if (topSide) box.top - thick else box.bottom + thick
                drawRect(Handle, Offset(if (leftSide) x else x - long, if (topSide) y else y - thick), Size(long, thick))
                drawRect(Handle, Offset(if (leftSide) x else x - thick, if (topSide) y else y - long), Size(thick, long))
            }
        }
    }
}

private class PreviewPlayer {
    var player: MediaPlayer? = null
    var ready = false
}

/** Muted video that loops between start and end, or shows the scrubbed frame. */
@Composable
private fun TrimPreview(file: File, start: Int, end: Int, position: Int, scrubbing: Boolean, onPosition: (Int) -> Unit) {
    val holder = remember(file) { PreviewPlayer() }
    val report by rememberUpdatedState(onPosition)
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                        val created = MediaPlayer()
                        holder.player = created
                        runCatching {
                            created.setDataSource(file.path)
                            val output = Surface(surface)
                            created.setSurface(output)
                            output.release()
                            created.setVolume(0f, 0f)
                            created.setOnPreparedListener { holder.ready = true }
                            created.prepareAsync()
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        holder.ready = false
                        holder.player?.release()
                        holder.player = null
                        return true
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
    LaunchedEffect(scrubbing, position) {
        if (!scrubbing) return@LaunchedEffect
        // a new preview may still be preparing
        while (!holder.ready) delay(40L)
        val current = holder.player
        if (current != null) {
            current.pause()
            current.seekTo(position.toLong(), MediaPlayer.SEEK_CLOSEST)
        }
    }
    LaunchedEffect(scrubbing, start, end) {
        if (scrubbing) return@LaunchedEffect
        var fresh = true
        while (true) {
            val current = holder.player
            if (current != null && holder.ready) {
                val now = current.currentPosition
                if (fresh || now >= end - 30 || now < start - 500 || !current.isPlaying) {
                    if (now >= end - 30 || now < start || now >= end) current.seekTo(start.toLong(), MediaPlayer.SEEK_CLOSEST)
                    current.start()
                    fresh = false
                } else {
                    report(now)
                }
            }
            delay(40L)
        }
    }
}

private fun stamp(ms: Int) = "%02d:%02d.%d".format(ms / 60000, ms / 1000 % 60, ms / 100 % 10)

/** Frames sliding under a fixed middle line, as in the viewer, with two yellow trim handles. */
@Composable
private fun TrimTimeline(
    path: String,
    duration: Int,
    position: Int,
    start: Int,
    end: Int,
    handles: Boolean,
    onScrub: (Boolean) -> Unit,
    onPosition: (Int) -> Unit,
    onStart: (Int) -> Unit,
    onEnd: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = (duration / 3000).coerceIn(6, 60)
    val frames = remember(path, count) { mutableStateListOf<ImageBitmap?>().apply { repeat(count) { add(null) } } }
    LaunchedEffect(path, count) {
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(path)
                for (i in 0 until count) {
                    ensureActive()
                    val frame = retriever.getFrameAtTime(duration * 1000L * i / count) ?: continue
                    val width = (frame.width * 90 / frame.height).coerceAtLeast(1)
                    frames[i] = Bitmap.createScaledBitmap(frame, width, 90, true).asImageBitmap()
                }
            } catch (e: RuntimeException) {
                // unreadable video: the strip stays empty
            } finally {
                retriever.release()
            }
        }
    }
    val thumb = 70.dp
    val stripPx = with(LocalDensity.current) { thumb.toPx() } * count
    val at by rememberUpdatedState(position)
    val trimming by rememberUpdatedState(handles)
    val first by rememberUpdatedState(start)
    val last by rememberUpdatedState(end)
    val scrub by rememberUpdatedState(onScrub)
    val movePosition by rememberUpdatedState(onPosition)
    val moveStart by rememberUpdatedState(onStart)
    val moveEnd by rememberUpdatedState(onEnd)
    Column(modifier.fillMaxWidth().background(Color(0xB3000000)).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (handles) "${stamp(start)} – ${stamp(end)}" else stamp(position), color = Color.White, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(44.dp).clipToBounds().pointerInput(path, stripPx) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val middle = size.width / 2f
                    fun screenX(ms: Int) = middle + (ms - at).toFloat() / duration * stripPx
                    val toStart = abs(down.position.x - screenX(first))
                    val toEnd = abs(down.position.x - screenX(last))
                    // 0 scrubs the strip, 1 drags the start handle, 2 the end handle
                    val mode = when {
                        !trimming || minOf(toStart, toEnd) > 22.dp.toPx() -> 0
                        toStart <= toEnd -> 1
                        else -> 2
                    }
                    val gap = minOf(1000, duration)
                    var value = (when (mode) { 1 -> first; 2 -> last; else -> at }).toFloat()
                    var lastX = down.position.x
                    scrub(true)
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val moved = (change.position.x - lastX) / stripPx * duration
                            lastX = change.position.x
                            change.consume()
                            when (mode) {
                                0 -> {
                                    value = (value - moved).coerceIn(0f, duration.toFloat())
                                    movePosition(value.roundToInt())
                                }
                                1 -> {
                                    value = (value + moved).coerceIn(0f, (last - gap).coerceAtLeast(0).toFloat())
                                    moveStart(value.roundToInt())
                                }
                                else -> {
                                    value = (value + moved).coerceIn(minOf(first + gap, duration).toFloat(), duration.toFloat())
                                    moveEnd(value.roundToInt())
                                }
                            }
                        }
                    } finally {
                        scrub(false)
                    }
                }
            },
            contentAlignment = Alignment.CenterStart,
        ) {
            val middle = constraints.maxWidth / 2f
            Row(
                Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                    .offset { IntOffset((middle - position.toFloat() / duration * stripPx).roundToInt(), 0) },
            ) {
                frames.forEach { frame ->
                    Box(Modifier.size(thumb, 36.dp).background(Color(0xFF222222))) {
                        if (frame != null) Image(frame, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
            }
            Canvas(Modifier.fillMaxSize()) {
                val left = middle + (start - position).toFloat() / duration * stripPx
                val right = middle + (end - position).toFloat() / duration * stripPx
                val top = 2.dp.toPx()
                val high = size.height - top * 2
                val bar = 10.dp.toPx()
                if (handles) {
                    drawRect(Handle, Offset(left - bar, top), Size(bar, high))
                    drawRect(Handle, Offset(right, top), Size(bar, high))
                    drawRect(Handle, Offset(left, top), Size(right - left, 2.dp.toPx()))
                    drawRect(Handle, Offset(left, top + high - 2.dp.toPx()), Size(right - left, 2.dp.toPx()))
                }
                drawRect(Color.White, Offset(middle - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
            }
        }
    }
}
