package com.mygallery.offline.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Environment
import android.os.StatFs
import android.os.Process
import com.mygallery.offline.ui.BackupViewActivity
import net.lingala.zip4j.ZipFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import kotlin.system.exitProcess

class StagedRestore(val staging: File, val manifest: JSONObject, val prefs: JSONObject, val binItems: Int, val backups: Int)

/**
 * Temporary, for the move to the new app ID. [prepare] unpacks and checks the data file without
 * touching anything; [applyAndRestart] puts it in place and restarts, before anything overwrites it.
 */
object AppDataRestore {
    private const val OLD_PACKAGE = "com.mygallery.offline"

    /** The newest data file in Download. */
    fun find(): File? = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        .listFiles { file -> file.isFile && file.name.startsWith("AzureGallery-AppData-") && file.name.endsWith(".zip") }
        ?.maxByOrNull { it.lastModified() }

    fun prepare(context: Context, source: File, password: String, onProgress: (Int, Int) -> Unit): StagedRestore {
        val app = context.applicationContext
        if (BackupSync.records(app).length() > 0 || File(app.filesDir, "gallery-bin/index.json").let { it.isFile && JSONArray(it.readText()).length() > 0 }) {
            throw IOException("This app already has bin items or linked back-ups. Clear its data, then restore.")
        }
        val staging = File(app.noBackupFilesDir, "restore")
        staging.deleteRecursively()
        var complete = false
        try {
            ZipFile(source, password.toCharArray()).use { zip ->
                if (!zip.isEncrypted) throw IOException("This is not an app data file")
                val headers = zip.fileHeaders.filter { !it.isDirectory }
                if (StatFs(app.filesDir.path).availableBytes < headers.sumOf { it.uncompressedSize } + 10_485_760L) {
                    throw IOException("Not enough free space")
                }
                val root = staging.canonicalPath + File.separator
                val buffer = ByteArray(1 shl 16)
                headers.forEachIndexed { index, header ->
                    val output = File(staging, header.fileName)
                    if (!output.canonicalPath.startsWith(root)) throw IOException("This is not an app data file")
                    output.parentFile?.mkdirs()
                    zip.getInputStream(header).use { input ->
                        output.outputStream().use { out ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                out.write(buffer, 0, read)
                            }
                        }
                    }
                    onProgress(index + 1, headers.size)
                }
            }

            val manifest = JSONObject(File(staging, "manifest.json").readText())
            if (manifest.getInt("format") != 1 || manifest.getString("package") != OLD_PACKAGE) {
                throw IOException("This is not an app data file")
            }
            val files = File(staging, "files")
            val oldRoot = manifest.getString("filesDir")
            val newRoot = app.filesDir.absolutePath
            val passwords = JSONObject(File(staging, "passwords.json").readText())

            var binItems = 0
            val binIndex = File(files, "gallery-bin/index.json")
            if (binIndex.isFile) {
                val index = JSONArray(binIndex.readText())
                binItems = index.length()
                repoint(index, oldRoot, newRoot)
                binIndex.writeText(index.toString())
            }
            var backups = 0
            val store = File(files, "backups.json")
            if (store.isFile) {
                val records = JSONArray(store.readText())
                backups = records.length()
                repoint(records, oldRoot, newRoot)
                // locked again with this app's own key
                for (i in 0 until records.length()) {
                    val record = records.getJSONObject(i)
                    val saved = passwords.optString(record.getString("file"))
                    if (saved.isNotEmpty()) record.put("password", BackupArchive.seal(saved))
                }
                store.writeText(records.toString())
            }
            File(staging, "passwords.json").delete()

            // last, because rewriting a file changes its date
            val modified = manifest.getJSONObject("modified")
            modified.keys().forEach { File(files, it).setLastModified(modified.getLong(it)) }

            val prefs = JSONObject(File(staging, "prefs.json").readText())
            complete = true
            return StagedRestore(staging, manifest, prefs, binItems, backups)
        } finally {
            if (!complete) staging.deleteRecursively()
        }
    }

    fun discard(staged: StagedRestore) {
        staged.staging.deleteRecursively()
    }

    fun applyAndRestart(context: Context, staged: StagedRestore) {
        val app = context.applicationContext
        val files = File(staged.staging, "files")
        files.walkTopDown().filter { it.isFile }.toList().forEach { file ->
            val target = File(app.filesDir, file.relativeTo(files).path)
            target.parentFile?.mkdirs()
            if (!file.renameTo(target)) throw IOException("Couldn't restore ${target.name}")
        }

        staged.prefs.keys().forEach { name ->
            val values = staged.prefs.getJSONObject(name)
            val editor = app.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            values.keys().forEach { key ->
                val item = values.getJSONObject(key)
                when (item.getString("type")) {
                    "boolean" -> editor.putBoolean(key, item.getBoolean("value"))
                    "int" -> editor.putInt(key, item.getInt("value"))
                    "long" -> editor.putLong(key, item.getLong("value"))
                    "float" -> editor.putFloat(key, item.getDouble("value").toFloat())
                    "string" -> editor.putString(key, item.getString("value"))
                }
            }
            editor.commit()
        }

        app.packageManager.setComponentEnabledSetting(
            ComponentName(app, BackupViewActivity::class.java),
            staged.manifest.optInt("opensMzs", PackageManager.COMPONENT_ENABLED_STATE_DEFAULT),
            PackageManager.DONT_KILL_APP,
        )
        staged.staging.deleteRecursively()

        val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)?.component
        if (launch != null) app.startActivity(Intent.makeRestartActivityTask(launch))
        Process.killProcess(Process.myPid())
        exitProcess(0)
    }

    private fun repoint(array: JSONArray, old: String, new: String) {
        for (i in 0 until array.length()) {
            when (val value = array.get(i)) {
                is JSONObject -> repoint(value, old, new)
                is JSONArray -> repoint(value, old, new)
                is String -> if (value.startsWith("$old/")) array.put(i, new + value.removePrefix(old))
            }
        }
    }

    private fun repoint(json: JSONObject, old: String, new: String) {
        json.keys().asSequence().toList().forEach { key ->
            when (val value = json.get(key)) {
                is JSONObject -> repoint(value, old, new)
                is JSONArray -> repoint(value, old, new)
                is String -> if (value.startsWith("$old/")) json.put(key, new + value.removePrefix(old))
            }
        }
    }
}
