@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.mygallery.offline

import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import com.mygallery.offline.ui.SheetHeader
import androidx.compose.ui.layout.onSizeChanged
import com.mygallery.offline.ui.DialogButton
import com.mygallery.offline.ui.WarningDialog
import com.mygallery.offline.ui.glassBackdrop
import com.mygallery.offline.ui.glassSource
import com.mygallery.offline.ui.rememberGlassSource
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import com.mygallery.offline.ui.SheetGroup
import com.mygallery.offline.ui.SheetHandle
import com.mygallery.offline.ui.SheetInfo
import com.mygallery.offline.ui.SheetRow
import com.mygallery.offline.ui.SheetShape
import com.mygallery.offline.ui.fadeTop
import com.mygallery.offline.ui.trackDrag
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.focus.focusRequester
import android.Manifest
import com.mygallery.offline.ui.PhotoEditorActivity
import com.mygallery.offline.ui.WallpaperActivity
import com.mygallery.offline.ui.CleanupScreen
import com.mygallery.offline.data.CleanupKind
import com.mygallery.offline.data.CleanupStore
import android.content.Intent
import com.mygallery.offline.ui.SearchAlbumIcon
import com.mygallery.offline.ui.SearchChevronIcon
import com.mygallery.offline.ui.SearchClearIcon
import com.mygallery.offline.ui.SearchFileIcon
import com.mygallery.offline.ui.SearchLensIcon
import com.mygallery.offline.ui.TextScanIcon
import com.mygallery.offline.ui.TextOverlay
import com.mygallery.offline.ui.TextSelection
import com.mygallery.offline.data.OcrPage
import com.mygallery.offline.data.OcrStore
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.ui.draw.blur
import com.mygallery.offline.ui.PeekOverlay
import com.mygallery.offline.ui.BlurredAlertDialog
import com.mygallery.offline.ui.dialogBlur
import com.mygallery.offline.ui.PeekState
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
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.animation.core.calculateTargetValue
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoAlbum as AlbumsTabIcon
import androidx.compose.material.icons.outlined.Image as PhotosTabIcon
import androidx.compose.material.icons.outlined.PlayArrow as PlayArrowOutline
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.ScreenLockRotation
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import com.mygallery.offline.data.MediaImport
import com.mygallery.offline.data.BackupArchive
import com.mygallery.offline.data.BackupAuto
import com.mygallery.offline.data.BackupFolder
import com.mygallery.offline.data.BackupItem
import com.mygallery.offline.data.BackupIssue
import com.mygallery.offline.data.BackupIssues
import com.mygallery.offline.data.BackupSync
import com.mygallery.offline.data.LinkedBackup
import com.mygallery.offline.data.PresentFile
import com.mygallery.offline.ui.SyncFlow
import com.mygallery.offline.ui.IssuesScreen
import com.mygallery.offline.ui.ManageBackup
import com.mygallery.offline.ui.BackupColors
import com.mygallery.offline.ui.BackupDraft
import com.mygallery.offline.ui.BackupProgress
import com.mygallery.offline.ui.BackupSetupScreen
import com.mygallery.offline.ui.FolderPicker
import com.mygallery.offline.ui.RestoreFlow
import com.mygallery.offline.ui.SlideUp
import kotlinx.coroutines.ensureActive
import com.mygallery.offline.data.ShareProvider
import com.mygallery.offline.data.ShareMoreProvider
import com.mygallery.offline.data.VideoDurations
import kotlinx.coroutines.async
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
import com.mygallery.offline.data.isVideo
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import com.mygallery.offline.data.isHighRes
import com.mygallery.offline.data.BinPurgeWorker
import com.mygallery.offline.ui.BrandSplash
import com.mygallery.offline.ui.VideoTimeline
import com.mygallery.offline.ui.VideoState
import com.mygallery.offline.ui.SvpIcon
import com.mygallery.offline.ui.VideoPlayerScreen
import com.mygallery.offline.ui.BackChevron
import com.mygallery.offline.ui.rubber
import com.mygallery.offline.ui.rememberElastic
import com.mygallery.offline.ui.elastic
import com.mygallery.offline.ui.Elastic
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

private enum class Page { PHOTOS, ALBUMS, ALBUM, OTHER_ALBUMS, SETTINGS, BIN, MOVE_COPY, ICON_PICK, SEARCH, CLEANUP }
private const val EXTRA_ALBUM_PATH = "mygallery.album_path"
/** Set when an album is opened from a .mzs with several folders, so the header can switch between them. */
internal const val EXTRA_BACKUP_PATH = "mygallery.backup_path"

/** Opens the gallery on an album; [fresh] rebuilds it so newly added files and dates are read. */
internal fun albumIntent(context: android.content.Context, path: String?, fresh: Boolean): Intent =
    Intent(context, MainActivity::class.java).apply {
        if (path != null) putExtra(EXTRA_ALBUM_PATH, path)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(if (fresh) Intent.FLAG_ACTIVITY_CLEAR_TASK else Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
private data class ShortcutDraft(val entry: AlbumEntry, val label: String, val icon: PhotoItem?)

/** Album a home screen shortcut asked to open; consumed by GalleryApp once the album list is known. */
private object ShortcutRoute {
    var albumPath by mutableStateOf<String?>(null)
    var backupPath: String? = null
}
private data class PhotoGroup(val title: String, val photos: List<PhotoItem>, val source: String? = null, val key: String = title)

private class GlideSelection {
    var anchor = -1
    var base: Set<String> = emptySet()
    val applied = HashSet<String>()
    var hitId = ""
    var startRect = Rect.Zero
    var startPointer = Offset.Zero
    var startMs = 0L
    var ready = false
    var moved = false
    var shift = Offset.Zero
}
private data class AlbumEntry(val id: String, val name: String, val path: String, val photos: List<PhotoItem>, val other: Boolean = false, val mosaicAlbums: List<AlbumEntry> = emptyList(), val mosaicAlbumCount: Int = 0, val folders: List<String> = listOf(path))

/** True when a saved path, id or name refers to this album or to any folder merged into it. */
private fun AlbumEntry.matchesKey(key: String): Boolean =
    key == id || key.equals(name, true) || folders.any { it.equals(key, true) || File(it).name.equals(key, true) }

/** Folders that apps scatter across storage are shown as one album. Null for ordinary folders. */
internal fun coreAlbumName(path: String): String? {
    val folder = File(path).name.lowercase(Locale.ROOT)
    val full = path.lowercase(Locale.ROOT) + "/"
    val mediaArea = listOf("/dcim/", "/pictures/", "/movies/", "/download/", "/android/media/").any { it in full }
    return when {
        "whatsapp business" in full || "com.whatsapp.w4b" in full -> "WhatsApp Business"
        folder.startsWith("whatsapp") || "/whatsapp/media/" in full -> "WhatsApp"
        folder == "camera" -> "Camera"
        folder in setOf("screenshots", "screenshot") -> "Screenshots"
        folder in setOf("screenrecorder", "screenrecords", "screenrecordings", "screen recordings", "screen_recordings") -> "Screen Recordings"
        folder == "instagram" -> "Instagram"
        folder == "twitter" || (folder == "x" && mediaArea) -> "Twitter"
        folder == "reddit" -> "Reddit"
        folder in setOf("telegram", "telegram images", "telegram video") -> "Telegram"
        folder == "snapchat" -> "Snapchat"
        folder == "facebook" -> "Facebook"
        folder in setOf("download", "downloads") -> "Download"
        else -> null
    }
}

/** Where new items go and what stands for a merged album: DCIM first, then Pictures. */
private fun folderRank(path: String): Int = if (path.contains("/DCIM/", true)) 0 else if (path.contains("/Pictures/", true)) 1 else 2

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
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) BackupAuto.soon(applicationContext)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // in the background: give the image cache back so the system has less reason to stop the app
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) coil.Coil.imageLoader(this).memoryCache?.clear()
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(this).memoryCache { coil.memory.MemoryCache.Builder(this).maxSizePercent(0.15).build() }.components {
                if (android.os.Build.VERSION.SDK_INT >= 28) add(coil.decode.ImageDecoderDecoder.Factory()) else add(coil.decode.GifDecoder.Factory())
            }.build(),
        )
        // a rebuilt screen must not follow the launch shortcut again
        if (savedInstanceState == null) {
            ShortcutRoute.backupPath = intent?.getStringExtra(EXTRA_BACKUP_PATH)
            ShortcutRoute.albumPath = intent?.getStringExtra(EXTRA_ALBUM_PATH)
        }
        addOnNewIntentListener {
            ShortcutRoute.backupPath = it.getStringExtra(EXTRA_BACKUP_PATH)
            ShortcutRoute.albumPath = it.getStringExtra(EXTRA_ALBUM_PATH)
        }
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent { GalleryApp() }
    }
}

private class KeptScreen(
    val photos: List<PhotoItem>, val dates: Map<String, Long>, val bin: List<PhotoItem>, val binOrigin: Page,
    val viewer: List<PhotoItem>, val index: Int, val originId: String?,
)

/** Holds what is on screen across a rebuild of the activity; in memory only. */
private object RebuildKeeper {
    private var kept: KeptScreen? = null
    fun put(screen: KeptScreen) { kept = screen }
    fun take(): KeptScreen? = kept.also { kept = null }
}

@Composable
private fun GalleryApp() {
    val kept = remember { RebuildKeeper.take() }
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val repository = remember { GalleryRepository(context) }
    val prefRepository = remember { GalleryPreferencesRepository(context) }
    val prefs by prefRepository.preferences.collectAsState(initial = GalleryPrefs())
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val statusInsetCurrent = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val screenCfg = androidx.compose.ui.platform.LocalConfiguration.current
    // the viewer hides the status bar; keep the list layout steady underneath it
    var statusInsetStable by remember(screenCfg.orientation, screenCfg.screenHeightDp) { mutableStateOf(statusInsetCurrent) }
    if (statusInsetCurrent > statusInsetStable) statusInsetStable = statusInsetCurrent
    val statusInset = statusInsetStable
    val rootCollapsedHeader = statusInset + 64.dp

    var splash by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var rawPhotos by remember { mutableStateOf<List<PhotoItem>>(kept?.photos ?: emptyList()) }
    var metaOverrides by remember { mutableStateOf<Map<String, Long>>(kept?.dates ?: emptyMap()) }
    LaunchedEffect(Unit) { metaOverrides = withContext(Dispatchers.IO) { com.mygallery.offline.data.MetaDateStore.load(context) } }
    // the date everything is grouped and sorted by: the picture's own taken date, or the file's date
    val photos = remember(rawPhotos, prefs.useMetaDate, metaOverrides) {
        rawPhotos.map { p ->
            val date = if (prefs.useMetaDate) (metaOverrides[p.path] ?: p.metaDateMillis.takeIf { it > 0L } ?: p.modifiedAtMillis) else p.modifiedAtMillis
            if (date == p.dateTakenMillis) p else p.copy(dateTakenMillis = date)
        }.sortedByDescending { it.dateTakenMillis }
    }
    val ocrContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(photos) { OcrStore.sync(ocrContext, photos) }
    var binPhotos by remember { mutableStateOf<List<PhotoItem>>(kept?.bin ?: emptyList()) }
    var skipped by remember { mutableStateOf<List<com.mygallery.offline.data.SkippedFolder>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var scannedOnce by remember { mutableStateOf(false) }
    var storageError by remember { mutableStateOf<String?>(null) }
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Page.PHOTOS) }
    LaunchedEffect(Unit) { if (page == Page.MOVE_COPY || page == Page.ICON_PICK) page = Page.ALBUMS }
    var settingsOrigin by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Page.PHOTOS) }
    fun openSettings() { settingsOrigin = page; page = Page.SETTINGS }
    var allRecent by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val photoElastic = rememberElastic()
    val albumElastic = rememberElastic()
    val rootPagerState = rememberPagerState(initialPage = if (page == Page.ALBUMS) 1 else 0, pageCount = { 2 })
    val photoScroll = remember { mutableFloatStateOf(0f) }
    val albumScroll = remember { mutableFloatStateOf(0f) }
    val photoGridState = rememberLazyGridState()
    val albumListState = rememberLazyListState()
    val syncDensity = LocalDensity.current
    var albumPath by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var albumTitle by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var albumParentOther by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val albumOpen = page == Page.ALBUM || (page == Page.SETTINGS && settingsOrigin == Page.ALBUM)
    val albumGridState = remember(albumPath, !albumOpen) { androidx.compose.foundation.lazy.grid.LazyGridState() }
    val otherOpen = page == Page.OTHER_ALBUMS || (page == Page.SETTINGS && settingsOrigin == Page.OTHER_ALBUMS)
    val otherListState = remember(!otherOpen) { androidx.compose.foundation.lazy.LazyListState() }
    val binGridState = remember { androidx.compose.foundation.lazy.grid.LazyGridState() }
    var binOrigin by remember { mutableStateOf(kept?.binOrigin ?: Page.ALBUMS) }
    val selectedPhotos = remember { SnapshotSelectionSet<String>() }
    val selectedAlbums = remember { SnapshotSelectionSet<String>() }
    val measuredTileBounds = remember { mutableMapOf<String, Rect>() }
    var viewerItems by remember { mutableStateOf<List<PhotoItem>>(kept?.viewer ?: emptyList()) }
    var viewerIndex by remember { mutableIntStateOf(kept?.index ?: 0) }
    val pickContext = LocalContext.current
    // opened by another app to choose a file: a tap returns the photo instead of opening it
    LaunchedEffect(viewerItems) {
        val activity = pickContext as? android.app.Activity ?: return@LaunchedEffect
        val request = activity.intent ?: return@LaunchedEffect
        if (request.action != Intent.ACTION_GET_CONTENT && request.action != Intent.ACTION_PICK) return@LaunchedEffect
        val item = viewerItems.getOrNull(viewerIndex) ?: return@LaunchedEffect
        val uri = ShareProvider.uriFor(activity, File(item.path))
        val mime = activity.contentResolver.getType(uri).orEmpty()
        val wanted = request.type.orEmpty()
        if ((wanted.contains("image") && !mime.startsWith("image")) || (wanted.contains("video") && !mime.startsWith("video"))) {
            Toast.makeText(activity, "That app can't take this file type", Toast.LENGTH_SHORT).show()
            viewerItems = emptyList()
            return@LaunchedEffect
        }
        activity.setResult(android.app.Activity.RESULT_OK, Intent().setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        activity.finish()
    }
    var reveal by remember { mutableStateOf<RevealRequest?>(null) }
    var viewerOriginId by remember { mutableStateOf<String?>(kept?.originId) }
    var viewerOriginTop by remember { mutableFloatStateOf(Float.NaN) }
    var viewerCurrentId by remember { mutableStateOf<String?>(null) }
    var revealScreen by remember { mutableStateOf(albumOpen to albumPath) }
    if (revealScreen != (albumOpen to albumPath)) {
        revealScreen = albumOpen to albumPath
        reveal = null
    }
    // All Photos: two swipeable pages, each with its own scroll position and tile positions
    var allVisit by remember { mutableIntStateOf(0) }
    val allPagerState = remember(allVisit) { androidx.compose.foundation.pager.PagerState(currentPage = if (allRecent) 1 else 0) { 2 } }
    val allGridState = remember(allVisit) { androidx.compose.foundation.lazy.grid.LazyGridState() }
    val recentGridState = remember(allVisit) { androidx.compose.foundation.lazy.grid.LazyGridState() }
    val allBounds = remember { List(2) { mutableMapOf<String, Rect>() } }
    fun shownBounds(): MutableMap<String, Rect> = if (page == Page.ALBUM && albumPath == "__ALL__") allBounds[allPagerState.currentPage] else measuredTileBounds
    LaunchedEffect(allPagerState) {
        androidx.compose.runtime.snapshotFlow { allPagerState.currentPage }.collect { current ->
            val wanted = current == 1
            if (wanted != allRecent) { allRecent = wanted; selectedPhotos.clear(); reveal = null }
        }
    }
    var albumFromRecent by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(page) { if (page == Page.PHOTOS || page == Page.ALBUMS) albumFromRecent = false }
    fun backToRecent() { albumFromRecent = false; reveal = null; albumPath = "__ALL__"; albumTitle = "All" }
    LaunchedEffect(viewerItems, viewerIndex) { viewerItems.getOrNull(viewerIndex)?.id?.let { viewerCurrentId = it } }
    val viewerActive = viewerItems.isNotEmpty() && page != Page.MOVE_COPY
    // the whole app stays upright; only the viewer may follow the device's rotation
    LaunchedEffect(viewerActive) {
        (context as? android.app.Activity)?.requestedOrientation =
            if (viewerActive) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
    LaunchedEffect(viewerItems.isNotEmpty()) {
        if (viewerItems.isNotEmpty()) {
            val first = viewerItems.getOrNull(viewerIndex)
            viewerOriginId = first?.id
            viewerOriginTop = first?.let { shownBounds()[it.id]?.top } ?: Float.NaN
        } else {
            val id = viewerCurrentId
            if (id != null && id != viewerOriginId && !viewerOriginTop.isNaN()) reveal = RevealRequest(id, viewerOriginTop, System.nanoTime())
        }
    }
    var viewerPhotoBounds by remember { mutableStateOf<Rect?>(null) }
    var deleteTargetBounds by remember { mutableStateOf<Rect?>(null) }
    var restoreTargetBounds by remember { mutableStateOf<Rect?>(null) }
    var hiddenPhotoIds by remember { mutableStateOf(emptySet<String>()) }
    var animationJobs by remember { mutableStateOf(emptyList<GalleryAnimation>()) }
    val targetPulse = remember { com.mygallery.offline.ui.TargetPulse() }
    var animationFirstFrame by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    var viewerInfo by remember { mutableStateOf(false) }
    var viewerZoom by remember { mutableFloatStateOf(1f) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var batchItems by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var selectMode by remember { mutableStateOf(false) }
    var glideArmed by remember { mutableStateOf(false) }
    val peek = remember { PeekState() }
    fun startSelect() { selectedPhotos.clear(); selectedAlbums.clear(); selectMode = true; glideArmed = true }
    LaunchedEffect(selectedPhotos.size) { if (selectedPhotos.size > 0) glideArmed = false }
    var dialog by remember { mutableStateOf<String?>(null) }
    var textInput by remember { mutableStateOf("") }
    var pendingDestination by remember { mutableStateOf<AlbumEntry?>(null) }
    var shortcutDraft by remember { mutableStateOf<ShortcutDraft?>(null) }
    var backupDraft by remember { mutableStateOf<BackupDraft?>(null) }
    var backupAlbums by remember { mutableStateOf<List<AlbumEntry>>(emptyList()) }
    var backupProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var backupJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var restoring by remember { mutableStateOf(false) }
    var syncTargets by remember { mutableStateOf<List<LinkedBackup>>(emptyList()) }
    var manageRequest by remember { mutableStateOf<com.mygallery.offline.ui.ManageRequest?>(null) }
    // for the sheets opened from More on albums
    var sheetBackups by remember { mutableStateOf<List<LinkedBackup>>(emptyList()) }
    var sheetBackup by remember { mutableStateOf<LinkedBackup?>(null) }
    var manageDirs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var stopAfterSync by remember { mutableStateOf<Pair<java.io.File, Set<String>>?>(null) }
    var startNewBackup by remember { mutableStateOf<() -> Unit>({}) }
    var confirmForever by remember { mutableStateOf<Pair<Int, () -> Unit>?>(null) }
    var issues by remember { mutableStateOf<List<BackupIssue>>(emptyList()) }
    var issueBusy by remember { mutableStateOf(false) }
    var issueTick by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        onDispose {
            if (activity != null && !activity.isFinishing) {
                RebuildKeeper.put(KeptScreen(rawPhotos, metaOverrides, binPhotos, binOrigin, viewerItems, viewerIndex, viewerOriginId))
            }
        }
    }
    var showIssues by remember { mutableStateOf(false) }
    var syncQueue by remember { mutableStateOf<List<LinkedBackup>>(emptyList()) }
    // ask about anything automatic sync had to leave for the user
    LaunchedEffect(photos.isNotEmpty()) {
        if (photos.isEmpty()) return@LaunchedEffect
        kotlinx.coroutines.delay(1500)
        val due = withContext(Dispatchers.IO) { BackupAuto.due(context) }
        if (due != null && syncTargets.isEmpty()) syncTargets = listOf(due)
    }
    var moveSources by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var moveReturnPage by remember { mutableStateOf(Page.PHOTOS) }
    var moveFromViewer by remember { mutableStateOf(false) }
    var sortChoice by remember { mutableStateOf(GalleryAlbumSortIds.MANUAL) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    val selectionMode = (selectMode || selectedPhotos.isNotEmpty() || selectedAlbums.isNotEmpty()) && page != Page.ICON_PICK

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

    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { refreshTick++ }
        }
        context.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        context.contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (splash) delay(900)
        splash = false
        BinPurgeWorker.schedule(context)
        BackupAuto.schedule(context)
    }
    // changes made or seen while the app is open reach the back-ups without waiting for Android
    LaunchedEffect(photos, metaOverrides, scannedOnce) {
        if (scannedOnce) BackupAuto.nudge(context)
    }
    LaunchedEffect(Unit) {
        // show the previous scan straight away; the real scan below replaces it silently
        if (rawPhotos.isEmpty()) {
            val cached = repository.cachedPhotos()
            if (rawPhotos.isEmpty() && cached.isNotEmpty()) rawPhotos = cached
        }
    }
    LaunchedEffect(photos) {
        // thumbnails are only built while the app is on screen
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
        withContext(Dispatchers.IO) {
            val oldPriority = android.os.Process.getThreadPriority(android.os.Process.myTid())
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            try {
                for (item in photos) {
                    com.mygallery.offline.data.ThumbnailCache.generate(context, item)
                    kotlinx.coroutines.yield()
                }
            } finally {
                android.os.Process.setThreadPriority(oldPriority)
            }
        }
        }
    }
    LaunchedEffect(resumeTick, refreshTick, permissionRefresh) {
        if (repository.storageAccess() != com.mygallery.offline.data.StorageAccess.NONE) {
            loading = true
            storageError = null
            try {
                val newPhotos = repository.scanPhotos()
                val newBin = repository.scanBin()
                if (newPhotos != rawPhotos) rawPhotos = newPhotos
                if (newBin != binPhotos) binPhotos = newBin
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SecurityException) {
                rawPhotos = emptyList()
                binPhotos = emptyList()
                skipped = emptyList()
                permissionRefresh++
            } catch (_: Exception) {
                storageError = "Couldn’t load photos. Try again."
            } finally {
                loading = false
                scannedOnce = true
            }
        }
    }

    val dark = when (prefs.theme) {
        GalleryTheme.DARK -> true
        GalleryTheme.LIGHT -> false
        GalleryTheme.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    val textColor = if (dark) DarkText else LightText
    val muted = if (dark) DarkMuted else LightMuted
    // optional: take the accent colours from the wallpaper (Android 12+), the grays stay the app's own
    val dynamicScheme = remember(dark, prefs.dynamicColors, resumeTick) {
        if (android.os.Build.VERSION.SDK_INT >= 31 && prefs.dynamicColors) {
            if (dark) androidx.compose.material3.dynamicDarkColorScheme(context) else androidx.compose.material3.dynamicLightColorScheme(context)
        } else null
    }
    // every theme background carries a slight tint of the second accent
    val second = dynamicScheme?.secondary ?: if (dark) Color(0xFFBEC6DC) else Color(0xFF565E71)
    val tint = second.copy(alpha = if (dark) .11f else .08f)
    val bg = tint.compositeOver(if (dark) DarkBg else LightBg)
    val surfaceColor = tint.compositeOver(if (dark) DarkSurface else LightSurface)
    val accent = dynamicScheme?.primary ?: if (dark) DarkBlue else LightBlue
    SideEffect {
        activity?.window?.let { window ->
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = !dark && viewerItems.isEmpty()
            WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightNavigationBars = !dark && viewerItems.isEmpty()
        }
    }
    val line = if (dark) DarkLine else LightLine
    // Material hands this down as a whole: a new object, even with equal colours, redraws every screen
    val scheme = remember(dark, dynamicScheme, bg, surfaceColor, textColor, muted, accent, second) {
        val baseScheme = if (dark) darkColorScheme(
            primary = accent, onPrimary = Color.Black, background = bg, onBackground = textColor,
            surface = surfaceColor, onSurface = textColor, surfaceVariant = surfaceColor,
            onSurfaceVariant = muted, error = Danger,
        ) else lightColorScheme(
            primary = accent, onPrimary = Color.White, background = bg, onBackground = textColor,
            surface = surfaceColor, onSurface = textColor, surfaceVariant = surfaceColor,
            onSurfaceVariant = muted, error = Color(0xFFD93025),
        )
        dynamicScheme?.copy(
            background = bg, onBackground = textColor, surface = surfaceColor, onSurface = textColor,
            surfaceVariant = surfaceColor, onSurfaceVariant = muted,
        ) ?: baseScheme.copy(
            secondary = second,
            onSecondary = if (dark) Color(0xFF283041) else Color.White,
        )
    }

    var albumEntries by remember { mutableStateOf(emptyList<AlbumEntry>()) }
    LaunchedEffect(photos, prefs.manuallyAddedOtherAlbumNames, prefs.removedOtherAlbumPaths, prefs.albumShowInPhotos) {
        albumEntries = withContext(Dispatchers.Default) {
            photos.groupBy { coreAlbumName(it.albumPath) ?: it.albumPath }.map { (key, list) ->
                val sorted = list.sortedByDescending { it.dateTakenMillis }
                val folders = list.map { it.albumPath }.distinct().sortedWith(compareBy<String> { folderRank(it) }.thenBy { it.lowercase(Locale.ROOT) })
                val path = folders.first()
                val core = coreAlbumName(path)
                val name = core ?: File(path).name.ifBlank { "Photos" }
                val realOther = folders.all { !it.contains("/DCIM/") && !it.contains("/Pictures/") }
                val manualOther = prefs.manuallyAddedOtherAlbumNames.any { saved -> saved.equals(name, true) || folders.any { it.equals(saved, true) || File(it).name.equals(saved, true) } }
                val movedOut = folders.any { it in prefs.removedOtherAlbumPaths }
                val id = if (core == "Camera") GalleryAlbumIds.CAMERA else folders.firstOrNull { it in prefs.albumShowInPhotos } ?: path
                AlbumEntry(id, name, path, sorted, manualOther || (realOther && !movedOut), folders = folders)
            }.sortedBy { it.name.lowercase(Locale.ROOT) }
        }
    }
    val selectedAlbumEntries = albumEntries.filter { it.path in selectedAlbums }
    val routedAlbum = ShortcutRoute.albumPath
    var switchFile by remember { mutableStateOf<java.io.File?>(null) }
    var switchFolders by remember { mutableStateOf<List<Pair<String, String?>>>(emptyList()) }
    LaunchedEffect(switchFile) {
        val file = switchFile
        switchFolders = if (file == null) emptyList()
        else withContext(Dispatchers.IO) { com.mygallery.offline.data.BackupLink.find(context.applicationContext, file)?.folders.orEmpty() }
    }
    LaunchedEffect(page) { if (page == Page.PHOTOS || page == Page.ALBUMS) switchFile = null }
    LaunchedEffect(routedAlbum, albumEntries, scannedOnce) {
        val wanted = routedAlbum ?: return@LaunchedEffect
        val entry = albumEntries.firstOrNull { wanted in it.folders }
        if (entry != null) {
            ShortcutRoute.albumPath = null
            selectedPhotos.clear(); selectedAlbums.clear()
            viewerItems = emptyList(); viewerInfo = false
            albumFromRecent = false
            albumPath = entry.path; albumTitle = entry.name; albumParentOther = entry.other; page = Page.ALBUM
            switchFile = ShortcutRoute.backupPath?.let { java.io.File(it) }
        } else if (scannedOnce) {
            ShortcutRoute.albumPath = null
            Toast.makeText(context, "That album no longer exists", Toast.LENGTH_SHORT).show()
        }
    }
    val albumByPath = remember(albumEntries) { albumEntries.flatMap { entry -> entry.folders.map { it to entry } }.toMap() }
    val photosByAlbum = remember(albumEntries) { albumByPath.mapValues { it.value.photos } }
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
    val recentPhotos = remember(allPhotosSorted) { groupRecent(allPhotosSorted).flatMap { it.photos } }
    LaunchedEffect(allPhotosSorted, prefs.columns) {
        if (allPhotosSorted.isNotEmpty() && GridCache.find(allPhotosSorted, prefs.columns, false) == null) {
            GridCache.put(withContext(Dispatchers.Default) { GridData(allPhotosSorted, prefs.columns, false) })
        }
    }
    val activePhotos = remember(page, albumPath, photosByAlbum, allPhotosSorted, recentPhotos, binPhotos, allRecent) {
        when (page) {
            Page.BIN -> binPhotos
            Page.ALBUM -> if (albumPath == "__ALL__") { if (allRecent) recentPhotos else allPhotosSorted } else photosByAlbum[albumPath].orEmpty()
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
    var dropGlow by remember { mutableIntStateOf(0) }   // 0 none, 1 dragging elsewhere, 2 over this app
    val dropTarget = remember {
        object : DragAndDropTarget {
            override fun onStarted(event: DragAndDropEvent) { dropGlow = 1 }
            override fun onEntered(event: DragAndDropEvent) { dropGlow = 2 }
            override fun onExited(event: DragAndDropEvent) { dropGlow = 1 }
            override fun onEnded(event: DragAndDropEvent) { dropGlow = 0 }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                dropGlow = 0
                val drag = event.toAndroidDragEvent()
                if (drag.localState != null) return false
                val clip = drag.clipData ?: return false
                val uris = (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
                if (uris.isEmpty()) return false
                val permissions = (context as? android.app.Activity)?.requestDragAndDropPermissions(drag)
                scope.launch {
                    try {
                        val saved = withContext(Dispatchers.IO) { MediaImport.save(context.applicationContext, uris) }
                        showToast(MediaImport.message(saved))
                        refreshTick++
                    } finally {
                        permissions?.release()
                    }
                }
                return true
            }
        }
    }
    suspend fun animatePhotoOperation(items: List<PhotoItem>, kind: GalleryAnimationKind, fromViewer: Boolean = false) {
        val targetRect = if (kind == GalleryAnimationKind.RESTORE) restoreTargetBounds else deleteTargetBounds
        if (targetRect == null) {
            android.util.Log.w("GalleryAnimation", "No target bounds for $kind; continuing without animation")
            return
        }
        // every selected tile that is on screen takes part
        val screenHeight = context.resources.displayMetrics.heightPixels * 1.1f
        val chosen: List<Pair<PhotoItem, Rect>> = items.mapNotNull { item ->
            val start = if (fromViewer) viewerPhotoBounds else shownBounds()[item.id]?.takeIf { it.bottom > 0f && it.top < screenHeight }
            start?.let { item to it }
        }.take(100)
        val limit = if (chosen.size > 16) 240 else 384
        // large groups share the same total delay as eight photos
        val gaps = (chosen.size - 1).coerceAtLeast(1)
        val rawJobs: List<GalleryAnimation> = kotlinx.coroutines.coroutineScope {
            chosen.mapIndexed { index, (item, start) ->
                async(Dispatchers.IO) {
                    if (item.isVideo) com.mygallery.offline.data.ThumbnailCache.generate(context, item)
                    val thumb = com.mygallery.offline.data.ThumbnailCache.fileFor(context, item)
                    val sourcePath = if (thumb.length() > 0L) thumb.path else item.path
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(sourcePath, bounds)
                    val bitmap = if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else {
                        var sample = 1
                        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > limit) sample *= 2
                        BitmapFactory.decodeFile(sourcePath, BitmapFactory.Options().apply { inSampleSize = sample })
                    }
                    bitmap?.let {
                        GalleryAnimation(
                            id = "${item.id}:${System.nanoTime()}", photoId = item.id, bitmap = it, start = start,
                            target = targetRect.center, kind = kind, staggerMs = index * minOf(90, 630 / gaps),
                            durationMs = if (kind == GalleryAnimationKind.RESTORE) 950 else if (fromViewer) 1000 else 900,
                            completion = CompletableDeferred(),
                        )
                    }
                }
            }.awaitAll().filterNotNull()
        }
        val density = context.resources.displayMetrics.density
        val jobs = if (kind != GalleryAnimationKind.RESTORE && rawJobs.size >= 2) {
            // several photos: gather into one pile first, then throw the pile away
            val centers = rawJobs.map { it.start.center }
            val pile = Offset(centers.map { it.x }.average().toFloat(), centers.map { it.y }.average().toFloat())
            val pileSize = (rawJobs.map { it.start.width }.average().toFloat() * .95f).coerceIn(64f * density, 150f * density)
            rawJobs.mapIndexed { i, a -> a.copy(staggerMs = 0, gather = pile, pileSize = pileSize, gatherMs = 340, throwDelayMs = i * minOf(45, 315 / (rawJobs.size - 1)), groupIndex = i) }
        } else rawJobs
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
            // the whole batch leaves the grid, so scrolling never reveals photos still waiting
            hiddenPhotoIds = items.map { it.id }.toSet()
            jobs.map { it.completion }.awaitAll()
            completed = true
        } finally {
            if (!completed) hiddenPhotoIds = hiddenPhotoIds - items.map { it.id }.toSet()
            animationJobs = emptyList()
            animationFirstFrame = null
            // Bitmaps are left to the GC: recycling while a draw pass is queued would crash.
        }
    }
    var searchQuery by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var searchOrigin by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Page.PHOTOS) }
    var albumFromSearch by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(page) { if (page == Page.PHOTOS || page == Page.ALBUMS || page == Page.SEARCH) albumFromSearch = false }
    fun clearSelection() { selectedPhotos.clear(); selectedAlbums.clear(); selectMode = false }
    // Remove from / Add back to back-up, from any More menu
    // removing asks first; the second value runs after it is confirmed
    var backupRemoval by remember { mutableStateOf<Pair<Set<String>, () -> Unit>?>(null) }
    fun applyBackupChange(paths: Set<String>, excluded: Boolean) {
        syncQueue = BackupSync.setExcluded(context, paths, excluded)
        syncTargets = syncQueue.take(1)
    }
    fun changeBackup(paths: Set<String>, excluded: Boolean, then: () -> Unit = {}) {
        sheet = null
        if (excluded) backupRemoval = paths to then else applyBackupChange(paths, false)
    }
    fun doRefresh() { refreshTick++ }
    fun commitPhotoMutation(items: List<PhotoItem>, fromBin: Boolean) {
        val ids = items.map { it.id }.toSet()
        if (fromBin) binPhotos = binPhotos.filterNot { it.id in ids } else rawPhotos = rawPhotos.filterNot { it.id in ids }
        hiddenPhotoIds = hiddenPhotoIds - ids
        ids.forEach { selectedPhotos.remove(it) }
        doRefresh()
    }

    var transfer by remember { mutableStateOf<Transfer?>(null) }
    var transferJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun startTransfer(items: List<PhotoItem>, destination: AlbumEntry, copy: Boolean, onDone: () -> Unit) {
        if (items.isEmpty() || transferJob?.isActive == true) return
        transfer = Transfer(copy, 0, items.size, 0L, 0L)
        transferJob = scope.launch {
            try {
                repository.moveOrCopyPhotos(items, destination.path, copy) { done, bytes, total ->
                    transfer = Transfer(copy, done, items.size, bytes, total)
                }
                onDone()
                showToast(if (copy) "Copied to ${destination.name}" else "Moved to ${destination.name}")
            } catch (cancelled: CancellationException) {
                clearSelection()
                showToast(if (copy) "Copy cancelled" else "Move cancelled")
                throw cancelled
            } catch (failure: Exception) {
                showToast(failure.message ?: if (copy) "Could not copy photos" else "Could not move photos")
            } finally {
                transfer = null
                doRefresh()
            }
        }
    }

    val rootActivity = context as? android.app.Activity
    val picking = rootActivity?.intent?.action.let { it == Intent.ACTION_GET_CONTENT || it == Intent.ACTION_PICK }
    BackHandler(enabled = !picking) { rootActivity?.moveTaskToBack(true) }
    BackHandler(enabled = dialog != null || sheet != null || viewerInfo || viewerItems.isNotEmpty() || selectionMode || page !in setOf(Page.PHOTOS, Page.ALBUMS)) {
        when {
            dialog != null -> dialog = null
            sheet != null -> sheet = null
            viewerInfo -> viewerInfo = false
            page == Page.MOVE_COPY -> { page = moveReturnPage; if (moveFromViewer && !selectMode) clearSelection() }
            page == Page.ICON_PICK -> page = Page.ALBUMS
            viewerItems.isNotEmpty() -> { viewerItems = emptyList(); viewerInfo = false; viewerZoom = 1f }
            selectionMode -> clearSelection()
            page == Page.BIN -> { page = binOrigin; clearSelection() }
            page == Page.SEARCH -> page = searchOrigin
            page == Page.CLEANUP -> { if (CleanupStore.open != null) CleanupStore.open = null else page = Page.ALBUMS }
            page == Page.ALBUM && albumFromSearch -> page = Page.SEARCH
            page == Page.ALBUM && albumFromRecent -> backToRecent()
            page == Page.ALBUM && albumParentOther -> { page = Page.OTHER_ALBUMS; albumParentOther = false }
            page == Page.ALBUM -> { page = Page.ALBUMS; albumPath = ""; albumTitle = "" }
            page == Page.OTHER_ALBUMS -> page = Page.ALBUMS
            page == Page.SETTINGS -> page = settingsOrigin
            else -> page = Page.PHOTOS
        }
    }

    peek.onAction = action@{ name ->
        val item = peek.item ?: return@action
        when (name) {
            "More" -> { peek.keep = true; sheet = "peek_more" }
            "Share" -> { peek.close(); sharePhotos(context, listOf(item), around = peek.list) }
            "Edit" -> { peek.close(); editPhoto(context, item) }
            else -> {
                val restoring = name == "Restore"
                val proceed: () -> Unit = {
                viewerPhotoBounds = peek.mediaRect
                if (restoring) restoreTargetBounds = peek.buttonRect(name) else deleteTargetBounds = peek.buttonRect(name)
                peek.clear()
                scope.launch {
                    try {
                        val kind = if (restoring) GalleryAnimationKind.RESTORE else if (item.isTrashed) GalleryAnimationKind.DELETE_FOREVER else GalleryAnimationKind.DELETE
                        animatePhotoOperation(listOf(item), kind, fromViewer = true)
                        if (restoring) repository.restorePhotos(listOf(item.id))
                        else if (item.isTrashed) repository.deleteForever(listOf(item.id))
                        else repository.trashPhotos(listOf(item))
                        commitPhotoMutation(listOf(item), fromBin = item.isTrashed)
                        showToast(if (restoring) "Restored" else if (item.isTrashed) "Deleted forever" else "Moved to Bin")
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { hiddenPhotoIds = hiddenPhotoIds - item.id; showToast(if (restoring) "Could not restore photo" else "Could not delete photo") }
                }
                }
                if (!restoring && item.isTrashed) { peek.clear(); confirmForever = 1 to proceed } else proceed()
            }
        }
    }
    // after More, the preview stays until the menu and anything it opened are gone
    LaunchedEffect(sheet, dialog, peek.keep) { if (peek.keep && sheet == null && dialog == null) peek.close() }

    val glass = rememberGlassSource()
    MaterialTheme(colorScheme = scheme) {
        Box(Modifier.fillMaxSize().glassSource(glass, sheet != null).dialogBlur().dragAndDropTarget(
            shouldStartDragAndDrop = { event ->
                val drag = event.toAndroidDragEvent()
                val types = drag.clipDescription
                // our own drag-out has a local state and is never saved again
                drag.localState == null && types != null && listOf("image/*", "video/*", "text/uri-list", "application/octet-stream").any { types.hasMimeType(it) }
            },
            target = dropTarget,
        )) {
        Surface(Modifier.fillMaxSize().then(if (peek.item != null && !peek.closing) Modifier.blur(18.dp) else Modifier), color = bg) {
            when {
                splash -> BrandSplash()
                repository.storageAccess() == com.mygallery.offline.data.StorageAccess.NONE -> AccessGate(
                    onAllFiles = ::startAccessFlow,
                    onLimited = { readLauncher.launch(readPermission) },
                )
                page == Page.MOVE_COPY -> MoveCopyScreen(
                    entries = albumEntries, dockOrder = prefs.dockOrder, manualOrder = prefs.manualMoreOrder, sortId = prefs.albumSortId, statusInset = statusInset,
                    textColor = textColor, muted = muted, accent = accent, line = line,
                    onBack = { page = moveReturnPage; if (moveFromViewer && !selectMode) clearSelection() },
                    onPick = { entry -> pendingDestination = entry; dialog = "move_method" },
                    onCreateAlbum = { textInput = "New Album"; dialog = "new_album" },
                    allPhotos = allPhotosSorted, overlayOpen = dialog != null || sheet != null,
                )
                else -> Box(Modifier.fillMaxSize().background(bg)) {
                    when (page) {
                        Page.PHOTOS, Page.ALBUMS -> HorizontalPager(
                            state = rootPagerState,
                            flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(rootPagerState, snapAnimationSpec = androidx.compose.animation.core.spring(stiffness = 220f)),
                            modifier = Modifier.fillMaxSize(),
                            beyondViewportPageCount = 1,
                            userScrollEnabled = !selectionMode,
                            key = { it },
                        ) { rootPageIndex ->
                            if (rootPageIndex == 0) PhotoGrid(
                                elastic = photoElastic,
                                showEmpty = scannedOnce,
                                externalState = photoGridState,
                                photos = visiblePhotoList,
                                columns = prefs.columns,
                                selected = selectedPhotos,
                                hiddenIds = hiddenPhotoIds,
                                onTileBounds = { id, bounds -> if (bounds == null) measuredTileBounds.remove(id) else measuredTileBounds[id] = bounds },
                                selectionMode = selectMode || selectedPhotos.isNotEmpty(), peek = peek, canGlide = glideArmed, onEmptyLong = ::startSelect, onEmptyTap = ::clearSelection,
                                topSpacer = statusInset + 64.dp,
                                collapsedHeader = if (selectionMode) null else rootCollapsedHeader, reveal = reveal,
                                bottomSpace = if (selectionMode) 78.dp else 88.dp,
                                muted = muted, textColor = textColor, accent = accent, line = line,
                                onEnlarge = { item -> viewerItems = visiblePhotoList; viewerIndex = visiblePhotoList.indexOfFirst { it.id == item.id }.coerceAtLeast(0); viewerInfo = false },
                                onTap = { item ->
                                    if (selectMode || selectedPhotos.isNotEmpty()) { if (!selectedPhotos.remove(item.id)) selectedPhotos.add(item.id) }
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
                                elastic = albumElastic,
                                allPhotos = allPhotosSorted,
                                externalState = albumListState,
                                onReorder = { dock, more -> scope.launch { prefRepository.setDockOrder(dock); prefRepository.setManualMoreOrder(more) } },
                                onToast = { showToast(it) },
                                entries = albumEntries,
                                dockOrder = prefs.dockOrder,
                                manualOrder = prefs.manualMoreOrder,
                                sortId = prefs.albumSortId,
                                inOtherScreen = false,
                                selected = selectedAlbums,
                                selectedMode = selectedAlbums.isNotEmpty(), onEmptyTap = ::clearSelection,
                                topSpacer = statusInset + 64.dp,
                                collapsedHeader = if (selectionMode) null else rootCollapsedHeader,
                                bg = bg, textColor = textColor, muted = muted, accent = accent, line = line,
                                binCount = binPhotos.size,
                                onOpen = { entry, fromOther ->
                                    if (selectedAlbums.isNotEmpty()) {
                                        if (entry.path.isNotEmpty()) { if (entry.path in selectedAlbums) selectedAlbums.remove(entry.path) else selectedAlbums.add(entry.path) }
                                    } else if (entry.id == GalleryAlbumIds.ALL_PHOTOS) {
                                        allRecent = false; allVisit++; albumPath = "__ALL__"; albumTitle = "All"; albumParentOther = false; page = Page.ALBUM
                                    } else {
                                        albumPath = entry.path; albumTitle = entry.name; albumParentOther = fromOther; page = Page.ALBUM
                                    }
                                },
                                onLong = { entry -> if (entry.id != GalleryAlbumIds.ALL_PHOTOS) { selectedAlbums.add(entry.path); selectedPhotos.clear() } },
                                onOpenOther = { page = Page.OTHER_ALBUMS },
                                onOpenBin = { binOrigin = Page.ALBUMS; page = Page.BIN },
                                onOpenCleanup = { page = Page.CLEANUP },
                                onTapSort = { sheet = "sort" },
                                onScroll = { albumScroll.floatValue = it },
                            )
                        }
                        Page.ALBUM -> if (albumPath == "__ALL__") {
                            HorizontalPager(
                                state = allPagerState,
                                flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(allPagerState, snapAnimationSpec = androidx.compose.animation.core.spring(stiffness = 220f)),
                                modifier = Modifier.fillMaxSize(),
                                userScrollEnabled = !selectionMode,
                                key = { it },
                            ) { tab ->
                                val list = if (tab == 1) recentPhotos else allPhotosSorted
                                PhotoGrid(
                                    showEmpty = scannedOnce, externalState = if (tab == 1) recentGridState else allGridState,
                                    reveal = if (tab == allPagerState.currentPage) reveal else null,
                                    photos = list, columns = prefs.columns, selected = selectedPhotos, recent = tab == 1,
                                    hiddenIds = hiddenPhotoIds,
                                    onTileBounds = { id, bounds -> if (bounds == null) allBounds[tab].remove(id) else allBounds[tab][id] = bounds },
                                    selectionMode = selectMode || selectedPhotos.isNotEmpty(), peek = peek, canGlide = glideArmed, onEmptyLong = ::startSelect, onEmptyTap = ::clearSelection, topSpacer = statusInset + 64.dp,
                                    bottomSpace = if (selectMode || selectedPhotos.isNotEmpty()) 78.dp else 16.dp,
                                    muted = muted, textColor = textColor, accent = accent, line = line,
                                    onEnlarge = { item -> viewerItems = list; viewerIndex = list.indexOfFirst { it.id == item.id }.coerceAtLeast(0); viewerInfo = false },
                                    onTap = { item ->
                                        if (selectMode || selectedPhotos.isNotEmpty()) { if (!selectedPhotos.remove(item.id)) selectedPhotos.add(item.id) }
                                        else { viewerItems = list; viewerIndex = list.indexOfFirst { it.id == item.id }.coerceAtLeast(0); viewerInfo = false }
                                    },
                                    onLong = { item -> selectedPhotos.add(item.id); selectedAlbums.clear() },
                                    onDate = { group -> val allSelected = group.isNotEmpty() && group.all { it.id in selectedPhotos }; group.forEach { if (allSelected) selectedPhotos.remove(it.id) else selectedPhotos.add(it.id) } },
                                    onZoomColumns = { new -> scope.launch { prefRepository.setColumns(new) } }, onScroll = {},
                                    onSource = { group ->
                                        group.photos.firstOrNull()?.let { first ->
                                            reveal = null; albumFromRecent = true; albumParentOther = false
                                            albumPath = first.albumPath; albumTitle = coreAlbumName(first.albumPath) ?: File(first.albumPath).name
                                        }
                                    },
                                )
                            }
                        } else PhotoGrid(
                            showEmpty = scannedOnce, externalState = albumGridState, reveal = reveal,
                            photos = activePhotos, columns = prefs.columns, selected = selectedPhotos,
                            hiddenIds = hiddenPhotoIds,
                            onTileBounds = { id, bounds -> if (bounds == null) measuredTileBounds.remove(id) else measuredTileBounds[id] = bounds },
                            selectionMode = selectMode || selectedPhotos.isNotEmpty(), peek = peek, canGlide = glideArmed, onEmptyLong = ::startSelect, onEmptyTap = ::clearSelection, topSpacer = statusInset + 64.dp,
                            bottomSpace = if (selectMode || selectedPhotos.isNotEmpty()) 78.dp else 16.dp,
                            muted = muted, textColor = textColor, accent = accent, line = line,
                            onEnlarge = { item -> viewerItems = activePhotos; viewerIndex = activePhotos.indexOfFirst { it.id == item.id }.coerceAtLeast(0); viewerInfo = false },
                            onTap = { item ->
                                if (selectMode || selectedPhotos.isNotEmpty()) { if (!selectedPhotos.remove(item.id)) selectedPhotos.add(item.id) }
                                else { viewerItems = activePhotos; viewerIndex = activePhotos.indexOfFirst { it.id == item.id }.coerceAtLeast(0); viewerInfo = false }
                            },
                            onLong = { item -> selectedPhotos.add(item.id); selectedAlbums.clear() },
                            onDate = { group -> val allSelected = group.isNotEmpty() && group.all { it.id in selectedPhotos }; group.forEach { if (allSelected) selectedPhotos.remove(it.id) else selectedPhotos.add(it.id) } },
                            onZoomColumns = { new -> scope.launch { prefRepository.setColumns(new) } }, onScroll = { photoScroll.floatValue = it },
                        )
                        Page.ICON_PICK -> PhotoGrid(
                            showEmpty = scannedOnce,
                            photos = photosByAlbum[shortcutDraft?.entry?.path ?: ""].orEmpty(), columns = prefs.columns, selected = emptySet(),
                            hiddenIds = emptySet(),
                            onTileBounds = { _, _ -> },
                            selectionMode = false, topSpacer = statusInset + 64.dp, bottomSpace = 16.dp,
                            muted = muted, textColor = textColor, accent = accent, line = line,
                            onTap = { item -> shortcutDraft = shortcutDraft?.copy(icon = item); page = Page.ALBUMS },
                            onLong = {}, onDate = {}, onZoomColumns = {}, onScroll = {},
                        )
                        Page.OTHER_ALBUMS -> AlbumListScreen(
                            externalState = otherListState,
                            entries = albumEntries, dockOrder = prefs.dockOrder, manualOrder = prefs.manualMoreOrder,
                            sortId = prefs.albumSortId, inOtherScreen = true, selected = selectedAlbums,
                            selectedMode = selectedAlbums.isNotEmpty(), onEmptyTap = ::clearSelection, topSpacer = statusInset + 64.dp,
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
                            prefs = prefs, skipped = skipped, topInset = statusInset + 64.dp, issueCount = issues.size, onIssues = { showIssues = true }, muted = muted, textColor = textColor, accent = accent, line = line,
                            onTheme = { value -> scope.launch { prefRepository.setTheme(value) } },
                            onDynamicColors = { value -> scope.launch { prefRepository.setDynamicColors(value) } },
                            onMetaDate = { value -> scope.launch { prefRepository.setUseMetaDate(value) } },
                            onColumns = { value -> scope.launch { prefRepository.setColumns(value) } },
                            onBack = { page = settingsOrigin },
                            onSkipped = { sheet = "skipped" },
                            onShowHidden = { value -> scope.launch { prefRepository.setShowHiddenFolders(value) } },
                        )
                        Page.BIN -> PhotoGrid(
                            showEmpty = scannedOnce, externalState = binGridState, reveal = reveal,
                            photos = binPhotos, columns = prefs.columns, selected = selectedPhotos,
                            hiddenIds = hiddenPhotoIds,
                            onTileBounds = { id, bounds -> if (bounds == null) measuredTileBounds.remove(id) else measuredTileBounds[id] = bounds },
                            selectionMode = selectMode || selectedPhotos.isNotEmpty(), peek = peek, canGlide = glideArmed, onEmptyLong = ::startSelect, onEmptyTap = ::clearSelection, topSpacer = statusInset + 64.dp,
                            bottomSpace = if (selectMode || selectedPhotos.isNotEmpty()) 78.dp else 12.dp,
                            muted = muted, textColor = textColor, accent = accent, line = line,
                            onEnlarge = { item -> viewerItems = binPhotos; viewerIndex = binPhotos.indexOfFirst { it.id == item.id }.coerceAtLeast(0); viewerInfo = false },
                            onTap = { item ->
                                if (selectMode || selectedPhotos.isNotEmpty()) { if (!selectedPhotos.remove(item.id)) selectedPhotos.add(item.id) }
                                else { viewerItems = binPhotos; viewerIndex = binPhotos.indexOfFirst { it.id == item.id }.coerceAtLeast(0) }
                            },
                            onLong = { item -> selectedPhotos.add(item.id) },
                            onDate = { group -> val allSelected = group.isNotEmpty() && group.all { it.id in selectedPhotos }; if (allSelected) selectedPhotos.clear() else group.forEach { selectedPhotos.add(it.id) } },
                            onZoomColumns = { new -> scope.launch { prefRepository.setColumns(new) } },
                            onScroll = {},
                        )
                        Page.SEARCH -> SearchScreen(
                            query = searchQuery, onQuery = { searchQuery = it },
                            albums = albumEntries, photos = photos, hiddenIds = hiddenPhotoIds,
                            topInset = statusInset, bg = bg, textColor = textColor, muted = muted, accent = accent,
                            onBack = { page = searchOrigin },
                            backEnabled = viewerItems.isEmpty() && dialog == null && sheet == null,
                            onAlbum = { entry -> albumPath = entry.path; albumTitle = entry.name; albumParentOther = false; albumFromRecent = false; page = Page.ALBUM; albumFromSearch = true },
                            onItem = { results, item -> viewerItems = results; viewerIndex = results.indexOfFirst { it.id == item.id }.coerceAtLeast(0); viewerInfo = false },
                        )
                        Page.CLEANUP -> CleanupScreen(
                            photos = photos.filterNot { it.id in hiddenPhotoIds },
                            topSpacer = statusInset + 64.dp, bg = bg, textColor = textColor, muted = muted, accent = accent,
                            onView = { results, item -> viewerItems = results; viewerIndex = results.indexOfFirst { it.id == item.id }.coerceAtLeast(0); viewerInfo = false },
                            onRemoveFromBackup = { paths, then -> changeBackup(paths, true, then) },
                            onDelete = { items ->
                                scope.launch {
                                    try {
                                        repository.trashPhotos(items)
                                        commitPhotoMutation(items, fromBin = false)
                                        showToast("${items.size} moved to Bin")
                                    } catch (cancelled: CancellationException) { throw cancelled }
                                    catch (failure: Exception) { showToast(failure.message ?: "Could not move items to Bin") }
                                }
                            },
                        )
                        Page.MOVE_COPY -> Unit
                    }

                    if (page in setOf(Page.PHOTOS, Page.ALBUMS) && !selectionMode) Box(Modifier.fillMaxSize()) { RootHeader(
                        selectedTab = if (page == Page.ALBUMS) Page.ALBUMS else Page.PHOTOS,
                        pagerState = rootPagerState, photoScroll = photoScroll, albumScroll = albumScroll, statusInset = statusInset,
                        onPhotos = { if (page == Page.PHOTOS) scope.launch { photoGridState.animateScrollToItem(0) } else scope.launch { rootPagerState.animateScrollToPage(0, animationSpec = tween(450)) } },
                        onAlbums = { if (page == Page.ALBUMS) scope.launch { albumListState.animateScrollToItem(0) } else scope.launch { rootPagerState.animateScrollToPage(1, animationSpec = tween(450)) } },
                        onGrid = { if (page == Page.PHOTOS) startSelect() else sheet = "sort" }, onSort = { sheet = "sort" }, onSettings = { openSettings() },
                        onAdd = { dialog = "add_album" },
                        textColor = textColor, muted = muted, accent = accent, bg = bg,
                        onSearch = { searchOrigin = page; searchQuery = ""; page = Page.SEARCH },
                    )
                    }
                    if (selectionMode) SelectionTopBar(
                        count = if (selectedPhotos.isNotEmpty()) selectedPhotos.size else selectedAlbums.size,
                        allSelected = if (selectedPhotos.isNotEmpty()) photosForPage.isNotEmpty() && selectedPhotos.size >= photosForPage.size && photosForPage.all { it.id in selectedPhotos } else selectedAlbumEntries.isNotEmpty() && albumEntries.filter { it.id != GalleryAlbumIds.ALL_PHOTOS && (page != Page.OTHER_ALBUMS || it.other) }.all { it.path in selectedAlbums },
                        onClear = ::clearSelection, onToggleAll = {
                            if (selectedAlbums.isEmpty()) {
                                val all = photosForPage.map { it.id }.toSet()
                                if (selectedPhotos.containsAll(all)) selectedPhotos.clear() else { selectedPhotos.clear(); selectedPhotos.addAll(all) }
                            } else {
                                val all = albumEntries.filter { it.id != GalleryAlbumIds.ALL_PHOTOS && (page != Page.OTHER_ALBUMS || it.other) }.map { it.path }.toSet()
                                if (selectedAlbums.containsAll(all)) selectedAlbums.clear() else { selectedAlbums.clear(); selectedAlbums.addAll(all) }
                            }
                        }, bg = surfaceColor, textColor = textColor, accent = accent,
                    )
                    if (page == Page.ICON_PICK) SubPageHeader(
                        title = "Pick", showGrid = false, closeIcon = true, textColor = textColor,
                        onBack = { page = Page.ALBUMS }, onGrid = {},
                    )
                    if (page in setOf(Page.ALBUM, Page.OTHER_ALBUMS, Page.SETTINGS, Page.BIN, Page.CLEANUP) && !selectionMode) SubPageHeader(
                        title = when (page) { Page.ALBUM -> albumTitle; Page.OTHER_ALBUMS -> "Other Albums"; Page.SETTINGS -> "Settings"; Page.BIN -> "Bin"; Page.CLEANUP -> when (CleanupStore.open) { CleanupKind.DUPLICATES -> "Duplicates"; CleanupKind.SIMILAR -> "Similar Images"; null -> "Cleanup Suggestions" }; else -> "" },
                        showGrid = page == Page.ALBUM || page == Page.BIN, textColor = textColor,
                        overlay = page == Page.OTHER_ALBUMS || page == Page.ALBUM, onBack = {
                            when (page) {
                                Page.BIN -> page = binOrigin
                                Page.CLEANUP -> if (CleanupStore.open != null) CleanupStore.open = null else page = Page.ALBUMS
                                Page.ALBUM -> if (albumFromSearch) page = Page.SEARCH else if (albumFromRecent) backToRecent() else if (albumParentOther) page = Page.OTHER_ALBUMS else page = Page.ALBUMS
                                Page.OTHER_ALBUMS -> page = Page.ALBUMS
                                Page.SETTINGS -> page = settingsOrigin
                                else -> page = Page.PHOTOS
                            }
                        }, onGrid = { startSelect() },
                        choices = if (page == Page.ALBUM && switchFolders.any { (_, dir) -> dir != null && albumByPath[dir]?.path == albumPath })
                            switchFolders.map { it.first } else emptyList(),
                        onChoice = { index ->
                            val (name, dir) = switchFolders[index]
                            val entry = dir?.let { albumByPath[it] }
                            val file = switchFile
                            if (entry != null) {
                                selectedPhotos.clear()
                                albumPath = entry.path; albumTitle = entry.name; albumParentOther = entry.other
                            } else if (file != null) context.startActivity(
                                Intent(context, com.mygallery.offline.ui.BackupViewActivity::class.java)
                                    .setData(android.net.Uri.fromFile(file))
                                    .putExtra(com.mygallery.offline.ui.BackupViewActivity.EXTRA_FOLDER, name),
                            )
                        },
                    )
                    if (selectionMode) SelectionActionBar(
                        isBin = page == Page.BIN,
                        isAlbumSelection = selectedAlbums.isNotEmpty(),
                        renameEnabled = selectedAlbums.size == 1 && selectedAlbumEntries.singleOrNull()?.folders?.size == 1,
                        textColor = textColor, line = line, pulse = targetPulse,
                        onTargetBounds = { action, bounds ->
                            when (action) {
                                "Delete" -> deleteTargetBounds = bounds
                                "Restore" -> restoreTargetBounds = bounds
                            }
                        },
                        onAction = { action ->
                            when (if (selectedPhotos.isEmpty() && selectedAlbums.isEmpty()) { showToast("Select items first"); "" } else action) {
                                "Share" -> if (selectedAlbums.isNotEmpty()) sharePhotos(context, selectedAlbumEntries.flatMap { it.photos }) else sharePhotos(context, photosForPage.filter { it.id in selectedPhotos }, around = photosForPage)
                                "Move/Copy" -> {
                                    moveSources = photosForPage.filter { it.id in selectedPhotos }
                                    moveReturnPage = page; moveFromViewer = false; page = Page.MOVE_COPY
                                }
                                "Create" -> sheet = "create"
                                "Delete" -> if (page == Page.BIN) {
                                    val items = binPhotos.filter { it.id in selectedPhotos }
                                    if (items.isNotEmpty()) confirmForever = items.size to { scope.launch {
                                    try {
                                        animatePhotoOperation(items, GalleryAnimationKind.DELETE_FOREVER)
                                        repository.deleteForever(items.map { it.id })
                                        commitPhotoMutation(items, fromBin = true)
                                        clearSelection(); showToast("Deleted forever")
                                    } catch (cancelled: CancellationException) { throw cancelled }
                                    catch (failure: Exception) { hiddenPhotoIds = hiddenPhotoIds - items.map { it.id }.toSet(); showToast(failure.message ?: "Delete failed") }
                                    }; Unit }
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
                    if (page == Page.ALBUM && albumPath == "__ALL__" && !selectionMode) AllPhotosTabs(
                        pager = allPagerState, dark = dark,
                        onPick = { index -> clearSelection(); scope.launch { allPagerState.animateScrollToPage(index, animationSpec = tween(450)) } },
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = statusInset + 14.5.dp),
                    )
                    storageError?.let { Text(it, color = Danger, modifier = Modifier.align(Alignment.Center).padding(24.dp)) }
                    if (toastMessage != null) Text(toastMessage!!, color = textColor, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp).clip(RoundedCornerShape(30.dp)).background(Color(0xFF333333)).padding(horizontal = 16.dp, vertical = 9.dp))
                }
            }
        }

        if (viewerItems.isNotEmpty() && page != Page.MOVE_COPY && !splash) ViewerScreen(
                    photos = viewerItems, index = viewerIndex.coerceIn(0, viewerItems.lastIndex),
                    showInfo = viewerInfo, zoom = viewerZoom,
                    hidden = viewerItems.getOrNull(viewerIndex)?.id in hiddenPhotoIds,
                    onBack = { viewerItems = emptyList(); viewerInfo = false; viewerZoom = 1f },
                    onOpenShot = { path, w, h ->
                        val file = File(path)
                        val shotItem = PhotoItem(
                            id = path, path = path, displayName = file.nameWithoutExtension, album = "MyGallery",
                            albumPath = file.parent.orEmpty(), dateTakenMillis = file.lastModified(), sizeBytes = file.length(),
                            width = w, height = h, modifiedAtMillis = file.lastModified(),
                        )
                        val at = viewerIndex.coerceIn(0, viewerItems.size)
                        viewerItems = viewerItems.take(at) + shotItem + viewerItems.drop(at)
                        viewerIndex = at
                        doRefresh()
                    },
                    onIndex = { viewerIndex = it; viewerZoom = 1f; viewerInfo = false },
                    onZoom = { viewerZoom = it }, onInfo = { viewerInfo = !viewerInfo },
                    onDelete = {
                        val item = viewerItems.getOrNull(viewerIndex)
                        val proceed: () -> Unit = { if (item != null) scope.launch {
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
                        }
                        if (item?.isTrashed == true) { confirmForever = 1 to proceed } else { proceed() }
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
                    onSetMetaDate = { target, millis ->
                        scope.launch {
                            withContext(Dispatchers.IO) { com.mygallery.offline.data.MetaDateStore.set(context, target.path, millis) }
                            metaOverrides = metaOverrides + (target.path to millis)
                            viewerItems = viewerItems.map { if (it.id == target.id) it.copy(metaDateMillis = millis, dateTakenMillis = if (prefs.useMetaDate) millis else it.dateTakenMillis) else it }
                            showToast("Date updated")
                        }
                    },
                    onMore = { sheet = "viewer_more" }, onShare = { sharePhotos(context, listOfNotNull(viewerItems.getOrNull(viewerIndex)), around = viewerItems) },
                    onEdit = { editPhoto(context, viewerItems.getOrNull(viewerIndex)) },
                    bg = Color.Black,
                )

        PeekOverlay(peek, surfaceColor, textColor, accent)

        if (sheet != null) {
            val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val sheetScroll = rememberScrollState()
            val sheetMax = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.6f).dp
            ModalBottomSheet(
                onDismissRequest = { sheet = null }, containerColor = Color.Transparent, contentColor = textColor,
                sheetState = sheetState, shape = SheetShape, dragHandle = null,
                contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            ) {
                // a new menu starts at its top
                LaunchedEffect(sheet) { sheetScroll.scrollTo(0) }
                var dragging by remember { mutableStateOf(false) }
                // the menu this one was opened from; null for a menu opened from the page
                val parent = when (sheet) {
                    "details" -> "photo_more"
                    "move_method" -> "move"
                    "backup_pick", "sync_pick" -> "album_more"
                    "backup_options" -> if (sheetBackups.size > 1) "backup_pick" else "album_more"
                    else -> null
                }
                var rootHeight by remember { mutableStateOf(0) }
                // the sheet is its own window, so back has to be caught there
                androidx.compose.ui.platform.LocalView.current.findViewTreeOnBackPressedDispatcherOwner()?.let { owner ->
                    CompositionLocalProvider(androidx.activity.compose.LocalOnBackPressedDispatcherOwner provides owner) {
                        BackHandler(enabled = parent != null) { if (parent != null) sheet = parent }
                    }
                }
                Column(
                    Modifier.fillMaxWidth().clip(SheetShape).glassBackdrop(glass, surfaceColor).trackDrag { dragging = it }.navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                SheetHandle(accent, surfaceColor, moving = dragging || sheetScroll.isScrollInProgress)
                // a menu opened from another keeps that one's height
                val frame = if (parent != null && rootHeight > 0) Modifier.height(with(LocalDensity.current) { rootHeight.toDp() })
                else Modifier.heightIn(max = sheetMax).onSizeChanged { if (parent == null) rootHeight = it.height }
                Column(Modifier.fillMaxWidth().then(frame)) {
                if (parent != null) SheetHeader(
                    when (sheet) {
                        "details" -> "Details"
                        "move_method" -> pendingDestination?.name.orEmpty()
                        "sync_pick" -> "Sync Back-Up Now"
                        "backup_options" -> if (sheetBackups.size > 1) sheetBackup?.file?.name.orEmpty() else "Back-Up"
                        else -> "Back-Up"
                    },
                    onBack = { sheet = parent },
                )
                if (parent != null) Spacer(Modifier.height(17.dp))
                Column(Modifier.fillMaxWidth().weight(1f, fill = parent != null).fadeTop(sheetScroll).verticalScroll(sheetScroll).padding(horizontal = 17.dp).padding(bottom = 7.dp)) {
                    if (parent == null) SheetGroup(surfaceColor) {
                        SheetRow("Close", Icons.Outlined.Close, onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { sheet = null } })
                    }
                    when (sheet) {
                        "sort" -> SheetGroup(surfaceColor) { listOf(
                            GalleryAlbumSortIds.ALPHABETICAL_ASCENDING to "Alphabetical (A to Z)",
                            GalleryAlbumSortIds.ALPHABETICAL_DESCENDING to "Alphabetical (Z to A)",
                            GalleryAlbumSortIds.DATE_CREATED_NEWEST_FIRST to "Date Created (Newest First)",
                            GalleryAlbumSortIds.DATE_CREATED_OLDEST_FIRST to "Date Created (Oldest First)",
                            GalleryAlbumSortIds.LAST_UPDATED_NEWEST_FIRST to "Last Updated (Newest First)",
                            GalleryAlbumSortIds.LAST_UPDATED_OLDEST_FIRST to "Last Updated (Oldest First)",
                            GalleryAlbumSortIds.MANUAL to "Manually",
                        ).forEach { (id, label) -> SheetRow(label, when (id) {
                            GalleryAlbumSortIds.ALPHABETICAL_ASCENDING, GalleryAlbumSortIds.ALPHABETICAL_DESCENDING -> Icons.Outlined.SortByAlpha
                            GalleryAlbumSortIds.DATE_CREATED_NEWEST_FIRST, GalleryAlbumSortIds.DATE_CREATED_OLDEST_FIRST -> Icons.Outlined.CalendarToday
                            GalleryAlbumSortIds.MANUAL -> Icons.Outlined.DragHandle
                            else -> Icons.Outlined.Update
                        }, checked = prefs.albumSortId == id, accent = accent, onClick = { scope.launch { prefRepository.setAlbumSortId(id) }; sheet = null }) } }
                        "photo_more" -> {
                            SheetGroup(surfaceColor) {
                            if (selectedPhotos.size == 1) SheetRow("Rename", Icons.Outlined.Edit, onClick = { textInput = photosForPage.firstOrNull { it.id in selectedPhotos }?.displayName.orEmpty(); dialog = "rename_photo"; sheet = null })
                            SheetRow("Details", Icons.Outlined.Info, chevron = true, onClick = { sheet = "details" })
                            if (photosForPage.none { it.id in selectedPhotos && it.isTrashed }) SheetRow("Edit Date and Time", Icons.Outlined.EditCalendar, onClick = {
                                batchItems = photosForPage.filter { it.id in selectedPhotos }
                                sheet = null
                            })
                            }
                            SheetGroup(surfaceColor) {
                            BackupRows(photosForPage.filter { it.id in selectedPhotos && !it.isTrashed }.map { it.path }.toSet()) { paths, excluded ->
                                changeBackup(paths, excluded)
                                clearSelection()
                            }
                            }
                            SheetGroup(surfaceColor) {
                            if (selectedPhotos.size == 1) SheetRow("Set as Wallpaper", Icons.Outlined.Wallpaper, onClick = { setWallpaper(context, photosForPage.firstOrNull { it.id in selectedPhotos }); sheet = null })
                            }
                        }
                        "details" -> SheetGroup(surfaceColor) {
                            val selected = photosForPage.filter { it.id in selectedPhotos }
                            SheetInfo("Selected", "${selected.size} photo${if (selected.size == 1) "" else "s"}", muted)
                            SheetInfo("Total Size", "${"%.1f".format(Locale.ROOT, selected.sumOf { it.sizeBytes } / 1048576.0)} MB", muted)
                        }
                        "album_more" -> {
                            SheetGroup(surfaceColor) {
                            if (selectedAlbumEntries.size == 1) SheetRow("Add to Home Screen", Icons.Outlined.AddToHomeScreen, onClick = {
                                val entry = selectedAlbumEntries.first()
                                shortcutDraft = ShortcutDraft(entry, entry.name.take(25), entry.photos.firstOrNull())
                                sheet = null
                            })
                            }
                            val selectedFolders = selectedAlbumEntries.flatMap { it.folders }.toSet()
                            var linkedBackups by remember { mutableStateOf<List<LinkedBackup>>(emptyList()) }
                            LaunchedEffect(selectedFolders, photos) {
                                linkedBackups = withContext(Dispatchers.IO) {
                                    runCatching { BackupSync.follow(context, photos.filter { !it.isTrashed }.map { PresentFile(it.path, it.sizeBytes, it.modifiedAtMillis) }) }
                                    BackupSync.linked(context).filter { backup -> backup.folders.any { dirs -> dirs.any { it in selectedFolders } } }
                                }
                            }
                            SheetGroup(surfaceColor) {
                            if (linkedBackups.isNotEmpty()) SheetRow("Sync Back-Up Now", Icons.Outlined.Sync, chevron = linkedBackups.size > 1, onClick = {
                                if (linkedBackups.size > 1) {
                                    sheetBackups = linkedBackups
                                    sheet = "sync_pick"
                                } else {
                                    syncTargets = linkedBackups
                                    sheet = null
                                    clearSelection()
                                }
                            })
                            fun newBackup() {
                                val chosen = selectedAlbumEntries.filter { it.photos.isNotEmpty() }
                                if (chosen.isEmpty()) showToast("Nothing to back up")
                                else {
                                    backupAlbums = chosen
                                    backupDraft = BackupDraft(
                                        if (chosen.size == 1) chosen.first().name else "Back-up ${LocalDate.now()}",
                                        chosen.map { it.name },
                                    )
                                }
                                sheet = null
                            }
                            SheetRow(if (linkedBackups.isEmpty()) "Back-Up as Mzs" else "Back-Up", Icons.Outlined.Backup, chevron = linkedBackups.isNotEmpty(), onClick = {
                                if (linkedBackups.isEmpty()) newBackup()
                                else {
                                    manageDirs = selectedFolders
                                    sheetBackups = linkedBackups
                                    sheetBackup = linkedBackups.singleOrNull()
                                    startNewBackup = { newBackup() }
                                    sheet = if (linkedBackups.size > 1) "backup_pick" else "backup_options"
                                }
                            })
                            }
                            SheetGroup(surfaceColor) {
                            SheetRow("Select All", Icons.Outlined.SelectAll, onClick = { selectedAlbums.clear(); selectedAlbums.addAll(albumEntries.map { it.path }); sheet = null })
                            SheetRow(if (selectedAlbumEntries.all { entry -> prefs.dockOrder.any { it == entry.id || it in entry.folders } }) "Move to More Albums" else "Pin to Dock", Icons.Outlined.PushPin, onClick = {
                                val newDock = prefs.dockOrder.toMutableList()
                                selectedAlbumEntries.forEach { entry ->
                                    if (entry.other) showToast("Albums in Other Albums can’t be pinned")
                                    else if (newDock.any { it == entry.id || it in entry.folders }) newDock.removeAll { it == entry.id || it in entry.folders } else newDock.add(entry.id)
                                }
                                scope.launch { prefRepository.setDockOrder(newDock) }; clearSelection(); sheet = null
                            })
                            if (selectedAlbumEntries.any { !it.other }) SheetRow("Add to Other Albums", Icons.Outlined.LibraryAdd, onClick = {
                                val adding = selectedAlbumEntries.filterNot { it.other }
                                scope.launch { prefRepository.moveToOtherAlbums(adding.map { it.path }, adding.flatMap { it.folders }.toSet()) }
                                showToast("${adding.size} moved to Other Albums"); clearSelection(); sheet = null
                            })
                            if (selectedAlbumEntries.any { it.other }) SheetRow("Remove from Other Albums", Icons.Outlined.FolderOff, onClick = {
                                val removing = selectedAlbumEntries.filter { it.other }
                                val names = prefs.manuallyAddedOtherAlbumNames.filter { name -> removing.any { it.matchesKey(name) } }.toSet()
                                scope.launch { prefRepository.removeFromOtherAlbums(names, removing.flatMap { it.folders }) }
                                showToast("Removed from Other Albums"); clearSelection(); sheet = null
                            })
                            if (selectedAlbumEntries.any { !prefs.isAlbumShownInPhotos(it.id) }) SheetRow("Show in Photos", Icons.Outlined.Visibility, onClick = { scope.launch { selectedAlbumEntries.forEach { prefRepository.setAlbumShowInPhotos(it.id, true) } }; showToast("Now shown in Photos"); clearSelection(); sheet = null })
                            if (selectedAlbumEntries.all { prefs.isAlbumShownInPhotos(it.id) }) SheetRow("Hide from Photos", Icons.Outlined.VisibilityOff, onClick = { scope.launch { selectedAlbumEntries.forEach { prefRepository.setAlbumShowInPhotos(it.id, false) } }; showToast("Hidden from Photos"); clearSelection(); sheet = null })
                            }
                        }
                        "backup_pick", "sync_pick" -> {
                            Text("Which Back-Up?", color = muted, modifier = Modifier.padding(start = 17.dp, bottom = 8.dp))
                            SheetGroup(surfaceColor) {
                                val syncing = sheet == "sync_pick"
                                sheetBackups.forEach { backup ->
                                    SheetRow(backup.file.name, Icons.Outlined.Backup, chevron = !syncing, onClick = {
                                        if (syncing) {
                                            syncTargets = listOf(backup)
                                            sheet = null
                                            clearSelection()
                                        } else {
                                            sheetBackup = backup
                                            sheet = "backup_options"
                                        }
                                    })
                                }
                            }
                        }
                        "backup_options" -> sheetBackup?.let { backup ->
                            if (sheetBackups.size == 1) Text(backup.file.name, color = muted, modifier = Modifier.padding(start = 17.dp, bottom = 8.dp))
                            SheetGroup(surfaceColor) {
                                com.mygallery.offline.ui.BackupOptionRows(
                                    backup, ::showToast,
                                    onRequest = { manageRequest = it; sheet = null },
                                    onNew = { startNewBackup() },
                                    onClose = { sheet = null; clearSelection() },
                                )
                            }
                        }
                        "move" -> {
                            Text("Choose an Album", color = muted, modifier = Modifier.padding(start = 17.dp, bottom = 8.dp))
                            SheetGroup(surfaceColor) {
                            albumEntries.forEach { entry -> SheetRow(entry.name, Icons.Outlined.Folder, chevron = true, onClick = { pendingDestination = entry; sheet = "move_method" }) }
                            }
                            SheetGroup(surfaceColor) {
                            SheetRow("Create New Album", Icons.Outlined.CreateNewFolder, onClick = { textInput = "New Album"; dialog = "new_album"; sheet = null })
                            }
                        }
                        "move_method" -> SheetGroup(surfaceColor) {
                            SheetRow("Copy", Icons.Outlined.ContentCopy, onClick = { pendingDestination?.let { to -> startTransfer(photosForPage.filter { it.id in selectedPhotos }, to, true) { clearSelection() } }; sheet = null })
                            SheetRow("Move", Icons.Outlined.DriveFileMove, onClick = { pendingDestination?.let { to -> startTransfer(photosForPage.filter { it.id in selectedPhotos }, to, false) { clearSelection() } }; sheet = null })
                        }
                        "create" -> SheetGroup(surfaceColor) {
                            listOf("Collage" to Icons.Outlined.Dashboard, "Slideshow" to Icons.Outlined.Slideshow, "GIF" to Icons.Outlined.Gif).forEach { (label, icon) ->
                                SheetRow(label, icon, onClick = { sheet = null; showToast("Saved to Pictures/Created") })
                            }
                        }
                        "skipped" -> SheetGroup(surfaceColor) {
                            if (skipped.isEmpty()) Text("No skipped folders found.", color = muted, modifier = Modifier.padding(horizontal = 17.dp, vertical = 12.dp))
                            skipped.take(100).forEach { row ->
                                Row(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(row.path, modifier = Modifier.weight(1f), color = muted, fontSize = 13.sp)
                                    Text(row.reason, color = muted, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp))
                                }
                            }
                            if (skipped.size > 100) Text("and ${skipped.size - 100} more", color = muted, modifier = Modifier.padding(horizontal = 17.dp, vertical = 12.dp))
                        }
                        "peek_more" -> {
                            val held = peek.item
                            SheetGroup(surfaceColor) {
                            SheetRow("Move/Copy", Icons.Outlined.FolderCopy, chevron = true, onClick = {
                                moveSources = listOfNotNull(held)
                                moveReturnPage = page; moveFromViewer = selectMode; page = Page.MOVE_COPY; sheet = null; peek.clear()
                            })
                            SheetRow("Rename", Icons.Outlined.Edit, onClick = { textInput = held?.displayName.orEmpty(); dialog = "rename_viewer"; sheet = null })
                            }
                            SheetGroup(surfaceColor) {
                            BackupRows(setOfNotNull(held?.takeIf { !it.isTrashed }?.path)) { paths, excluded -> changeBackup(paths, excluded); peek.clear() }
                            }
                            SheetGroup(surfaceColor) {
                            SheetRow("Set as Wallpaper", Icons.Outlined.Wallpaper, onClick = { setWallpaper(context, held); sheet = null })
                            SheetRow("Google Lens", Icons.Outlined.CenterFocusWeak, onClick = { openLens(context, held, ::showToast); sheet = null })
                            }
                        }
                        "viewer_more" -> {
                            SheetGroup(surfaceColor) {
                            SheetRow("Move/Copy", Icons.Outlined.FolderCopy, chevron = true, onClick = {
                                moveSources = listOfNotNull(viewerItems.getOrNull(viewerIndex))
                                moveReturnPage = page; moveFromViewer = true; page = Page.MOVE_COPY; sheet = null
                            })
                            SheetRow("Rename", Icons.Outlined.Edit, onClick = { textInput = viewerItems.getOrNull(viewerIndex)?.displayName.orEmpty(); dialog = "rename_viewer"; sheet = null })
                            }
                            SheetGroup(surfaceColor) {
                            BackupRows(setOfNotNull(viewerItems.getOrNull(viewerIndex)?.takeIf { !it.isTrashed }?.path)) { paths, excluded -> changeBackup(paths, excluded) }
                            }
                            SheetGroup(surfaceColor) {
                            SheetRow("Set as Wallpaper", Icons.Outlined.Wallpaper, onClick = { setWallpaper(context, viewerItems.getOrNull(viewerIndex)); sheet = null })
                            SheetRow("Google Lens", Icons.Outlined.CenterFocusWeak, onClick = { openLens(context, viewerItems.getOrNull(viewerIndex), ::showToast); sheet = null })
                            }
                        }
                    }
                }
                }
                }
            }
        }

        if (batchItems.isNotEmpty()) {
            fun takenMillis(p: PhotoItem): Long = metaOverrides[p.path] ?: p.metaDateMillis.takeIf { it > 0L } ?: p.modifiedAtMillis
            BatchDateDialog(takenMillis(batchItems.first()), batchItems.size, onCancel = { batchItems = emptyList() }, onApply = { date, time ->
                val zone = ZoneId.systemDefault()
                val changes = batchItems.associate { p ->
                    val old = Instant.ofEpochMilli(takenMillis(p)).atZone(zone).toLocalDateTime()
                    p.path to (date ?: old.toLocalDate()).atTime(time ?: old.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
                }
                batchItems = emptyList()
                clearSelection()
                scope.launch {
                    withContext(Dispatchers.IO) { com.mygallery.offline.data.MetaDateStore.setAll(context, changes) }
                    metaOverrides = metaOverrides + changes
                    showToast(if (prefs.useMetaDate) "Updated ${changes.size}" else "Saved. Turn on “Use the Photo’s Taken Date” to see it")
                }
            })
        }

        val draft = shortcutDraft
        if (draft != null && page != Page.ICON_PICK) ShortcutDialog(
            draft = draft, onLabel = { shortcutDraft = draft.copy(label = it) }, onPickIcon = { page = Page.ICON_PICK },
            onCancel = { shortcutDraft = null },
            onAdd = {
                shortcutDraft = null
                scope.launch {
                    val added = withContext(Dispatchers.IO) { requestAlbumShortcut(context, draft.entry.path, draft.label.trim(), draft.icon) }
                    showToast(if (added) "Shortcut requested" else "Your launcher doesn’t support home screen shortcuts")
                    clearSelection()
                }
            },
        )
        if (dialog != null) {
            when (dialog) {
                "rename_photo", "rename_viewer", "rename_album", "new_album" -> com.mygallery.offline.ui.NameDialog(
                    title = when (dialog) { "rename_album" -> "Rename Album"; "new_album" -> "New Album"; else -> "Rename" },
                    value = textInput, onValueChange = { textInput = it },
                    surface = surfaceColor, textColor = textColor, accent = accent,
                    onCancel = { dialog = null },
                    onOk = {
                        val type = dialog
                        dialog = null
                        when (type) {
                            "rename_album" -> scope.launch {
                                val selected = selectedAlbumEntries.singleOrNull()
                                if (selected == null) return@launch
                                runCatching { repository.renameAlbum(selected.path, textInput) }
                                    .onSuccess { renamed -> runCatching { BackupSync.folderRenamed(context, selected.path, renamed) }; clearSelection(); doRefresh(); showToast("Renamed") }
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
                                val item = if (type == "rename_viewer") peek.item ?: viewerItems.getOrNull(viewerIndex) else photosForPage.firstOrNull { it.id in selectedPhotos }
                                if (item != null) runCatching { repository.renamePhoto(item, textInput) }
                                    .onSuccess {
                                        viewerItems = emptyList()
                                        if (type == "rename_viewer" && selectMode) selectedPhotos.remove(item.id) else clearSelection()
                                        doRefresh(); showToast("Renamed")
                                    }
                                    .onFailure { if (it is CancellationException) throw it; showToast(it.message ?: "Rename failed") }
                            }
                        }
                    },
                )
                "move_method" -> Dialog(onDismissRequest = { dialog = null }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { dialog = null }, contentAlignment = Alignment.BottomCenter) {
                    Surface(
                        modifier = Modifier.padding(start = 32.2.dp, end = 32.2.dp, bottom = 51.4.dp).widthIn(max = 347.5.dp).fillMaxWidth().height(298.dp).pointerInput(Unit) { detectTapGestures { } },
                        shape = RoundedCornerShape(46.dp),
                        color = surfaceColor,
                        tonalElevation = 0.dp,
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            Text("Select a Method to Add", modifier = Modifier.align(Alignment.TopCenter).padding(top = 44.dp), color = accent, fontSize = 18.sp, textAlign = TextAlign.Center)
                            listOf("Copy", "Move", "Cancel").forEachIndexed { index, label ->
                                val top = listOf(104.5f, 164.1f, 224.6f)[index]
                                Box(Modifier.fillMaxWidth().height(60.dp).offset(y = top.dp).clickable {
                                    if (label == "Cancel") { dialog = null; return@clickable }
                                    val destination = pendingDestination ?: return@clickable
                                    val copying = label == "Copy"
                                    dialog = null
                                    val sources = moveSources.toList()
                                    // the picker closes at once; the progress screen covers the app until done
                                    page = moveReturnPage
                                    startTransfer(sources, destination, copying) {
                                        val sourceIds = sources.map { it.id }.toSet()
                                        if (!copying && moveFromViewer) {
                                            val remaining = viewerItems.filterNot { it.id in sourceIds }
                                            viewerItems = remaining
                                            if (remaining.isEmpty()) viewerInfo = false else viewerIndex = viewerIndex.coerceAtMost(remaining.lastIndex)
                                        }
                                        if (!moveFromViewer || !selectMode) clearSelection() else if (!copying) sourceIds.forEach { selectedPhotos.remove(it) }
                                    }
                                }, contentAlignment = Alignment.Center) {
                                    Text(label, color = accent, fontSize = 18.sp, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                    }
                }
                "add_album" -> com.mygallery.offline.ui.AddAlbumChoice(
                    BackupColors(bg, surfaceColor, textColor, muted, accent, line),
                    onNew = { textInput = "New Album"; dialog = "new_album" },
                    onRestore = { dialog = null; restoring = true },
                    onCancel = { dialog = null },
                )
                "delete_albums" -> WarningDialog(
                    onDismissRequest = { dialog = null },
                    title = { Text("Delete ${selectedAlbums.size} Album${if (selectedAlbums.size == 1) "" else "s"}?") },
                    text = { Text("${selectedAlbumEntries.sumOf { it.photos.size }} photos move to the Bin and can be restored for 30 days.", color = muted) },
                    confirmButton = { DialogButton("Delete", color = Danger, onClick = {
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
                    }) },
                    dismissButton = { DialogButton("Cancel", cancel = true, onClick = { dialog = null }) },
                )
            }
        }
        val backupColors = BackupColors(bg, surfaceColor, textColor, muted, accent, line)
        // the last draft is kept so the folder picker can still be drawn while it slides away
        var shownDraft by remember { mutableStateOf<BackupDraft?>(null) }
        backupDraft?.let { shownDraft = it }
        val backupCount = backupAlbums.sumOf { it.photos.size }
        val closeBackup: () -> Unit = { backupDraft = null }
        backupDraft?.let { draft -> BackupSetupScreen(draft, backupCount, backupColors, closeBackup) }
        SlideUp(visible = backupDraft?.picking == true) {
            shownDraft?.let { draft ->
                FolderPicker(
                    "Back-Up", "BACK UP HERE", backupCount, backupColors,
                    onBack = { draft.picking = false }, onClose = closeBackup,
                    showHidden = prefs.showHiddenFolders,
                    onConfirm = { directory ->
                        if (backupProgress == null && backupDraft != null) {
                            val folders = backupAlbums.mapIndexed { index, entry ->
                                BackupFolder(draft.folderNames[index], entry.id, entry.folders, entry.photos.map { p ->
                                    BackupItem(p.path, metaOverrides[p.path] ?: p.metaDateMillis.takeIf { it > 0L } ?: p.modifiedAtMillis)
                                })
                            }
                            backupProgress = 0 to backupCount
                            backupJob = scope.launch {
                                try {
                                    withContext(Dispatchers.IO) {
                                        BackupArchive.create(context, directory, draft.fileName, draft.password, folders, { ensureActive() }) { done, total -> backupProgress = done to total }
                                    }
                                    closeBackup()
                                    clearSelection()
                                    showToast("Back-up saved")
                                } catch (cancelled: CancellationException) { throw cancelled }
                                catch (failure: Exception) { showToast(failure.message ?: "Back-up failed") }
                                finally { backupProgress = null }
                            }
                        }
                    },
                )
            }
        }
        transfer?.let {
            BackupProgress(
                it.done, it.total, backupColors, if (it.copy) "Copying" else "Moving",
                fraction = if (it.totalBytes > 0L && it.bytes > 0L) it.bytes.toFloat() / it.totalBytes else null,
            ) { transferJob?.cancel() }
        }
        backupProgress?.let { BackupProgress(it.first, it.second, backupColors) { backupJob?.cancel() } }
        backupRemoval?.let { (paths, then) ->
            val count = paths.size
            WarningDialog(
                onDismissRequest = { backupRemoval = null },
                title = { Text("Remove $count Item${if (count == 1) "" else "s"} from Back-Up?") },
                text = { Text("The cop${if (count == 1) "y" else "ies"} in the back-up file will be deleted.", color = muted) },
                confirmButton = { DialogButton("Remove", onClick = { backupRemoval = null; applyBackupChange(paths, true); then() }) },
                dismissButton = { DialogButton("Cancel", cancel = true, onClick = { backupRemoval = null }) },
            )
        }
        confirmForever?.let { (count, proceed) ->
            WarningDialog(
                onDismissRequest = { confirmForever = null },
                title = { Text("Delete $count Item${if (count == 1) "" else "s"} Permanently?") },
                text = { Text("This can't be undone.", color = muted) },
                confirmButton = { DialogButton("Delete", onClick = { confirmForever = null; proceed() }) },
                dismissButton = { DialogButton("Cancel", cancel = true, onClick = { confirmForever = null }) },
            )
        }
        // Settings > Back-up issues: looked up whenever Settings is open
        LaunchedEffect(page, photos, issueTick) {
            if (page != Page.SETTINGS) { showIssues = false; return@LaunchedEffect }
            issueBusy = true
            val bin = repository.scanBin()
            issues = withContext(Dispatchers.IO) { runCatching { BackupIssues.scan(context, photos, bin, metaOverrides) }.getOrDefault(emptyList()) }
            issueBusy = false
        }
        fun changeIssues(work: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) {
            if (issueBusy) return
            issueBusy = true
            scope.launch {
                try { withContext(Dispatchers.IO) { work() } }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) { showToast(failure.message ?: "Couldn't resolve") }
                metaOverrides = com.mygallery.offline.data.MetaDateStore.load(context)
                doRefresh()
                issueTick++
            }
        }
        if (showIssues) IssuesScreen(
            issues, issueBusy, backupColors,
            onResolve = { chosen -> changeIssues { BackupIssues.resolve(context, chosen, photos, repository.scanBin(), metaOverrides) { ensureActive() } } },
            onDismiss = { chosen -> changeIssues { BackupIssues.dismiss(context, chosen) } },
            onLocate = { issue, found, resume -> changeIssues { BackupIssues.locate(context, issue.file, found, resume) } },
            onClose = { showIssues = false },
            showHidden = prefs.showHiddenFolders,
        )
        SyncFlow(syncTargets, backupColors, input = { backup ->
            BackupAuto.input(backup, photos, repository.scanBin(), metaOverrides)
        }, onSynced = { file ->
            stopAfterSync?.takeIf { it.first == file }?.let { (_, dirs) ->
                runCatching { com.mygallery.offline.data.BackupEdit.stop(context, file, dirs) }.onFailure { showToast("Couldn't stop the back-up") }
            }
        }, toast = ::showToast, showHidden = prefs.showHiddenFolders, onClose = {
            stopAfterSync = null
            // an item can be in more than one back-up: update them one after another
            syncQueue = syncQueue.drop(1)
            syncTargets = syncQueue.take(1)
            // recovered originals need to show up, with their dates
            metaOverrides = com.mygallery.offline.data.MetaDateStore.load(context)
            doRefresh()
        })
        ManageBackup(manageRequest, manageDirs, backupColors, ::showToast,
            current = { backup -> BackupAuto.input(backup, photos, repository.scanBin(), metaOverrides) },
            onRemoved = { backup, stop ->
                if (stop) stopAfterSync = backup.file to manageDirs
                syncQueue = listOf(backup)
                syncTargets = listOf(backup)
            }) {
            manageRequest = null
            clearSelection()
        }
        RestoreFlow(restoring, backupColors, ::showToast, onClose = { restoring = false }, showHidden = prefs.showHiddenFolders) { result ->
            restoring = false
            metaOverrides = metaOverrides + result.takenDates
            doRefresh()
            showToast("Restored ${result.count}")
        }
        if (animationJobs.isNotEmpty()) animationFirstFrame?.let { DeleteAnimationHost(animationJobs, it, targetPulse) }
        if (dropGlow > 0) Box(Modifier.fillMaxSize().background(Color(0xFF2962FF).copy(alpha = if (dropGlow == 2) .56f else .32f)))
        }
    }
}

@Composable
private fun MoveCopyScreen(
    entries: List<AlbumEntry>, dockOrder: List<String>, manualOrder: List<String>, sortId: String, statusInset: Dp,
    textColor: Color, muted: Color, accent: Color, line: Color,
    onBack: () -> Unit, onPick: (AlbumEntry) -> Unit, onCreateAlbum: () -> Unit,
    allPhotos: List<PhotoItem>, overlayOpen: Boolean,
) {
    var showOther by remember { mutableStateOf(false) }
    val mainState = rememberLazyListState()
    BackHandler(enabled = showOther && !overlayOpen) { showOther = false }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (showOther) AlbumListScreen(
            entries = entries, dockOrder = dockOrder, manualOrder = manualOrder, sortId = sortId, inOtherScreen = true,
            selected = emptySet(), selectedMode = false, topSpacer = statusInset + 64.dp, bg = MaterialTheme.colorScheme.background,
            textColor = textColor, muted = muted, accent = accent, line = line, binCount = 0,
            onOpen = { entry, _ -> onPick(entry) }, onLong = {}, onOpenOther = {}, onOpenBin = {}, onTapSort = {}, onScroll = {},
            pickerMode = true, allPhotos = allPhotos,
        ) else AlbumListScreen(
            externalState = mainState,
            entries = entries, dockOrder = dockOrder, manualOrder = manualOrder, sortId = sortId, inOtherScreen = false,
            selected = emptySet(), selectedMode = false, topSpacer = statusInset + 64.dp, bg = MaterialTheme.colorScheme.background,
            textColor = textColor, muted = muted, accent = accent, line = line, binCount = 0,
            onOpen = { entry, _ -> onPick(entry) }, onLong = {}, onOpenOther = { showOther = true }, onOpenBin = {}, onTapSort = {}, onScroll = {},
            pickerMode = true, allPhotos = allPhotos,
        )
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.statusBars).height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (showOther) showOther = false else onBack() }) { Icon(if (showOther) BackChevron else Icons.Outlined.Close, if (showOther) "Back" else "Close", tint = textColor) }
            Text(if (showOther) "Other Albums" else "Copy/Move to Album", color = textColor, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            IconButton(onClick = onCreateAlbum) { Icon(Icons.Outlined.Add, "New Album", tint = textColor) }
        }
    }
}

@Composable
private fun ShortcutDialog(draft: ShortcutDraft, onLabel: (String) -> Unit, onPickIcon: () -> Unit, onCancel: () -> Unit, onAdd: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    BlurredAlertDialog(
        onDismissRequest = onCancel,
        confirmButton = { TextButton(onClick = onAdd, enabled = draft.label.isNotBlank()) { Text("ADD") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("CANCEL") } },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(120.dp).clip(RoundedCornerShape(30.dp)).background(Color(0xFF1A1A1A)).clickable(onClick = onPickIcon)) {
                    val icon = draft.icon
                    if (icon != null) AsyncImage(
                        model = remember(icon.id) {
                            if (icon.isVideo) com.mygallery.offline.data.ThumbnailCache.fileFor(context, icon) else stillModel(context, icon)
                        },
                        contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    )
                    Box(Modifier.align(Alignment.BottomEnd).size(44.dp).background(Color(0xCC000000), RoundedCornerShape(topStart = 22.dp)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Change Icon", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                }
                Spacer(Modifier.height(20.dp))
                androidx.compose.material3.TextField(
                    value = draft.label, onValueChange = { if (it.length <= 25) onLabel(it) }, singleLine = true,
                    label = { Text("Shortcut Label") },
                    supportingText = { Text("${draft.label.length}/25", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End) },
                    colors = androidx.compose.material3.TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}

private fun shortcutIconBitmap(context: android.content.Context, item: PhotoItem): android.graphics.Bitmap? = runCatching {
    com.mygallery.offline.data.ThumbnailCache.generate(context, item)
    val file = com.mygallery.offline.data.ThumbnailCache.fileFor(context, item).takeIf { it.length() > 0L } ?: File(item.path)
    val source = BitmapFactory.decodeFile(file.path) ?: return@runCatching null
    val size = 288
    val out = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    val bounds = android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat())
    canvas.clipPath(android.graphics.Path().apply { addRoundRect(bounds, 72f, 72f, android.graphics.Path.Direction.CW) })
    val scale = maxOf(size.toFloat() / source.width, size.toFloat() / source.height)
    val w = source.width * scale
    val h = source.height * scale
    canvas.drawBitmap(source, null, android.graphics.RectF((size - w) / 2f, (size - h) / 2f, (size + w) / 2f, (size + h) / 2f), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
    out
}.getOrNull()

private fun requestAlbumShortcut(context: android.content.Context, albumPath: String, label: String, icon: PhotoItem?): Boolean {
    if (!androidx.core.content.pm.ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
    val bitmap = icon?.let { shortcutIconBitmap(context, it) }
    val launch = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
        .putExtra(EXTRA_ALBUM_PATH, albumPath).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val info = androidx.core.content.pm.ShortcutInfoCompat.Builder(context, "album:${albumPath.hashCode()}:${System.currentTimeMillis()}")
        .setShortLabel(label).setLongLabel(label)
        .setIcon(
            if (bitmap != null) androidx.core.graphics.drawable.IconCompat.createWithBitmap(bitmap)
            else androidx.core.graphics.drawable.IconCompat.createWithResource(context, R.mipmap.app_icon),
        )
        .setIntent(launch).build()
    return androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(context, info, null)
}

private class DetailTile(val bitmap: androidx.compose.ui.graphics.ImageBitmap, val left: Int, val top: Int, val width: Int, val height: Int, val zoom: Float, val panX: Float, val panY: Float)

/** Decodes only the part of a large photo that is on screen, at full resolution, once the zoom settles. */
private fun decodeDetailTile(item: PhotoItem, orientation: Int, zoom: Float, panX: Float, panY: Float, vw: Float, vh: Float): DetailTile? {
    if (orientation == 2 || orientation == 4 || orientation == 5 || orientation == 7) return null
    val decoder = try { android.graphics.BitmapRegionDecoder.newInstance(item.path, false) } catch (_: Throwable) { null } ?: return null
    try {
        val storedW = decoder.width
        val storedH = decoder.height
        val sideways = orientation == 6 || orientation == 8
        val dw = (if (sideways) storedH else storedW).toFloat()
        val dh = (if (sideways) storedW else storedH).toFloat()
        val scale = minOf(vw / dw, vh / dh) * zoom
        val imgW = dw * scale
        val imgH = dh * scale
        val left = vw / 2f + panX - imgW / 2f
        val top = vh / 2f + panY - imgH / 2f
        val l = maxOf(0f, left)
        val t = maxOf(0f, top)
        val r = minOf(vw, left + imgW)
        val b = minOf(vh, top + imgH)
        if (r - l < 2f || b - t < 2f) return null
        val xd0 = ((l - left) / scale).coerceIn(0f, dw)
        val xd1 = ((r - left) / scale).coerceIn(0f, dw)
        val yd0 = ((t - top) / scale).coerceIn(0f, dh)
        val yd1 = ((b - top) / scale).coerceIn(0f, dh)
        val region = when (orientation) {
            6 -> android.graphics.Rect(yd0.toInt(), (storedH - xd1).toInt(), yd1.toInt(), (storedH - xd0).toInt())
            8 -> android.graphics.Rect((storedW - yd1).toInt(), xd0.toInt(), (storedW - yd0).toInt(), xd1.toInt())
            3 -> android.graphics.Rect((storedW - xd1).toInt(), (storedH - yd1).toInt(), (storedW - xd0).toInt(), (storedH - yd0).toInt())
            else -> android.graphics.Rect(xd0.toInt(), yd0.toInt(), xd1.toInt(), yd1.toInt())
        }
        if (!region.intersect(0, 0, storedW, storedH) || region.width() < 2 || region.height() < 2) return null
        var sample = 1
        while (sample * 2 <= 1f / scale) sample *= 2
        val decoded = decoder.decodeRegion(region, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val rotation = when (orientation) { 6 -> 90f; 8 -> 270f; 3 -> 180f; else -> 0f }
        val upright = if (rotation != 0f) android.graphics.Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, android.graphics.Matrix().apply { postRotate(rotation) }, true) else decoded
        return DetailTile(upright.asImageBitmap(), l.roundToInt(), t.roundToInt(), (r - l).roundToInt(), (b - t).roundToInt(), zoom, panX, panY)
    } catch (_: Throwable) {
        return null
    } finally {
        decoder.recycle()
    }
}

@Composable
private fun ViewerDetailLayer(item: PhotoItem, orientation: Int, zoom: () -> Float, pan: () -> Offset, quarter: () -> Int, vw: Float, vh: Float, hidden: Boolean, dismissY: () -> Float) {
    var tile by remember(item.id, vw, vh) { mutableStateOf<DetailTile?>(null) }
    LaunchedEffect(item.id, orientation, vw, vh) {
        androidx.compose.runtime.snapshotFlow { Triple(zoom(), pan(), quarter()) }.collectLatest { (z, p, q) ->
            tile = null
            if (z <= 1.3f || q < 0) return@collectLatest
            kotlinx.coroutines.delay(180)
            // decode as if upright on a screen turned the other way; the drawing below turns it back
            val local = unturn(p, q)
            val odd = q % 2 == 1
            tile = withContext(Dispatchers.IO) { decodeDetailTile(item, orientation, z, local.x, local.y, if (odd) vh else vw, if (odd) vw else vh) }
        }
    }
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val t = tile
        val q = quarter()
        if (t != null && q >= 0 && !hidden && dismissY() == 0f) {
            val local = unturn(pan(), q)
            if (kotlin.math.abs(t.zoom - zoom()) < .005f && kotlin.math.abs(t.panX - local.x) < 1f && kotlin.math.abs(t.panY - local.y) < 1f) {
                val odd = q % 2 == 1
                val dx = if (odd) ((vw - vh) / 2f).roundToInt() else 0
                val dy = if (odd) ((vh - vw) / 2f).roundToInt() else 0
                rotate(q * 90f) {
                    drawImage(t.bitmap, dstOffset = IntOffset(t.left + dx, t.top + dy), dstSize = IntSize(t.width, t.height))
                }
            }
        }
    }
}

/** A screen offset expressed in the upright frame of a picture turned [quarter] quarter turns clockwise. */
private fun unturn(o: Offset, quarter: Int): Offset = when (quarter) {
    1 -> Offset(o.y, -o.x)
    2 -> Offset(-o.x, -o.y)
    3 -> Offset(-o.y, o.x)
    else -> o
}

/** Small preview of the whole photo with a frame around the part that is on screen. */
@Composable
private fun ViewerMiniMap(item: PhotoItem, aspect: Float, visible: Boolean, zoom: () -> Float, pan: () -> Offset, vw: Float, vh: Float, fittedW: Float, fittedH: Float, modifier: Modifier = Modifier) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(150), label = "minimap")
    if (alpha <= 0f) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val model = remember(item.id) { stillModel(context, item) }
    val longSide = 92.dp
    val width = if (aspect >= 1f) longSide else longSide * aspect
    val height = if (aspect >= 1f) longSide / aspect else longSide
    Box(modifier.graphicsLayer { this.alpha = alpha }.size(width, height).clipToBounds().background(Color.Black).border(1.5.dp, Color.White.copy(alpha = .85f))) {
        AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val z = zoom()
            val p = pan()
            val imgW = fittedW * z
            val imgH = fittedH * z
            val left = vw / 2f + p.x - imgW / 2f
            val top = vh / 2f + p.y - imgH / 2f
            val x0 = ((0f - left) / imgW).coerceIn(0f, 1f)
            val x1 = ((vw - left) / imgW).coerceIn(0f, 1f)
            val y0 = ((0f - top) / imgH).coerceIn(0f, 1f)
            val y1 = ((vh - top) / imgH).coerceIn(0f, 1f)
            val origin = Offset(x0 * size.width, y0 * size.height)
            val frame = androidx.compose.ui.geometry.Size((x1 - x0) * size.width, (y1 - y0) * size.height)
            drawRect(Color(0x33FFFFFF), topLeft = origin, size = frame)
            drawRect(Color.White, topLeft = origin, size = frame, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }
    }
}

/** One row of scroll wheels. Date uses pickers 0..2 (day, month, year), time uses 3..5 (hour, minute, second). */
@Composable
private fun DateTimeWheels(initial: java.time.LocalDateTime, time: Boolean, pickers: Array<android.widget.NumberPicker?>) {
    val pickerTextColor = MaterialTheme.colorScheme.onSurface.toArgb()
    Row(Modifier.fillMaxWidth()) {
        (if (time) listOf("HH", "MM", "SS") else listOf("DD", "MM", "YYYY")).forEach { Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp) }
    }
    androidx.compose.ui.viewinterop.AndroidView(
        modifier = Modifier.fillMaxWidth(),
        factory = { ctx ->
            android.widget.LinearLayout(ctx).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER
                fun picker(min: Int, max: Int, current: Int, twoDigits: Boolean) = android.widget.NumberPicker(ctx).apply {
                    minValue = min; maxValue = max; value = current
                    wrapSelectorWheel = twoDigits
                    if (twoDigits) setFormatter { "%02d".format(it) }
                    descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    if (android.os.Build.VERSION.SDK_INT >= 29) textColor = pickerTextColor
                }
                val wheels = if (time) {
                    listOf(picker(0, 23, initial.hour, true), picker(0, 59, initial.minute, true), picker(0, 59, initial.second, true))
                } else {
                    val day = picker(1, 31, initial.dayOfMonth, true)
                    val month = picker(1, 12, initial.monthValue, true)
                    val year = picker(1970, 2100, initial.year, false)
                    fun fitDay() { day.maxValue = java.time.YearMonth.of(year.value, month.value).lengthOfMonth() }
                    fitDay()
                    day.value = initial.dayOfMonth.coerceAtMost(day.maxValue)
                    month.setOnValueChangedListener { _, _, _ -> fitDay() }
                    year.setOnValueChangedListener { _, _, _ -> fitDay() }
                    listOf(day, month, year)
                }
                wheels.forEachIndexed { i, wheel ->
                    pickers[(if (time) 3 else 0) + i] = wheel
                    addView(wheel, android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                }
            }
        },
    )
}

private fun pickedDate(pickers: Array<android.widget.NumberPicker?>, fallback: java.time.LocalDateTime): LocalDate {
    val d = pickers[0]?.value ?: fallback.dayOfMonth
    val m = pickers[1]?.value ?: fallback.monthValue
    val y = pickers[2]?.value ?: fallback.year
    return LocalDate.of(y, m, d.coerceAtMost(java.time.YearMonth.of(y, m).lengthOfMonth()))
}

private fun pickedTime(pickers: Array<android.widget.NumberPicker?>, fallback: java.time.LocalDateTime): java.time.LocalTime =
    java.time.LocalTime.of(pickers[3]?.value ?: fallback.hour, pickers[4]?.value ?: fallback.minute, pickers[5]?.value ?: fallback.second)

@Composable
private fun MetaDateDialog(initialMillis: Long, timeOnly: Boolean = false, onCancel: () -> Unit, onSet: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val initial = Instant.ofEpochMilli(initialMillis).atZone(zone).toLocalDateTime()
    val pickers = remember { arrayOfNulls<android.widget.NumberPicker>(6) }
    BlurredAlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (timeOnly) "Set Time" else "Set Date") },
        text = { Column(Modifier.fillMaxWidth()) { DateTimeWheels(initial, timeOnly, pickers) } },
        confirmButton = {
            TextButton(onClick = {
                val value = if (timeOnly) initial.toLocalDate().atTime(pickedTime(pickers, initial))
                else pickedDate(pickers, initial).atTime(initial.toLocalTime())
                onSet(value.atZone(zone).toInstant().toEpochMilli())
            }) { Text("SET") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("CANCEL") } },
    )
}

/** Edits many items at once. Only the ticked part changes; each item keeps its own value for the other. */
@Composable
private fun BatchDateDialog(initialMillis: Long, count: Int, onCancel: () -> Unit, onApply: (LocalDate?, java.time.LocalTime?) -> Unit) {
    val initial = Instant.ofEpochMilli(initialMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()
    val pickers = remember { arrayOfNulls<android.widget.NumberPicker>(6) }
    var changeDate by remember { mutableStateOf(true) }
    var changeTime by remember { mutableStateOf(false) }
    BlurredAlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Edit $count Item${if (count == 1) "" else "s"}") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().clickable { changeDate = !changeDate }, verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(checked = changeDate, onCheckedChange = { changeDate = it })
                    Text("Change Date")
                }
                if (changeDate) DateTimeWheels(initial, false, pickers)
                Row(Modifier.fillMaxWidth().clickable { changeTime = !changeTime }, verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(checked = changeTime, onCheckedChange = { changeTime = it })
                    Text("Change Time")
                }
                if (changeTime) DateTimeWheels(initial, true, pickers)
            }
        },
        confirmButton = {
            TextButton(enabled = changeDate || changeTime, onClick = {
                onApply(
                    if (changeDate) pickedDate(pickers, initial) else null,
                    if (changeTime) pickedTime(pickers, initial) else null,
                )
            }) { Text("SET") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("CANCEL") } },
    )
}

@Composable
private fun AccessGate(onAllFiles: () -> Unit, onLimited: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF14213D))) { Image(painterResource(R.mipmap.app_icon_foreground), contentDescription = "Azure Gallery", modifier = Modifier.fillMaxSize()) }
        Spacer(Modifier.height(28.dp))
        Text("Azure Gallery", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        Text("Gallery needs access to your files to show your photos. Nothing leaves your device.", color = Color(0xFFE1E6F0), fontSize = 16.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAllFiles, modifier = Modifier.fillMaxWidth()) { Text("Allow Access") }
        TextButton(onClick = onLimited) { Text("Use Limited Access", color = Color.White) }
    }
}

@Composable
private fun RootHeader(selectedTab: Page, pagerState: androidx.compose.foundation.pager.PagerState, photoScroll: State<Float>, albumScroll: State<Float>, statusInset: Dp, onPhotos: () -> Unit, onAlbums: () -> Unit, onGrid: () -> Unit, onSort: () -> Unit, onSettings: () -> Unit, textColor: Color, muted: Color, accent: Color, bg: Color, onAdd: () -> Unit = {}, onSearch: () -> Unit = {}) {
    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().headerShade(bg).windowInsetsPadding(WindowInsets.statusBars).height(64.dp).padding(start = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The logo opens Settings: 48dp touch area around the 36dp picture, which stays where it was.
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Settings", onClick = onSettings), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.top_logo), "Settings", Modifier.size(36.dp))
            }
            Spacer(Modifier.weight(1f))
            if (selectedTab != Page.PHOTOS) IconButton(onClick = onAdd) { Icon(Icons.Outlined.Add, "New Album", tint = textColor) }
            if (selectedTab != Page.PHOTOS) IconButton(onClick = onSort) { Icon(Icons.Outlined.Sort, "Sort", tint = textColor) }
        }
        // the pill and the search circle are centred as one; the gap matches the pill's 8dp inner edge
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RootSwitcher(pagerState, bg, textColor, accent, onPhotos, onAlbums)
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(50))
                    .background(androidx.compose.ui.graphics.lerp(bg, textColor, .12f)).clickable(onClick = onSearch),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Search, "Search", tint = textColor) }
        }
    }
}

/**
 * The floating Photos/Albums pill, spaced from the reference: 40dp high, 16dp beside a plain label,
 * and 11dp + icon + 7dp + label + 12dp when selected. The pager is read only while laying out and
 * drawing, so a swipe does not recompose anything.
 */
@Composable
private fun RootSwitcher(
    pagerState: androidx.compose.foundation.pager.PagerState, bg: Color, textColor: Color, accent: Color,
    onPhotos: () -> Unit, onAlbums: () -> Unit, modifier: Modifier = Modifier,
) {
    fun progress() = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
    val onPill = MaterialTheme.colorScheme.onSecondary
    val style = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium)
    androidx.compose.ui.layout.Layout(
        content = {
            Box(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.secondary))
            Box(Modifier.clickable(interactionSource = null, indication = null, onClick = onPhotos))
            Box(Modifier.clickable(interactionSource = null, indication = null, onClick = onAlbums))
            androidx.compose.foundation.text.BasicText(
                "Photos", style = style, maxLines = 1,
                color = { androidx.compose.ui.graphics.lerp(textColor, onPill, 1f - progress()) },
            )
            androidx.compose.foundation.text.BasicText(
                "Albums", style = style, maxLines = 1,
                color = { androidx.compose.ui.graphics.lerp(textColor, onPill, progress()) },
            )
            Icon(Icons.Outlined.PhotosTabIcon, null, tint = onPill)
            Icon(Icons.Outlined.AlbumsTabIcon, null, tint = onPill)
        },
        modifier = modifier.clip(RoundedCornerShape(50))
            .background(androidx.compose.ui.graphics.lerp(bg, textColor, .12f)).padding(8.dp),
    ) { measurables, _ ->
        val free = androidx.compose.ui.unit.Constraints()
        val photos = measurables[3].measure(free)
        val albums = measurables[4].measure(free)
        val iconSize = 18.dp.roundToPx()
        val iconSquare = androidx.compose.ui.unit.Constraints.fixed(iconSize, iconSize)
        val photosIcon = measurables[5].measure(iconSquare)
        val albumsIcon = measurables[6].measure(iconSquare)
        val f = progress()
        val height = 40.dp.roundToPx()
        val plain = 32.dp.toPx()
        val extra = 16.dp.toPx()
        val first = (photos.width + plain + extra * (1f - f)).roundToInt()
        val total = (photos.width + albums.width + plain * 2 + extra).roundToInt()
        val pillWidth = (photos.width + (albums.width - photos.width) * f + plain + extra).roundToInt()
        val pill = measurables[0].measure(androidx.compose.ui.unit.Constraints.fixed(pillWidth, height))
        val firstTouch = measurables[1].measure(androidx.compose.ui.unit.Constraints.fixed(first, height))
        val secondTouch = measurables[2].measure(androidx.compose.ui.unit.Constraints.fixed((total - first).coerceAtLeast(0), height))
        layout(total, height) {
            pill.place((first * f).roundToInt(), 0)
            firstTouch.place(0, 0)
            secondTouch.place(first, 0)
            photos.place((16.dp.toPx() + 20.dp.toPx() * (1f - f)).roundToInt(), (height - photos.height) / 2)
            albums.place((first + 16.dp.toPx() + 20.dp.toPx() * f).roundToInt(), (height - albums.height) / 2)
            val iconX = 11.dp.roundToPx()
            val iconY = (height - iconSize) / 2
            photosIcon.placeWithLayer(iconX, iconY) { alpha = 1f - progress() }
            albumsIcon.placeWithLayer(first + iconX, iconY) { alpha = progress() }
        }
    }
}

/** Pictures scroll on underneath a fading shade; the header still takes the touches. */
private fun Modifier.headerShade(bg: Color): Modifier = this
    .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to bg.copy(alpha = .78f), .75f to bg.copy(alpha = .55f), 1f to bg.copy(alpha = 0f)))
    .pointerInput(Unit) { detectTapGestures { } }

@Composable
private fun SubPageHeader(title: String, showGrid: Boolean, closeIcon: Boolean = false, textColor: Color, overlay: Boolean = false, onBack: () -> Unit, onGrid: () -> Unit, choices: List<String> = emptyList(), onChoice: (Int) -> Unit = {}) {
    val bg = MaterialTheme.colorScheme.background
    var listOpen by remember { mutableStateOf(false) }
    val backing = if (overlay) Modifier.headerShade(bg) else Modifier.background(bg)
    Row(Modifier.fillMaxWidth().then(backing).windowInsetsPadding(WindowInsets.statusBars).height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(if (closeIcon) Icons.Outlined.Close else BackChevron, contentDescription = if (closeIcon) "Close" else "Back", tint = textColor) }
        Box(Modifier.weight(1f)) {
            Row(Modifier.clickable(enabled = choices.isNotEmpty()) { listOpen = true }, verticalAlignment = Alignment.CenterVertically) {
                Text(title, modifier = Modifier.weight(1f, fill = false), color = textColor, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (choices.isNotEmpty()) Icon(Icons.Outlined.KeyboardArrowDown, "Switch Album", tint = textColor)
            }
            DropdownMenu(expanded = listOpen, onDismissRequest = { listOpen = false }) {
                choices.forEachIndexed { index, name -> DropdownMenuItem(text = { Text(name) }, onClick = { listOpen = false; onChoice(index) }) }
            }
        }
    }
}

@Composable
private fun SelectionTopBar(count: Int, allSelected: Boolean, onClear: () -> Unit, onToggleAll: () -> Unit, bg: Color, textColor: Color, accent: Color) {
    Row(Modifier.fillMaxWidth().background(bg).windowInsetsPadding(WindowInsets.statusBars).height(64.dp).padding(start = 10.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onToggleAll, modifier = Modifier.size(46.dp)) {
            Box(Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(accent), contentAlignment = Alignment.Center) {
                Icon(if (allSelected) Icons.Outlined.Check else Icons.Outlined.Remove, contentDescription = "Select All", tint = Color.Black, modifier = Modifier.size(19.dp))
            }
        }
        Text("$count selected", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, color = textColor, fontSize = 19.sp, fontWeight = FontWeight.Medium)
        IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, contentDescription = "Clear Selection", tint = textColor) }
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

/** Everything the grid looks up by, worked out once for a list and reused when it is opened again. */
private class GridData(val photos: List<PhotoItem>, val columns: Int, val recent: Boolean) {
    val groups: List<PhotoGroup> = if (photos.isEmpty()) emptyList() else if (recent) groupRecent(photos) else groupPhotos(photos, columns)
    val byId: Map<String, PhotoItem> = photos.associateBy { it.id }
    val orderedIds: List<String> = groups.flatMap { g -> g.photos.map { it.id } }
    val indexById: Map<String, Int> = orderedIds.withIndex().associate { it.value to it.index }
    val groupStarts = IntArray(groups.size)
    val itemIndexById = HashMap<String, Int>()
    val tileRowsBefore = IntArray(groups.size + 1)
    init {
        var next = 0
        var rows = 0
        groups.forEachIndexed { i, g ->
            groupStarts[i] = next++
            g.photos.forEach { itemIndexById[it.id] = next++ }
            tileRowsBefore[i] = rows
            rows += (g.photos.size + columns - 1) / columns
        }
        tileRowsBefore[groups.size] = rows
    }
}

private object GridCache {
    private val kept = ArrayList<GridData>()
    @Synchronized fun find(photos: List<PhotoItem>, columns: Int, recent: Boolean): GridData? =
        kept.firstOrNull { it.photos === photos && it.columns == columns && it.recent == recent }
    @Synchronized fun put(data: GridData) {
        kept.add(0, data)
        while (kept.size > 6) kept.removeAt(kept.lastIndex)
    }
}

@Composable
private fun PhotoGrid(
    peek: PeekState? = null, canGlide: Boolean = false, onEmptyLong: (() -> Unit)? = null, onEmptyTap: () -> Unit = {}, onEnlarge: (PhotoItem) -> Unit = {},
    externalState: androidx.compose.foundation.lazy.grid.LazyGridState? = null, showEmpty: Boolean = true, photos: List<PhotoItem>, columns: Int, selected: Set<String>, hiddenIds: Set<String>, onTileBounds: (String, Rect?) -> Unit, selectionMode: Boolean, topSpacer: Dp, bottomSpace: Dp, muted: Color, textColor: Color, accent: Color, line: Color, onTap: (PhotoItem) -> Unit, onLong: (PhotoItem) -> Unit, onDate: (List<PhotoItem>) -> Unit, onZoomColumns: (Int) -> Unit, onScroll: (Float) -> Unit, collapsedHeader: Dp? = null, reveal: RevealRequest? = null, elastic: Elastic = rememberElastic(), recent: Boolean = false, onSource: ((PhotoGroup) -> Unit)? = null) {
    var loadedData by remember { mutableStateOf(GridCache.find(photos, columns, recent) ?: GridData(emptyList(), columns, recent)) }
    LaunchedEffect(photos, columns, recent) {
        loadedData = GridCache.find(photos, columns, recent)
            ?: withContext(Dispatchers.Default) { GridData(photos, columns, recent) }.also { GridCache.put(it) }
    }
    // everything below must see the same list: the row tables are built from it, and reading the live
    // state from a stale lambda after a column change indexed past them
    val data = loadedData.takeIf { it.photos === photos && it.columns == columns && it.recent == recent }
        ?: GridCache.find(photos, columns, recent) ?: loadedData
    val groups = data.groups
    val state = externalState ?: rememberLazyGridState()
    val density = LocalDensity.current
    // long press, then glide: selects the whole range from the first photo to the finger and un-selects it again when gliding back
    val tileRects = remember { HashMap<String, Rect>() }
    val photosById = data.byId
    val orderedIds = data.orderedIds
    val indexById = data.indexById
    var gridRect by remember { mutableStateOf(Rect.Zero) }
    var dragSelecting by remember { mutableStateOf(false) }
    var dragPointer by remember { mutableStateOf(Offset.Zero) }
    var dragSelectEndedAt by remember { mutableLongStateOf(0L) }
    val glide = remember { GlideSelection() }
    val onLongNow by rememberUpdatedState(onLong)
    val onTapNow by rememberUpdatedState(onTap)
    val selectedNow by rememberUpdatedState(selected)
    val selectingNow by rememberUpdatedState(selectionMode)
    val canGlideNow by rememberUpdatedState(canGlide)
    val onEmptyLongNow by rememberUpdatedState(onEmptyLong)
    val onEmptyTapNow by rememberUpdatedState(onEmptyTap)
    val topSpacerNow by rememberUpdatedState(topSpacer)
    val photosByIdNow by rememberUpdatedState(photosById)
    val orderedNow by rememberUpdatedState(orderedIds)
    val indexNow by rememberUpdatedState(indexById)
    val gridRectNow by rememberUpdatedState(gridRect)
    val photosNow by rememberUpdatedState(photos)
    val hostView = androidx.compose.ui.platform.LocalView.current
    val hostContext = androidx.compose.ui.platform.LocalContext.current
    val gridHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun dragOut(): Boolean {
        val list = photosNow.filter { it.id in selectedNow }
        if (list.isEmpty()) return false
        return startPhotoDrag(hostView, hostContext, list)
    }
    val trackedBounds: (String, Rect?) -> Unit = { id, rect ->
        if (rect == null) tileRects.remove(id) else tileRects[id] = rect
        onTileBounds(id, rect)
    }
    fun updateGlide() {
        if (glide.anchor < 0) return
        if (!glide.ready) {
            // entering selection mode changes the top bar height and moves the tiles; remember by how much
            if (System.currentTimeMillis() - glide.startMs < 120L) return
            val now = tileRects[glide.hitId]
            glide.shift = if (now != null) now.topLeft - glide.startRect.topLeft else Offset.Zero
            glide.ready = true
        }
        if (!glide.moved) {
            if ((dragPointer - glide.startPointer).getDistance() < with(density) { 8.dp.toPx() }) return
            glide.moved = true
        }
        val p = dragPointer + glide.shift
        var target = -1
        var bestD = Float.MAX_VALUE
        for ((id, r) in tileRects) {
            val idx = indexNow[id] ?: continue
            if (r.contains(p)) { target = idx; break }
            val d = (r.center - p).getDistanceSquared()
            if (d < bestD) { bestD = d; target = idx }
        }
        if (target < 0) return
        val ids = orderedNow
        val lo = minOf(glide.anchor, target)
        val hi = minOf(maxOf(glide.anchor, target), ids.lastIndex)
        val want = HashSet<String>()
        for (i in lo..hi) { val id = ids[i]; if (id !in glide.base) want.add(id) }
        for (id in want) if (id !in glide.applied) photosByIdNow[id]?.let { onLongNow(it) }
        for (id in glide.applied.toList()) if (id !in want) photosByIdNow[id]?.let { onTapNow(it) }
        glide.applied.clear()
        glide.applied.addAll(want)
    }
    LaunchedEffect(dragSelecting) {
        var velocity = 0f
        var last = withFrameNanos { it }
        while (dragSelecting) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, .05f)
            last = now
            val y = dragPointer.y
            val edge = with(density) { 110.dp.toPx() }
            val top = gridRect.top + with(density) { topSpacer.toPx() }
            val maxSpeed = with(density) { 900.dp.toPx() }
            val target = when {
                y < top + edge * .5f -> -Math.pow(((top + edge * .5f - y) / (edge * .5f)).coerceIn(0f, 1f).toDouble(), 1.6).toFloat() * maxSpeed
                y > gridRect.bottom - edge -> Math.pow(((y - (gridRect.bottom - edge)) / edge).coerceIn(0f, 1f).toDouble(), 1.6).toFloat() * maxSpeed
                else -> 0f
            }
            // ease towards the target speed instead of jumping to it
            velocity += (target - velocity) * (1f - kotlin.math.exp(-10f * dt))
            if (kotlin.math.abs(velocity) > 2f && glide.ready && glide.moved) state.scrollBy(velocity * dt)
            updateGlide()
        }
    }
    val groupStarts = data.groupStarts
    val itemIndexById = data.itemIndexById
    fun headerPx(): Float {
        val collapsed = collapsedHeader ?: return with(density) { topSpacer.toPx() }
        val scrollPx = if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE
        val p = (scrollPx / with(density) { 96.dp.toPx() }).coerceIn(0f, 1f)
        return with(density) { topSpacer.toPx() + (collapsed.toPx() - topSpacer.toPx()) * p }
    }
    val tileRowsBefore = data.tileRowsBefore
    val rowMetrics = remember { floatArrayOf(0f, 0f) }   // heading height, tile row stride
    fun updateRowMetrics() {
        val info = state.layoutInfo
        val gap = info.mainAxisItemSpacing
        info.visibleItemsInfo.firstOrNull { groupStarts.binarySearch(it.index) >= 0 }?.let { rowMetrics[0] = (it.size.height + gap).toFloat() }
        info.visibleItemsInfo.firstOrNull { groupStarts.binarySearch(it.index) < 0 }?.let { rowMetrics[1] = (it.size.height + gap).toFloat() }
        if (rowMetrics[0] == 0f) rowMetrics[0] = with(density) { 48.dp.toPx() }
        if (rowMetrics[1] == 0f) rowMetrics[1] = with(density) { 120.dp.toPx() }
    }
    fun scrollMaxPx(): Float {
        updateRowMetrics()
        val info = state.layoutInfo
        val content = groups.size * rowMetrics[0] + tileRowsBefore[groups.size] * rowMetrics[1]
        return (content - (info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding)).coerceAtLeast(0f)
    }
    fun gridFraction(): Float {
        if (groups.isEmpty()) return 0f
        val firstIndex = state.firstVisibleItemIndex
        val max = scrollMaxPx()
        if (max <= 0f) return 0f
        val g = groupStarts.indexOfLast { it <= firstIndex }.coerceAtLeast(0)
        val k = firstIndex - groupStarts[g]
        val within = if (k == 0) 0f else rowMetrics[0] + ((k - 1) / columns) * rowMetrics[1]
        val px = g * rowMetrics[0] + tileRowsBefore[g] * rowMetrics[1] + within + state.firstVisibleItemScrollOffset
        return (px / max).coerceIn(0f, 1f)
    }
    fun scrollToFraction(f: Float) {
        if (groups.isEmpty()) return
        val target = f * scrollMaxPx()
        var g = 0
        while (g < groups.size - 1 && (g + 1) * rowMetrics[0] + tileRowsBefore[g + 1] * rowMetrics[1] <= target) g++
        val local = target - (g * rowMetrics[0] + tileRowsBefore[g] * rowMetrics[1])
        if (local < rowMetrics[0]) { state.requestScrollToItem(groupStarts[g], local.toInt()); return }
        val rowsInGroup = ((groups[g].photos.size + columns - 1) / columns - 1).coerceAtLeast(0)
        val row = ((local - rowMetrics[0]) / rowMetrics[1]).toInt().coerceIn(0, rowsInGroup)
        state.requestScrollToItem(groupStarts[g] + 1 + row * columns, (local - rowMetrics[0] - row * rowMetrics[1]).toInt().coerceAtLeast(0))
    }
    fun sectionLabel(): String? {
        if (groups.isEmpty()) return null
        val items = state.layoutInfo.visibleItemsInfo
        val line = headerPx() + with(density) { 4.dp.toPx() }
        val item = items.firstOrNull { it.offset.y + it.size.height > line } ?: items.firstOrNull() ?: return null
        return groups[groupStarts.indexOfLast { it <= item.index }.coerceAtLeast(0)].title
    }
    // coming back from the viewer: if the last photo seen is off screen, scroll so it sits where the first one did
    LaunchedEffect(reveal?.nonce) {
        val request = reveal ?: return@LaunchedEffect
        val itemIndex = itemIndexById[request.photoId] ?: return@LaunchedEffect
        val rect = tileRects[request.photoId]
        val minTop = gridRect.top + with(density) { topSpacer.toPx() }
        if (rect != null && rect.top >= minTop - 1f && rect.bottom <= gridRect.bottom + 1f) return@LaunchedEffect
        state.scrollToItem(itemIndex)
        kotlinx.coroutines.withTimeoutOrNull(400) { while (tileRects[request.photoId] == null) withFrameNanos { } }
        val now = tileRects[request.photoId]?.top ?: return@LaunchedEffect
        state.scrollBy(now - request.targetTop)
    }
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
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state,
            userScrollEnabled = !pinching,
            modifier = Modifier.fillMaxSize().elastic(elastic, collapsedHeader != null).onGloballyPositioned { gridRect = it.boundsInRoot() }.pointerInput(Unit) {
                awaitEachGesture {
                    val pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial
                    val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
                    val rootDown = gridRectNow.topLeft + down.position
                    val hitId = tileRects.entries.firstOrNull { it.value.contains(rootDown) }?.key
                    // empty space only counts below the header, and only while not already selecting
                    if (hitId == null && (selectingNow || onEmptyLongNow == null || down.position.y < topSpacerNow.toPx())) return@awaitEachGesture
                    val slop = viewConfiguration.touchSlop
                    val early = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var outcome = 0
                        while (outcome == 0) {
                            val event = awaitPointerEvent(pass)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || event.changes.count { it.pressed } > 1) outcome = 1
                            else if (!change.pressed) outcome = 1
                            else if ((change.position - down.position).getDistance() > slop) outcome = 1
                        }
                        outcome
                    }
                    if (early != null) return@awaitEachGesture
                    if (hitId == null) {
                        gridHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        onEmptyLongNow?.invoke()
                        // swallow the rest of the touch so lifting does not also tap something
                        do {
                            val change = awaitPointerEvent(pass).changes.firstOrNull { it.id == down.id }
                            change?.consume()
                        } while (change != null && change.pressed)
                        dragSelectEndedAt = System.currentTimeMillis()
                        return@awaitEachGesture
                    }
                    val item = photosByIdNow[hitId] ?: return@awaitEachGesture
                    // in selection mode, holding the enlarge button (bottom right corner) opens the preview
                    val tile = tileRects[hitId]
                    val corner = 32.dp.toPx()
                    val onEnlargeButton = selectingNow && tile != null && rootDown.x >= tile.right - corner && rootDown.y >= tile.bottom - corner
                    if (hitId in selectedNow && !onEnlargeButton) {
                        // an already selected photo: pick the selection up and drag it into another app
                        dragOut()
                        return@awaitEachGesture
                    }
                    if (onEnlargeButton || !selectingNow || !(canGlideNow && selectedNow.isEmpty())) {
                        // outside selection mode a hold previews; inside it, a spent glide does nothing
                        val preview = if (selectingNow && !onEnlargeButton) null else peek
                        if (!selectingNow && preview == null) return@awaitEachGesture
                        if (preview != null) {
                            gridHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            preview.open(item, photosNow, tileRects[hitId] ?: Rect.Zero)
                        }
                        var lifted = false
                        try {
                            while (true) {
                                val change = awaitPointerEvent(pass).changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                preview?.move(gridRectNow.topLeft + change.position)
                                if (!change.pressed) { lifted = true; break }
                            }
                        } finally {
                            dragSelectEndedAt = System.currentTimeMillis()
                            preview?.release(lifted)
                        }
                        return@awaitEachGesture
                    }
                    gridHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    onLongNow(item)
                    glide.anchor = indexNow[hitId] ?: -1
                    glide.base = HashSet(selectedNow)
                    glide.applied.clear()
                    glide.hitId = hitId
                    glide.startRect = tileRects[hitId] ?: Rect.Zero
                    glide.startPointer = rootDown
                    glide.startMs = System.currentTimeMillis()
                    glide.ready = false
                    glide.moved = false
                    glide.shift = Offset.Zero
                    dragPointer = rootDown
                    dragSelecting = true
                    do {
                        val event = awaitPointerEvent(pass)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change != null) {
                            change.consume()
                            dragPointer = gridRectNow.topLeft + change.position
                            updateGlide()
                        }
                    } while (change != null && change.pressed)
                    dragSelecting = false
                    dragSelectEndedAt = System.currentTimeMillis()
                    glide.anchor = -1
                }
            }.pointerInput(selectionMode) {
                if (!selectionMode) return@pointerInput
                detectTapGestures { tap ->
                    val info = state.layoutInfo
                    val slack = 4.dp.toPx()
                    val y = tap.y - info.beforeContentPadding
                    val onItem = info.visibleItemsInfo.any {
                        tap.x >= it.offset.x - slack && tap.x <= it.offset.x + it.size.width + slack &&
                            y >= it.offset.y - slack && y <= it.offset.y + it.size.height + slack
                    }
                    if (!onItem && tap.y > topSpacerNow.toPx()) onEmptyTapNow()
                }
            }.pointerInput(selectionMode) {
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
                if (showEmpty) item(span = { GridItemSpan(maxLineSpan) }, key = "empty", contentType = "empty") {
                    Text("Nothing here yet.", modifier = Modifier.fillMaxWidth().padding(top = 60.dp, bottom = 60.dp), color = muted, textAlign = TextAlign.Center)
                }
            } else groups.forEachIndexed { groupIndex, group ->
                item(span = { GridItemSpan(maxLineSpan) }, key = "heading-${group.key}", contentType = "heading") {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp).heightIn(min = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(group.title, modifier = Modifier.weight(1f), color = muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        group.source?.let { Text("From $it ›", color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp).clickable(enabled = onSource != null && !selectionMode) { onSource?.invoke(group) }.padding(horizontal = 10.dp, vertical = 4.dp)) }
                        if (selectionMode) {
                            val allSelected = selected.size >= group.photos.size && group.photos.all { it.id in selected }
                            Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).border(1.5.dp, if (allSelected) accent else muted, RoundedCornerShape(5.dp)).background(if (allSelected) accent else Color.Transparent).clickable { onDate(group.photos) }, contentAlignment = Alignment.Center) {
                                if (allSelected) Icon(Icons.Outlined.Check, contentDescription = "Select Date", tint = Color.Black, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
                items(group.photos, key = { it.id }, contentType = { "photo" }) { item ->
                    PhotoTile(item, selected = item.id in selected, showCheckbox = selectionMode, hidden = item.id in hiddenIds, accent = accent, onBounds = trackedBounds, onClick = { if (System.currentTimeMillis() - pinchEndedAt >= 400L && System.currentTimeMillis() - dragSelectEndedAt >= 350L) onTap(item) }, onLongClick = {}, onEnlarge = { if (System.currentTimeMillis() - pinchEndedAt >= 400L && System.currentTimeMillis() - dragSelectEndedAt >= 350L) onEnlarge(item) })
                }
            }
        }
        FastScrollBar(
            visible = { state.canScrollForward || state.canScrollBackward },
            positionKey = { state.firstVisibleItemIndex * 100000 + state.firstVisibleItemScrollOffset },
            fraction = { gridFraction() },
            label = { sectionLabel() },
            topPx = { headerPx() }, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + bottomSpace,
            onDragTo = { f -> scrollToFraction(f) },
            muted = muted, accent = accent,
        )
    }
}

@Composable
private fun PhotoTile(item: PhotoItem, selected: Boolean, showCheckbox: Boolean, hidden: Boolean, accent: Color, onBounds: (String, Rect?) -> Unit, onClick: () -> Unit, onLongClick: () -> Unit, onEnlarge: () -> Unit) {
    val scale by animateFloatAsState(if (selected) .86f else 1f, label = "tile-scale")
    val thumbContext = androidx.compose.ui.platform.LocalContext.current
    val isVideo = item.isVideo
    val initialModel = remember(item.id, item.modifiedAtMillis) {
        if (isVideo) com.mygallery.offline.data.ThumbnailCache.fileFor(thumbContext, item).takeIf { it.length() > 0L }
        else com.mygallery.offline.data.ThumbnailCache.modelFor(thumbContext, item)
    }
    val model by produceState<File?>(initialModel, item.id, item.modifiedAtMillis) {
        if (isVideo && value == null) value = withContext(Dispatchers.IO) {
            com.mygallery.offline.data.ThumbnailCache.generate(thumbContext, item)
            com.mygallery.offline.data.ThumbnailCache.fileFor(thumbContext, item).takeIf { it.length() > 0L }
        }
    }
    val duration by produceState(if (isVideo) VideoDurations.peek(thumbContext, item) else null, item.id, item.modifiedAtMillis) {
        if (isVideo && value == null) value = withContext(Dispatchers.IO) { VideoDurations.load(thumbContext, item) }
    }
    DisposableEffect(item.id) { onDispose { onBounds(item.id, null) } }
    Box(Modifier.aspectRatio(1f).background(if (selected && !hidden) Color(0x4D808080) else Color.Transparent).combinedClickable(onClick = onClick).onGloballyPositioned { onBounds(item.id, it.boundsInRoot()) }, contentAlignment = Alignment.Center) {
        if (!hidden) {
            val bigAnimated = com.mygallery.offline.data.MediaTypes.isAnimated(item.extension)
            AsyncImage(model = if (bigAnimated) remember(item.id) { staticFrameRequest(thumbContext, File(item.path)) } else model, contentDescription = item.displayName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(scale).clip(if (selected) RoundedCornerShape(10.dp) else RoundedCornerShape(0.dp)))
            if (isVideo) Box(Modifier.align(Alignment.Center).size(30.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Video", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            val binnedAt = item.trashedAtMillis
            if (item.isTrashed && binnedAt != null) {
                val day = 24L * 60L * 60L * 1000L
                val left = ((binnedAt + GalleryRepository.BIN_RETENTION_MILLIS - System.currentTimeMillis() + day - 1) / day).coerceAtLeast(1L)
                Text(
                    if (left == 1L) "1 Day" else "$left Days", color = Color.White, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1,
                    modifier = Modifier.align(Alignment.BottomStart).padding(if (selected) 10.dp else 4.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x99000000)).padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
            val length = duration
            if (isVideo && length != null) Text(
                VideoDurations.label(length), color = Color.White, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1,
                modifier = Modifier.align(if (item.isTrashed) { if (showCheckbox) Alignment.TopStart else Alignment.BottomEnd } else if (showCheckbox) Alignment.BottomStart else Alignment.BottomEnd).padding(if (selected) 10.dp else 4.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x99000000)).padding(horizontal = 4.dp, vertical = 1.dp),
            )
            if (showCheckbox) {
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).clip(RoundedCornerShape(5.dp)).border(2.dp, Color.White, RoundedCornerShape(5.dp)).background(if (selected) accent else Color.Transparent), contentAlignment = Alignment.Center) {
                    if (selected) Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = Color.Black, modifier = Modifier.size(13.dp))
                }
                Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).size(24.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).clickable(onClick = onEnlarge), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Fullscreen, contentDescription = "Enlarge", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun AlbumListScreen(externalState: androidx.compose.foundation.lazy.LazyListState? = null, onReorder: (List<String>, List<String>) -> Unit = { _, _ -> }, onToast: (String) -> Unit = {}, entries: List<AlbumEntry>, dockOrder: List<String>, manualOrder: List<String>, sortId: String, inOtherScreen: Boolean, selected: Set<String>, selectedMode: Boolean, topSpacer: Dp, bg: Color, textColor: Color, muted: Color, accent: Color, line: Color, binCount: Int, onOpen: (AlbumEntry, Boolean) -> Unit, onLong: (AlbumEntry) -> Unit, onOpenOther: () -> Unit, onOpenBin: () -> Unit, onTapSort: () -> Unit, onScroll: (Float) -> Unit, pickerMode: Boolean = false, collapsedHeader: Dp? = null, elastic: Elastic = rememberElastic(), onEmptyTap: () -> Unit = {}, allPhotos: List<PhotoItem> = emptyList(), onOpenCleanup: () -> Unit = {}) {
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
        GalleryAlbumSortIds.MANUAL -> source.sortedBy { entry -> manualOrder.indexOfFirst { it in entry.folders }.let { index -> if (index < 0) Int.MAX_VALUE else index } }
        else -> source
    }
    val dockEntries = remember(entries, regular, dockOrder, manualOrder, sortId, inOtherScreen) {
        if (inOtherScreen) emptyList<AlbumEntry>() else {
            val matching = dockOrder.mapNotNull { id -> if (id == GalleryAlbumIds.ALL_PHOTOS) null else regular.firstOrNull { it.id == id || id in it.folders } }
            (listOf(AlbumEntry(GalleryAlbumIds.ALL_PHOTOS, "All", "__ALL__", emptyList())) + (if (sortId == GalleryAlbumSortIds.MANUAL) matching else sortSection(matching)).distinctBy { it.id })
        }
    }
    val undocked = remember(regular, dockEntries) { regular.filterNot { e -> dockEntries.any { it.path == e.path } } }
    val sortedMore = remember(undocked, manualOrder, sortId) { sortSection(undocked) }
    val sortedOther = remember(other, manualOrder, sortId) { sortSection(other) }
    val shownOther = if (inOtherScreen) sortedOther else emptyList()
    val dockWithAll = remember(dockEntries, allPhotos) { dockEntries.map { if (it.id == GalleryAlbumIds.ALL_PHOTOS) it.copy(photos = allPhotos) else it } }
    val otherEntry = remember(sortedOther) { AlbumEntry("__OTHER__", "Other Albums", "__OTHER__", sortedOther.flatMap { it.photos }, true, sortedOther.take(4), sortedOther.size) }
    val moreForBoard = sortedMore
    val dockItems = remember(dockWithAll) { dockWithAll.drop(1) }
    var viewport by remember { mutableStateOf(Rect.Zero) }
    val onEmptyTapNow by rememberUpdatedState(onEmptyTap)
    Box(Modifier.fillMaxSize().onGloballyPositioned { viewport = it.boundsInRoot() }.pointerInput(selectedMode) {
        if (selectedMode) detectTapGestures { onEmptyTapNow() }
    }) {
        LazyColumn(state = scrollState, modifier = Modifier.fillMaxSize().elastic(elastic, collapsedHeader != null), contentPadding = PaddingValues(top = topSpacer, bottom = if (selectedMode) 78.dp else if (collapsedHeader != null) 88.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 8.dp)) {
            if (!inOtherScreen) {
                item(key = "board") {
                    AlbumsBoard(
                        allEntry = dockWithAll.first(), dockItems = dockItems, moreItems = moreForBoard,
                        otherEntry = if (pickerMode && sortedOther.isEmpty()) null else otherEntry,
                        sortId = sortId, selected = selected, selectedMode = selectedMode, pickerMode = pickerMode,
                        textColor = textColor, muted = muted, accent = accent, line = line, binCount = binCount,
                        viewport = { viewport }, topSpacer = topSpacer, scrollState = scrollState,
                        onOpen = onOpen, onLong = onLong, onOpenOther = onOpenOther, onOpenBin = onOpenBin,
                        dockOrder = dockOrder, manualOrder = manualOrder, onReorder = onReorder, onToast = onToast,
                        onOpenCleanup = onOpenCleanup,
                    )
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
        val listDensity = LocalDensity.current
        fun listMaxOffset(): Float {
            val info = scrollState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull() ?: return 0f
            return (item.size - (info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding)).toFloat().coerceAtLeast(0f)
        }
        FastScrollBar(
            visible = { listMaxOffset() > with(listDensity) { 40.dp.toPx() } },
            positionKey = { scrollState.firstVisibleItemScrollOffset },
            fraction = { val max = listMaxOffset(); if (max <= 0f) 0f else (scrollState.firstVisibleItemScrollOffset / max).coerceIn(0f, 1f) },
            label = { null },
            topPx = {
                val collapsed = collapsedHeader
                val expanded = with(listDensity) { topSpacer.toPx() }
                if (collapsed == null) expanded else {
                    val p = (scrollState.firstVisibleItemScrollOffset.toFloat() / with(listDensity) { 96.dp.toPx() }).coerceIn(0f, 1f)
                    expanded + (with(listDensity) { collapsed.toPx() } - expanded) * p
                }
            },
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + (if (selectedMode) 78.dp else if (collapsedHeader != null) 88.dp else 8.dp),
            onDragTo = { f -> scrollState.requestScrollToItem(0, (f * listMaxOffset()).toInt()) },
            muted = muted, accent = accent,
        )
    }
}

private class AlbumCell(val key: String, val entry: AlbumEntry?, val fixed: Int)

private class BoardWork(
    val entry: AlbumEntry, val dock: List<AlbumEntry>, val more: List<AlbumEntry>,
    val gapZone: Int, val gapIndex: Int, val originZone: Int, val originIndex: Int,
)

private class BoardGeo {
    var dockCells: List<AlbumCell> = emptyList()
    var moreCells: List<AlbumCell> = emptyList()
    var pad = 0f
    var gap = 0f
    var cellW = 0f
    var cellH = 0f
    var tileH = 0f
    var dockTop = 0f
    var dockBottom = 0f
    var moreTop = 0f
    fun cells(zone: Int) = if (zone == 0) dockCells else moreCells
    fun pos(zone: Int, index: Int) = Offset(pad + (index % 3) * (cellW + gap), (if (zone == 0) dockTop else moreTop) + (index / 3) * tileH)
    fun rect(zone: Int, index: Int): Rect { val o = pos(zone, index); return Rect(o.x, o.y, o.x + cellW, o.y + cellH) }
    fun hitIn(zone: Int, p: Offset, margin: Float): Int {
        val list = cells(zone)
        for (i in list.indices) if (rect(zone, i).inflate(margin).contains(p)) return i
        return -1
    }
    fun nearest(zone: Int, p: Offset): Int {
        var best = 0
        var bestD = Float.MAX_VALUE
        cells(zone).indices.forEach { i ->
            val d = (rect(zone, i).center - p).getDistanceSquared()
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }
}

@Composable
private fun AlbumsBoard(
    allEntry: AlbumEntry, dockItems: List<AlbumEntry>, moreItems: List<AlbumEntry>, otherEntry: AlbumEntry?,
    sortId: String, selected: Set<String>, selectedMode: Boolean, pickerMode: Boolean,
    textColor: Color, muted: Color, accent: Color, line: Color, binCount: Int,
    viewport: () -> Rect, topSpacer: Dp, scrollState: androidx.compose.foundation.lazy.LazyListState,
    onOpen: (AlbumEntry, Boolean) -> Unit, onLong: (AlbumEntry) -> Unit, onOpenOther: () -> Unit, onOpenBin: () -> Unit,
    dockOrder: List<String>, manualOrder: List<String>, onReorder: (List<String>, List<String>) -> Unit, onToast: (String) -> Unit,
    onOpenCleanup: () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dp = density.density
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val labelPx = remember(density.density, density.fontScale) {
        val nameH = measurer.measure("Mg", androidx.compose.ui.text.TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)).size.height
        val countH = measurer.measure("Mg", androidx.compose.ui.text.TextStyle(fontSize = 12.sp, lineHeight = 15.sp)).size.height
        nameH + countH + 14f * dp
    }
    var boardOrigin by remember { mutableStateOf(Offset.Zero) }
    var fingerRoot by remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    var work by remember { mutableStateOf<BoardWork?>(null) }
    var armedId by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Pair<List<AlbumEntry>, List<AlbumEntry>>?>(null) }
    var dropping by remember { mutableStateOf(false) }
    var dropFrom by remember { mutableStateOf(Offset.Zero) }
    var dropTo by remember { mutableStateOf(Offset.Zero) }
    val dropProgress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(dockItems, moreItems) { pending = null }
    val geo = remember { BoardGeo() }
    val currentWork = work
    val baseDock = pending?.first ?: dockItems
    val baseMore = pending?.second ?: moreItems
    fun cellsWithGap(list: List<AlbumEntry>, zone: Int): List<AlbumCell> {
        val cells = list.map { AlbumCell(it.id, it, 0) }.toMutableList()
        if (currentWork != null && currentWork.gapZone == zone) cells.add(currentWork.gapIndex.coerceIn(0, cells.size), AlbumCell("gap", null, 0))
        return cells
    }
    val dockCells = listOf(AlbumCell(allEntry.id, allEntry, 1)) + cellsWithGap(currentWork?.dock ?: baseDock, 0)
    val moreCells = cellsWithGap(currentWork?.more ?: baseMore, 1) + (if (otherEntry != null) listOf(AlbumCell("__OTHER__", otherEntry, 2)) else emptyList())
    geo.dockCells = dockCells
    geo.moreCells = moreCells
    val onOpenNow by rememberUpdatedState(onOpen)
    val onLongNow by rememberUpdatedState(onLong)
    val onOpenOtherNow by rememberUpdatedState(onOpenOther)
    val selectedModeNow by rememberUpdatedState(selectedMode)
    val sortNow by rememberUpdatedState(sortId)
    val dockOrderNow by rememberUpdatedState(dockOrder)
    val manualNow by rememberUpdatedState(manualOrder)
    val reorderNow by rememberUpdatedState(onReorder)
    val toastNow by rememberUpdatedState(onToast)
    val viewportNow by rememberUpdatedState(viewport)

    fun retarget() {
        val w = work ?: return
        val p = fingerRoot - boardOrigin
        val zone = if (p.y < (geo.dockBottom + geo.moreTop) / 2f) 0 else 1
        var hit = geo.hitIn(zone, p, 6f * dp)
        if (hit < 0) hit = geo.nearest(zone, p)
        val cells = geo.cells(zone)
        val cell = cells.getOrNull(hit) ?: return
        val list = if (zone == 0) w.dock else w.more
        val n = list.size
        val g = if (w.gapZone == zone) w.gapIndex else -1
        val t = when (cell.fixed) {
            1 -> 0
            2 -> n
            else -> if (zone == 0) hit - 1 else hit
        }
        if (cell.entry == null && cell.key == "gap") return
        val newIndex = minOf(t, n)
        if (g >= 0 && newIndex == g) return
        if (zone == w.gapZone && newIndex == w.gapIndex) return
        work = BoardWork(w.entry, w.dock, w.more, zone, newIndex, w.originZone, w.originIndex)
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
    }

    suspend fun finishDrag() {
        val w = work ?: return
        var gapZone = w.gapZone
        var gapIndex = w.gapIndex
        var revert = false
        if (sortNow != GalleryAlbumSortIds.MANUAL && gapZone == w.originZone) {
            revert = true
            gapZone = w.originZone
            gapIndex = w.originIndex
            work = BoardWork(w.entry, w.dock, w.more, gapZone, gapIndex, w.originZone, w.originIndex)
            toastNow("Choose Manually to reorder albums")
        }
        val slotIndex = if (gapZone == 0) gapIndex + 1 else gapIndex
        dropFrom = fingerRoot - boardOrigin - grab
        dropTo = geo.pos(gapZone, slotIndex)
        dropping = true
        dropProgress.snapTo(0f)
        dropProgress.animateTo(1f, androidx.compose.animation.core.tween(230, easing = androidx.compose.animation.core.CubicBezierEasing(.2f, .8f, .2f, 1f)))
        if (!revert) {
            val dockFinal = w.dock.toMutableList()
            val moreFinal = w.more.toMutableList()
            if (gapZone == 0) dockFinal.add(gapIndex.coerceIn(0, dockFinal.size), w.entry) else moreFinal.add(gapIndex.coerceIn(0, moreFinal.size), w.entry)
            pending = dockFinal to moreFinal
            if (gapZone == 0) {
                reorderNow(listOf(GalleryAlbumIds.ALL_PHOTOS) + dockFinal.map { it.id }, manualNow.filter { it != w.entry.path })
                if (w.originZone != 0) toastNow("Pinned")
            } else {
                reorderNow(listOf(GalleryAlbumIds.ALL_PHOTOS) + dockOrderNow.filter { it != w.entry.id && it != GalleryAlbumIds.ALL_PHOTOS }, moreFinal.map { it.path })
                if (w.originZone == 0) toastNow("Moved to More Albums")
            }
        }
        work = null
        dropping = false
    }

    // auto-scroll while an album is held near the top or bottom edge
    LaunchedEffect(work != null && !dropping) {
        while (work != null && !dropping) {
            val v = viewportNow()
            val topEdge = v.top + with(density) { topSpacer.toPx() }
            val y = fingerRoot.y
            val zone = 110f * dp
            val speed = when {
                y < topEdge + zone * .4f -> -(topEdge + zone * .4f - y) / (zone * .4f) * 16f
                y > v.bottom - zone -> (y - (v.bottom - zone)) / zone * 16f
                else -> 0f
            }
            if (speed != 0f) {
                scrollState.scrollBy(speed * dp / 2f)
                retarget()
            }
            kotlinx.coroutines.delay(16)
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val boardW = constraints.maxWidth.toFloat()
        geo.pad = 16f * dp
        geo.gap = 12f * dp
        geo.cellW = (boardW - 2f * geo.pad - 2f * geo.gap) / 3f
        geo.cellH = geo.cellW + maxOf(labelPx, 46f * dp)
        geo.tileH = geo.cellH + 8f * dp
        geo.dockTop = 8f * dp
        geo.dockBottom = geo.dockTop + kotlin.math.ceil(dockCells.size / 3f) * geo.tileH
        val titleH = 46f * dp
        geo.moreTop = geo.dockBottom + titleH
        val moreBottom = geo.moreTop + kotlin.math.ceil(moreCells.size / 3f) * geo.tileH
        val cleanupTop = moreBottom + 8f * dp
        val binH = 66f * dp
        val binTop = cleanupTop + binH
        val totalH = if (pickerMode) moreBottom + 8f * dp else binTop + binH + 8f * dp
        val cellWdp = with(density) { geo.cellW.toDp() }
        val cellHdp = with(density) { geo.cellH.toDp() }
        val moveSpec = remember { androidx.compose.animation.core.tween<IntOffset>(240, easing = androidx.compose.animation.core.CubicBezierEasing(.2f, .8f, .2f, 1f)) }
        Box(
            Modifier.fillMaxWidth().height(with(density) { totalH.toDp() })
                .onGloballyPositioned { boardOrigin = it.positionInRoot() }
                .pointerInput(pickerMode) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (work != null || dropping) return@awaitEachGesture
                        var zone = 0
                        var index = geo.hitIn(0, down.position, 0f)
                        if (index < 0) { zone = 1; index = geo.hitIn(1, down.position, 0f) }
                        if (index < 0) return@awaitEachGesture
                        val cell = geo.cells(zone)[index]
                        val entry = cell.entry ?: return@awaitEachGesture
                        val slop = viewConfiguration.touchSlop
                        val dragSlop = 8.dp.toPx()
                        val tap = {
                            if (cell.fixed == 2) onOpenOtherNow() else onOpenNow(entry, false)
                        }
                        val draggable = !pickerMode && cell.fixed == 0
                        val pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial
                        if (!draggable) {
                            var outcome = 0
                            while (outcome == 0) {
                                val event = awaitPointerEvent(pass)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null) outcome = 2
                                else if (!change.pressed) { change.consume(); outcome = 1 }
                                else if ((change.position - down.position).getDistance() > slop) outcome = 2
                            }
                            if (outcome == 1) tap()
                            return@awaitEachGesture
                        }
                        val first = withTimeoutOrNull(200L) {
                            var outcome = 0
                            while (outcome == 0) {
                                val event = awaitPointerEvent(pass)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null) outcome = 2
                                else if (!change.pressed) { change.consume(); outcome = 1 }
                                else if ((change.position - down.position).getDistance() > slop) outcome = 2
                            }
                            outcome
                        }
                        if (first == 1) { tap(); return@awaitEachGesture }
                        if (first == 2) return@awaitEachGesture
                        // held: the album lifts
                        armedId = entry.id
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        val canHoldSelect = !selectedModeNow
                        val second = withTimeoutOrNull(if (canHoldSelect) 650L else 100000L) {
                            var outcome = 0
                            while (outcome == 0) {
                                val event = awaitPointerEvent(pass)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null) outcome = 3
                                else if (!change.pressed) { change.consume(); outcome = 1 }
                                else if ((change.position - down.position).getDistance() > dragSlop) { change.consume(); outcome = 2 }
                                else change.consume()
                            }
                            outcome
                        }
                        if (second == 1) { armedId = null; tap(); return@awaitEachGesture }
                        if (second == 3) { armedId = null; return@awaitEachGesture }
                        if (second == null) {
                            armedId = null
                            onLongNow(entry)
                            do {
                                val event = awaitPointerEvent(pass)
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                            return@awaitEachGesture
                        }
                        // drag: neighbours move aside live while the album follows the finger
                        armedId = null
                        val dockList = geo.dockCells.filter { it.fixed == 0 }.mapNotNull { it.entry }.filter { it.id != entry.id }
                        val moreList = geo.moreCells.filter { it.fixed == 0 }.mapNotNull { it.entry }.filter { it.id != entry.id }
                        val origin = (if (zone == 0) geo.dockCells else geo.moreCells).filter { it.fixed == 0 }.indexOfFirst { it.key == entry.id }.coerceAtLeast(0)
                        grab = down.position - geo.pos(zone, index)
                        fingerRoot = boardOrigin + down.position
                        work = BoardWork(entry, dockList, moreList, zone, origin, zone, origin)
                        var running = true
                        while (running) {
                            val event = awaitPointerEvent(pass)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) running = false
                            else if (!change.pressed) { change.consume(); running = false }
                            else {
                                change.consume()
                                fingerRoot = boardOrigin + change.position
                                retarget()
                            }
                        }
                        scope.launch { finishDrag() }
                    }
                },
        ) {
            val titleTarget = IntOffset(0, geo.dockBottom.roundToInt())
            val titleOffset by androidx.compose.animation.core.animateIntOffsetAsState(titleTarget, moveSpec, label = "title")
            Text("More Albums", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.offset { titleOffset }.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 2.dp))
            listOf(0 to dockCells, 1 to moreCells).forEach { (zone, cells) ->
                cells.forEachIndexed { i, c ->
                    val e = c.entry
                    key(c.key) {
                        if (e != null) {
                            val target = geo.pos(zone, i)
                            BoardTile(
                                entry = e, target = IntOffset(target.x.roundToInt(), target.y.roundToInt()), moveSpec = moveSpec,
                                wDp = cellWdp, hDp = cellHdp, lifted = armedId == e.id,
                                selected = e.path in selected, showCheckbox = selectedMode && c.fixed == 0,
                                textColor = textColor, muted = muted, accent = accent,
                            )
                        }
                    }
                }
            }
            if (!pickerMode) {
                val cleanupOffset by androidx.compose.animation.core.animateIntOffsetAsState(IntOffset(0, cleanupTop.roundToInt()), moveSpec, label = "cleanup")
                Row(Modifier.offset { cleanupOffset }.fillMaxWidth().height(with(density) { binH.toDp() }).border(width = .5.dp, color = line).clickable(onClick = onOpenCleanup).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CleaningServices, null, tint = textColor)
                    Text("Cleanup Suggestions", color = textColor, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    Text("›", color = muted, fontSize = 24.sp)
                }
                val binOffset by androidx.compose.animation.core.animateIntOffsetAsState(IntOffset(0, binTop.roundToInt()), moveSpec, label = "bin")
                Row(Modifier.offset { binOffset }.fillMaxWidth().height(with(density) { binH.toDp() }).border(width = .5.dp, color = line).clickable(onClick = onOpenBin).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Delete, null, tint = textColor)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) { Text("Bin", color = textColor); Text("$binCount items · kept for 30 days", color = muted, fontSize = 13.sp) }
                    Text("›", color = muted, fontSize = 24.sp)
                }
            }
            val ghostEntry = currentWork?.entry
            if (ghostEntry != null) {
                val progress = dropProgress.value
                Box(
                    Modifier.offset {
                        val p = if (dropping) androidx.compose.ui.geometry.lerp(dropFrom, dropTo, dropProgress.value) else fingerRoot - boardOrigin - grab
                        IntOffset(p.x.roundToInt(), p.y.roundToInt())
                    }.size(cellWdp, cellHdp).zIndex(5f).graphicsLayer {
                        val s = if (dropping) 1.06f + (1f - 1.06f) * dropProgress.value else 1.06f
                        scaleX = s; scaleY = s
                        alpha = if (dropping) .92f + .08f * dropProgress.value else .92f
                    },
                ) {
                    AlbumTileBody(ghostEntry, false, false, !dropping || progress < .98f, textColor, muted, accent)
                }
            }
        }
    }
}

@Composable
private fun BoardTile(
    entry: AlbumEntry, target: IntOffset, moveSpec: androidx.compose.animation.core.AnimationSpec<IntOffset>, wDp: Dp, hDp: Dp, lifted: Boolean,
    selected: Boolean, showCheckbox: Boolean, textColor: Color, muted: Color, accent: Color,
) {
    val offset by androidx.compose.animation.core.animateIntOffsetAsState(target, moveSpec, label = "tile")
    val scale by androidx.compose.animation.core.animateFloatAsState(if (lifted) 1.06f else 1f, androidx.compose.animation.core.tween(150), label = "lift")
    Box(Modifier.offset { offset }.size(wDp, hDp).graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (lifted) .92f else 1f }) {
        AlbumTileBody(entry, selected, showCheckbox, lifted, textColor, muted, accent)
    }
}

@Composable
private fun AlbumTile(entry: AlbumEntry, selected: Boolean, showCheckbox: Boolean, textColor: Color, muted: Color, accent: Color, onClick: () -> Unit, onLong: () -> Unit) {
    Box(Modifier.padding(bottom = 8.dp).combinedClickable(onClick = onClick, onLongClick = onLong)) {
        AlbumTileBody(entry, selected, showCheckbox, false, textColor, muted, accent)
    }
}

@Composable
private fun AlbumTileBody(entry: AlbumEntry, selected: Boolean, showCheckbox: Boolean, lifted: Boolean, textColor: Color, muted: Color, accent: Color) {
    val coverContext = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).then(if (lifted) Modifier.shadow(10.dp, RoundedCornerShape(14.dp)) else Modifier).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1A1A1A)), contentAlignment = Alignment.Center) {
            if (entry.id == "__OTHER__") {
                val mosaic = entry.mosaicAlbums.map { it.photos.firstOrNull() }
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(2) { row -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(2) { col ->
                            val cover = mosaic.getOrNull(row * 2 + col)
                            Box(Modifier.weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant)) {
                                if (cover != null) AsyncImage(model = remember(cover.id) { stillModel(coverContext, cover) }, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                    } }
                }
            } else {
                val cover = entry.photos.firstOrNull()
                if (cover != null) AsyncImage(model = remember(cover.id) { stillModel(coverContext, cover) }, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Icon(Icons.Outlined.Folder, null, tint = muted, modifier = Modifier.size(38.dp))
            }
            if (selected) Box(Modifier.fillMaxSize().border(3.dp, accent, RoundedCornerShape(14.dp)))
            if (showCheckbox) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(RoundedCornerShape(5.dp)).border(2.dp, Color.White, RoundedCornerShape(5.dp)).background(if (selected) accent else Color.Transparent), contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Outlined.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
            }
        }
        Text(entry.name, color = textColor, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(if (entry.id == "__OTHER__") "${entry.mosaicAlbumCount} albums · ${entry.photos.size} items" else "${entry.photos.size} items", color = muted, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1)
    }
}

@Composable
private fun SettingsScreen(prefs: GalleryPrefs, skipped: List<com.mygallery.offline.data.SkippedFolder>, topInset: Dp, muted: Color, textColor: Color, accent: Color, line: Color, onTheme: (GalleryTheme) -> Unit, onColumns: (Int) -> Unit, onBack: () -> Unit, onSkipped: () -> Unit, onDynamicColors: (Boolean) -> Unit = {}, onMetaDate: (Boolean) -> Unit = {}, issueCount: Int = 0, onIssues: () -> Unit = {}, onShowHidden: (Boolean) -> Unit = {}) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = topInset, bottom = 24.dp)) {
        SettingsSection("Appearance", accent)
        SettingsRow("Theme", textColor, muted) {
            listOf(GalleryTheme.DARK to "Dark", GalleryTheme.LIGHT to "Light", GalleryTheme.SYSTEM to "System").forEach { (theme, label) -> ChoiceChip(label, prefs.theme == theme, accent) { onTheme(theme) } }
        }
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            Divider(color = line)
            SettingsRow("Match System Colors", textColor, muted, "Use your wallpaper’s accent color") {
                androidx.compose.material3.Switch(checked = prefs.dynamicColors, onCheckedChange = onDynamicColors)
            }
        }
        Divider(color = line)
        SettingsRow("Use the Photo’s Taken Date", textColor, muted, "Off: use the file’s date. Photos without a taken date use the file’s date") {
            androidx.compose.material3.Switch(checked = prefs.useMetaDate, onCheckedChange = onMetaDate)
        }
        Divider(color = line)
        SettingsRow("Zoom Level", textColor, muted, "3–5 columns by day · 6–7 by month · 8 by year") {
            (3..8).forEach { col -> ChoiceChip(col.toString(), prefs.columns == col, accent) { onColumns(col) } }
        }
        Divider(color = line)
        SettingsSection("Library", accent)
        val settingsContext = LocalContext.current
        val opener = remember { android.content.ComponentName(settingsContext, com.mygallery.offline.ui.BackupViewActivity::class.java) }
        var opensMzs by remember {
            mutableStateOf(settingsContext.packageManager.getComponentEnabledSetting(opener) != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        }
        SettingsRow("Open .mzs Back-Ups from File Manager", textColor, muted, "Off: use Add Album > From Back-Up") {
            androidx.compose.material3.Switch(checked = opensMzs, onCheckedChange = { on ->
                opensMzs = on
                settingsContext.packageManager.setComponentEnabledSetting(
                    opener,
                    if (on) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP,
                )
            })
        }
        Divider(color = line)
        SettingsRow("Display Hidden Folders", textColor, muted, "In the back-up folder picker only") {
            androidx.compose.material3.Switch(checked = prefs.showHiddenFolders, onCheckedChange = onShowHidden)
        }
        Divider(color = line)
        if (issueCount > 0) Box(Modifier.clickable(onClick = onIssues)) {
            SettingsRow("Back-Up Issues", textColor, muted, "$issueCount to review") { Text("$issueCount", color = accent) }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) { Text("Storage", color = textColor); Text("All media stays on this device. No cloud, no account.", color = muted, fontSize = 13.sp) }
    }
}

@Composable
private fun BackupRows(paths: Set<String>, onChange: (Set<String>, Boolean) -> Unit) {
    val context = LocalContext.current
    val (stored, takenOut) = remember(paths) { BackupSync.tracked(context, paths) }
    if (stored) SheetRow("Remove from Back-Up", Icons.Outlined.CloudOff, tint = MaterialTheme.colorScheme.error, onClick = { onChange(paths, true) })
    if (takenOut) SheetRow("Add Back to Back-Up", Icons.Outlined.CloudUpload, onClick = { onChange(paths, false) })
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

/** Frame decoded with BitmapFactory only, so large GIF/WebP files never start an animation or decode every frame. */
private fun staticFrameRequest(context: android.content.Context, file: File): coil.request.ImageRequest =
    coil.request.ImageRequest.Builder(context).data(file).memoryCacheKey("still:${file.path}:${file.lastModified()}").decoderFactory(coil.decode.BitmapFactoryDecoder.Factory()).build()

@Composable
private fun ViewerStrip(photos: List<PhotoItem>, index: Int, onIndex: (Int) -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val last = photos.lastIndex
    val dpPx = density.density
    val stridePx = 27f * dpPx
    val floatDecay = remember(density) { androidx.compose.animation.SplineBasedFloatDecayAnimationSpec(density) }
    var pos by remember { mutableFloatStateOf(index.toFloat()) }
    var speed by remember { mutableFloatStateOf(0f) }
    var touching by remember { mutableStateOf(false) }
    var lastMoveMs by remember { mutableLongStateOf(0L) }
    var flingJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val indexNow by rememberUpdatedState(index)
    val onIndexNow by rememberUpdatedState(onIndex)
    val lastNow by rememberUpdatedState(last)

    // follows changes made elsewhere (swiping the big photo, deleting, ...)
    LaunchedEffect(index) {
        if (!touching && flingJob?.isActive != true && pos.roundToInt() != index) {
            androidx.compose.animation.core.animate(pos, index.toFloat(), 0f, tween(240, easing = androidx.compose.animation.core.CubicBezierEasing(.2f, .8f, .2f, 1f))) { v, _ -> pos = v }
        }
    }
    // the photo under the middle opens as you slide, but not while the strip is moving fast (that would load a photo per frame)
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { pos.roundToInt().coerceIn(0, lastNow.coerceAtLeast(0)) to (speed < 7f) }
            .collectLatest { (i, calm) ->
                if (calm && i != indexNow && i in 0..lastNow) {
                    kotlinx.coroutines.delay(60)
                    onIndexNow(i)
                }
            }
    }
    LaunchedEffect(touching) {
        while (touching) {
            kotlinx.coroutines.delay(60)
            if (System.currentTimeMillis() - lastMoveMs > 100L) speed = 0f
        }
    }
    val windowStart by remember { derivedStateOf { (pos.roundToInt() - 14).coerceAtLeast(0) } }
    val windowEnd by remember { derivedStateOf { (pos.roundToInt() + 14).coerceAtMost(lastNow.coerceAtLeast(0)) } }
    val thumbHeight = 42f * dpPx
    val baseWidth = 26f * dpPx
    val roomPx = 13f * dpPx
    val stripContext = androidx.compose.ui.platform.LocalContext.current
    val videoAspects = remember { HashMap<String, Float>() }
    fun aspectOf(item: PhotoItem): Float {
        if (item.width > 0 && item.height > 0) return item.width.toFloat() / item.height
        if (!item.isVideo) return 1f
        videoAspects[item.id]?.let { return it }
        val thumb = com.mygallery.offline.data.ThumbnailCache.fileFor(stripContext, item)
        if (thumb.length() > 0L) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(thumb.path, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                val a = bounds.outWidth.toFloat() / bounds.outHeight
                videoAspects[item.id] = a
                return a
            }
        }
        return 1f
    }
    fun openWidth(item: PhotoItem): Float {
        val aspect = aspectOf(item)
        return (thumbHeight * aspect).coerceIn(baseWidth, 96f * dpPx)
    }
    androidx.compose.ui.layout.Layout(
        modifier = modifier.clipToBounds().pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                flingJob?.cancel()
                val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                var dragged = false
                touching = true
                do {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!dragged && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) dragged = true
                    if (dragged) {
                        val moveX = change.positionChange().x
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        pos = (pos - moveX * 1.5f / stridePx).coerceIn(0f, lastNow.toFloat().coerceAtLeast(0f))
                        speed = kotlin.math.abs(tracker.calculateVelocity().x) * 1.5f / stridePx
                        lastMoveMs = System.currentTimeMillis()
                    }
                } while (change.pressed)
                touching = false
                if (dragged) {
                    val velocityPx = -tracker.calculateVelocity().x * 1.5f
                    flingJob = scope.launch {
                        // coast like a list does, then settle on the nearest photo
                        androidx.compose.animation.core.animateDecay(pos * stridePx, velocityPx, floatDecay) { value, velocity ->
                            pos = (value / stridePx).coerceIn(0f, lastNow.toFloat().coerceAtLeast(0f))
                            speed = kotlin.math.abs(velocity) / stridePx
                        }
                        val target = pos.roundToInt().coerceIn(0, lastNow.coerceAtLeast(0))
                        androidx.compose.animation.core.animate(pos, target.toFloat(), 0f, androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 500f)) { v, _ -> pos = v }
                        speed = 0f
                        if (target != indexNow) onIndexNow(target)
                    }
                }
            }
        },
        content = {
            for (i in windowStart..windowEnd) {
                val item = photos.getOrNull(i) ?: continue
                key(item.id) {
                    val imageWidth = openWidth(item)
                    StripThumb(item, with(density) { imageWidth.toDp() }, onClick = {
                        flingJob?.cancel()
                        flingJob = scope.launch {
                            androidx.compose.animation.core.animate(pos, i.toFloat(), 0f, tween(220)) { v, _ -> pos = v }
                        }
                        if (i != indexNow) onIndexNow(i)
                    })
                }
            }
        },
    ) { measurables, constraints ->
        if (measurables.isEmpty()) return@Layout layout(constraints.maxWidth, (48f * dpPx).roundToInt()) {}
        val p = pos
        val first = windowStart
        val count = measurables.size
        val widths = FloatArray(count)
        val weights = FloatArray(count)
        val lefts = FloatArray(count)
        var cursor = 0f
        for (k in 0 until count) {
            val i = first + k
            val w = (1f - kotlin.math.abs(i - p)).coerceIn(0f, 1f)
            weights[k] = w
            val open = photos.getOrNull(i)?.let { openWidth(it) } ?: baseWidth
            widths[k] = baseWidth + (open - baseWidth) * w
            lefts[k] = cursor + roomPx * w
            // webview: thumbnails have a 1px right margin, the open one has 13px on both sides
            cursor += roomPx * w + widths[k] + (1f * dpPx + (roomPx - 1f * dpPx) * w)
        }
        fun centerOf(k: Int) = lefts[k] + widths[k] / 2f
        val fl = kotlin.math.floor(p).toInt().coerceIn(first, first + count - 1)
        val cl = (fl + 1).coerceAtMost(first + count - 1)
        val frac = (p - fl).coerceIn(0f, 1f)
        val middle = if (count == 0) 0f else centerOf(fl - first) + (centerOf(cl - first) - centerOf(fl - first)) * frac
        val shift = constraints.maxWidth / 2f - middle
        val placeables = measurables.mapIndexed { k, m -> m.measure(androidx.compose.ui.unit.Constraints.fixed(widths[k].roundToInt().coerceAtLeast(1), thumbHeight.roundToInt())) }
        layout(constraints.maxWidth, (48f * dpPx).roundToInt()) {
            placeables.forEachIndexed { k, placeable -> placeable.placeRelative((shift + lefts[k]).roundToInt(), (3f * dpPx).roundToInt()) }
        }
    }
}

@Composable
private fun StripThumb(item: PhotoItem, imageWidth: Dp, onClick: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = LocalDensity.current
    val request = remember(item.id, imageWidth) {
        val file = if (item.isVideo) com.mygallery.offline.data.ThumbnailCache.fileFor(context, item).takeIf { it.length() > 0L }
        else com.mygallery.offline.data.ThumbnailCache.modelFor(context, item)
        file?.let {
            coil.request.ImageRequest.Builder(context).data(it)
                .memoryCacheKey("strip:${it.path}:${it.lastModified()}:${imageWidth.value.roundToInt()}")
                .size(coil.size.Size(with(density) { imageWidth.roundToPx() }, with(density) { 42.dp.roundToPx() }))
                .decoderFactory(coil.decode.BitmapFactoryDecoder.Factory()).build()
        }
    }
    Box(Modifier.clipToBounds().background(Color(0xFF1A1A1A)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        if (request != null) AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.requiredSize(imageWidth, 42.dp))
    }
}

@Composable
private fun ViewerScreen(
    photos: List<PhotoItem>, index: Int, showInfo: Boolean, zoom: Float, hidden: Boolean,
    onBack: () -> Unit, onOpenShot: (String, Int, Int) -> Unit, onIndex: (Int) -> Unit, onZoom: (Float) -> Unit,
    onInfo: () -> Unit, onDelete: () -> Unit, onPhotoBounds: (Rect?) -> Unit, onDeleteTargetBounds: (Rect?) -> Unit, onMore: () -> Unit,
    onShare: () -> Unit, onEdit: () -> Unit, bg: Color,
    onRestore: () -> Unit = {}, onRestoreTargetBounds: (Rect?) -> Unit = {}, pulse: com.mygallery.offline.ui.TargetPulse? = null,
    onSetMetaDate: (PhotoItem, Long) -> Unit = { _, _ -> },
) {
    val item = photos.getOrNull(index) ?: return
    DisposableEffect(item.id) { onDispose { onPhotoBounds(null); onDeleteTargetBounds(null); onRestoreTargetBounds(null) } }
    var imageMetadata by remember(item.id) { mutableStateOf<ImageMetadata?>(null) }
    var videoStarted by remember(item.id) { mutableStateOf(false) }
    var videoPaused by remember(item.id) { mutableStateOf(false) }
    val videoState = remember(item.id) { VideoState() }
    var specialPlayer by remember(item.id) { mutableStateOf(false) }
    val spinContext = LocalContext.current
    var rotationLocked by remember { mutableStateOf(false) }
    fun autoRotateOn() = Settings.System.getInt(spinContext.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
    var autoRotate by remember { mutableStateOf(autoRotateOn()) }
    DisposableEffect(Unit) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { autoRotate = autoRotateOn() }
        }
        spinContext.contentResolver.registerContentObserver(Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION), false, observer)
        onDispose { spinContext.contentResolver.unregisterContentObserver(observer) }
    }
    if (specialPlayer) {
        VideoPlayerScreen(item.path, item.dateTakenMillis, videoState.position, onClose = { specialPlayer = false }, onOpenShot = onOpenShot)
        return
    }
    LaunchedEffect(item.id) {
        imageMetadata = if (item.isVideo) null else withContext(Dispatchers.IO) { loadImageMetadata(item.path) }
    }
    var dragAmount by remember(item.id) { mutableFloatStateOf(0f) }
    var barsVisible by remember { mutableStateOf(true) }
    val dragHost = androidx.compose.ui.platform.LocalView.current
    val dragContext = androidx.compose.ui.platform.LocalContext.current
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
    var zoomLocal by remember(item.id) { mutableFloatStateOf(1f) }
    // two-finger twist: view only, the file is not changed; starts upright again on the next item
    var turn by remember(item.id) { mutableFloatStateOf(0f) }
    val quarter by remember(item.id) { derivedStateOf { if (turn % 90f == 0f) (((turn / 90f).toInt() % 4) + 4) % 4 else -1 } }
    val zoomed by remember(item.id) { derivedStateOf { zoomLocal > 1.01f } }
    val orientation by produceState(1, item.id) {
        value = withContext(Dispatchers.IO) { runCatching { android.media.ExifInterface(item.path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1) }
    }
    val swapped = orientation in 5..8
    val displayW = if (swapped) item.height else item.width
    val displayH = if (swapped) item.width else item.height
    val maxZoom = if (item.isHighRes) 10f else 5f
    var showDateDialog by remember(item.id) { mutableStateOf(false) }
    var showTimeDialog by remember(item.id) { mutableStateOf(false) }
    val textSelection = remember(item.id) { TextSelection() }
    val ocrPage by produceState<OcrPage?>(null, item.id, item.modifiedAtMillis) {
        value = null
        if (item.isVideo || com.mygallery.offline.data.MediaTypes.isAnimated(item.extension) || OcrStore.textOf(item) == "") return@produceState
        // not worth reading while the person is swiping past
        kotlinx.coroutines.delay(250)
        value = withContext(Dispatchers.IO) { runCatching { OcrStore.read(item.path) }.getOrNull()?.takeIf { it.glyphs.isNotEmpty() } }
    }
    BackHandler(enabled = textSelection.on) { textSelection.on = false; textSelection.clear() }
    val miniVisible by remember(item.id) { derivedStateOf { zoomLocal > 2.6f } }
    val gestureScope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        val viewportWidthPx = with(LocalDensity.current) { viewportWidth.toPx() }
        val viewportHeightPx = with(LocalDensity.current) { viewportHeight.toPx() }
        if (showDateDialog) MetaDateDialog(item.dateTakenMillis, onCancel = { showDateDialog = false }, onSet = { millis -> showDateDialog = false; onSetMetaDate(item, millis) })
        if (showTimeDialog) MetaDateDialog(item.dateTakenMillis, timeOnly = true, onCancel = { showTimeDialog = false }, onSet = { millis -> showTimeDialog = false; onSetMetaDate(item, millis) })
        val imageAspect = if (displayW > 0 && displayH > 0) displayW.toFloat() / displayH.toFloat() else viewportWidthPx / viewportHeightPx.coerceAtLeast(1f)
        val viewportAspect = viewportWidthPx / viewportHeightPx.coerceAtLeast(1f)
        val fittedWidthPx = if (imageAspect >= viewportAspect) viewportWidthPx else viewportHeightPx * imageAspect
        val fittedHeightPx = if (imageAspect >= viewportAspect) viewportWidthPx / imageAspect else viewportHeightPx
        val itemSidePadding = ((viewportWidth - 52.dp) / 2).coerceAtLeast(0.dp)
        // extra scale that keeps the picture fitted to the screen at any angle
        fun turnFit(angle: Float): Float {
            val sideways = minOf(viewportWidthPx / fittedHeightPx.coerceAtLeast(1f), viewportHeightPx / fittedWidthPx.coerceAtLeast(1f))
            val k = kotlin.math.sin(Math.toRadians(angle.toDouble())).toFloat()
            return 1f + (sideways - 1f) * k * k
        }
        // on-screen size of the turned picture at zoom 1
        fun boundW(angle: Float): Float {
            val r = Math.toRadians(angle.toDouble())
            return turnFit(angle) * (kotlin.math.abs(kotlin.math.cos(r)).toFloat() * fittedWidthPx + kotlin.math.abs(kotlin.math.sin(r)).toFloat() * fittedHeightPx)
        }
        fun boundH(angle: Float): Float {
            val r = Math.toRadians(angle.toDouble())
            return turnFit(angle) * (kotlin.math.abs(kotlin.math.sin(r)).toFloat() * fittedWidthPx + kotlin.math.abs(kotlin.math.cos(r)).toFloat() * fittedHeightPx)
        }
        // zoom at which the picture covers the whole screen; 2.2x when it already does
        fun fillZoom(): Float {
            val cover = maxOf(viewportWidthPx / boundW(turn).coerceAtLeast(1f), viewportHeightPx / boundH(turn).coerceAtLeast(1f))
            return if (cover > 1.05f) cover else 2.2f
        }
        // the picture is fitted again when the screen turns
        LaunchedEffect(viewportWidthPx, viewportHeightPx) { flingJob?.cancel(); zoomLocal = 1f; pan = Offset.Zero }
        // pages around the current photo are loaded ahead of time and swapped by visibility, so swiping never shows a blank frame
        Box(
            Modifier.fillMaxSize()
                .pointerInput(item.id, viewportWidth, viewportHeight, imageAspect) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        flingJob?.cancel()
                        if (item.isVideo) return@awaitEachGesture
                        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        var zoomAcc = 1f
                        var panAcc = Offset.Zero
                        var pastSlop = false
                        val slop = viewConfiguration.touchSlop
                        var twist = 0f
                        var turning = false
                        var twoFingers = false
                        do {
                            // Initial pass: once two fingers are down, this gesture takes them before swipe and tap handling
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.any { it.isConsumed }) break
                            if (!twoFingers && event.changes.count { it.pressed } > 1) {
                                twoFingers = true
                                dragAmount = 0f
                            }
                            var turnChange = 0f
                            val spin = event.calculateRotation()
                            if (turning) {
                                turnChange = spin
                            } else {
                                twist += spin
                                // the first 12 degrees are ignored, so a plain pinch never tilts the picture
                                if (kotlin.math.abs(twist) > 12f) {
                                    turning = true
                                    pastSlop = true
                                    turnChange = twist - kotlin.math.sign(twist) * 12f
                                }
                            }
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
                                val current = zoomLocal
                                if (zoomChange != 1f || turnChange != 0f || (current > 1f && panChange != Offset.Zero && !textSelection.dragging)) {
                                    val next = (current * zoomChange).coerceIn(1f, maxOf(maxZoom, fillZoom()))
                                    turn += turnChange
                                    if (next <= 1f) {
                                        zoomLocal = 1f
                                        pan = Offset.Zero
                                    } else {
                                        val c = Offset(centroid.x - size.width / 2f, centroid.y - size.height / 2f)
                                        val ratio = next / current.coerceAtLeast(1f)
                                        val pc = panChange * (1f + .3f * (current - 1f)).coerceIn(1f, 2f)
                                        // zoom and turn about the point between the fingers
                                        val r = Math.toRadians(turnChange.toDouble())
                                        val cosR = kotlin.math.cos(r).toFloat()
                                        val sinR = kotlin.math.sin(r).toFloat()
                                        val vx = (pan.x - c.x) * ratio
                                        val vy = (pan.y - c.y) * ratio
                                        val anchored = Offset(c.x + vx * cosR - vy * sinR + pc.x, c.y + vx * sinR + vy * cosR + pc.y)
                                        val maxX = ((boundW(turn) * next - size.width) / 2f).coerceAtLeast(0f)
                                        val maxY = ((boundH(turn) * next - size.height) / 2f).coerceAtLeast(0f)
                                        // no edge limits in the middle of a twist; they apply again on release
                                        pan = if (turning) anchored else Offset(anchored.x.coerceIn(-maxX, maxX), anchored.y.coerceIn(-maxY, maxY))
                                        zoomLocal = next
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    event.changes.firstOrNull()?.let { tracker.addPosition(it.uptimeMillis, it.position) }
                                }
                            }
                            if (twoFingers) event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        val endZoom = zoomLocal
                        if (turn % 90f != 0f) {
                            // settle on the nearest quarter turn
                            val fromTurn = turn
                            val toTurn = (turn / 90f).roundToInt() * 90f
                            val fromPan = pan
                            val toZoom = if (endZoom <= 1.02f) 1f else endZoom
                            val r = Math.toRadians((toTurn - fromTurn).toDouble())
                            val cosR = kotlin.math.cos(r).toFloat()
                            val sinR = kotlin.math.sin(r).toFloat()
                            val maxX = ((boundW(toTurn) * toZoom - size.width) / 2f).coerceAtLeast(0f)
                            val maxY = ((boundH(toTurn) * toZoom - size.height) / 2f).coerceAtLeast(0f)
                            val toPan = if (toZoom <= 1f) Offset.Zero else Offset(
                                (fromPan.x * cosR - fromPan.y * sinR).coerceIn(-maxX, maxX),
                                (fromPan.x * sinR + fromPan.y * cosR).coerceIn(-maxY, maxY),
                            )
                            flingJob = gestureScope.launch {
                                androidx.compose.animation.core.animate(0f, 1f, animationSpec = tween(260)) { f, _ ->
                                    turn = fromTurn + (toTurn - fromTurn) * f
                                    zoomLocal = endZoom + (toZoom - endZoom) * f
                                    pan = Offset(fromPan.x + (toPan.x - fromPan.x) * f, fromPan.y + (toPan.y - fromPan.y) * f)
                                }
                                turn = ((toTurn % 360f) + 360f) % 360f
                            }
                        } else if (endZoom <= 1.02f) {
                            zoomLocal = 1f; pan = Offset.Zero
                        } else if (pastSlop) {
                            val v = tracker.calculateVelocity()
                            val decay = androidx.compose.animation.splineBasedDecay<Float>(this)
                            val maxX = ((boundW(turn) * endZoom - size.width) / 2f).coerceAtLeast(0f)
                            val maxY = ((boundH(turn) * endZoom - size.height) / 2f).coerceAtLeast(0f)
                            if (kotlin.math.abs(v.x) > 150f || kotlin.math.abs(v.y) > 150f) {
                                flingJob = gestureScope.launch {
                                    val ax = androidx.compose.animation.core.Animatable(pan.x)
                                    ax.updateBounds(-maxX, maxX)
                                    val ay = androidx.compose.animation.core.Animatable(pan.y)
                                    ay.updateBounds(-maxY, maxY)
                                    launch { ax.animateDecay(v.x * (1f + .3f * (endZoom - 1f)).coerceIn(1f, 2f), decay) { pan = Offset(value, pan.y) } }
                                    ay.animateDecay(v.y * (1f + .3f * (endZoom - 1f)).coerceIn(1f, 2f), decay) { pan = Offset(pan.x, value) }
                                }
                            }
                        }
                    }
                }
                // 15. swipe down closes the viewer like Back
                .pointerInput(item.id, !zoomed) {
                    if (zoomed) return@pointerInput
                    var travelled = 0f
                    detectVerticalDragGestures(
                        onDragStart = { travelled = 0f },
                        onVerticalDrag = { change, amount -> change.consume(); travelled += amount; dismissY = (dismissY + amount).coerceAtLeast(if (item.isVideo || item.isTrashed) 0f else -130.dp.toPx()) },
                        onDragEnd = {
                            // swipe up on a photo or GIF opens the share sheet
                            val share = travelled < -90.dp.toPx() && dismissY < 0f && !item.isVideo && !item.isTrashed
                            if (dismissY > 110.dp.toPx()) onBack()
                            else gestureScope.launch {
                                androidx.compose.animation.core.animate(dismissY, 0f, animationSpec = tween(180)) { v, _ -> dismissY = v }
                                if (share) onShare()
                            }
                        },
                        onDragCancel = { gestureScope.launch { androidx.compose.animation.core.animate(dismissY, 0f, animationSpec = tween(180)) { v, _ -> dismissY = v } } },
                    )
                }
                .pointerInput(item.id, !zoomed) {
                    if (zoomed) return@pointerInput
                    detectHorizontalDragGestures(onHorizontalDrag = { _, amount -> if (zoomLocal <= 1.01f) dragAmount += amount }, onDragEnd = {
                        if (zoomLocal <= 1.01f) {
                            if (dragAmount > 60f) onIndex((index - 1).coerceAtLeast(0))
                            else if (dragAmount < -60f) onIndex((index + 1).coerceAtMost(photos.lastIndex))
                        }
                        dragAmount = 0f
                    })
                }
                .pointerInput(item.id, showInfo, viewportWidthPx, viewportHeightPx, imageAspect) {
                    detectTapGestures(
                        onTap = { if (showInfo) onInfo() else barsVisible = !barsVisible },
                        onLongPress = { startPhotoDrag(dragHost, dragContext, listOf(item)) },
                        onDoubleTap = { tap ->
                          if (!item.isVideo) {
                            val current = zoomLocal
                            val startPan = pan
                            val start = Offset(tap.x - viewportWidthPx / 2f, tap.y - viewportHeightPx / 2f)
                            // high-resolution photos zoom in twice (fill the screen, then double) before returning to fit
                            val first = fillZoom()
                            val second = (first * 2f).coerceAtMost(maxOf(maxZoom, first))
                            val targetScale = if (item.isHighRes) {
                                if (current < first - .1f) first else if (current < second - .1f) second else 1f
                            } else { if (current > 1.01f) 1f else first }
                            val targetOffset = if (targetScale == 1f) Offset.Zero else {
                                val ratio = targetScale / current.coerceAtLeast(1f)
                                val raw = Offset(start.x - ratio * (start.x - pan.x), start.y - ratio * (start.y - pan.y))
                                val maxX = ((boundW(turn) * targetScale - viewportWidthPx) / 2f).coerceAtLeast(0f)
                                val maxY = ((boundH(turn) * targetScale - viewportHeightPx) / 2f).coerceAtLeast(0f)
                                Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
                            }
                            gestureScope.launch {
                                androidx.compose.animation.core.animate(0f, 1f, animationSpec = tween(250)) { fraction, _ ->
                                    zoomLocal = current + (targetScale - current) * fraction
                                    pan = Offset(startPan.x + (targetOffset.x - startPan.x) * fraction, startPan.y + (targetOffset.y - startPan.y) * fraction)
                                }
                            }
                          }
                        },
                    )
                },
        ) {
            for (ix in (index - 2)..(index + 2)) {
                val layerItem = photos.getOrNull(ix) ?: continue
                key(layerItem.id) {
                    val isCurrent = ix == index
                    val layerContext = androidx.compose.ui.platform.LocalContext.current
                    val videoThumb by produceState<File?>(null, layerItem.id) {
                        if (layerItem.isVideo) value = withContext(Dispatchers.IO) {
                            com.mygallery.offline.data.ThumbnailCache.generate(layerContext, layerItem)
                            com.mygallery.offline.data.ThumbnailCache.fileFor(layerContext, layerItem).takeIf { it.length() > 0L }
                        }
                    }
                    val lowRes = remember(layerItem.id) { com.mygallery.offline.data.ThumbnailCache.modelFor(layerContext, layerItem) }
                    Box(
                        Modifier.fillMaxSize()
                            .graphicsLayer {
                                alpha = if (isCurrent && !hidden) 1f else 0f
                                if (isCurrent) {
                                    val shown = zoomLocal * turnFit(turn)
                                    scaleX = shown; scaleY = shown; rotationZ = turn; translationX = pan.x; translationY = pan.y + dismissY
                                }
                            }
                            .then(
                                if (isCurrent) Modifier.onGloballyPositioned { coordinates ->
                                    val visualBounds = coordinates.boundsInRoot()
                                    val width = boundW(turn) * zoomLocal
                                    val height = boundH(turn) * zoomLocal
                                    onPhotoBounds(Rect(visualBounds.center.x - width / 2f, visualBounds.center.y - height / 2f, visualBounds.center.x + width / 2f, visualBounds.center.y + height / 2f))
                                } else Modifier,
                            ),
                    ) {
                        if (layerItem.isVideo && isCurrent && videoStarted) {
                            VideoSurface(layerItem.path, videoPaused, videoState, onPause = { videoPaused = true }, onDone = { videoStarted = false })
                        } else if (layerItem.isVideo) {
                            val frame = videoThumb
                            if (frame != null) AsyncImage(model = frame, contentDescription = layerItem.displayName, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        } else {
                            val animatedType = com.mygallery.offline.data.MediaTypes.isAnimated(layerItem.extension)
                            if (isCurrent && !animatedType) AsyncImage(model = lowRes, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                            AsyncImage(
                                model = if (animatedType) remember(layerItem.id) { staticFrameRequest(layerContext, File(layerItem.path)) } else File(layerItem.path),
                                contentDescription = layerItem.displayName, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                            )
                            // only the open GIF/WebP animates, on top of its still frame
                            if (isCurrent && animatedType) AsyncImage(model = File(layerItem.path), contentDescription = layerItem.displayName, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
            if (item.isVideo && !hidden && !videoStarted) Box(Modifier.align(Alignment.Center).size(68.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000))
                .clickable(enabled = !item.isTrashed) { videoPaused = false; videoStarted = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Video", tint = Color.White, modifier = Modifier.size(42.dp))
            }
            if (!item.isVideo && !com.mygallery.offline.data.MediaTypes.isAnimated(item.extension)) {
                ViewerDetailLayer(item, orientation, { zoomLocal }, { pan }, { quarter }, viewportWidthPx, viewportHeightPx, hidden) { dismissY }
            }
            val textPage = ocrPage
            if (textPage != null && textSelection.on && !hidden) {
                TextOverlay(
                    textPage, textSelection, scale = { zoomLocal * turnFit(turn) },
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        val shown = zoomLocal * turnFit(turn)
                        scaleX = shown; scaleY = shown; rotationZ = turn; translationX = pan.x; translationY = pan.y + dismissY
                    },
                )
            }
            if (!item.isVideo && displayW > 0 && displayH > 0 && quarter >= 0) {
                val q = quarter
                val odd = q % 2 == 1
                val fit = turnFit(q * 90f)
                ViewerMiniMap(
                    item = item, aspect = displayW.toFloat() / displayH, visible = miniVisible, zoom = { zoomLocal }, pan = { unturn(pan, q) },
                    vw = if (odd) viewportHeightPx else viewportWidthPx, vh = if (odd) viewportWidthPx else viewportHeightPx,
                    fittedW = fittedWidthPx * fit, fittedH = fittedHeightPx * fit,
                    modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 72.dp, end = 12.dp).graphicsLayer {
                        rotationZ = q * 90f
                        if (odd) {
                            translationX = -((size.height - size.width) / 2f).coerceAtLeast(0f)
                            translationY = ((size.width - size.height) / 2f).coerceAtLeast(0f)
                        }
                    },
                )
            }
        }
        AnimatedVisibility(visible = barsVisible, enter = fadeIn(tween(200)), exit = fadeOut(tween(200)), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(Modifier.fillMaxWidth().background(Color(0xCC000000)).windowInsetsPadding(WindowInsets.statusBars).padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) { Icon(BackChevron, contentDescription = "Back", tint = Color.White) }
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    val localDate = Instant.ofEpochMilli(item.dateTakenMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()
                    Text(localDate.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                    Text(localDate.format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())), color = Color(0xFF9A9A9A), fontSize = 14.sp)
                }
                if (item.isVideo && videoStarted) IconButton(onClick = { videoStarted = false; specialPlayer = true }) {
                    Icon(SvpIcon, "Video Player", tint = Color.White)
                }
                if (!(item.isVideo && videoStarted)) IconButton(onClick = {
                    val host = spinContext as? android.app.Activity
                    if (autoRotate) {
                        rotationLocked = !rotationLocked
                        host?.requestedOrientation = if (rotationLocked) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LOCKED else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    } else {
                        rotationLocked = false
                        val wide = host?.resources?.configuration?.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                        host?.requestedOrientation = if (wide) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                }) {
                    if (autoRotate) Icon(Icons.Outlined.ScreenLockRotation, if (rotationLocked) "Unlock Orientation" else "Lock Orientation", tint = if (rotationLocked) MaterialTheme.colorScheme.primary else Color.White)
                    else Icon(Icons.Outlined.ScreenRotation, "Rotate", tint = Color.White)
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
                val taken = Instant.ofEpochMilli(item.dateTakenMillis).atZone(ZoneId.systemDefault())
                Row(Modifier.fillMaxWidth().clickable { showDateDialog = true }.padding(vertical = 5.dp)) {
                    Text("Time", modifier = Modifier.width(70.dp), color = Color.LightGray, fontSize = 14.sp)
                    Text(DateTimeFormatter.ofPattern("dd/MM/yyyy, ", Locale.getDefault()).format(taken), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault()).format(taken), modifier = Modifier.clickable { showTimeDialog = true }, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                InfoRow("Size", "${"%.1f".format(Locale.ROOT, item.sizeBytes / 1048576.0)}MB · ${item.width} × ${item.height}")
                Text("Parameters", color = Color(0xFFA8A8A8), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .07f)).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("35-mm-equivalent focal length", color = Color.LightGray, fontSize = 13.sp)
                    Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = .22f))) {
                        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(72.dp).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
                            val curves = imageMetadata?.histogram
                            if (curves != null && curves.size >= 3) {
                                // red, green and blue are added together: yellow, cyan and white appear where they overlap
                                val smooth = curves.take(3).map { c -> IntArray(c.size) { i -> (c.getOrElse(i - 1) { c[i] } + c[i] * 2 + c.getOrElse(i + 1) { c[i] }) / 4 } }
                                val peak = smooth.maxOf { it.maxOrNull() ?: 0 }.coerceAtLeast(1)
                                val channelColors = listOf(Color(0xFFE84B4B), Color(0xFF4BE86B), Color(0xFF4B4BF2))
                                smooth.forEachIndexed { channel, values ->
                                    val path = androidx.compose.ui.graphics.Path().apply { moveTo(0f, size.height) }
                                    values.forEachIndexed { i, count ->
                                        path.lineTo(size.width * i / (values.size - 1).coerceAtLeast(1), size.height * (1f - .9f * count / peak))
                                    }
                                    path.lineTo(size.width, size.height)
                                    path.close()
                                    drawPath(path, channelColors[channel], blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
                                }
                                listOf(1f / 3f, 2f / 3f).forEach { f ->
                                    drawLine(Color.White.copy(alpha = .16f), Offset(size.width * f, size.height * .06f), Offset(size.width * f, size.height), strokeWidth = 2.dp.toPx())
                                }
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
        if (item.isVideo && videoStarted && barsVisible) {
            val rotateActivity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
            DisposableEffect(Unit) {
                val previous = rotateActivity?.requestedOrientation
                onDispose { if (previous != null) rotateActivity?.requestedOrientation = previous }
            }
            IconButton(
                onClick = {
                    val wide = rotateActivity?.resources?.configuration?.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    rotateActivity?.requestedOrientation = if (wide) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                },
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = 130.dp).size(36.dp).clip(RoundedCornerShape(50)).background(Color(0x99333333)),
            ) { Icon(Icons.Outlined.ScreenRotation, "Rotate", tint = Color.White, modifier = Modifier.size(20.dp)) }
        }
        val foundPage = ocrPage
        if (foundPage != null && !showInfo) {
            AnimatedVisibility(
                visible = barsVisible, enter = fadeIn(tween(200)), exit = fadeOut(tween(200)),
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = 122.dp),
            ) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(if (textSelection.on) Color(0xCC5B9DFF) else Color(0x80333333))
                        .clickable { textSelection.on = !textSelection.on; textSelection.clear() },
                    contentAlignment = Alignment.Center,
                ) { Icon(TextScanIcon, if (textSelection.on) "Stop Selecting Text" else "Select Text", tint = Color.White, modifier = Modifier.size(22.dp)) }
            }
            if (textSelection.on) Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 122.dp).height(40.dp).clip(RoundedCornerShape(50)).background(Color(0xE6333333)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Select All", color = Color.White, fontSize = 15.sp, modifier = Modifier.clickable {
                    textSelection.selectAll(foundPage)
                }.padding(horizontal = 18.dp, vertical = 10.dp))
                val canCopy = !textSelection.isEmpty
                Text("Copy", color = if (canCopy) Color.White else Color(0xFF7A7A7A), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(enabled = canCopy) {
                    val clipboard = dragContext.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Text from Image", textSelection.copied(foundPage)))
                    Toast.makeText(dragContext, "Text copied", Toast.LENGTH_SHORT).show()
                }.padding(horizontal = 18.dp, vertical = 10.dp))
            }
        }
        AnimatedVisibility(visible = barsVisible, enter = fadeIn(tween(200)), exit = fadeOut(tween(200)), modifier = Modifier.align(Alignment.BottomCenter)) {
            Column(Modifier.fillMaxWidth().background(Color(0xCC000000)).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 6.dp)) {
                if (item.isVideo && videoStarted) {
                    val timelineContext = androidx.compose.ui.platform.LocalContext.current
                    val model: (PhotoItem) -> Any = { p -> if (p.isVideo) com.mygallery.offline.data.ThumbnailCache.fileFor(timelineContext, p) else stillModel(timelineContext, p) }
                    VideoTimeline(
                        item.path, videoState, videoPaused,
                        before = photos.subList(maxOf(0, index - 8), index).map(model),
                        after = photos.subList(index + 1, minOf(photos.size, index + 9)).map(model),
                        onStep = { step -> onIndex((index + step).coerceIn(0, photos.lastIndex)) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    )
                }
                else ViewerStrip(photos, index, onIndex, Modifier.fillMaxWidth().height(48.dp))
                Row(Modifier.fillMaxWidth().height(60.dp).padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    if (item.isTrashed) {
                        ViewerAction("Restore", Icons.Outlined.Restore, onRestore, onBounds = onRestoreTargetBounds, pulse = pulse)
                        ViewerAction("Delete", Icons.Outlined.Delete, onDelete, onBounds = onDeleteTargetBounds, pulse = pulse)
                    } else {
                        ViewerAction("Share", Icons.Outlined.Share, onShare)
                        ViewerAction("Edit", Icons.Outlined.Edit, onEdit)
                        if (item.isVideo && videoStarted) ViewerAction(if (videoPaused) "Play" else "Pause", if (videoPaused) Icons.Outlined.PlayArrowOutline else Icons.Outlined.Pause, { videoPaused = !videoPaused })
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
    Column((if (label == "Play" || label == "Pause") Modifier.width(68.dp) else Modifier).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp).onGloballyPositioned {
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
        val bins = List(3) { IntArray(256) }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        pixels.forEach { pixel ->
            bins[0][android.graphics.Color.red(pixel)]++
            bins[1][android.graphics.Color.green(pixel)]++
            bins[2][android.graphics.Color.blue(pixel)]++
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

/** This month by file date (never the taken date): one group per day and album, newest first. */
private fun groupRecent(items: List<PhotoItem>): List<PhotoGroup> {
    val zone = ZoneId.systemDefault()
    fun day(item: PhotoItem): LocalDate = Instant.ofEpochMilli(item.modifiedAtMillis).atZone(zone).toLocalDate()
    val month = java.time.YearMonth.now()
    val format = DateTimeFormatter.ofPattern("EEE, d MMMM", Locale.getDefault())
    return items.filter { java.time.YearMonth.from(day(it)) == month }
        .sortedByDescending { it.modifiedAtMillis }
        .groupBy { day(it) to (coreAlbumName(it.albumPath) ?: it.albumPath) }
        .map { (key, photos) -> PhotoGroup(key.first.format(format), photos, coreAlbumName(photos.first().albumPath) ?: File(key.second).name, "${key.first}|${key.second}") }
}

@Composable
private fun AllPhotosTabs(pager: androidx.compose.foundation.pager.PagerState, dark: Boolean, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val track = if (dark) Color.Black.copy(alpha = .55f) else Color(0xE6DDDDE0)
    val thumb = if (dark) Color.White.copy(alpha = .17f) else Color.White
    val edge = if (dark) Color.White.copy(alpha = .22f) else Color.Black.copy(alpha = .08f)
    val on = if (dark) Color.White else Color.Black
    val off = if (dark) Color(0xFFB4B4B8) else Color(0xFF5F5F64)
    Box(modifier.width(128.dp).height(35.dp).clip(RoundedCornerShape(50)).background(track).padding(2.dp)) {
        // the chosen chip follows the finger, like the Photos/Albums switcher
        Box(
            Modifier.offset { IntOffset((62.dp.toPx() * (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, 1f)).roundToInt(), 0) }
                .width(62.dp).fillMaxHeight().clip(RoundedCornerShape(50)).background(thumb).border(1.dp, edge, RoundedCornerShape(50)),
        )
        Row(Modifier.fillMaxSize()) {
            listOf("All", "Recent").forEachIndexed { index, label ->
                Box(Modifier.width(62.dp).fillMaxHeight().clickable(interactionSource = null, indication = null) { onPick(index) }, contentAlignment = Alignment.Center) {
                    Text(label, color = if (pager.currentPage == index) on else off, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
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
                else -> date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE d MMMM" else "EEE d MMMM yyyy", locale))
            }
        }
    }
    return items.sortedByDescending { it.dateTakenMillis }.groupBy(::key).map { (title, photos) -> PhotoGroup(title, photos) }
}

private fun sheetTitle(sheet: String): String = when (sheet) {
    "sort" -> "Sort Albums"
    "photo_more", "album_more", "viewer_more", "peek_more" -> "More"
    "details" -> "Details"
    "move", "move_method" -> "Move/Copy"
    "create" -> "Create"
    "skipped" -> "Skipped Folders"
    else -> ""
}

/** First frame only: GIF/WebP animate in the viewer and nowhere else. */
private fun stillModel(context: android.content.Context, item: PhotoItem): Any =
    if (com.mygallery.offline.data.MediaTypes.isAnimated(item.extension)) staticFrameRequest(context, File(item.path))
    else com.mygallery.offline.data.ThumbnailCache.modelFor(context, item)

private class RevealRequest(val photoId: String, val targetTop: Float, val nonce: Long)

/** The webview's fast-scroll bar: a 6dp pill that shows while scrolling, widens and turns accent when dragged, with a date bubble. */
@Composable
private fun FastScrollBar(
    visible: () -> Boolean, positionKey: () -> Int, fraction: () -> Float, label: () -> String?,
    topPx: () -> Float, bottom: Dp, onDragTo: (Float) -> Unit, muted: Color, accent: Color,
) {
    val isVisible by remember { derivedStateOf { visible() } }
    if (!isVisible) return
    val density = LocalDensity.current
    var show by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var lastLabel by remember { mutableStateOf("") }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var dragTop by remember { mutableFloatStateOf(0f) }
    val currentFraction by rememberUpdatedState(fraction)
    val currentDragTo by rememberUpdatedState(onDragTo)
    LaunchedEffect(Unit) {
        var first = true
        androidx.compose.runtime.snapshotFlow(positionKey).collectLatest {
            if (first) { first = false; return@collectLatest }
            show = true
            kotlinx.coroutines.delay(1000)
            if (!dragging) show = false
        }
    }
    LaunchedEffect(dragging) {
        if (!dragging && show) {
            kotlinx.coroutines.delay(900)
            if (!dragging) show = false
        }
    }
    val handleAlpha by animateFloatAsState(if (show || dragging) 1f else 0f, tween(200), label = "sb-alpha")
    val pillWidth by androidx.compose.animation.core.animateDpAsState(if (dragging) 10.dp else 6.dp, tween(150), label = "sb-width")
    val pillEnd by androidx.compose.animation.core.animateDpAsState(if (dragging) 3.dp else 5.dp, tween(150), label = "sb-end")
    val pillColor by androidx.compose.animation.animateColorAsState(if (dragging) accent else muted, tween(150), label = "sb-color")
    val bubbleAlpha by animateFloatAsState(if (dragging) 1f else 0f, tween(150), label = "sb-bubble")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val bottomPx = with(density) { (maxHeight - bottom).toPx() }
        val thumbPx = with(density) { 56.dp.toPx() }
        fun trackTop() = if (dragging) dragTop else topPx() + with(density) { 6.dp.toPx() }
        fun travel() = (bottomPx - trackTop() - thumbPx).coerceAtLeast(1f)
        fun yFor(f: Float) = trackTop() + f.coerceIn(0f, 1f) * travel()
        if (dragging) label()?.let { lastLabel = it }
        Box(
            Modifier.align(Alignment.TopEnd).offset { IntOffset(0, yFor(if (dragging) dragFraction else fraction()).roundToInt()) }
                .size(width = 40.dp, height = 56.dp).graphicsLayer { alpha = handleAlpha }
                .pointerInput(show || dragging) {
                    if (!(show || dragging)) return@pointerInput
                    var fingerY = 0f
                    var grab = 0f
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            val start = currentFraction().coerceIn(0f, 1f)
                            dragTop = trackTop()
                            dragFraction = start
                            grab = offset.y
                            fingerY = yFor(start) + offset.y
                            dragging = true
                        },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            fingerY += amount
                            dragFraction = ((fingerY - grab - trackTop()) / travel()).coerceIn(0f, 1f)
                            currentDragTo(dragFraction)
                        },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                    )
                },
        ) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, bottom = 6.dp, end = pillEnd).width(pillWidth).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(pillColor))
        }
        if (bubbleAlpha > 0f && lastLabel.isNotEmpty()) {
            Surface(
                Modifier.align(Alignment.TopEnd).padding(end = 46.dp).height(40.dp)
                    .offset { IntOffset(with(density) { ((1f - bubbleAlpha) * 8.dp.toPx()).roundToInt() }, (yFor(if (dragging) dragFraction else fraction()) + with(density) { 8.dp.toPx() }).roundToInt()) }
                    .graphicsLayer { alpha = bubbleAlpha },
                shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp,
            ) {
                Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text(lastLabel, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                }
            }
        }
    }
}

/** System drag-and-drop so photos can be dropped into another app (split screen, floating windows, vivo Origin Island). */
private fun startPhotoDrag(view: android.view.View, context: android.content.Context, photos: List<PhotoItem>): Boolean {
    if (photos.isEmpty()) return false
    return runCatching {
        val uris = photos.take(50).map { ShareProvider.uriFor(context, File(it.path)) }
        val mimes = photos.take(50).map { android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.extension.lowercase()) ?: "image/*" }.distinct().toTypedArray()
        val clip = android.content.ClipData("Photos", mimes, android.content.ClipData.Item(uris.first()))
        uris.drop(1).forEach { clip.addItem(android.content.ClipData.Item(it)) }
        val thumb = run {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(photos.first().path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 360) sample *= 2
            BitmapFactory.decodeFile(photos.first().path, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        val shadow = object : android.view.View.DragShadowBuilder(view) {
            override fun onProvideShadowMetrics(size: android.graphics.Point, touch: android.graphics.Point) {
                val w = thumb?.width ?: 160
                val h = thumb?.height ?: 160
                size.set(w, h)
                touch.set(w / 2, h / 2)
            }
            override fun onDrawShadow(canvas: android.graphics.Canvas) {
                if (thumb != null) canvas.drawBitmap(thumb, 0f, 0f, null)
            }
        }
        view.startDragAndDrop(clip, shadow, "own", android.view.View.DRAG_FLAG_GLOBAL or android.view.View.DRAG_FLAG_GLOBAL_URI_READ)
    }.getOrDefault(false)
}

private fun sharePhotos(context: android.content.Context, photos: List<PhotoItem>, around: List<PhotoItem> = photos) {
    if (photos.isEmpty()) return
    runCatching {
        // Android 15+: the share sheet can show the neighbouring items too, so more can be ticked there
        val ids = photos.mapTo(HashSet()) { it.id }
        val first = around.indexOfFirst { it.id in ids }
        val canAddMore = android.os.Build.VERSION.SDK_INT >= 35 && first >= 0 && photos.size <= 100
        val nearby = if (canAddMore) around.filterIndexed { i, p -> p.id in ids || (i >= first - 30 && i <= first + 60) } else photos
        val shown = if (nearby.count { it.id in ids } == photos.size) nearby else photos
        val shownUris = shown.map { ShareProvider.uriFor(context, File(it.path)) }
        val uris = shownUris.filterIndexed { i, _ -> shown[i].id in ids }
        val mime = if (photos.all { it.isVideo }) "video/*" else if (photos.any { it.isVideo }) "*/*" else "image/*"
        val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).apply { type = mime; putExtra(Intent.EXTRA_STREAM, uris.first()) }
        else Intent(Intent.ACTION_SEND_MULTIPLE).apply { type = mime; putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris)) }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // without ClipData the share sheet itself gets no read permission, and can only show the file name
        val clip = android.content.ClipData("Photos", arrayOf(mime), android.content.ClipData.Item(uris.first()))
        uris.drop(1).forEach { clip.addItem(android.content.ClipData.Item(it)) }
        intent.clipData = clip
        val chooser = Intent.createChooser(intent, "Share Photos")
        if (canAddMore && shown.size > uris.size) {
            val more = ShareMoreProvider.offer(context, shownUris, shown.map { File(it.path) }, shownUris.indexOf(uris.first()))
            val all = android.content.ClipData("Photos", arrayOf(mime), android.content.ClipData.Item(more))
            shownUris.forEach { all.addItem(android.content.ClipData.Item(it)) }
            chooser.clipData = all
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            chooser.putExtra(Intent.EXTRA_CHOOSER_ADDITIONAL_CONTENT_URI, more)
            chooser.putExtra(Intent.EXTRA_CHOOSER_FOCUSED_ITEM_POSITION, 0)
        }
        context.startActivity(chooser)
    }.onFailure { Toast.makeText(context, it.message ?: "Could not share photos", Toast.LENGTH_SHORT).show() }
}

private fun setWallpaper(context: android.content.Context, item: PhotoItem?) {
    if (item == null) return
    runCatching {
        context.startActivity(Intent(context, WallpaperActivity::class.java).putExtra(WallpaperActivity.EXTRA_PATH, item.path))
    }.onFailure { Toast.makeText(context, it.message ?: "Wallpaper options unavailable", Toast.LENGTH_SHORT).show() }
}

private fun editPhoto(context: android.content.Context, item: PhotoItem?) {
    if (item == null) return
    if (!item.isVideo && File(item.path).extension.lowercase() in setOf("jpg", "jpeg", "png", "heic", "heif", "bmp")) {
        context.startActivity(Intent(context, PhotoEditorActivity::class.java).putExtra(PhotoEditorActivity.EXTRA_PATH, item.path))
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(item.path))
        val intent = Intent(Intent.ACTION_EDIT).apply { setDataAndType(uri, if (item.isVideo) "video/*" else "image/*"); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        context.startActivity(Intent.createChooser(intent, if (item.isVideo) "Edit Video" else "Edit Photo"))
    }.onFailure { Toast.makeText(context, "No editor is available", Toast.LENGTH_SHORT).show() }
}

private fun openLens(context: android.content.Context, item: PhotoItem?, toast: (String) -> Unit) {
    if (item == null) return
    runCatching {
        val uri = ShareProvider.uriFor(context, File(item.path))
        val intent = Intent(Intent.ACTION_SEND).apply { type = "image/*"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); setPackage("com.google.android.googlequicksearchbox") }
        context.startActivity(intent)
    }.onFailure { toast("Google Lens isn’t installed") }
}

private class SearchHits(val words: List<String>, val files: List<PhotoItem>, val texts: List<PhotoItem>, val all: List<PhotoItem>)

@Composable
private fun SearchScreen(
    query: String, onQuery: (String) -> Unit, albums: List<AlbumEntry>, photos: List<PhotoItem>, hiddenIds: Set<String>,
    topInset: Dp, bg: Color, textColor: Color, muted: Color, accent: Color,
    onBack: () -> Unit, backEnabled: Boolean, onAlbum: (AlbumEntry) -> Unit, onItem: (List<PhotoItem>, PhotoItem) -> Unit,
) {
    val words = remember(query) { query.trim().lowercase(Locale.ROOT).split(' ').filter { it.isNotEmpty() } }
    fun matches(name: String): Boolean { val lower = name.lowercase(Locale.ROOT); return words.all { it in lower } }
    val foundAlbums = remember(words, albums) {
        if (words.isEmpty()) emptyList<AlbumEntry>() else albums.filter { it.id != GalleryAlbumIds.ALL_PHOTOS && matches(it.name) }.sortedBy { it.name.lowercase(Locale.ROOT) }
    }
    // files: names that match. texts: words seen in the picture. all: both, plus everything inside the matching albums
    val textVersion = OcrStore.version
    val hits by produceState(SearchHits(emptyList(), emptyList(), emptyList(), emptyList()), words, photos, foundAlbums, textVersion) {
        value = if (words.isEmpty()) SearchHits(words, emptyList(), emptyList(), emptyList()) else withContext(Dispatchers.Default) {
            val files = photos.filter { matches("${it.displayName}.${it.extension}") }.sortedByDescending { it.dateTakenMillis }
            val texts = photos.filter { item -> val text = OcrStore.textOf(item); text != null && words.all { it in text } }.sortedByDescending { it.dateTakenMillis }
            val all = (files + texts + foundAlbums.flatMap { it.photos }).distinctBy { it.id }.sortedByDescending { it.dateTakenMillis }
            SearchHits(words, files, texts, all)
        }
    }
    // "" is the summary; "all", "files" and "text" are the full lists behind it
    var listed by remember { mutableStateOf("") }
    BackHandler(enabled = listed.isNotEmpty() && backEnabled) { listed = "" }
    val context = androidx.compose.ui.platform.LocalContext.current
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    // the keyboard comes up for a new search, not on the way back from a result
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    val card = androidx.compose.ui.graphics.lerp(bg, textColor, .12f)
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp
    fun showList(which: String) { focusManager.clearFocus(); listed = which }

    Column(Modifier.fillMaxSize().background(bg).padding(top = topInset).imePadding()) {
        if (listed.isEmpty()) Row(Modifier.fillMaxWidth().height(72.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(50)).background(card).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(SearchLensIcon, null, tint = muted, modifier = Modifier.size(14.dp))
                androidx.compose.foundation.text.BasicTextField(
                    value = query, onValueChange = onQuery, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = textColor, fontSize = 16.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                    modifier = Modifier.weight(1f).padding(start = 10.dp).focusRequester(focus),
                    decorationBox = { field -> Box { if (query.isEmpty()) Text("Search Albums and Items", color = muted, fontSize = 16.sp); field() } },
                )
                if (query.isNotEmpty()) Box(Modifier.size(36.dp).clip(RoundedCornerShape(50)).clickable { onQuery("") }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(15.dp).clip(RoundedCornerShape(50)).background(textColor.copy(alpha = .15f)), contentAlignment = Alignment.Center) {
                        Icon(SearchClearIcon, "Clear", tint = muted, modifier = Modifier.size(15.dp))
                    }
                }
            }
            Text("Cancel", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack).padding(horizontal = 10.dp, vertical = 10.dp))
        } else Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { listed = "" }) { Icon(BackChevron, "Back", tint = textColor) }
            Text(if (listed == "all") "All Results" else query.trim(), color = textColor, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        val ready = words.isNotEmpty() && hits.words == words
        if (listed.isNotEmpty()) {
            val list = when (listed) { "files" -> hits.files; "text" -> hits.texts; else -> hits.all }
            LazyVerticalGrid(
                columns = GridCells.Fixed(4), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom),
                verticalArrangement = Arrangement.spacedBy(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(list, key = { it.id }) { item ->
                    PhotoTile(item, selected = false, showCheckbox = false, hidden = item.id in hiddenIds, accent = accent, onBounds = { _, _ -> }, onClick = { onItem(list, item) }, onLongClick = {}, onEnlarge = {})
                }
            }
        } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
            if (ready && foundAlbums.isEmpty() && hits.all.isEmpty()) item {
                Text("No results.", color = muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 60.dp))
            }
            if (words.isNotEmpty() && OcrStore.status.isNotEmpty()) item(key = "reading") {
                Text(OcrStore.status, color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            items(foundAlbums, key = { "top-${it.path}" }) { entry ->
                SearchSummaryRow(SearchAlbumIcon, entry.name, entry.photos.size, textColor, muted) { onAlbum(entry) }
            }
            if (ready && hits.texts.isNotEmpty()) item(key = "top-text") {
                SearchSummaryRow(TextScanIcon, "Images containing the text, \"${query.trim()}\"", hits.texts.size, textColor, muted) { showList("text") }
            }
            if (ready && hits.files.isNotEmpty()) item(key = "top-files") {
                SearchSummaryRow(SearchFileIcon, "Images or videos with names containing \"${query.trim()}\"", hits.files.size, textColor, muted) { showList("files") }
            }
            if (ready && hits.all.isNotEmpty()) {
                item(key = "count") {
                    val noun = if (hits.all.any { it.isVideo }) "item" else "image"
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${hits.all.size} $noun${if (hits.all.size == 1) "" else "s"}", color = textColor, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { showList("all") }.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("View All", color = muted, fontSize = 14.sp)
                            Icon(SearchChevronIcon, null, tint = muted, modifier = Modifier.padding(start = 10.dp).size(8.dp, 13.dp))
                        }
                    }
                }
                items(hits.all.take(8).chunked(4), key = { "row-${it.first().id}" }) { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { item ->
                            Box(Modifier.weight(1f)) {
                                PhotoTile(item, selected = false, showCheckbox = false, hidden = item.id in hiddenIds, accent = accent, onBounds = { _, _ -> }, onClick = { onItem(hits.all, item) }, onLongClick = {}, onEnlarge = {})
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            if (foundAlbums.isNotEmpty()) item(key = "albums") {
                Text("Albums", color = muted, fontSize = 14.sp, modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp))
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp)).background(card)) {
                    foundAlbums.forEachIndexed { index, entry ->
                        if (index > 0) Divider(color = textColor.copy(alpha = .12f), modifier = Modifier.padding(start = 76.dp))
                        SearchCardRow(entry.photos.firstOrNull(), entry.name, entry.photos.size, context, textColor, muted) { onAlbum(entry) }
                    }
                }
            }
            if (ready && hits.texts.isNotEmpty()) item(key = "recognition") {
                Text("Text Recognition", color = muted, fontSize = 14.sp, modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp))
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp)).background(card)) {
                    SearchCardRow(hits.texts.first(), query.trim(), hits.texts.size, context, textColor, muted) { showList("text") }
                }
            }
            if (ready && hits.files.isNotEmpty()) item(key = "filename") {
                Text("Filename", color = muted, fontSize = 14.sp, modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp))
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp)).background(card)) {
                    SearchCardRow(hits.files.first(), query.trim(), hits.files.size, context, textColor, muted) { showList("files") }
                }
            }
        }
    }
}

@Composable
private fun SearchSummaryRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, count: Int, textColor: Color, muted: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = textColor, modifier = Modifier.size(24.dp))
        Text(label, color = textColor, fontSize = 17.sp, modifier = Modifier.weight(1f).padding(horizontal = 16.dp))
        Text("$count", color = muted, fontSize = 14.sp)
    }
}

@Composable
private fun SearchCardRow(cover: PhotoItem?, label: String, count: Int, context: android.content.Context, textColor: Color, muted: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF1A1A1A))) {
            if (cover != null) AsyncImage(model = remember(cover.id) { stillModel(context, cover) }, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Text(label, color = textColor, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 14.dp))
        Text("$count", color = muted, fontSize = 15.sp)
        Icon(SearchChevronIcon, null, tint = muted, modifier = Modifier.padding(start = 12.dp).size(8.dp, 13.dp))
    }
}

private class Transfer(val copy: Boolean, val done: Int, val total: Int, val bytes: Long, val totalBytes: Long)

@Composable
private fun VideoSurface(path: String, paused: Boolean, state: VideoState, onPause: () -> Unit, onDone: () -> Unit) {
    val activity = androidx.compose.ui.platform.LocalContext.current as? androidx.activity.ComponentActivity
    DisposableEffect(activity) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) onPause()
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            androidx.compose.runtime.withFrameNanos { }
            state.view?.let {
                if (it.duration > 0) state.duration = it.duration
                if (it.isPlaying && !state.scrubbing) state.position = it.currentPosition
            }
        }
    }
    androidx.compose.ui.viewinterop.AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            val video = android.widget.VideoView(context)
            video.setOnPreparedListener { state.attach(it) }
            video.setOnCompletionListener { onDone() }
            video.setOnErrorListener { _, _, _ ->
                Toast.makeText(context, "This video can't be played", Toast.LENGTH_SHORT).show()
                onDone()
                true
            }
            video.setVideoPath(path)
            state.view = video
            android.widget.FrameLayout(context).apply {
                addView(video, android.widget.FrameLayout.LayoutParams(-1, -1, android.view.Gravity.CENTER))
            }
        },
        update = { frame ->
            val video = frame.getChildAt(0) as android.widget.VideoView
            if (paused) video.pause() else video.start()
        },
        onRelease = { frame ->
            state.detach()
            (frame.getChildAt(0) as android.widget.VideoView).stopPlayback()
        },
    )
}
