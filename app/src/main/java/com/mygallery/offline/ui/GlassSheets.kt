@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.mygallery.offline.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Pill = RoundedCornerShape(50)
private val Card = RoundedCornerShape(16.dp)

/** A see-through sheet over the blurred page. */
@Composable
private fun GlassSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BlurWhileShown()
    val ink = MaterialTheme.colorScheme.onSurface
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
        contentColor = ink,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 16.dp).size(42.dp, 5.dp).clip(Pill).background(ink.copy(alpha = 0.3f))) },
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 20.dp),
            content = content,
        )
    }
}

/** The faint fill and rim of everything that sits on the glass. */
@Composable
internal fun Modifier.frosted(shape: RoundedCornerShape, strength: Float = 0.07f): Modifier {
    val ink = LocalContentColor.current
    return clip(shape).background(ink.copy(alpha = strength)).border(1.dp, ink.copy(alpha = 0.12f), shape)
}

@Composable
internal fun SheetButton(label: String, modifier: Modifier, icon: ImageVector? = null, filled: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = when {
        !filled -> LocalContentColor.current
        accent.luminance() > 0.35f -> Color(0xFF14161C)
        else -> Color.White
    }
    val look = if (filled) modifier.clip(Pill).background(accent) else modifier.frosted(Pill)
    Row(
        look.graphicsLayer { alpha = if (enabled) 1f else 0.4f }.clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 50.dp).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Add to Home Screen: a preview card, the name and the two buttons. [icon] draws the chosen picture. */
@Composable
fun ShortcutSheet(
    label: String,
    limit: Int,
    onLabel: (String) -> Unit,
    onPickIcon: () -> Unit,
    onCancel: () -> Unit,
    onAdd: () -> Unit,
    icon: @Composable () -> Unit,
) {
    GlassSheet(onCancel) {
        val ink = LocalContentColor.current
        Row(Modifier.fillMaxWidth().frosted(Card).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(60.dp).clickable(onClickLabel = "Change Icon", onClick = onPickIcon)) {
                Box(Modifier.size(56.dp).clip(Card).background(ink.copy(alpha = 0.12f))) { icon() }
                Box(
                    Modifier.align(Alignment.BottomEnd).size(24.dp).clip(Pill).background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Image, "Change Icon", modifier = Modifier.size(15.dp)) }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Azure Gallery album shortcut", color = ink.copy(alpha = 0.65f), fontSize = 13.sp)
            }
        }
        Text("Shortcut Name", fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
        Row(Modifier.fillMaxWidth().frosted(Pill).heightIn(min = 54.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = label,
                onValueChange = { if (it.length <= limit) onLabel(it) },
                singleLine = true,
                textStyle = TextStyle(color = ink, fontSize = 17.sp),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f),
            )
            if (label.isNotEmpty()) Box(
                Modifier.size(22.dp).clip(Pill).background(ink.copy(alpha = 0.5f)).clickable { onLabel("") },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Close, "Clear", tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(15.dp)) }
        }
        Text(
            "${label.length} / $limit", color = ink.copy(alpha = 0.6f), fontSize = 13.sp,
            textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 18.dp),
        )
        Text(
            "Add a shortcut to your home screen for quick access", color = ink.copy(alpha = 0.65f), fontSize = 13.sp,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 22.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SheetButton("Cancel", Modifier.weight(1f), onClick = onCancel)
            SheetButton("Add to Home Screen", Modifier.weight(2.2f), Icons.Outlined.Home, filled = true, enabled = label.isNotBlank(), onClick = onAdd)
        }
    }
}

/**
 * Set Date & Time. [onSave] also says which parts were changed, for editing many items at once;
 * with [requireChange] there is nothing to save until one of them is.
 */
@Composable
fun DateTimeSheet(
    initial: LocalDateTime,
    original: LocalDateTime?,
    startOnTime: Boolean,
    items: Int,
    requireChange: Boolean,
    onCancel: () -> Unit,
    onSave: (value: LocalDateTime, date: Boolean, time: Boolean) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    var onTime by remember { mutableStateOf(startOnTime) }
    var dateChanged by remember { mutableStateOf(false) }
    var timeChanged by remember { mutableStateOf(false) }
    fun change(next: LocalDateTime, date: Boolean, time: Boolean) {
        value = next
        if (date) dateChanged = true
        if (time) timeChanged = true
    }

    GlassSheet(onCancel) {
        val ink = LocalContentColor.current
        Text("Set Date & Time", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Row(Modifier.padding(top = 16.dp).fillMaxWidth().frosted(Pill).padding(4.dp)) {
            listOf("Date" to false, "Time" to true).forEach { (label, time) ->
                val chosen = onTime == time
                Box(
                    Modifier.weight(1f).clip(Pill).background(if (chosen) ink.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable { onTime = time }.heightIn(min = 42.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = ink.copy(alpha = if (chosen) 1f else 0.6f), fontSize = 15.sp, fontWeight = FontWeight.Medium) }
            }
        }
        Box(Modifier.padding(top = 16.dp).fillMaxWidth().frosted(Card).padding(vertical = 18.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Text(value.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy  •  HH:mm:ss", Locale.US)), fontSize = 15.sp, textAlign = TextAlign.Center)
        }
        if (requireChange) Text(
            "$items item${if (items == 1) "" else "s"} · " + when {
                dateChanged && timeChanged -> "date and time will change"
                dateChanged -> "only the date will change"
                timeChanged -> "only the time will change"
                else -> "nothing changed yet"
            },
            color = ink.copy(alpha = 0.65f), fontSize = 13.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        )
        Row(Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            @Composable
            fun chip(label: String, onClick: () -> Unit) {
                Box(Modifier.frosted(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(label, fontSize = 14.sp)
                }
            }
            chip("Now") { change(LocalDateTime.now().withNano(0), true, true) }
            if (original != null) chip("Exif Original") { change(original, true, true) }
            chip("Yesterday") { change(LocalDateTime.of(java.time.LocalDate.now().minusDays(1), value.toLocalTime()), true, false) }
            chip("Set 1 Hr Ago") { change(LocalDateTime.now().withNano(0).minusHours(1), true, true) }
        }
        Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(144.dp)) {
            Box(Modifier.align(Alignment.Center).fillMaxWidth().height(48.dp).frosted(RoundedCornerShape(12.dp), 0.1f))
            Row(Modifier.fillMaxWidth()) {
                if (onTime) {
                    Wheel(24, value.hour, Modifier.weight(1f), loop = true, text = ::twoDigits) { change(value.withHour(it), false, true) }
                    Wheel(60, value.minute, Modifier.weight(1f), loop = true, text = ::twoDigits) { change(value.withMinute(it), false, true) }
                    Wheel(60, value.second, Modifier.weight(1f), loop = true, text = ::twoDigits) { change(value.withSecond(it), false, true) }
                } else {
                    // java.time pulls the day back when the new month is shorter
                    Wheel(12, value.monthValue - 1, Modifier.weight(1.5f), loop = true, text = { MONTHS[it] }) { change(value.withMonth(it + 1), true, false) }
                    Wheel(value.toLocalDate().lengthOfMonth(), value.dayOfMonth - 1, Modifier.weight(1f), text = { (it + 1).toString() }) { change(value.withDayOfMonth((it + 1).coerceAtMost(value.toLocalDate().lengthOfMonth())), true, false) }
                    Wheel(131, (value.year - 1970).coerceIn(0, 130), Modifier.weight(1f), text = { (it + 1970).toString() }) { change(value.withYear(it + 1970), true, false) }
                }
            }
        }
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SheetButton("Cancel", Modifier.weight(1f), onClick = onCancel)
            SheetButton("Save Changes", Modifier.weight(1f), Icons.Outlined.Check, filled = true, enabled = !requireChange || dateChanged || timeChanged) {
                onSave(value, dateChanged, timeChanged)
            }
        }
    }
}

private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

private fun twoDigits(number: Int): String = "%02d".format(Locale.ROOT, number)

/** Scrolling past the end of a wheel must not drag the sheet. */
private val keepInWheel = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

/** Three rows with the chosen one in the middle. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Wheel(count: Int, selected: Int, modifier: Modifier, loop: Boolean = false, text: (Int) -> String, onSelect: (Int) -> Unit) {
    val rows = if (loop) count * 1000 else count
    val state = rememberLazyListState(if (loop) count * 500 + selected else selected)
    val rowPx = with(LocalDensity.current) { 48.dp.toPx() }
    val centre by remember { derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > rowPx / 2f) 1 else 0 } }
    val dragged by state.interactionSource.collectIsDraggedAsState()
    // only a finger changes the value; moves made by the app are not reported back
    val byHand = remember { booleanArrayOf(false) }
    if (dragged) byHand[0] = true
    val report by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(selected)
    LaunchedEffect(count) {
        snapshotFlow { centre }.collect { row ->
            val picked = row % count
            if (byHand[0] && picked != current) report(picked)
        }
    }
    LaunchedEffect(selected, count) {
        if (!state.isScrollInProgress && centre % count != selected) {
            byHand[0] = false
            state.animateScrollToItem(if (loop) centre - centre % count + selected else selected)
        }
    }
    LazyColumn(
        state = state,
        flingBehavior = rememberSnapFlingBehavior(state),
        contentPadding = PaddingValues(vertical = 48.dp),
        modifier = modifier.height(144.dp).nestedScroll(keepInWheel),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(rows) { row ->
            Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
                Text(text(row % count), color = LocalContentColor.current.copy(alpha = if (row == centre) 1f else 0.4f), fontSize = 20.sp, maxLines = 1)
            }
        }
    }
}

/** One row of a [ChoiceSheet]. */
class Choice(val title: String, val description: String, val icon: ImageVector, val onClick: () -> Unit)

/** A few ways to go on, each with a line saying what it does, and Cancel underneath. */
@Composable
fun ChoiceSheet(title: String, choices: List<Choice>, onCancel: () -> Unit) {
    GlassSheet(onCancel) {
        val ink = LocalContentColor.current
        val accent = MaterialTheme.colorScheme.primary
        Text(title, color = accent, fontSize = 19.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 22.dp))
        choices.forEach { choice ->
            Row(
                Modifier.padding(bottom = 12.dp).fillMaxWidth().frosted(Card).clickable(onClick = choice.onClick)
                    .heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(choice.icon, null, tint = accent, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(choice.title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    Text(choice.description, color = ink.copy(alpha = 0.65f), fontSize = 13.sp)
                }
            }
        }
        SheetButton("Cancel", Modifier.padding(top = 10.dp).fillMaxWidth(), onClick = onCancel)
    }
}
