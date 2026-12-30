package com.mygallery.offline.ui

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.DocumentsContract
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mygallery.offline.data.BackupEdit
import com.mygallery.offline.data.SyncInput
import com.mygallery.offline.data.LinkedBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** More > Back-up for albums already backed up. [albumDirs] are the selected albums' folders. */
@Composable
fun ManageBackup(
    targets: List<LinkedBackup>,
    albumDirs: Set<String>,
    colors: BackupColors,
    toast: (String) -> Unit,
    onNew: () -> Unit,
    current: suspend (LinkedBackup) -> SyncInput, onRemoved: (LinkedBackup, Boolean) -> Unit, onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosen by remember(targets) { mutableStateOf(targets.singleOrNull()) }
    var draft by remember(targets) { mutableStateOf<BackupDraft?>(null) }
    var stopping by remember(targets) { mutableStateOf(false) }
    var removing by remember(targets) { mutableStateOf(false) }
    var asking by remember(targets) { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val unlock = rememberScreenLock("Edit Back-Up")
    if (targets.isEmpty()) return
    val backup = chosen
    val editing = draft

    if (editing != null && backup != null) {
        BackupSetupScreen(editing, null, colors, onClose) {
            if (job?.isActive != true) job = scope.launch {
                progress = 0 to 0
                try {
                    withContext(Dispatchers.IO) {
                        BackupEdit.save(context, backup.file, editing.fileName, editing.password, editing.folderNames.toList(), { ensureActive() }) { done, total -> progress = done to total }
                    }
                    toast("Back-up updated")
                    onClose()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    toast(failure.message ?: "Couldn't save the changes")
                } finally {
                    progress = null
                }
            }
        }
    } else if (backup != null && (removing || asking)) {
        fun take(stop: Boolean) {
            scope.launch {
                try {
                    val now = current(backup)
                    withContext(Dispatchers.IO) { BackupEdit.albumContents(context, backup.file, albumDirs, now.files, true) }
                    onRemoved(backup, stop)
                } catch (failure: Exception) {
                    toast(failure.message ?: "Couldn't remove these items")
                }
                onClose()
            }
        }
        BlurredAlertDialog(
            onDismissRequest = onClose,
            title = { Text(if (removing) "Remove from Back-Up?" else "Stop Back-Up?") },
            text = {
                Text(
                    if (removing) "This album’s current items will be deleted from the back-up file. New items will still be synced."
                    else "This album’s current items will stay in the back-up file.",
                )
            },
            confirmButton = {
                Row {
                    if (removing) TextButton(onClick = { take(false) }) { Text("Remove") }
                    else {
                        TextButton(onClick = {
                            runCatching { BackupEdit.stop(context, backup.file, albumDirs) }
                                .onSuccess { toast("Back-up stopped. The file was kept") }.onFailure { toast(it.message ?: "Couldn't stop") }
                            onClose()
                        }) { Text("Continue") }
                        TextButton(onClick = { take(true) }) { Text("Remove & Stop") }
                    }
                }
            },
            dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
        )
    } else if (backup == null) BlurredAlertDialog(
        onDismissRequest = onClose,
        title = { Text("Which Back-Up?") },
        text = { Column { targets.forEach { Text(it.file.name, Modifier.fillMaxWidth().clickable { chosen = it }.padding(vertical = 12.dp)) } } },
        confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    ) else if (!stopping) BlurredAlertDialog(
        onDismissRequest = onClose,
        title = { Text(backup.file.name) },
        text = {
            val multi = remember(backup) { runCatching { BackupEdit.folderNames(context, backup.file).size > 1 }.getOrDefault(false) }
            Column {
                listOfNotNull<Pair<String, () -> Unit>>(
                    "Edit Back-Up" to {
                        unlock {
                            runCatching { BackupDraft(backup.file.nameWithoutExtension, BackupEdit.folderNames(context, backup.file), true) }
                                .onSuccess { draft = it }.onFailure { toast(it.message ?: "Couldn't open this back-up"); onClose() }
                        }
                    },
                    if (multi) "Remove from Back-Up" to { removing = true } else null,
                    "Stop Back-Up" to { stopping = true },
                    "New Back-Up" to onNew,
                    "Find Back-Up" to { showInFiles(context, backup.file, toast); onClose() },
                ).forEach { (label, action) -> Text(label, Modifier.fillMaxWidth().clickable(onClick = action).padding(vertical = 14.dp)) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    ) else {
        val several = backup.folders.size > 1 && backup.folders.any { dirs -> dirs.none { it in albumDirs } }
        fun stop(dirs: Set<String>?) {
            runCatching { BackupEdit.stop(context, backup.file, dirs) }
                .onSuccess { toast("Back-up stopped. The file was kept") }.onFailure { toast(it.message ?: "Couldn't stop") }
            onClose()
        }
        val multi = remember(backup) { runCatching { BackupEdit.folderNames(context, backup.file).size > 1 }.getOrDefault(false) }
        // one album of several: say what stays behind first, if anything does
        fun stopAlbum() {
            scope.launch {
                val left = runCatching {
                    val now = current(backup)
                    withContext(Dispatchers.IO) { BackupEdit.albumContents(context, backup.file, albumDirs, now.files, false) }
                }.getOrDefault(1)
                if (left > 0) asking = true else stop(albumDirs)
            }
        }
        BlurredAlertDialog(
            onDismissRequest = onClose,
            title = { Text("Stop Back-Up?") },
            text = { Text("${backup.file.name} stays where it is, but will no longer be synced.") },
            confirmButton = {
                Row {
                    if (several) TextButton(onClick = { stopAlbum() }) { Text("This Album") }
                    TextButton(onClick = { if (!several && multi) stopAlbum() else stop(null) }) { Text(if (several) "Whole Back-Up" else "Stop") }
                }
            },
            dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
        )
    }
    progress?.let { BackupProgress(it.first, it.second, colors, "Saving") { job?.cancel() } }
}

/** Opens the folder holding [file] in a file manager, through the system's storage provider. */
private fun showInFiles(context: Context, file: File, toast: (String) -> Unit) {
    val folder = file.parentFile
    if (folder == null || !file.isFile) {
        toast("The back-up file is no longer there")
        return
    }
    val primary = Environment.getExternalStorageDirectory().absolutePath
    val path = folder.absolutePath
    val documentId = if (path == primary || path.startsWith("$primary/")) {
        "primary:" + path.removePrefix(primary).trimStart('/')
    } else {
        val rest = path.removePrefix("/storage/")
        rest.substringBefore('/') + ":" + rest.substringAfter('/', "")
    }
    val uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", documentId)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure { toast("Couldn't open the folder: $path") }
}
