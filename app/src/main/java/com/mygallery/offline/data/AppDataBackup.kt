package com.mygallery.offline.data

import android.content.ComponentName
import android.content.Context
import android.os.Environment
import android.os.StatFs
import com.mygallery.offline.ui.BackupViewActivity
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AppDataResult(val file: File, val binItems: Int, val backups: Int, val lostPasswords: Int)

/**
 * Temporary, for the move to the new app ID: everything the app keeps privately, in one
 * password-protected zip in Download. Layout: manifest.json, passwords.json, prefs.json, files/...
 */
object AppDataBackup {
    private val SHARED_PREFS = listOf("wallpaper_slots", "video_durations")

    fun export(context: Context, password: String, onProgress: (Int, Int) -> Unit): AppDataResult {
        val app = context.applicationContext
        val root = app.filesDir
        val files = root.walkTopDown().filter { it.isFile && it.extension != "tmp" }.toList()
        val folder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Couldn't open the Download folder")
        if (StatFs(folder.path).availableBytes < files.sumOf { it.length() } + 10_485_760L) throw IOException("Not enough free space")

        // the saved passwords are locked to this app, so they travel inside the encrypted zip
        val passwords = JSONObject()
        var backups = 0
        var lost = 0
        synchronized(BackupSync.storeLock) {
            val records = BackupSync.records(app)
            backups = records.length()
            for (i in 0 until records.length()) {
                val path = records.getJSONObject(i).getString("file")
                try {
                    passwords.put(path, BackupSync.password(app, File(path)))
                } catch (_: Exception) {
                    lost++
                }
            }
        }

        val prefs = JSONObject()
        SHARED_PREFS.forEach { name ->
            val values = JSONObject()
            app.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) ->
                val type = when (value) {
                    is Boolean -> "boolean"
                    is Int -> "int"
                    is Long -> "long"
                    is Float -> "float"
                    is String -> "string"
                    else -> null
                }
                if (type != null) values.put(key, JSONObject().put("type", type).put("value", value))
            }
            prefs.put(name, values)
        }

        val modified = JSONObject()
        files.forEach { modified.put(it.relativeTo(root).path, it.lastModified()) }
        val manifest = JSONObject()
            .put("format", 1)
            .put("package", app.packageName)
            .put("filesDir", root.absolutePath)
            .put("opensMzs", app.packageManager.getComponentEnabledSetting(ComponentName(app, BackupViewActivity::class.java)))
            .put("modified", modified)

        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val target = File(folder, "AzureGallery-AppData-$stamp.zip")
        val part = File(folder, "${target.name}.part")
        var complete = false
        try {
            ZipOutputStream(part.outputStream(), password.toCharArray()).use { zip ->
                listOf("manifest.json" to manifest, "passwords.json" to passwords, "prefs.json" to prefs).forEach { (name, json) ->
                    val bytes = json.toString().toByteArray()
                    zip.putNextEntry(parameters(name, bytes.size.toLong()))
                    zip.write(bytes)
                    zip.closeEntry()
                }
                val buffer = ByteArray(1 shl 16)
                files.forEachIndexed { index, file ->
                    zip.putNextEntry(parameters("files/" + file.relativeTo(root).path, file.length()))
                    file.inputStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            zip.write(buffer, 0, read)
                        }
                    }
                    zip.closeEntry()
                    onProgress(index + 1, files.size)
                }
            }
            verify(part, password, files.size + 3)
            if (!part.renameTo(target)) throw IOException("Couldn't save the file")
            complete = true
        } finally {
            if (!complete) part.delete()
        }

        val binItems = files.count { it.parentFile?.name == "gallery-bin" && it.name != "index.json" }
        return AppDataResult(target, binItems, backups, lost)
    }

    /** Reads every entry back, since the old app gets uninstalled after this. */
    private fun verify(file: File, password: String, expected: Int) {
        ZipFile(file, password.toCharArray()).use { zip ->
            val headers = zip.fileHeaders
            if (headers.size != expected) throw IOException("The saved file is incomplete")
            val buffer = ByteArray(1 shl 16)
            headers.forEach { header ->
                zip.getInputStream(header).use { input ->
                    while (input.read(buffer) >= 0) Unit
                }
            }
        }
    }

    private fun parameters(name: String, size: Long) = ZipParameters().apply {
        fileNameInZip = name
        entrySize = size
        compressionMethod = CompressionMethod.DEFLATE
        compressionLevel = CompressionLevel.FASTEST
        isEncryptFiles = true
        encryptionMethod = EncryptionMethod.AES
        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
    }
}
