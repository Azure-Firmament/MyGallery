package com.mygallery.offline.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal enum class GalleryAnimationKind { DELETE, DELETE_FOREVER, RESTORE }

internal data class GalleryAnimation(
    val id: String,
    val photoId: String,
    val bitmap: Bitmap,
    val start: Rect,
    val target: Offset,
    val kind: GalleryAnimationKind,
    val staggerMs: Int,
    val durationMs: Int,
    val completion: CompletableDeferred<Unit>,
)

@Composable
internal fun DeleteAnimationHost(animations: List<GalleryAnimation>, firstFrame: CompletableDeferred<Unit>) {
    Box(Modifier.fillMaxSize().zIndex(1000f)) {
        animations.forEach { animation ->
            var progress by remember(animation.id) { mutableFloatStateOf(0f) }
            LaunchedEffect(animation.id) {
                delay(animation.staggerMs.toLong())
                animate(0f, 1f, animationSpec = tween(animation.durationMs, easing = LinearEasing)) { value, _ -> progress = value }
                animation.completion.complete(Unit)
            }
            val image = remember(animation.id) { animation.bitmap.asImageBitmap() }
            Canvas(Modifier.fillMaxSize()) {
                val start = animation.start.center
                val isRestore = animation.kind == GalleryAnimationKind.RESTORE
                val collapse = (progress / if (isRestore) .3f else .42f).coerceIn(0f, 1f)
                val flight = if (isRestore) ((progress - .4f) / .55f).coerceIn(0f, 1f) else ((progress - .42f) / .51f).coerceIn(0f, 1f)
                val eased = flight * flight * (3f - 2f * flight) * .35f + flight * .65f
                val end = if (isRestore) Offset(size.width / 2f, 34.dp.toPx()) else animation.target
                val arc = if (isRestore) 30.dp.toPx() else maxOf(140.dp.toPx(), abs(end.y - start.y) * .45f)
                val center = if (isRestore) {
                    Offset(start.x + (end.x - start.x) * eased, start.y + (end.y - start.y) * eased - arc * sin(PI.toFloat() * eased))
                } else {
                    Offset(start.x + (end.x - start.x) * eased, start.y + (end.y - start.y) * eased - arc * sin(PI.toFloat() * flight) - 18.dp.toPx() * (1f - flight))
                }
                val width = animation.start.width.coerceAtLeast(1f)
                val height = animation.start.height.coerceAtLeast(1f)
                val ball = (.6f * minOf(width, height)).coerceIn(46.dp.toPx(), 84.dp.toPx())
                val shrink = if (isRestore) {
                    if (progress < .3f) .8f + .28f * (progress / .3f) else .28f + .72f * (1f - flight).coerceIn(0f, 1f)
                } else if (progress < .42f) 1f + (ball / minOf(width, height) - 1f) * collapse else .6f * (1f - .55f * flight * flight)
                val scaleX = if (isRestore && progress >= .3f) shrink else shrink * (if (progress < .42f && !isRestore) 1f + .08f * collapse else 1f)
                val scaleY = if (isRestore && progress >= .3f) shrink else shrink * (if (progress < .42f && !isRestore) 1f - .12f * collapse else 1f)
                val rotation = if (isRestore) -14f * (1f - progress) + 16f * sin(progress * PI.toFloat()) else 20f + 560f * flight + 20f * sin(collapse * 6f)
                val fade = if (progress > .93f && !isRestore) ((1f - progress) / .07f).coerceIn(0f, 1f) else if (isRestore && progress > .92f) ((1f - progress) / .08f).coerceIn(0f, 1f) else 1f
                val crinkle = if (isRestore) (1f - progress / .3f).coerceIn(0f, 1f) else (progress / .34f).coerceIn(0f, 1f)
                val jagged = Path().apply {
                    repeat(16) { i ->
                        val angle = i * 2f * PI.toFloat() / 16f - PI.toFloat() / 2f
                        val radius = if (i % 2 == 0) .88f else 1f
                        val x = cos(angle) * width / 2f * radius
                        val y = sin(angle) * height / 2f * radius
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                drawRoundRect(
                    Color.Black.copy(alpha = .5f * fade),
                    topLeft = Offset(center.x - ball * shrink / 2f, center.y - ball * shrink / 2f + 6.dp.toPx()),
                    size = Size(ball * shrink, ball * shrink),
                    cornerRadius = CornerRadius(8.dp.toPx()),
                )
                withTransform({ translate(center.x, center.y); rotate(rotation); scale(scaleX, scaleY, pivot = Offset.Zero) }) {
                    val colorFilter = if (animation.kind == GalleryAnimationKind.DELETE_FOREVER && progress >= .42f) ColorFilter.tint(Color(0xDD352315), BlendMode.Multiply) else null
                    val drawPhoto: DrawScope.() -> Unit = {
                        drawImage(image, dstOffset = IntOffset((-width / 2f).toInt(), (-height / 2f).toInt()), dstSize = IntSize(width.toInt(), height.toInt()), alpha = fade, colorFilter = colorFilter)
                    }
                    if (progress > .12f && (progress < .5f || isRestore && progress < .4f)) clipPath(jagged) { drawPhoto() } else drawPhoto()
                    if (crinkle > .02f) {
                        val lineStep = 14.dp.toPx()
                        var x = -width
                        while (x < width) {
                            drawLine(Color.Black.copy(alpha = .20f * crinkle), Offset(x, -height), Offset(x + height, height), 2.dp.toPx())
                            drawLine(Color.White.copy(alpha = .10f * crinkle), Offset(x + 3.dp.toPx(), -height), Offset(x + height + 3.dp.toPx(), height), 3.dp.toPx())
                            x += lineStep
                        }
                    }
                }
                if (!firstFrame.isCompleted) firstFrame.complete(Unit)
            }
        }
    }
}
