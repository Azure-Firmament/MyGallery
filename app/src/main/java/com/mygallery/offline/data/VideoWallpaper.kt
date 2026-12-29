package com.mygallery.offline.data

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import android.widget.Toast
import java.io.File
import kotlin.concurrent.thread

/** Crop is in fractions of the picture; times are in milliseconds (end 0 = whole video). */
data class LiveEdit(
    val video: Boolean,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val startMs: Int,
    val endMs: Int,
)

/** The stored crop, trimmed around its centre to the output's shape, so nothing stretches. */
fun LiveEdit.cropFor(mediaW: Int, mediaH: Int, outW: Int, outH: Int): FloatArray {
    var w = (right - left) * mediaW
    var h = (bottom - top) * mediaH
    val ratio = outW.toFloat() / outH
    if (w / h > ratio) w = h * ratio else h = w / ratio
    val x = (left + right) / 2f * mediaW
    val y = (top + bottom) / 2f * mediaH
    return floatArrayOf((x - w / 2f) / mediaW, (y - h / 2f) / mediaH, (x + w / 2f) / mediaW, (y + h / 2f) / mediaH)
}

private const val SLOTS = "wallpaper_slots"

private fun saveEdit(context: Context, name: String, edit: LiveEdit) {
    context.getSharedPreferences(SLOTS, Context.MODE_PRIVATE).edit()
        .putBoolean("${name}_video", edit.video)
        .putFloat("${name}_left", edit.left)
        .putFloat("${name}_top", edit.top)
        .putFloat("${name}_right", edit.right)
        .putFloat("${name}_bottom", edit.bottom)
        .putInt("${name}_start", edit.startMs)
        .putInt("${name}_end", edit.endMs)
        .commit()
}

private fun loadEdit(context: Context, name: String): LiveEdit {
    val prefs = context.getSharedPreferences(SLOTS, Context.MODE_PRIVATE)
    // the defaults cover a video set by 1.0.41.15, which stored no edit
    return LiveEdit(
        prefs.getBoolean("${name}_video", true),
        prefs.getFloat("${name}_left", 0f),
        prefs.getFloat("${name}_top", 0f),
        prefs.getFloat("${name}_right", 1f),
        prefs.getFloat("${name}_bottom", 1f),
        prefs.getInt("${name}_start", 0),
        prefs.getInt("${name}_end", 0),
    )
}

internal interface LiveRenderer {
    fun resize(width: Int, height: Int)
    fun visible(visible: Boolean)
    fun release()
}

/** Draws a GIF or animated WebP, about thirty times a second while visible. */
private class AnimatedRenderer(
    file: File,
    private val holder: SurfaceHolder,
    private val edit: LiveEdit,
    private var shown: Boolean,
) : LiveRenderer {
    private val handler = Handler(Looper.getMainLooper())
    private var drawable: Drawable? = null
    private var width = 0
    private var height = 0
    private var released = false
    private val frame = object : Runnable {
        override fun run() {
            draw()
            handler.removeCallbacks(this)
            if (shown && !released) handler.postDelayed(this, 33L)
        }
    }

    init {
        if (Build.VERSION.SDK_INT >= 28) {
            thread {
                val decoded = runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) }.getOrNull()
                handler.post {
                    if (!released && decoded != null) {
                        decoded.setBounds(0, 0, decoded.intrinsicWidth, decoded.intrinsicHeight)
                        if (decoded is AnimatedImageDrawable) {
                            decoded.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                            decoded.start()
                        }
                        drawable = decoded
                        frame.run()
                    }
                }
            }
        }
    }

    private fun draw() {
        val picture = drawable ?: return
        if (released || width <= 0 || height <= 0) return
        val canvas: Canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull() ?: return
        try {
            val mediaW = picture.intrinsicWidth
            val mediaH = picture.intrinsicHeight
            val crop = edit.cropFor(mediaW, mediaH, width, height)
            canvas.drawColor(Color.BLACK)
            canvas.scale(width / ((crop[2] - crop[0]) * mediaW), height / ((crop[3] - crop[1]) * mediaH))
            canvas.translate(-crop[0] * mediaW, -crop[1] * mediaH)
            picture.draw(canvas)
        } finally {
            holder.unlockCanvasAndPost(canvas)
        }
    }

    override fun resize(width: Int, height: Int) {
        this.width = width
        this.height = height
        frame.run()
    }

    override fun visible(visible: Boolean) {
        shown = visible
        handler.removeCallbacks(frame)
        if (visible) frame.run()
    }

    override fun release() {
        released = true
        handler.removeCallbacks(frame)
        (drawable as? android.graphics.drawable.Animatable)?.stop()
        drawable = null
    }
}

/*
 * Two identical services. A new wallpaper goes to the one not in use, so cancelling
 * the system preview leaves the current one untouched.
 */
abstract class VideoWallpaperBase(private val slot: String) : WallpaperService() {
    override fun onCreateEngine(): Engine = LiveEngine()

    private inner class LiveEngine : Engine() {
        private var renderer: LiveRenderer? = null

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            val current = renderer ?: create(holder)
            renderer = current
            current?.resize(width, height)
        }

        private fun create(holder: SurfaceHolder): LiveRenderer? {
            val file = File(filesDir, slot)
            if (!file.exists()) return null
            val edit = loadEdit(this@VideoWallpaperBase, slot)
            return if (edit.video) VideoRenderer(file, holder, edit, isVisible)
            else AnimatedRenderer(file, holder, edit, isVisible)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            renderer?.visible(visible)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            drop()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            drop()
            super.onDestroy()
        }

        private fun drop() {
            renderer?.release()
            renderer = null
        }
    }
}

class VideoWallpaperA : VideoWallpaperBase("video_wallpaper_a")

class VideoWallpaperB : VideoWallpaperBase("video_wallpaper_b")

/** Copies the file, stores the edit and opens the system's live wallpaper preview. */
fun setLiveWallpaper(context: Context, source: File, edit: LiveEdit, done: (Boolean) -> Unit) {
    val app = context.applicationContext
    val manager = WallpaperManager.getInstance(app)
    val a = ComponentName(app, VideoWallpaperA::class.java)
    val active = manager.wallpaperInfo?.component
    val locked = if (Build.VERSION.SDK_INT >= 34) {
        runCatching { manager.getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.component }.getOrNull()
    } else {
        null
    }
    val useB = active == a || (active?.packageName != app.packageName && locked == a)
    val target = if (useB) ComponentName(app, VideoWallpaperB::class.java) else a
    val name = if (useB) "video_wallpaper_b" else "video_wallpaper_a"
    Toast.makeText(app, "Preparing wallpaper…", Toast.LENGTH_SHORT).show()
    thread {
        val copied = runCatching {
            val temp = File(app.filesDir, "$name.tmp")
            source.copyTo(temp, overwrite = true)
            check(temp.renameTo(File(app.filesDir, name)))
            saveEdit(app, name, edit)
        }.isSuccess
        Handler(Looper.getMainLooper()).post {
            var opened = false
            if (copied) {
                val preview = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                    .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, target)
                opened = runCatching { context.startActivity(preview) }
                    .recoverCatching { context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) }
                    .isSuccess
            }
            if (!opened) Toast.makeText(app, "Could not set the live wallpaper", Toast.LENGTH_SHORT).show()
            done(opened)
        }
    }
}
