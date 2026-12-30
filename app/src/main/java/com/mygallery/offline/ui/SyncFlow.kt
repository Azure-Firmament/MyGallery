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
import com.mygallery.offline.data.LinkedBackup
import com.mygallery.offline.data.SyncInput
import com.mygallery.offline.data.SyncPlan
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "Sync Back-Up Now" for the back-ups in [targets]; empty means idle. */
@Composable
fun SyncFlow(
    targets: List<LinkedBackup>,
    colors: BackupColors,
    input: suspend (LinkedBackup) -> SyncInput,
    onSynced: (File) -> Unit = {},
    toast: (String) -> Unit,
    onClose: () -> Unit,
    showHidden: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosen by remember(targets) { mutableStateOf(targets.singleOrNull()) }
    var missing by remember(targets) { mutableStateOf(false) }
    var locating by remember(targets) { mutableStateOf(false) }
    var plan by remember(targets) { mutableStateOf<SyncPlan?>(null) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    // answer to the first question, when there are two
    var recoverLost by remember(targets) { mutableStateOf<Boolean?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun fail(failure: Exception) {
        toast(failure.message ?: "Sync failed")
        onClose()
    }

    suspend fun commit(ready: SyncPlan, recover: Boolean, originals: Boolean?) {
        progress = 0 to ready.kept.size
        try {
            val changed = withContext(Dispatchers.IO) {
                BackupSync.apply(context, ready, recover, originals, { ensureActive() }) { done, total -> progress = done to total }
            }
            onSynced(ready.file)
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
                BackupSync.plan(context, backup.file, now.files, now.dirs, now.bin, now.overrides, rebuild, now.elsewhere)
            }
            if (ready.needsConfirmation) { recoverLost = null; plan = ready } else { commit(ready, false, null) }
        }
    }

    LaunchedEffect(chosen) { chosen?.let { prepare(it, false) } }

    val backup = chosen
    if (backup == null && targets.isNotEmpty()) BlurredAlertDialog(
        onDismissRequest = onClose,
        title = { Text("Which Back-Up?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                targets.forEach { Text(it.file.name, Modifier.fillMaxWidth().clickable { chosen = it }.padding(vertical = 12.dp)) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
    if (backup != null && missing && !locating) BlurredAlertDialog(
        onDismissRequest = onClose,
        title = { Text("Back-Up File Not Found") },
        text = { Text("${backup.file.name} has been moved or deleted. Recreating writes a new file from the originals still on this phone; copies of deleted originals are lost.") },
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
            "Locate Back-Up", "", 0, colors, onBack = { locating = false }, onClose = onClose, showHidden = showHidden,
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
    // copies missing from the file are asked about first, then deleted originals
    fun answerLost(recover: Boolean) {
        val current = ready ?: return
        if (current.deleted.isNotEmpty()) { recoverLost = recover } else { plan = null; step { commit(current, recover, null) } }
    }
    fun answerDeleted(originals: Boolean) {
        val current = ready ?: return
        plan = null
        step { commit(current, recoverLost ?: false, originals) }
    }
    if (ready != null && ready.lost.isNotEmpty() && recoverLost == null) BlurredAlertDialog(
        onDismissRequest = onClose,
        title = { Text("Missing from Back-Up") },
        text = {
            val count = ready.lost.size
            val beyond = ready.lost.count { it.source == null }
            val recoverable = count - beyond
            Text(
                "$count ${if (count == 1) "item was" else "items were"} removed from the file outside Azure Gallery. " +
                    (if (recoverable > 0) "Recover $recoverable from the originals?" else "") +
                    (if (beyond > 0) " $beyond can't be recovered, as the original is gone." else ""),
            )
        },
        confirmButton = {
            Row {
                if (ready.lost.any { it.source != null }) {
                    TextButton(onClick = { answerLost(true) }) { Text("Recover") }
                    TextButton(onClick = { answerLost(false) }) { Text("Leave Out") }
                } else {
                    TextButton(onClick = { answerLost(false) }) { Text("OK") }
                }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
    else if (ready != null && ready.deleted.isNotEmpty()) BlurredAlertDialog(
        onDismissRequest = onClose,
        title = { Text("Recover Deleted Originals?") },
        text = {
            val count = ready.deleted.size
            Text("$count ${if (count == 1) "original has" else "originals have"} been deleted. The back-up still has ${if (count == 1) "it" else "them"}.")
        },
        confirmButton = {
            Row {
                TextButton(onClick = { answerDeleted(true) }) { Text("Recover") }
                TextButton(onClick = { answerDeleted(false) }) { Text("Don't Recover") }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
    progress?.let { BackupProgress(it.first, it.second, colors, "Syncing") { job?.cancel() } }
}
