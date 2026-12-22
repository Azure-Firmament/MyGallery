package com.mygallery.offline.data

import android.content.Context
import org.json.JSONArray
import java.io.File

/** Persists the last scan so the grid can be shown instantly on the next launch. */
object PhotoListCache {
    private const val FILE = "photo_list_cache_v1.json"

    fun load(context: Context): List<PhotoItem> = try {
        val file = File(context.applicationContext.filesDir, FILE)
        if (!file.isFile) emptyList() else {
            val array = JSONArray(file.readText())
            val out = ArrayList<PhotoItem>(array.length())
            for (i in 0 until array.length()) {
                val a = array.getJSONArray(i)
                out += PhotoItem(
                    id = a.getString(0), path = a.getString(1), displayName = a.getString(2),
                    album = a.getString(3), albumPath = a.getString(4), dateTakenMillis = a.getLong(5),
                    sizeBytes = a.getLong(6), width = a.getInt(7), height = a.getInt(8),
                    modifiedAtMillis = a.getLong(9), extension = a.getString(10),
                    metaDateMillis = if (a.length() > 11) a.getLong(11) else 0L,
                )
            }
            out
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun save(context: Context, photos: List<PhotoItem>) {
        try {
            val array = JSONArray()
            photos.forEach {
                array.put(
                    JSONArray().put(it.id).put(it.path).put(it.displayName).put(it.album).put(it.albumPath)
                        .put(it.dateTakenMillis).put(it.sizeBytes).put(it.width).put(it.height)
                        .put(it.modifiedAtMillis).put(it.extension).put(it.metaDateMillis),
                )
            }
            val dir = context.applicationContext.filesDir
            val tmp = File(dir, "$FILE.tmp")
            tmp.writeText(array.toString())
            tmp.renameTo(File(dir, FILE))
        } catch (_: Exception) {
        }
    }
}
