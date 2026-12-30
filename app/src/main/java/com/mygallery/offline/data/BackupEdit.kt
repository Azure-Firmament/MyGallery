package com.mygallery.offline.data

import android.content.Context
import android.os.StatFs
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Locale
import java.io.File
import java.io.IOException

/** Changing a back-up's details and ending its sync. The file itself is never just deleted. */
object BackupEdit {
    /**
     * Saves new names or a new password ([newPassword] empty keeps the old one). A new file is
     * written and checked into place before the old one is removed.
     */
    fun save(
        context: Context,
        file: File,
        newName: String,
        newPassword: String,
        folderNames: List<String>,
        checkCancelled: () -> Unit,
        onProgress: (Int, Int) -> Unit,
    ): Unit = synchronized(BackupSync.syncLock) {
        if (!file.isFile) throw IOException("The file is missing. Sync first to locate it")
        val record = BackupSync.record(context, file)
        val folders = record.getJSONArray("folders")
        val oldNames = List(folders.length()) { folders.getJSONObject(it).getString("name") }
        val names = folderNames.map { it.trim() }
        val target = File(file.parentFile, newName.trim() + BackupArchive.EXTENSION)
        if (target.absolutePath != file.absolutePath && target.exists() && !target.name.equals(file.name, true)) {
            throw IOException("A file with this name already exists here")
        }
        val oldPassword = BackupSync.password(context, file)
        val password = newPassword.ifEmpty { oldPassword }
        val renamed = oldNames.indices.associate { oldNames[it] to names[it] }
        fun moved(entry: String) = renamed.getValue(entry.substringBefore('/')) + "/" + entry.substringAfter('/')
        // original names as written into the new file, by new entry
        val written = HashMap<String, String>()

        if (names == oldNames && password == oldPassword) {
            if (target.absolutePath != file.absolutePath && !file.renameTo(target)) throw IOException("Couldn't rename the file")
        } else {
            val contents = BackupArchive.open(file, oldPassword)
            if (StatFs(file.parent).availableBytes < file.length() + 1_048_576L) throw IOException("Not enough free space")
            val partial = File.createTempFile(".backup", ".part", file.parentFile)
            try {
                ZipFile(file, oldPassword.toCharArray()).use { source ->
                    val items = contents.items.filter { source.getFileHeader(it.entry) != null }
                    ZipOutputStream(partial.outputStream().buffered(), password.toCharArray()).use { zip ->
                        val buffer = ByteArray(1 shl 16)
                        val manifest = JSONArray()
                        items.forEachIndexed { index, item ->
                            checkCancelled()
                            val header = source.getFileHeader(item.entry)
                            zip.putNextEntry(BackupArchive.parameters(moved(item.entry), header.uncompressedSize, item.modified))
                            source.getInputStream(header).use { input ->
                                while (true) {
                                    checkCancelled()
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    zip.write(buffer, 0, read)
                                }
                            }
                            zip.closeEntry()
                            // an older back-up gets its names from this phone's record
                            val name = item.name ?: recordedName(record, item.entry)
                            if (name != null) written[moved(item.entry)] = name
                            manifest.put(
                                JSONObject().put("entry", moved(item.entry)).put("folder", renamed.getValue(item.folder))
                                    .put("modified", item.modified).put("taken", item.taken).put("name", name.orEmpty()),
                            )
                            onProgress(index + 1, items.size)
                        }
                        val json = JSONObject().put("format", 1).put("folders", JSONArray(names)).put("items", manifest).toString().toByteArray()
                        zip.putNextEntry(BackupArchive.parameters("manifest.json", json.size.toLong(), System.currentTimeMillis()))
                        zip.write(json)
                        zip.closeEntry()
                    }
                }
                checkCancelled()
                if (!partial.renameTo(target)) throw IOException("Could not save the back-up file")
                if (target.absolutePath != file.absolutePath && !target.name.equals(file.name, true)) file.delete()
            } finally {
                partial.delete()
            }
        }

        synchronized(BackupSync.storeLock) {
            val all = BackupSync.records(context)
            for (i in 0 until all.length()) {
                val stored = all.getJSONObject(i)
                if (stored.getString("file") != file.absolutePath) continue
                stored.put("file", target.absolutePath)
                if (password != oldPassword) stored.put("password", BackupArchive.seal(password))
                val list = stored.getJSONArray("folders")
                for (f in 0 until list.length()) {
                    val folder = list.getJSONObject(f)
                    folder.put("name", renamed.getValue(folder.getString("name")))
                    val items = folder.getJSONArray("items")
                    for (n in 0 until items.length()) {
                        val item = items.getJSONObject(n)
                        item.put("entry", moved(item.getString("entry")))
                        written[item.getString("entry")]?.let { item.put("name", it) }
                    }
                }
            }
            BackupSync.write(context, all)
        }
    }

    private fun recordedName(record: JSONObject, entry: String): String? {
        val folders = record.getJSONArray("folders")
        for (f in 0 until folders.length()) {
            val items = folders.getJSONObject(f).getJSONArray("items")
            for (n in 0 until items.length()) {
                val item = items.getJSONObject(n)
                if (item.getString("entry") == entry) return File(item.getString("path")).name
            }
        }
        return null
    }

    fun folderNames(context: Context, file: File): List<String> {
        val folders = BackupSync.record(context, file).getJSONArray("folders")
        return List(folders.length()) { folders.getJSONObject(it).getString("name") }
    }

    /**
     * Counts what the albums in [albumDirs] still have to take out of [file], and with [exclude] marks it
     * so the next sync removes it. Items added later are synced as usual. [current] is one list per syncing folder.
     */
    fun albumContents(context: Context, file: File, albumDirs: Set<String>, current: List<List<SyncFile>>, exclude: Boolean): Int =
        synchronized(BackupSync.storeLock) {
            val all = BackupSync.records(context)
            val random = SecureRandom()
            var count = 0
            for (i in 0 until all.length()) {
                val record = all.getJSONObject(i)
                if (record.getString("file") != file.absolutePath) continue
                val folders = record.getJSONArray("folders")
                var live = 0
                for (f in 0 until folders.length()) {
                    val folder = folders.getJSONObject(f)
                    if (folder.optBoolean("stopped")) continue
                    val now = current.getOrNull(live++).orEmpty()
                    val dirs = folder.getJSONArray("albumFolders")
                    if ((0 until dirs.length()).none { dirs.getString(it) in albumDirs }) continue
                    val items = folder.getJSONArray("items")
                    val known = List(items.length()) { items.getJSONObject(it) }
                    val used = HashSet<JSONObject>()
                    now.forEach next@{ present ->
                        val source = File(present.path)
                        if (!source.isFile) return@next
                        // by path first, then as a file that was renamed or moved
                        val item = known.firstOrNull { it !in used && it.getString("path") == present.path }
                            ?: known.firstOrNull {
                                it !in used && !File(it.getString("path")).isFile &&
                                    it.getLong("size") == source.length() && it.getLong("modified") == source.lastModified()
                            }
                        if (item != null) {
                            used.add(item)
                            if (item.optBoolean("excluded")) return@next
                            item.put("path", present.path).put("size", source.length()).put("modified", source.lastModified())
                                .put("excluded", true).put("pending", false)
                            item.remove("dismissed")
                        } else {
                            // not synced yet: remembered as taken out, so the next sync skips it
                            val extension = source.extension.lowercase(Locale.ROOT)
                            val token = (1..16).joinToString("") { random.nextInt(10).toString() }
                            val entry = folder.getString("name") + "/" + token + if (extension.isEmpty()) "" else ".$extension"
                            items.put(
                                JSONObject().put("path", present.path).put("entry", entry).put("size", source.length())
                                    .put("modified", source.lastModified()).put("taken", present.takenMillis).put("excluded", true),
                            )
                        }
                        count++
                    }
                }
            }
            if (exclude) BackupSync.write(context, all)
            count
        }

    /**
     * Ends syncing. With [albumDirs] only the folders mirroring those albums stop, and their
     * copies stay in the file unchanged; without it every folder stops.
     */
    fun stop(context: Context, file: File, albumDirs: Set<String>?): Unit = synchronized(BackupSync.storeLock) {
        val all = BackupSync.records(context)
        for (i in 0 until all.length()) {
            val record = all.getJSONObject(i)
            if (record.getString("file") != file.absolutePath) continue
            val folders = record.getJSONArray("folders")
            for (f in 0 until folders.length()) {
                val folder = folders.getJSONObject(f)
                val dirs = folder.getJSONArray("albumFolders")
                if (albumDirs == null || (0 until dirs.length()).any { dirs.getString(it) in albumDirs }) {
                    folder.put("stopped", true)
                    folder.remove("dismissed")
                }
            }
        }
        BackupSync.write(context, all)
    }
}
