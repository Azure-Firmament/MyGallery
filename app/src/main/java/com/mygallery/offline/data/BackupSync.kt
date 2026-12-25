package com.mygallery.offline.data

import android.content.Context
import android.os.StatFs
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A back-up the app knows about and the album folders each of its folders mirrors. */
class LinkedBackup(val file: File, val folders: List<List<String>>)

/** A file on the device now, for finding renamed folders. */
class PresentFile(val path: String, val size: Long, val modified: Long)

/** An original as the gallery sees it now. [takenMillis] is used for new or changed files. */
class SyncFile(val path: String, val takenMillis: Long)

/** A Bin item: where it came from and where it is now. */
class BinFile(val originalPath: String, val binPath: String)

/** One entry of the file to be written. A null [source] is copied from the old file. */
class SyncEntry(val folder: Int, val entry: String, val source: File?, val path: String, val size: Long, val modified: Long, val taken: Long, val held: Boolean = false)

class SyncPlan(
    val file: File,
    val record: JSONObject,
    val kept: List<SyncEntry>,
    val removed: List<SyncEntry>,
    val added: Int,
    val replaced: Int,
    val needsConfirmation: Boolean,
    val before: String,
)

/** One-way sync, album > back-up. */
object BackupSync {
    /** Guards read-change-write of the list; [syncLock] lets only one file be rewritten at a time. */
    internal val storeLock = Any()
    private val syncLock = Any()

    /** Marks a back-up that needs the user. A finished sync clears it. */
    fun flag(context: Context, file: File) = synchronized(storeLock) {
        val all = records(context)
        all.objects().forEach { if (it.getString("file") == file.absolutePath) it.put("attention", true) }
        write(context, all)
    }

    fun flagged(context: Context): List<LinkedBackup> {
        val marked = records(context).objects().filter { it.optBoolean("attention") }.map { it.getString("file") }.toSet()
        return linked(context).filter { it.file.absolutePath in marked }
    }

    private fun store(context: Context) = AtomicFile(File(context.filesDir, "backups.json"))

    private fun records(context: Context): JSONArray {
        val store = store(context)
        if (!store.baseFile.exists()) return JSONArray()
        return runCatching { JSONArray(String(store.readFully())) }.getOrDefault(JSONArray())
    }

    private fun write(context: Context, all: JSONArray) {
        val store = store(context)
        val stream = store.startWrite()
        try {
            stream.write(all.toString().toByteArray())
            store.finishWrite(stream)
        } catch (failure: IOException) {
            store.failWrite(stream)
            throw failure
        }
    }

    private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
    private fun JSONArray.strings() = List(length()) { getString(it) }

    private fun record(context: Context, file: File): JSONObject =
        records(context).objects().firstOrNull { it.getString("file") == file.absolutePath }
            ?: throw IOException("This back-up is no longer linked")

    fun linked(context: Context): List<LinkedBackup> = records(context).objects().map { record ->
        LinkedBackup(File(record.getString("file")), record.getJSONArray("folders").objects().map { it.getJSONArray("albumFolders").strings() })
    }

    /**
     * Finds folders renamed or moved outside the app: a linked folder that no longer exists is
     * matched to the folder now holding most of its files, by size and modified time.
     */
    fun follow(context: Context, present: List<PresentFile>): Unit = synchronized(storeLock) {
        val all = records(context)
        val byStamp = present.groupBy { it.size to it.modified }
        var changed = false
        all.objects().forEach { record ->
            record.getJSONArray("folders").objects().forEach folder@{ folder ->
                val dirs = folder.getJSONArray("albumFolders").strings()
                if (dirs.any { File(it).isDirectory }) return@folder
                val items = folder.getJSONArray("items").objects()
                val matches = items.map { item -> byStamp[item.getLong("size") to item.getLong("modified")].orEmpty() }
                val best = matches.flatMap { found -> found.mapNotNull { File(it.path).parent }.distinct() }
                    .groupingBy { it }.eachCount().maxByOrNull { it.value } ?: return@folder
                if (best.value * 2 < items.size) return@folder
                items.forEachIndexed { index, item ->
                    matches[index].firstOrNull { File(it.path).parent == best.key }?.let { item.put("path", it.path) }
                }
                folder.put("albumFolders", JSONArray(listOf(best.key)))
                changed = true
            }
        }
        if (changed) write(context, all)
    }

    /** Keeps the links right when an album is renamed in the gallery. */
    fun folderRenamed(context: Context, old: String, new: String): Unit = synchronized(storeLock) {
        fun moved(path: String) = if (path == old || path.startsWith("$old/")) new + path.removePrefix(old) else path
        val all = records(context)
        all.objects().forEach { record ->
            record.getJSONArray("folders").objects().forEach { folder ->
                folder.put("albumFolders", JSONArray(folder.getJSONArray("albumFolders").strings().map { moved(it) }))
                folder.getJSONArray("items").objects().forEach { it.put("path", moved(it.getString("path"))) }
            }
        }
        write(context, all)
    }

    fun password(context: Context, file: File): String {
        val sealed = Base64.decode(record(context, file).getString("password"), Base64.NO_WRAP)
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val key = keys.getKey(BackupArchive.KEY_ALIAS, null) as? SecretKey ?: throw IOException("The saved password is lost")
        val cipher = Cipher.getInstance("${KeyProperties.KEY_ALGORITHM_AES}/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 0, 12))
        return String(cipher.doFinal(sealed, 12, sealed.size - 12))
    }

    /** The user has pointed at the moved file. */
    fun relocate(context: Context, old: File, found: File) {
        val password = password(context, old)
        val entries = BackupArchive.open(found, password).items.map { it.entry }.toSet()
        val wanted = record(context, old).getJSONArray("folders").objects()
            .flatMap { folder -> folder.getJSONArray("items").objects().map { it.getString("entry") } }
        if (wanted.isNotEmpty() && wanted.none { it in entries }) throw IOException("That is a different back-up")
        synchronized(storeLock) {
            val all = records(context).objects().filter { it.getString("file") != found.absolutePath }
            all.forEach { if (it.getString("file") == old.absolutePath) it.put("file", found.absolutePath) }
            write(context, JSONArray(all))
        }
    }

    /**
     * Compares the albums with the record. [current] holds one list per folder of the back-up.
     * With [rebuild] the old file is gone, so every entry is written again from the originals.
     */
    fun plan(
        context: Context,
        file: File,
        current: List<List<SyncFile>>,
        folderDirs: List<List<String>>,
        bin: List<BinFile>,
        overrides: Map<String, Long>,
        rebuild: Boolean,
    ): SyncPlan {
        val record = record(context, file)
        val folders = record.getJSONArray("folders").objects()
        val random = SecureRandom()
        val kept = ArrayList<SyncEntry>()
        val removed = ArrayList<SyncEntry>()
        var added = 0
        var replaced = 0
        var risky = false
        folders.forEachIndexed { index, folder ->
            val name = folder.getString("name")
            val dirs = folderDirs[index].toSet()
            val now = current[index].associateBy { it.path }
            val items = folder.getJSONArray("items").objects()
            val claimed = HashSet<String>()
            var gone = 0
            fun same(path: String, item: JSONObject) =
                File(path).let { it.isFile && it.length() == item.getLong("size") && it.lastModified() == item.getLong("modified") }
            // first claim the originals that are exactly where they were
            val inPlace = items.map { item ->
                val path = item.getString("path")
                (File(path).parent in dirs && same(path, item)).also { if (it) claimed.add(path) }
            }
            items.forEachIndexed { position, item ->
                val path = item.getString("path")
                val entry = item.getString("entry")
                val taken = item.getLong("taken")
                fun keep(source: File?, at: String = path, date: Long = taken, held: Boolean = false) {
                    val from = source ?: if (rebuild) File(at) else null
                    val size = source?.length() ?: item.getLong("size")
                    val modified = source?.lastModified() ?: item.getLong("modified")
                    kept.add(SyncEntry(index, entry, from, at, size, modified, date, held))
                }
                fun update(at: String) {
                    replaced++
                    claimed.add(at)
                    keep(File(at), at, overrides[at] ?: now[at]?.takenMillis ?: File(at).lastModified())
                }
                fun edited(at: String) = overrides[at]?.let { it / 1000 != taken / 1000 } == true
                val binned = bin.firstOrNull { same(it.binPath, item) }
                val moved = if (inPlace[position] || binned != null) null
                else now.keys.firstOrNull { it !in claimed && same(it, item) }
                val binnedEdit = bin.firstOrNull { it.originalPath == path }
                when {
                    inPlace[position] -> if (edited(path)) update(path) else keep(null)
                    binned != null -> if (rebuild) keep(File(binned.binPath)) else keep(null)
                    File(path).isFile && File(path).parent in dirs && path !in claimed -> update(path)
                    moved != null -> {
                        claimed.add(moved)
                        if (edited(moved)) update(moved) else keep(null, moved)
                    }
                    binnedEdit != null && File(binnedEdit.binPath).isFile ->
                        if (rebuild) keep(File(binnedEdit.binPath)) else keep(null)
                    // the user chose to keep this one for good
                    item.optBoolean("held") && !rebuild -> keep(null, held = true)
                    else -> {
                        gone++
                        removed.add(SyncEntry(index, entry, null, path, item.getLong("size"), item.getLong("modified"), taken))
                    }
                }
            }
            now.values.filter { it.path !in claimed && File(it.path).isFile }.forEach { fresh ->
                val source = File(fresh.path)
                val extension = source.extension.lowercase(Locale.ROOT)
                val token = (1..16).joinToString("") { random.nextInt(10).toString() }
                val entry = "$name/$token" + if (extension.isEmpty()) "" else ".$extension"
                kept.add(SyncEntry(index, entry, source, fresh.path, source.length(), source.lastModified(), fresh.takenMillis))
                added++
            }
            // emptied, vanished, or many lost at once
            if (gone > 0 && (gone == items.size || dirs.none { File(it).isDirectory } || (gone >= 5 && gone * 5 > items.size))) risky = true
        }
        return SyncPlan(file, record, kept, removed, added, replaced, risky, record.toString())
    }

    /** Writes the result. Returns false when nothing in the file needed to change. */
    fun apply(context: Context, plan: SyncPlan, keepRemoved: Boolean, checkCancelled: () -> Unit, onProgress: (Int, Int) -> Unit): Boolean = synchronized(syncLock) {
        if (record(context, plan.file).toString() != plan.before) throw IOException("The back-up has just changed. Sync again")
        val old = plan.file.takeIf { it.isFile }
        // a rebuild has no old copy to keep
        val entries = if (keepRemoved && old != null) plan.kept + plan.removed.map {
            SyncEntry(it.folder, it.entry, null, it.path, it.size, it.modified, it.taken, true)
        } else plan.kept
        val changed = old == null || plan.added > 0 || plan.replaced > 0 || (!keepRemoved && plan.removed.isNotEmpty())
        val names = plan.record.getJSONArray("folders").objects().map { it.getString("name") }
        if (changed) {
            val password = password(context, plan.file)
            val directory = plan.file.parentFile ?: throw IOException("Can't save here")
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("The back-up folder can't be created")
            if (StatFs(directory.path).availableBytes < entries.sumOf { it.size } + 1_048_576L) throw IOException("Not enough free space")
            // left behind if the system stopped an earlier run
            directory.listFiles()?.filter {
                it.name.startsWith(".backup") && it.name.endsWith(".part") && System.currentTimeMillis() - it.lastModified() > 3_600_000L
            }?.forEach { it.delete() }
            val partial = File.createTempFile(".backup", ".part", directory)
            val source = old?.let { ZipFile(it, password.toCharArray()) }
            try {
                ZipOutputStream(partial.outputStream().buffered(), password.toCharArray()).use { zip ->
                    val buffer = ByteArray(1 shl 16)
                    val manifest = JSONArray()
                    entries.forEachIndexed { index, item ->
                        checkCancelled()
                        val input = if (item.source != null) item.source.inputStream() else {
                            val from = source ?: throw IOException("The back-up file is missing")
                            from.getInputStream(from.getFileHeader(item.entry) ?: throw IOException("This back-up is damaged"))
                        }
                        zip.putNextEntry(BackupArchive.parameters(item.entry, item.size, item.modified))
                        input.use {
                            while (true) {
                                checkCancelled()
                                val read = it.read(buffer)
                                if (read < 0) break
                                zip.write(buffer, 0, read)
                            }
                        }
                        zip.closeEntry()
                        manifest.put(JSONObject().put("entry", item.entry).put("folder", names[item.folder]).put("modified", item.modified).put("taken", item.taken))
                        onProgress(index + 1, entries.size)
                    }
                    val json = JSONObject().put("format", 1).put("folders", JSONArray(names)).put("items", manifest).toString().toByteArray()
                    zip.putNextEntry(BackupArchive.parameters("manifest.json", json.size.toLong(), System.currentTimeMillis()))
                    zip.write(json)
                    zip.closeEntry()
                }
                checkCancelled()
                if (!partial.renameTo(plan.file)) throw IOException("Could not save the back-up file")
            } finally {
                source?.close()
                partial.delete()
            }
        }
        plan.record.getJSONArray("folders").objects().forEachIndexed { index, folder ->
            val items = JSONArray()
            entries.filter { it.folder == index }.forEach {
                items.put(JSONObject().put("path", it.path).put("entry", it.entry).put("size", it.size).put("modified", it.modified).put("taken", it.taken).put("held", it.held))
            }
            folder.put("items", items)
        }
        plan.record.remove("attention")
        synchronized(storeLock) {
            val all = records(context).objects().map { if (it.getString("file") == plan.file.absolutePath) plan.record else it }
            write(context, JSONArray(all))
        }
        changed
    }
}
