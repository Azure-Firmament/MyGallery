package com.mygallery.offline.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs

enum class CleanupKind { DUPLICATES, SIMILAR }

/** What is remembered about a file, valid while its size and date stay the same. */
private class Print(val size: Long, val modified: Long, var sha: String = "", var hash: Long = 0L, var grid: String = "")

/** Scans fully on the phone. Results are lists of item ids and outlive the Cleanup page. */
object CleanupStore {
    var open by mutableStateOf<CleanupKind?>(null)
    val selected = mutableStateListOf<String>()
    var duplicates by mutableStateOf<List<List<String>>?>(null)
        private set
    var similar by mutableStateOf<List<List<String>>?>(null)
        private set
    var status by mutableStateOf("")
        private set
    var similarStatus by mutableStateOf("")
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    fun scan(context: Context, photos: List<PhotoItem>) {
        if (job?.isActive == true || photos.isEmpty()) return
        val app = context.applicationContext
        job = scope.launch {
            val store = File(app.filesDir, "cleanup_prints.tsv")
            val prints = readPrints(store)

            fun printOf(item: PhotoItem): Print {
                val old = prints[item.path]
                if (old != null && old.size == item.sizeBytes && old.modified == item.modifiedAtMillis) return old
                return Print(item.sizeBytes, item.modifiedAtMillis).also { prints[item.path] = it }
            }

            // only files of equal size can be identical
            val candidates = photos.groupBy { it.sizeBytes }.filter { it.key > 0L && it.value.size > 1 }.values.flatten()
            candidates.forEachIndexed { index, item ->
                ensureActive()
                if (index % 10 == 0) status = "Checking $index of ${candidates.size}"
                val print = printOf(item)
                if (print.sha.isEmpty()) print.sha = sha(File(item.path))
            }
            val identical = candidates.filter { printOf(it).sha.isNotEmpty() }
                .groupBy { printOf(it).sha }.values
                .filter { it.size > 1 }
                .map { group -> group.sortedBy { it.dateTakenMillis }.map { it.id } }
            duplicates = identical
            status = ""
            writePrints(store, prints)

            // exact copies count once here
            val extras = identical.flatMap { it.drop(1) }.toSet()
            val images = photos.filter { !it.isVideo && !MediaTypes.isAnimated(it.extension) && it.id !in extras }
                .sortedBy { it.dateTakenMillis }
            images.forEachIndexed { index, item ->
                ensureActive()
                if (index % 10 == 0) similarStatus = "Checking $index of ${images.size}"
                val print = printOf(item)
                if (print.grid.isEmpty()) fingerprint(item.path, print)
                if (index % 200 == 199) writePrints(store, prints)
            }
            writePrints(store, prints)
            similarStatus = "Grouping"
            similar = group(images.filter { printOf(it).grid.length == GRID * GRID * 6 }, ::printOf)
            similarStatus = ""
        }
    }

    private const val GRID = 4

    private fun group(images: List<PhotoItem>, printOf: (PhotoItem) -> Print): List<List<String>> {
        val hashes = LongArray(images.size) { printOf(images[it]).hash }
        val colours = Array(images.size) { i ->
            val text = printOf(images[i]).grid
            IntArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16) }
        }
        val used = BooleanArray(images.size)
        val result = mutableListOf<List<String>>()
        for (i in images.indices) {
            if (used[i]) continue
            val members = mutableListOf(images[i].id)
            for (j in i + 1 until images.size) {
                if (used[j] || java.lang.Long.bitCount(hashes[i] xor hashes[j]) > 8) continue
                var difference = 0
                for (k in colours[i].indices) difference += abs(colours[i][k] - colours[j][k])
                // flat pictures share a shape hash, so the colours must agree too
                if (difference / colours[i].size > 14) continue
                used[j] = true
                members.add(images[j].id)
            }
            if (members.size > 1) result.add(members)
        }
        return result
    }

    private fun sha(file: File): String = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")

    /** A 64-bit brightness-step hash plus a 4x4 colour grid. */
    private fun fingerprint(path: String, print: Print) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 64) sample *= 2
            val decoded = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
            val degrees = runCatching { ExifInterface(path).rotationDegrees }.getOrDefault(0)
            val upright = if (degrees == 0) decoded else
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
            val small = Bitmap.createScaledBitmap(upright, 9, 8, true)
            var hash = 0L
            var bit = 0
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    if (luma(small.getPixel(x, y)) > luma(small.getPixel(x + 1, y))) hash = hash or (1L shl bit)
                    bit++
                }
            }
            val colours = Bitmap.createScaledBitmap(upright, GRID, GRID, true)
            val text = StringBuilder()
            for (y in 0 until GRID) {
                for (x in 0 until GRID) text.append("%06x".format(colours.getPixel(x, y) and 0xFFFFFF))
            }
            print.hash = hash
            print.grid = text.toString()
        }
    }

    private fun luma(colour: Int): Int =
        ((colour shr 16 and 255) * 30 + (colour shr 8 and 255) * 59 + (colour and 255) * 11) / 100

    private fun readPrints(file: File): HashMap<String, Print> {
        val result = HashMap<String, Print>()
        runCatching {
            file.forEachLine { line ->
                val parts = line.split('\t')
                if (parts.size == 6) {
                    result[parts[0]] = Print(parts[1].toLong(), parts[2].toLong(), parts[3], parts[4].toLong(), parts[5])
                }
            }
        }
        return result
    }

    private fun writePrints(file: File, prints: Map<String, Print>) {
        runCatching {
            file.bufferedWriter().use { out ->
                prints.forEach { (path, p) -> out.write("$path\t${p.size}\t${p.modified}\t${p.sha}\t${p.hash}\t${p.grid}\n") }
            }
        }
    }
}
