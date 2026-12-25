package com.mygallery.offline.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom

enum class IssueKind { ORIGINAL_DELETED, REMOVED_FROM_FILE, NOT_IN_BACKUP, LEFT_OUT, PAUSED, FILE_MISSING }

/** One difference between an album and its back-up. [key] is the entry or, for new items, the path. */
class BackupIssue(
    val kind: IssueKind,
    val file: File,
    val folder: Int,
    val key: String,
    val title: String,
    val detail: String,
    val resolvable: Boolean = true,
    val paused: Boolean = false,
) {
    val id = "${kind.name}|${file.absolutePath}|$folder|$key"
}

object BackupIssues {
    private fun JSONArray.objects() = List(length()) { getJSONObject(it) }

    private fun planFor(context: Context, file: File, photos: List<PhotoItem>, bin: List<PhotoItem>, overrides: Map<String, Long>): SyncPlan? {
        val backup = BackupSync.linked(context).firstOrNull { it.file.absolutePath == file.absolutePath } ?: return null
        val now = BackupAuto.input(backup, photos, bin, overrides)
        return BackupSync.plan(context, file, now.files, now.dirs, now.bin, now.overrides, false, now.elsewhere)
    }

    fun scan(context: Context, photos: List<PhotoItem>, bin: List<PhotoItem>, overrides: Map<String, Long>): List<BackupIssue> {
        BackupSync.follow(context, photos.filter { !it.isTrashed }.map { PresentFile(it.path, it.sizeBytes, it.modifiedAtMillis) })
        val found = ArrayList<BackupIssue>()
        BackupSync.records(context).objects().filter { !it.optBoolean("dismissed") }.forEach { record ->
            val file = File(record.getString("file"))
            val folders = record.getJSONArray("folders").objects()
            if (!file.isFile) {
                val paused = folders.any { it.optBoolean("stopped") }
                found.add(BackupIssue(IssueKind.FILE_MISSING, file, 0, "", file.name, "Back-up file is missing", paused = paused))
                return@forEach
            }
            folders.forEachIndexed { index, folder ->
                if (folder.optBoolean("stopped") && !folder.optBoolean("dismissed")) {
                    found.add(BackupIssue(IssueKind.PAUSED, file, index, "", folder.getString("name"), "Syncing is stopped · ${file.name}"))
                }
            }
            // an unreadable file shouldn't hide everything else
            val plan = runCatching { planFor(context, file, photos, bin, overrides) }.getOrNull() ?: return@forEach
            fun add(kind: IssueKind, item: SyncEntry, key: String, detail: String, resolvable: Boolean = true) {
                found.add(BackupIssue(kind, file, item.folder, key, File(item.path).name, "$detail · ${file.name}", resolvable))
            }
            val known = folders.flatMap { it.getJSONArray("items").objects().map { item -> item.getString("entry") } }.toSet()
            plan.deleted.forEach { add(IssueKind.ORIGINAL_DELETED, it, it.entry, "Original deleted") }
            plan.lost.forEach {
                add(IssueKind.REMOVED_FROM_FILE, it, it.entry, if (it.source != null) "Missing from back-up" else "Gone from back-up and phone", it.source != null)
            }
            plan.excluded.filter { !it.dismissed && !folders[it.folder].optBoolean("stopped") }
                .forEach { add(IssueKind.LEFT_OUT, it, it.entry, "Removed from back-up") }
            plan.kept.filter { it.entry !in known }.forEach { add(IssueKind.NOT_IN_BACKUP, it, it.path, "Not backed up yet") }
        }
        return found
    }

    /** Recovers, adds or reconnects the chosen issues. Missing files need the picker and are skipped. */
    fun resolve(
        context: Context,
        chosen: List<BackupIssue>,
        photos: List<PhotoItem>,
        bin: List<PhotoItem>,
        overrides: Map<String, Long>,
        checkCancelled: () -> Unit,
    ) {
        chosen.filter { it.resolvable && it.kind != IssueKind.FILE_MISSING }.groupBy { it.file }.forEach { (file, issues) ->
            checkCancelled()
            issues.filter { it.kind == IssueKind.PAUSED }.forEach { reconnect(context, file, it.folder) }
            fun keys(kind: IssueKind) = issues.filter { it.kind == kind }.map { it.key }.toSet()
            val originals = keys(IssueKind.ORIGINAL_DELETED)
            val copies = keys(IssueKind.REMOVED_FROM_FILE)
            val fresh = keys(IssueKind.NOT_IN_BACKUP)
            val back = keys(IssueKind.LEFT_OUT)
            if (originals.isEmpty() && copies.isEmpty() && fresh.isEmpty() && back.isEmpty()) return@forEach
            if (back.isNotEmpty()) change(context, file) { record ->
                record.getJSONArray("folders").objects().forEach { folder ->
                    folder.getJSONArray("items").objects().filter { it.getString("entry") in back }
                        .forEach { it.put("excluded", false).put("pending", true) }
                }
            }
            val plan = planFor(context, file, photos, bin, overrides) ?: return@forEach
            val known = plan.record.getJSONArray("folders").objects()
                .flatMap { it.getJSONArray("items").objects().map { item -> item.getString("entry") } }.toSet()
            val again = plan.lost.filter { it.entry in copies && it.source != null }
            val kept = plan.kept.filter { it.entry in known || it.path in fresh }
            val part = SyncPlan(
                file, plan.record, kept + again, plan.excluded, emptyList(),
                again.size + kept.count { it.entry !in known || it.entry in back }, plan.replaced, plan.removed, plan.before,
                plan.deleted.filter { it.entry in originals },
                plan.lost.filter { lost -> again.none { it.entry == lost.entry } },
            )
            BackupSync.apply(context, part, false, if (part.deleted.isEmpty()) null else true, checkCancelled) { _, _ -> }
        }
    }

    private fun reconnect(context: Context, file: File, folder: Int?) = change(context, file) { record ->
        record.remove("dismissed")
        record.getJSONArray("folders").objects().forEachIndexed { index, item ->
            if (folder == null || folder == index) {
                item.remove("stopped")
                item.remove("dismissed")
            }
        }
    }

    /** Point a missing back-up at [found]; [resume] also restarts any stopped syncing. */
    fun locate(context: Context, old: File, found: File, resume: Boolean) {
        BackupSync.relocate(context, old, found)
        change(context, found) { it.remove("dismissed") }
        if (resume) reconnect(context, found, null)
    }

    fun dismiss(context: Context, chosen: List<BackupIssue>) {
        val random = SecureRandom()
        chosen.forEach { issue ->
            change(context, issue.file) { record ->
                if (issue.kind == IssueKind.FILE_MISSING) {
                    record.put("dismissed", true)
                    return@change
                }
                val folder = record.getJSONArray("folders").getJSONObject(issue.folder)
                if (issue.kind == IssueKind.PAUSED) {
                    folder.put("dismissed", true)
                    return@change
                }
                val items = folder.getJSONArray("items")
                if (issue.kind == IssueKind.NOT_IN_BACKUP) {
                    // remembered as left out, so it isn't added by a later sync
                    val source = File(issue.key)
                    val token = (1..16).joinToString("") { random.nextInt(10).toString() }
                    items.put(
                        JSONObject().put("path", issue.key).put("entry", "${folder.getString("name")}/$token.${source.extension}")
                            .put("size", source.length()).put("modified", source.lastModified())
                            .put("taken", source.lastModified()).put("excluded", true).put("dismissed", true),
                    )
                } else {
                    val rest = JSONArray()
                    // "left out" entries are already excluded; only the suggestion goes
                    items.objects().forEach { item ->
                        if (item.getString("entry") != issue.key) rest.put(item)
                        else if (issue.kind == IssueKind.ORIGINAL_DELETED || issue.kind == IssueKind.LEFT_OUT) rest.put(item.put("dismissed", true))
                        else if (File(item.getString("path")).isFile) rest.put(item.put("excluded", true).put("dismissed", true))
                    }
                    folder.put("items", rest)
                }
            }
        }
    }

    private fun change(context: Context, file: File, edit: (JSONObject) -> Unit): Unit = synchronized(BackupSync.storeLock) {
        val all = BackupSync.records(context)
        all.objects().filter { it.getString("file") == file.absolutePath }.forEach(edit)
        BackupSync.write(context, all)
    }
}
