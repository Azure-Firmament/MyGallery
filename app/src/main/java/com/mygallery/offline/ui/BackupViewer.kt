package com.mygallery.offline.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.LruCache
import android.view.Surface
import android.view.TextureView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.ImageLoader
import coil.compose.AsyncImage
import com.mygallery.offline.EXTRA_BACKUP_PATH
import com.mygallery.offline.albumIntent
import com.mygallery.offline.data.BackupAuto
import com.mygallery.offline.data.BackupLink
import com.mygallery.offline.data.GalleryPreferencesRepository
import com.mygallery.offline.data.GalleryRepository
import com.mygallery.offline.data.GalleryTheme
import com.mygallery.offline.data.OcrPage
import com.mygallery.offline.data.OcrStore
import com.mygallery.offline.data.StorageAccess
import com.mygallery.offline.data.StreamBackup
import com.mygallery.offline.data.StreamItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer

/** Shows a .mzs opened from a file manager, without extracting it. */
class BackupViewActivity : ComponentActivity() {
    companion object {
        /** The folder to show, when the gallery switches to one that isn't on this phone. */
        const val EXTRA_FOLDER = "folder"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val uri = intent?.data
        if (uri == null) {
            finish()
            return
        }
        setContent {
            val context = LocalContext.current
            val repository = remember { GalleryPreferencesRepository(context) }
            val prefs by repository.preferences.collectAsState(initial = null)
            val current = prefs ?: return@setContent
            val dark = when (current.theme) {
                GalleryTheme.DARK -> true
                GalleryTheme.LIGHT -> false
                else -> isSystemInDarkTheme()
            }
            val dynamic = if (current.dynamicColors && Build.VERSION.SDK_INT >= 31) {
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else null
            val bg = if (dark) Color.Black else Color.White
            val text = if (dark) Color(0xFFEEEEEE) else Color(0xFF111111)
            val accent = dynamic?.primary ?: if (dark) Color(0xFF4A86E8) else Color(0xFF2F6FDC)
            val colors = BackupColors(
                bg, if (dark) Color(0xFF141414) else Color(0xFFF0F2F5), text,
                if (dark) Color(0xFF8A8A8A) else Color(0xFF6B7280), accent, if (dark) Color(0xFF222222) else Color(0xFFE3E5E8),
            )
            val scheme = if (dark) darkColorScheme(primary = accent, background = bg, surface = bg) else lightColorScheme(primary = accent, background = bg, surface = bg)
            MaterialTheme(colorScheme = scheme) {
                Box(Modifier.fillMaxSize().background(bg)) {
                    BackupScreen(uri, intent.getStringExtra(EXTRA_FOLDER), colors, if (dark) Color(0xFF2A2A2A) else Color(0xFFF4F4F4), current.showHiddenFolders)
                }
            }
        }
    }
}

@Composable
private fun BackupScreen(uri: Uri, wanted: String?, colors: BackupColors, windowColor: Color, showHidden: Boolean) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<File?>(null) }
    var folders by remember { mutableStateOf<List<Pair<String, String?>>>(emptyList()) }
    var stream by remember { mutableStateOf<StreamBackup?>(null) }
    var password by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    fun leave(message: String) {
        toast(message)
        activity.finish()
    }
    fun unlock() {
        val source = file ?: return
        busy = true
        error = null
        scope.launch {
            try {
                stream = withContext(Dispatchers.IO) { StreamBackup.open(source, password) }
                asking = false
            } catch (failure: Exception) {
                error = failure.message ?: "Couldn't read this file"
                asking = true
            }
            busy = false
        }
    }
    LaunchedEffect(Unit) {
        if (GalleryRepository(context).storageAccess() != StorageAccess.ALL_FILES) {
            leave("Open Azure Gallery and allow All files access first")
            return@LaunchedEffect
        }
        val name = withContext(Dispatchers.IO) { BackupLink.displayName(context, uri) }
        if (!name.endsWith(".mzs", ignoreCase = true)) {
            leave("Not a Azure Gallery back-up")
            return@LaunchedEffect
        }
        val found = withContext(Dispatchers.IO) { BackupLink.resolve(context, uri) }
        if (found == null) {
            leave("Couldn't locate the file. Use Add album > From Back-Up.")
            return@LaunchedEffect
        }
        file = found
        val link = withContext(Dispatchers.IO) { BackupLink.find(context, found) }
        val dir = link?.albumDir
        folders = link?.folders.orEmpty()
        if (dir != null && wanted == null) {
            val open = albumIntent(context, dir, fresh = false)
            if (folders.size > 1) open.putExtra(EXTRA_BACKUP_PATH, found.absolutePath)
            context.startActivity(open)
            activity.finish()
            return@LaunchedEffect
        }
        val saved = link?.password
        if (saved != null) {
            password = saved
            unlock()
        } else {
            asking = true
            busy = false
        }
    }
    DisposableEffect(stream) {
        val open = stream
        onDispose { open?.close() }
    }

    val opened = stream
    val source = file
    if (opened != null && source != null) {
        val extracted = folders.mapNotNull { (name, dir) -> dir?.let { name to it } }.toMap()
        BackupAlbum(opened, source, password, colors, windowColor, showHidden, ::toast, wanted, extracted)
    } else if (asking) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(16.dp), verticalArrangement = Arrangement.Center) {
            Text(source?.name.orEmpty(), color = colors.muted, fontSize = 15.sp)
            OutlinedTextField(
                value = password, onValueChange = { password = it; error = null }, singleLine = true, label = { Text("Password") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            error?.let { Text(it, color = Color(0xFFFF6B60), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
            Button(onClick = { unlock() }, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Open") }
        }
    } else if (busy) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = colors.accent) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BackupAlbum(
    backup: StreamBackup, file: File, password: String, colors: BackupColors, windowColor: Color,
    showHidden: Boolean, toast: (String) -> Unit, start: String?, extracted: Map<String, String>,
) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val scope = rememberCoroutineScope()
    var current by remember { mutableIntStateOf(backup.folders.indexOf(start).coerceAtLeast(0)) }
    var listOpen by remember { mutableStateOf(false) }
    var places by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var preset by remember { mutableStateOf<RestorePreset?>(null) }
    var viewing by remember { mutableStateOf<Int?>(null) }
    var selecting by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<Int>() }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(listOpen) { progress.animateTo(if (listOpen) 1f else 0f, tween(220)) }

    val folder = backup.folders.getOrNull(current).orEmpty()
    val items = remember(current) { backup.items.filter { it.folder == folder } }
    val thumbs = remember {
        object : LruCache<Int, Bitmap>(48 * 1024 * 1024) {
            override fun sizeOf(key: Int, value: Bitmap) = value.byteCount
        }
    }
    val gate = remember { Semaphore(3) }
    val inset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    BackHandler(enabled = selecting) { selecting = false; selected.clear() }
    BackHandler(enabled = listOpen || places) { listOpen = false; places = false }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        fun style(bold: Boolean) = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
        fun widthOf(value: String, bold: Boolean): Dp = with(density) { measurer.measure(value, style(bold), softWrap = false, maxLines = 1).size.width.toDp() }
        val several = backup.folders.size > 1
        // the chevron ends where the longest name ends, held between half and 60% of the screen
        var longest = 0.dp
        backup.folders.forEachIndexed { index, name -> val w = widthOf(name, index == current); if (w > longest) longest = w }
        val mark = (56.dp + longest + 23.dp).coerceIn(screenWidth * .5f, screenWidth * .6f)
        val titleTop = inset + 8.dp

        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(inset + 64.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(4), modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                    Box(Modifier.aspectRatio(1f).background(windowColor).combinedClickable(
                        onLongClick = {
                            listOpen = false; places = false; selecting = true
                            if (item.id !in selected) selected.add(item.id)
                        },
                    ) {
                        if (selecting) {
                            if (item.id in selected) selected.remove(item.id) else selected.add(item.id)
                        } else viewing = index
                    }) {
                        Thumbnail(backup, item, thumbs, gate, Modifier.fillMaxSize())
                        if (item.isVideo) Icon(Icons.Outlined.PlayArrow, "Video", tint = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(4.dp).size(22.dp))
                        if (selecting) Box(
                            Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp).clip(RoundedCornerShape(50))
                                .background(if (item.id in selected) colors.accent else Color(0x66000000)),
                            contentAlignment = Alignment.Center,
                        ) { if (item.id in selected) Icon(Icons.Outlined.Check, "Selected", tint = Color.White, modifier = Modifier.size(14.dp)) }
                    }
                }
            }
        }

        // header
        IconButton(
            onClick = { if (selecting) { selecting = false; selected.clear() } else activity.finish() },
            modifier = Modifier.padding(start = 8.dp, top = titleTop),
        ) { Icon(if (selecting) Icons.Outlined.Close else BackChevron, "Back", tint = colors.text) }
        val titleWidth = if (several && !selecting) mark - 78.dp else screenWidth - 168.dp
        Box(
            Modifier.padding(start = 56.dp, top = titleTop).height(48.dp).width(titleWidth)
                .clickable(enabled = several && !selecting) { places = false; listOpen = true },
            contentAlignment = Alignment.CenterStart,
        ) {
            val hidden = listOpen || progress.value > 0f
            Text(
                if (selecting) "${selected.size} selected" else folder, style = style(true), color = colors.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.graphicsLayer { alpha = if (hidden) 0f else 1f },
            )
        }
        if (selecting) IconButton(
            onClick = {
                listOpen = false
                places = false
                if (!selecting) selecting = true else {
                    val all = selected.size == items.size
                    selected.clear()
                    if (!all) selected.addAll(items.map { it.id })
                }
            },
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 56.dp, top = titleTop),
        ) { Icon(Icons.Outlined.CheckCircle, "Select All", tint = colors.text) }
        IconButton(onClick = { listOpen = false; places = true }, modifier = Modifier.align(Alignment.TopEnd).padding(end = 8.dp, top = titleTop)) {
            Icon(Icons.Outlined.Check, "Add to Library", tint = colors.text)
        }

        if (listOpen || places) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { listOpen = false; places = false } })

        // the album list; its top row is the title's own row
        if (several && !selecting && (listOpen || progress.value > 0f)) {
            val left = 46.dp
            val windowWidth = mark - left
            val wide = with(density) { (windowWidth - 20.dp).roundToPx() }
            val narrow = with(density) { (windowWidth - 32.dp).roundToPx() }
            fun rowHeight(index: Int, width: Int): Dp = with(density) {
                val size = measurer.measure(
                    backup.folders[index], style(index == current), overflow = TextOverflow.Ellipsis, maxLines = 2,
                    constraints = Constraints(maxWidth = width.coerceAtLeast(1)),
                ).size.height.toDp() + 20.dp
                if (size > 48.dp) size else 48.dp
            }
            val heights = MutableList(backup.folders.size) { rowHeight(it, wide) }
            val room = screenHeight * .4f - titleTop
            fun offsetOf(index: Int): Dp = heights.take(index).fold(0.dp) { sum, h -> sum + h }
            fun total(): Dp = offsetOf(heights.size)
            fun viewport(): Dp = if (total() < room) total() else room
            // as high as it can go without blank space under the last name
            fun scrolled(): Dp = minOf(offsetOf(current), total() - viewport())
            val top = heights.indices.firstOrNull { offsetOf(it) + heights[it] > scrolled() + 24.dp } ?: 0
            heights[top] = rowHeight(top, narrow)
            val start = scrolled()
            val travel = offsetOf(current) - start
            val scroll = rememberScrollState(with(density) { start.roundToPx() })
            val p = progress.value
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier.padding(start = left, top = titleTop).width(windowWidth).height(viewport())
                    .shadow((8f * p).dp, shape).clip(shape).background(windowColor.copy(alpha = p)).verticalScroll(scroll),
            ) {
                backup.folders.forEachIndexed { index, name ->
                    val mine = index == current
                    Box(
                        Modifier.fillMaxWidth().height(heights[index])
                            .graphicsLayer {
                                if (mine) translationY = (scroll.value - with(density) { start.toPx() } - with(density) { travel.toPx() }) * (1f - p) else alpha = p
                            }
                            .clickable {
                                if (!mine) {
                                    val onPhone = extracted[name]
                                    if (onPhone != null) {
                                        context.startActivity(albumIntent(context, onPhone, fresh = false).putExtra(EXTRA_BACKUP_PATH, file.absolutePath))
                                        activity.finish()
                                    } else current = index
                                    scope.launch { progress.snapTo(0f) }
                                }
                                listOpen = false
                            }
                            .padding(start = 10.dp, end = if (index == top) 22.dp else 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) { Text(name, style = style(mine), color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
        }

        // stays put whether the list is open or closed
        if (several && !selecting) {
            val p = progress.value
            Canvas(
                Modifier.padding(start = mark - 22.dp, top = titleTop + 13.dp).size(22.dp).clip(RoundedCornerShape(50))
                    .background(windowColor.copy(alpha = p)).clickable { places = false; listOpen = !listOpen },
            ) {
                val k = size.width / 24f
                val ends = (9f + 6f * p) * k
                val middle = (15f - 6f * p) * k
                val path = Path().apply { moveTo(6f * k, ends); lineTo(12f * k, middle); lineTo(18f * k, ends) }
                drawPath(path, colors.text, style = Stroke(2f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }

        AnimatedVisibility(
            visible = places, enter = fadeIn(tween(220)), exit = fadeOut(tween(220)),
            modifier = Modifier.align(Alignment.TopEnd).padding(top = titleTop + 52.dp, end = 8.dp),
        ) {
            val here = "/Pictures/$folder"
            val first = widthOf(here, false)
            val second = widthOf("Custom Location", false)
            val width = ((if (first > second) first else second) + 22.dp).coerceIn(screenWidth * .5f, screenWidth * .6f)
            Column(Modifier.width(width).shadow(8.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(windowColor)) {
                listOf(here to true, "Custom Location" to false).forEach { (label, pictures) ->
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                            places = false
                            if (pictures) {
                                val parent = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                                parent.mkdirs()
                                preset = RestorePreset(file, password, parent)
                            } else picking = true
                        }.padding(horizontal = 10.dp, vertical = 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) { Text(label, style = style(false), color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }

    val shown = viewing
    if (shown != null) StreamViewer(backup, items, shown, thumbs, gate) { viewing = null }

    SlideUp(visible = picking) {
        FolderPicker(
            "Extract", "EXTRACT HERE", backup.items.size, colors,
            onBack = { picking = false }, onClose = { picking = false },
            onConfirm = { parent -> picking = false; preset = RestorePreset(file, password, parent) },
            showHidden = showHidden,
        )
    }
    RestoreFlow(preset != null, colors, toast, onClose = { preset = null }, showHidden = showHidden, preset = preset) { result ->
        preset = null
        scope.launch {
            val app = context.applicationContext
            val dir = withContext(Dispatchers.IO) { BackupLink.find(app, file)?.albumDir }
            BackupAuto.schedule(app)
            BackupAuto.nudge(app)
            toast("Added ${result.count} to the library")
            context.startActivity(albumIntent(context, dir, fresh = true))
            activity.finish()
        }
    }
}

private fun upright(bitmap: Bitmap, bytes: ByteArray): Bitmap {
    val degrees = runCatching { ExifInterface(ByteArrayInputStream(bytes)).rotationDegrees }.getOrDefault(0)
    if (degrees == 0) return bitmap
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
}

/** Small picture made in memory; nothing is cached on disk. */
private fun makeThumbnail(backup: StreamBackup, item: StreamItem): Bitmap? = runCatching {
    if (item.isVideo) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(backup.source(item))
            retriever.frameAtTime?.let { frame ->
                val scale = minOf(1f, 384f / minOf(frame.width, frame.height))
                Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1), true)
            }
        } finally {
            retriever.release()
        }
    } else {
        val bytes = backup.bytes(item)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 256) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.let { upright(it, bytes) }
    }
}.getOrNull()

@Composable
private fun Thumbnail(backup: StreamBackup, item: StreamItem, cache: LruCache<Int, Bitmap>, gate: Semaphore, modifier: Modifier, scale: ContentScale = ContentScale.Crop) {
    val bitmap by produceState<Bitmap?>(cache.get(item.id), item.id) {
        if (value == null) value = gate.withPermit { withContext(Dispatchers.IO) { makeThumbnail(backup, item) } }?.also { cache.put(item.id, it) }
    }
    bitmap?.let { Image(it.asImageBitmap(), null, contentScale = scale, modifier = modifier) }
}

/** Look only: view, zoom, play and copy text. */
@Composable
private fun StreamViewer(backup: StreamBackup, items: List<StreamItem>, start: Int, thumbs: LruCache<Int, Bitmap>, gate: Semaphore, onClose: () -> Unit) {
    val pager = rememberPagerState(initialPage = start) { items.size }
    var bars by remember { mutableStateOf(true) }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { items[it].id }) { page ->
            val item = items[page]
            val active = page == pager.currentPage
            if (item.isVideo) VideoPage(backup, item, active, thumbs, gate)
            else PhotoPage(backup, item, active, bars) { bars = !bars }
        }
        if (bars) Row(Modifier.fillMaxWidth().background(Color(0x99000000)).statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(BackChevron, "Back", tint = Color.White) }
            Text("${pager.currentPage + 1} of ${items.size}", color = Color.White, fontSize = 18.sp)
        }
    }
}

@Composable
private fun PhotoPage(backup: StreamBackup, item: StreamItem, active: Boolean, bars: Boolean, onTap: () -> Unit) {
    val context = LocalContext.current
    val loader = remember {
        ImageLoader.Builder(context).components {
            if (Build.VERSION.SDK_INT >= 28) add(coil.decode.ImageDecoderDecoder.Factory()) else add(coil.decode.GifDecoder.Factory())
        }.build()
    }
    val bytes by produceState<ByteArray?>(null, item.id) {
        value = withContext(Dispatchers.IO) { runCatching { backup.bytes(item) }.getOrNull() }
    }
    val page by produceState<OcrPage?>(null, bytes, active) {
        val data = bytes
        value = if (data == null || !active || item.isAnimated) null else {
            delay(250)
            withContext(Dispatchers.IO) { runCatching { OcrStore.read(data) }.getOrNull()?.takeIf { it.glyphs.isNotEmpty() } }
        }
    }
    val selection = remember(active) { TextSelection() }
    var zoom by remember(active) { mutableFloatStateOf(1f) }
    var pan by remember(active) { mutableStateOf(Offset.Zero) }
    BackHandler(enabled = active && selection.on) { selection.on = false; selection.clear() }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .pointerInput(selection) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val two = event.changes.count { it.pressed } > 1
                            if (two || (zoom > 1f && !selection.dragging)) {
                                zoom = (zoom * event.calculateZoom()).coerceIn(1f, 6f)
                                val move = event.calculatePan()
                                val maxX = size.width * (zoom - 1f) / 2f
                                val maxY = size.height * (zoom - 1f) / 2f
                                pan = Offset((pan.x + move.x).coerceIn(-maxX, maxX), (pan.y + move.y).coerceIn(-maxY, maxY))
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(selection) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = { if (zoom > 1f) { zoom = 1f; pan = Offset.Zero } else zoom = 2.5f },
                    )
                },
        ) {
            val data = bytes
            if (data != null) AsyncImage(
                model = remember(data) { ByteBuffer.wrap(data) }, imageLoader = loader, contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y },
            )
            val found = page
            if (found != null && selection.on) TextOverlay(
                found, selection, scale = { zoom },
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y },
            )
        }
        val found = page
        if (found != null && bars) {
            Box(
                Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp).size(40.dp).clip(RoundedCornerShape(50))
                    .background(if (selection.on) Color(0xCC5B9DFF) else Color(0x80333333))
                    .clickable { selection.on = !selection.on; selection.clear() },
                contentAlignment = Alignment.Center,
            ) { Icon(TextScanIcon, "Select Text", tint = Color.White, modifier = Modifier.size(22.dp)) }
        }
        if (found != null && selection.on) Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp).height(40.dp).clip(RoundedCornerShape(50)).background(Color(0xE6333333)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Select All", color = Color.White, fontSize = 15.sp, modifier = Modifier.clickable { selection.selectAll(found) }.padding(horizontal = 18.dp, vertical = 10.dp))
            val canCopy = !selection.isEmpty
            Text("Copy", color = if (canCopy) Color.White else Color(0xFF7A7A7A), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(enabled = canCopy) {
                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Text from Image", selection.copied(found)))
                Toast.makeText(context, "Text copied", Toast.LENGTH_SHORT).show()
            }.padding(horizontal = 18.dp, vertical = 10.dp))
        }
    }
}

@Composable
private fun VideoPage(backup: StreamBackup, item: StreamItem, active: Boolean, thumbs: LruCache<Int, Bitmap>, gate: Semaphore) {
    var started by remember(active) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (active && started) StreamPlayer(backup, item)
        else {
            Thumbnail(backup, item, thumbs, gate, Modifier.fillMaxSize(), ContentScale.Fit)
            Box(
                Modifier.size(68.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).clickable { started = true },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(42.dp)) }
        }
    }
}

@Composable
private fun StreamPlayer(backup: StreamBackup, item: StreamItem) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val player = remember { MediaPlayer() }
    var ready by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableFloatStateOf(1f) }
    var ratio by remember { mutableFloatStateOf(16f / 9f) }
    fun toggle() {
        if (!ready) return
        if (playing) player.pause() else player.start()
        playing = !playing
    }
    DisposableEffect(Unit) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && ready && playing) {
                player.pause()
                playing = false
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose {
            activity.lifecycle.removeObserver(observer)
            ready = false
            player.release()
        }
    }
    LaunchedEffect(ready) {
        while (ready) {
            runCatching { position = player.currentPosition.toFloat() }
            delay(200)
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.aspectRatio(ratio),
            factory = { viewContext ->
                TextureView(viewContext).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                            runCatching {
                                player.setSurface(Surface(texture))
                                if (ready) return
                                player.setDataSource(backup.source(item))
                                player.setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) ratio = w.toFloat() / h }
                                player.setOnPreparedListener {
                                    duration = it.duration.coerceAtLeast(1).toFloat()
                                    ready = true
                                    playing = true
                                    it.start()
                                }
                                player.setOnCompletionListener { playing = false }
                                player.setOnErrorListener { _, _, _ ->
                                    Toast.makeText(viewContext, "This video can't be played", Toast.LENGTH_SHORT).show()
                                    true
                                }
                                player.prepareAsync()
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {}
                        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture) = true
                        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {}
                    }
                }
            },
        )
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { toggle() }) { Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White) }
            Slider(
                value = position.coerceIn(0f, duration), valueRange = 0f..duration,
                onValueChange = { position = it; if (ready) player.seekTo(it.toInt()) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
