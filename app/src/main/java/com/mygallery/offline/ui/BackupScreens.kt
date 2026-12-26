package com.mygallery.offline.ui

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mygallery.offline.data.BackupArchive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class BackupColors(val bg: Color, val surface: Color, val text: Color, val muted: Color, val accent: Color, val line: Color)

/** What has been typed on the back-up page; kept while the folder picker is open. */
class BackupDraft(initialFile: String, albumNames: List<String>, val editing: Boolean = false) {
    var fileName by mutableStateOf(initialFile)
    val folderNames = mutableStateListOf<String>().apply { addAll(albumNames) }
    var password by mutableStateOf("")
    var repeat by mutableStateOf("")
    var picking by mutableStateOf(false)

    fun problem(): String? {
        BackupArchive.nameProblem(fileName)?.let { return "File name: $it" }
        folderNames.forEach { name -> BackupArchive.nameProblem(name)?.let { return "Folder name: $it" } }
        if (folderNames.map { it.trim().lowercase(Locale.ROOT) }.toSet().size != folderNames.size) return "Folder names must be different"
        if (password.isEmpty() && !editing) return "Enter a password"
        if (password != repeat) return "The passwords don't match"
        return null
    }
}

private fun Modifier.screen(colors: BackupColors) = fillMaxSize().background(colors.bg)
    .pointerInput(Unit) { detectTapGestures { } }

@Composable
private fun Header(title: String, colors: BackupColors, onBack: () -> Unit, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = colors.text) }
        Text(title, color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 8.dp))
        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Close", tint = colors.text) }
    }
}

@Composable
private fun Field(label: String, value: String, colors: BackupColors, onChange: (String) -> Unit, secret: Boolean = false) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true,
        label = { Text(label) },
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = if (secret) KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.text, unfocusedTextColor = colors.text, cursorColor = colors.accent,
            focusedBorderColor = colors.accent, unfocusedBorderColor = colors.muted,
            focusedLabelColor = colors.accent, unfocusedLabelColor = colors.muted,
        ),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

@Composable
fun BackupSetupScreen(draft: BackupDraft, itemCount: Int?, colors: BackupColors, onClose: () -> Unit, onSave: () -> Unit = {}) {
    BackHandler(onBack = onClose)
    var show by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.screen(colors).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Header(if (draft.editing) "Edit back-up" else "Back-up as zip", colors, onClose, onClose)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (itemCount != null) Text("$itemCount ${if (itemCount == 1) "item" else "items"}", color = colors.muted, fontSize = 15.sp)
            else Text("Leave the password empty to keep the current one.", color = colors.muted, fontSize = 15.sp)
            Field("File name (${BackupArchive.EXTENSION})", draft.fileName, colors, { draft.fileName = it; error = null })
            draft.folderNames.forEachIndexed { index, name ->
                Field(if (draft.folderNames.size == 1) "Folder name" else "Folder ${index + 1} name", name, colors, { draft.folderNames[index] = it; error = null })
            }
            Field("Password", draft.password, colors, { draft.password = it; error = null }, secret = !show)
            Field("Repeat password", draft.repeat, colors, { draft.repeat = it; error = null }, secret = !show)
            Row(Modifier.fillMaxWidth().clickable { show = !show }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = show, onCheckedChange = { show = it }, colors = CheckboxDefaults.colors(checkedColor = colors.accent))
                Text("Show password", color = colors.text, fontSize = 15.sp)
            }
            Text("A forgotten password can't be recovered. Folder names can be seen without it.", color = colors.muted, fontSize = 13.sp)
            error?.let { Text(it, color = Color(0xFFFF6B60), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
        }
        Button(
            onClick = { error = draft.problem(); if (error == null) { if (draft.editing) onSave() else draft.picking = true } },
            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) { Text(if (draft.editing) "Save" else "Back-up", fontSize = 16.sp) }
    }
}

private class Volume(val label: String, val dir: File, val used: Long, val total: Long)
private class Folder(val dir: File, val folderCount: Int)

private fun volumes(context: Context): List<Volume> {
    val dirs: List<Pair<File, Boolean>> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.getSystemService(StorageManager::class.java).storageVolumes
            .mapNotNull { volume -> volume.directory?.let { it to volume.isPrimary } }
    } else listOf(Environment.getExternalStorageDirectory() to true)
    var removable = 0
    return dirs.sortedByDescending { it.second }.mapNotNull { (dir, primary) ->
        runCatching {
            val stat = StatFs(dir.path)
            val label = if (primary) "Phone Storage" else if (removable++ == 0) "External Storage" else "External Storage $removable"
            Volume(label, dir, stat.totalBytes - stat.availableBytes, stat.totalBytes)
        }.getOrNull()
    }
}

private fun subfolders(dir: File, showHidden: Boolean): List<File>? =
    dir.listFiles()?.filter { it.isDirectory && (showHidden || !it.name.startsWith(".")) }

private fun gigabytes(bytes: Long) = String.format(Locale.ROOT, "%.2f", bytes / 1_000_000_000.0)

@Composable
private fun FolderShape(color: Color) {
    Canvas(Modifier.size(65.dp, 49.dp)) {
        val u = size.width / 65f
        val path = Path().apply {
            moveTo(5 * u, 5 * u)
            quadraticTo(5 * u, 0f, 10 * u, 0f)
            lineTo(23 * u, 0f)
            quadraticTo(26.5f * u, 0f, 28.7f * u, 2.9f * u)
            lineTo(32 * u, 7 * u)
            lineTo(60 * u, 7 * u)
            quadraticTo(65 * u, 7 * u, 65 * u, 12 * u)
            lineTo(65 * u, 44 * u)
            quadraticTo(65 * u, 49 * u, 60 * u, 49 * u)
            lineTo(5 * u, 49 * u)
            quadraticTo(0f, 49 * u, 0f, 44 * u)
            lineTo(0f, 12 * u)
            quadraticTo(0f, 7 * u, 5 * u, 7 * u)
            close()
        }
        drawPath(path, color)
    }
}

private fun Modifier.underline(color: Color) = drawBehind {
    drawLine(color, Offset(0f, size.height), Offset(size.width, size.height), 1f)
}

// the same motion as My Video Player's sliding window: Android's accelerate-decelerate over the medium time
private val SlideEasing = Easing { t -> (kotlin.math.cos((t + 1f) * Math.PI).toFloat() / 2f) + 0.5f }

@Composable
fun SlideUp(visible: Boolean, content: @Composable () -> Unit) {
    val duration = LocalContext.current.resources.getInteger(android.R.integer.config_mediumAnimTime)
    val state = remember { MutableTransitionState(false) }
    state.targetState = visible
    AnimatedVisibility(
        visibleState = state,
        enter = slideInVertically(tween(duration, easing = SlideEasing)) { it },
        exit = slideOutVertically(tween(duration, easing = SlideEasing)) { it },
    ) { content() }
}

/** Copy of My Video Player's destination picker. With [pickFile] it chooses a back-up file instead. */
@Composable
fun FolderPicker(
    title: String,
    confirmLabel: String,
    itemCount: Int,
    colors: BackupColors,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onConfirm: (File) -> Unit = {},
    pickFile: ((File) -> Unit)? = null,
    showHidden: Boolean = false,
) {
    val context = LocalContext.current
    var stack by remember { mutableStateOf<List<Pair<String, File>>>(emptyList()) }
    val current = stack.lastOrNull()?.second
    var drives by remember { mutableStateOf<List<Volume>?>(null) }
    var listing by remember { mutableStateOf<Pair<File, Pair<List<Folder>, List<File>>?>?>(null) }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var createError by remember { mutableStateOf<String?>(null) }
    // nothing is typed on this screen: drop the keyboard left over from the page before
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.clearFocus(); keyboard?.hide() }
    LaunchedEffect(Unit) { drives = withContext(Dispatchers.IO) { volumes(context) } }
    LaunchedEffect(current, showHidden) {
        val dir = current ?: return@LaunchedEffect
        listing = dir to withContext(Dispatchers.IO) {
            subfolders(dir, showHidden)?.let { found ->
                val folders = found.sortedBy { it.name.lowercase(Locale.ROOT) }.map { Folder(it, subfolders(it, showHidden)?.size ?: 0) }
                val files = if (pickFile == null) emptyList() else dir.listFiles().orEmpty()
                    .filter { it.isFile && !it.name.startsWith(".") && it.name.endsWith(BackupArchive.EXTENSION, true) }
                    .sortedBy { it.name.lowercase(Locale.ROOT) }
                folders to files
            }
        }
    }
    val back: () -> Unit = { if (stack.isEmpty()) onBack() else { stack = stack.dropLast(1) } }
    BackHandler(onBack = back)
    Box(Modifier.screen(colors)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Header(title, colors, back, onClose)
            Row(Modifier.fillMaxWidth().height(30.dp).background(colors.line).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Image, null, tint = colors.muted, modifier = Modifier.size(18.dp))
                Text(if (pickFile != null) "Choose a ${BackupArchive.EXTENSION} file" else "$itemCount ${if (itemCount == 1) "item" else "items"} selected", color = colors.text, fontSize = 15.sp, modifier = Modifier.padding(start = 9.dp))
            }
            val crumbs = rememberScrollState()
            LaunchedEffect(stack.size, crumbs.maxValue) { crumbs.scrollTo(crumbs.maxValue) }
            Row(Modifier.fillMaxWidth().horizontalScroll(crumbs).height(48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Storage", color = if (stack.isEmpty()) colors.accent else colors.text, fontSize = 17.sp, modifier = Modifier.clickable { stack = emptyList() })
                stack.forEachIndexed { index, crumb ->
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.text, modifier = Modifier.padding(horizontal = 4.dp).size(18.dp))
                    Text(crumb.first, color = if (index == stack.lastIndex) colors.accent else colors.text, fontSize = 17.sp, maxLines = 1,
                        modifier = Modifier.clickable { stack = stack.take(index + 1) })
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val shown = listing?.takeIf { it.first == current }
                when {
                    current == null -> LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp)) {
                        items(drives.orEmpty()) { drive ->
                            Column(
                                Modifier.fillMaxWidth().height(86.dp).underline(colors.line).clickable { stack = listOf(drive.label to drive.dir) },
                                verticalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(drive.label, color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text("${gigabytes(drive.used)} GB of ${gigabytes(drive.total)} GB used", color = colors.muted, fontSize = 13.sp)
                                }
                                val ratio = if (drive.total > 0) (drive.used.toFloat() / drive.total).coerceIn(0f, 1f) else 0f
                                Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF3DDC84).copy(alpha = 0.18f))) {
                                    Box(Modifier.fillMaxWidth(ratio).fillMaxHeight().background(Color(0xFF3DDC84)))
                                }
                            }
                        }
                    }
                    shown == null -> CircularProgressIndicator(color = colors.accent, modifier = Modifier.align(Alignment.Center))
                    shown.second?.let { it.first.isEmpty() && it.second.isEmpty() } != false -> Text(if (shown.second == null) "Can’t open this folder" else if (pickFile != null) "No folders or back-ups" else "No folders", color = colors.muted, fontSize = 15.sp, modifier = Modifier.align(Alignment.Center))
                    else -> LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp)) {
                        items(shown.second?.first.orEmpty(), key = { it.dir.path }) { folder ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 64.dp).underline(colors.line)
                                    .clickable { stack = stack + (folder.dir.name to folder.dir) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FolderShape(colors.muted.copy(alpha = 0.45f))
                                Column(Modifier.weight(1f).padding(start = 19.dp)) {
                                    Text(folder.dir.name, color = colors.text, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (folder.folderCount == 1) "1 folder" else "${folder.folderCount} folders", color = colors.muted, fontSize = 15.sp)
                                }
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.muted)
                            }
                        }
                        items(shown.second?.second.orEmpty(), key = { it.path }) { file ->
                            Column(
                                Modifier.fillMaxWidth().heightIn(min = 64.dp).underline(colors.line).clickable { pickFile?.invoke(file) },
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(file.name, color = colors.text, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(String.format(Locale.ROOT, "%.1f MB", file.length() / 1_000_000.0), color = colors.muted, fontSize = 15.sp)
                            }
                        }
                    }
                }
            }
            createError?.let { Text(it, color = Color(0xFFFF6B60), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
            if (pickFile == null) Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                val enabled = current != null
                val tint = if (enabled) colors.text else colors.text.copy(alpha = 0.4f)
                Column(Modifier.width(72.dp).clickable(enabled = enabled) { newName = ""; createError = null; creating = true }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.CreateNewFolder, null, tint = tint)
                    Text("CREATE", color = tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    Modifier.size(150.dp, 42.dp).clip(RoundedCornerShape(4.dp)).background(colors.accent.copy(alpha = if (enabled) 1f else 0.4f))
                        .clickable(enabled = enabled) { current?.let(onConfirm) },
                    contentAlignment = Alignment.Center,
                ) { Text(confirmLabel, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            }
        }
        if (creating) NameDialog(
            title = "New folder", value = newName, onValueChange = { newName = it },
            surface = colors.surface, textColor = colors.text, accent = colors.accent,
            onCancel = { creating = false },
            onOk = {
                creating = false
                val parent = current
                if (parent != null) {
                    val dir = File(parent, newName.trim())
                    createError = BackupArchive.nameProblem(newName)
                        ?: if (dir.exists()) "A folder with this name already exists" else if (!dir.mkdir()) "Couldn’t create the folder" else null
                    if (createError == null) stack = stack + (dir.name to dir)
                }
            },
        )
    }
}

@Composable
fun BackupProgress(done: Int, total: Int, colors: BackupColors, verb: String = "Backing up", fraction: Float? = null, onCancel: () -> Unit) {
    BackHandler { }
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    Column(Modifier.screen(colors), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = colors.accent)
        Text("$verb $done of $total", color = colors.text, fontSize = 16.sp, modifier = Modifier.padding(vertical = 16.dp))
        if (fraction != null) Text("${(fraction.coerceIn(0f, 1f) * 100).toInt()}%", color = colors.text, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
        TextButton(onClick = onCancel) { Text("Cancel", color = colors.accent) }
    }
}
