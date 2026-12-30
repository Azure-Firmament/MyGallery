package com.mygallery.offline.data

import android.content.Context
import android.media.MediaScannerConnection
import android.os.StatFs
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** One original and the date it was taken, as the gallery knows it. */
class BackupItem(val path: String, val takenMillis: Long)

/** One folder inside the archive, the album it mirrors and that album's items. */
class BackupFolder(val name: String, val albumId: String, val albumFolders: List<String>, val items: List<BackupItem>)

/** [name] is the original file name; null in back-ups made before names were kept. */
class BackupEntry(val entry: String, val folder: String, val modified: Long, val taken: Long, val name: String? = null)

/** What an opened archive holds. */
class BackupContents(val folders: List<String>, val items: List<BackupEntry>)

class RestoreResult(val takenDates: Map<String, Long>, val count: Int)

/**
 * Writes an AES-256, uncompressed zip (.mzs) and remembers which original went into which entry.
 * manifest.json: {"format":1,"folders":[names],"items":[{"entry","folder","name","modified","taken"}]}
 * The manifest is encrypted like the items, so original names need the password.
 */
object BackupArchive {
    const val EXTENSION = ".mzs"
    private const val MANIFEST = "manifest.json"
    internal const val KEY_ALIAS = "mygallery_backup"

    /** Null when the name can be used for a file or a folder. */
    fun nameProblem(name: String, allowDot: Boolean = false): String? {
        val value = name.trim()
        return when {
            value.isEmpty() -> "Enter a name"
            !allowDot && value.startsWith(".") -> "A name can't start with a dot"
            value.any { it in "/\\:*?\"<>|" || it.code < 32 } -> "A name can't contain / \\ : * ? \" < > |"
            value.equals(MANIFEST, true) -> "That name is reserved"
            value.toByteArray().size > 200 -> "That name is too long"
            else -> null
        }
    }

    /** Creates the archive in [directory]. An unfinished file is removed on failure or cancel. */
    fun create(
        context: Context,
        directory: File,
        fileName: String,
        password: String,
        folders: List<BackupFolder>,
        checkCancelled: () -> Unit,
        onProgress: (Int, Int) -> Unit,
    ): File {
        val target = File(directory, fileName.trim() + EXTENSION)
        if (target.exists()) throw IOException("A file with this name already exists here")
        val total = folders.sumOf { it.items.size }
        val bytes = folders.sumOf { folder -> folder.items.sumOf { File(it.path).length() } }
        if (StatFs(directory.path).availableBytes < bytes + 1_048_576L) throw IOException("Not enough free space")
        val partial = File.createTempFile(".backup", ".part", directory)
        val random = SecureRandom()
        val used = HashSet<String>()
        val manifest = JSONArray()
        val records = JSONArray()
        var done = 0
        try {
            ZipOutputStream(partial.outputStream().buffered(), password.toCharArray()).use { zip ->
                val buffer = ByteArray(1 shl 16)
                folders.forEach { folder ->
                    val entries = JSONArray()
                    folder.items.forEach { item ->
                        checkCancelled()
                        val source = File(item.path)
                        val size = source.length()
                        val modified = source.lastModified()
                        val extension = source.extension.lowercase(Locale.ROOT)
                        var token: String
                        do { token = (1..16).joinToString("") { random.nextInt(10).toString() } } while (!used.add(token))
                        val entry = folder.name.trim() + "/" + token + if (extension.isEmpty()) "" else ".$extension"
                        zip.putNextEntry(parameters(entry, size, modified))
                        source.inputStream().use { input ->
                            while (true) {
                                checkCancelled()
                                val read = input.read(buffer)
                                if (read < 0) break
                                zip.write(buffer, 0, read)
                            }
                        }
                        zip.closeEntry()
                        manifest.put(JSONObject().put("entry", entry).put("folder", folder.name.trim()).put("name", source.name).put("modified", modified).put("taken", item.takenMillis))
                        entries.put(JSONObject().put("path", item.path).put("entry", entry).put("name", source.name).put("size", size).put("modified", modified).put("taken", item.takenMillis))
                        onProgress(++done, total)
                    }
                    records.put(
                        JSONObject().put("name", folder.name.trim()).put("albumId", folder.albumId)
                            .put("albumFolders", JSONArray(folder.albumFolders)).put("items", entries),
                    )
                }
                val json = JSONObject().put("format", 1)
                    .put("folders", JSONArray(folders.map { it.name.trim() }))
                    .put("items", manifest).toString().toByteArray()
                zip.putNextEntry(parameters(MANIFEST, json.size.toLong(), System.currentTimeMillis()))
                zip.write(json)
                zip.closeEntry()
            }
            checkCancelled()
            if (target.exists() || !partial.renameTo(target)) throw IOException("Could not save the back-up file")
        } finally {
            partial.delete()
        }
        remember(context, target, password, records)
        return target
    }

    /** Reads the manifest. Throws with a message fit to show, including for a wrong password. */
    fun open(file: File, password: String): BackupContents = try {
        ZipFile(file, password.toCharArray()).use { zip ->
            val header = zip.getFileHeader(MANIFEST) ?: throw IOException("This isn't a Azure Gallery back-up")
            val json = JSONObject(zip.getInputStream(header).use { String(it.readBytes()) })
            val names = json.getJSONArray("folders")
            val folders = List(names.length()) { names.getString(it) }
            val array = json.getJSONArray("items")
            val items = List(array.length()) {
                val item = array.getJSONObject(it)
                BackupEntry(item.getString("entry"), item.getString("folder"), item.getLong("modified"), item.getLong("taken"), item.optString("name").ifEmpty { null })
            }
            // never let a doctored archive write outside the chosen folder
            val safe = folders.all { nameProblem(it) == null } && items.all { item ->
                item.folder in folders && item.entry.startsWith(item.folder + "/") &&
                    nameProblem(item.entry.removePrefix(item.folder + "/")) == null
            }
            if (!safe) throw IOException("This back-up is damaged")
            BackupContents(folders, items)
        }
    } catch (failure: ZipException) {
        throw IOException(if (failure.type == ZipException.Type.WRONG_PASSWORD) "Wrong password" else "Couldn't read this file")
    }

    /** Extracts into new folders under [parent] and links them to [file]. Nothing is left behind on failure. */
    fun restore(
        context: Context,
        file: File,
        password: String,
        contents: BackupContents,
        names: List<String>,
        parent: File,
        checkCancelled: () -> Unit,
        onProgress: (Int, Int) -> Unit,
    ): RestoreResult {
        val targets = contents.folders.indices.associate { contents.folders[it] to File(parent, names[it].trim()) }
        targets.values.firstOrNull { it.exists() }?.let { throw IOException("“${it.name}” already exists here") }
        val created = ArrayList<File>()
        val restored = ArrayList<Pair<BackupEntry, File>>()
        var complete = false
        try {
            ZipFile(file, password.toCharArray()).use { zip ->
                // copies deleted by hand are still listed in the manifest: skip them
                val items = contents.items.filter { zip.getFileHeader(it.entry) != null }
                val headers = items.map { zip.getFileHeader(it.entry) }
                if (StatFs(parent.path).availableBytes < headers.sumOf { it.uncompressedSize } + 1_048_576L) throw IOException("Not enough free space")
                targets.values.forEach { if (it.mkdir()) created.add(it) else throw IOException("Couldn't create “${it.name}”") }
                val buffer = ByteArray(1 shl 16)
                items.forEachIndexed { index, item ->
                    checkCancelled()
                    val output = freeFile(targets.getValue(item.folder), originalName(item))
                    zip.getInputStream(headers[index]).use { input ->
                        output.outputStream().use { out ->
                            while (true) {
                                checkCancelled()
                                val read = input.read(buffer)
                                if (read < 0) break
                                out.write(buffer, 0, read)
                            }
                        }
                    }
                    output.setLastModified(item.modified)
                    restored.add(item to output)
                    onProgress(index + 1, items.size)
                }
            }
            complete = true
        } finally {
            if (!complete) created.forEach { it.deleteRecursively() }
        }
        val dates = restored.filter { (item, output) -> item.taken != item.modified && !holdsDate(output, item.taken) }
            .associate { (item, output) -> output.absolutePath to item.taken }
        if (dates.isNotEmpty()) MetaDateStore.setAll(context, dates)
        val records = JSONArray()
        contents.folders.forEach { folder ->
            val target = targets.getValue(folder)
            val entries = JSONArray()
            restored.filter { it.first.folder == folder }.forEach { (item, output) ->
                entries.put(
                    JSONObject().put("path", output.absolutePath).put("entry", item.entry).put("name", output.name).put("size", output.length())
                        .put("modified", output.lastModified()).put("taken", item.taken),
                )
            }
            records.put(
                JSONObject().put("name", folder).put("albumId", target.absolutePath)
                    .put("albumFolders", JSONArray(listOf(target.absolutePath))).put("items", entries),
            )
        }
        remember(context, file, password, records)
        MediaScannerConnection.scanFile(context, restored.map { it.second.absolutePath }.toTypedArray(), null, null)
        return RestoreResult(dates, restored.size)
    }

    /** The stored original name made safe for a file, or the random one when there is none. */
    private fun originalName(item: BackupEntry): String {
        val clean = item.name.orEmpty().map { if (it in "/\\:*?\"<>|" || it.code < 32) '_' else it }.joinToString("")
        return if (clean.isBlank() || clean == "." || clean == "..") item.entry.substringAfterLast('/') else clean
    }

    /** [name] in [directory], numbered " (1)" and so on when it is already taken. */
    private fun freeFile(directory: File, name: String): File {
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val extension = if (dot > 0) name.substring(dot) else ""
        var target = File(directory, name)
        var copy = 1
        while (target.exists()) target = File(directory, "$stem (${copy++})$extension")
        return target
    }

    /** True when a JPEG already carries this taken date, so it needn't be rewritten. */
    internal fun holdsDate(file: File, millis: Long): Boolean {
        if (file.extension.lowercase(Locale.ROOT) !in setOf("jpg", "jpeg", "png", "webp")) return false
        val wanted = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(millis))
        return runCatching {
            androidx.exifinterface.media.ExifInterface(file.path)
                .getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL) == wanted
        }.getOrDefault(false)
    }

    internal fun parameters(name: String, size: Long, modified: Long) = ZipParameters().apply {
        fileNameInZip = name
        entrySize = size
        lastModifiedFileTime = modified
        compressionMethod = CompressionMethod.STORE
        isEncryptFiles = true
        encryptionMethod = EncryptionMethod.AES
        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
    }

    /** The app's own list of back-ups, used later for restore and sync. */
    private fun remember(context: Context, file: File, password: String, folders: JSONArray): Unit = synchronized(BackupSync.storeLock) {
        val store = AtomicFile(File(context.filesDir, "backups.json"))
        val old = if (store.baseFile.exists()) runCatching { JSONArray(String(store.readFully())) }.getOrNull() else null
        val all = JSONArray()
        if (old != null) for (i in 0 until old.length()) {
            val record = old.getJSONObject(i)
            if (record.optString("file") != file.absolutePath) all.put(record)
        }
        all.put(JSONObject().put("file", file.absolutePath).put("password", seal(password)).put("folders", folders))
        val stream = store.startWrite()
        try {
            stream.write(all.toString().toByteArray())
            store.finishWrite(stream)
        } catch (failure: IOException) {
            store.failWrite(stream)
            throw failure
        }
    }

    /** The password, encrypted with a key that never leaves the Android Keystore. */
    internal fun seal(password: String): String {
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val key = keys.getKey(KEY_ALIAS, null) as? SecretKey ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(
                    KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .build(),
                )
                generateKey()
            }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(password.toByteArray()), Base64.NO_WRAP)
    }
}
