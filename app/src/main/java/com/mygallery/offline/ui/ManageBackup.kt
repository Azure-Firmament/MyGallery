package com.mygallery.offline.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.FolderOpen
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.DocumentsContract
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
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

enum class ManageAction { EDIT, REMOVE, STOP }

/** An option picked in the Back-Up sheet. [draft] is filled in for [ManageAction.EDIT]. */
class ManageRequest(val backup: LinkedBackup, val action: ManageAction, val draft: BackupDraft? = null)

/** The options of one back-up, as rows for a card in the menu sheet. */
@Composable
fun BackupOptionRows(
    backup: LinkedBackup,
    toast: (String) -> Unit,
    onRequest: (ManageRequest) -> Unit,
    onNew: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val unlock = rememberScreenLock("Edit Back-Up")
    val multi = remember(backup) { runCatching { BackupEdit.folderNames(context, backup.file).size > 1 }.getOrDefault(false) }
    SheetRow("Edit Back-Up", Icons.Outlined.Edit, onClick = {
        unlock {
            runCatching { BackupDraft(backup.file.nameWithoutExtension, BackupEdit.folderNames(context, backup.file), true) }
                .onSuccess { onRequest(ManageRequest(backup, ManageAction.EDIT, it)) }
                .onFailure { toast(it.message ?: "Couldn't open this back-up"); onClose() }
        }
    })
    if (multi) SheetRow("Remove from Back-Up", Icons.Outlined.CloudOff, tint = MaterialTheme.colorScheme.error, onClick = { onRequest(ManageRequest(backup, ManageAction.REMOVE)) })
    SheetRow("Stop Back-Up", Icons.Outlined.StopCircle, onClick = { onRequest(ManageRequest(backup, ManageAction.STOP)) })
    SheetRow("New Back-Up", Icons.Outlined.AddCircleOutline, onClick = onNew)
    SheetRow("Find Back-Up", Icons.Outlined.FolderOpen, onClick = { showInFiles(context, backup.file, toast); onClose() })
}

/** Carries out what was picked in the Back-Up sheet. [albumDirs] are the selected albums' folders. */
@Composable
fun ManageBackup(
    request: ManageRequest?,
    albumDirs: Set<String>,
    colors: BackupColors,
    toast: (String) -> Unit,
    current: suspend (LinkedBackup) -> SyncInput, onRemoved: (LinkedBackup, Boolean) -> Unit, onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember(request) { mutableStateOf(request?.draft) }
    val removing = request?.action == ManageAction.REMOVE
    var asking by remember(request) { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    if (request == null) return
    val backup = request.backup
    val editing = draft

    if (editing != null) {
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
    } else if (removing || asking) {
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
        WarningDialog(
            onDismissRequest = onClose,
            title = { Text(if (removing) "Remove from Back-Up?" else "Stop Back-Up?") },
            text = {
                Text(
                    if (removing) "This album’s current items will be deleted from the back-up file. New items will still be synced."
                    else "This album’s current items will stay in the back-up file.",
                )
            },
            confirmButton = {
                DialogButtons {
                    if (removing) DialogButton("Remove", onClick = { take(false) })
                    else {
                        DialogButton("Continue", onClick = {
                            runCatching { BackupEdit.stop(context, backup.file, albumDirs) }
                                .onSuccess { toast("Back-up stopped. The file was kept") }.onFailure { toast(it.message ?: "Couldn't stop") }
                            onClose()
                        })
                        DialogButton("Remove & Stop", onClick = { take(true) })
                    }
                }
            },
            dismissButton = { DialogButton("Cancel", cancel = true, onClick = onClose) },
        )
    } else {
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
        WarningDialog(
            onDismissRequest = onClose,
            title = { Text("Stop Back-Up?") },
            text = { Text("${backup.file.name} stays where it is, but will no longer be synced.") },
            confirmButton = {
                DialogButtons {
                    if (several) DialogButton("This Album", onClick = { stopAlbum() })
                    DialogButton(if (several) "Whole Back-Up" else "Stop", onClick = { if (!several && multi) stopAlbum() else stop(null) })
                }
            },
            dismissButton = { DialogButton("Cancel", cancel = true, onClick = onClose) },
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
