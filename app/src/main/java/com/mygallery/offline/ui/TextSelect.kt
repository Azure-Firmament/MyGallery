package com.mygallery.offline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.mygallery.offline.data.OcrGlyph
import com.mygallery.offline.data.OcrPage

/** Selection mode of one picture; it starts off. [first] and [last] are both selected. */
class TextSelection {
    var on by mutableStateOf(false)
    var first by mutableIntStateOf(-1)
        private set
    var last by mutableIntStateOf(-1)
        private set
    val isEmpty: Boolean get() = first < 0

    /** True while a finger is selecting, so the viewer does not pan the picture. */
    var dragging = false

    fun select(a: Int, b: Int) {
        first = minOf(a, b)
        last = maxOf(a, b)
    }

    fun clear() {
        first = -1
        last = -1
    }

    fun selectAll(page: OcrPage) = select(0, page.glyphs.lastIndex)

    fun copied(page: OcrPage): String {
        if (isEmpty) return ""
        val out = StringBuilder()
        var previous: OcrGlyph? = null
        for (index in first..minOf(last, page.glyphs.lastIndex)) {
            val glyph = page.glyphs[index]
            val before = previous
            if (before != null && before.line != glyph.line) out.append('\n')
            else if (before != null && before.word != glyph.word) out.append(' ')
            out.append(glyph.text)
            previous = glyph
        }
        return out.toString()
    }
}

// where a character sits inside the fitted picture
private fun glyphRect(page: OcrPage, glyph: OcrGlyph, width: Float, height: Float): Rect {
    val scale = minOf(width / page.width, height / page.height)
    val w = page.width * scale
    val h = page.height * scale
    val x = (width - w) / 2f
    val y = (height - h) / 2f
    return Rect(x + glyph.left * w, y + glyph.top * h, x + glyph.right * w, y + glyph.bottom * h)
}

// one continuous bar per line, from the first to the last character given
private fun lineBars(page: OcrPage, from: Int, to: Int, width: Float, height: Float): List<Rect> {
    val bars = LinkedHashMap<Int, Rect>()
    for (index in from..to) {
        val glyph = page.glyphs[index]
        val r = glyphRect(page, glyph, width, height)
        val old = bars[glyph.line]
        bars[glyph.line] = if (old == null) r else Rect(minOf(old.left, r.left), minOf(old.top, r.top), maxOf(old.right, r.right), maxOf(old.bottom, r.bottom))
    }
    return bars.values.toList()
}

private fun nearestGlyph(page: OcrPage, point: Offset, width: Float, height: Float): Int {
    var found = 0
    var best = Float.MAX_VALUE
    page.glyphs.forEachIndexed { index, glyph ->
        val r = glyphRect(page, glyph, width, height)
        val dx = maxOf(r.left - point.x, 0f, point.x - r.right)
        val dy = maxOf(r.top - point.y, 0f, point.y - r.bottom)
        // the line under the finger wins over a nearer character on another line
        val distance = dx * dx + dy * dy * 16f
        if (distance < best) { best = distance; found = index }
    }
    return found
}

private fun DrawScope.handle(x: Float, y: Float, radius: Float, start: Boolean) {
    val colour = Color(0xFF5B9DFF)
    val cx = if (start) x - radius else x + radius
    drawCircle(colour, radius, Offset(cx, y + radius))
    // squares off the corner that points at the text
    drawRect(colour, topLeft = Offset(if (start) cx else x, y), size = Size(radius, radius))
}

/**
 * Touch a word and drag to select, as with typed text; the two handles then move by character.
 * Drags that start away from text still pan or swipe the picture.
 */
@Composable
fun TextOverlay(page: OcrPage, selection: TextSelection, scale: () -> Float, modifier: Modifier = Modifier) {
    Canvas(
        modifier.pointerInput(page, selection) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val width = size.width.toFloat()
                val height = size.height.toFloat()
                val zoom = scale().coerceAtLeast(1f)
                val slop = viewConfiguration.touchSlop / zoom
                val radius = 11f * density / zoom
                // 0: the start handle, 1: the end handle, -1: neither
                var handle = -1
                var grab = Offset.Zero
                if (!selection.isEmpty && selection.last <= page.glyphs.lastIndex) {
                    val head = glyphRect(page, page.glyphs[selection.first], width, height)
                    val tail = glyphRect(page, page.glyphs[selection.last], width, height)
                    val toHead = (down.position - Offset(head.left - radius, head.bottom + radius)).getDistance()
                    val toTail = (down.position - Offset(tail.right + radius, tail.bottom + radius)).getDistance()
                    if (minOf(toHead, toTail) <= radius * 2.2f) {
                        handle = if (toHead < toTail) 0 else 1
                        val held = if (handle == 0) head else tail
                        grab = down.position - held.center
                    }
                }
                val fixed = if (handle == 0) selection.last else selection.first
                val reach = 8f * density / zoom
                val touched = if (handle >= 0) -1 else page.glyphs.indexOfFirst { glyphRect(page, it, width, height).inflate(reach).contains(down.position) }
                if (handle < 0 && touched < 0) {
                    // a tap away from the text drops the selection; anything else belongs to the viewer
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } > 1) break
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if ((change.position - down.position).getDistance() > slop) break
                        if (!change.pressed) {
                            if (!selection.isEmpty) { selection.clear(); change.consume() }
                            break
                        }
                    }
                    return@awaitEachGesture
                }
                selection.dragging = true
                down.consume()
                // the whole word under the finger
                var wordFirst = touched
                var wordLast = touched
                if (touched >= 0) {
                    val word = page.glyphs[touched].word
                    while (wordFirst > 0 && page.glyphs[wordFirst - 1].word == word) wordFirst--
                    while (wordLast < page.glyphs.lastIndex && page.glyphs[wordLast + 1].word == word) wordLast++
                    selection.select(wordFirst, wordLast)
                }
                var moved = false
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        // a second finger means zooming
                        if (event.changes.count { it.pressed } > 1) break
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                        if ((change.position - down.position).getDistance() > slop) moved = true
                        if (!moved) continue
                        val at = nearestGlyph(page, change.position - grab, width, height)
                        if (handle >= 0) selection.select(fixed, at)
                        else selection.select(minOf(wordFirst, at), maxOf(wordLast, at))
                    }
                } finally {
                    selection.dragging = false
                }
            }
        },
    ) {
        if (page.glyphs.isEmpty()) return@Canvas
        // a faint strip shows which lines can be selected
        lineBars(page, 0, page.glyphs.lastIndex, size.width, size.height).forEach { r ->
            drawRect(Color(0x1FFFFFFF), topLeft = Offset(r.left, r.top), size = Size(r.width, r.height))
        }
        if (selection.isEmpty || selection.last > page.glyphs.lastIndex) return@Canvas
        val bars = lineBars(page, selection.first, selection.last, size.width, size.height)
        bars.forEach { r -> drawRect(Color(0x665B9DFF), topLeft = Offset(r.left, r.top), size = Size(r.width, r.height)) }
        val radius = 11.dp.toPx() / scale().coerceAtLeast(1f)
        val head = glyphRect(page, page.glyphs[selection.first], size.width, size.height)
        val tail = glyphRect(page, page.glyphs[selection.last], size.width, size.height)
        handle(head.left, head.bottom, radius, start = true)
        handle(tail.right, tail.bottom, radius, start = false)
    }
}
