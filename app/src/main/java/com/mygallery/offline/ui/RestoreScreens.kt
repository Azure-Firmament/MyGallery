package com.mygallery.offline.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mygallery.offline.data.BackupArchive
import com.mygallery.offline.data.BackupContents
import com.mygallery.offline.data.RestoreResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** The "Add album" floating window. */
@Composable
fun AddAlbumChoice(colors: BackupColors, onNew: () -> Unit, onRestore: () -> Unit, onCancel: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0x80000000)).pointerInput(Unit) { detectTapGestures { onCancel() } },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.navigationBarsPadding().padding(start = 32.dp, end = 32.dp, bottom = 51.dp).widthIn(max = 347.dp).fillMaxWidth()
                .clip(RoundedCornerShape(46.dp)).background(colors.surface).pointerInput(Unit) { detectTapGestures { } }
                .padding(vertical = 24.dp),
        ) {
            listOf("New Album" to onNew, "From Back-Up" to onRestore, "Cancel" to onCancel).forEach { (label, action) ->
                Box(Modifier.fillMaxWidth().height(60.dp).clickable(onClick = action), contentAlignment = Alignment.Center) {
                    Text(label, color = colors.accent, fontSize = 18.sp)
                }
            }
        }
    }
}

private class RestoreDraft {
    var file by mutableStateOf<File?>(null)
    var password by mutableStateOf("")
    var contents by mutableStateOf<BackupContents?>(null)
    val names = mutableStateListOf<String>()
    var picking by mutableStateOf(false)
}

/** A back-up file and destination already chosen, so only the password and names are left. */
class RestorePreset(val file: File, val password: String, val parent: File)

/** Choose a .mzs, enter its password, name the albums, choose where to extract. */
@Composable
fun RestoreFlow(open: Boolean, colors: BackupColors, toast: (String) -> Unit, onClose: () -> Unit, showHidden: Boolean = false, preset: RestorePreset? = null, onDone: (RestoreResult) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // a fresh draft for each opening, kept while the window slides away
    var draft by remember { mutableStateOf(RestoreDraft()) }
    var wasOpen by remember { mutableStateOf(false) }
    if (open != wasOpen) {
        wasOpen = open
        if (open) draft = RestoreDraft().apply { if (preset != null) { file = preset.file; password = preset.password } }
    }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun extract(parent: File) {
        val source = draft.file
        val contents = draft.contents
        if (source == null || contents == null || progress != null) return
        val password = draft.password
        val names = draft.names.toList()
        progress = 0 to contents.items.size
        job = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    BackupArchive.restore(context, source, password, contents, names, parent, { ensureActive() }) { done, total -> progress = done to total }
                }
                onDone(result)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { toast(failure.message ?: "Restore failed") }
            finally { progress = null }
        }
    }

    val file = draft.file
    if (open && file != null) {
        val contents = draft.contents
        val back: () -> Unit = {
            error = null
            if (busy) Unit else if (contents != null) { draft.contents = null } else if (preset != null) { onClose() } else { draft.file = null }
        }
        BackHandler(onBack = back)
        var show by remember { mutableStateOf(false) }
        Column(
            Modifier.fillMaxSize().background(colors.bg).pointerInput(Unit) { detectTapGestures { } }
                .statusBarsPadding().navigationBarsPadding().imePadding(),
        ) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = colors.text) }
                Text("From Back-Up", color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Close", tint = colors.text) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Text(file.name, color = colors.muted, fontSize = 15.sp)
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.text, unfocusedTextColor = colors.text, cursorColor = colors.accent,
                    focusedBorderColor = colors.accent, unfocusedBorderColor = colors.muted,
                    focusedLabelColor = colors.accent, unfocusedLabelColor = colors.muted,
                )
                if (contents == null) {
                    OutlinedTextField(
                        value = draft.password, onValueChange = { draft.password = it; error = null }, singleLine = true,
                        label = { Text("Password") },
                        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        colors = fieldColors, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    Row(Modifier.fillMaxWidth().clickable { show = !show }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = show, onCheckedChange = { show = it }, colors = CheckboxDefaults.colors(checkedColor = colors.accent))
                        Text("Show password", color = colors.text, fontSize = 15.sp)
                    }
                } else {
                    Text("${contents.items.size} ${if (contents.items.size == 1) "item" else "items"}", color = colors.muted, fontSize = 15.sp)
                    draft.names.forEachIndexed { index, name ->
                        OutlinedTextField(
                            value = name, onValueChange = { draft.names[index] = it; error = null }, singleLine = true,
                            label = { Text(if (draft.names.size == 1) "Album name" else "Album ${index + 1} name") },
                            colors = fieldColors, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                }
                error?.let { Text(it, color = Color(0xFFFF6B60), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
            Button(
                enabled = !busy,
                onClick = {
                    if (contents == null) {
                        busy = true
                        val target = draft
                        scope.launch {
                            try {
                                val opened = withContext(Dispatchers.IO) { BackupArchive.open(file, target.password) }
                                target.names.clear()
                                target.names.addAll(opened.folders)
                                target.contents = opened
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (failure: Exception) { error = failure.message ?: "Couldn't read this file" }
                            finally { busy = false }
                        }
                    } else {
                        error = draft.names.firstNotNullOfOrNull { BackupArchive.nameProblem(it) }
                            ?: if (draft.names.map { it.trim().lowercase(Locale.ROOT) }.toSet().size != draft.names.size) "Album names must be different" else null
                        if (error == null) { if (preset != null) extract(preset.parent) else draft.picking = true }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) { Text(if (contents == null) "Open" else if (preset != null) "Add" else "Choose folder", fontSize = 16.sp) }
        }
    }

    SlideUp(visible = open && (draft.file == null || draft.picking)) {
        val choosingFile = remember { draft.file == null }
        if (choosingFile) FolderPicker(
            "From Back-Up", "", 0, colors, onBack = onClose, onClose = onClose,
            pickFile = { draft.password = ""; draft.contents = null; error = null; draft.file = it },
            showHidden = showHidden,
        ) else FolderPicker(
            "Extract", "EXTRACT HERE", draft.contents?.items?.size ?: 0, colors,
            onBack = { draft.picking = false }, onClose = onClose,
            onConfirm = { parent -> extract(parent) },
        )
    }
    progress?.let { BackupProgress(it.first, it.second, colors, "Restoring") { job?.cancel() } }
}
