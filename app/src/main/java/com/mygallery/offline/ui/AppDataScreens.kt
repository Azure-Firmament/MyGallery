package com.mygallery.offline.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mygallery.offline.data.AppDataRestore
import com.mygallery.offline.data.GalleryRepository
import com.mygallery.offline.data.StagedRestore
import com.mygallery.offline.data.StorageAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Temporary Settings button for the move to the new app ID. */
@Composable
fun AppDataRestoreButton() {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<File?>(null) }
    var password by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf<String?>(null) }
    var staged by remember { mutableStateOf<StagedRestore?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    TextButton(onClick = {
        if (GalleryRepository(context).storageAccess() != StorageAccess.ALL_FILES) {
            message = "Allow access to all files first."
        } else {
            val found = AppDataRestore.find()
            if (found == null) {
                message = "No AzureGallery-AppData file found in Download."
            } else {
                password = ""
                source = found
            }
        }
    }) { Text("Restore") }

    fun start(file: File) {
        val chosen = password
        source = null
        progress = "Opening…"
        view.keepScreenOn = true
        scope.launch {
            try {
                staged = withContext(Dispatchers.IO) {
                    AppDataRestore.prepare(context, file, chosen) { done, total -> progress = "Reading $done of $total" }
                }
            } catch (failure: Exception) {
                message = "Couldn’t restore: ${failure.message}"
            }
            progress = null
            view.keepScreenOn = false
        }
    }

    source?.let { file ->
        BlurredAlertDialog(
            onDismissRequest = { source = null },
            title = { Text("Enter Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(file.name)
                    OutlinedTextField(
                        value = password, onValueChange = { password = it }, singleLine = true,
                        label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { start(file) }, enabled = password.isNotEmpty()) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { source = null }) { Text("Cancel") } },
        )
    }

    progress?.let { text ->
        BlurredAlertDialog(
            onDismissRequest = { },
            title = { Text("Restoring") },
            text = { Text("$text\nKeep the app open.") },
            confirmButton = { },
        )
    }

    staged?.let { ready ->
        BlurredAlertDialog(
            onDismissRequest = { },
            title = { Text("Ready to Restore") },
            text = { Text("Bin items: ${ready.binItems}\nLinked back-ups: ${ready.backups}\nThe app will restart.") },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        AppDataRestore.applyAndRestart(context, ready)
                    } catch (failure: Exception) {
                        staged = null
                        message = "Couldn’t restore: ${failure.message}"
                    }
                }) { Text("Restart") }
            },
            dismissButton = {
                TextButton(onClick = {
                    AppDataRestore.discard(ready)
                    staged = null
                }) { Text("Cancel") }
            },
        )
    }

    message?.let { text ->
        BlurredAlertDialog(
            onDismissRequest = { message = null },
            title = { Text("App Data") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
}
