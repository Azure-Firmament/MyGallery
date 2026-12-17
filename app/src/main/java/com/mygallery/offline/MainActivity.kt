@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.mygallery.offline

import android.Manifest
import android.app.WallpaperManager
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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

private enum class Page { PHOTOS, ALBUMS, ALBUM, OTHER_ALBUMS, SETTINGS, BIN }
private data class PhotoGroup(val title: String, val photos: List<PhotoItem>)
private data class AlbumEntry(val id: String, val name: String, val path: String, val photos: List<PhotoItem>, val other: Boolean = false)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.BLACK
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

    var splash by remember { mutableStateOf(true) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var photos by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var binPhotos by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var skipped by remember { mutableStateOf<List<com.mygallery.offline.data.SkippedFolder>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var storageError by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableStateOf(Page.PHOTOS) }
    var rootScroll by remember { mutableFloatStateOf(0f) }
    var albumPath by remember { mutableStateOf("") }
    var albumTitle by remember { mutableStateOf("") }
    var albumParentOther by remember { mutableStateOf(false) }
    var binOrigin by remember { mutableStateOf(Page.ALBUMS) }
    var selectedPhotos by remember { mutableStateOf(setOf<String>()) }
    var selectedAlbums by remember { mutableStateOf(setOf<String>()) }
    var viewerItems by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var viewerIndex by remember { mutableIntStateOf(0) }
    var viewerInfo by remember { mutableStateOf(false) }
    var viewerZoom by remember { mutableFloatStateOf(1f) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var textInput by remember { mutableStateOf("") }
    var pendingDestination by remember { mutableStateOf<AlbumEntry?>(null) }
    var sortChoice by remember { mutableStateOf(GalleryAlbumSortIds.MANUAL) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    val selectionMode = selectedPhotos.isNotEmpty() || selectedAlbums.isNotEmpty()

    val readPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    var permissionRefresh by remember { mutableIntStateOf(0) }
    val readLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionRefresh++
        refreshTick++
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
            runCatching {
                photos = repository.scanPhotos()
                binPhotos = repository.scanBin()
                skipped = repository.scanSkippedFolders()
            }.onFailure { storageError = it.localizedMessage ?: "Could not scan photos." }
            loading = false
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

    val albumEntries = remember(photos, prefs.manuallyAddedOtherAlbumNames) {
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
    val selectedAlbumEntries = albumEntries.filter { it.path in selectedAlbums }
    val activePhotos = when (page) {
        Page.BIN -> binPhotos
        Page.ALBUM -> if (albumPath == "__ALL__") photos.sortedByDescending { it.dateTakenMillis }
            else photos.filter { it.albumPath == albumPath }.sortedByDescending { it.dateTakenMillis }
        else -> photos.filter { it.albumPath == albumPath }.sortedByDescending { it.dateTakenMillis }
    }
    val photosForPage = when (page) {
        Page.PHOTOS -> photos.filter { photo ->
            val entry = albumEntries.firstOrNull { it.path == photo.albumPath }
            entry != null && prefs.isAlbumShownInPhotos(entry.id)
        }.sortedByDescending { it.dateTakenMillis }
        Page.BIN -> binPhotos
        Page.ALBUM -> activePhotos
        else -> emptyList()
    }

    fun showToast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
    fun launchAllFilesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
            runCatching { context.startActivity(intent) }.onFailure { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        } else {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        }
    }
    fun clearSelection() { selectedPhotos = emptySet(); selectedAlbums = emptySet() }
    fun doRefresh() { refreshTick++ }

    BackHandler(enabled = viewerItems.isNotEmpty() || selectionMode || page !in setOf(Page.PHOTOS, Page.ALBUMS)) {
        when {
            viewerItems.isNotEmpty() -> { viewerItems = emptyList(); viewerInfo = false }
            selectionMode -> clearSelection()
            page == Page.BIN -> { page = binOrigin; clearSelection() }
            page == Page.ALBUM && albumParentOther -> { page = Page.OTHER_ALBUMS; albumParentOther = false }
            page == Page.ALBUM -> { page = Page.ALBUMS; albumPath = ""; albumTitle = "" }
            page == Page.OTHER_ALBUMS -> page = Page.ALBUMS
            else -> page = Page.PHOTOS
        }
    }

    MaterialTheme(colorScheme = scheme) {
        Surface(Modifier.fillMaxSize(), color = bg) {
            when {
                splash -> BrandSplash()
                repository.storageAccess() == com.mygallery.offline.data.StorageAccess.NONE -> AccessGate(
                    onAllFiles = ::launchAllFilesSettings,
                    onLimited = { readLauncher.launch(readPermission) },
                    onSkip = { showToast("Allow image access to view photos on this device.") },
                )
                viewerItems.isNotEmpty() -> ViewerScreen(
                    photos = viewerItems, index = viewerIndex.coerceIn(0, viewerItems.lastIndex),
                    showInfo = viewerInfo, zoom = viewerZoom,
                    onBack = { viewerItems = emptyList(); viewerInfo = false },
                    onIndex = { viewerIndex = it; viewerZoom = 1f; viewerInfo = false },
                    onZoom = { viewerZoom = it }, onInfo = { viewerInfo = !viewerInfo },
                    onDelete = {
                        val item = viewerItems.getOrNull(viewerIndex)
                        if (item != null) scope.launch {
                            runCatching {
                                if (item.isTrashed) repository.deleteForever(listOf(item.id)) else repository.trashPhotos(listOf(item))
                            }.onSuccess {
                                viewerItems = emptyList(); doRefresh()
                                showToast(if (item.isTrashed) "Deleted forever" else "1 moved to Bin")
                            }.onFailure { showToast(it.message ?: "Could not delete photo") }
                        }
                    },
                    onMore = { sheet = "viewer_more" }, onShare = { sharePhotos(context, listOfNotNull(viewerItems.getOrNull(viewerIndex))) },
                    bg = Color.Black,
                )
                else -> Box(Modifier.fillMaxSize().background(bg)) {
                    when (page) {
                        Page.PHOTOS, Page.ALBUM -> PhotoGrid(
                            photos = photosForPage, columns = prefs.columns,
                            selected = selectedPhotos, selectionMode = selectedPhotos.isNotEmpty(),
                            topSpacer = if (selectionMode) 64.dp else if (page == Page.ALBUM) 64.dp else 152.dp,
                            bottomSpace = if (selectionMode) 78.dp else 16.dp,
                            muted = muted, textColor = textColor, accent = accent, line = line,
                            onTap = { item ->
                                if (selectedPhotos.isNotEmpty()) selectedPhotos = selectedPhotos - item.id
                                else { viewerItems = photosForPage; viewerIndex = photosForPage.indexOfFirst { it.id == item.id }.coerceAtLeast(0); viewerInfo = false }
                            },
                            onLong = { item -> selectedPhotos = selectedPhotos + item.id; selectedAlbums = emptySet() },
                            onDate = { group ->
                                val ids = group.map { it.id }.toSet()
                                selectedPhotos = if (selectedPhotos.containsAll(ids)) selectedPhotos - ids else selectedPhotos + ids
                            },
                            onZoomColumns = { new -> scope.launch { prefRepository.setColumns(new) } },
                            onScroll = { rootScroll = it },
                        )
                        Page.ALBUMS, Page.OTHER_ALBUMS -> AlbumListScreen(
                            entries = albumEntries,
                            dockOrder = prefs.dockOrder,
                            manualOrder = prefs.manualMoreOrder,
                            sortId = prefs.albumSortId,
                            inOtherScreen = page == Page.OTHER_ALBUMS,
                            selected = selectedAlbums,
                            selectedMode = selectedAlbums.isNotEmpty(),
                            topSpacer = if (selectionMode) 64.dp else 152.dp,
                            bg = bg, textColor = textColor, muted = muted, accent = accent, line = line,
                            binCount = binPhotos.size,
                            onOpen = { entry, fromOther ->
                                if (selectedAlbums.isNotEmpty()) {
                                    if (entry.path.isNotEmpty()) selectedAlbums = if (entry.path in selectedAlbums) selectedAlbums - entry.path else selectedAlbums + entry.path
                                } else if (entry.id == GalleryAlbumIds.ALL_PHOTOS) {
                                    albumPath = "__ALL__"; albumTitle = "All Photos"; albumParentOther = false; page = Page.ALBUM
                                } else {
                                    albumPath = entry.path; albumTitle = entry.name; albumParentOther = fromOther; page = Page.ALBUM
                                }
                            },
                            onLong = { entry -> if (entry.id != GalleryAlbumIds.ALL_PHOTOS) { selectedAlbums = selectedAlbums + entry.path; selectedPhotos = emptySet() } },
                            onOpenOther = { page = Page.OTHER_ALBUMS },
                            onOpenBin = { binOrigin = page; page = Page.BIN },
                            onTapSort = { sheet = "sort" },
                            onScroll = { rootScroll = it },
                        )
                        Page.SETTINGS -> SettingsScreen(
                            prefs = prefs, skipped = skipped, muted = muted, textColor = textColor, accent = accent, line = line,
                            onTheme = { value -> scope.launch { prefRepository.setTheme(value) } },
                            onColumns = { value -> scope.launch { prefRepository.setColumns(value) } },
                            onBack = { page = Page.PHOTOS },
                            onSkipped = { sheet = "skipped" },
                        )
                        Page.BIN -> PhotoGrid(
                            photos = binPhotos, columns = prefs.columns, selected = selectedPhotos,
                            selectionMode = selectedPhotos.isNotEmpty(), topSpacer = 64.dp,
                            bottomSpace = if (selectedPhotos.isNotEmpty()) 78.dp else 12.dp,
                            muted = muted, textColor = textColor, accent = accent, line = line,
                            onTap = { item ->
                                if (selectedPhotos.isNotEmpty()) selectedPhotos = selectedPhotos - item.id
                                else { viewerItems = binPhotos; viewerIndex = binPhotos.indexOfFirst { it.id == item.id }.coerceAtLeast(0) }
                            },
                            onLong = { item -> selectedPhotos = selectedPhotos + item.id },
                            onDate = { group -> val ids = group.map { it.id }.toSet(); selectedPhotos = if (selectedPhotos.containsAll(ids)) emptySet() else selectedPhotos + ids },
                            onZoomColumns = { new -> scope.launch { prefRepository.setColumns(new) } },
                            onScroll = {},
                        )
                    }

                    if (page == Page.PHOTOS && !selectionMode) RootHeader(
                        selectedTab = Page.PHOTOS, scroll = rootScroll,
                        onPhotos = { rootScroll = 0f }, onAlbums = { page = Page.ALBUMS; rootScroll = 0f },
                        onGrid = { scope.launch { prefRepository.cycleColumns() } }, onSort = {}, onSettings = { page = Page.SETTINGS },
                        textColor = textColor, muted = muted, accent = accent, bg = bg,
                    )
                    if (page == Page.ALBUMS && !selectionMode) RootHeader(
                        selectedTab = Page.ALBUMS, scroll = rootScroll,
                        onPhotos = { page = Page.PHOTOS; rootScroll = 0f }, onAlbums = { rootScroll = 0f }, onGrid = {}, onSort = { sheet = "sort" }, onSettings = { page = Page.SETTINGS },
                        textColor = textColor, muted = muted, accent = accent, bg = bg,
                    )
                    if (selectionMode) SelectionTopBar(
                        count = if (selectedPhotos.isNotEmpty()) selectedPhotos.size else selectedAlbums.size,
                        onClear = ::clearSelection, onToggleAll = {
                            if (selectedPhotos.isNotEmpty()) {
                                val all = photosForPage.map { it.id }.toSet()
                                selectedPhotos = if (selectedPhotos.containsAll(all)) emptySet() else all
                            } else {
                                val all = albumEntries.filter { it.id != GalleryAlbumIds.ALL_PHOTOS && (page != Page.OTHER_ALBUMS || it.other) }.map { it.path }.toSet()
                                selectedAlbums = if (selectedAlbums.containsAll(all)) emptySet() else all
                            }
                        }, bg = surfaceColor, textColor = textColor, accent = accent,
                    )
                    if (page in setOf(Page.ALBUM, Page.OTHER_ALBUMS, Page.SETTINGS, Page.BIN) && !selectionMode) SubPageHeader(
                        title = when (page) { Page.ALBUM -> albumTitle; Page.OTHER_ALBUMS -> "Other Albums"; Page.SETTINGS -> "Settings"; Page.BIN -> "Bin"; else -> "" },
                        showGrid = page == Page.ALBUM, textColor = textColor, onBack = {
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
                        textColor = textColor, line = line,
                        onAction = { action ->
                            when (action) {
                                "Share" -> if (selectedAlbums.isNotEmpty()) sharePhotos(context, selectedAlbumEntries.flatMap { it.photos }) else sharePhotos(context, photosForPage.filter { it.id in selectedPhotos })
                                "Move/Copy" -> sheet = "move"
                                "Create" -> sheet = "create"
                                "Delete" -> if (page == Page.BIN) scope.launch {
                                    runCatching { repository.deleteForever(selectedPhotos.toList()) }.onSuccess { clearSelection(); doRefresh(); showToast("Deleted forever") }.onFailure { showToast(it.message ?: "Delete failed") }
                                } else if (selectedAlbums.isNotEmpty()) dialog = "delete_albums" else scope.launch {
                                    runCatching { repository.trashPhotos(photosForPage.filter { it.id in selectedPhotos }) }
                                        .onSuccess { val n = selectedPhotos.size; clearSelection(); doRefresh(); showToast("$n moved to Bin") }
                                        .onFailure { showToast(it.message ?: "Could not move photos to Bin") }
                                }
                                "Restore" -> scope.launch {
                                    runCatching { repository.restorePhotos(selectedPhotos.toList()) }
                                        .onSuccess { clearSelection(); doRefresh(); showToast("Restored") }
                                        .onFailure { showToast(it.message ?: "Restore failed") }
                                }
                                "More" -> sheet = if (selectedAlbums.isNotEmpty()) "album_more" else "photo_more"
                                "Rename" -> { textInput = selectedAlbumEntries.firstOrNull()?.name.orEmpty(); dialog = "rename_album" }
                            }
                        },
                    )
                    if (page == Page.ALBUM && albumPath == "__ALL__") {
                        // The virtual All Photos album uses the complete library.
                    }
                    if (loading) Text("Scanning photos…", color = muted, modifier = Modifier.align(Alignment.Center))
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
                            SheetRow("Select all", onClick = { selectedAlbums = albumEntries.map { it.path }.toSet(); sheet = null })
                            SheetRow(if (selectedAlbumEntries.all { it.path in prefs.dockOrder }) "Move to More Albums" else "Pin to dock", onClick = {
                                val newDock = prefs.dockOrder.toMutableList()
                                selectedAlbumEntries.forEach { entry ->
                                    if (entry.other) showToast("Albums in Other Albums can’t be pinned")
                                    else if (entry.path in newDock) newDock.remove(entry.path) else newDock.add(entry.path)
                                }
                                scope.launch { prefRepository.setDockOrder(newDock) }; clearSelection(); sheet = null
                            })
                            SheetRow("Add to Other Albums", onClick = { scope.launch { prefRepository.setManuallyAddedOtherAlbumNames(prefs.manuallyAddedOtherAlbumNames + selectedAlbumEntries.map { it.path }) }; clearSelection(); sheet = null })
                            SheetRow("Show in Photos", onClick = { scope.launch { selectedAlbumEntries.forEach { prefRepository.setAlbumShowInPhotos(it.id, true) } }; clearSelection(); sheet = null })
                            SheetRow("Hide from Photos", onClick = { scope.launch { selectedAlbumEntries.forEach { prefRepository.setAlbumShowInPhotos(it.id, false) } }; clearSelection(); sheet = null })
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
                            skipped.forEach { Text("${it.path}\n${it.reason}", color = muted, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) }
                        }
                        "viewer_more" -> {
                            SheetRow("Move/Copy", onClick = { sheet = "move" })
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
                    text = { OutlinedTextField(value = textInput, onValueChange = { textInput = it }, singleLine = true, label = { Text("Name") }) },
                    confirmButton = { TextButton(onClick = {
                        val type = dialog
                        dialog = null
                        when (type) {
                            "rename_album" -> scope.launch {
                                val selected = selectedAlbumEntries.singleOrNull()
                                if (selected == null) return@launch
                                runCatching { repository.renameAlbum(selected.path, textInput) }
                                    .onSuccess { clearSelection(); doRefresh(); showToast("Renamed") }
                                    .onFailure { showToast(it.message ?: "Rename failed") }
                            }
                            "new_album" -> scope.launch {
                                val root = File(Environment.getExternalStorageDirectory(), "Pictures")
                                runCatching { repository.createAlbum(root.absolutePath, textInput) }
                                    .onSuccess { doRefresh(); showToast("Album created") }
                                    .onFailure { showToast(it.message ?: "Could not create album") }
                            }
                            else -> scope.launch {
                                val item = if (type == "rename_viewer") viewerItems.getOrNull(viewerIndex) else photosForPage.firstOrNull { it.id in selectedPhotos }
                                if (item != null) runCatching { repository.renamePhoto(item, textInput) }
                                    .onSuccess { viewerItems = emptyList(); clearSelection(); doRefresh(); showToast("Renamed") }
                                    .onFailure { showToast(it.message ?: "Rename failed") }
                            }
                        }
                    }) { Text(if (dialog == "new_album") "Create" else "Rename", color = accent) } },
                    dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
                )
                "delete_albums" -> AlertDialog(
                    onDismissRequest = { dialog = null },
                    title = { Text("Delete ${selectedAlbums.size} album${if (selectedAlbums.size == 1) "" else "s"}?") },
                    text = { Text("${selectedAlbumEntries.sumOf { it.photos.size }} photos move to the Bin and can be restored for 30 days.", color = muted) },
                    confirmButton = { TextButton(onClick = {
                        dialog = null
                        scope.launch {
                            runCatching { repository.trashPhotos(selectedAlbumEntries.flatMap { it.photos }) }
                                .onSuccess { clearSelection(); doRefresh(); showToast("Moved to Bin") }
                                .onFailure { showToast(it.message ?: "Delete failed") }
                        }
                    }) { Text("Delete", color = Danger) } },
                    dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
                )
            }
        }
    }
}

@Composable
private fun AccessGate(onAllFiles: () -> Unit, onLimited: () -> Unit, onSkip: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color(0xFF14213D)).padding(horizontal = 28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.mipmap.app_icon), contentDescription = "MyGallery", modifier = Modifier.size(96.dp).clip(RoundedCornerShape(22.dp)))
        Spacer(Modifier.height(28.dp))
        Text("MyGallery", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        Text("Gallery needs access to your files to show your photos. Nothing leaves your device.", color = Color(0xFFE1E6F0), fontSize = 16.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAllFiles, modifier = Modifier.fillMaxWidth()) { Text("Allow file access") }
        TextButton(onClick = onLimited) { Text("Continue with limited photo access", color = Color.White) }
        TextButton(onClick = onSkip) { Text("Not now", color = Color(0xFFB8C5DC)) }
    }
}

@Composable
private fun RootHeader(selectedTab: Page, scroll: Float, onPhotos: () -> Unit, onAlbums: () -> Unit, onGrid: () -> Unit, onSort: () -> Unit, onSettings: () -> Unit, textColor: Color, muted: Color, accent: Color, bg: Color) {
    BoxWithConstraints(Modifier.fillMaxWidth().height((152f - 96f * scroll.coerceIn(0f, 1f)).dp).background(bg)) {
        val w = maxWidth
        val p = scroll.coerceIn(0f, 1f)
        val size = (32f + (w.value * .0578f - 32f) * p).sp
        val top = (95.5f + (w.value * .0592f - 95.5f) * p).dp
        val photosLeft = (29.2f + (w.value * .282f - 29.2f) * p).dp
        val albumsExpanded = 29.2f + 94f + 18.8f
        val albumsLeft = (albumsExpanded + (w.value * .527f - albumsExpanded) * p).dp
        val activeColor = if (p >= .7f) Color(0xFF168CF0) else textColor
        Text("Photos", modifier = Modifier.offset(photosLeft, top).clickable(onClick = onPhotos), color = if (selectedTab == Page.PHOTOS) activeColor else muted, fontSize = size, fontWeight = if (p >= .5f) FontWeight.Medium else FontWeight.Light, maxLines = 1)
        Text("Albums", modifier = Modifier.offset(albumsLeft, top).clickable(onClick = onAlbums), color = if (selectedTab == Page.ALBUMS) activeColor else muted, fontSize = size, fontWeight = if (p >= .5f) FontWeight.Medium else FontWeight.Light, maxLines = 1)
        val buttonTop = (99.5f + (w.value * .0936f - 119.5f) * p).dp
        IconButton(onClick = if (selectedTab == Page.PHOTOS) onGrid else onSort, modifier = Modifier.align(Alignment.TopEnd).padding(end = 48.dp).offset(y = buttonTop - 8.dp).size(40.dp)) {
            Icon(if (selectedTab == Page.PHOTOS) Icons.Outlined.GridView else Icons.Outlined.Sort, contentDescription = if (selectedTab == Page.PHOTOS) "Grid size" else "Sort albums", tint = textColor)
        }
        IconButton(onClick = onSettings, modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp).offset(y = buttonTop - 8.dp).size(40.dp)) {
            Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = textColor)
        }
    }
}

@Composable
private fun SubPageHeader(title: String, showGrid: Boolean, textColor: Color, onBack: () -> Unit, onGrid: () -> Unit, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp).background(MaterialTheme.colorScheme.background).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Back", tint = textColor) }
        Text(title, modifier = Modifier.weight(1f), color = textColor, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (showGrid) IconButton(onClick = onGrid) { Icon(Icons.Outlined.GridView, contentDescription = "Grid size", tint = textColor) }
        IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = textColor) }
    }
}

@Composable
private fun SelectionTopBar(count: Int, onClear: () -> Unit, onToggleAll: () -> Unit, bg: Color, textColor: Color, accent: Color) {
    Row(Modifier.fillMaxWidth().height(64.dp).background(bg).padding(start = 10.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onToggleAll, modifier = Modifier.size(46.dp)) {
            Box(Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Check, contentDescription = "Select all", tint = Color.Black, modifier = Modifier.size(19.dp))
            }
        }
        Text("$count selected", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, color = textColor, fontSize = 19.sp, fontWeight = FontWeight.Medium)
        IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, contentDescription = "Clear selection", tint = textColor) }
    }
}

@Composable
private fun SelectionActionBar(isBin: Boolean, isAlbumSelection: Boolean, renameEnabled: Boolean, textColor: Color, line: Color, onAction: (String) -> Unit) {
    val items = when {
        isBin -> listOf("Restore" to Icons.Outlined.Restore, "Delete" to Icons.Outlined.Delete)
        isAlbumSelection -> listOf("Share" to Icons.Outlined.Share, "Delete" to Icons.Outlined.Delete, "Rename" to Icons.Outlined.Edit, "More" to Icons.Outlined.MoreVert)
        else -> listOf("Share" to Icons.Outlined.Share, "Move/Copy" to Icons.Outlined.Folder, "Create" to Icons.Outlined.GridView, "Delete" to Icons.Outlined.Delete, "More" to Icons.Outlined.MoreVert)
    }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(72.dp).align(Alignment.BottomCenter).background(MaterialTheme.colorScheme.background).border(width = 0.5.dp, color = line), verticalAlignment = Alignment.CenterVertically) {
            items.forEach { (label, icon) ->
                val enabled = label != "Rename" || renameEnabled
                Column(Modifier.weight(1f).fillMaxHeight().clickable(enabled = enabled) { onAction(label) }.padding(top = 8.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(icon, contentDescription = label, tint = if (enabled) textColor else textColor.copy(alpha = .35f), modifier = Modifier.size(24.dp))
                    Text(label, color = if (enabled) textColor else textColor.copy(alpha = .35f), fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun PhotoGrid(photos: List<PhotoItem>, columns: Int, selected: Set<String>, selectionMode: Boolean, topSpacer: Dp, bottomSpace: Dp, muted: Color, textColor: Color, accent: Color, line: Color, onTap: (PhotoItem) -> Unit, onLong: (PhotoItem) -> Unit, onDate: (List<PhotoItem>) -> Unit, onZoomColumns: (Int) -> Unit, onScroll: (Float) -> Unit) {
    val groups = remember(photos, columns) { groupPhotos(photos, columns) }
    val state = rememberLazyGridState()
    val density = LocalDensity.current
    var pinchRaw by remember { mutableFloatStateOf(columns.toFloat()) }
    LaunchedEffect(columns) { pinchRaw = columns.toFloat() }
    LaunchedEffect(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) {
        val offsetDp = if (state.firstVisibleItemIndex == 0) with(density) { state.firstVisibleItemScrollOffset.toDp().value } else 96f
        onScroll((offsetDp / 96f).coerceIn(0f, 1f))
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = state,
        modifier = Modifier.fillMaxSize().pointerInput(columns) {
            detectTransformGestures { _, _, zoom, _ ->
                if (zoom != 1f) {
                    pinchRaw = (pinchRaw - kotlin.math.ln(zoom) / kotlin.math.ln(1.22f)).coerceIn(3f, 8f)
                    val snapped = pinchRaw.toInt().coerceIn(3, 8)
                    if (snapped != columns) onZoomColumns(snapped)
                }
            }
        },
        contentPadding = PaddingValues(bottom = bottomSpace),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "top-spacer") { Spacer(Modifier.height(topSpacer)) }
        if (photos.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                Text("Nothing here yet.", modifier = Modifier.fillMaxWidth().padding(top = 60.dp, bottom = 60.dp), color = muted, textAlign = TextAlign.Center)
            }
        } else groups.forEachIndexed { groupIndex, group ->
            item(span = { GridItemSpan(maxLineSpan) }, key = "heading-$groupIndex-${group.title}") {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp).heightIn(min = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(group.title, modifier = Modifier.weight(1f), color = muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    if (selectionMode) {
                        val allSelected = group.photos.all { it.id in selected }
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).border(1.5.dp, if (allSelected) accent else muted, RoundedCornerShape(5.dp)).background(if (allSelected) accent else Color.Transparent).clickable { onDate(group.photos) }, contentAlignment = Alignment.Center) {
                            if (allSelected) Icon(Icons.Outlined.Check, contentDescription = "Select date", tint = Color.Black, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
            items(group.photos, key = { it.id }) { item ->
                PhotoTile(item, selected = item.id in selected, showCheckbox = selectionMode, accent = accent, onClick = { onTap(item) }, onLongClick = { onLong(item) })
            }
        }
    }
}

@Composable
private fun PhotoTile(item: PhotoItem, selected: Boolean, showCheckbox: Boolean, accent: Color, onClick: () -> Unit, onLongClick: () -> Unit) {
    val scale by animateFloatAsState(if (selected) .86f else 1f, label = "tile-scale")
    Box(Modifier.aspectRatio(1f).background(if (selected) Color(0x4D808080) else Color.Transparent).combinedClickable(onClick = onClick, onLongClick = onLongClick), contentAlignment = Alignment.Center) {
        AsyncImage(model = File(item.path), contentDescription = item.displayName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(scale).clip(if (selected) RoundedCornerShape(10.dp) else RoundedCornerShape(0.dp)))
        if (showCheckbox) {
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp).clip(RoundedCornerShape(5.dp)).border(2.dp, Color.White, RoundedCornerShape(5.dp)).background(if (selected) accent else Color.Transparent), contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = Color.Black, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun AlbumListScreen(entries: List<AlbumEntry>, dockOrder: List<String>, manualOrder: List<String>, sortId: String, inOtherScreen: Boolean, selected: Set<String>, selectedMode: Boolean, topSpacer: Dp, bg: Color, textColor: Color, muted: Color, accent: Color, line: Color, binCount: Int, onOpen: (AlbumEntry, Boolean) -> Unit, onLong: (AlbumEntry) -> Unit, onOpenOther: () -> Unit, onOpenBin: () -> Unit, onTapSort: () -> Unit, onScroll: (Float) -> Unit) {
    val scrollState = rememberLazyListState()
    val density = LocalDensity.current
    LaunchedEffect(scrollState.firstVisibleItemIndex, scrollState.firstVisibleItemScrollOffset) {
        val offsetDp = if (scrollState.firstVisibleItemIndex == 0) with(density) { scrollState.firstVisibleItemScrollOffset.toDp().value } else 96f
        onScroll((offsetDp / 96f).coerceIn(0f, 1f))
    }
    val regular = entries.filterNot { it.other }
    val other = entries.filter { it.other }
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
    val dockEntries = if (inOtherScreen) emptyList() else {
        val matching = dockOrder.mapNotNull { id -> if (id == GalleryAlbumIds.ALL_PHOTOS) null else regular.firstOrNull { it.id == id || (id == GalleryAlbumIds.CAMERA && it.id == GalleryAlbumIds.CAMERA) } }
        (listOf(AlbumEntry(GalleryAlbumIds.ALL_PHOTOS, "All Photos", "__ALL__", entries.flatMap { it.photos })) + sortSection(matching).distinctBy { it.id })
    }
    val undocked = regular.filterNot { e -> dockEntries.any { it.path == e.path } }
    val sortedMore = sortSection(undocked)
    val shownOther = if (inOtherScreen) other else emptyList()
    LazyColumn(state = scrollState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = if (selectedMode) 78.dp else 8.dp)) {
        item(key = "album-spacer") { Spacer(Modifier.height(topSpacer)) }
        if (!inOtherScreen) {
            item(key = "dock") { AlbumGrid(entries = dockEntries, selected = selected, selectedMode = selectedMode, textColor = textColor, muted = muted, accent = accent, onOpen = { onOpen(it, false) }, onLong = onLong) }
            item(key = "more-title") { Text("More Albums", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 2.dp)) }
            item(key = "more-grid") {
                val rows = sortedMore.chunked(3).map { it.toMutableList() }
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    rows.forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { entry -> Box(Modifier.weight(1f)) { AlbumTile(entry, entry.path in selected, selectedMode, textColor, muted, accent, { onOpen(entry, false) }, { onLong(entry) }) } }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    val otherCount = other.sumOf { it.photos.size }
                    AlbumTile(AlbumEntry("__OTHER__", "Other Albums", "__OTHER__", other.flatMap { it.photos }, true), false, false, textColor, muted, accent, onClick = onOpenOther, onLong = {})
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
}

@Composable
private fun AlbumGrid(entries: List<AlbumEntry>, selected: Set<String>, selectedMode: Boolean, textColor: Color, muted: Color, accent: Color, onOpen: (AlbumEntry) -> Unit, onLong: (AlbumEntry) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        entries.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { entry -> Box(Modifier.weight(1f)) { AlbumTile(entry, entry.path in selected, selectedMode, textColor, muted, accent, { onOpen(entry) }, { onLong(entry) }) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AlbumTile(entry: AlbumEntry, selected: Boolean, showCheckbox: Boolean, textColor: Color, muted: Color, accent: Color, onClick: () -> Unit, onLong: () -> Unit) {
    Column(Modifier.padding(bottom = 8.dp).combinedClickable(onClick = onClick, onLongClick = onLong)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1A1A1A)), contentAlignment = Alignment.Center) {
            val cover = entry.photos.firstOrNull()
            if (cover != null) AsyncImage(model = File(cover.path), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(Icons.Outlined.Folder, null, tint = muted, modifier = Modifier.size(38.dp))
            if (selected) Box(Modifier.fillMaxSize().border(3.dp, accent, RoundedCornerShape(14.dp)))
            if (showCheckbox) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(RoundedCornerShape(5.dp)).border(2.dp, Color.White, RoundedCornerShape(5.dp)).background(if (selected) accent else Color.Transparent), contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Outlined.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
            }
        }
        Text(entry.name, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text("${entry.photos.size} items", color = muted, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun SettingsScreen(prefs: GalleryPrefs, skipped: List<com.mygallery.offline.data.SkippedFolder>, muted: Color, textColor: Color, accent: Color, line: Color, onTheme: (GalleryTheme) -> Unit, onColumns: (Int) -> Unit, onBack: () -> Unit, onSkipped: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 64.dp, bottom = 24.dp)) {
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
            Column(Modifier.weight(1f)) { Text("Skipped folders", color = textColor); Text("Photos only. Hidden folders and folders with a .nomedia file are ignored.", color = muted, fontSize = 13.sp) }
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
private fun ViewerScreen(photos: List<PhotoItem>, index: Int, showInfo: Boolean, zoom: Float, onBack: () -> Unit, onIndex: (Int) -> Unit, onZoom: (Float) -> Unit, onInfo: () -> Unit, onDelete: () -> Unit, onMore: () -> Unit, onShare: () -> Unit, bg: Color) {
    val item = photos.getOrNull(index) ?: return
    var dragAmount by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AsyncImage(
            model = File(item.path), contentDescription = item.displayName, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom }
                .pointerInput(index) { detectHorizontalDragGestures(onHorizontalDrag = { _, amount -> dragAmount += amount }, onDragEnd = { if (dragAmount > 60) onIndex((index - 1).coerceAtLeast(0)) else if (dragAmount < -60) onIndex((index + 1).coerceAtMost(photos.lastIndex)); dragAmount = 0f }) }
                .pointerInput(index) { detectTapGestures(onDoubleTap = { onZoom(if (zoom > 1f) 1f else 2.2f) }) },
        )
        Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = 24.dp, start = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, null, tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(DateFormat.getDateInstance(DateFormat.LONG).format(Date(item.dateTakenMillis)), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(item.dateTakenMillis)), color = Color.LightGray, fontSize = 14.sp)
            }
            IconButton(onClick = onInfo) { Icon(Icons.Outlined.Info, "Info", tint = Color.White) }
        }
        if (showInfo) Card(Modifier.align(Alignment.Center).fillMaxWidth(.78f), colors = CardDefaults.cardColors(containerColor = Color(0xF2333333)), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(20.dp)) {
                InfoRow("Name", item.displayName)
                InfoRow("Time", DateFormat.getDateTimeInstance().format(Date(item.dateTakenMillis)))
                InfoRow("Size", "${"%.1f".format(Locale.ROOT, item.sizeBytes / 1048576.0)} MB · ${item.width} × ${item.height}")
                InfoRow("Path", item.path)
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xCC000000)).padding(bottom = 18.dp)) {
            androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                items(photos.size) { ix ->
                    AsyncImage(model = File(photos[ix].path), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.padding(horizontal = 1.dp).size(if (ix == index) 38.dp else 26.dp).clip(RoundedCornerShape(3.dp)).clickable { onIndex(ix) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                ViewerAction("Share", Icons.Outlined.Share, onShare)
                ViewerAction("Info", Icons.Outlined.Info, onInfo)
                ViewerAction("Delete", Icons.Outlined.Delete, onDelete)
                ViewerAction("More", Icons.Outlined.MoreVert, onMore)
            }
        }
    }
}

@Composable
private fun ViewerAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(25.dp))
        Text(label, color = Color.White, fontSize = 12.sp)
    }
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
            .onFailure { toast(it.message ?: "Could not move photos") }
    }
}
