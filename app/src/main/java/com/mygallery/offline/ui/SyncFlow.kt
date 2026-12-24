package com.mygallery.offline.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mygallery.offline.data.BackupSync
import com.mygallery.offline.data.BinFile
import com.mygallery.offline.data.LinkedBackup
import com.mygallery.offline.data.SyncFile
import com.mygallery.offline.data.SyncPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the gallery holds now for one back-up: per folder, its directories and files. */
class SyncInput(val dirs: List<List<String>>, val files: List<List<SyncFile>>, val bin: List<BinFile>, val overrides: Map<String, Long>)

/** "Sync back-up now" for the back-ups in [targets]; empty means idle. */
@Composable
fun SyncFlow(
    targets: List<LinkedBackup>,
    colors: BackupColors,
    input: suspend (LinkedBackup) -> SyncInput,
    toast: (String) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosen by remember(targets) { mutableStateOf(targets.singleOrNull()) }
    var missing by remember(targets) { mutableStateOf(false) }
    var locating by remember(targets) { mutableStateOf(false) }
    var plan by remember(targets) { mutableStateOf<SyncPlan?>(null) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun fail(failure: Exception) {
        toast(failure.message ?: "Sync failed")
        onClose()
    }

    suspend fun commit(ready: SyncPlan, keepRemoved: Boolean) {
        progress = 0 to ready.kept.size
        try {
            val changed = withContext(Dispatchers.IO) {
                BackupSync.apply(context, ready, keepRemoved, { ensureActive() }) { done, total -> progress = done to total }
            }
            toast(if (changed) "Back-up synced" else "Already up to date")
            onClose()
        } finally {
            progress = null
        }
    }

    fun step(block: suspend () -> Unit) {
        if (job?.isActive == true) return
        job = scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                onClose()
                throw cancelled
            } catch (failure: Exception) {
                fail(failure)
            }
        }
    }

    fun prepare(backup: LinkedBackup, rebuild: Boolean) = step {
        if (!rebuild && !backup.file.isFile) {
            missing = true
        } else {
            val now = input(backup)
            val ready = withContext(Dispatchers.IO) {
                BackupSync.plan(context, backup.file, now.files, now.dirs, now.bin, now.overrides, rebuild)
            }
            if (ready.needsConfirmation) { plan = ready } else { commit(ready, false) }
        }
    }

    LaunchedEffect(chosen) { chosen?.let { prepare(it, false) } }

    val backup = chosen
    if (backup == null && targets.isNotEmpty()) AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Which back-up?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                targets.forEach { Text(it.file.name, Modifier.fillMaxWidth().clickable { chosen = it }.padding(vertical = 12.dp)) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
    if (backup != null && missing && !locating) AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Back-up file not found") },
        text = { Text("${backup.file.name} has been moved or deleted. Recreating it writes a new file in the old place.") },
        confirmButton = {
            Row {
                TextButton(onClick = { locating = true }) { Text("Locate") }
                TextButton(onClick = { missing = false; prepare(backup, true) }) { Text("Recreate") }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
    SlideUp(visible = locating) {
        FolderPicker(
            "Locate back-up", "", 0, colors, onBack = { locating = false }, onClose = onClose,
            pickFile = { found ->
                val old = chosen
                if (old != null) step {
                    withContext(Dispatchers.IO) { BackupSync.relocate(context, old.file, found) }
                    toast("Back-up located. Sync again to update it")
                    onClose()
                }
            },
        )
    }
    val ready = plan
    if (ready != null) AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Remove from back-up?") },
        text = {
            val count = ready.removed.size
            Text("$count ${if (count == 1) "item is" else "items are"} no longer in the album. Remove ${if (count == 1) "it" else "them"} from the back-up too?")
        },
        confirmButton = {
            Row {
                TextButton(onClick = { plan = null; step { commit(ready, false) } }) { Text("Remove") }
                TextButton(onClick = { plan = null; step { commit(ready, true) } }) { Text("Keep") }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
    progress?.let { BackupProgress(it.first, it.second, colors, "Syncing") { job?.cancel() } }
}
