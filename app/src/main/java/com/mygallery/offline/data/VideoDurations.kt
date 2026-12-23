package com.mygallery.offline.data

import android.content.Context
import android.media.MediaMetadataRetriever

/** Video lengths for the thumbnail labels, read once and remembered. */
object VideoDurations {
    private fun store(context: Context) = context.applicationContext.getSharedPreferences("video_durations", Context.MODE_PRIVATE)
    private fun key(item: PhotoItem) = "${item.path}|${item.modifiedAtMillis}|${item.sizeBytes}"

    fun peek(context: Context, item: PhotoItem): Long? = store(context).getLong(key(item), -1L).takeIf { it >= 0L }

    /** Call off the main thread. */
    fun load(context: Context, item: PhotoItem): Long? {
        val retriever = MediaMetadataRetriever()
        val millis = try {
            retriever.setDataSource(item.path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: Exception) {
            null
        } finally {
            retriever.release()
        }
        if (millis != null) store(context).edit().putLong(key(item), millis).apply()
        return millis
    }

    fun label(millis: Long): String {
        val total = millis / 1000
        val hours = total / 3600
        val minutes = total / 60 % 60
        val seconds = total % 60
        return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
    }
}
