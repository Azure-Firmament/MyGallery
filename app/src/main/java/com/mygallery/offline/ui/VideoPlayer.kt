package com.mygallery.offline.ui

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.os.Environment
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.ScreenRotation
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The thin rounded "<" used by every back button. */
val BackChevron: ImageVector = ImageVector.Builder("BackChevron", 24.dp, 24.dp, 24f, 24f).apply {
    path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
        moveTo(15f, 4f); lineTo(7f, 12f); lineTo(15f, 20f)
    }
}.build()

private fun clock(ms: Int) = "%02d:%02d".format(ms / 60000, ms / 1000 % 60)

private fun saveFrame(path: String, ms: Int): String? = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(path)
        val frame = retriever.getFrameAtTime(ms * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)!!
        val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "MyGallery")
        folder.mkdirs()
        File(folder, "Frame_${System.currentTimeMillis()}.jpg").also { file ->
            file.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        }.path
    } finally {
        retriever.release()
    }
}.getOrNull()

@Composable
fun VideoPlayerScreen(path: String, takenMillis: Long, startMs: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val scope = rememberCoroutineScope()
    var video by remember { mutableStateOf<VideoView?>(null) }
    var playing by remember { mutableStateOf(true) }
    var controls by remember { mutableStateOf(true) }
    var position by remember { mutableIntStateOf(startMs) }
    var duration by remember { mutableIntStateOf(0) }
    var seeking by remember { mutableStateOf(false) }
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
            .clickable(remember { MutableInteractionSource() }, null) { controls = !controls },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                val view = VideoView(c)
                view.setOnPreparedListener { player ->
                    duration = player.duration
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
                IconButton(onClick = {
                    val at = video?.currentPosition ?: position
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) { saveFrame(path, at) }
                        if (saved != null) MediaScannerConnection.scanFile(context, arrayOf(saved), null, null)
                        Toast.makeText(context, if (saved != null) "Saved to Pictures/MyGallery" else "Couldn't save the frame", Toast.LENGTH_SHORT).show()
                    }
                }) { Icon(Icons.Outlined.PhotoCamera, "Capture frame", tint = Color.White) }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
                IconButton(onClick = {
                    val landscape = context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    activity?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }, modifier = Modifier.align(Alignment.End)) { Icon(Icons.Outlined.ScreenRotation, "Rotate", tint = Color.White) }
                Text("${clock(position)} / ${clock(duration)}", color = Color.White, fontSize = 14.sp)
                Slider(
                    value = position.toFloat().coerceIn(0f, duration.toFloat()),
                    valueRange = 0f..duration.toFloat(),
                    onValueChange = { seeking = true; position = it.toInt(); video?.seekTo(position) },
                    onValueChangeFinished = { seeking = false },
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary),
                )
                IconButton(onClick = {
                    if (!playing && duration > 0 && position >= duration) { position = 0; video?.seekTo(0) }
                    playing = !playing
                }) { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(34.dp)) }
            }
        }
    }
}
