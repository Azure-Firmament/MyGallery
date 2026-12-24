package com.mygallery.offline.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/** Small JPEG thumbnails kept on disk so the grid does not have to decode full-size photos on every launch. */
object ThumbnailCache {
    private const val MAX_SIDE = 420

    private fun dir(context: Context): File = File(context.applicationContext.cacheDir, "thumbs").also { it.mkdirs() }

    fun fileFor(context: Context, item: PhotoItem): File {
        val digest = MessageDigest.getInstance("MD5").digest("v2|${item.path}|${item.modifiedAtMillis}|${item.sizeBytes}".toByteArray())
        return File(dir(context), digest.joinToString("") { "%02x".format(it) } + ".jpg")
    }

    /** The thumbnail if it already exists, otherwise the original photo. */
    fun modelFor(context: Context, item: PhotoItem): File {
        val thumb = fileFor(context, item)
        return if (thumb.length() > 0L) thumb else File(item.path)
    }

    /** An upright frame of a video, no longer than maxSide on its long edge. */
    fun videoFrame(path: String, maxSide: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(-1L) ?: return null
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val codedWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val codedHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val matrix = Matrix()
            if ((rotation == 90 || rotation == 270) && codedWidth != codedHeight && frame.width == codedWidth && frame.height == codedHeight) {
                matrix.postRotate(rotation.toFloat())
            }
            val scale = maxSide.toFloat() / maxOf(frame.width, frame.height)
            if (scale < 1f) matrix.postScale(scale, scale)
            Bitmap.createBitmap(frame, 0, 0, frame.width, frame.height, matrix, true)
        } catch (_: Throwable) {
            null
        } finally {
            retriever.release()
        }
    }

    fun generate(context: Context, item: PhotoItem): Boolean {
        try {
            if (MediaTypes.isAnimated(item.extension)) return false
            val out = fileFor(context, item)
            if (out.length() > 0L) return true
            val source = File(item.path)
            if (!source.isFile) return false
            var frame: Bitmap? = null
            val matrix = Matrix()
            if (MediaTypes.isVideo(item.extension)) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(source.path)
                    frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(-1L)
                    val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    val codedWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val codedHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val f = frame
                    // some devices return the sideways frame of a phone-recorded vertical video; turn it upright
                    if ((rotation == 90 || rotation == 270) && f != null && codedWidth != codedHeight && f.width == codedWidth && f.height == codedHeight) {
                        matrix.postRotate(rotation.toFloat())
                    }
                } finally {
                    retriever.release()
                }
                val videoFrame = frame ?: return false
                val scale = MAX_SIDE.toFloat() / maxOf(videoFrame.width, videoFrame.height)
                if (scale < 1f) matrix.postScale(scale, scale)
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(source.path, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
                val imageFrame = BitmapFactory.decodeFile(source.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return false
                frame = imageFrame
                val scale = MAX_SIDE.toFloat() / maxOf(imageFrame.width, imageFrame.height)
                if (scale < 1f) matrix.postScale(scale, scale)
                when (ExifInterface(source.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    2 -> matrix.postScale(-1f, 1f)
                    3 -> matrix.postRotate(180f)
                    4 -> matrix.postScale(1f, -1f)
                    5 -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
                    6 -> matrix.postRotate(90f)
                    7 -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
                    8 -> matrix.postRotate(270f)
                }
            }
            val decoded = frame ?: return false
            val result = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            val tmp = File(out.parentFile, out.name + ".tmp")
            FileOutputStream(tmp).use { result.compress(Bitmap.CompressFormat.JPEG, 82, it) }
            tmp.renameTo(out)
            if (result !== decoded) result.recycle()
            decoded.recycle()
            return true
        } catch (_: Throwable) {
            return false
        }
    }
}
