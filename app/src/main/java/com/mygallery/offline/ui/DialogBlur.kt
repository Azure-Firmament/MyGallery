package com.mygallery.offline.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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

/** A centred warning: title in the middle, message, then full-width buttons one under another. */
@Composable
fun WarningDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
) {
    BlurWhileShown()
    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(horizontal = 24.dp).widthIn(max = 400.dp).fillMaxWidth(),
            shape = RoundedCornerShape(36.dp),
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 30.dp, bottom = 20.dp)) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                    CompositionLocalProvider(LocalContentColor provides AlertDialogDefaults.titleContentColor) {
                        ProvideTextStyle(TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center), title)
                    }
                }
                Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 30.dp, bottom = 34.dp)) {
                    CompositionLocalProvider(LocalContentColor provides AlertDialogDefaults.textContentColor) {
                        ProvideTextStyle(TextStyle(fontSize = 16.sp, lineHeight = 22.sp), text)
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    confirmButton()
                    dismissButton?.invoke()
                }
            }
        }
    }
}

/** For a warning with more than one action. */
@Composable
fun DialogButtons(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

/** A full-width pill: filled with the accent, or quiet for [cancel]. */
@Composable
fun DialogButton(label: String, cancel: Boolean = false, color: Color = Color.Unspecified, onClick: () -> Unit) {
    val fill = when {
        cancel -> LocalContentColor.current.copy(alpha = 0.09f)
        color != Color.Unspecified -> color
        else -> MaterialTheme.colorScheme.primary
    }
    val ink = when {
        cancel -> MaterialTheme.colorScheme.onSurface
        fill.luminance() > 0.35f -> Color(0xFF14161C)
        else -> Color.White
    }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(fill).clickable(onClick = onClick)
            .heightIn(min = 46.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = ink, fontSize = 16.sp, textAlign = TextAlign.Center) }
}
