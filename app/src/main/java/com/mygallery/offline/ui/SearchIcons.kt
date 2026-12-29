package com.mygallery.offline.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun icon(name: String, width: Float, height: Float) = ImageVector.Builder(name, width.dp, height.dp, width, height)

private fun ImageVector.Builder.line(width: Float, draw: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) =
    path(stroke = SolidColor(Color.Black), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = draw)

/** A framed card with the edge of a second one showing above it. */
val SearchAlbumIcon: ImageVector = icon("SearchAlbum", 24f, 24f)
    .path(fill = SolidColor(Color.Black)) {
        moveTo(4.8f, 6.5f); quadTo(5.3f, 4.6f, 7f, 4.6f); lineTo(17f, 4.6f); quadTo(18.7f, 4.6f, 19.2f, 6.5f); close()
    }
    .line(1.8f) {
        moveTo(5.4f, 8.1f); lineTo(18.6f, 8.1f); quadTo(20.25f, 8.1f, 20.25f, 9.75f); lineTo(20.25f, 16.85f)
        quadTo(20.25f, 18.5f, 18.6f, 18.5f); lineTo(5.4f, 18.5f); quadTo(3.75f, 18.5f, 3.75f, 16.85f)
        lineTo(3.75f, 9.75f); quadTo(3.75f, 8.1f, 5.4f, 8.1f); close()
    }
    .build()

/** A sheet with its top right corner folded. */
val SearchFileIcon: ImageVector = icon("SearchFile", 24f, 24f)
    .line(1.8f) {
        moveTo(7f, 3.8f); lineTo(13.3f, 3.8f); lineTo(18.4f, 9.3f); lineTo(18.4f, 18.8f); quadTo(18.4f, 20.2f, 17f, 20.2f)
        lineTo(7f, 20.2f); quadTo(5.6f, 20.2f, 5.6f, 18.8f); lineTo(5.6f, 5.2f); quadTo(5.6f, 3.8f, 7f, 3.8f); close()
    }
    .line(1.8f) { moveTo(13.3f, 3.8f); lineTo(13.3f, 8f); quadTo(13.3f, 9.3f, 14.6f, 9.3f); lineTo(18.4f, 9.3f) }
    .build()

val SearchLensIcon: ImageVector = icon("SearchLens", 14f, 14f)
    .line(1.3f) {
        moveTo(0.8f, 6.2f)
        arcTo(5.4f, 5.4f, 0f, true, true, 11.6f, 6.2f)
        arcTo(5.4f, 5.4f, 0f, true, true, 0.8f, 6.2f)
    }
    .line(1.6f) { moveTo(10.3f, 10.3f); lineTo(13f, 13f) }
    .build()

/** The cross inside the 15dp clear circle. */
val SearchClearIcon: ImageVector = icon("SearchClear", 15f, 15f)
    .line(1.2f) { moveTo(5f, 5f); lineTo(10f, 10f); moveTo(10f, 5f); lineTo(5f, 10f) }
    .build()

val SearchChevronIcon: ImageVector = icon("SearchChevron", 8f, 13f)
    .line(1.6f) { moveTo(1.2f, 1.2f); lineTo(6.6f, 6.5f); lineTo(1.2f, 11.8f) }
    .build()

/** A capital T inside four separate corner brackets. */
val TextScanIcon: ImageVector = icon("TextScan", 24f, 24f)
    .line(1.8f) {
        moveTo(3.5f, 8f); lineTo(3.5f, 5.5f); quadTo(3.5f, 3.5f, 5.5f, 3.5f); lineTo(8f, 3.5f)
        moveTo(16f, 3.5f); lineTo(18.5f, 3.5f); quadTo(20.5f, 3.5f, 20.5f, 5.5f); lineTo(20.5f, 8f)
        moveTo(20.5f, 16f); lineTo(20.5f, 18.5f); quadTo(20.5f, 20.5f, 18.5f, 20.5f); lineTo(16f, 20.5f)
        moveTo(8f, 20.5f); lineTo(5.5f, 20.5f); quadTo(3.5f, 20.5f, 3.5f, 18.5f); lineTo(3.5f, 16f)
    }
    .line(1.8f) { moveTo(8.5f, 8.5f); lineTo(15.5f, 8.5f); moveTo(12f, 8.5f); lineTo(12f, 16f) }
    .build()
