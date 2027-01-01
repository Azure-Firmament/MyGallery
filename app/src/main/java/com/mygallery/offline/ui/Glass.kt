package com.mygallery.offline.ui

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen

/** A picture of the page, kept so that a window above it can show a frosted copy. */
class GlassSource(val layer: GraphicsLayer) {
    var position by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassSource(): GlassSource {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassSource(layer) }
}

/** The page being looked through. It is only recorded while [active]. */
fun Modifier.glassSource(glass: GlassSource, active: Boolean): Modifier =
    onGloballyPositioned { glass.position = it.positionOnScreen() }
        .drawWithContent {
            if (active && Build.VERSION.SDK_INT >= 31) {
                glass.layer.record { this@drawWithContent.drawContent() }
                drawLayer(glass.layer)
            } else {
                drawContent()
            }
        }

/** Draws the part of the page behind this window, blurred and tinted. Plain [tint] before Android 12. */
@Composable
fun Modifier.glassBackdrop(glass: GlassSource, tint: Color): Modifier {
    val blurred = rememberGraphicsLayer()
    var position by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { position = it.positionOnScreen() }
        .drawWithContent {
            if (Build.VERSION.SDK_INT >= 31) {
                drawRect(tint)
                blurred.renderEffect = BlurEffect(60f, 60f, TileMode.Clamp)
                blurred.record {
                    translate(glass.position.x - position.x, glass.position.y - position.y) { drawLayer(glass.layer) }
                }
                drawLayer(blurred)
                drawRect(tint.copy(alpha = 0.72f))
            } else {
                drawRect(tint)
            }
            drawContent()
        }
}
