package com.mygallery.offline.ui

import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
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
        val density = LocalDensity.current
        val keyboard = with(density) { WindowInsets.ime.getBottom(density).toDp() }
        val software = LocalSoftwareKeyboardController.current
        val focus = remember { FocusRequester() }
        var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
        LaunchedEffect(Unit) { focus.requestFocus(); software?.show() }
        fun submit() { if (field.text.isNotBlank()) onOk() }
        Box(
            Modifier.fillMaxSize().background(Color(0x80000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onCancel),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                Modifier.padding(start = 32.2.dp, end = 32.2.dp, bottom = maxOf(51.4.dp, keyboard + 12.dp))
                    .widthIn(max = 347.5.dp).fillMaxWidth().height(333.dp)
                    .clip(RoundedCornerShape(58.dp)).background(surface)
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Box(Modifier.fillMaxWidth().offset(y = 38.dp).height(40.dp), contentAlignment = Alignment.Center) {
                    Text(title, color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
                Row(Modifier.fillMaxWidth().offset(y = 99.dp).height(40.dp).padding(start = 29.4.dp, end = 29.4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = field,
                        onValueChange = { field = it; onValueChange(it.text) },
                        singleLine = true,
                        textStyle = TextStyle(color = textColor, fontSize = 16.sp),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                    )
                    if (field.text.isNotEmpty()) Box(
                        Modifier.size(21.dp).clip(RoundedCornerShape(50)).background(textColor.copy(alpha = 0.16f))
                            .clickable { field = TextFieldValue(""); onValueChange("") },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Close, "Clear", tint = textColor, modifier = Modifier.size(14.dp)) }
                }
                Box(Modifier.offset(y = 138.5.dp).fillMaxWidth().padding(horizontal = 29.4.dp).height(5.dp).background(textColor.copy(alpha = 0.3f)))
                Box(
                    Modifier.align(Alignment.TopCenter).offset(y = 194.dp).size(206.dp, 52.5.dp)
                        .clip(RoundedCornerShape(50)).background(accent).clickable { submit() },
                    contentAlignment = Alignment.Center,
                ) { Text("OK", color = if (accent.luminance() > 0.35f) Color(0xFF14161C) else Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium) }
                Box(
                    Modifier.align(Alignment.TopCenter).offset(y = 268.dp).size(206.dp, 44.dp).clip(RoundedCornerShape(50)).clickable(onClick = onCancel),
                    contentAlignment = Alignment.Center,
                ) { Text("Cancel", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Medium) }
            }
        }
}
