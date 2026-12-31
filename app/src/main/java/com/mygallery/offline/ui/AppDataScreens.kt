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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mygallery.offline.data.AppDataBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Temporary Settings button for the move to the new app ID. */
@Composable
fun AppDataBackupButton() {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val screenLock = rememberScreenLock("Back Up App Data")
    var asking by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    TextButton(onClick = {
        screenLock {
            password = ""
            again = ""
            asking = true
        }
    }) { Text("Back Up") }

    fun start() {
        val chosen = password
        asking = false
        progress = "Preparing…"
        view.keepScreenOn = true
        scope.launch {
            message = try {
                val result = withContext(Dispatchers.IO) {
                    AppDataBackup.export(context, chosen) { done, total -> progress = "Saving $done of $total" }
                }
                val lost = if (result.lostPasswords > 0) "\n${result.lostPasswords} saved password(s) couldn’t be read." else ""
                "Saved to Download/${result.file.name}\nBin items: ${result.binItems}\nLinked back-ups: ${result.backups}$lost"
            } catch (failure: Exception) {
                "Couldn’t back up: ${failure.message}"
            }
            progress = null
            view.keepScreenOn = false
        }
    }

    if (asking) BlurredAlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Set a Password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("You’ll need it to restore. It can’t be recovered.")
                OutlinedTextField(
                    value = password, onValueChange = { password = it }, singleLine = true,
                    label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier,
                )
                OutlinedTextField(
                    value = again, onValueChange = { again = it }, singleLine = true,
                    label = { Text("Confirm Password") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { start() }, enabled = password.isNotEmpty() && password == again) { Text("Back Up") }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
    )

    progress?.let { text ->
        BlurredAlertDialog(
            onDismissRequest = { },
            title = { Text("Backing Up") },
            text = { Text("$text\nKeep the app open.") },
            confirmButton = { },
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
