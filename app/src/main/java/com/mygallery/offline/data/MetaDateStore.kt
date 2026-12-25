package com.mygallery.offline.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Taken dates the user set by hand. Kept here for every format and written into JPEG, PNG, WebP, MP4 and MOV files too. */
object MetaDateStore {
    private const val FILE = "meta_date_overrides.json"
    @Volatile private var cache: MutableMap<String, Long>? = null

    fun load(context: Context): Map<String, Long> = map(context).toMap()

    @Synchronized
    private fun map(context: Context): MutableMap<String, Long> {
        cache?.let { return it }
        val loaded = HashMap<String, Long>()
        try {
            val file = File(context.applicationContext.filesDir, FILE)
            if (file.isFile) {
                val json = JSONObject(file.readText())
                json.keys().forEach { loaded[it] = json.getLong(it) }
            }
        } catch (_: Exception) {
        }
        cache = loaded
        return loaded
    }

    @Synchronized
    fun set(context: Context, path: String, millis: Long) = setAll(context, mapOf(path to millis))

    @Synchronized
    fun setAll(context: Context, changes: Map<String, Long>) {
        val map = map(context)
        map.putAll(changes)
        try {
            val json = JSONObject()
            map.forEach { (k, v) -> json.put(k, v) }
            val dir = context.applicationContext.filesDir
            val tmp = File(dir, "$FILE.tmp")
            tmp.writeText(json.toString())
            tmp.renameTo(File(dir, FILE))
        } catch (_: Exception) {
        }
        changes.forEach { (path, millis) -> writeExif(path, millis) }
    }

    private fun writeExif(path: String, millis: Long) {
        val file = File(path)
        val extension = file.extension.lowercase(Locale.ROOT)
        if (extension in setOf("mp4", "mov", "m4v")) {
            try {
                val modified = file.lastModified()
                VideoDates.write(path, millis)
                file.setLastModified(modified)
            } catch (_: Exception) {
            }
            return
        }
        if (extension !in setOf("jpg", "jpeg", "png", "webp")) return
        try {
            val modified = file.lastModified()
            val text = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(millis))
            val exif = androidx.exifinterface.media.ExifInterface(path)
            exif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL, text)
            exif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_DIGITIZED, text)
            exif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME, text)
            exif.saveAttributes()
            file.setLastModified(modified)   // setting the taken date must not change the file date
        } catch (_: Exception) {
        }
    }
}
