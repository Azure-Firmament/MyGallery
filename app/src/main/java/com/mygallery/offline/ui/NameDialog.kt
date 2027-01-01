package com.mygallery.offline.ui

import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** New album and rename: a bottom card that rides above the keyboard. */
@Composable
fun NameDialog(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    surface: Color,
    textColor: Color,
    accent: Color,
    onCancel: () -> Unit,
    onOk: () -> Unit,
) {
    // Drawn in the app's own window: a separate Dialog window sat too low and never saw the keyboard.
    BackHandler(onBack = onCancel)
    BlurWhileShown()
    val density = LocalDensity.current
    val keyboard = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val navigation = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val software = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    LaunchedEffect(Unit) { focus.requestFocus(); software?.show() }
    fun submit() { if (field.text.isNotBlank()) onOk() }
    val shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    CompositionLocalProvider(LocalContentColor provides textColor) {
        Box(
            Modifier.fillMaxSize().background(Color(0x66000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onCancel),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier.fillMaxWidth().clip(shape).background(surface.copy(alpha = 0.86f)).border(1.dp, textColor.copy(alpha = 0.14f), shape)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(start = 24.dp, end = 24.dp, bottom = maxOf(keyboard, navigation) + 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.padding(top = 10.dp, bottom = 16.dp).size(42.dp, 5.dp).clip(RoundedCornerShape(50)).background(textColor.copy(alpha = 0.3f)))
                Text(title, color = accent, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                Row(
                    Modifier.padding(top = 20.dp).fillMaxWidth().frosted(RoundedCornerShape(50)).heightIn(min = 54.dp).padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = field,
                        onValueChange = { field = it; onValueChange(it.text) },
                        singleLine = true,
                        textStyle = TextStyle(color = textColor, fontSize = 17.sp),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                    )
                    if (field.text.isNotEmpty()) Box(
                        Modifier.size(22.dp).clip(RoundedCornerShape(50)).background(textColor.copy(alpha = 0.16f))
                            .clickable { field = TextFieldValue(""); onValueChange("") },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Close, "Clear", tint = textColor, modifier = Modifier.size(14.dp)) }
                }
                SheetButton("OK", Modifier.padding(top = 20.dp).fillMaxWidth(), filled = true, enabled = field.text.isNotBlank()) { submit() }
                SheetButton("Cancel", Modifier.padding(top = 12.dp).fillMaxWidth(), onClick = onCancel)
            }
        }
    }
}
