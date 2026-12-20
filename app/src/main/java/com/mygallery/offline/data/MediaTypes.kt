package com.mygallery.offline.data

import java.util.Locale

/** File types the gallery lists. Videos only get a thumbnail and a play badge; GIF and WebP play automatically. */
object MediaTypes {
    val IMAGE: Set<String> = setOf(
        "jpg", "jpeg", "jpe", "jfif", "png", "webp", "heic", "heif", "gif", "bmp", "avif", "dng", "tif", "tiff", "ico", "wbmp",
    )
    val VIDEO: Set<String> = setOf("mp4", "m4v", "mkv", "mov", "webm", "3gp", "3g2", "avi", "flv", "wmv", "mpg", "mpeg", "mts", "m2ts")
    val ANIMATED: Set<String> = setOf("gif", "webp")

    fun isVideo(extension: String) = extension.lowercase(Locale.ROOT) in VIDEO
    fun isAnimated(extension: String) = extension.lowercase(Locale.ROOT) in ANIMATED
}

val PhotoItem.isVideo: Boolean get() = MediaTypes.isVideo(extension)
