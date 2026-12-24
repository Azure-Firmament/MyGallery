package com.mygallery.offline.data

import android.content.ClipDescription
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileNotFoundException
import java.security.SecureRandom
import java.util.Locale

/** Hands files to other apps under a random number instead of their real name. The originals are untouched. */
class ShareProvider : ContentProvider() {
    companion object {
        private const val STORE = "shared_names"

        /** Width and height as the picture is seen (EXIF rotation applied), so share sheets don't crop it to a square. */
        fun previewSize(file: File): Pair<Int, Int>? = runCatching {
            if (MediaTypes.isVideo(file.extension.lowercase(Locale.ROOT))) {
                val frame = ThumbnailCache.videoFrame(file.path, 512) ?: return null
                return frame.width to frame.height
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val orientation = runCatching { ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
            if (orientation in 5..8) bounds.outHeight to bounds.outWidth else bounds.outWidth to bounds.outHeight
        }.getOrNull()

        fun uriFor(context: Context, file: File): Uri {
            val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            val random = SecureRandom()
            var token: String
            do { token = (1..16).joinToString("") { random.nextInt(10).toString() } } while (store.contains(token))
            store.edit().putString(token, file.absolutePath).apply()
            val extension = file.extension.lowercase(Locale.ROOT)
            val name = if (extension.isEmpty()) token else "$token.$extension"
            return Uri.Builder().scheme("content").authority("${context.packageName}.share").appendPath(name).build()
        }
    }

    override fun onCreate(): Boolean = true

    /** The file to send. A picture with a name in its metadata is sent as a copy carrying the number instead. */
    @Synchronized
    private fun served(uri: Uri): File? {
        val host = context ?: return null
        val name = uri.lastPathSegment ?: return null
        val token = name.substringBefore('.')
        val path = host.getSharedPreferences(STORE, Context.MODE_PRIVATE).getString(token, null) ?: return null
        val original = File(path)
        if (!original.isFile) return null
        if (original.extension.lowercase(Locale.ROOT) !in setOf("jpg", "jpeg", "png", "webp")) return original
        return try {
            if (!ExifInterface(original.path).hasAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION)) return original
            val folder = File(host.cacheDir, "shared").also { it.mkdirs() }
            val copy = File(folder, name)
            if (!copy.isFile) {
                original.copyTo(copy, overwrite = true)
                ExifInterface(copy.path).apply {
                    setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, token)
                    saveAttributes()
                }
            }
            copy
        } catch (_: Exception) {
            original
        }
    }

    override fun getType(uri: Uri): String {
        val extension = uri.lastPathSegment.orEmpty().substringAfterLast('.', "")
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val file = served(uri) ?: return null
        val columns: Array<String> = projection?.map { it }?.toTypedArray() ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE, "width", "height")
        val dimensions = if ("width" in columns || "height" in columns) previewSize(file) else null
        val row: Array<Any?> = Array(columns.size) { i ->
            when (columns[i]) {
                OpenableColumns.DISPLAY_NAME, "title" -> uri.lastPathSegment
                OpenableColumns.SIZE -> file.length()
                "mime_type" -> getType(uri)
                "flags" -> if (getType(uri).startsWith("video/")) 1 else 0   // 1: has a thumbnail
                "width" -> dimensions?.first
                "height" -> dimensions?.second
                else -> null
            }
        }
        return MatrixCursor(columns, 1).apply { addRow(row) }
    }

    override fun getStreamTypes(uri: Uri, mimeTypeFilter: String): Array<String>? {
        val own = getType(uri)
        val types = if (own.startsWith("video/")) listOf(own, "image/jpeg") else listOf(own)
        return types.filter { ClipDescription.compareMimeTypes(it, mimeTypeFilter) }.toTypedArray().takeIf { it.isNotEmpty() }
    }

    /** Share sheets ask for a picture of a video here; without it they show an empty frame. */
    override fun openTypedAssetFile(uri: Uri, mimeTypeFilter: String, opts: Bundle?): AssetFileDescriptor? {
        if (getType(uri).startsWith("video/") && mimeTypeFilter.startsWith("image/")) {
            val thumb = videoThumb(uri) ?: throw FileNotFoundException(uri.toString())
            val descriptor = ParcelFileDescriptor.open(thumb, ParcelFileDescriptor.MODE_READ_ONLY)
            return AssetFileDescriptor(descriptor, 0, thumb.length())
        }
        return super.openTypedAssetFile(uri, mimeTypeFilter, opts)
    }

    @Synchronized
    private fun videoThumb(uri: Uri): File? {
        val host = context ?: return null
        val source = served(uri) ?: return null
        val folder = File(host.cacheDir, "shared").also { it.mkdirs() }
        val out = File(folder, "${uri.lastPathSegment}.thumb.jpg")
        if (out.length() > 0L) return out
        val frame = ThumbnailCache.videoFrame(source.path, 720) ?: return null
        return runCatching {
            out.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            out
        }.getOrNull()
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("Read only")
        val file = served(uri) ?: throw FileNotFoundException(uri.toString())
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
}

/** Lists the items around the shared ones, for share sheets that let you tick more (Android 15+). */
class ShareMoreProvider : ContentProvider() {
    companion object {
        @Volatile private var offered: Triple<List<Uri>, List<File>, Int> = Triple(emptyList(), emptyList(), 0)

        fun offer(context: Context, uris: List<Uri>, files: List<File>, position: Int): Uri {
            offered = Triple(uris, files, position)
            return Uri.parse("content://${context.packageName}.sharemore/items")
        }
    }

    override fun onCreate(): Boolean = true

    private fun list(): Cursor {
        val (uris, files, position) = offered
        val cursor = MatrixCursor(arrayOf("uri", "width", "height"), uris.size)
        uris.forEachIndexed { i, uri ->
            val dimensions = ShareProvider.previewSize(files[i])
            cursor.addRow(arrayOf<Any?>(uri.toString(), dimensions?.first, dimensions?.second))
        }
        cursor.extras = Bundle().apply { putInt("position", position) }
        return cursor
    }

    override fun query(uri: Uri, projection: Array<out String>?, queryArgs: Bundle?, cancellationSignal: CancellationSignal?): Cursor = list()
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor = list()
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
