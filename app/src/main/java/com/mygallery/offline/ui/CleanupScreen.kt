package com.mygallery.offline.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mygallery.offline.data.CleanupKind
import com.mygallery.offline.data.CleanupStore
import com.mygallery.offline.data.PhotoItem
import com.mygallery.offline.data.ThumbnailCache
import com.mygallery.offline.data.isVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun sizeText(bytes: Long): String =
    if (bytes < 1048576L) "${(bytes + 512) / 1024} KB" else "%.2f MB".format(Locale.ROOT, bytes / 1048576.0)

private fun dayText(millis: Long): String {
    val year = SimpleDateFormat("yyyy", Locale.UK)
    val pattern = if (year.format(Date(millis)) == year.format(Date())) "d MMMM" else "d MMMM yyyy"
    return SimpleDateFormat(pattern, Locale.UK).format(Date(millis))
}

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
    onRemoveFromBackup: (Set<String>, () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(photos.isEmpty()) { CleanupStore.scan(context, photos) }
    val byId = remember(photos) { photos.associateBy { it.id } }
    // sets shrink by themselves as items are deleted; newest set first
    fun resolve(groups: List<List<String>>?): List<List<PhotoItem>>? =
        groups?.map { ids -> ids.mapNotNull { byId[it] } }
            ?.filter { it.size > 1 }
            ?.sortedByDescending { group -> group.maxOf { it.dateTakenMillis } }
    val duplicates = resolve(CleanupStore.duplicates)
    val similar = resolve(CleanupStore.similar)
    val expanded = remember { mutableStateListOf<String>() }
    var confirm by remember { mutableStateOf(false) }

    fun openSets(kind: CleanupKind, sets: List<List<PhotoItem>>?) {
        CleanupStore.selected.clear()
        expanded.clear()
        sets?.forEach { expanded.add(it.first().id) }
        CleanupStore.open = kind
    }

    val open = CleanupStore.open
    if (open == null) {
        Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState()).padding(top = topSpacer, bottom = 24.dp)) {
            SummaryCard("Duplicates", duplicates, CleanupStore.status, textColor, muted, accent) {
                openSets(CleanupKind.DUPLICATES, duplicates)
            }
            SummaryCard("Similar Images", similar, CleanupStore.similarStatus, textColor, muted, accent) {
                openSets(CleanupKind.SIMILAR, similar)
            }
        }
        return
    }

    val sets = (if (open == CleanupKind.DUPLICATES) duplicates else similar).orEmpty()
    val chosen = sets.flatten().filter { it.id in CleanupStore.selected }
    Column(Modifier.fillMaxSize().background(bg)) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = topSpacer, bottom = 8.dp)) {
            item(key = "total") {
                val total = sets.sumOf { group -> group.sumOf { it.sizeBytes } }
                Text(
                    if (sets.isEmpty()) "Nothing left to review" else "${sets.size} set${if (sets.size == 1) "" else "s"} in total (${sizeText(total)}).",
                    color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                )
            }
            sets.forEach { group ->
                val key = group.first().id
                val isOpen = key in expanded
                val all = group.all { it.id in CleanupStore.selected }
                item(key = "set:$key") {
                    Row(
                        Modifier.fillMaxWidth().height(50.dp)
                            .clickable { if (isOpen) expanded.remove(key) else expanded.add(key) }
                            .padding(start = 20.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (isOpen) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            if (isOpen) "Collapse" else "Expand", tint = textColor, modifier = Modifier.size(20.dp),
                        )
                        Text(dayText(group.maxOf { it.dateTakenMillis }), color = textColor, fontSize = 16.sp, modifier = Modifier.weight(1f).padding(start = 6.dp))
                        Text(sizeText(group.sumOf { it.sizeBytes }), color = muted, fontSize = 13.sp)
                        Box(
                            Modifier.padding(start = 4.dp).size(36.dp).clickable {
                                val ids = group.map { it.id }
                                CleanupStore.selected.removeAll(ids.toSet())
                                if (!all) CleanupStore.selected.addAll(ids)
                            },
                            Alignment.Center,
                        ) {
                            SquareCheck(all, muted.copy(alpha = .6f), accent)
                        }
                    }
                }
                if (isOpen) {
                    group.chunked(4).forEachIndexed { index, row ->
                        item(key = "row:$key:$index") {
                            Row(Modifier.padding(bottom = 1.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                                row.forEach { item ->
                                    val picked = item.id in CleanupStore.selected
                                    ReviewThumb(
                                        item, picked, accent, Modifier.weight(1f).aspectRatio(1f),
                                        onView = { onView(group, item) },
                                        onToggle = {
                                            if (picked) CleanupStore.selected.remove(item.id) else CleanupStore.selected.add(item.id)
                                        },
                                    )
                                }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
        if (sets.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(muted.copy(alpha = .2f)))
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 20.dp), Alignment.Center) {
                Box(
                    Modifier.size(242.dp, 46.dp).clip(RoundedCornerShape(23.dp))
                        .background(if (chosen.isEmpty()) accent.copy(alpha = .4f) else accent)
                        .clickable(enabled = chosen.isNotEmpty()) { confirm = true },
                    Alignment.Center,
                ) {
                    Text("Delete", color = bg, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
    if (confirm) {
        val emptied = sets.count { group -> group.all { it.id in CleanupStore.selected } }
        val warning = if (emptied == 0) "" else " $emptied set${if (emptied == 1) "" else "s"} will have no copy left."
        val paths = chosen.map { it.path }.toSet()
        val backedUp = remember(paths) { com.mygallery.offline.data.BackupSync.tracked(context, paths).first }
        if (backedUp) WarningDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete ${chosen.size}?") },
            text = { Text("Some of these are in a back-up. Originals go to the Bin for 30 days.$warning") },
            confirmButton = {
                DialogButtons {
                    DialogButton("Delete Original", onClick = { confirm = false; onDelete(chosen) })
                    DialogButton("Remove from Back-Up", onClick = { confirm = false; onRemoveFromBackup(paths) { CleanupStore.selected.clear() } })
                    DialogButton("Both", onClick = { confirm = false; onRemoveFromBackup(paths) { onDelete(chosen) } })
                    DialogButton("Cancel", cancel = true, onClick = { confirm = false })
                }
            },
        ) else WarningDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Move ${chosen.size} to Bin?") },
            text = { Text("They can be restored for 30 days.$warning") },
            confirmButton = {
                DialogButton("Move", onClick = {
                    confirm = false
                    onDelete(chosen)
                })
            },
            dismissButton = { DialogButton("Cancel", cancel = true, onClick = { confirm = false }) },
        )
    }
}

@Composable
private fun SummaryCard(
    title: String,
    sets: List<List<PhotoItem>>?,
    status: String,
    textColor: Color,
    muted: Color,
    accent: Color,
    onClick: () -> Unit,
) {
    val found = !sets.isNullOrEmpty()
    val items = sets.orEmpty().flatten()
    Column(
        Modifier.fillMaxWidth().padding(start = CardMargin, end = CardMargin, top = 16.dp)
            .glassCard(textColor)
            .clickable(enabled = found, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (found) Text(
                "${items.size} items", color = accent, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = .16f)).padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        if (found) {
            // two from each of the first sets, side by side
            val preview = sets.orEmpty().flatMap { it.take(2) }.take(4)
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                preview.forEachIndexed { index, item ->
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))) {
                        PreviewImage(item, Modifier.fillMaxSize())
                        if (index == 3 && items.size > 4) Box(Modifier.fillMaxSize().background(Color(0x73000000)), Alignment.Center) {
                            Text("+${items.size - 4}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                repeat(4 - preview.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (found && status.isEmpty()) {
            val ink = if (accent.luminance() > 0.35f) Color(0xFF14161C) else Color.White
            Row(
                Modifier.padding(top = 18.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(50)).background(accent).clickable(onClick = onClick),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.CleaningServices, null, tint = ink, modifier = Modifier.size(20.dp))
                Text("Clean Up Now (${sizeText(items.sumOf { it.sizeBytes })})", color = ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
            }
        } else {
            val line = when {
                status.isNotEmpty() -> status
                sets == null -> "Waiting to scan"
                else -> "None found"
            }
            Text(
                line, color = muted, fontSize = 16.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 22.dp),
            )
        }
    }
}

@Composable
private fun PreviewImage(item: PhotoItem, modifier: Modifier) {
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
    AsyncImage(model, item.displayName, contentScale = ContentScale.Crop, modifier = modifier.background(Color(0xFF222222)))
}

@Composable
private fun SquareCheck(checked: Boolean, outline: Color, accent: Color) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        Modifier.size(18.dp).clip(shape).background(if (checked) accent else Color.Transparent)
            .border(2.dp, if (checked) accent else outline, shape),
        Alignment.Center,
    ) {
        if (checked) Icon(Icons.Filled.Check, "Selected", tint = Color.White, modifier = Modifier.size(14.dp))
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
    Box(modifier.combinedClickable(onClick = onView, onLongClick = onToggle)) {
        PreviewImage(item, Modifier.fillMaxSize())
        Box(Modifier.align(Alignment.TopEnd).size(34.dp).clickable(onClick = onToggle), Alignment.Center) {
            SquareCheck(picked, Color.White, accent)
        }
        Text(
            sizeText(item.sizeBytes), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
        )
    }
}
