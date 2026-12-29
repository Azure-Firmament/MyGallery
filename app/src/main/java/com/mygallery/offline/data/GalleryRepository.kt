package com.mygallery.offline.data

import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.Locale
import java.util.UUID

/** A photo discovered on device storage. Dates are epoch milliseconds. */
data class PhotoItem(
    /** Stable path-derived identifier for library photos; Bin IDs use the `trash:` prefix. */
    val id: String,
    val path: String,
    /** Filename without its extension. */
    val displayName: String,
    /** The containing folder's name (not a globally unique album identifier). */
    val album: String,
    val albumPath: String,
    val dateTakenMillis: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val modifiedAtMillis: Long,
    val isTrashed: Boolean = false,
    /** Present for Bin entries. */
    val originalPath: String? = null,
    val trashedAtMillis: Long? = null,
    val extension: String = File(path).extension,
    /** EXIF taken date; -1 when the file has none, 0 when it has not been read yet. */
    val metaDateMillis: Long = 0L,
)

/** A folder-backed album; [path] is the unique identity, even for duplicate folder names. */
data class AlbumInfo(
    val name: String,
    val path: String,
    val photoCount: Int,
    val newestPhotoDateMillis: Long?,
    val coverPhoto: PhotoItem?,
)

data class SkippedFolder(val path: String, val reason: String)

enum class StorageAccess { ALL_FILES, MEDIA_STORE, NONE }

/**
 * Offline storage repository. Every public operation that touches storage is dispatched to IO.
 * Full recursive scanning and arbitrary file mutation require MANAGE_EXTERNAL_STORAGE to have
 * been declared by the app and granted in system settings. Without it, reads use MediaStore plus
 * the appropriate image-read permission; arbitrary move/copy/rename/trash operations fail closed.
 *
 * Bin metadata is persisted as a small JSON index in app-private files; Bin image bytes are kept
 * under filesDir/gallery-bin. Call [purgeExpiredBin] from a daily WorkManager job and at startup.
 * This class deliberately does not request permissions, schedule work, or register observers;
 * those are UI/application lifecycle responsibilities.
 */
class GalleryRepository(private val context: Context) {
    private val appContext = context.applicationContext
    private val resolver: ContentResolver = appContext.contentResolver
    private val mutex = Mutex()
    private val binDirectory = File(appContext.filesDir, "gallery-bin")
    private val binIndex = File(binDirectory, "index.json")
    @Volatile private var knownByPath: Map<String, PhotoItem>? = null
    @Volatile private var lastSaved: List<PhotoItem>? = null

    private fun known(): Map<String, PhotoItem> =
        knownByPath ?: PhotoListCache.load(appContext).associateBy { it.path }.also { knownByPath = it }

    /** The previous scan from disk, minus anything that no longer exists. Used to fill the grid instantly. */
    suspend fun cachedPhotos(): List<PhotoItem> = withContext(Dispatchers.IO) {
        PhotoListCache.load(appContext).filter { File(it.path).exists() && !isInSkippedDirectory(File(it.path)) }.sortedByDescending { it.dateTakenMillis }
    }

    /** Returns the strongest currently granted image/storage access mode. */
    fun storageAccess(): StorageAccess = when {
        hasAllFilesAccess() -> StorageAccess.ALL_FILES
        hasImageReadPermission() -> StorageAccess.MEDIA_STORE
        else -> StorageAccess.NONE
    }

    /** True on Android 11+ only when the special all-files setting is granted. */
    fun hasAllFilesAccess(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        Environment.isExternalStorageManager()

    /** Scan non-trashed images recursively when possible, otherwise query MediaStore images. */
    suspend fun scanPhotos(): List<PhotoItem> = withContext(Dispatchers.IO) {
        when (storageAccess()) {
            StorageAccess.ALL_FILES -> scanFilesystem()
            StorageAccess.MEDIA_STORE -> scanMediaStore()
            StorageAccess.NONE -> throw SecurityException(
                "Grant All files access or image-reading permission before scanning photos."
            )
        }.sortedByDescending { it.dateTakenMillis }.also { list ->
            knownByPath = list.associateBy { it.path }
            if (list != lastSaved) {
                lastSaved = list
                PhotoListCache.save(appContext, list)
            }
        }
    }

    /** Return one row per distinct folder containing images, sorted alphabetically. */
    suspend fun scanAlbums(): List<AlbumInfo> = withContext(Dispatchers.IO) {
        scanPhotos().groupBy { canonicalPath(it.albumPath) }
            .map { (path, photos) ->
                val ordered = photos.sortedByDescending { it.dateTakenMillis }
                AlbumInfo(
                    name = File(path).name.ifEmpty { path },
                    path = path,
                    photoCount = photos.size,
                    newestPhotoDateMillis = ordered.firstOrNull()?.dateTakenMillis,
                    coverPhoto = ordered.firstOrNull(),
                )
            }
            .sortedBy { it.name.lowercase(Locale.ROOT) + "\u0000" + it.path.lowercase(Locale.ROOT) }
    }

    /** Query the app-private Bin, newest trashed item first. */
    suspend fun scanBin(): List<PhotoItem> = withContext(Dispatchers.IO) {
        mutex.withLock {
            readBinRecords().mapNotNull { record ->
                val binFile = File(record.binPath)
                if (!binFile.isFile) return@mapNotNull null
                PhotoItem(
                    id = "trash:${record.id}",
                    path = binFile.absolutePath,
                    displayName = record.displayName,
                    album = record.album,
                    albumPath = File(record.originalPath).parent ?: "",
                    dateTakenMillis = record.dateTakenMillis,
                    sizeBytes = binFile.length(),
                    width = record.width,
                    height = record.height,
                    modifiedAtMillis = binFile.lastModified(),
                    isTrashed = true,
                    originalPath = record.originalPath,
                    trashedAtMillis = record.trashedAtMillis,
                    extension = record.extension,
                )
            }.sortedByDescending { it.trashedAtMillis ?: 0L }
        }
    }

    /** Images in accessible shared storage that were omitted by the scanning rules. */
    suspend fun scanSkippedFolders(): List<SkippedFolder> = withContext(Dispatchers.IO) {
        if (storageAccess() != StorageAccess.ALL_FILES) return@withContext emptyList()
        val skipped = linkedMapOf<String, String>()
        val visited = HashSet<String>()
        fun walk(directory: File) {
            val canonical = runCatchingPreservingCancellation { directory.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canonical) || !directory.isDirectory) return
            if (directory.name.startsWith('.')) {
                skipped[canonical] = "Hidden"
                return
            }
            if (File(directory, ".nomedia").isFile) {
                skipped[canonical] = ".nomedia"
                return
            }
            directory.listFiles()?.filter { it.isDirectory }?.forEach(::walk)
        }
        storageRoots().forEach(::walk)
        skipped.map { SkippedFolder(it.key, it.value) }.sortedBy { it.path }
    }

    /** Move photos into the private Bin and retain original path, album and trash timestamp. */
    suspend fun trashPhotos(photos: List<PhotoItem>): List<PhotoItem> = withContext(Dispatchers.IO) {
        requireFullFileAccess("Moving photos to the Bin")
        mutex.withLock {
            binDirectory.mkdirsOrThrow()
            val records = readBinRecords().toMutableList()
            val added = mutableListOf<BinRecord>()
            try {
                photos.filterNot { it.isTrashed }.forEach { photo ->
                    val source = File(photo.path)
                    if (!source.isFile) throw IOException("Photo no longer exists: ${photo.path}")
                    val record = BinRecord(
                        id = UUID.randomUUID().toString(),
                        binPath = File(binDirectory, "${UUID.randomUUID()}${source.extensionWithDot()}").absolutePath,
                        originalPath = source.canonicalPath,
                        album = photo.album,
                        displayName = photo.displayName,
                        extension = source.extension,
                        dateTakenMillis = photo.dateTakenMillis,
                        width = photo.width,
                        height = photo.height,
                        trashedAtMillis = System.currentTimeMillis(),
                    )
                    moveFile(source, File(record.binPath))
                    removeFromMediaStore(source.absolutePath)
                    added += record
                }
                records += added
                writeBinRecords(records)
                added.mapNotNull { record -> record.toPhotoItem() }
            } catch (failure: Throwable) {
                // Best-effort rollback if a later file or index write fails.
                added.asReversed().forEach { record ->
                    runCatchingPreservingCancellation {
                        val original = File(record.originalPath)
                        original.parentFile?.mkdirsOrThrow()
                        if (!original.exists()) moveFile(File(record.binPath), original)
                        scanMedia(original)
                    }.exceptionOrNull()?.let { if (it !== failure) failure.addSuppressed(it) }
                }
                throw failure
            }
        }
    }

    /** Restore Bin items to their original paths, creating the original folders if needed. */
    suspend fun restorePhotos(trashIds: List<String>): List<PhotoItem> = withContext(Dispatchers.IO) {
        requireFullFileAccess("Restoring photos")
        mutex.withLock {
            val wanted = trashIds.map { it.removePrefix("trash:") }.toSet()
            val records = readBinRecords().toMutableList()
            val selected = records.filter { it.id in wanted }
            val restored = mutableListOf<BinRecord>()
            try {
                selected.forEach { record ->
                    val source = File(record.binPath)
                    val destination = File(record.originalPath)
                    if (!source.isFile) throw IOException("Trashed photo is missing: ${record.binPath}")
                    if (destination.exists()) throw IOException("Cannot restore; a file already exists at ${record.originalPath}")
                    destination.parentFile?.mkdirsOrThrow()
                    moveFile(source, destination)
                    records.remove(record)
                    restored += record
                    touchDirectory(destination.parentFile)
                    scanMedia(destination)
                }
                writeBinRecords(records)
            } catch (failure: Throwable) {
                restored.asReversed().forEach { record ->
                    runCatchingPreservingCancellation {
                        val restoredFile = File(record.originalPath)
                        removeFromMediaStore(restoredFile.absolutePath)
                        if (restoredFile.isFile) moveFile(restoredFile, File(record.binPath))
                        scanMedia(File(record.binPath))
                    }.exceptionOrNull()?.let { if (it !== failure) failure.addSuppressed(it) }
                }
                throw failure
            }
            restored.mapNotNull { record ->
                val file = File(record.originalPath)
                record.toPhotoItem()?.copy(
                    id = photoId(file), path = file.absolutePath, albumPath = file.parent ?: "",
                    isTrashed = false, originalPath = null, trashedAtMillis = null,
                    modifiedAtMillis = file.lastModified(), sizeBytes = file.length(),
                )
            }
        }
    }

    /** Permanently delete the selected Bin records and their private files. */
    suspend fun deleteForever(trashIds: List<String>): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val wanted = trashIds.map { it.removePrefix("trash:") }.toSet()
            val records = readBinRecords().toMutableList()
            val selected = records.filter { it.id in wanted }
            selected.forEach { record ->
                val file = File(record.binPath)
                if (file.exists() && !file.delete()) throw IOException("Could not delete ${file.path}")
                removeFromMediaStore(file.absolutePath)
                removeFromMediaStore(record.originalPath)
                records.remove(record)
            }
            writeBinRecords(records)
            selected.size
        }
    }

    /** Permanently purge Bin items older than [retentionMillis] (30 days by default). */
    suspend fun purgeExpiredBin(
        nowMillis: Long = System.currentTimeMillis(),
        retentionMillis: Long = BIN_RETENTION_MILLIS,
    ): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val records = readBinRecords().toMutableList()
            val expired = records.filter { nowMillis - it.trashedAtMillis >= retentionMillis }
            expired.forEach { record ->
                val file = File(record.binPath)
                if (file.exists() && !file.delete()) throw IOException("Could not purge ${file.path}")
                removeFromMediaStore(file.absolutePath)
                records.remove(record)
            }
            writeBinRecords(records)
            expired.size
        }
    }

    /** Rename one photo without changing its extension; refuses empty, invalid or colliding names. */
    suspend fun renamePhoto(photo: PhotoItem, newBaseName: String): PhotoItem = withContext(Dispatchers.IO) {
        requireFullFileAccess("Renaming photos")
        val baseName = validateBaseName(newBaseName)
        val source = File(photo.path)
        if (photo.isTrashed) throw IllegalArgumentException("Restore a photo before renaming it.")
        if (!source.isFile) throw IOException("Photo no longer exists: ${photo.path}")
        val destination = File(source.parentFile, baseName + source.extensionWithDot())
        if (destination.name == source.name) return@withContext photo
        ensureNameAvailable(destination, source)
        if (!renameExactly(source, destination)) throw IOException("Could not rename ${source.path}")
        updateMedia(source.absolutePath, destination)
        touchDirectory(destination.parentFile)
        photo.copy(
            id = photoId(destination), path = destination.absolutePath, displayName = destination.nameWithoutExtension,
            albumPath = destination.parent ?: "", sizeBytes = destination.length(),
            modifiedAtMillis = destination.lastModified(), extension = destination.extension,
        )
    }

    /** Move or copy photos into a folder, creating that destination folder when absent. */
    suspend fun moveOrCopyPhotos(
        photos: List<PhotoItem>,
        destinationAlbumPath: String,
        copy: Boolean,
        /** Reports items finished, bytes copied and bytes in all. */
        onProgress: (Int, Long, Long) -> Unit = { _, _, _ -> },
    ): List<PhotoItem> = withContext(Dispatchers.IO) {
        requireFullFileAccess(if (copy) "Copying photos" else "Moving photos")
        val destination = safeAlbumDestination(destinationAlbumPath)
        destination.mkdirsOrThrow()
        if (!destination.isDirectory) throw IOException("Destination is not a folder: ${destination.path}")
        val results = mutableListOf<PhotoItem>()
        val totalBytes = photos.sumOf { File(it.path).length() }
        var doneBytes = 0L
        photos.forEach { photo ->
            coroutineContext.ensureActive()
            onProgress(results.size, doneBytes, totalBytes)
            if (photo.isTrashed) throw IllegalArgumentException("Restore Bin items before moving or copying them.")
            val source = File(photo.path)
            if (!source.isFile) throw IOException("Photo no longer exists: ${photo.path}")
            if (source.canonicalFile == destination.canonicalFile) {
                throw IllegalArgumentException("A photo cannot be moved into its own album.")
            }
            val target = if (copy) availableCopyDestination(destination, source) else File(destination, source.name)
            if (!copy) ensureNameAvailable(target, null)
            val size = source.length()
            val onBytes = { copied: Long ->
                coroutineContext.ensureActive()
                onProgress(results.size, doneBytes + copied, totalBytes)
            }
            if (copy) {
                if (target.exists()) throw IOException("That name is already used")
                copyBytes(source, target, onBytes)
                scanMedia(target)
            } else {
                moveFile(source, target, onBytes)
                updateMedia(source.absolutePath, target)
                touchDirectory(source.parentFile)
            }
            touchDirectory(destination)
            doneBytes += size
            results += photo.copy(
                id = photoId(target), path = target.absolutePath, displayName = target.nameWithoutExtension,
                album = destination.name, albumPath = destination.absolutePath,
                sizeBytes = target.length(), modifiedAtMillis = target.lastModified(),
                extension = target.extension,
            )
        }
        results
    }

    /** Rename an album folder (not its contents), checking sibling names case-insensitively. */
    suspend fun renameAlbum(albumPath: String, newName: String): String = withContext(Dispatchers.IO) {
        requireFullFileAccess("Renaming albums")
        val name = validateBaseName(newName)
        val source = File(albumPath)
        if (!source.isDirectory) throw IOException("Album folder no longer exists: $albumPath")
        val destination = File(source.parentFile ?: throw IOException("Cannot rename a storage root"), name)
        if (destination.name == source.name) return@withContext source.absolutePath
        ensureNameAvailable(destination, source)
        val oldImagePaths = source.walkTopDown()
            .filter { it.isFile && it.extension.lowercase(Locale.ROOT) in PHOTO_EXTENSIONS }
            .map { it.absolutePath }.toList()
        if (!renameExactly(source, destination)) throw IOException("Could not rename album: $albumPath")
        oldImagePaths.forEach(::removeFromMediaStore)
        updateMediaTree(destination)
        destination.absolutePath
    }

    /** Create a new album folder below accessible shared storage and return its canonical path. */
    suspend fun createAlbum(parentPath: String, name: String): String = withContext(Dispatchers.IO) {
        requireFullFileAccess("Creating albums")
        val validName = validateBaseName(name)
        val parent = safeAlbumDestination(parentPath)
        parent.mkdirsOrThrow()
        val folder = File(parent, validName)
        ensureNameAvailable(folder, null)
        folder.mkdirsOrThrow()
        folder.absolutePath
    }

    private fun scanFilesystem(): List<PhotoItem> {
        val dateTakenByPath = queryMediaStoreDates()
        val previous = known()
        val found = mutableListOf<PhotoItem>()
        val visited = HashSet<String>()
        fun walk(directory: File) {
            val canonical = runCatchingPreservingCancellation { directory.canonicalFile }.getOrNull() ?: return
            val path = canonical.path
            if (!visited.add(path) || !canonical.isDirectory) return
            if (canonical.name.startsWith('.') || File(canonical, ".nomedia").exists()) return
            canonical.listFiles()?.forEach { child ->
                if (child.isDirectory) {
                    walk(child)
                } else if (child.isFile && !child.name.startsWith('.') && child.extension.lowercase(Locale.ROOT) in PHOTO_EXTENSIONS) {
                    val absolute = runCatchingPreservingCancellation { child.canonicalPath }.getOrNull() ?: child.absolutePath
                    val modified = child.lastModified()
                    val length = child.length()
                    val before = previous[absolute]
                    // unchanged files reuse the cached size so a rescan does not reopen every image
                    val unchanged = before != null && before.modifiedAtMillis == modified && before.sizeBytes == length
                    val metaDate = if (unchanged && before!!.metaDateMillis != 0L) before.metaDateMillis else exifDateMillis(child)
                    val (width, height) = if (before != null && before.modifiedAtMillis == modified && before.sizeBytes == length && before.width > 0 && before.height > 0) before.width to before.height else imageDimensions(child)
                    found += PhotoItem(
                        id = photoId(child), path = absolute,
                        displayName = child.nameWithoutExtension,
                        album = child.parentFile?.name.orEmpty(), albumPath = child.parentFile?.canonicalPath.orEmpty(),
                        dateTakenMillis = dateTakenByPath[absolute] ?: modified,
                        sizeBytes = length, width = width, height = height,
                        modifiedAtMillis = modified, extension = child.extension, metaDateMillis = metaDate,
                    )
                }
            }
        }
        storageRoots().forEach(::walk)
        return found.distinctBy { it.id }
    }

    private fun scanMediaStore(): List<PhotoItem> {
        if (!hasImageReadPermission()) throw SecurityException("Image-reading permission was not granted.")
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
        )
        val result = mutableListOf<PhotoItem>()
        resolver.query(collection, projection, null, null, null)?.use { cursor ->
            val dataIndex = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
            val nameIndex = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val modifiedIndex = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
            val takenIndex = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
            val sizeIndex = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
            val widthIndex = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
            val heightIndex = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
            while (cursor.moveToNext()) {
                val path = cursor.stringOrNull(dataIndex) ?: continue
                val file = File(path)
                if (!file.extension.lowercase(Locale.ROOT).let { it in PHOTO_EXTENSIONS }) continue
                if (isInSkippedDirectory(file)) continue
                val modified = cursor.longOrZero(modifiedIndex) * 1000L
                val taken = cursor.longOrZero(takenIndex).takeIf { it > 0L } ?: modified
                val displayName = cursor.stringOrNull(nameIndex)?.substringBeforeLast('.', file.nameWithoutExtension)
                    ?: file.nameWithoutExtension
                val bounds = if (cursor.intOrZero(widthIndex) == 0 || cursor.intOrZero(heightIndex) == 0) imageDimensions(file) else null
                result += PhotoItem(
                    id = photoId(file), path = file.absolutePath, displayName = displayName,
                    album = file.parentFile?.name.orEmpty(), albumPath = file.parentFile?.absolutePath.orEmpty(),
                    dateTakenMillis = taken,
                    sizeBytes = cursor.longOrZero(sizeIndex).takeIf { it > 0 } ?: file.length(),
                    width = bounds?.first ?: cursor.intOrZero(widthIndex),
                    height = bounds?.second ?: cursor.intOrZero(heightIndex),
                    modifiedAtMillis = modified, extension = file.extension, metaDateMillis = taken,
                )
            }
        }
        return result.distinctBy { it.id }
    }

    /** DATE_TAKEN is populated by Android's image index from available capture metadata/EXIF. */
    private fun queryMediaStoreDates(): Map<String, Long> {
        val dates = HashMap<String, Long>()
        if (!hasImageReadPermission() && !hasAllFilesAccess()) return dates
        val projection = arrayOf(MediaStore.Images.Media.DATA, MediaStore.Images.Media.DATE_TAKEN)
        runCatchingPreservingCancellation {
            resolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, null, null, null)?.use { cursor ->
                val pathIndex = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                val dateIndex = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                while (cursor.moveToNext()) {
                    val path = cursor.stringOrNull(pathIndex) ?: continue
                    val date = cursor.longOrZero(dateIndex)
                    if (date > 0) dates[canonicalPath(path)] = date
                }
            }
        }
        return dates
    }

    private fun storageRoots(): List<File> {
        val roots = linkedMapOf<String, File>()
        fun addRoot(file: File?) {
            if (file == null) return
            val root = runCatchingPreservingCancellation {
                val path = file.canonicalPath
                val marker = "/Android/data/"
                val index = path.indexOf(marker)
                File(if (index >= 0) path.substring(0, index) else path)
            }.getOrNull() ?: return
            roots[root.path] = root
        }
        addRoot(Environment.getExternalStorageDirectory())
        appContext.getExternalFilesDirs(null).forEach(::addRoot)
        return roots.values.toList()
    }

    /** Hidden by name, or inside a folder that is hidden or holds a .nomedia marker. */
    private fun isInSkippedDirectory(file: File): Boolean {
        if (file.name.startsWith('.')) return true
        var directory: File? = file.parentFile ?: return false
        while (directory != null) {
            if (directory.name.startsWith('.') || File(directory, ".nomedia").exists()) return true
            directory = directory.parentFile
        }
        return false
    }

    /** The date inside the picture file (EXIF), or -1 when there is none. */
    private fun exifDateMillis(file: File): Long {
        if (MediaTypes.isVideo(file.extension) || MediaTypes.isAnimated(file.extension)) return -1L
        return try {
            val exif = androidx.exifinterface.media.ExifInterface(file.path)
            val text = exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_DIGITIZED)
                ?: exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME)
                ?: return -1L
            java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(text.trim())?.time?.takeIf { it > 0L } ?: -1L
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun imageDimensions(file: File): Pair<Int, Int> {
        if (MediaTypes.isVideo(file.extension)) return 0 to 0
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatchingPreservingCancellation { file.inputStream().use { BitmapFactory.decodeStream(it, null, options) } }
        return options.outWidth.coerceAtLeast(0) to options.outHeight.coerceAtLeast(0)
    }

    private fun hasImageReadPermission(): Boolean = when {
        Build.VERSION.SDK_INT >= 33 -> appContext.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
        else -> appContext.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    private fun requireFullFileAccess(operation: String) {
        if (!hasAllFilesAccess()) {
            throw SecurityException("$operation needs MANAGE_EXTERNAL_STORAGE (All files access).")
        }
    }

    private fun safeAlbumDestination(path: String): File {
        val requested = File(path).canonicalFile
        val roots = storageRoots().mapNotNull { runCatchingPreservingCancellation { it.canonicalFile }.getOrNull() }
        if (roots.none { requested.path == it.path || requested.path.startsWith(it.path + File.separator) }) {
            throw IllegalArgumentException("Destination must be inside shared device storage.")
        }
        return requested
    }

    private fun validateBaseName(value: String): String {
        val name = value.trim()
        if (name.isEmpty() || name == "." || name == ".." || name.contains('/') || name.contains('\\') ||
            name.any { it == '\u0000' }) {
            throw IllegalArgumentException("Enter a valid name")
        }
        return name
    }

    private fun ensureNameAvailable(destination: File, source: File?) {
        val parent = destination.parentFile ?: return
        val collision = parent.listFiles()?.firstOrNull { child ->
            child.name.equals(destination.name, ignoreCase = true) &&
                (source == null || runCatchingPreservingCancellation { child.canonicalFile != source.canonicalFile }.getOrDefault(true))
        }
        if (collision != null) throw IOException("That name is already used")
    }

    /** Select a free `_copy` name (then `_copy2`, `_copy3`, ...) without replacing a photo. */
    private fun availableCopyDestination(directory: File, source: File): File {
        val baseName = source.nameWithoutExtension
        val extension = source.extensionWithDot()
        var suffix = "_copy"
        var counter = 2
        var candidate = File(directory, baseName + suffix + extension)
        while (nameExistsIgnoringCase(candidate)) {
            suffix = "_copy${counter++}"
            candidate = File(directory, baseName + suffix + extension)
        }
        return candidate
    }

    private fun nameExistsIgnoringCase(candidate: File): Boolean =
        candidate.parentFile?.listFiles()?.any { it.name.equals(candidate.name, ignoreCase = true) } == true

    private fun updateMedia(oldPath: String, newFile: File) {
        removeFromMediaStore(oldPath)
        scanMedia(newFile)
    }

    private fun updateMediaTree(directory: File) {
        directory.walkTopDown().filter { it.isFile && it.extension.lowercase(Locale.ROOT) in PHOTO_EXTENSIONS }
            .filterNot(::isInSkippedDirectory)
            .forEach(::scanMedia)
    }

    private fun scanMedia(file: File) {
        if (file.isFile && file.extension.lowercase(Locale.ROOT) in PHOTO_EXTENSIONS && !isInSkippedDirectory(file)) {
            MediaScannerConnection.scanFile(appContext, arrayOf(file.absolutePath), null, null)
        }
    }

    /**
     * Drops a stale index entry by asking for a re-scan of the old path. Never use a MediaStore
     * delete here: it deletes the file too if something still answers at that path.
     */
    private fun removeFromMediaStore(path: String) {
        MediaScannerConnection.scanFile(appContext, arrayOf(path), null, null)
    }

    /** A change of capitals only goes through a temporary name, as storage ignores case. */
    private fun renameExactly(source: File, destination: File): Boolean {
        if (!source.name.equals(destination.name, ignoreCase = true)) return source.renameTo(destination)
        val temporary = File(source.parentFile, ".rename-${UUID.randomUUID()}")
        if (!source.renameTo(temporary)) return false
        if (temporary.renameTo(destination)) return true
        temporary.renameTo(source)
        return false
    }

    /** Copies in pieces so that progress shows and Cancel works part way through a large file. */
    private fun copyBytes(source: File, target: File, onBytes: (Long) -> Unit) {
        try {
            source.inputStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        onBytes(copied)
                    }
                }
            }
        } catch (failure: Throwable) {
            target.delete()
            throw failure
        }
    }

    private fun moveFile(source: File, target: File, onBytes: (Long) -> Unit = {}) {
        target.parentFile?.mkdirsOrThrow()
        if (target.exists()) throw IOException("That name is already used")
        try {
            Files.move(source.toPath(), target.toPath())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: IOException) {
            copyAndDelete(source, target, failure, onBytes)
        } catch (failure: UnsupportedOperationException) {
            copyAndDelete(source, target, failure, onBytes)
        }
    }

    private fun copyAndDelete(source: File, target: File, moveFailure: Throwable, onBytes: (Long) -> Unit) {
        if (!target.createNewFile()) throw IOException("That name is already used", moveFailure)
        try {
            if (!source.isFile) throw IOException("Source file is missing: ${source.path}")
            copyBytes(source, target, onBytes)
            if (!source.delete()) {
                target.delete()
                throw IOException("Could not remove original file: ${source.path}", moveFailure)
            }
        } catch (cancelled: CancellationException) {
            target.delete()
            throw cancelled
        } catch (failure: Throwable) {
            target.delete()
            if (failure is IOException) throw failure
            throw IOException("Could not move file: ${source.path}", failure)
        }
    }

    private fun touchDirectory(directory: File?) {
        if (directory != null && !directory.setLastModified(System.currentTimeMillis())) {
            throw IOException("Could not update folder timestamp: ${directory.path}")
        }
    }

    private inline fun <T> runCatchingPreservingCancellation(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Throwable) {
        Result.failure(failure)
    }

    private fun File.mkdirsOrThrow() {
        if (!exists() && !mkdirs() && !isDirectory) throw IOException("Could not create folder: $path")
        if (!isDirectory) throw IOException("Not a folder: $path")
    }

    private fun File.extensionWithDot(): String = extension.takeIf { it.isNotEmpty() }?.let { ".$it" }.orEmpty()
    private fun photoId(file: File): String = "photo:${canonicalPath(file.absolutePath).hashCode().toUInt().toString(16)}:${file.name}"
    private fun canonicalPath(path: String): String = runCatchingPreservingCancellation { File(path).canonicalPath }.getOrDefault(path)

    private fun Cursor.stringOrNull(index: Int): String? =
        if (index < 0 || isNull(index)) null else getString(index)
    private fun Cursor.longOrZero(index: Int): Long = if (index < 0 || isNull(index)) 0L else getLong(index)
    private fun Cursor.intOrZero(index: Int): Int = if (index < 0 || isNull(index)) 0 else getInt(index)

    private data class BinRecord(
        val id: String,
        val binPath: String,
        val originalPath: String,
        val album: String,
        val displayName: String,
        val extension: String,
        val dateTakenMillis: Long,
        val width: Int,
        val height: Int,
        val trashedAtMillis: Long,
    ) {
        fun toPhotoItem(): PhotoItem? {
            val file = File(binPath)
            if (!file.isFile) return null
            return PhotoItem(
                id = "trash:$id", path = file.absolutePath, displayName = displayName, album = album,
                albumPath = File(originalPath).parent ?: "", dateTakenMillis = dateTakenMillis,
                sizeBytes = file.length(), width = width, height = height, modifiedAtMillis = file.lastModified(),
                isTrashed = true, originalPath = originalPath, trashedAtMillis = trashedAtMillis,
                extension = extension,
            )
        }

        fun toJson(): JSONObject = JSONObject()
            .put("id", id).put("binPath", binPath).put("originalPath", originalPath)
            .put("album", album).put("displayName", displayName).put("extension", extension)
            .put("dateTakenMillis", dateTakenMillis).put("width", width).put("height", height)
            .put("trashedAtMillis", trashedAtMillis)

        companion object {
            fun fromJson(json: JSONObject): BinRecord = BinRecord(
                id = json.getString("id"), binPath = json.getString("binPath"),
                originalPath = json.getString("originalPath"), album = json.optString("album"),
                displayName = json.optString("displayName"), extension = json.optString("extension"),
                dateTakenMillis = json.optLong("dateTakenMillis"), width = json.optInt("width"),
                height = json.optInt("height"), trashedAtMillis = json.optLong("trashedAtMillis"),
            )
        }
    }

    private fun readBinRecords(): List<BinRecord> {
        if (!binIndex.isFile) return emptyList()
        return runCatchingPreservingCancellation {
            val array = JSONArray(binIndex.readText())
            (0 until array.length()).mapNotNull { index ->
                runCatchingPreservingCancellation { BinRecord.fromJson(array.getJSONObject(index)) }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    private fun writeBinRecords(records: List<BinRecord>) {
        binDirectory.mkdirsOrThrow()
        val temporary = File(binDirectory, "index.json.tmp")
        temporary.writeText(JSONArray().apply { records.forEach { put(it.toJson()) } }.toString())
        if (binIndex.exists() && !binIndex.delete()) throw IOException("Could not update Bin index")
        if (!temporary.renameTo(binIndex)) throw IOException("Could not save Bin index")
    }

    private fun BinRecord.toPhotoItem(): PhotoItem? = toPhotoItem()

    companion object {
        const val BIN_RETENTION_MILLIS: Long = 30L * 24L * 60L * 60L * 1000L
        val PHOTO_EXTENSIONS: Set<String> = MediaTypes.IMAGE + MediaTypes.VIDEO
    }
}
