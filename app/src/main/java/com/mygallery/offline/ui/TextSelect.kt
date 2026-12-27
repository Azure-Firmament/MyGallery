package com.mygallery.offline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import com.mygallery.offline.data.OcrPage
import com.mygallery.offline.data.OcrWord

/** Selection mode of one picture; it starts off. */
class TextSelection {
    var on by mutableStateOf(false)
    val chosen = mutableStateListOf<Int>()

    /** True while a finger is selecting, so the viewer does not pan the picture. */
    var dragging = false

    fun copied(page: OcrPage): String {
        val out = StringBuilder()
        var line = -1
        chosen.sorted().forEach { index ->
            val word = page.words.getOrNull(index) ?: return@forEach
            if (out.isNotEmpty()) out.append(if (word.line == line) " " else "\n")
            out.append(word.text)
            line = word.line
        }
        return out.toString()
    }
}

// where a word sits inside the fitted picture
private fun wordRect(page: OcrPage, word: OcrWord, width: Float, height: Float): Rect {
    val scale = minOf(width / page.width, height / page.height)
    val w = page.width * scale
    val h = page.height * scale
    val x = (width - w) / 2f
    val y = (height - h) / 2f
    return Rect(x + word.left * w, y + word.top * h, x + word.right * w, y + word.bottom * h)
}

@Composable
fun TextOverlay(page: OcrPage, selection: TextSelection, scale: () -> Float, modifier: Modifier = Modifier) {
    Canvas(
        modifier.pointerInput(page, selection) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val width = size.width.toFloat()
                val height = size.height.toFloat()
                val reach = 6f * density / scale().coerceAtLeast(1f)
                val start = page.words.indexOfFirst { wordRect(page, it, width, height).inflate(reach).contains(down.position) }
                if (start < 0) return@awaitEachGesture
                selection.dragging = true
                down.consume()
                var moved = false
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        // a second finger means zooming
                        if (event.changes.count { it.pressed } > 1) break
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (!moved) {
                                if (start in selection.chosen) selection.chosen.remove(start) else selection.chosen.add(start)
                            }
                            change.consume()
                            break
                        }
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop / scale().coerceAtLeast(1f)) moved = true
                        if (moved) {
                            var end = start
                            var best = Float.MAX_VALUE
                            page.words.forEachIndexed { index, word ->
                                val r = wordRect(page, word, width, height)
                                val dx = maxOf(r.left - change.position.x, 0f, change.position.x - r.right)
                                val dy = maxOf(r.top - change.position.y, 0f, change.position.y - r.bottom)
                                // the line under the finger wins over a nearer word on another line
                                val distance = dx * dx + dy * dy * 16f
                                if (distance < best) { best = distance; end = index }
                            }
                            selection.chosen.clear()
                            selection.chosen.addAll(minOf(start, end)..maxOf(start, end))
                        }
                        change.consume()
                    }
                } finally {
                    selection.dragging = false
                }
            }
        },
    ) {
        page.words.forEachIndexed { index, word ->
            val r = wordRect(page, word, size.width, size.height)
            drawRoundRect(
                color = if (index in selection.chosen) Color(0x805B9DFF) else Color(0x40FFFFFF),
                topLeft = Offset(r.left, r.top), size = Size(r.width, r.height),
                cornerRadius = CornerRadius(r.height * .15f),
            )
        }
    }
}
