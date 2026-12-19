package com.mygallery.offline.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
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
    /** Multi-photo delete: where the photos gather before being thrown as one bundle. */
    val gather: Offset? = null,
    val pileSize: Float = 0f,
    val gatherMs: Int = 0,
    val throwDelayMs: Int = 0,
    val groupIndex: Int = 0,
)

/** Bounce/flash state for the Delete or Restore button the photo flies into. */
internal class TargetPulse {
    var scale by mutableFloatStateOf(1f)
    var rotation by mutableFloatStateOf(0f)
    var flash by mutableFloatStateOf(0f)
    fun reset() { scale = 1f; rotation = 0f; flash = 0f }
}

// ---- Port of the webview animation (crumple, throwToBin, burst, unfoldFly) ----

private val EaseOutCss: Easing = CubicBezierEasing(0f, 0f, .58f, 1f)
private val EaseInOutCss: Easing = CubicBezierEasing(.42f, 0f, .58f, 1f)

private fun rnd(i: Int, sd: Int): Float {
    val v = sin(sd * 12.9898 + i * 78.233) * 43758.5453
    return (v - floor(v)).toFloat()
}

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** 16-point polygon in 0..100 percent space, flattened to x0,y0,x1,y1... */
private fun crumple(f: Float, sd: Int): FloatArray {
    val out = FloatArray(32)
    for (i in 0 until 16) {
        val q = i / 4
        val k = (i % 4) / 4f * 100f
        val x: Float
        val y: Float
        when (q) {
            0 -> { x = k; y = 0f }
            1 -> { x = 100f; y = k }
            2 -> { x = 100f - k; y = 100f }
            else -> { x = 0f; y = 100f - k }
        }
        val sh = f * (.1f + .55f * rnd(i, sd))
        out[i * 2] = 50f + (x - 50f) * (1f - sh)
        out[i * 2 + 1] = 50f + (y - 50f) * (1f - sh)
    }
    return out
}

private fun ballShape(): FloatArray {
    val out = FloatArray(32)
    for (i in 0 until 16) {
        val a = i / 16f * 2f * PI.toFloat()
        val r = 50f * (.88f + .12f * rnd(i, 9))
        out[i * 2] = 50f + r * cos(a)
        out[i * 2 + 1] = 50f + r * sin(a)
    }
    return out
}

private val THROW_CLIP: List<Pair<Float, FloatArray>> = listOf(
    0f to crumple(0f, 1), .12f to crumple(.25f, 2), .24f to crumple(.5f, 3),
    .34f to crumple(.75f, 4), .42f to ballShape(), 1f to ballShape(),
)
private val RESTORE_CLIP: List<Pair<Float, FloatArray>> = listOf(
    0f to crumple(.75f, 4), .15f to crumple(.4f, 3), .3f to crumple(0f, 1), 1f to crumple(0f, 1),
)

private fun polyAt(frames: List<Pair<Float, FloatArray>>, p: Float): FloatArray {
    if (p <= frames.first().first) return frames.first().second
    for (i in 0 until frames.lastIndex) {
        val a = frames[i]
        val b = frames[i + 1]
        if (p <= b.first) {
            val t = if (b.first == a.first) 1f else (p - a.first) / (b.first - a.first)
            return FloatArray(32) { lerpF(a.second[it], b.second[it], t) }
        }
    }
    return frames.last().second
}

private class Kf(
    val at: Float, val tx: Float, val ty: Float, val sx: Float, val sy: Float,
    val rot: Float, val alpha: Float, val ease: Easing,
)

private fun kfAt(frames: List<Kf>, p: Float): Kf {
    if (p <= frames.first().at) return frames.first()
    for (i in 0 until frames.lastIndex) {
        val a = frames[i]
        val b = frames[i + 1]
        if (p <= b.at) {
            val raw = if (b.at == a.at) 1f else (p - a.at) / (b.at - a.at)
            val t = a.ease.transform(raw)
            return Kf(
                p, lerpF(a.tx, b.tx, t), lerpF(a.ty, b.ty, t), lerpF(a.sx, b.sx, t), lerpF(a.sy, b.sy, t),
                lerpF(a.rot, b.rot, t), lerpF(a.alpha, b.alpha, t), a.ease,
            )
        }
    }
    return frames.last()
}

private fun throwFrames(sx: Float, sy: Float, dx: Float, dy: Float, dp: Float): List<Kf> {
    fun scx(u: Float) = 1f + (sx - 1f) * u
    fun scy(u: Float) = 1f + (sy - 1f) * u
    val list = mutableListOf(
        Kf(0f, 0f, 0f, scx(0f), scy(0f), 0f, 1f, EaseOutCss),
        Kf(.12f, 0f, -10f * dp, scx(.25f), scy(.25f), -6f, 1f, EaseInOutCss),
        Kf(.24f, 0f, -6f * dp, scx(.55f), scy(.55f), 9f, 1f, EaseInOutCss),
        Kf(.34f, 0f, -14f * dp, scx(.85f), scy(.85f), -11f, 1f, EaseInOutCss),
        Kf(.42f, 0f, -18f * dp, scx(1f), scy(1f), 20f, 1f, LinearEasing),
    )
    val hump = maxOf(140f * dp, abs(dy) * .45f)
    for (i in 1..14) {
        val u = i / 14f
        val e = u * u * (3f - 2f * u) * .35f + u * .65f
        val k = 1f - .55f * u * u
        list.add(
            Kf(
                .42f + u * .51f, dx * e, dy * e - hump * sin(PI.toFloat() * u) - 18f * dp * (1f - u),
                scx(1f) * k, scy(1f) * k, 20f + 560f * u, 1f, LinearEasing,
            ),
        )
    }
    list.add(Kf(1f, dx, dy, scx(1f) * .05f, scy(1f) * .05f, 640f, 0f, LinearEasing))
    return list
}

private fun restoreFrames(sx: Float, sy: Float, dx: Float, dy: Float, dp: Float): List<Kf> {
    val list = mutableListOf(
        Kf(0f, 0f, 0f, 1f + (sx - 1f) * .8f, 1f + (sy - 1f) * .8f, -14f, 1f, CubicBezierEasing(.3f, 1.5f, .5f, 1f)),
        Kf(.3f, 0f, -14f * dp, 1.08f, 1.08f, 0f, 1f, EaseInOutCss),
        Kf(.4f, 0f, -14f * dp, 1.08f, 1.08f, 0f, 1f, LinearEasing),
    )
    for (i in 1..12) {
        val u = i / 12f
        val e = u * u * (3f - 2f * u) * .4f + u * .6f
        val s = 1.08f - .8f * u * u
        list.add(
            Kf(
                .4f + u * .55f, dx * e, dy * e - 30f * dp * sin(PI.toFloat() * u) - 14f * dp * (1f - u),
                s, s, -16f * sin(PI.toFloat() * u), 1f, LinearEasing,
            ),
        )
    }
    list.add(Kf(1f, dx, dy, .12f, .12f, 0f, 0f, LinearEasing))
    return list
}

private fun updatePulse(pulse: TargetPulse, kind: GalleryAnimationKind, clockMs: Float, d: Float) {
    if (kind == GalleryAnimationKind.RESTORE) {
        if (clockMs in 0f..620f) {
            val t = EaseOutCss.transform(clockMs / 620f)
            if (t < .4f) {
                val u = t / .4f
                pulse.scale = lerpF(1f, 1.4f, u); pulse.rotation = lerpF(0f, -200f, u)
            } else {
                val u = (t - .4f) / .6f
                pulse.scale = lerpF(1.4f, 1f, u); pulse.rotation = lerpF(-200f, -360f, u)
            }
        }
    } else {
        val begin = d * .92f
        val t = (clockMs - begin) / 460f
        if (t in 0f..1f) {
            val keys = listOf(floatArrayOf(0f, 1f, 0f), floatArrayOf(.3f, 1.4f, -10f), floatArrayOf(.6f, .94f, 6f), floatArrayOf(1f, 1f, 0f))
            for (i in 0 until keys.lastIndex) {
                val a = keys[i]
                val b = keys[i + 1]
                if (t <= b[0]) {
                    val u = (t - a[0]) / (b[0] - a[0])
                    pulse.scale = lerpF(a[1], b[1], u); pulse.rotation = lerpF(a[2], b[2], u)
                    break
                }
            }
        }
        if (kind == GalleryAnimationKind.DELETE_FOREVER) {
            val tf = (clockMs - begin) / 760f
            if (tf in 0f..1f) pulse.flash = if (tf < .3f) tf / .3f else 1f - (tf - .3f) / .7f
        }
    }
}

@Composable
internal fun DeleteAnimationHost(animations: List<GalleryAnimation>, firstFrame: CompletableDeferred<Unit>, pulse: TargetPulse) {
    DisposableEffect(Unit) { onDispose { pulse.reset() } }
    Box(Modifier.fillMaxSize().zIndex(1000f)) {
        animations.forEach { animation ->
            var clock by remember(animation.id) { mutableFloatStateOf(0f) }
            val d = animation.durationMs.toFloat()
            val restore = animation.kind == GalleryAnimationKind.RESTORE
            val forever = animation.kind == GalleryAnimationKind.DELETE_FOREVER
            val lead = (animation.gatherMs + animation.throwDelayMs).toFloat()
            val total = lead + (if (restore) maxOf(d, 620f) else maxOf(d, d * .92f + 460f, if (forever) d * .92f + 760f else 0f))
            LaunchedEffect(animation.id) {
                delay(animation.staggerMs.toLong())
                animate(0f, total, animationSpec = tween(total.toInt(), easing = LinearEasing)) { value, _ ->
                    clock = value
                    updatePulse(pulse, animation.kind, value - lead, d)
                }
                animation.completion.complete(Unit)
            }
            val image = remember(animation.id) { animation.bitmap.asImageBitmap() }
            val bitColors = remember(animation.id) {
                fun px(fx: Float, fy: Float): Color {
                    val b = animation.bitmap
                    return Color(b.getPixel((b.width * fx).toInt().coerceIn(0, b.width - 1), (b.height * fy).toInt().coerceIn(0, b.height - 1)))
                }
                listOf(px(.25f, .3f), px(.5f, .5f), px(.75f, .7f), Color(0xFFD0D0D0))
            }
            Canvas(Modifier.fillMaxSize()) {
                if (!firstFrame.isCompleted) firstFrame.complete(Unit)
                val dp = 1.dp.toPx()
                val pile = animation.gather
                val baseRot = if (pile != null) (rnd(animation.groupIndex, 11) - .5f) * 18f else 0f
                if (pile != null && clock < lead) {
                    // several photos: they gather into a pile first, then the pile is thrown away
                    val q = EaseInOutCss.transform((clock / animation.gatherMs.coerceAtLeast(1)).coerceIn(0f, 1f))
                    val gw = lerpF(animation.start.width, animation.pileSize, q)
                    val gh = lerpF(animation.start.height, animation.pileSize, q)
                    withTransform({
                        translate(lerpF(animation.start.center.x, pile.x, q), lerpF(animation.start.center.y, pile.y, q))
                        rotate(baseRot * q, pivot = Offset.Zero)
                    }) {
                        drawRect(Color.Black.copy(alpha = .22f), topLeft = Offset(-gw / 2f, -gh / 2f + 5f * dp), size = Size(gw, gh))
                        drawCover(image, gw, gh, 1f, null)
                    }
                    return@Canvas
                }
                val startRect = if (pile != null) Rect(Offset(pile.x - animation.pileSize / 2f, pile.y - animation.pileSize / 2f), Size(animation.pileSize, animation.pileSize)) else animation.start
                val core = clock - lead
                val p = (core / d).coerceIn(0f, 1f)
                val w = startRect.width.coerceAtLeast(1f)
                val h = startRect.height.coerceAtLeast(1f)
                val c0 = startRect.center
                val end = if (restore) Offset(size.width / 2f, 34f * dp) else animation.target
                val dx = end.x - c0.x
                val dy = end.y - c0.y
                val ball = (.6f * minOf(w, h)).coerceIn(46f * dp, 84f * dp)
                val frames = if (restore) restoreFrames(ball / w, ball / h, dx, dy, dp) else throwFrames(ball / w, ball / h, dx, dy, dp)
                val kf = kfAt(frames, p)
                val poly = polyAt(if (restore) RESTORE_CLIP else THROW_CLIP, p)
                val ovAlpha = if (restore) (if (p < .3f) 1f - p / .3f else 0f) else (if (p < .34f) p / .34f else 1f)
                val path = Path().apply {
                    for (i in 0 until 16) {
                        val x = (poly[i * 2] / 100f - .5f) * w
                        val y = (poly[i * 2 + 1] / 100f - .5f) * h
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                val charAmount = if (forever) ((p - .42f) / .58f).coerceIn(0f, 1f) else 0f
                val filter = if (charAmount > 0f) {
                    val target = floatArrayOf(
                        .45f * .393f, .45f * .769f, .45f * .189f, 0f, 0f,
                        .45f * .349f, .45f * .686f, .45f * .168f, 0f, 0f,
                        .45f * .272f, .45f * .534f, .45f * .131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                    val ident = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
                    ColorFilter.colorMatrix(ColorMatrix(FloatArray(20) { lerpF(ident[it], target[it], charAmount) }))
                } else null

                if (kf.alpha > 0.001f) {
                    withTransform({
                        translate(c0.x + kf.tx, c0.y + kf.ty)
                        scale(kf.sx, kf.sy, pivot = Offset.Zero)
                        rotate(kf.rot + baseRot * (1f - (p / .12f).coerceIn(0f, 1f)), pivot = Offset.Zero)
                    }) {
                        // soft drop shadow (0 6px 8px rgba(0,0,0,.5))
                        withTransform({ translate(0f, 6f * dp) }) {
                            drawPath(path, Color.Black.copy(alpha = .22f * kf.alpha))
                            for (k in 1..4) drawPath(path, Color.Black.copy(alpha = .06f * kf.alpha), style = androidx.compose.ui.graphics.drawscope.Stroke(width = k * 3f * dp))
                        }
                        clipPath(path) {
                            drawCover(image, w, h, kf.alpha, filter)
                            if (ovAlpha > 0.001f) {
                                val a = ovAlpha * kf.alpha
                                val rad = 32f * PI.toFloat() / 180f
                                val dirX = sin(rad)
                                val dirY = -cos(rad)
                                val nX = cos(rad)
                                val nY = sin(rad)
                                val len = abs(w * dirX) + abs(h * dirY)
                                val half = w + h
                                fun band(center: Float, width: Float, color: Color) {
                                    val px = dirX * center
                                    val py = dirY * center
                                    drawLine(color, Offset(px - nX * half, py - nY * half), Offset(px + nX * half, py + nY * half), strokeWidth = width)
                                }
                                var t = -len / 2f
                                while (t < len / 2f) {
                                    band(t + 1f * dp, 2f * dp, Color.Black.copy(alpha = .3f * a))
                                    band(t + 3.5f * dp, 3f * dp, Color.White.copy(alpha = .14f * a))
                                    t += 14f * dp
                                }
                                val farthest = hypot(.68f * w, .72f * h)
                                drawRect(
                                    brush = Brush.radialGradient(
                                        0f to Color.White.copy(alpha = .6f * a),
                                        .42f to Color.White.copy(alpha = 0f),
                                        .42f to Color.Black.copy(alpha = 0f),
                                        1f to Color.Black.copy(alpha = .55f * a),
                                        center = Offset((.32f - .5f) * w, (.28f - .5f) * h),
                                        radius = farthest,
                                    ),
                                    topLeft = Offset(-w / 2f, -h / 2f),
                                    size = Size(w, h),
                                )
                            }
                        }
                    }
                }

                if (forever) {
                    val bt = (core - d * .92f) / 760f
                    if (bt in 0f..1f) {
                        for (i in 0 until 16) {
                            val z = (4f + rnd(i, 3) * 7f) * dp
                            val g = -PI.toFloat() / 2f + (rnd(i, 5) - .5f) * 2.8f
                            val v = (50f + rnd(i, 7) * 100f) * dp
                            val x1 = cos(g) * v
                            val y1 = sin(g) * v
                            val ox: Float
                            val oy: Float
                            val rot: Float
                            val alpha: Float
                            if (bt < .35f) {
                                val u = bt / .35f
                                ox = x1 * u; oy = y1 * u; rot = rnd(i, 8) * 360f * u; alpha = 1f
                            } else {
                                val u = (bt - .35f) / .65f
                                ox = lerpF(x1, x1 * 1.25f, u); oy = lerpF(y1, y1 * 1.25f + 70f * dp, u)
                                rot = lerpF(rnd(i, 8) * 360f, rnd(i, 9) * 720f, u); alpha = 1f - u
                            }
                            val left = animation.target.x + ox
                            val top = animation.target.y + oy
                            rotate(rot, pivot = Offset(left + z / 2f, top + z * .4f)) {
                                drawRect(
                                    bitColors[i % bitColors.size].copy(alpha = alpha),
                                    topLeft = Offset(left, top), size = Size(z, z * .8f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


private fun DrawScope.drawCover(image: ImageBitmap, w: Float, h: Float, alpha: Float, colorFilter: ColorFilter?) {
    // centre-crop the photo to the box like object-fit: cover
    val bw = image.width
    val bh = image.height
    val boxAspect = w / h
    val imgAspect = bw.toFloat() / bh.toFloat()
    val srcW = if (imgAspect > boxAspect) (bh * boxAspect).toInt().coerceAtLeast(1) else bw
    val srcH = if (imgAspect > boxAspect) bh else (bw / boxAspect).toInt().coerceAtLeast(1)
    drawImage(
        image,
        srcOffset = IntOffset((bw - srcW) / 2, (bh - srcH) / 2),
        srcSize = IntSize(srcW, srcH),
        dstOffset = IntOffset((-w / 2f).toInt(), (-h / 2f).toInt()),
        dstSize = IntSize(w.toInt(), h.toInt()),
        alpha = alpha,
        colorFilter = colorFilter,
    )
}
