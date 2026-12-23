package com.mygallery.offline.data

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.util.Locale

/** Saves pictures and videos coming from other apps into Pictures/MyGallery. */
object MediaImport {
    fun message(saved: Int): String = when (saved) {
        0 -> "Couldn't save"
        1 -> "Saved to Pictures/MyGallery"
        else -> "$saved files saved to Pictures/MyGallery"
    }

    /** Returns how many files were saved. Call off the main thread. */
    fun save(context: Context, uris: List<Uri>): Int {
        val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "MyGallery")
        folder.mkdirs()
        return uris.count { saveOne(context, it, folder) }
    }

    private fun saveOne(context: Context, uri: Uri, folder: File): Boolean {
        // only content from other apps: never file paths or this app's own private files
        if (uri.scheme != "content" || uri.authority.orEmpty().startsWith(context.packageName)) return false
        var part: File? = null
        return try {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri).orEmpty()
            val given = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment.orEmpty()
            val name = File(given).name.trimStart('.').take(120)
            val known = MediaTypes.IMAGE + MediaTypes.VIDEO
            var extension = name.substringAfterLast('.', "")
            var base = name.substringBeforeLast('.')
            if (extension.lowercase(Locale.ROOT) !in known) {
                base = name
                extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime).orEmpty()
            }
            if (extension.lowercase(Locale.ROOT) !in known) return false
            if (base.isBlank()) base = "Saved_${System.currentTimeMillis()}"
            var target = File(folder, "$base.$extension")
            var n = 1
            while (target.exists()) target = File(folder, "${base}_${n++}.$extension")
            val temp = File(folder, ".${System.nanoTime()}.part")
            part = temp
            val input = resolver.openInputStream(uri) ?: return false
            input.use { from -> temp.outputStream().use { to -> from.copyTo(to) } }
            if (temp.length() == 0L || !temp.renameTo(target)) return false
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
            true
        } catch (_: Exception) {
            false
        } finally {
            part?.delete()
        }
    }
}
