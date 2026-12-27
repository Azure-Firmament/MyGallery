package com.mygallery.offline.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import coil.compose.AsyncImage
import com.mygallery.offline.data.CleanupKind
import com.mygallery.offline.data.CleanupStore
import com.mygallery.offline.data.PhotoItem
import com.mygallery.offline.data.ThumbnailCache
import com.mygallery.offline.data.isVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private fun megabytes(bytes: Long) = "%.1f MB".format(Locale.ROOT, bytes / 1048576.0)

@Composable
fun CleanupScreen(
    photos: List<PhotoItem>,
    topSpacer: Dp,
    bg: Color,
    textColor: Color,
    muted: Color,
    accent: Color,
    onView: (List<PhotoItem>, PhotoItem) -> Unit,
    onDelete: (List<PhotoItem>) -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(photos.isEmpty()) { CleanupStore.scan(context, photos) }
    val byId = remember(photos) { photos.associateBy { it.id } }
    // groups shrink by themselves as items are deleted
    fun resolve(groups: List<List<String>>?): List<List<PhotoItem>>? =
        groups?.map { ids -> ids.mapNotNull { byId[it] } }?.filter { it.size > 1 }
    val duplicates = resolve(CleanupStore.duplicates)
    val similar = resolve(CleanupStore.similar)
    val card = lerp(bg, textColor, .12f)

    val open = CleanupStore.open
    if (open == null) {
        Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState()).padding(top = topSpacer, bottom = 24.dp)) {
            SummaryCard("Duplicates", duplicates, CleanupStore.status, card, textColor, muted) {
                CleanupStore.selected.clear()
                // the oldest of each set stays
                duplicates?.forEach { group -> CleanupStore.selected.addAll(group.drop(1).map { it.id }) }
                CleanupStore.open = CleanupKind.DUPLICATES
            }
            SummaryCard("Similar Images", similar, CleanupStore.similarStatus, card, textColor, muted) {
                CleanupStore.selected.clear()
                CleanupStore.open = CleanupKind.SIMILAR
            }
        }
        return
    }

    val groups = (if (open == CleanupKind.DUPLICATES) duplicates else similar).orEmpty()
    val chosen = groups.flatten().filter { it.id in CleanupStore.selected }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(bg)) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = topSpacer, bottom = 12.dp)) {
            if (groups.isEmpty()) {
                item { Text("Nothing left to review", color = muted, modifier = Modifier.padding(16.dp)) }
            }
            items(groups, key = { it.first().id }) { group ->
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text("${group.size} items · ${megabytes(group.sumOf { it.sizeBytes })}", color = muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                    group.chunked(3).forEach { row ->
                        Row(Modifier.padding(bottom = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            row.forEach { item ->
                                val picked = item.id in CleanupStore.selected
                                ReviewThumb(
                                    item, picked, accent, Modifier.weight(1f).aspectRatio(1f),
                                    onView = { onView(group, item) },
                                    onToggle = {
                                        if (picked) {
                                            CleanupStore.selected.remove(item.id)
                                        } else if (group.count { it.id in CleanupStore.selected } >= group.size - 1) {
                                            Toast.makeText(context, "Keep at least one in each group", Toast.LENGTH_SHORT).show()
                                        } else {
                                            CleanupStore.selected.add(item.id)
                                        }
                                    },
                                )
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        if (chosen.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().background(card).clickable { confirm = true }.navigationBarsPadding().padding(16.dp), Alignment.Center) {
                Text("Move ${chosen.size} to Bin · ${megabytes(chosen.sumOf { it.sizeBytes })}", color = accent, fontWeight = FontWeight.Medium)
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Move ${chosen.size} to Bin?") },
            text = { Text("They can be restored for 30 days.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    onDelete(chosen)
                }) { Text("Move") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SummaryCard(
    title: String,
    groups: List<List<PhotoItem>>?,
    status: String,
    card: Color,
    textColor: Color,
    muted: Color,
    onClick: () -> Unit,
) {
    val detail = when {
        status.isNotEmpty() -> status
        groups == null -> "Waiting to scan"
        groups.isEmpty() -> "None found"
        else -> "${groups.size} group${if (groups.size == 1) "" else "s"} · ${groups.sumOf { it.size }} items"
    }
    Column(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp)
            .clip(RoundedCornerShape(20.dp)).background(card)
            .clickable(enabled = !groups.isNullOrEmpty(), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 18.dp),
    ) {
        Text(title, color = textColor, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Text(detail, color = muted, fontSize = 14.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReviewThumb(
    item: PhotoItem,
    picked: Boolean,
    accent: Color,
    modifier: Modifier,
    onView: () -> Unit,
    onToggle: () -> Unit,
) {
    val context = LocalContext.current
    val model by produceState<File?>(null, item.id, item.modifiedAtMillis) {
        value = withContext(Dispatchers.IO) {
            if (item.isVideo) {
                ThumbnailCache.generate(context, item)
                ThumbnailCache.fileFor(context, item).takeIf { it.length() > 0L }
            } else {
                ThumbnailCache.modelFor(context, item)
            }
        }
    }
    Box(modifier.background(Color(0xFF222222)).combinedClickable(onClick = onToggle, onLongClick = onView)) {
        AsyncImage(model, item.displayName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(
            Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape)
                .background(if (picked) accent else Color(0x66000000)),
            Alignment.Center,
        ) {
            if (picked) Icon(Icons.Filled.Check, "Selected", tint = Color.White, modifier = Modifier.size(16.dp))
        }
        if (item.isVideo) {
            Text("Video", color = Color.White, fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomStart).padding(4.dp))
        }
    }
}
