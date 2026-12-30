package com.mygallery.offline.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.dp

/** How many windows are open in the middle of the screen. Each is its own window, so only the page behind blurs. */
object DialogBlur {
    var count by mutableIntStateOf(0)
}

/** Call from anything that shows a centred window; the page stays blurred while it is on screen. */
@Composable
fun BlurWhileShown() {
    DisposableEffect(Unit) {
        DialogBlur.count++
        onDispose { DialogBlur.count-- }
    }
}

/** The same blur as the hold-to-preview background. */
fun Modifier.dialogBlur(): Modifier = if (DialogBlur.count > 0) blur(18.dp) else this

@Composable
fun BlurredAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    BlurWhileShown()
    AlertDialog(
        onDismissRequest = onDismissRequest, confirmButton = confirmButton, modifier = modifier,
        dismissButton = dismissButton, icon = icon, title = title, text = text,
    )
}
