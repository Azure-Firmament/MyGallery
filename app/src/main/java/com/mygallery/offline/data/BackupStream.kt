package com.mygallery.offline.data

import android.content.Context
import android.media.MediaDataSource
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.system.Os
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** One item still inside the archive. [salt] starts the encrypted record, [start] its data. */
class StreamItem(
    val id: Int, val entry: String, val folder: String, val taken: Long,
    val start: Long, val length: Long, val salt: ByteArray, val check: ByteArray,
) {
    val extension: String = entry.substringAfterLast('.', "")
    val isVideo: Boolean get() = MediaTypes.isVideo(extension)
    val isAnimated: Boolean get() = MediaTypes.isAnimated(extension)
}

/**
 * Reads a .mzs in place: any part of any item is decrypted in memory, nothing is written out.
 * The entries are stored uncompressed with WinZip AES-256 (counter mode, little-endian from 1).
 */
class StreamBackup private constructor(
    val folders: List<String>, val items: List<StreamItem>,
    private val raf: RandomAccessFile, private val password: ByteArray,
) : Closeable {
    private val keys = ConcurrentHashMap<Int, SecretKeySpec>()

    private fun key(item: StreamItem): SecretKeySpec = keys[item.id] ?: run {
        val derived = derive(password, item.salt, 66)
        if (derived[64] != item.check[0] || derived[65] != item.check[1]) throw IOException("Wrong password")
        SecretKeySpec(derived, 0, 32, "AES").also { keys[item.id] = it }
    }

    fun read(item: StreamItem, position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
        if (position >= item.length) return -1
        val count = minOf(size.toLong(), item.length - position).toInt()
        val data = ByteArray(count)
        synchronized(raf) {
            raf.seek(item.start + position)
            raf.readFully(data)
        }
        val first = position / 16
        val skip = (position % 16).toInt()
        val counters = ByteArray((skip + count + 15) / 16 * 16)
        for (block in 0 until counters.size / 16) {
            var value = first + block + 1
            for (i in 0 until 8) {
                counters[block * 16 + i] = value.toByte()
                value = value shr 8
            }
        }
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(item))
        val stream = cipher.doFinal(counters)
        for (i in 0 until count) buffer[offset + i] = (data[i].toInt() xor stream[skip + i].toInt()).toByte()
        return count
    }

    fun bytes(item: StreamItem): ByteArray {
        if (item.length > 200_000_000L) throw IOException("Too large to show")
        val result = ByteArray(item.length.toInt())
        var done = 0
        while (done < result.size) {
            val read = read(item, done.toLong(), result, done, minOf(1 shl 16, result.size - done))
            if (read <= 0) throw IOException("Couldn't read this item")
            done += read
        }
        return result
    }

    /** For the video player, which jumps about in the file. */
    fun source(item: StreamItem): MediaDataSource = object : MediaDataSource() {
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int =
            runCatching { this@StreamBackup.read(item, position, buffer, offset, size) }.getOrDefault(-1)

        override fun getSize(): Long = item.length

        override fun close() {}
    }

    override fun close() {
        runCatching { raf.close() }
    }

    companion object {
        /** Throws with a message fit to show, including for a wrong password. */
        fun open(file: File, password: String): StreamBackup {
            val contents = BackupArchive.open(file, password)
            val headers = ZipFile(file).use { zip -> zip.fileHeaders.associateBy { it.fileName } }
            val raf = RandomAccessFile(file, "r")
            try {
                val items = ArrayList<StreamItem>()
                contents.items.forEach { listed ->
                    // copies removed by hand are still in the manifest
                    val header = headers[listed.entry] ?: return@forEach
                    val aes = header.aesExtraDataRecord ?: return@forEach
                    if (aes.aesKeyStrength != AesKeyStrength.KEY_STRENGTH_256 || aes.compressionMethod != CompressionMethod.STORE) return@forEach
                    val local = ByteArray(30)
                    raf.seek(header.offsetLocalHeader)
                    raf.readFully(local)
                    fun short(at: Int) = (local[at].toInt() and 255) or ((local[at + 1].toInt() and 255) shl 8)
                    val begin = header.offsetLocalHeader + 30 + short(26) + short(28)
                    val salt = ByteArray(16)
                    val check = ByteArray(2)
                    raf.seek(begin)
                    raf.readFully(salt)
                    raf.readFully(check)
                    // salt 16 and check 2 before the data, authentication code 10 after it
                    items.add(StreamItem(items.size, listed.entry, listed.folder, listed.taken, begin + 18, header.compressedSize - 28, salt, check))
                }
                return StreamBackup(contents.folders, items.sortedByDescending { it.taken }, raf, password.toByteArray(Charsets.UTF_8))
            } catch (failure: Exception) {
                raf.close()
                throw failure
            }
        }

        // PBKDF2-HMAC-SHA1 with 1000 rounds, as the zip AES format asks
        private fun derive(password: ByteArray, salt: ByteArray, length: Int): ByteArray {
            val mac = Mac.getInstance("HmacSHA1")
            mac.init(SecretKeySpec(password, "HmacSHA1"))
            val out = ByteArray(length)
            var done = 0
            var block = 1
            while (done < length) {
                mac.update(salt)
                mac.update(byteArrayOf((block ushr 24).toByte(), (block ushr 16).toByte(), (block ushr 8).toByte(), block.toByte()))
                var u = mac.doFinal()
                val t = u.copyOf()
                repeat(999) {
                    u = mac.doFinal(u)
                    for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
                }
                val count = minOf(t.size, length - done)
                System.arraycopy(t, 0, out, done, count)
                done += count
                block++
            }
            return out
        }
    }
}

/** What is already known about an opened back-up file. */
/** [folders] pairs each folder of the back-up with where it is on this phone, or null when it isn't. */
class BackupLinkInfo(val albumDir: String?, val password: String?, val folders: List<Pair<String, String?>>)

object BackupLink {
    fun displayName(context: Context, uri: Uri): String {
        val asked = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
        return asked ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
    }

    /** The real file behind what the file manager handed over, or null. */
    fun resolve(context: Context, uri: Uri): File? {
        fun usable(path: String?): File? = path?.let { File(it) }?.takeIf { it.isFile && it.canRead() }
        if (uri.scheme == "file") return usable(uri.path)
        val linked = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { Os.readlink("/proc/self/fd/${it.fd}") }
        }.getOrNull()?.replace(Regex("^/mnt/user/\\d+/emulated/"), "/storage/emulated/")
        usable(linked)?.let { return it }
        val column = runCatching {
            context.contentResolver.query(uri, arrayOf("_data"), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        usable(column)?.let { return it }
        if (uri.authority == "com.android.externalstorage.documents") {
            val id = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull().orEmpty()
            val root = if (id.startsWith("primary:")) Environment.getExternalStorageDirectory() else File("/storage/" + id.substringBefore(':'))
            usable(File(root, id.substringAfter(':')).path)?.let { return it }
        }
        val path = uri.path.orEmpty()
        val at = path.indexOf("/storage/")
        return if (at >= 0) usable(path.substring(at)) else null
    }

    private fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

    /** Finds this file's record, by path or by the random item names inside it, and its original album. */
    fun find(context: Context, file: File): BackupLinkInfo? = runCatching {
        val all = BackupSync.records(context)
        val records = List(all.length()) { all.getJSONObject(it) }
        var record = records.firstOrNull { it.getString("file") == file.absolutePath }
        if (record == null) {
            val names = ZipFile(file).use { zip -> zip.fileHeaders.map { it.fileName }.toSet() }
            record = records.firstOrNull { candidate ->
                candidate.getJSONArray("folders").objects().any { folder -> folder.getJSONArray("items").objects().any { it.getString("entry") in names } }
            }
        }
        val found = record ?: return@runCatching null
        var recorded = found.getString("file")
        // renamed or moved: the record follows the file
        if (recorded != file.absolutePath && !File(recorded).exists()) {
            synchronized(BackupSync.storeLock) {
                val now = BackupSync.records(context)
                for (i in 0 until now.length()) {
                    val other = now.getJSONObject(i)
                    if (other.getString("file") == recorded) other.put("file", file.absolutePath)
                }
                BackupSync.write(context, now)
            }
            recorded = file.absolutePath
        }
        val folders = found.getJSONArray("folders").objects().map { folder ->
            val dirs = folder.getJSONArray("albumFolders")
            folder.getString("name") to List(dirs.length()) { dirs.getString(it) }.firstOrNull { path ->
                File(path).listFiles()?.any { it.isFile && !it.name.startsWith(".") } == true
            }
        }
        val dir = folders.firstNotNullOfOrNull { it.second }
        BackupLinkInfo(dir, runCatching { BackupSync.password(context, File(recorded)) }.getOrNull(), folders)
    }.getOrNull()
}
