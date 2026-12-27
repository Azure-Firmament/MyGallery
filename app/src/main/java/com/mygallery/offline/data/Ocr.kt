package com.mygallery.offline.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** One recognised word; the box is given as fractions of the upright picture. */
class OcrWord(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float, val line: Int)

class OcrPage(val width: Int, val height: Int, val words: List<OcrWord>)

private class OcrEntry(val size: Long, val modified: Long, val text: String)

/** Reads the text in photos, fully on the phone, and remembers it for search. */
object OcrStore {
    /** Goes up when more text is known, so search can look again. */
    var version by mutableIntStateOf(0)
        private set
    var status by mutableStateOf("")
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val entries = ConcurrentHashMap<String, OcrEntry>()
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private var job: Job? = null
    private var pending: List<PhotoItem>? = null
    private var loaded = false

    private fun readable(item: PhotoItem) = !item.isVideo && !item.isTrashed && !MediaTypes.isAnimated(item.extension)

    private fun entryOf(item: PhotoItem): OcrEntry? =
        entries[item.path]?.takeIf { it.size == item.sizeBytes && it.modified == item.modifiedAtMillis }

    /** Lower-case text of a photo, or null while it has not been read. */
    fun textOf(item: PhotoItem): String? = entryOf(item)?.text

    /** Call whenever the library changes; only new or edited photos are read. */
    @Synchronized
    fun sync(context: Context, photos: List<PhotoItem>) {
        pending = photos
        if (job?.isActive == true) return
        val app = context.applicationContext
        job = scope.launch {
            val store = File(app.filesDir, "ocr_text.tsv")
            if (!loaded) {
                load(store)
                loaded = true
                version++
            }
            while (true) {
                val list = take() ?: break
                if (list.isEmpty()) continue
                prune(store)
                val todo = list.filter { readable(it) && entryOf(it) == null }.sortedByDescending { it.dateTakenMillis }
                for ((index, item) in todo.withIndex()) {
                    ensureActive()
                    // a newer library takes over at once
                    if (hasPending()) break
                    status = "Reading text\u2026 $index of ${todo.size}"
                    val text = runCatching { read(item.path)?.words?.joinToString(" ") { it.text } }.getOrNull() ?: continue
                    val entry = OcrEntry(item.sizeBytes, item.modifiedAtMillis, text.replace(Regex("\\s+"), " ").lowercase(Locale.ROOT))
                    entries[item.path] = entry
                    append(store, item.path, entry)
                    if (index % 10 == 9) version++
                }
                version++
                status = ""
            }
        }
    }

    // ends the job inside the same lock that sync uses, so a late library is never lost
    @Synchronized
    private fun take(): List<PhotoItem>? {
        val list = pending
        pending = null
        if (list == null) job = null
        return list
    }

    @Synchronized
    private fun hasPending() = pending != null

    /** Blocking; never call on the main thread. Null when the file cannot be decoded. */
    fun read(path: String): OcrPage? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        // a pixel budget, not a side limit, so long screenshots stay legible
        while (bounds.outWidth.toLong() * bounds.outHeight / (sample * sample) > 8_000_000L) sample *= 2
        val decoded = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val exif = runCatching { ExifInterface(path) }.getOrNull()
        val degrees = exif?.rotationDegrees ?: 0
        val flipped = exif?.isFlipped ?: false
        val upright = if (degrees == 0 && !flipped) decoded else {
            val matrix = Matrix()
            if (flipped) matrix.postScale(-1f, 1f)
            matrix.postRotate(degrees.toFloat())
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        }
        val result: Text = Tasks.await(recognizer.process(InputImage.fromBitmap(upright, 0)))
        val words = ArrayList<OcrWord>()
        val w = upright.width.toFloat()
        val h = upright.height.toFloat()
        var lineNumber = 0
        for (block in result.textBlocks) {
            for (line in block.lines) {
                for (element in line.elements) {
                    val box = element.boundingBox ?: continue
                    words.add(OcrWord(element.text, box.left / w, box.top / h, box.right / w, box.bottom / h, lineNumber))
                }
                lineNumber++
            }
        }
        return OcrPage(upright.width, upright.height, words)
    }

    private fun load(file: File) {
        runCatching {
            file.forEachLine { row ->
                val parts = row.split('\t')
                if (parts.size == 4) {
                    val size = parts[1].toLongOrNull()
                    val modified = parts[2].toLongOrNull()
                    if (size != null && modified != null) entries[parts[0]] = OcrEntry(size, modified, parts[3])
                }
            }
        }
    }

    private fun row(path: String, e: OcrEntry) = "$path\t${e.size}\t${e.modified}\t${e.text}\n"

    private fun append(file: File, path: String, entry: OcrEntry) {
        runCatching { FileOutputStream(file, true).use { it.write(row(path, entry).toByteArray()) } }
    }

    /** Forgets text from files that are gone. */
    private fun prune(file: File) {
        val gone = entries.keys.filter { !File(it).exists() }
        if (gone.isEmpty()) return
        gone.forEach { entries.remove(it) }
        runCatching {
            val temp = File(file.path + ".tmp")
            temp.bufferedWriter().use { out -> entries.forEach { (path, entry) -> out.write(row(path, entry)) } }
            temp.renameTo(file)
        }
    }
}
