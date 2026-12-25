package com.mygallery.offline.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mygallery.offline.coreAlbumName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** What the device holds now for one back-up: per folder, its directories and files. */
class SyncInput(
    val dirs: List<List<String>>, val files: List<List<SyncFile>>, val bin: List<BinFile>, val overrides: Map<String, Long>,
    /** Size and modified time of every file outside Bin, to tell a moved file from a deleted one. */
    val elsewhere: Set<Pair<Long, Long>>,
)

/** Automatic sync. Missing items and missing files wait for the user. */
object BackupAuto {
    private val asked = HashSet<String>()

    fun schedule(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "backup_sync", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BackupSyncWorker>(1, TimeUnit.HOURS).build(),
        )
    }

    /** Shortly after the app is left, to pick up what was just changed. */
    fun soon(context: Context) {
        if (BackupSync.linked(context).isEmpty()) return
        WorkManager.getInstance(context).enqueueUniqueWork(
            "backup_sync_soon", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<BackupSyncWorker>().setInitialDelay(15, TimeUnit.SECONDS).build(),
        )
    }

    /** A back-up automatic sync couldn't finish alone, offered once per app start. */
    fun due(context: Context): LinkedBackup? = BackupSync.flagged(context).firstOrNull { asked.add(it.file.absolutePath) }

    fun input(backup: LinkedBackup, photos: List<PhotoItem>, bin: List<PhotoItem>, overrides: Map<String, Long>): SyncInput {
        // a merged core album also takes in folders of the same group that appeared later
        val dirs = backup.folders.map { recorded ->
            val core = recorded.firstNotNullOfOrNull { coreAlbumName(it) }
            if (recorded.size < 2 || core == null) recorded
            else (recorded + photos.map { it.albumPath }.filter { coreAlbumName(it) == core }).distinct()
        }
        val files = dirs.map { folder ->
            val wanted = folder.toSet()
            photos.filter { !it.isTrashed && it.albumPath in wanted }
                .map { SyncFile(it.path, overrides[it.path] ?: it.metaDateMillis.takeIf { date -> date > 0L } ?: it.modifiedAtMillis) }
        }
        val elsewhere = photos.filter { !it.isTrashed }.map { it.sizeBytes to it.modifiedAtMillis }.toSet()
        return SyncInput(dirs, files, bin.mapNotNull { item -> item.originalPath?.let { BinFile(it, item.path) } }, overrides, elsewhere)
    }
}

class BackupSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        val repository = GalleryRepository(context)
        // without full access everything would look deleted
        if (BackupSync.linked(context).isEmpty() || repository.storageAccess() != StorageAccess.ALL_FILES) return@withContext Result.success()
        try {
            val photos = repository.scanPhotos()
            val bin = repository.scanBin()
            val overrides = MetaDateStore.load(context)
            BackupSync.follow(context, photos.filter { !it.isTrashed }.map { PresentFile(it.path, it.sizeBytes, it.modifiedAtMillis) })
            BackupSync.linked(context).forEach { backup ->
                try {
                    if (!backup.file.isFile) {
                        BackupSync.flag(context, backup.file)
                    } else {
                        val now = BackupAuto.input(backup, photos, bin, overrides)
                        val plan = BackupSync.plan(context, backup.file, now.files, now.dirs, now.bin, now.overrides, false, now.elsewhere)
                        if (plan.lost.isNotEmpty()) BackupSync.flag(context, backup.file)
                        else {
                            BackupSync.apply(context, plan, false, null, { if (isStopped) throw CancellationException() }) { _, _ -> }
                            // new files are synced; the question about deleted ones waits
                            if (plan.deleted.isNotEmpty()) BackupSync.flag(context, backup.file)
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    // try again at the next run
                }
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.success()
        }
    }
}
