@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.mygallery.offline

import android.Manifest
import android.app.WallpaperManager
import android.content.Intent
import android.database.ContentObserver
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.tween
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.mygallery.offline.data.AlbumInfo
import com.mygallery.offline.data.GalleryAlbumIds
import com.mygallery.offline.data.GalleryAlbumSortIds
import com.mygallery.offline.data.GalleryPreferencesRepository
import com.mygallery.offline.data.GalleryPrefs
import com.mygallery.offline.data.GalleryRepository
import com.mygallery.offline.data.GalleryTheme
import com.mygallery.offline.data.PhotoItem
import com.mygallery.offline.data.BinPurgeWorker
import com.mygallery.offline.ui.BrandSplash
import com.mygallery.offline.ui.DeleteAnimationHost
import com.mygallery.offline.ui.GalleryAnimation
import com.mygallery.offline.ui.GalleryAnimationKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val DarkBg = Color(0xFF000000)
private val DarkSurface = Color(0xFF141414)
private val DarkText = Color(0xFFEEEEEE)
private val DarkMuted = Color(0xFF8A8A8A)
private val DarkBlue = Color(0xFF4A86E8)
private val DarkLine = Color(0xFF222222)
private val LightBg = Color(0xFFFFFFFF)
private val LightSurface = Color(0xFFF0F2F5)
private val LightText = Color(0xFF111111)
private val LightMuted = Color(0xFF6B7280)
private val LightBlue = Color(0xFF2F6FDC)
private val LightLine = Color(0xFFE3E5E8)
private val Danger = Color(0xFFFF6B60)

private enum class Page { PHOTOS, ALBUMS, ALBUM, OTHER_ALBUMS, SETTINGS, BIN, MOVE_COPY }
private data class PhotoGroup(val title: String, val photos: List<PhotoItem>)
private data class AlbumEntry(val id: String, val name: String, val path: String, val photos: List<PhotoItem>, val other: Boolean = false, val mosaicAlbums: List<AlbumEntry> = emptyList(), val mosaicAlbumCount: Int = 0)

@androidx.compose.runtime.Stable
private class SnapshotSelectionSet<E> : AbstractMutableSet<E>() {
    private val values = mutableStateMapOf<E, Boolean>()
    override val size: Int get() = values.size
    override fun contains(element: E): Boolean = values.containsKey(element)
    override fun add(element: E): Boolean = values.put(element, true) == null
    override fun remove(element: E): Boolean = values.remove(element) != null
    override fun clear() = values.clear()
    override fun iterator(): MutableIterator<E> = values.keys.iterator()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent { GalleryApp() }
    }
}

@Composable
private fun GalleryApp() {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val repository = remember { GalleryRepository(context) }
    val prefRepository = remember { GalleryPreferencesRepository(context) }
    val prefs by prefRepository.preferences.collectAsState(initial = GalleryPrefs())
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    var splash by remember { mutableStateOf(true) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var photos by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var binPhotos by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var skipped by remember { mutableStateOf<List<com.mygallery.offline.data.SkippedFolder>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var storageError by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableStateOf(Page.PHOTOS) }
    val rootPagerState = rememberPagerState(initialPage = if (page == Page.ALBUMS) 1 else 0, pageCount = { 2 })
    val photoScroll = remember { mutableFloatStateOf(0f) }
    val albumScroll = remember { mutableFloatStateOf(0f) }
    val photoGridState = rememberLazyGridState()
    val albumListState = rememberLazyListState()
    val syncDensity = LocalDensity.current
    var albumPath by remember { mutableStateOf("") }
    var albumTitle by remember { mutableStateOf("") }
    var albumParentOther by remember { mutableStateOf(false) }
    var binOrigin by remember { mutableStateOf(Page.ALBUMS) }
    val selectedPhotos = remember { SnapshotSelectionSet<String>() }
    val selectedAlbums = remember { SnapshotSelectionSet<String>() }
    val measuredTileBounds = remember { mutableMapOf<String, Rect>() }
    var viewerPhotoBounds by remember { mutableStateOf<Rect?>(null) }
    var deleteTargetBounds by remember { mutableStateOf<Rect?>(null) }
    var restoreTargetBounds by remember { mutableStateOf<Rect?>(null) }
    var hiddenPhotoIds by remember { mutableStateOf(emptySet<String>()) }
    var animationJobs by remember { mutableStateOf(emptyList<GalleryAnimation>()) }
    val targetPulse = remember { com.mygallery.offline.ui.TargetPulse() }
    var animationFirstFrame by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    var viewerItems by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var viewerIndex by remember { mutableIntStateOf(0) }
    var viewerInfo by remember { mutableStateOf(false) }
    var viewerZoom by remember { mutableFloatStateOf(1f) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var textInput by remember { mutableStateOf("") }
    var pendingDestination by remember { mutableStateOf<AlbumEntry?>(null) }
    var moveSources by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var moveReturnPage by remember { mutableStateOf(Page.PHOTOS) }
    var moveFromViewer by remember { mutableStateOf(false) }
    var sortChoice by remember { mutableStateOf(GalleryAlbumSortIds.MANUAL) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    val selectionMode = selectedPhotos.isNotEmpty() || selectedAlbums.isNotEmpty()

    val readPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    fun launchAllFilesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
            runCatching { context.startActivity(intent) }.onFailure { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        } else {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        }
    }
    var permissionRefresh by remember { mutableIntStateOf(0) }
    val readLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionRefresh++
        refreshTick++
        if (repository.storageAccess() != com.mygallery.offline.data.StorageAccess.ALL_FILES) launchAllFilesSettings()
    }
    fun startAccessFlow() {
        if (context.checkSelfPermission(readPermission) != android.content.pm.PackageManager.PERMISSION_GRANTED) readLauncher.launch(readPermission)
        else if (repository.storageAccess() != com.mygallery.offline.data.StorageAccess.ALL_FILES) launchAllFilesSettings()
    }
    var askedForAccess by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(splash) {
        if (!splash && !askedForAccess) {
            askedForAccess = true
            startAccessFlow()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
                permissionRefresh++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(page) {
        val target = when (page) { Page.PHOTOS -> 0; Page.ALBUMS -> 1; else -> null }
        if (target != null && rootPagerState.currentPage != target) rootPagerState.animateScrollToPage(target)
    }
    LaunchedEffect(rootPagerState) {
        androidx.compose.runtime.snapshotFlow { rootPagerState.currentPage }.collect { current ->
            if (page == Page.PHOTOS || page == Page.ALBUMS) page = if (current == 0) Page.PHOTOS else Page.ALBUMS
        }
    }

    LaunchedEffect(rootPagerState) {
        androidx.compose.runtime.snapshotFlow { rootPagerState.isScrollInProgress }.collect { moving ->
            if (!moving) return@collect
            val fromPhotos = rootPagerState.settledPage == 0
            val c = (if (fromPhotos) photoScroll.floatValue else albumScroll.floatValue).coerceIn(0f, 1f)
            val dv = (if (fromPhotos) albumScroll.floatValue else photoScroll.floatValue).coerceIn(0f, 1f)
            if (kotlin.math.abs(c - dv) < .02f || (c >= 1f && dv >= 1f)) return@collect
            val targetPx = c * with(syncDensity) { 96.dp.toPx() }
            if (fromPhotos) {
                kotlinx.coroutines.withTimeoutOrNull(400) { androidx.compose.runtime.snapshotFlow { albumListState.layoutInfo.totalItemsCount }.first { it > 0 } }
                albumListState.scrollToItem(0, 0)
                if (targetPx > 0f) albumListState.scrollBy(targetPx)
                albumScroll.floatValue = c
            } else {
                kotlinx.coroutines.withTimeoutOrNull(400) { androidx.compose.runtime.snapshotFlow { photoGridState.layoutInfo.totalItemsCount }.first { it > 0 } }
                photoGridState.scrollToItem(0, 0)
                if (targetPx > 0f) photoGridState.scrollBy(targetPx)
                photoScroll.floatValue = c
            }
        }
    }

    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { refreshTick++ }
        }
        context.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    LaunchedEffect(Unit) {
        delay(900)
        splash = false
        BinPurgeWorker.schedule(context)
    }
    LaunchedEffect(resumeTick, refreshTick, permissionRefresh) {
        if (repository.storageAccess() != com.mygallery.offline.data.StorageAccess.NONE) {
            loading = true
            storageError = null
            try {
                val newPhotos = repository.scanPhotos()
                val newBin = repository.scanBin()
                val newSkipped = repository.scanSkippedFolders()
                if (newPhotos != photos) photos = newPhotos
                if (newBin != binPhotos) binPhotos = newBin
                if (newSkipped != skipped) skipped = newSkipped
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SecurityException) {
                photos = emptyList()
                binPhotos = emptyList()
                skipped = emptyList()
                permissionRefresh++
            } catch (_: Exception) {
                storageError = "Couldn’t load photos. Try again."
            } finally {
                loading = false
            }
        }
    }

    val dark = when (prefs.theme) {
        GalleryTheme.DARK -> true
        GalleryTheme.LIGHT -> false
        GalleryTheme.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    val bg = if (dark) DarkBg else LightBg
    val surfaceColor = if (dark) DarkSurface else LightSurface
    val textColor = if (dark) DarkText else LightText
    val muted = if (dark) DarkMuted else LightMuted
    val accent = if (dark) DarkBlue else LightBlue
    SideEffect {
        activity?.window?.let { window ->
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = !dark && viewerItems.isEmpty()
            WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightNavigationBars = !dark && viewerItems.isEmpty()
        }
    }
    val line = if (dark) DarkLine else LightLine
    val scheme = if (dark) darkColorScheme(
        primary = accent, onPrimary = Color.Black, background = bg, onBackground = textColor,
        surface = surfaceColor, onSurface = textColor, surfaceVariant = surfaceColor,
        onSurfaceVariant = muted, error = Danger,
    ) else lightColorScheme(
        primary = accent, onPrimary = Color.White, background = bg, onBackground = textColor,
        surface = surfaceColor, onSurface = textColor, surfaceVariant = surfaceColor,
        onSurfaceVariant = muted, error = Color(0xFFD93025),
    )

    var albumEntries by remember { mutableStateOf(emptyList<AlbumEntry>()) }
    LaunchedEffect(photos, prefs.manuallyAddedOtherAlbumNames) {
        albumEntries = withContext(Dispatchers.Default) {
            photos.groupBy { it.albumPath }.map { (path, list) ->
            val sorted = list.sortedByDescending { it.dateTakenMillis }
            val name = File(path).name.ifBlank { "Photos" }
            val realOther = !path.contains("/DCIM/") && !path.contains("/Pictures/")
            val manualOther = prefs.manuallyAddedOtherAlbumNames.any { it.equals(path, true) || it.equals(name, true) }
            val isCamera = path.endsWith("/DCIM/Camera", true) || name.equals("Camera", true)
            val id = if (isCamera) GalleryAlbumIds.CAMERA else path
            AlbumEntry(id, name, path, sorted, realOther || manualOther)
            }.sortedBy { it.name.lowercase(Locale.ROOT) }
        }
    }
    val selectedAlbumEntries = albumEntries.filter { it.path in selectedAlbums }
    val albumByPath = remember(albumEntries) { albumEntries.associateBy { it.path } }
    val photosByAlbum = remember(albumEntries) { albumEntries.associate { it.path to it.photos } }
    var allPhotosSorted by remember { mutableStateOf(emptyList<PhotoItem>()) }
    LaunchedEffect(photos) {
        allPhotosSorted = withContext(Dispatchers.Default) { photos.sortedByDescending { it.dateTakenMillis } }
    }
    var visiblePhotoList by remember { mutableStateOf(emptyList<PhotoItem>()) }
    LaunchedEffect(photos, albumByPath, prefs.albumShowInPhotos) {
        visiblePhotoList = withContext(Dispatchers.Default) {
            photos.filter { photo -> albumByPath[photo.albumPath]?.let { prefs.isAlbumShownInPhotos(it.id) } == true }
                .sortedByDescending { it.dateTakenMillis }
        }
    }
    val activePhotos = remember(page, albumPath, photosByAlbum, allPhotosSorted, binPhotos) {
        when (page) {
            Page.BIN -> binPhotos
            Page.ALBUM -> if (albumPath == "__ALL__") allPhotosSorted else photosByAlbum[albumPath].orEmpty()
            else -> photosByAlbum[albumPath].orEmpty()
        }
    }
    val photosForPage = when (page) {
        Page.PHOTOS -> visiblePhotoList
        Page.BIN -> binPhotos
        Page.ALBUM -> activePhotos
        else -> emptyList()
    }

    fun showToast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
    suspend fun animatePhotoOperation(items: List<PhotoItem>, kind: GalleryAnimationKind, fromViewer: Boolean = false) {
        val targetRect = if (kind == GalleryAnimationKind.RESTORE) restoreTargetBounds else deleteTargetBounds
        if (targetRect == null) {
            android.util.Log.w("GalleryAnimation", "No target bounds for $kind; continuing without animation")
            return
        }
        val jobs = buildList {
            items.take(8).forEachIndexed { index, item ->
                val start = if (fromViewer) viewerPhotoBounds else measuredTileBounds[item.id]
                android.util.Log.d("GalleryAnimation", "prepare kind=$kind photo=${item.id} start=$start target=$targetRect")
                if (start != null) {
                    val bitmap = withContext(Dispatchers.IO) {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(item.path, bounds)
                        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else {
                            var sample = 1
                            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 384) sample *= 2
                            BitmapFactory.decodeFile(item.path, BitmapFactory.Options().apply { inSampleSize = sample })
                        }
                    }
                    android.util.Log.d("GalleryAnimation", "bitmap photo=${item.id} result=${bitmap?.width}x${bitmap?.height}")
                    if (bitmap != null) add(
                        GalleryAnimation(
                            id = "${item.id}:${System.nanoTime()}", photoId = item.id, bitmap = bitmap, start = start,
                            target = targetRect.center, kind = kind, staggerMs = index * 90,
                            durationMs = if (kind == GalleryAnimationKind.RESTORE) 950 else if (fromViewer) 1000 else 900,
                            completion = CompletableDeferred(),
                        ),
                    )
                }
            }
        }
        if (jobs.isEmpty()) {
            android.util.Log.w("GalleryAnimation", "No drawable jobs for $kind; continuing without animation")
            return
        }
        val firstFrame = CompletableDeferred<Unit>()
        animationJobs = jobs
        animationFirstFrame = firstFrame
        var completed = false
        try {
            firstFrame.await()
            hiddenPhotoIds = jobs.map { it.photoId }.toSet()
            jobs.map { it.completion }.awaitAll()
            completed = true
        } finally {
            if (!completed) hiddenPhotoIds = hiddenPhotoIds - jobs.map { it.photoId }.toSet()
            animationJobs = emptyList()
            animationFirstFrame = null
            // Bitmaps are left to the GC: recycling while a draw pass is queued would crash.
        }
    }
    fun clearSelection() { selectedPhotos.clear(); selectedAlbums.clear() }
    fun doRefresh() { refreshTick++ }
    fun commitPhotoMutation(items: List<PhotoItem>, fromBin: Boolean) {
        val ids = items.map { it.id }.toSet()
        if (fromBin) binPhotos = binPhotos.filterNot { it.id in ids } else photos = photos.filterNot { it.id in ids }
        hiddenPhotoIds = hiddenPhotoIds - ids
        doRefresh()
    }

    BackHandler(enabled = dialog != null || sheet != null || viewerInfo || viewerItems.isNotEmpty() || selectionMode || page !in setOf(Page.PHOTOS, Page.ALBUMS)) {
        when {
            dialog != null -> dialog = null
            sheet != null -> sheet = null
            viewerInfo -> viewerInfo = false
            page == Page.MOVE_COPY -> { page = moveReturnPage; if (moveFromViewer) clearSelection() }
            viewerItems.isNotEmpty() -> { viewerItems = emptyList(); viewerInfo = false; viewerZoom = 1f }
            selectionMode -> clearSelection()
            page == Page.BIN -> { page = binOrigin; clearSelection() }
            page == Page.ALBUM && albumParentOther -> { page = Page.OTHER_ALBUMS; albumParentOther = false }
            page == Page.ALBUM -> { page = Page.ALBUMS; albumPath = ""; albumTitle = "" }
            page == Page.OTHER_ALBUMS -> page = Page.ALBUMS
            else -> page = Page.PHOTOS
        }
    }

    MaterialTheme(colorScheme = scheme) {
        Box(Modifier.fillMaxSize()) {
        Surface(Modifier.fillMaxSize(), color = bg) {
            when {
                splash -> BrandSplash()
                repository.storageAccess() == com.mygallery.offline.data.StorageAccess.NONE -> AccessGate(
                    onAllFiles = ::startAccessFlow,
                    onLimited = { readLauncher.launch(readPermission) },
                )
                page == Page.MOVE_COPY -> MoveCopyScreen(
                    entries = albumEntries,
                    textColor = textColor, muted = muted, accent = accent, surface = surfaceColor,
                    onBack = { page = moveReturnPage; if (moveFromViewer) clearSelection() },
                    onPick = { entry -> pendingDestination = entry; dialog = "move_method" },
                    onCreateAlbum = { textInput = ""; dialog = "new_album" },
                )
                viewerItems.isNotEmpty() -> ViewerScreen(
                    photos = viewerItems, index = viewerIndex.coerceIn(0, viewerItems.lastIndex),
                    showInfo = viewerInfo, zoom = viewerZoom,
                    hidden = viewerItems.getOrNull(viewerIndex)?.id in hiddenPhotoIds,
                    onBack = { viewerItems = emptyList(); viewerInfo = false; viewerZoom = 1f },
                    onIndex = { viewerIndex = it; viewerZoom = 1f; viewerInfo = false },
                    onZoom = { viewerZoom = it }, onInfo = { viewerInfo = !viewerInfo },
                    onDelete = {
                        val item = viewerItems.getOrNull(viewerIndex)
                        if (item != null) scope.launch {
                            try {
                                animatePhotoOperation(listOf(item), if (item.isTrashed) GalleryAnimationKind.DELETE_FOREVER else GalleryAnimationKind.DELETE, fromViewer = true)
                                if (item.isTrashed) repository.deleteForever(listOf(item.id)) else repository.trashPhotos(listOf(item))
                                val updated = viewerItems.filterNot { it.id == item.id }
                                commitPhotoMutation(listOf(item), fromBin = item.isTrashed)
                                if (updated.isEmpty()) { viewerItems = emptyList(); viewerInfo = false }
                                else { viewerItems = updated; viewerIndex = viewerIndex.coerceAtMost(updated.lastIndex); viewerInfo = false; viewerZoom = 1f }
                                showToast(if (item.isTrashed) "Deleted forever" else "Moved to Bin")
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) { hiddenPhotoIds = hiddenPhotoIds - item.id; showToast("Could not delete photo") }
                        }
                    },
                    onPhotoBounds = { viewerPhotoBounds = it },
                    onDeleteTargetBounds = { deleteTargetBounds = it },
                    onRestoreTargetBounds = { restoreTargetBounds = it }, pulse = targetPulse,
                    onRestore = {
                        val item = viewerItems.getOrNull(viewerIndex)
                        if (item != null) scope.launch {
                            try {
                                animatePhotoOperation(listOf(item), GalleryAnimationKind.RESTORE, fromViewer = true)
                                repository.restorePhotos(listOf(item.id))
                                val updated = viewerItems.filterNot { it.id == item.id }
                                commitPhotoMutation(listOf(item), fromBin = true)
                                if (updated.isEmpty()) { viewerItems = emptyList(); viewerInfo = false }
                                else { viewerItems = updated; viewerIndex = viewerIndex.coerceAtMost(updated.lastIndex); viewerInfo = false; viewerZoom = 1f }
                                showToast("Restored")
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) { hiddenPhotoIds = hiddenPhotoIds - item.id; showToast("Could not restore photo") }
                        }
                    },
                    onMore = { sheet = "viewer_more" }, onShare = { sharePhotos(context, listOfNotNull(viewerItems.getOrNull(viewerIndex))) },
                    onEdit = { editPhoto(context, viewerItems.getOrNull(viewerIndex)) },
                    bg = Color.Black,
                )
                else -> Box(Modifier.fillMaxSize().background(bg)) {
                    when (page) {
                        Page.PHOTOS, Page.ALBUMS -> HorizontalPager(
                            state = rootPagerState,
                            modifier = Modifier.fillMaxSize(),
                            beyondViewportPageCount = 1,
                            userScrollEnabled = !selectionMode,
                            key = { it },
                        ) { rootPageIndex ->
                            if (rootPageIndex == 0) PhotoGrid(
                                externalState = photoGridState,
                                photos = visiblePhotoList,
                                columns = prefs.columns,
                                selected = selectedPhotos,
                                hiddenIds = hiddenPhotoIds,
                                onTileBounds = { id, bounds -> if (bounds == null) measuredTileBounds.remove(id) else measuredTileBounds[id] = bounds },
                                selectionMode = selectedPhotos.isNotEmpty(),
                                topSpacer = if (selectionMode) statusInset + 64.dp else statusInset + 128.dp,
                                bottomSpace = if (selectionMode) 78.dp else 16.dp,
                                muted = muted, textColor = textColor, accent = accent, line = line,
                                onTap = { item ->
                                    if (selectedPhotos.isNotEmpty()) { if (!selectedPhotos.remove(item.id)) selectedPhotos.add(item.id) }
                                    else { viewerItems = visiblePhotoList; viewerIndex = visiblePhotoList.indexOfFirst { it.id == item.id }.coerceAtLeast(0); viewerInfo = false }
                                },
                                onLong = { item -> selectedPhotos.add(item.id); selectedAlbums.clear() },
                                onDate = { group ->
                                    val allSelected = group.isNotEmpty() && group.all { it.id in selectedPhotos }
                                    group.forEach { if (allSelected) selectedPhotos.remove(it.id) else selectedPhotos.add(it.id) }
                                },
                                onZoomColumns = { new -> scope.launch { prefRepository.setColumns(new) } },
                                onScroll = { photoScroll.floatValue = it },
                            ) else AlbumListScreen(
                                externalState = albumListState,
                                onReorder = { dock, more -> scope.launch { prefRepository.setDockOrder(dock); prefRepository.setManualMoreOrder(more) } },
                                onToast = { showToast(it) },
                                entries = albumEntries,
                                dockOrder = prefs.dockOrder,
                                manualOrder = prefs.manualMoreOrder,
                                sortId = prefs.albumSortId,
                                inOtherScreen = false,
                                selected = selectedAlbums,
                                selectedMode = selectedAlbums.isNotEmpty(),
                                topSpacer = if (selectionMode) statusInset + 64.dp else statusInset + 128.dp,
                                bg = bg, textColor = textColor, muted = muted, accent = accent, line = line,
                                binCount = binPhotos.size,
                                onOpen = { entry, fromOther ->
                                    if (selectedAlbums.isNotEmpty()) {
                                        if (entry.path.isNotEmpty()) { if (entry.path in selectedAlbums) selectedAlbums.remove(entry.path) else selectedAlbums.add(entry.path) }
                                    } else if (entry.id == GalleryAlbumIds.ALL_PHOTOS) {
                                        albumPath = "__ALL__"; albumTitle = "All Photos"; albumParentOther = false; page = Page.ALBUM
                                    } else {
                                        albumPath = entry.path; albumTitle = entry.name; albumParentOther = fromOther; page = Page.ALBUM
                                    }
                                },
                                onLong = { entry -> if (entry.id != GalleryAlbumIds.ALL_PHOTOS) { selectedAlbums.add(entry.path); selectedPhotos.clear() } },
                                onOpenOther = { page = Page.OTHER_ALBUMS },
                                onOpenBin = { binOrigin = Page.ALBUMS; page = Page.BIN },
                                onTapSort = { sheet = "sort" },
                                onScroll = { albumScroll.floatValue = it },
                            )
                        }
                        Page.ALBUM -> PhotoGrid(
                            photos = activePhotos, columns = prefs.columns, selected = selectedPhotos,
                            hiddenIds = hiddenPhotoIds,
                            onTileBounds = { id, bounds -> if (bounds == null) measuredTileBounds.remove(id) else measuredTileBounds[id] = bounds },
                            selectionMode = selectedPhotos.isNotEmpty(), topSpacer = statusInset + 64.dp,
                            bottomSpace = if (selectedPhotos.isNotEmpty()) 78.dp else 16.dp,
                            muted = muted, textColor = textColor, accent = accent, line = line,
                            onTap = { item ->
                                if (selectedPhotos.isNotEmpty()) { if (!selectedPhotos.remove(item.id)) selectedPhotos.add(item.id) }
                                else { viewerItems = activePhotos; viewerIndex = activePhotos.indexOfFirst { it.id == item.id }.coerceAtLeast(0); viewerInfo = false }
                            },
                            onLong = { item -> selectedPhotos.add(item.id); selectedAlbums.clear() },
                            onDate = { group -> val allSelected = group.isNotEmpty() && group.all { it.id in selectedPhotos }; group.forEach { if (allSelected) selectedPhotos.remove(it.id) else selectedPhotos.add(it.id) } },
                            onZoomColumns = { new -> scope.launch { prefRepository.setColumns(new) } }, onScroll = { photoScroll.floatValue = it },
                        )
                        Page.OTHER_ALBUMS -> AlbumListScreen(
                            entries = albumEntries, dockOrder = prefs.dockOrder, manualOrder = prefs.manualMoreOrder,
                            sortId = prefs.albumSortId, inOtherScreen = true, selected = selectedAlbums,
                            selectedMode = selectedAlbums.isNotEmpty(), topSpacer = statusInset + 64.dp,
                            bg = bg, textColor = textColor, muted = muted, accent = accent, line = line,
                            binCount = binPhotos.size,
                            onOpen = { entry, fromOther ->
                                if (selectedAlbums.isNotEmpty()) { if (entry.path in selectedAlbums) selectedAlbums.remove(entry.path) else selectedAlbums.add(entry.path) }
                                else { albumPath = entry.path; albumTitle = entry.name; albumParentOther = fromOther; page = Page.ALBUM }
                            },
                            onLong = { entry -> if (entry.path.isNotEmpty()) { selectedAlbums.add(entry.path); selectedPhotos.clear() } },
                            onOpenOther = {}, onOpenBin = { binOrigin = Page.OTHER_ALBUMS; page = Page.BIN },
                            onTapSort = { sheet = "sort" }, onScroll = { albumScroll.floatValue = it },
                        )
                        Page.SETTINGS -> SettingsScreen(
                            prefs = prefs, skipped = skipped, topInset = statusInset + 64.dp, muted = muted, textColor = textColor, accent = accent, line = line,
                            onTheme = { value -> scope.launch { prefRepository.setTheme(value) } },
                            onColumns = { value -> scope.launch { prefRepository.setColumns(value) } },
                            onBack = { page = Page.PHOTOS },
                            onSkipped = { sheet = "skipped" },
                        )
                        Page.BIN -> PhotoGrid(
                            photos = binPhotos, columns = prefs.columns, selected = selectedPhotos,
                            hiddenIds = hiddenPhotoIds,
                            onTileBounds = { id, bounds -> if (bounds == null) measuredTileBounds.remove(id) else measuredTileBounds[id] = bounds },
                            selectionMode = selectedPhotos.isNotEmpty(), topSpacer = statusInset + 64.dp,
                            bottomSpace = if (selectedPhotos.isNotEmpty()) 78.dp else 12.dp,
                            muted = muted, textColor = textColor, accent = accent, line = line,
                            onTap = { item ->
                                if (selectedPhotos.isNotEmpty()) { if (!selectedPhotos.remove(item.id)) selectedPhotos.add(item.id) }
                                else { viewerItems = binPhotos; viewerIndex = binPhotos.indexOfFirst { it.id == item.id }.coerceAtLeast(0) }
                            },
                            onLong = { item -> selectedPhotos.add(item.id) },
                            onDate = { group -> val allSelected = group.isNotEmpty() && group.all { it.id in selectedPhotos }; if (allSelected) selectedPhotos.clear() else group.forEach { selectedPhotos.add(it.id) } },
                            onZoomColumns = { new -> scope.launch { prefRepository.setColumns(new) } },
                            onScroll = {},
                        )
                        Page.MOVE_COPY -> Unit
                    }

                    if (page in setOf(Page.PHOTOS, Page.ALBUMS) && !selectionMode) RootHeader(
                        selectedTab = if (page == Page.ALBUMS) Page.ALBUMS else Page.PHOTOS,
                        pagerState = rootPagerState, photoScroll = photoScroll, albumScroll = albumScroll, statusInset = statusInset,
                        onPhotos = { if (page == Page.PHOTOS) scope.launch { photoGridState.animateScrollToItem(0) } else scope.launch { rootPagerState.animateScrollToPage(0, animationSpec = tween(220)) } },
                        onAlbums = { if (page == Page.ALBUMS) scope.launch { albumListState.animateScrollToItem(0) } else scope.launch { rootPagerState.animateScrollToPage(1, animationSpec = tween(220)) } },
                        onGrid = { if (page == Page.PHOTOS) scope.launch { prefRepository.cycleColumns() } else sheet = "sort" }, onSort = { sheet = "sort" }, onSettings = { page = Page.SETTINGS },
                        textColor = textColor, muted = muted, accent = accent, bg = bg,
                    )
                    if (selectionMode) SelectionTopBar(
                        count = if (selectedPhotos.isNotEmpty()) selectedPhotos.size else selectedAlbums.size,
                        allSelected = if (selectedPhotos.isNotEmpty()) photosForPage.isNotEmpty() && selectedPhotos.size >= photosForPage.size && photosForPage.all { it.id in selectedPhotos } else selectedAlbumEntries.isNotEmpty() && albumEntries.filter { it.id != GalleryAlbumIds.ALL_PHOTOS && (page != Page.OTHER_ALBUMS || it.other) }.all { it.path in selectedAlbums },
                        onClear = ::clearSelection, onToggleAll = {
                            if (selectedPhotos.isNotEmpty()) {
                                val all = photosForPage.map { it.id }.toSet()
                                if (selectedPhotos.containsAll(all)) selectedPhotos.clear() else { selectedPhotos.clear(); selectedPhotos.addAll(all) }
                            } else {
                                val all = albumEntries.filter { it.id != GalleryAlbumIds.ALL_PHOTOS && (page != Page.OTHER_ALBUMS || it.other) }.map { it.path }.toSet()
                                if (selectedAlbums.containsAll(all)) selectedAlbums.clear() else { selectedAlbums.clear(); selectedAlbums.addAll(all) }
                            }
                        }, bg = surfaceColor, textColor = textColor, accent = accent,
                    )
                    if (page in setOf(Page.ALBUM, Page.OTHER_ALBUMS, Page.SETTINGS, Page.BIN) && !selectionMode) SubPageHeader(
                        title = when (page) { Page.ALBUM -> albumTitle; Page.OTHER_ALBUMS -> "Other Albums"; Page.SETTINGS -> "Settings"; Page.BIN -> "Bin"; else -> "" },
                        showGrid = page == Page.ALBUM, showSettings = page != Page.BIN, textColor = textColor, onBack = {
                            when (page) {
                                Page.BIN -> page = binOrigin
                                Page.ALBUM -> if (albumParentOther) page = Page.OTHER_ALBUMS else page = Page.ALBUMS
                                Page.OTHER_ALBUMS -> page = Page.ALBUMS
                                else -> page = Page.PHOTOS
                            }
                        }, onGrid = { scope.launch { prefRepository.cycleColumns() } }, onSettings = { page = Page.SETTINGS },
                    )
                    if (selectionMode) SelectionActionBar(
                        isBin = page == Page.BIN,
                        isAlbumSelection = selectedAlbums.isNotEmpty(),
                        renameEnabled = selectedAlbums.size == 1,
                        textColor = textColor, line = line, pulse = targetPulse,
                        onTargetBounds = { action, bounds ->
                            when (action) {
                                "Delete" -> deleteTargetBounds = bounds
                                "Restore" -> restoreTargetBounds = bounds
                            }
                        },
                        onAction = { action ->
                            when (action) {
                                "Share" -> if (selectedAlbums.isNotEmpty()) sharePhotos(context, selectedAlbumEntries.flatMap { it.photos }) else sharePhotos(context, photosForPage.filter { it.id in selectedPhotos })
                                "Move/Copy" -> {
                                    moveSources = photosForPage.filter { it.id in selectedPhotos }
                                    moveReturnPage = page; moveFromViewer = false; page = Page.MOVE_COPY
                                }
                                "Create" -> sheet = "create"
                                "Delete" -> if (page == Page.BIN) scope.launch {
                                    val items = binPhotos.filter { it.id in selectedPhotos }
                                    try {
                                        animatePhotoOperation(items, GalleryAnimationKind.DELETE_FOREVER)
                                        repository.deleteForever(items.map { it.id })
                                        commitPhotoMutation(items, fromBin = true)
                                        clearSelection(); showToast("Deleted forever")
                                    } catch (cancelled: CancellationException) { throw cancelled }
                                    catch (failure: Exception) { hiddenPhotoIds = hiddenPhotoIds - items.map { it.id }.toSet(); showToast(failure.message ?: "Delete failed") }
                                } else if (selectedAlbums.isNotEmpty()) dialog = "delete_albums" else scope.launch {
                                    val items = photosForPage.filter { it.id in selectedPhotos }
                                    try {
                                        animatePhotoOperation(items, GalleryAnimationKind.DELETE)
                                        repository.trashPhotos(items)
                                        val count = items.size
                                        commitPhotoMutation(items, fromBin = false)
                                        clearSelection(); showToast("$count moved to Bin")
                                    } catch (cancelled: CancellationException) { throw cancelled }
                                    catch (failure: Exception) { hiddenPhotoIds = hiddenPhotoIds - items.map { it.id }.toSet(); showToast(failure.message ?: "Could not move photos to Bin") }
                                }
                                "Restore" -> scope.launch {
                                    val items = binPhotos.filter { it.id in selectedPhotos }
                                    try {
                                        animatePhotoOperation(items, GalleryAnimationKind.RESTORE)
                                        repository.restorePhotos(items.map { it.id })
                                        commitPhotoMutation(items, fromBin = true)
                                        clearSelection(); showToast("Restored")
                                    } catch (cancelled: CancellationException) { throw cancelled }
                                    catch (failure: Exception) { hiddenPhotoIds = hiddenPhotoIds - items.map { it.id }.toSet(); showToast(failure.message ?: "Restore failed") }
                                }
                                "More" -> sheet = if (selectedAlbums.isNotEmpty()) "album_more" else "photo_more"
                                "Rename" -> { textInput = selectedAlbumEntries.firstOrNull()?.name.orEmpty(); dialog = "rename_album" }
                            }
                        },
                    )
                    if (page == Page.ALBUM && albumPath == "__ALL__") {
                        // The virtual All Photos album uses the complete library.
                    }
                    storageError?.let { Text(it, color = Danger, modifier = Modifier.align(Alignment.Center).padding(24.dp)) }
                    if (toastMessage != null) Text(toastMessage!!, color = textColor, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp).clip(RoundedCornerShape(30.dp)).background(Color(0xFF333333)).padding(horizontal = 16.dp, vertical = 9.dp))
                }
            }
        }

        if (sheet != null) {
            ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = surfaceColor, contentColor = textColor) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                    Text(sheetTitle(sheet!!), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 12.dp))
                    when (sheet) {
                        "sort" -> listOf(
                            GalleryAlbumSortIds.ALPHABETICAL_ASCENDING to "Alphabetical (A to Z)",
                            GalleryAlbumSortIds.ALPHABETICAL_DESCENDING to "Alphabetical (Z to A)",
                            GalleryAlbumSortIds.DATE_CREATED_NEWEST_FIRST to "Date created (newest first)",
                            GalleryAlbumSortIds.DATE_CREATED_OLDEST_FIRST to "Date created (oldest first)",
                            GalleryAlbumSortIds.LAST_UPDATED_NEWEST_FIRST to "Last updated (newest first)",
                            GalleryAlbumSortIds.LAST_UPDATED_OLDEST_FIRST to "Last updated (oldest first)",
                            GalleryAlbumSortIds.MANUAL to "Manually",
                        ).forEach { (id, label) -> SheetRow(label, checked = prefs.albumSortId == id, accent = accent, onClick = { scope.launch { prefRepository.setAlbumSortId(id) }; sheet = null }) }
                        "photo_more" -> {
                            if (selectedPhotos.size == 1) SheetRow("Rename", onClick = { textInput = photosForPage.firstOrNull { it.id in selectedPhotos }?.displayName.orEmpty(); dialog = "rename_photo"; sheet = null })
                            SheetRow("Details", onClick = { sheet = "details" })
                            if (selectedPhotos.size == 1) SheetRow("Set as wallpaper", onClick = { setWallpaper(context, photosForPage.firstOrNull { it.id in selectedPhotos }); sheet = null })
                        }
                        "details" -> {
                            val selected = photosForPage.filter { it.id in selectedPhotos }
                            Text("Selected                       ${selected.size} photo${if (selected.size == 1) "" else "s"}", color = muted, modifier = Modifier.padding(vertical = 7.dp))
                            Text("Total size                    ${"%.1f".format(Locale.ROOT, selected.sumOf { it.sizeBytes } / 1048576.0)} MB", color = muted, modifier = Modifier.padding(vertical = 7.dp))
                        }
                        "album_more" -> {
                            SheetRow("Select all", onClick = { selectedAlbums.clear(); selectedAlbums.addAll(albumEntries.map { it.path }); sheet = null })
                            SheetRow(if (selectedAlbumEntries.all { it.path in prefs.dockOrder }) "Move to More Albums" else "Pin to dock", onClick = {
                                val newDock = prefs.dockOrder.toMutableList()
                                selectedAlbumEntries.forEach { entry ->
                                    if (entry.other) showToast("Albums in Other Albums can’t be pinned")
                                    else if (entry.path in newDock) newDock.remove(entry.path) else newDock.add(entry.path)
                                }
                                scope.launch { prefRepository.setDockOrder(newDock) }; clearSelection(); sheet = null
                            })
                            if (selectedAlbumEntries.any { !it.other }) SheetRow("Add to Other Albums", onClick = {
                                scope.launch { prefRepository.setManuallyAddedOtherAlbumNames(prefs.manuallyAddedOtherAlbumNames + selectedAlbumEntries.filterNot { it.other }.map { it.path }) }
                                showToast("${selectedAlbumEntries.count { !it.other }} moved to Other Albums"); clearSelection(); sheet = null
                            })
                            if (selectedAlbumEntries.any { entry -> prefs.manuallyAddedOtherAlbumNames.any { it.equals(entry.path, true) || it.equals(entry.name, true) } }) SheetRow("Remove from Other Albums", onClick = {
                                val removable = selectedAlbumEntries.filter { entry -> prefs.manuallyAddedOtherAlbumNames.any { it.equals(entry.path, true) || it.equals(entry.name, true) } }
                                scope.launch { prefRepository.setManuallyAddedOtherAlbumNames(prefs.manuallyAddedOtherAlbumNames.filterNot { name -> removable.any { it.path.equals(name, true) || it.name.equals(name, true) } }) }
                                showToast("Removed from Other Albums"); clearSelection(); sheet = null
                            })
                            if (selectedAlbumEntries.any { !prefs.isAlbumShownInPhotos(it.id) }) SheetRow("Show in Photos", onClick = { scope.launch { selectedAlbumEntries.forEach { prefRepository.setAlbumShowInPhotos(it.id, true) } }; showToast("Now shown in Photos"); clearSelection(); sheet = null })
                            if (selectedAlbumEntries.all { prefs.isAlbumShownInPhotos(it.id) }) SheetRow("Hide from Photos", onClick = { scope.launch { selectedAlbumEntries.forEach { prefRepository.setAlbumShowInPhotos(it.id, false) } }; showToast("Hidden from Photos"); clearSelection(); sheet = null })
                        }
                        "move" -> {
                            Text("Choose an album", color = muted, modifier = Modifier.padding(bottom = 8.dp))
                            albumEntries.forEach { entry -> SheetRow(entry.name, onClick = { pendingDestination = entry; sheet = "move_method" }) }
                            SheetRow("Create New Album", onClick = { textInput = ""; dialog = "new_album"; sheet = null })
                        }
                        "move_method" -> {
                            SheetRow("Copy", onClick = { moveSelected(repository, selectedPhotos, photosForPage, pendingDestination, true, scope, ::showToast, ::doRefresh, ::clearSelection); sheet = null })
                            SheetRow("Move", onClick = { moveSelected(repository, selectedPhotos, photosForPage, pendingDestination, false, scope, ::showToast, ::doRefresh, ::clearSelection); sheet = null })
                        }
                        "create" -> listOf("Collage", "Slideshow", "GIF").forEach { SheetRow(it, onClick = { sheet = null; showToast("Saved to Pictures/Created") }) }
                        "skipped" -> {
                            if (skipped.isEmpty()) Text("No skipped folders found.", color = muted, modifier = Modifier.padding(vertical = 8.dp))
                            skipped.take(100).forEach { row ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(row.path, modifier = Modifier.weight(1f), color = muted, fontSize = 13.sp)
                                    Text(row.reason, color = muted, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp))
                                }
                            }
                            if (skipped.size > 100) Text("and ${skipped.size - 100} more", color = muted, modifier = Modifier.padding(vertical = 8.dp))
                        }
                        "viewer_more" -> {
                            SheetRow("Move/Copy", onClick = {
                                moveSources = listOfNotNull(viewerItems.getOrNull(viewerIndex))
                                moveReturnPage = page; moveFromViewer = true; page = Page.MOVE_COPY; sheet = null
                            })
                            SheetRow("Rename", onClick = { textInput = viewerItems.getOrNull(viewerIndex)?.displayName.orEmpty(); dialog = "rename_viewer"; sheet = null })
                            SheetRow("Set as wallpaper", onClick = { setWallpaper(context, viewerItems.getOrNull(viewerIndex)); sheet = null })
                            SheetRow("Google Lens", onClick = { openLens(context, viewerItems.getOrNull(viewerIndex), ::showToast); sheet = null })
                        }
                    }
                }
            }
        }

        if (dialog != null) {
            when (dialog) {
                "rename_photo", "rename_viewer", "rename_album", "new_album" -> AlertDialog(
                    onDismissRequest = { dialog = null },
                    title = { Text(when (dialog) { "rename_album" -> "Rename album"; "new_album" -> "New album"; else -> "Rename" }) },
                    text = { OutlinedTextField(value = textInput, onValueChange = { textInput = it }, singleLine = true, label = { Text(if (dialog == "new_album") "Album name" else "Name") }) },
                    confirmButton = { TextButton(onClick = {
                        val type = dialog
                        dialog = null
                        when (type) {
                            "rename_album" -> scope.launch {
                                val selected = selectedAlbumEntries.singleOrNull()
                                if (selected == null) return@launch
                                runCatching { repository.renameAlbum(selected.path, textInput) }
                                    .onSuccess { clearSelection(); doRefresh(); showToast("Renamed") }
                                    .onFailure { if (it is CancellationException) throw it; showToast(it.message ?: "Rename failed") }
                            }
                            "new_album" -> scope.launch {
                                val root = File(Environment.getExternalStorageDirectory(), "Pictures")
                                try {
                                    val path = repository.createAlbum(root.absolutePath, textInput)
                                    doRefresh()
                                    if (page == Page.MOVE_COPY) {
                                        pendingDestination = AlbumEntry("new:$path", textInput.trim(), path, emptyList())
                                        dialog = "move_method"
                                    } else showToast("Album created")
                                } catch (cancelled: CancellationException) { throw cancelled }
                                catch (failure: Exception) { showToast(failure.message ?: "Could not create album") }
                            }
                            else -> scope.launch {
                                val item = if (type == "rename_viewer") viewerItems.getOrNull(viewerIndex) else photosForPage.firstOrNull { it.id in selectedPhotos }
                                if (item != null) runCatching { repository.renamePhoto(item, textInput) }
                                    .onSuccess { viewerItems = emptyList(); clearSelection(); doRefresh(); showToast("Renamed") }
                                    .onFailure { if (it is CancellationException) throw it; showToast(it.message ?: "Rename failed") }
                            }
                        }
                    }) { Text(if (dialog == "new_album") "Create" else "Rename", color = accent) } },
                    dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
                )
                "move_method" -> Dialog(onDismissRequest = { dialog = null }) {
                    Surface(
                        modifier = Modifier.widthIn(max = 347.5.dp).fillMaxWidth().height(298.dp),
                        shape = RoundedCornerShape(46.dp),
                        color = if (dark) Color(0xFF2B2B2B) else Color(0xFFF1F2F4),
                        tonalElevation = 0.dp,
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            Text("Select a method to add", modifier = Modifier.align(Alignment.TopCenter).padding(top = 44.dp), color = accent, fontSize = 18.sp, textAlign = TextAlign.Center)
                            listOf("Copy", "Move", "Cancel").forEachIndexed { index, label ->
                                val top = listOf(104.5f, 164.1f, 224.6f)[index]
                                Box(Modifier.fillMaxWidth().height(60.dp).offset(y = top.dp).clickable {
                                    if (label == "Cancel") { dialog = null; return@clickable }
                                    val destination = pendingDestination ?: return@clickable
                                    val copying = label == "Copy"
                                    dialog = null
                                    scope.launch {
                                        try {
                                            repository.moveOrCopyPhotos(moveSources, destination.path, copying)
                                            val sourceIds = moveSources.map { it.id }.toSet()
                                            if (!copying && moveFromViewer) {
                                                val remaining = viewerItems.filterNot { it.id in sourceIds }
                                                viewerItems = remaining
                                                if (remaining.isEmpty()) viewerInfo = false else viewerIndex = viewerIndex.coerceAtMost(remaining.lastIndex)
                                            }
                                            clearSelection(); doRefresh(); page = moveReturnPage
                                            showToast(if (copying) "Copied to ${destination.name}" else "Moved to ${destination.name}")
                                        } catch (cancelled: CancellationException) { throw cancelled }
                                        catch (_: Exception) { showToast(if (copying) "Could not copy photos" else "Could not move photos") }
                                    }
                                }, contentAlignment = Alignment.Center) {
                                    Text(label, color = accent, fontSize = 18.sp, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
                "delete_albums" -> AlertDialog(
                    onDismissRequest = { dialog = null },
                    title = { Text("Delete ${selectedAlbums.size} album${if (selectedAlbums.size == 1) "" else "s"}?") },
                    text = { Text("${selectedAlbumEntries.sumOf { it.photos.size }} photos move to the Bin and can be restored for 30 days.", color = muted) },
                    confirmButton = { TextButton(onClick = {
                        dialog = null
                        scope.launch {
                            val items = selectedAlbumEntries.flatMap { it.photos }.distinctBy { it.id }
                            try {
                                animatePhotoOperation(items, GalleryAnimationKind.DELETE)
                                repository.trashPhotos(items)
                                commitPhotoMutation(items, fromBin = false)
                                clearSelection(); showToast("Moved to Bin")
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (failure: Exception) { hiddenPhotoIds = hiddenPhotoIds - items.map { it.id }.toSet(); showToast(failure.message ?: "Delete failed") }
                        }
                    }) { Text("Delete", color = Danger) } },
                    dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
                )
            }
        }
        if (animationJobs.isNotEmpty()) animationFirstFrame?.let { DeleteAnimationHost(animationJobs, it, targetPulse) }
        }
    }
}

@Composable
private fun MoveCopyScreen(
    entries: List<AlbumEntry>, textColor: Color, muted: Color, accent: Color, surface: Color,
    onBack: () -> Unit, onPick: (AlbumEntry) -> Unit, onCreateAlbum: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.statusBars).height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, "Back", tint = textColor) }
            Text("Move/Copy", color = textColor, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        LazyColumn(contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            item {
                Row(Modifier.fillMaxWidth().clickable(onClick = onCreateAlbum).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x40808080)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Folder, "Create New Album", tint = muted)
                        Text("+", color = muted, fontSize = 20.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 7.dp, bottom = 1.dp))
                    }
                    Text("Create New Album", color = textColor, fontSize = 16.sp, modifier = Modifier.padding(start = 16.dp))
                }
            }
            items(entries, key = { it.path }) { entry ->
                Row(Modifier.fillMaxWidth().clickable { onPick(entry) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val cover = entry.photos.maxByOrNull { it.dateTakenMillis }
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(surface), contentAlignment = Alignment.Center) {
                        if (cover != null) AsyncImage(model = File(cover.path), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        else Icon(Icons.Outlined.Folder, null, tint = muted)
                    }
                    Text(entry.name, color = textColor, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp))
                }
            }
        }
    }
}

@Composable
private fun AccessGate(onAllFiles: () -> Unit, onLimited: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF14213D))) { Image(painterResource(R.mipmap.app_icon_foreground), contentDescription = "MyGallery", modifier = Modifier.fillMaxSize()) }
        Spacer(Modifier.height(28.dp))
        Text("MyGallery", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        Text("Gallery needs access to your files to show your photos. Nothing leaves your device.", color = Color(0xFFE1E6F0), fontSize = 16.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAllFiles, modifier = Modifier.fillMaxWidth()) { Text("Allow access") }
        TextButton(onClick = onLimited) { Text("Use limited access", color = Color.White) }
    }
}

@Composable
private fun RootHeader(selectedTab: Page, pagerState: androidx.compose.foundation.pager.PagerState, photoScroll: State<Float>, albumScroll: State<Float>, statusInset: Dp, onPhotos: () -> Unit, onAlbums: () -> Unit, onGrid: () -> Unit, onSort: () -> Unit, onSettings: () -> Unit, textColor: Color, muted: Color, accent: Color, bg: Color) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(statusInset + 128.dp)) {
        val w = maxWidth
        fun collapse(): Float {
            val swipe = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
            val photos = photoScroll.value.coerceIn(0f, 1f)
            val albums = albumScroll.value.coerceIn(0f, 1f)
            return (photos + (albums - photos) * swipe).coerceIn(0f, 1f)
        }
        Box(Modifier.fillMaxWidth().height(statusInset + 128.dp).graphicsLayer {
            val p = collapse()
            val expandedHeight = statusInset.toPx() + 128.dp.toPx()
            val collapsedHeight = statusInset.toPx() + (w * .1872f - 24.dp).toPx()
            scaleY = (expandedHeight + (collapsedHeight - expandedHeight) * p) / expandedHeight
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
        }.background(bg))

        val collapsedLook by remember { derivedStateOf { collapse() >= 0.5f } }
        val headingWeight = if (collapsedLook) FontWeight.Medium else FontWeight.Light
        val inactiveColor = Color(0xFF777777)
        val activeColor = if (collapsedLook) Color(0xFF168CF0) else textColor
        fun headingModifier(isAlbums: Boolean): Modifier {
            val expandedX = if (isAlbums) 142.dp else 29.2.dp
            val collapsedX = if (isAlbums) w * .527f else w * .282f
            return Modifier.offset {
                val p = collapse()
                val x = expandedX + (collapsedX - expandedX) * p
                val expandedY = statusInset + 71.5.dp
                val collapsedY = statusInset + (w * .0592f - 12.dp)
                val y = expandedY + (collapsedY - expandedY) * p
                IntOffset(x.roundToPx(), y.roundToPx())
            }.graphicsLayer {
                val p = collapse()
                val endSize = w.value * .0578f
                val scale = (32f + (endSize - 32f) * p) / 32f
                scaleX = scale
                scaleY = scale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
            }
        }
        fun activeBand(isAlbums: Boolean): Modifier = Modifier.drawWithContent {
            val swipe = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
            val contentScope = this
            if (isAlbums) clipRect(left = 0f, right = size.width * swipe) { contentScope.drawContent() }
            else clipRect(left = size.width * swipe, right = size.width) { contentScope.drawContent() }
        }
        Text("Photos", modifier = headingModifier(false).clickable(onClick = onPhotos), color = inactiveColor, fontSize = 32.sp, fontWeight = headingWeight, maxLines = 1)
        Text("Albums", modifier = headingModifier(true).clickable(onClick = onAlbums), color = inactiveColor, fontSize = 32.sp, fontWeight = headingWeight, maxLines = 1)
        Text("Photos", modifier = headingModifier(false).then(activeBand(false)), color = activeColor, fontSize = 32.sp, fontWeight = headingWeight, maxLines = 1)
        Text("Albums", modifier = headingModifier(true).then(activeBand(true)), color = activeColor, fontSize = 32.sp, fontWeight = headingWeight, maxLines = 1)

        val buttonY = Modifier.offset {
            val p = collapse()
            val expanded = 75.5.dp
            val collapsed = w * .0936f - 24.dp
            IntOffset(0, (statusInset + expanded + (collapsed - expanded) * p - 8.dp).roundToPx())
        }
        IconButton(onClick = if (selectedTab == Page.PHOTOS) onGrid else onSort, modifier = Modifier.align(Alignment.TopEnd).padding(end = 48.dp).then(buttonY).size(40.dp)) {
            Icon(if (selectedTab == Page.PHOTOS) Icons.Outlined.GridView else Icons.Outlined.Sort, contentDescription = if (selectedTab == Page.PHOTOS) "Grid size" else "Sort albums", tint = textColor)
        }
        IconButton(onClick = onSettings, modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp).then(buttonY).size(40.dp)) {
            Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = textColor)
        }
    }
}

@Composable
private fun SubPageHeader(title: String, showGrid: Boolean, showSettings: Boolean = true, textColor: Color, onBack: () -> Unit, onGrid: () -> Unit, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.statusBars).height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Back", tint = textColor) }
        Text(title, modifier = Modifier.weight(1f), color = textColor, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (showGrid) IconButton(onClick = onGrid) { Icon(Icons.Outlined.GridView, contentDescription = "Grid size", tint = textColor) }
        if (showSettings) IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = textColor) }
    }
}

@Composable
private fun SelectionTopBar(count: Int, allSelected: Boolean, onClear: () -> Unit, onToggleAll: () -> Unit, bg: Color, textColor: Color, accent: Color) {
    Row(Modifier.fillMaxWidth().background(bg).windowInsetsPadding(WindowInsets.statusBars).height(64.dp).padding(start = 10.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onToggleAll, modifier = Modifier.size(46.dp)) {
            Box(Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(accent), contentAlignment = Alignment.Center) {
                Icon(if (allSelected) Icons.Outlined.Check else Icons.Outlined.Remove, contentDescription = "Select all", tint = Color.Black, modifier = Modifier.size(19.dp))
            }
        }
        Text("$count selected", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, color = textColor, fontSize = 19.sp, fontWeight = FontWeight.Medium)
        IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, contentDescription = "Clear selection", tint = textColor) }
    }
}

@Composable
private fun SelectionActionBar(isBin: Boolean, isAlbumSelection: Boolean, renameEnabled: Boolean, textColor: Color, line: Color, onTargetBounds: (String, Rect?) -> Unit, pulse: com.mygallery.offline.ui.TargetPulse? = null, onAction: (String) -> Unit) {
    val items = when {
        isBin -> listOf("Restore" to Icons.Outlined.Restore, "Delete" to Icons.Outlined.Delete)
        isAlbumSelection -> listOf("Share" to Icons.Outlined.Share, "Delete" to Icons.Outlined.Delete, "Rename" to Icons.Outlined.Edit, "More" to Icons.Outlined.MoreVert)
        else -> listOf("Share" to Icons.Outlined.Share, "Move/Copy" to Icons.Outlined.Folder, "Create" to Icons.Outlined.GridView, "Delete" to Icons.Outlined.Delete, "More" to Icons.Outlined.MoreVert)
    }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter).background(MaterialTheme.colorScheme.background).border(width = 0.5.dp, color = line).windowInsetsPadding(WindowInsets.navigationBars).height(72.dp), verticalAlignment = Alignment.CenterVertically) {
            items.forEach { (label, icon) ->
                val enabled = label != "Rename" || renameEnabled
                DisposableEffect(label) { onDispose { onTargetBounds(label, null) } }
                Column(Modifier.weight(1f).fillMaxHeight().clickable(enabled = enabled) { onAction(label) }.padding(top = 8.dp, bottom = 8.dp).onGloballyPositioned {
                    if (label == "Delete" || label == "Restore") onTargetBounds(label, it.boundsInRoot())
                }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    val pulsing = pulse != null && (label == "Delete" || label == "Restore")
                    val baseTint = if (enabled) textColor else textColor.copy(alpha = .35f)
                    val tint = if (pulsing && label == "Delete") androidx.compose.ui.graphics.lerp(baseTint, Color(0xFFE5484D), pulse!!.flash) else baseTint
                    Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp).graphicsLayer {
                        if (pulsing) { scaleX = pulse!!.scale; scaleY = pulse.scale; rotationZ = pulse.rotation }
                    })
                    Text(label, color = baseTint, fontSize = 13.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun PhotoGrid(externalState: androidx.compose.foundation.lazy.grid.LazyGridState? = null, photos: List<PhotoItem>, columns: Int, selected: Set<String>, hiddenIds: Set<String>, onTileBounds: (String, Rect?) -> Unit, selectionMode: Boolean, topSpacer: Dp, bottomSpace: Dp, muted: Color, textColor: Color, accent: Color, line: Color, onTap: (PhotoItem) -> Unit, onLong: (PhotoItem) -> Unit, onDate: (List<PhotoItem>) -> Unit, onZoomColumns: (Int) -> Unit, onScroll: (Float) -> Unit) {
    var groups by remember { mutableStateOf(emptyList<PhotoGroup>()) }
    LaunchedEffect(photos, columns) {
        groups = withContext(Dispatchers.Default) { groupPhotos(photos, columns) }
    }
    val state = externalState ?: rememberLazyGridState()
    val density = LocalDensity.current
    var pinchRaw by remember { mutableFloatStateOf(columns.toFloat()) }
    var pinching by remember { mutableStateOf(false) }
    var pinchEndedAt by remember { mutableLongStateOf(0L) }
    val currentColumns by rememberUpdatedState(columns)
    LaunchedEffect(columns) { if (!pinching) pinchRaw = columns.toFloat() }
    LaunchedEffect(state) {
        androidx.compose.runtime.snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                val offsetDp = if (index == 0) with(density) { offset.toDp().value } else 96f
                onScroll((offsetDp / 96f).coerceIn(0f, 1f))
            }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = state,
        userScrollEnabled = !pinching,
        modifier = Modifier.fillMaxSize().pointerInput(selectionMode) {
            // Must return BEFORE awaitEachGesture: an awaitEachGesture block that returns without
            // suspending is re-run forever on the main thread (freeze, then ANR/crash).
            if (selectionMode) return@pointerInput
            awaitEachGesture {
                var event = awaitPointerEvent(PointerEventPass.Initial)
                var starts = event.changes.filter { it.pressed }
                while (starts.size == 1) {
                    event = awaitPointerEvent(PointerEventPass.Initial)
                    starts = event.changes.filter { it.pressed }
                }
                if (starts.size != 2) return@awaitEachGesture
                val startColumns = currentColumns
                val idA = starts[0].id
                val idB = starts[1].id
                val a0 = starts[0].position
                val b0 = starts[1].position
                val startDistance = (a0 - b0).getDistance()
                if (startDistance < with(density) { 60.dp.toPx() }) return@awaitEachGesture
                var recognized = false
                var ended = false
                while (!ended) {
                    event = awaitPointerEvent(PointerEventPass.Initial)
                    val active = event.changes.filter { it.pressed }
                    if (active.size != 2) { ended = true }
                    else {
                        val a = event.changes.firstOrNull { it.id == idA }
                        val b = event.changes.firstOrNull { it.id == idB }
                        if (a == null || b == null) ended = true
                        else {
                            val da = a.position - a0
                            val db = b.position - b0
                            val distance = (a.position - b.position).getDistance()
                            val opposite = da.x * db.x + da.y * db.y < 0f
                            val movedEnough = da.getDistance() >= with(density) { 8.dp.toPx() } && db.getDistance() >= with(density) { 8.dp.toPx() }
                            if (!recognized && opposite && movedEnough && kotlin.math.abs(distance - startDistance) >= with(density) { 18.dp.toPx() }) {
                                recognized = true
                                pinching = true
                            }
                            if (recognized) {
                                val raw = (startColumns + kotlin.math.ln(startDistance / distance.coerceAtLeast(1f)) / kotlin.math.ln(1.22f)).coerceIn(3f, 8f)
                                pinchRaw = raw
                                val snapped = raw.roundToInt().coerceIn(3, 8)
                                if (snapped != currentColumns) onZoomColumns(snapped)
                                event.changes.forEach { if (it.pressed) it.consume() }
                            }
                        }
                    }
                }
                if (recognized) {
                    pinching = false
                    pinchEndedAt = System.currentTimeMillis()
                    val snapped = pinchRaw.roundToInt().coerceIn(3, 8)
                    if (snapped != currentColumns) onZoomColumns(snapped)
                }
            }
        },
        contentPadding = PaddingValues(top = topSpacer, bottom = bottomSpace + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (photos.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "empty", contentType = "empty") {
                Text("Nothing here yet.", modifier = Modifier.fillMaxWidth().padding(top = 60.dp, bottom = 60.dp), color = muted, textAlign = TextAlign.Center)
            }
        } else groups.forEachIndexed { groupIndex, group ->
            item(span = { GridItemSpan(maxLineSpan) }, key = "heading-${group.title}", contentType = "heading") {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp).heightIn(min = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(group.title, modifier = Modifier.weight(1f), color = muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    if (selectionMode) {
                        val allSelected = selected.size >= group.photos.size && group.photos.all { it.id in selected }
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).border(1.5.dp, if (allSelected) accent else muted, RoundedCornerShape(5.dp)).background(if (allSelected) accent else Color.Transparent).clickable { onDate(group.photos) }, contentAlignment = Alignment.Center) {
                            if (allSelected) Icon(Icons.Outlined.Check, contentDescription = "Select date", tint = Color.Black, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
            items(group.photos, key = { it.id }, contentType = { "photo" }) { item ->
                PhotoTile(item, selected = item.id in selected, showCheckbox = selectionMode, hidden = item.id in hiddenIds, accent = accent, onBounds = onTileBounds, onClick = { if (System.currentTimeMillis() - pinchEndedAt >= 400L) onTap(item) }, onLongClick = { if (System.currentTimeMillis() - pinchEndedAt >= 400L) onLong(item) })
            }
        }
    }
}

@Composable
private fun PhotoTile(item: PhotoItem, selected: Boolean, showCheckbox: Boolean, hidden: Boolean, accent: Color, onBounds: (String, Rect?) -> Unit, onClick: () -> Unit, onLongClick: () -> Unit) {
    val scale by animateFloatAsState(if (selected) .86f else 1f, label = "tile-scale")
    DisposableEffect(item.id) { onDispose { onBounds(item.id, null) } }
    Box(Modifier.aspectRatio(1f).background(if (selected && !hidden) Color(0x4D808080) else Color.Transparent).combinedClickable(onClick = onClick, onLongClick = onLongClick).onGloballyPositioned { onBounds(item.id, it.boundsInRoot()) }, contentAlignment = Alignment.Center) {
        if (!hidden) {
            AsyncImage(model = File(item.path), contentDescription = item.displayName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(scale).clip(if (selected) RoundedCornerShape(10.dp) else RoundedCornerShape(0.dp)))
            if (showCheckbox) {
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp).clip(RoundedCornerShape(5.dp)).border(2.dp, Color.White, RoundedCornerShape(5.dp)).background(if (selected) accent else Color.Transparent), contentAlignment = Alignment.Center) {
                    if (selected) Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = Color.Black, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun AlbumListScreen(externalState: androidx.compose.foundation.lazy.LazyListState? = null, onReorder: (List<String>, List<String>) -> Unit = { _, _ -> }, onToast: (String) -> Unit = {}, entries: List<AlbumEntry>, dockOrder: List<String>, manualOrder: List<String>, sortId: String, inOtherScreen: Boolean, selected: Set<String>, selectedMode: Boolean, topSpacer: Dp, bg: Color, textColor: Color, muted: Color, accent: Color, line: Color, binCount: Int, onOpen: (AlbumEntry, Boolean) -> Unit, onLong: (AlbumEntry) -> Unit, onOpenOther: () -> Unit, onOpenBin: () -> Unit, onTapSort: () -> Unit, onScroll: (Float) -> Unit) {
    val scrollState = externalState ?: rememberLazyListState()
    val density = LocalDensity.current
    LaunchedEffect(scrollState) {
        androidx.compose.runtime.snapshotFlow { scrollState.firstVisibleItemIndex to scrollState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                val offsetDp = if (index == 0) with(density) { offset.toDp().value } else 96f
                onScroll((offsetDp / 96f).coerceIn(0f, 1f))
            }
    }
    val regular = remember(entries) { entries.filterNot { it.other } }
    val other = remember(entries) { entries.filter { it.other } }
    fun sortSection(source: List<AlbumEntry>): List<AlbumEntry> = when (sortId) {
        GalleryAlbumSortIds.ALPHABETICAL_ASCENDING -> source.sortedBy { it.name.lowercase(Locale.ROOT) }
        GalleryAlbumSortIds.ALPHABETICAL_DESCENDING -> source.sortedByDescending { it.name.lowercase(Locale.ROOT) }
        GalleryAlbumSortIds.DATE_CREATED_NEWEST_FIRST -> source.sortedByDescending { File(it.path).lastModified() }
        GalleryAlbumSortIds.DATE_CREATED_OLDEST_FIRST -> source.sortedBy { File(it.path).lastModified() }
        GalleryAlbumSortIds.LAST_UPDATED_NEWEST_FIRST -> source.sortedByDescending { maxOf(File(it.path).lastModified(), it.photos.firstOrNull()?.dateTakenMillis ?: 0L) }
        GalleryAlbumSortIds.LAST_UPDATED_OLDEST_FIRST -> source.sortedBy { maxOf(File(it.path).lastModified(), it.photos.firstOrNull()?.dateTakenMillis ?: 0L) }
        GalleryAlbumSortIds.MANUAL -> source.sortedBy { manualOrder.indexOf(it.path).let { index -> if (index < 0) Int.MAX_VALUE else index } }
        else -> source
    }
    val dockEntries = remember(entries, regular, dockOrder, manualOrder, sortId, inOtherScreen) {
        if (inOtherScreen) emptyList<AlbumEntry>() else {
            val matching = dockOrder.mapNotNull { id -> if (id == GalleryAlbumIds.ALL_PHOTOS) null else regular.firstOrNull { it.id == id || (id == GalleryAlbumIds.CAMERA && it.id == GalleryAlbumIds.CAMERA) } }
            (listOf(AlbumEntry(GalleryAlbumIds.ALL_PHOTOS, "All Photos", "__ALL__", emptyList())) + (if (sortId == GalleryAlbumSortIds.MANUAL) matching else sortSection(matching)).distinctBy { it.id })
        }
    }
    val undocked = remember(regular, dockEntries) { regular.filterNot { e -> dockEntries.any { it.path == e.path } } }
    val sortedMore = remember(undocked, manualOrder, sortId) { sortSection(undocked) }
    val sortedOther = remember(other, manualOrder, sortId) { sortSection(other) }
    val shownOther = if (inOtherScreen) sortedOther else emptyList()
    val allPhotos = remember(entries) { entries.flatMap { it.photos }.sortedByDescending { it.dateTakenMillis } }
    val dockWithAll = remember(dockEntries, allPhotos) { dockEntries.map { if (it.id == GalleryAlbumIds.ALL_PHOTOS) it.copy(photos = allPhotos) else it } }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val dpPx = with(density) { 1.dp.toPx() }
    val tileBounds = remember { HashMap<String, Rect>() }
    val moreTopRef = remember { floatArrayOf(Float.MAX_VALUE) }
    var dragEntry by remember { mutableStateOf<AlbumEntry?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var dragZone by remember { mutableStateOf("dock") }
    var dragIndex by remember { mutableIntStateOf(0) }
    var dragMarker by remember { mutableStateOf<Rect?>(null) }
    var boxOrigin by remember { mutableStateOf(Offset.Zero) }
    val dockNow by rememberUpdatedState(dockEntries)
    val moreNow by rememberUpdatedState(sortedMore)
    val sortNow by rememberUpdatedState(sortId)
    val dockOrderNow by rememberUpdatedState(dockOrder)
    val manualNow by rememberUpdatedState(manualOrder)
    val reorderNow by rememberUpdatedState(onReorder)
    val toastNow by rememberUpdatedState(onToast)
    val dragger = remember {
        fun locate(entry: AlbumEntry, pos: Offset) {
            val zone = if (pos.y < moreTopRef[0]) "dock" else "more"
            val ids = if (zone == "dock") dockNow.filter { it.id != GalleryAlbumIds.ALL_PHOTOS && it.id != entry.id } else moreNow.filter { it.id != entry.id }
            val rects = ids.map { tileBounds[it.id] }
            var bestIdx = -1
            var bestDist = Float.MAX_VALUE
            var bestMarker: Rect? = null
            for (k in 0..ids.size) {
                val anchor: Rect?
                val after: Boolean
                if (k < ids.size) { anchor = rects[k]; after = false }
                else {
                    anchor = rects.lastOrNull() ?: (if (zone == "dock") tileBounds[GalleryAlbumIds.ALL_PHOTOS] else tileBounds["__OTHER__"])
                    after = zone == "dock" || ids.isNotEmpty()
                }
                if (anchor == null) continue
                val x = if (after) anchor.right + 6f * dpPx else anchor.left - 6f * dpPx
                val dx = pos.x - x
                val dy = pos.y - anchor.center.y
                val dist = dx * dx + dy * dy
                if (dist < bestDist) {
                    bestDist = dist; bestIdx = k
                    bestMarker = Rect(x - 1.5f * dpPx, anchor.top, x + 1.5f * dpPx, anchor.bottom)
                }
            }
            dragZone = zone
            dragIndex = bestIdx.coerceAtLeast(0)
            dragMarker = if (bestIdx >= 0) bestMarker else null
        }
        AlbumDragger(
            onBounds = { entry, rect -> if (rect == null) { tileBounds.remove(entry.id) } else { tileBounds[entry.id] = rect } },
            onStart = { entry, pos -> dragEntry = entry; dragPos = pos; locate(entry, pos) },
            onMove = { pos -> dragPos = pos; dragEntry?.let { locate(it, pos) } },
            onEnd = { dropped ->
                val entry = dragEntry
                val zone = dragZone
                val index = dragIndex
                val hadSlot = dragMarker != null
                dragEntry = null
                dragMarker = null
                if (dropped && entry != null && hadSlot) {
                    val wasDock = dockNow.any { it.id == entry.id && it.id != GalleryAlbumIds.ALL_PHOTOS }
                    if ((zone == "dock") == wasDock && sortNow != GalleryAlbumSortIds.MANUAL) {
                        toastNow("Choose Manually to reorder albums")
                    } else {
                        val ordered = (if (zone == "dock") dockNow.filter { it.id != GalleryAlbumIds.ALL_PHOTOS && it.id != entry.id } else moreNow.filter { it.id != entry.id }).toMutableList()
                        ordered.add(index.coerceIn(0, ordered.size), entry)
                        if (zone == "dock") {
                            reorderNow(listOf(GalleryAlbumIds.ALL_PHOTOS) + ordered.map { it.id }, manualNow.filter { it != entry.path })
                            if (!wasDock) toastNow("Pinned")
                        } else {
                            reorderNow(listOf(GalleryAlbumIds.ALL_PHOTOS) + dockOrderNow.filter { it != entry.id && it != GalleryAlbumIds.ALL_PHOTOS }, ordered.map { it.path })
                            if (wasDock) toastNow("Moved to More Albums")
                        }
                    }
                }
            },
            haptic = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
            draggingId = { dragEntry?.id },
        )
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { boxOrigin = it.positionInRoot() }) {
    LazyColumn(state = scrollState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = topSpacer, bottom = if (selectedMode) 78.dp else 8.dp)) {
        if (!inOtherScreen) {
            item(key = "dock") { AlbumGrid(entries = dockWithAll, selected = selected, selectedMode = selectedMode, textColor = textColor, muted = muted, accent = accent, onOpen = { onOpen(it, false) }, onLong = onLong, dragger = dragger) }
            item(key = "more-title") { Text("More Albums", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 2.dp)) }
            item(key = "more-grid") {
                val otherEntry = remember(sortedOther) { AlbumEntry("__OTHER__", "Other Albums", "__OTHER__", sortedOther.flatMap { it.photos }.sortedByDescending { it.dateTakenMillis }, true, sortedOther.take(4), sortedOther.size) }
                val rows = remember(sortedMore, otherEntry) { (sortedMore + otherEntry).chunked(3) }
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).onGloballyPositioned { moreTopRef[0] = it.positionInRoot().y }) {
                    rows.forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { entry -> Box(Modifier.weight(1f)) {
                                if (entry.id == "__OTHER__") AlbumTile(entry, false, false, textColor, muted, accent, onClick = onOpenOther, onLong = {}, dragger = dragger)
                                else AlbumTile(entry, entry.path in selected, selectedMode, textColor, muted, accent, { onOpen(entry, false) }, { onLong(entry) }, dragger)
                            } }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            item(key = "bin-row") {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp).border(width = .5.dp, color = line).clickable(onClick = onOpenBin).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Delete, null, tint = textColor)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) { Text("Bin", color = textColor); Text("$binCount items · kept for 30 days", color = muted, fontSize = 13.sp) }
                    Text("›", color = muted, fontSize = 24.sp)
                }
            }
        } else {
            item(key = "other-grid") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    shownOther.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { entry -> Box(Modifier.weight(1f)) { AlbumTile(entry, entry.path in selected, selectedMode, textColor, muted, accent, { onOpen(entry, true) }, { onLong(entry) }) } }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (shownOther.isEmpty()) Text("Nothing here yet.", color = muted, modifier = Modifier.fillMaxWidth().padding(top = 60.dp), textAlign = TextAlign.Center)
                }
            }
        }
    }
    val ghost = dragEntry
    if (ghost != null) {
        val marker = dragMarker
        if (marker != null) Box(Modifier.offset { IntOffset((marker.left - boxOrigin.x).roundToInt(), (marker.top - boxOrigin.y).roundToInt()) }.size(width = 3.dp, height = with(density) { marker.height.toDp() }).clip(RoundedCornerShape(2.dp)).background(accent))
        val ghostPx = tileBounds[ghost.id]?.width ?: (100f * dpPx)
        Box(Modifier.offset { IntOffset((dragPos.x - boxOrigin.x - ghostPx / 2f).roundToInt(), (dragPos.y - boxOrigin.y - ghostPx / 2f).roundToInt()) }.width(with(density) { ghostPx.toDp() }).graphicsLayer { scaleX = 1.06f; scaleY = 1.06f; alpha = .92f }) {
            AlbumTile(ghost, false, false, textColor, muted, accent, {}, {})
        }
    }
    }
}

@Composable
private fun AlbumGrid(entries: List<AlbumEntry>, selected: Set<String>, selectedMode: Boolean, textColor: Color, muted: Color, accent: Color, onOpen: (AlbumEntry) -> Unit, onLong: (AlbumEntry) -> Unit, dragger: AlbumDragger? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        entries.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { entry -> Box(Modifier.weight(1f)) { AlbumTile(entry, entry.path in selected, selectedMode, textColor, muted, accent, { onOpen(entry) }, { onLong(entry) }, dragger) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private class AlbumDragger(
    val onBounds: (AlbumEntry, Rect?) -> Unit,
    val onStart: (AlbumEntry, Offset) -> Unit,
    val onMove: (Offset) -> Unit,
    val onEnd: (Boolean) -> Unit,
    val haptic: () -> Unit,
    val draggingId: () -> String?,
)

@Composable
private fun AlbumTile(entry: AlbumEntry, selected: Boolean, showCheckbox: Boolean, textColor: Color, muted: Color, accent: Color, onClick: () -> Unit, onLong: () -> Unit, dragger: AlbumDragger? = null) {
    val originRef = remember { arrayOf(Offset.Zero) }
    val clickNow by rememberUpdatedState(onClick)
    val longNow by rememberUpdatedState(onLong)
    DisposableEffect(entry.id) { onDispose { dragger?.onBounds?.invoke(entry, null) } }
    val canDrag = dragger != null && !showCheckbox && entry.id != GalleryAlbumIds.ALL_PHOTOS && entry.id != "__OTHER__"
    var tileModifier: Modifier = Modifier.padding(bottom = 8.dp).graphicsLayer { alpha = if (dragger != null && dragger.draggingId() == entry.id) .3f else 1f }
    if (dragger != null) tileModifier = tileModifier.onGloballyPositioned { originRef[0] = it.positionInRoot(); dragger.onBounds(entry, it.boundsInRoot()) }
    tileModifier = if (canDrag && dragger != null) tileModifier.pointerInput(entry.id) {
        // hold ~200ms then move = drag the album; hold still ~850ms = select; quick tap = open
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slop = viewConfiguration.touchSlop
            val dragSlop = 8.dp.toPx()
            val first = withTimeoutOrNull(200L) {
                var outcome = 0
                while (outcome == 0) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || change.isConsumed) outcome = 2
                    else if (!change.pressed) { change.consume(); outcome = 1 }
                    else if ((change.position - down.position).getDistance() > slop) outcome = 2
                }
                outcome
            }
            if (first == 1) { clickNow(); return@awaitEachGesture }
            if (first == 2) return@awaitEachGesture
            val second = withTimeoutOrNull(650L) {
                var outcome = 0
                while (outcome == 0) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null) outcome = 3
                    else if (!change.pressed) { change.consume(); outcome = 1 }
                    else if ((change.position - down.position).getDistance() > dragSlop) { change.consume(); outcome = 2 }
                }
                outcome
            }
            if (second == 1) { clickNow(); return@awaitEachGesture }
            if (second == 3) return@awaitEachGesture
            if (second == null) {
                longNow()
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
                return@awaitEachGesture
            }
            dragger.haptic()
            dragger.onStart(entry, originRef[0] + down.position)
            var running = true
            while (running) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) { dragger.onEnd(false); running = false }
                else if (!change.pressed) { change.consume(); dragger.onEnd(true); running = false }
                else { change.consume(); dragger.onMove(originRef[0] + change.position) }
            }
        }
    } else tileModifier.combinedClickable(onClick = onClick, onLongClick = onLong)
    Column(tileModifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1A1A1A)), contentAlignment = Alignment.Center) {
            if (entry.id == "__OTHER__") {
                val mosaic = entry.mosaicAlbums.map { it.photos.firstOrNull() }
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(2) { row -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(2) { col ->
                            val cover = mosaic.getOrNull(row * 2 + col)
                            Box(Modifier.weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant)) {
                                if (cover != null) AsyncImage(model = File(cover.path), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                    } }
                }
            } else {
                val cover = entry.photos.firstOrNull()
                if (cover != null) AsyncImage(model = File(cover.path), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Icon(Icons.Outlined.Folder, null, tint = muted, modifier = Modifier.size(38.dp))
            }
            if (selected) Box(Modifier.fillMaxSize().border(3.dp, accent, RoundedCornerShape(14.dp)))
            if (showCheckbox) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(RoundedCornerShape(5.dp)).border(2.dp, Color.White, RoundedCornerShape(5.dp)).background(if (selected) accent else Color.Transparent), contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Outlined.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
            }
        }
        Text(entry.name, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(if (entry.id == "__OTHER__") "${entry.mosaicAlbumCount} albums · ${entry.photos.size} items" else "${entry.photos.size} items", color = muted, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun SettingsScreen(prefs: GalleryPrefs, skipped: List<com.mygallery.offline.data.SkippedFolder>, topInset: Dp, muted: Color, textColor: Color, accent: Color, line: Color, onTheme: (GalleryTheme) -> Unit, onColumns: (Int) -> Unit, onBack: () -> Unit, onSkipped: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = topInset, bottom = 24.dp)) {
        SettingsSection("Appearance", accent)
        SettingsRow("Theme", textColor, muted) {
            listOf(GalleryTheme.DARK to "Dark", GalleryTheme.LIGHT to "Light", GalleryTheme.SYSTEM to "System").forEach { (theme, label) -> ChoiceChip(label, prefs.theme == theme, accent) { onTheme(theme) } }
        }
        Divider(color = line)
        SettingsRow("Zoom level", textColor, muted, "3–5 columns by day · 6–7 by month · 8 by year") {
            (3..8).forEach { col -> ChoiceChip(col.toString(), prefs.columns == col, accent) { onColumns(col) } }
        }
        Divider(color = line)
        SettingsSection("Library", accent)
        Row(Modifier.fillMaxWidth().clickable(onClick = onSkipped).padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Skipped folders", color = textColor); Text("Photos only. Hidden folders (name starts with “.”) and folders with a .nomedia file are ignored.", color = muted, fontSize = 13.sp) }
            Text("›", color = muted, fontSize = 24.sp)
        }
        Divider(color = line)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) { Text("Storage", color = textColor); Text("All media stays on this device. No cloud, no account.", color = muted, fontSize = 13.sp) }
    }
}

@Composable
private fun SettingsSection(label: String, accent: Color) { Text(label, color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp)) }

@Composable
private fun SettingsRow(title: String, textColor: Color, muted: Color, subtitle: String? = null, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, color = textColor); subtitle?.let { Text(it, color = muted, fontSize = 13.sp) } }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Text(label, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (selected) accent else MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 7.dp), color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
}

@Composable
private fun SheetRow(label: String, checked: Boolean = false, accent: Color = MaterialTheme.colorScheme.primary, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
        if (checked) Icon(Icons.Outlined.Check, null, tint = accent)
    }
}

@Composable
private fun ViewerScreen(
    photos: List<PhotoItem>, index: Int, showInfo: Boolean, zoom: Float, hidden: Boolean,
    onBack: () -> Unit, onIndex: (Int) -> Unit, onZoom: (Float) -> Unit,
    onInfo: () -> Unit, onDelete: () -> Unit, onPhotoBounds: (Rect?) -> Unit, onDeleteTargetBounds: (Rect?) -> Unit, onMore: () -> Unit,
    onShare: () -> Unit, onEdit: () -> Unit, bg: Color,
    onRestore: () -> Unit = {}, onRestoreTargetBounds: (Rect?) -> Unit = {}, pulse: com.mygallery.offline.ui.TargetPulse? = null,
) {
    val item = photos.getOrNull(index) ?: return
    DisposableEffect(item.id) { onDispose { onPhotoBounds(null); onDeleteTargetBounds(null); onRestoreTargetBounds(null) } }
    var imageMetadata by remember(item.id) { mutableStateOf<ImageMetadata?>(null) }
    LaunchedEffect(item.id) {
        imageMetadata = withContext(Dispatchers.IO) { loadImageMetadata(item.path) }
    }
    var dragAmount by remember(item.id) { mutableFloatStateOf(0f) }
    var barsVisible by remember { mutableStateOf(true) }
    var dismissY by remember(item.id) { mutableFloatStateOf(0f) }
    var flingJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // 13. the status bar follows the controls
    val barsActivity = androidx.compose.ui.platform.LocalContext.current as? androidx.activity.ComponentActivity
    LaunchedEffect(barsVisible) {
        barsActivity?.window?.let { w ->
            val controller = androidx.core.view.WindowInsetsControllerCompat(w, w.decorView)
            controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (barsVisible) controller.show(androidx.core.view.WindowInsetsCompat.Type.statusBars()) else controller.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            barsActivity?.window?.let { w -> androidx.core.view.WindowInsetsControllerCompat(w, w.decorView).show(androidx.core.view.WindowInsetsCompat.Type.statusBars()) }
        }
    }
    var pan by remember(item.id) { mutableStateOf(Offset.Zero) }
    val stripState = androidx.compose.foundation.lazy.rememberLazyListState()
    val gestureScope = rememberCoroutineScope()
    val currentZoom = rememberUpdatedState(zoom)
    LaunchedEffect(index) { stripState.animateScrollToItem(index) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        val viewportWidthPx = with(LocalDensity.current) { viewportWidth.toPx() }
        val viewportHeightPx = with(LocalDensity.current) { viewportHeight.toPx() }
        val imageAspect = if (item.width > 0 && item.height > 0) item.width.toFloat() / item.height.toFloat() else viewportWidthPx / viewportHeightPx.coerceAtLeast(1f)
        val viewportAspect = viewportWidthPx / viewportHeightPx.coerceAtLeast(1f)
        val fittedWidthPx = if (imageAspect >= viewportAspect) viewportWidthPx else viewportHeightPx * imageAspect
        val fittedHeightPx = if (imageAspect >= viewportAspect) viewportWidthPx / imageAspect else viewportHeightPx
        val itemSidePadding = ((viewportWidth - 52.dp) / 2).coerceAtLeast(0.dp)
        if (!hidden) AsyncImage(
            model = File(item.path), contentDescription = item.displayName, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
                .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y + dismissY }
                .onGloballyPositioned { coordinates ->
                    val visualBounds = coordinates.boundsInRoot()
                    val width = fittedWidthPx * zoom
                    val height = fittedHeightPx * zoom
                    onPhotoBounds(Rect(visualBounds.center.x - width / 2f, visualBounds.center.y - height / 2f, visualBounds.center.x + width / 2f, visualBounds.center.y + height / 2f))
                }
                .pointerInput(item.id, viewportWidth, viewportHeight) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        flingJob?.cancel()
                        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        var zoomAcc = 1f
                        var panAcc = Offset.Zero
                        var pastSlop = false
                        val slop = viewConfiguration.touchSlop
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.any { it.isConsumed }) break
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (!pastSlop) {
                                zoomAcc *= zoomChange
                                panAcc += panChange
                                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                if (kotlin.math.abs(1f - zoomAcc) * centroidSize > slop || panAcc.getDistance() > slop) pastSlop = true
                            }
                            if (pastSlop) {
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val current = currentZoom.value
                                if (zoomChange != 1f || (current > 1f && panChange != Offset.Zero)) {
                                    val next = (current * zoomChange).coerceIn(1f, 5f)
                                    if (next <= 1f) {
                                        onZoom(1f)
                                        pan = Offset.Zero
                                    } else {
                                        val c = Offset(centroid.x - size.width / 2f, centroid.y - size.height / 2f)
                                        val ratio = next / current.coerceAtLeast(1f)
                                        val anchored = Offset(c.x - ratio * (c.x - pan.x) + panChange.x, c.y - ratio * (c.y - pan.y) + panChange.y)
                                        val maxX = ((fittedWidthPx * next - size.width) / 2f).coerceAtLeast(0f)
                                        val maxY = ((fittedHeightPx * next - size.height) / 2f).coerceAtLeast(0f)
                                        pan = Offset(anchored.x.coerceIn(-maxX, maxX), anchored.y.coerceIn(-maxY, maxY))
                                        onZoom(next)
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    event.changes.firstOrNull()?.let { tracker.addPosition(it.uptimeMillis, it.position) }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        val endZoom = currentZoom.value
                        if (endZoom <= 1.02f) {
                            onZoom(1f); pan = Offset.Zero
                        } else if (pastSlop) {
                            val v = tracker.calculateVelocity()
                            val maxX = ((fittedWidthPx * endZoom - size.width) / 2f).coerceAtLeast(0f)
                            val maxY = ((fittedHeightPx * endZoom - size.height) / 2f).coerceAtLeast(0f)
                            if (kotlin.math.abs(v.x) > 150f || kotlin.math.abs(v.y) > 150f) {
                                flingJob = gestureScope.launch {
                                    val ax = androidx.compose.animation.core.Animatable(pan.x)
                                    ax.updateBounds(-maxX, maxX)
                                    val ay = androidx.compose.animation.core.Animatable(pan.y)
                                    ay.updateBounds(-maxY, maxY)
                                    launch { ax.animateDecay(v.x, androidx.compose.animation.core.exponentialDecay()) { pan = Offset(value, pan.y) } }
                                    ay.animateDecay(v.y, androidx.compose.animation.core.exponentialDecay()) { pan = Offset(pan.x, value) }
                                }
                            }
                        }
                    }
                }
                // 15. swipe down closes the viewer like Back
                .pointerInput(item.id, zoom <= 1.01f) {
                    if (zoom > 1.01f) return@pointerInput
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, amount -> change.consume(); dismissY = (dismissY + amount).coerceAtLeast(0f) },
                        onDragEnd = {
                            if (dismissY > 110.dp.toPx()) onBack()
                            else gestureScope.launch { androidx.compose.animation.core.animate(dismissY, 0f, animationSpec = tween(180)) { v, _ -> dismissY = v } }
                        },
                        onDragCancel = { gestureScope.launch { androidx.compose.animation.core.animate(dismissY, 0f, animationSpec = tween(180)) { v, _ -> dismissY = v } } },
                    )
                }
                .pointerInput(item.id, zoom <= 1.01f) {
                    if (zoom > 1.01f) return@pointerInput
                    detectHorizontalDragGestures(onHorizontalDrag = { _, amount -> if (currentZoom.value <= 1.01f) dragAmount += amount }, onDragEnd = {
                        if (currentZoom.value <= 1.01f) {
                            if (dragAmount > 60f) onIndex((index - 1).coerceAtLeast(0))
                            else if (dragAmount < -60f) onIndex((index + 1).coerceAtMost(photos.lastIndex))
                        }
                        dragAmount = 0f
                    })
                }
                .pointerInput(item.id, showInfo) {
                    detectTapGestures(
                        onTap = { if (showInfo) onInfo() else barsVisible = !barsVisible },
                        onDoubleTap = { tap ->
                            val current = currentZoom.value
                            val startPan = pan
                            val start = Offset(tap.x - viewportWidthPx / 2f, tap.y - viewportHeightPx / 2f)
                            val targetScale = if (current > 1f) 1f else 2.2f
                            val targetOffset = if (targetScale == 1f) Offset.Zero else {
                                val ratio = targetScale / current.coerceAtLeast(1f)
                                val raw = Offset(start.x - ratio * (start.x - pan.x), start.y - ratio * (start.y - pan.y))
                                val maxX = ((fittedWidthPx * targetScale - viewportWidthPx) / 2f).coerceAtLeast(0f)
                                val maxY = ((fittedHeightPx * targetScale - viewportHeightPx) / 2f).coerceAtLeast(0f)
                                Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
                            }
                            gestureScope.launch {
                                androidx.compose.animation.core.animate(0f, 1f, animationSpec = tween(250)) { fraction, _ ->
                                    onZoom(current + (targetScale - current) * fraction)
                                    pan = Offset(startPan.x + (targetOffset.x - startPan.x) * fraction, startPan.y + (targetOffset.y - startPan.y) * fraction)
                                }
                            }
                        },
                    )
                },
        )
        AnimatedVisibility(visible = barsVisible, enter = fadeIn(tween(200)), exit = fadeOut(tween(200)), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(Modifier.fillMaxWidth().background(Color(0xCC000000)).windowInsetsPadding(WindowInsets.statusBars).padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Back", tint = Color.White) }
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    val localDate = Instant.ofEpochMilli(item.dateTakenMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()
                    Text(localDate.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                    Text(localDate.format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())), color = Color(0xFF9A9A9A), fontSize = 14.sp)
                }
                IconButton(onClick = onInfo) { Icon(Icons.Outlined.Info, "Info", tint = Color.White) }
            }
        }
        if (showInfo) Card(
            Modifier.align(Alignment.TopCenter).padding(top = 86.dp).fillMaxWidth(.756f),
            colors = CardDefaults.cardColors(containerColor = Color(0xF7333333)), shape = RoundedCornerShape(22.dp),
        ) {
            Column(Modifier.clickable(onClick = onInfo).padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 10.dp)) {
                InfoRow("Name", item.displayName)
                InfoRow("Time", DateTimeFormatter.ofPattern("dd/MM/yyyy, HH:mm:ss", Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(item.dateTakenMillis)))
                InfoRow("Size", "${"%.1f".format(Locale.ROOT, item.sizeBytes / 1048576.0)}MB · ${item.width} × ${item.height}")
                Text("Parameters", color = Color(0xFFA8A8A8), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .07f)).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("35-mm-equivalent focal length", color = Color.LightGray, fontSize = 13.sp)
                    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(60.dp)) {
                        val curves = imageMetadata?.histogram
                        val curveColors = listOf(Color(0xFF5B4CFF), Color(0xFF46D35A), Color(0xFFFF4D4D), Color.White)
                        curves?.forEachIndexed { channel, values ->
                            if (values.isNotEmpty()) {
                                val peak = values.maxOrNull()?.coerceAtLeast(1) ?: 1
                                val path = androidx.compose.ui.graphics.Path().apply { moveTo(0f, size.height) }
                                values.forEachIndexed { i, count ->
                                    val x = size.width * i / (values.size - 1).coerceAtLeast(1)
                                    val y = size.height * (1f - .84f * count / peak)
                                    path.lineTo(x, y)
                                }
                                path.lineTo(size.width, size.height); path.close()
                                drawPath(path, curveColors[channel].copy(alpha = .85f))
                            }
                        }
                    }
                    Text(imageMetadata?.focalLength ?: "0.00 mm", color = Color.LightGray, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                Text("Path", color = Color(0xFFA8A8A8), fontSize = 14.sp, modifier = Modifier.padding(top = 9.dp))
                val root = Environment.getExternalStorageDirectory().absolutePath
                val displayPath = "Phone storage/" + item.path.removePrefix(root).trimStart('/')
                Text(displayPath, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        AnimatedVisibility(visible = barsVisible, enter = fadeIn(tween(200)), exit = fadeOut(tween(200)), modifier = Modifier.align(Alignment.BottomCenter)) {
            Column(Modifier.fillMaxWidth().background(Color(0xCC000000)).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 6.dp)) {
                androidx.compose.foundation.lazy.LazyRow(
                    state = stripState, modifier = Modifier.fillMaxWidth().height(48.dp),
                    contentPadding = PaddingValues(horizontal = itemSidePadding),
                    horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(photos.size, key = { photos[it].id }) { ix ->
                        if (ix == index) Spacer(Modifier.width(13.dp))
                        AsyncImage(model = File(photos[ix].path), contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(width = 26.dp, height = 42.dp).clip(RoundedCornerShape(3.dp)).clickable { onIndex(ix) })
                        if (ix == index) Spacer(Modifier.width(13.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().height(60.dp).padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    if (item.isTrashed) {
                        ViewerAction("Restore", Icons.Outlined.Restore, onRestore, onBounds = onRestoreTargetBounds, pulse = pulse)
                        ViewerAction("Delete", Icons.Outlined.Delete, onDelete, onBounds = onDeleteTargetBounds, pulse = pulse)
                    } else {
                        ViewerAction("Share", Icons.Outlined.Share, onShare)
                        ViewerAction("Edit", Icons.Outlined.Edit, onEdit)
                        ViewerAction("Delete", Icons.Outlined.Delete, onDelete, onBounds = onDeleteTargetBounds, pulse = pulse)
                        ViewerAction("More", Icons.Outlined.MoreVert, onMore)
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, onBounds: (Rect?) -> Unit = {}, pulse: com.mygallery.offline.ui.TargetPulse? = null) {
    val isTarget = label == "Delete" || label == "Restore"
    DisposableEffect(label) { onDispose { if (isTarget) onBounds(null) } }
    Column(Modifier.clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp).onGloballyPositioned {
        if (isTarget) onBounds(it.boundsInRoot())
    }, horizontalAlignment = Alignment.CenterHorizontally) {
        val tint = if (pulse != null && label == "Delete") androidx.compose.ui.graphics.lerp(Color.White, Color(0xFFE5484D), pulse.flash) else Color.White
        Icon(icon, label, tint = tint, modifier = Modifier.size(25.dp).graphicsLayer {
            if (pulse != null && isTarget) { scaleX = pulse.scale; scaleY = pulse.scale; rotationZ = pulse.rotation }
        })
        Text(label, color = Color.White, fontSize = 13.sp)
    }
}

private data class ImageMetadata(val focalLength: String, val histogram: List<IntArray>)

private fun loadImageMetadata(path: String): ImageMetadata {
    val focal = runCatching {
        val millimeters = ExifInterface(path).getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, 0)
        if (millimeters > 0) "${"%.2f".format(Locale.ROOT, millimeters.toFloat())} mm" else "0.00 mm"
    }.getOrDefault("0.00 mm")
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val maxDimension = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
    val sampleSize = (maxDimension / 128).coerceAtLeast(1)
    val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sampleSize })
        ?: return ImageMetadata(focal, emptyList())
    return try {
        val bins = List(4) { IntArray(32) }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        pixels.forEach { pixel ->
            val channels = intArrayOf(android.graphics.Color.blue(pixel), android.graphics.Color.green(pixel), android.graphics.Color.red(pixel))
            channels.forEachIndexed { index, value -> bins[index][value * 32 / 256]++ }
            val luminance = (android.graphics.Color.red(pixel) * .299f + android.graphics.Color.green(pixel) * .587f + android.graphics.Color.blue(pixel) * .114f).toInt().coerceIn(0,255)
            bins[3][luminance * 32 / 256]++
        }
        ImageMetadata(focal, bins)
    } finally { bitmap.recycle() }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, modifier = Modifier.width(70.dp), color = Color.LightGray, fontSize = 14.sp)
        Text(value, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun groupPhotos(items: List<PhotoItem>, columns: Int): List<PhotoGroup> {
    val locale = Locale.getDefault()
    val today = LocalDate.now()
    fun key(item: PhotoItem): String {
        val date = Instant.ofEpochMilli(item.dateTakenMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        return when {
            columns >= 8 -> date.year.toString()
            columns >= 6 -> if (date.year == today.year) date.format(DateTimeFormatter.ofPattern("MMMM", locale)) else date.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale))
            else -> when (date) {
                today -> "Today"
                today.minusDays(1) -> "Yesterday"
                else -> date.format(DateTimeFormatter.ofPattern("EEE d MMMM", locale))
            }
        }
    }
    return items.sortedByDescending { it.dateTakenMillis }.groupBy(::key).map { (title, photos) -> PhotoGroup(title, photos) }
}

private fun sheetTitle(sheet: String): String = when (sheet) {
    "sort" -> "Sort albums"
    "photo_more", "album_more", "viewer_more" -> "More"
    "details" -> "Details"
    "move", "move_method" -> "Move/Copy"
    "create" -> "Create"
    "skipped" -> "Skipped folders"
    else -> ""
}

private fun sharePhotos(context: android.content.Context, photos: List<PhotoItem>) {
    if (photos.isEmpty()) return
    runCatching {
        val uris = photos.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(it.path)) }
        val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).apply { type = "image/*"; putExtra(Intent.EXTRA_STREAM, uris.first()) }
        else Intent(Intent.ACTION_SEND_MULTIPLE).apply { type = "image/*"; putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris)) }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Share photos"))
    }.onFailure { Toast.makeText(context, it.message ?: "Could not share photos", Toast.LENGTH_SHORT).show() }
}

private fun setWallpaper(context: android.content.Context, item: PhotoItem?) {
    if (item == null) return
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(item.path))
        val intent = Intent(Intent.ACTION_ATTACH_DATA).apply { setDataAndType(uri, "image/jpeg"); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        context.startActivity(Intent.createChooser(intent, "Set as wallpaper"))
    }.onFailure { Toast.makeText(context, it.message ?: "Wallpaper options unavailable", Toast.LENGTH_SHORT).show() }
}

private fun editPhoto(context: android.content.Context, item: PhotoItem?) {
    if (item == null) return
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(item.path))
        val intent = Intent(Intent.ACTION_EDIT).apply { setDataAndType(uri, "image/*"); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        context.startActivity(Intent.createChooser(intent, "Edit photo"))
    }.onFailure { Toast.makeText(context, "No photo editor is available", Toast.LENGTH_SHORT).show() }
}

private fun openLens(context: android.content.Context, item: PhotoItem?, toast: (String) -> Unit) {
    if (item == null) return
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(item.path))
        val intent = Intent(Intent.ACTION_SEND).apply { type = "image/*"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); setPackage("com.google.android.googlequicksearchbox") }
        context.startActivity(intent)
    }.onFailure { toast("Google Lens isn’t installed") }
}

private fun moveSelected(repository: GalleryRepository, ids: Set<String>, visible: List<PhotoItem>, destination: AlbumEntry?, copy: Boolean, scope: kotlinx.coroutines.CoroutineScope, toast: (String) -> Unit, refresh: () -> Unit, clear: () -> Unit) {
    if (destination == null) return
    val photos = visible.filter { it.id in ids }
    scope.launch {
        runCatching { repository.moveOrCopyPhotos(photos, destination.path, copy) }
            .onSuccess { clear(); refresh(); toast(if (copy) "Copied to ${destination.name}" else "Moved to ${destination.name}") }
            .onFailure { if (it is CancellationException) throw it; toast(it.message ?: "Could not move photos") }
    }
}
