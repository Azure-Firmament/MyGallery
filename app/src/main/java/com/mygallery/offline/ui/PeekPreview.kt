package com.mygallery.offline.ui

import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.exifinterface.media.ExifInterface
import coil.compose.AsyncImage
import com.mygallery.offline.data.PhotoItem
import com.mygallery.offline.data.ThumbnailCache
import com.mygallery.offline.data.isVideo
import java.io.File

/** The hold-to-preview card. The grid's gesture owns the finger; this only holds what is shown. */
class PeekState {
    var item by mutableStateOf<PhotoItem?>(null)
        private set
    var closing by mutableStateOf(false)
        private set
    var keep by mutableStateOf(false)
    var hovered by mutableStateOf<String?>(null)
        private set
    var token by mutableIntStateOf(0)
        private set
    var list: List<PhotoItem> = emptyList()
        private set
    var from: Rect = Rect.Zero
        private set
    var barRect: Rect = Rect.Zero
    var mediaRect: Rect = Rect.Zero
    var onAction: (String) -> Unit = {}

    val actions: List<String>
        get() = if (item?.isTrashed == true) listOf("Restore", "Delete") else listOf("Share", "Edit", "Delete", "More")

    fun open(photo: PhotoItem, photos: List<PhotoItem>, tile: Rect) {
        list = photos; from = tile; barRect = Rect.Zero
        closing = false; keep = false; hovered = null; token++
        item = photo
    }

    fun move(point: Offset) {
        val names = actions
        hovered = if (barRect.contains(point)) names[((point.x - barRect.left) / (barRect.width / names.size)).toInt().coerceIn(0, names.lastIndex)] else null
    }

    fun release(lifted: Boolean) {
        val action = if (lifted) hovered else null
        if (action == null) { hovered = null; close() } else onAction(action)
    }

    /** Where a button sits, for the delete and restore animation. */
    fun buttonRect(name: String): Rect {
        val width = barRect.width / actions.size
        val left = barRect.left + width * actions.indexOf(name)
        return Rect(left, barRect.top, left + width, barRect.bottom)
    }

    fun close() { closing = true }
    fun clear() { item = null; keep = false; closing = false; hovered = null }
}

private fun initialAspect(context: android.content.Context, item: PhotoItem): Float {
    val path = if (item.isVideo) ThumbnailCache.fileFor(context, item).path else item.path
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return if (item.width > 0 && item.height > 0) item.width.toFloat() / item.height else 1f
    val aspect = bounds.outWidth.toFloat() / bounds.outHeight
    if (item.isVideo) return aspect
    val orientation = runCatching { ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
    return if (orientation in 5..8) 1f / aspect else aspect
}

@Composable
fun PeekOverlay(state: PeekState, surface: Color, textColor: Color, accent: Color) {
    val item = state.item ?: return
    val context = LocalContext.current
    val density = LocalDensity.current
    val progress = remember(state.token) { Animatable(0f) }
    LaunchedEffect(state.token, state.closing) {
        if (state.closing) { progress.animateTo(0f, tween(170)); state.clear() }
        else progress.animateTo(1f, tween(240, easing = CubicBezierEasing(.2f, .9f, .25f, 1.08f)))
    }
    var aspect by remember(state.token) { mutableFloatStateOf(initialAspect(context, item)) }
    // The holding finger already belongs to the grid; any other finger stops here.
    BoxWithConstraints(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        },
        contentAlignment = Alignment.Center,
    ) {
        val maxMediaWidth = maxWidth * 0.94f
        val maxMediaHeight = maxHeight * 0.86f - 116.dp
        var mediaWidth = maxMediaWidth
        var mediaHeight = mediaWidth / aspect
        if (mediaHeight > maxMediaHeight) { mediaHeight = maxMediaHeight; mediaWidth = mediaHeight * aspect }
        val cardWidth = if (mediaWidth < 260.dp) 260.dp else mediaWidth
        val cardHeight = mediaHeight + 116.dp
        val rootWidth = constraints.maxWidth.toFloat()
        val rootHeight = constraints.maxHeight.toFloat()
        with(density) {
            val w = cardWidth.toPx()
            val top = (rootHeight - cardHeight.toPx()) / 2f
            val mediaTop = top + 52.dp.toPx()
            val barTop = mediaTop + mediaHeight.toPx()
            state.barRect = Rect((rootWidth - w) / 2f, barTop, (rootWidth + w) / 2f, barTop + 64.dp.toPx())
            state.mediaRect = Rect((rootWidth - mediaWidth.toPx()) / 2f, mediaTop, (rootWidth + mediaWidth.toPx()) / 2f, barTop)
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }.background(Color(0x99000000)))
        Column(
            Modifier.requiredSize(cardWidth, cardHeight).graphicsLayer {
                val p = progress.value
                val start = if (size.width > 0f) state.from.width / size.width else 1f
                scaleX = start + (1f - start) * p
                scaleY = scaleX
                translationX = (state.from.center.x - rootWidth / 2f) * (1f - p)
                translationY = (state.from.center.y - rootHeight / 2f) * (1f - p)
                alpha = (p * 2f).coerceIn(0f, 1f)
            }.clip(RoundedCornerShape(18.dp)).background(surface),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                Text(java.text.SimpleDateFormat("d MMM yyyy, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(item.dateTakenMillis)), color = textColor, fontSize = 15.sp, maxLines = 1)
            }
            Box(Modifier.size(mediaWidth, mediaHeight).background(Color.Black)) {
                key(state.token) {
                    if (item.isVideo) {
                        AsyncImage(model = ThumbnailCache.fileFor(context, item), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        LoopingVideo(item.path) { aspect = it }
                    } else AsyncImage(model = File(item.path), contentDescription = item.displayName, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
            }
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                state.actions.forEach { name ->
                    val tint = if (state.hovered == name) accent else textColor
                    val icon = when (name) {
                        "Share" -> Icons.Outlined.Share
                        "Edit" -> Icons.Outlined.Edit
                        "Delete" -> Icons.Outlined.Delete
                        "Restore" -> Icons.Outlined.Restore
                        else -> Icons.Outlined.MoreVert
                    }
                    Column(Modifier.weight(1f).graphicsLayer { val s = if (state.hovered == name) 1.15f else 1f; scaleX = s; scaleY = s }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, name, tint = tint, modifier = Modifier.size(25.dp))
                        Text(name, color = tint, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** Plays with sound, on a loop, with no controls. */
@Composable
private fun LoopingVideo(path: String, onAspect: (Float) -> Unit) {
    val player = remember { MediaPlayer() }
    DisposableEffect(Unit) { onDispose { runCatching { player.release() } } }
    AndroidView(modifier = Modifier.fillMaxSize(), factory = { context ->
        TextureView(context).apply {
            isOpaque = false
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                    runCatching {
                        player.setDataSource(path)
                        val surface = Surface(texture)
                        player.setSurface(surface)
                        surface.release()
                        player.isLooping = true
                        player.setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) onAspect(w.toFloat() / h) }
                        player.setOnPreparedListener { it.start() }
                        player.prepareAsync()
                    }
                }
                override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {}
                override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean = true
                override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {}
            }
        }
    })
}
