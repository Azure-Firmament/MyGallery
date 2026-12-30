package com.mygallery.offline.data

import android.content.Context
import android.media.MediaScannerConnection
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

/**
 * One item of the record. A null [source] is copied from the old file. [excluded] items are
 * remembered but not stored; [orphan] items no longer have their original in the album.
 */
class SyncEntry(
    val folder: Int, val entry: String, val source: File?, val path: String, val size: Long, val modified: Long,
    val taken: Long, val excluded: Boolean = false, val orphan: Boolean = false, val dismissed: Boolean = false,
)

class SyncPlan(
    val file: File,
    val record: JSONObject,
    val kept: List<SyncEntry>,
    val excluded: List<SyncEntry>,
    /** Taken out of the file by something else. A null source can't be recovered. */
    val lost: List<SyncEntry>,
    val added: Int,
    val replaced: Int,
    val removed: Int,
    val before: String,
    /** Originals that have been deleted since, still held by the file. */
    val deleted: List<SyncEntry>,
    /** Remembered as they are but not written, when only some differences are being resolved. */
    val untouched: List<SyncEntry> = emptyList(),
) {
    val needsConfirmation get() = lost.isNotEmpty() || deleted.isNotEmpty()
}

/** One-way sync, album > back-up. */
object BackupSync {
    /** Guards read-change-write of the list; [syncLock] lets only one file be rewritten at a time. */
    internal val storeLock = Any()
    internal val syncLock = Any()

    /** Marks a back-up that needs the user. A finished sync clears it. */
    fun flag(context: Context, file: File) = synchronized(storeLock) {
        val all = records(context)
        all.objects().forEach { if (it.getString("file") == file.absolutePath) it.put("attention", true) }
        write(context, all)
    }

    fun flagged(context: Context): List<LinkedBackup> {
        val marked = records(context).objects().filter { it.optBoolean("attention") && !it.optBoolean("dismissed") }.map { it.getString("file") }.toSet()
        return linked(context).filter { it.file.absolutePath in marked }
    }

    private fun store(context: Context) = AtomicFile(File(context.filesDir, "backups.json"))

    internal fun records(context: Context): JSONArray {
        val store = store(context)
        if (!store.baseFile.exists()) return JSONArray()
        return runCatching { JSONArray(String(store.readFully())) }.getOrDefault(JSONArray())
    }

    internal fun write(context: Context, all: JSONArray) {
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

    internal fun record(context: Context, file: File): JSONObject =
        records(context).objects().firstOrNull { it.getString("file") == file.absolutePath }
            ?: throw IOException("This back-up is no longer linked")

    fun linked(context: Context): List<LinkedBackup> = records(context).objects().mapNotNull { record ->
        val active = record.getJSONArray("folders").objects().filter { !it.optBoolean("stopped") }
        if (active.isEmpty()) null
        else LinkedBackup(File(record.getString("file")), active.map { it.getJSONArray("albumFolders").strings() })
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
                val items = folder.getJSONArray("items").objects().filter { !it.optBoolean("orphan") }
                if (items.isEmpty()) return@folder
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

    /** Which of [paths] are stored in a back-up, and which have been taken out of one. */
    fun tracked(context: Context, paths: Set<String>): Pair<Boolean, Boolean> {
        val found = records(context).objects()
            .flatMap { record ->
                record.getJSONArray("folders").objects().filter { !it.optBoolean("stopped") }.flatMap { it.getJSONArray("items").objects() }
            }
            .filter { it.getString("path") in paths }
        return found.any { !it.optBoolean("excluded") } to found.any { it.optBoolean("excluded") }
    }

    /** Takes [paths] out of their back-ups, or puts them back, at the next sync. Returns the back-ups touched. */
    fun setExcluded(context: Context, paths: Set<String>, excluded: Boolean): List<LinkedBackup> = synchronized(storeLock) {
        val all = records(context)
        val touched = HashSet<String>()
        all.objects().forEach { record ->
            record.getJSONArray("folders").objects().filter { !it.optBoolean("stopped") }.forEach { folder ->
                folder.getJSONArray("items").objects().forEach { item ->
                    if (item.getString("path") in paths && item.optBoolean("excluded") != excluded) {
                        item.put("excluded", excluded).put("pending", !excluded)
                        item.remove("dismissed")
                        touched.add(record.getString("file"))
                    }
                }
            }
        }
        write(context, all)
        linked(context).filter { it.file.absolutePath in touched }
    }

    /**
     * Compares the albums with the record. Deleting or moving an original never removes its copy:
     * only an edit replaces it. [current] holds one list per folder of the back-up.
     * With [rebuild] the old file is gone, so only items that still have an original can be written.
     */
    fun plan(
        context: Context,
        file: File,
        current: List<List<SyncFile>>,
        folderDirs: List<List<String>>,
        bin: List<BinFile>,
        overrides: Map<String, Long>,
        rebuild: Boolean,
        elsewhere: Set<Pair<Long, Long>>,
    ): SyncPlan {
        val record = record(context, file)
        val folders = record.getJSONArray("folders").objects()
        // the list of names in a zip can be read without the password
        val stored = if (rebuild) emptySet() else ZipFile(file).use { zip -> zip.fileHeaders.map { it.fileName }.toSet() }
        val random = SecureRandom()
        val kept = ArrayList<SyncEntry>()
        val excluded = ArrayList<SyncEntry>()
        val lost = ArrayList<SyncEntry>()
        var added = 0
        var replaced = 0
        var removed = 0
        val deleted = ArrayList<SyncEntry>()
        // [current] has no list for folders whose syncing was stopped
        var live = 0
        folders.forEachIndexed { index, folder ->
            val name = folder.getString("name")
            if (folder.optBoolean("stopped")) {
                folder.getJSONArray("items").objects().forEach { item ->
                    val off = item.optBoolean("excluded")
                    val frozen = SyncEntry(
                        index, item.getString("entry"), null, item.getString("path"), item.getLong("size"),
                        item.getLong("modified"), item.getLong("taken"), off,
                    )
                    if (off) {
                        if (frozen.entry in stored) removed++
                        excluded.add(frozen)
                    } else if (frozen.entry in stored) kept.add(frozen)
                }
                return@forEachIndexed
            }
            val dirs = folderDirs[live].toSet()
            val now = current[live].associateBy { it.path }
            live++
            val items = folder.getJSONArray("items").objects()
            val claimed = HashSet<String>()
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
                val binned = bin.firstOrNull { same(it.binPath, item) }
                val moved = if (inPlace[position] || binned != null) null
                else now.keys.firstOrNull { it !in claimed && same(it, item) }
                // a different file under a deleted original's name is not an edit of it
                val changed = !inPlace[position] && binned == null && moved == null && !item.optBoolean("orphan") &&
                    File(path).isFile && File(path).parent in dirs && path !in claimed
                val binnedEdit = bin.firstOrNull { it.originalPath == path && File(it.binPath).isFile }
                val at = if (inPlace[position] || changed) path else moved ?: path
                val original = when {
                    inPlace[position] || changed || moved != null -> File(at)
                    binned != null -> File(binned.binPath)
                    binnedEdit != null && !item.optBoolean("orphan") -> File(binnedEdit.binPath)
                    else -> null
                }
                if (original != null) claimed.add(at)
                val edited = inPlace[position] || moved != null
                val redated = edited && overrides[at]?.let { it / 1000 != taken / 1000 } == true
                val newer = changed || redated
                val date = if (newer) overrides[at] ?: now[at]?.takenMillis ?: File(at).lastModified() else taken
                val size = if (newer) File(at).length() else item.getLong("size")
                val modified = if (newer) File(at).lastModified() else item.getLong("modified")
                fun entryFor(source: File?, isExcluded: Boolean = false) =
                    SyncEntry(
                        index, entry, source, at, size, modified, date, isExcluded, original == null,
                        (original == null || isExcluded) && item.optBoolean("dismissed"),
                    )
                when {
                    item.optBoolean("excluded") -> {
                        if (entry in stored) removed++
                        if (original != null) excluded.add(entryFor(null, true))
                    }
                    item.optBoolean("pending") -> if (original != null) {
                        added++
                        kept.add(entryFor(original))
                    }
                    // nothing left to write it from: the original is gone and so is the old file
                    rebuild -> if (original != null) kept.add(entryFor(original))
                    entry !in stored -> lost.add(entryFor(original))
                    newer -> {
                        replaced++
                        kept.add(entryFor(File(at)))
                    }
                    else -> {
                        val held = entryFor(null)
                        kept.add(held)
                        // moved to another album is not deleted
                        if (held.orphan && !held.dismissed && (held.size to held.modified) !in elsewhere) deleted.add(held)
                    }
                }
                Unit
            }
            now.values.filter { it.path !in claimed && File(it.path).isFile }.forEach { fresh ->
                val source = File(fresh.path)
                val extension = source.extension.lowercase(Locale.ROOT)
                val token = (1..16).joinToString("") { random.nextInt(10).toString() }
                val entry = "$name/$token" + if (extension.isEmpty()) "" else ".$extension"
                kept.add(SyncEntry(index, entry, source, fresh.path, source.length(), source.lastModified(), fresh.takenMillis))
                added++
            }
        }
        return SyncPlan(file, record, kept, excluded, lost, added, replaced, removed, record.toString(), deleted)
    }

    /** Writes the result. Returns false when nothing in the file needed to change. */
    fun apply(context: Context, plan: SyncPlan, recover: Boolean, originals: Boolean?, checkCancelled: () -> Unit, onProgress: (Int, Int) -> Unit): Boolean = synchronized(syncLock) {
        if (record(context, plan.file).toString() != plan.before) throw IOException("The back-up has just changed. Sync again")
        val old = plan.file.takeIf { it.isFile }
        // a rebuild has no old copy to keep
        val recoverable = plan.lost.filter { it.source != null }
        val entries = if (recover) plan.kept + recoverable else plan.kept
        // lost items left out are not added back by later syncs
        val excluded = if (recover) plan.excluded else plan.excluded + recoverable.map {
            SyncEntry(it.folder, it.entry, null, it.path, it.size, it.modified, it.taken, true)
        }
        // the original names the file holds now; back-ups made before names were kept have none
        val held = HashMap<String, String>()
        plan.record.getJSONArray("folders").objects().forEach { folder ->
            folder.getJSONArray("items").objects().forEach { item ->
                val name = item.optString("name")
                if (name.isNotEmpty()) held[item.getString("entry")] = name
            }
        }
        // a missing or outdated name is a reason to rewrite too
        val changed = old == null || plan.added > 0 || plan.replaced > 0 || plan.removed > 0 || plan.lost.isNotEmpty() ||
            entries.any { held[it.entry] != File(it.path).name }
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
                        manifest.put(JSONObject().put("entry", item.entry).put("folder", names[item.folder]).put("name", File(item.path).name).put("modified", item.modified).put("taken", item.taken))
                        onProgress(index + 1, entries.size)
                    }
                    val json = JSONObject().put("format", 1).put("folders", JSONArray(names)).put("items", manifest).toString().toByteArray()
                    zip.putNextEntry(BackupArchive.parameters("manifest.json", json.size.toLong(), System.currentTimeMillis()))
                    zip.write(json)
                    zip.closeEntry()
                }
                checkCancelled()
                if (!partial.renameTo(plan.file)) throw IOException("Could not save the back-up file")
                entries.forEach { held[it.entry] = File(it.path).name }
            } finally {
                source?.close()
                partial.delete()
            }
        }
        // true brings deleted originals back, false stops asking about them, null asks again later
        val restored = HashMap<String, SyncEntry>()
        if (originals == true && plan.deleted.isNotEmpty()) recoverOriginals(context, plan, restored, checkCancelled)
        val asked = if (originals == false) plan.deleted.map { it.entry }.toSet() else emptySet()
        val written = (entries + excluded + plan.untouched).map {
            restored[it.entry] ?: if (it.entry !in asked) it else SyncEntry(
                it.folder, it.entry, null, it.path, it.size, it.modified, it.taken, it.excluded, it.orphan, true,
            )
        }
        plan.record.getJSONArray("folders").objects().forEachIndexed { index, folder ->
            val items = JSONArray()
            written.filter { it.folder == index }.forEach {
                items.put(
                    JSONObject().put("path", it.path).put("entry", it.entry).put("size", it.size).put("modified", it.modified)
                        .put("taken", it.taken).put("excluded", it.excluded).put("orphan", it.orphan).put("dismissed", it.dismissed).put("name", held[it.entry].orEmpty()),
                )
            }
            folder.put("items", items)
        }
        plan.record.remove("attention")
        synchronized(storeLock) {
            val all = records(context).objects().map { if (it.getString("file") == plan.file.absolutePath) plan.record else it }
            write(context, JSONArray(all))
        }
        changed || restored.isNotEmpty()
    }

    /** Extracts deleted originals to where they were, never over another file. */
    private fun recoverOriginals(context: Context, plan: SyncPlan, restored: HashMap<String, SyncEntry>, checkCancelled: () -> Unit) {
        val targets = ArrayList<Pair<SyncEntry, File>>()
        ZipFile(plan.file, password(context, plan.file).toCharArray()).use { zip ->
            plan.deleted.forEach { item ->
                checkCancelled()
                val header = zip.getFileHeader(item.entry) ?: return@forEach
                val wanted = File(item.path)
                val directory = wanted.parentFile ?: return@forEach
                if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Couldn't recreate ${directory.name}")
                var target = wanted
                var copy = 1
                while (target.exists()) {
                    target = File(directory, "${wanted.nameWithoutExtension} (${copy++}).${wanted.extension}")
                }
                var complete = false
                try {
                    zip.getInputStream(header).use { input -> target.outputStream().use { input.copyTo(it) } }
                    complete = true
                } finally {
                    if (!complete) target.delete()
                }
                target.setLastModified(item.modified)
                targets.add(item to target)
            }
        }
        val dates = targets.filter { (item, file) -> item.taken != item.modified && !BackupArchive.holdsDate(file, item.taken) }
            .associate { (item, file) -> file.absolutePath to item.taken }
        if (dates.isNotEmpty()) MetaDateStore.setAll(context, dates)
        targets.forEach { (item, file) ->
            restored[item.entry] = SyncEntry(item.folder, item.entry, null, file.absolutePath, file.length(), file.lastModified(), item.taken)
        }
        MediaScannerConnection.scanFile(context, targets.map { it.second.absolutePath }.toTypedArray(), null, null)
    }
}
