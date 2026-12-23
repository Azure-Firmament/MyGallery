package com.mygallery.offline.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaScannerConnection
import android.os.Environment
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** The thin rounded "<" used by every back button. */
val BackChevron: ImageVector = ImageVector.Builder("BackChevron", 24.dp, 24.dp, 24f, 24f).apply {
    path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
        moveTo(15f, 4f); lineTo(7f, 12f); lineTo(15f, 20f)
    }
}.build()

private fun clock(ms: Int) = "%02d:%02d".format(ms / 60000, ms / 1000 % 60)

private fun grabFrame(path: String, ms: Int): Bitmap? = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(path)
        retriever.getFrameAtTime(ms * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
    } finally {
        retriever.release()
    }
}.getOrNull()

private fun saveFrame(frame: Bitmap): String? = runCatching {
    val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "MyGallery")
    folder.mkdirs()
    File(folder, "Frame_${System.currentTimeMillis()}.jpg").also { file ->
        file.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    }.path
}.getOrNull()

private const val MY_PLAYER = "space.manus.darkplay.t148818584262950"

private fun openInMyPlayer(context: Context, path: String) {
    val view = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "video/*")
            .setPackage(MY_PLAYER)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }.getOrNull()
    if (view != null && runCatching { context.startActivity(view) }.isSuccess) return
    // it takes no video files from other apps: open the app itself, if it is there
    val launch = context.packageManager.getLaunchIntentForPackage(MY_PLAYER)
    if (launch != null) context.startActivity(launch)
    Toast.makeText(
        context,
        if (launch != null) "My Video Player can't receive this video" else "My Video Player isn't installed",
        Toast.LENGTH_LONG,
    ).show()
}

private class Shot(val frame: Bitmap) {
    var path by mutableStateOf<String?>(null)
}

/** Preview of a capture: shrinks from full screen into the top right corner, then leaves to the right. */
@Composable
private fun CaptureWindow(shot: Shot, leaving: Boolean, onBounds: (Rect) -> Unit, onDismiss: () -> Unit, onGone: () -> Unit, onOpen: () -> Unit) {
    val shrink = remember(shot) { Animatable(0f) }
    val exit = remember(shot) { Animatable(0f) }
    var dragged by remember(shot) { mutableFloatStateOf(0f) }
    val dismiss by rememberUpdatedState(onDismiss)
    val open by rememberUpdatedState(onOpen)
    LaunchedEffect(shot) {
        shrink.animateTo(1f, tween(380, easing = CubicBezierEasing(.2f, .8f, .2f, 1f)))
        delay(1620)
        dismiss()
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fullW = constraints.maxWidth.toFloat()
        val fullH = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val top = with(density) { 96.dp.toPx() } + WindowInsets.safeDrawing.getTop(density)
        val margin = with(density) { 13.dp.toPx() }
        val ratio = shot.frame.width.toFloat() / shot.frame.height.coerceAtLeast(1)
        // fit the video's own shape inside a corner box
        val width = minOf(minOf(fullW, fullH) * .42f, maxOf(fullW, fullH) * .24f * ratio)
        val height = width / ratio
        val left = fullW - width - margin
        LaunchedEffect(leaving) {
            if (leaving) {
                exit.animateTo(fullW - left, tween(260, easing = FastOutLinearInEasing))
                onGone()
            }
        }
        val t = shrink.value
        LaunchedEffect(left, top, width, height) { onBounds(Rect(left, top, left + width, top + height)) }
        Box(
            Modifier
                .offset { IntOffset((left * t + dragged + exit.value).roundToInt(), (top * t).roundToInt()) }
                .size(with(density) { (fullW + (width - fullW) * t).toDp() }, with(density) { (fullH + (height - fullH) * t).toDp() })
                .background(Color.Black)
                .border(3.dp, Color.White)
                .padding(3.dp)
                .pointerInput(shot) { detectTapGestures { open() } }
                .pointerInput(shot) {
                    detectHorizontalDragGestures(
                        onDragEnd = { if (dragged > 24.dp.toPx()) dismiss() else dragged = 0f },
                        onDragCancel = { dragged = 0f },
                    ) { change, amount ->
                        change.consume()
                        dragged = (dragged + amount).coerceAtLeast(0f)
                    }
                },
        ) {
            Image(shot.frame.asImageBitmap(), "Screenshot", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun VideoPlayerScreen(path: String, takenMillis: Long, startMs: Int, onClose: () -> Unit, onOpenShot: (String, Int, Int) -> Unit) {
    var shot by remember { mutableStateOf<Shot?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var shotBounds by remember { mutableStateOf(Rect.Zero) }
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val scope = rememberCoroutineScope()
    var video by remember { mutableStateOf<VideoView?>(null) }
    var playing by remember { mutableStateOf(true) }
    var controls by remember { mutableStateOf(true) }
    var position by remember { mutableIntStateOf(startMs) }
    var duration by remember { mutableIntStateOf(0) }
    var seeking by remember { mutableStateOf(false) }
    var loop by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    BackHandler(onBack = onClose)
    DisposableEffect(Unit) {
        val previous = activity?.requestedOrientation
        val bars = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) playing = false
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose {
            activity?.lifecycle?.removeObserver(observer)
            bars?.show(WindowInsetsCompat.Type.systemBars())
            if (previous != null) activity?.requestedOrientation = previous
        }
    }
    LaunchedEffect(video) {
        while (true) {
            if (!seeking && playing) video?.let { position = it.currentPosition }
            delay(200)
        }
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) {
                // any touch outside the capture window sends it away
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (shot != null && !shotBounds.contains(down.position)) leaving = true
                }
            }
            .clickable(remember { MutableInteractionSource() }, null) { controls = !controls },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                val view = VideoView(c)
                view.setOnPreparedListener { player ->
                    duration = player.duration
                    mediaPlayer = player
                    player.isLooping = loop
                    // open the way the video was shot
                    activity?.requestedOrientation = if (player.videoWidth > player.videoHeight)
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    view.seekTo(position)
                    if (playing) view.start()
                }
                view.setOnCompletionListener { playing = false; position = duration }
                view.setOnErrorListener { _, _, _ ->
                    Toast.makeText(c, "This video can't be played", Toast.LENGTH_SHORT).show()
                    onClose()
                    true
                }
                view.setVideoPath(path)
                video = view
                FrameLayout(c).apply { addView(view, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER)) }
            },
            update = { if (playing) video?.start() else video?.pause() },
            onRelease = { video?.stopPlayback() },
        )
        if (controls) {
            Row(Modifier.align(Alignment.TopStart).fillMaxWidth().safeDrawingPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(BackChevron, "Back", tint = Color.White) }
                Column(Modifier.weight(1f).padding(start = 6.dp)) {
                    Text(SimpleDateFormat("d MMMM", Locale.getDefault()).format(Date(takenMillis)), color = Color.White, fontSize = 20.sp)
                    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(takenMillis)), color = Color.Gray, fontSize = 13.sp)
                }
                IconButton(onClick = { openInMyPlayer(context, path) }) {
                    Icon(Icons.Outlined.SmartDisplay, "Open in My Video Player", tint = Color.White)
                }
                IconButton(onClick = {
                    val at = video?.currentPosition ?: position
                    scope.launch {
                        val frame = withContext(Dispatchers.IO) { grabFrame(path, at) }
                        if (frame == null) {
                            Toast.makeText(context, "Couldn't capture the frame", Toast.LENGTH_SHORT).show()
                            return@launch
                        }
                        val next = Shot(frame)
                        leaving = false
                        shot = next
                        val saved = withContext(Dispatchers.IO) { saveFrame(frame) }
                        if (saved != null) {
                            next.path = saved
                            MediaScannerConnection.scanFile(context, arrayOf(saved), null, null)
                        } else {
                            Toast.makeText(context, "Couldn't save the frame", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Icon(Icons.Outlined.PhotoCamera, "Capture frame", tint = Color.White) }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
                Text("${clock(position)} / ${clock(duration)}", color = Color.White, fontSize = 14.sp)
                Slider(
                    value = position.toFloat().coerceIn(0f, duration.toFloat()),
                    valueRange = 0f..duration.toFloat(),
                    onValueChange = { seeking = true; position = it.toInt(); video?.seekTo(position) },
                    onValueChangeFinished = { seeking = false },
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary),
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (!playing && duration > 0 && position >= duration) { position = 0; video?.seekTo(0) }
                        playing = !playing
                    }) { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(34.dp)) }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        loop = !loop
                        runCatching { mediaPlayer?.isLooping = loop }
                        // switched on after the video already ended: start it again
                        if (loop && !playing && duration > 0 && position >= duration) { position = 0; video?.seekTo(0); playing = true }
                    }) { Icon(Icons.Outlined.Repeat, if (loop) "Loop on" else "Loop off", tint = if (loop) MaterialTheme.colorScheme.primary else Color.White) }
                    IconButton(onClick = {
                        val landscape = context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                        activity?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }) { Icon(Icons.Outlined.ScreenRotation, "Rotate", tint = Color.White) }
                }
            }
        }
        shot?.let { current ->
            CaptureWindow(
                current, leaving,
                onBounds = { shotBounds = it },
                onDismiss = { leaving = true },
                onGone = { shot = null; leaving = false },
                onOpen = { current.path?.let { onOpenShot(it, current.frame.width, current.frame.height) } },
            )
        }
    }
}

class VideoState {
    var position by mutableIntStateOf(0)
    var duration by mutableIntStateOf(0)
    var view: VideoView? = null
    var scrubbing = false
    private var player: MediaPlayer? = null
    private var busy = false
    private var pending = -1

    fun attach(mp: MediaPlayer) {
        player = mp
        busy = false
        pending = -1
        mp.setOnSeekCompleteListener {
            busy = false
            if (pending >= 0) { val next = pending; pending = -1; seek(next) }
        }
    }

    fun detach() { player = null; view = null }

    /** Exact seek (VideoView alone jumps back to the last key frame); one at a time, latest wins. */
    fun seek(ms: Int) {
        val mp = player ?: return
        if (busy) { pending = ms; return }
        busy = true
        mp.seekTo(ms.toLong(), MediaPlayer.SEEK_CLOSEST)
    }
}

val SvpIcon: ImageVector = ImageVector.Builder("Svp", 24.dp, 24.dp, 24f, 24f).apply {
    path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineJoin = StrokeJoin.Round) {
        moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 19f); lineTo(3f, 19f); close()
    }
    path(fill = SolidColor(Color.Black)) { moveTo(10f, 8.5f); lineTo(16f, 12f); lineTo(10f, 15.5f); close() }
}.build()

/** Frames of the playing video, sliding under a line fixed in the middle of the screen. */
@Composable
fun VideoTimeline(
    path: String, state: VideoState, paused: Boolean,
    before: List<Any>, after: List<Any>, onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // how far the finger has gone past either end of the video, into the neighbouring photos
    var over by remember(path) { mutableFloatStateOf(0f) }
    val currentStep by rememberUpdatedState(onStep)
    // the time stamp shows only while the timeline is being touched, and briefly after
    var touching by remember(path) { mutableStateOf(false) }
    var stamp by remember(path) { mutableStateOf(false) }
    LaunchedEffect(touching) {
        if (touching) stamp = true else if (stamp) { delay(1500); stamp = false }
    }
    val duration = state.duration
    val count = (duration / 3000).coerceIn(6, 60)
    val frames = remember(path, count) { mutableStateListOf<ImageBitmap?>().apply { repeat(count) { add(null) } } }
    LaunchedEffect(path, count, duration > 0) {
        if (duration <= 0) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(path)
                for (i in 0 until count) {
                    ensureActive()
                    val frame = retriever.getFrameAtTime(duration * 1000L * i / count) ?: continue
                    val height = 90
                    val width = (frame.width * height / frame.height).coerceAtLeast(1)
                    frames[i] = Bitmap.createScaledBitmap(frame, width, height, true).asImageBitmap()
                }
            } catch (e: RuntimeException) {
                // unreadable video: the strip stays empty
            } finally {
                retriever.release()
            }
        }
    }
    val currentPaused by rememberUpdatedState(paused)
    val thumb = 70.dp
    val stripPx = with(LocalDensity.current) { thumb.toPx() } * count
    Box(modifier, contentAlignment = Alignment.Center) {
    BoxWithConstraints(
        Modifier.fillMaxSize().clipToBounds().pointerInput(path) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                touching = true
                try {
                    do { val event = awaitPointerEvent(PointerEventPass.Initial) } while (event.changes.any { it.pressed })
                } finally {
                    touching = false
                }
            }
        }.pointerInput(path, stripPx) {
            val finish = {
                val past = kotlin.math.abs(over)
                if (past > 26.dp.toPx()) {
                    val steps = 1 + ((past - 26.dp.toPx()) / 27.dp.toPx()).toInt()
                    currentStep(if (over < 0f) -steps else steps)
                }
                over = 0f
                state.scrubbing = false
                if (!currentPaused) state.view?.start()
                Unit
            }
            detectHorizontalDragGestures(
                onDragStart = { state.scrubbing = true; state.view?.pause() },
                onDragEnd = finish,
                onDragCancel = finish,
            ) { change, amount ->
                change.consume()
                if (state.duration > 0) {
                    val target = state.position.toFloat() / state.duration * stripPx + over - amount
                    val inside = target.coerceIn(0f, stripPx)
                    over = target - inside
                    state.position = (inside / stripPx * state.duration).roundToInt()
                    state.seek(state.position)
                }
            }
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        val middle = constraints.maxWidth / 2f
        val leadPx = with(LocalDensity.current) { if (before.isEmpty()) 0f else (before.size * 27 + 12).dp.toPx() }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true).offset {
                val fraction = if (state.duration > 0) state.position.toFloat() / state.duration else 0f
                IntOffset((middle - leadPx - fraction * stripPx - over).roundToInt(), 0)
            },
        ) {
            before.forEachIndexed { i, model ->
                Neighbour(model) { currentStep(i - before.size) }
                Spacer(Modifier.width(1.dp))
            }
            if (before.isNotEmpty()) Spacer(Modifier.width(12.dp))
            frames.forEach { frame ->
                Box(Modifier.size(thumb, 30.dp).background(Color(0xFF222222))) {
                    if (frame != null) Image(frame, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            if (after.isNotEmpty()) Spacer(Modifier.width(12.dp))
            after.forEachIndexed { i, model ->
                Spacer(Modifier.width(1.dp))
                Neighbour(model) { currentStep(i + 1) }
            }
        }
        Box(Modifier.align(Alignment.Center).width(2.dp).height(32.dp).background(Color.White))
    }
        if (stamp) Row(
            Modifier.align(Alignment.TopCenter).offset(y = (-38).dp)
                .background(Color(0xFF1C1C1C), RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(clock(state.position), color = Color.White, fontSize = 13.sp)
            Text("/" + clock(duration), color = Color.Gray, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Neighbour(model: Any, onClick: () -> Unit) {
    coil.compose.AsyncImage(model, null, contentScale = ContentScale.Crop, modifier = Modifier.size(26.dp, 42.dp).clickable(onClick = onClick))
}
