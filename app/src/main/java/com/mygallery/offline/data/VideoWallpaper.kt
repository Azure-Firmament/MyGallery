package com.mygallery.offline.data

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import android.widget.Toast
import java.io.File
import kotlin.concurrent.thread

/*
 * Two identical services. A new video goes to the one not in use, so cancelling
 * the system preview leaves the current wallpaper untouched.
 */
abstract class VideoWallpaperBase(private val fileName: String) : WallpaperService() {
    override fun onCreateEngine(): Engine = VideoEngine()

    private inner class VideoEngine : Engine() {
        private var player: MediaPlayer? = null
        private var ready = false

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            release()
            val file = File(filesDir, fileName)
            if (!file.exists()) return
            val created = MediaPlayer()
            player = created
            runCatching {
                created.setDataSource(file.path)
                created.setSurface(holder.surface)
                created.isLooping = true
                created.setVolume(0f, 0f)
                created.setOnPreparedListener {
                    ready = true
                    it.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
                    if (isVisible) it.start()
                }
                created.setOnErrorListener { _, _, _ ->
                    release()
                    true
                }
                created.prepareAsync()
            }.onFailure { release() }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            val current = player ?: return
            if (!ready) return
            if (visible) current.start() else current.pause()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            release()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            release()
            super.onDestroy()
        }

        private fun release() {
            ready = false
            player?.release()
            player = null
        }
    }
}

class VideoWallpaperA : VideoWallpaperBase("video_wallpaper_a")

class VideoWallpaperB : VideoWallpaperBase("video_wallpaper_b")

fun setVideoWallpaper(context: Context, source: File) {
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
    Toast.makeText(app, "Preparing video wallpaper…", Toast.LENGTH_SHORT).show()
    thread {
        val copied = runCatching {
            val temp = File(app.filesDir, "$name.tmp")
            source.copyTo(temp, overwrite = true)
            check(temp.renameTo(File(app.filesDir, name)))
        }.isSuccess
        Handler(Looper.getMainLooper()).post {
            if (!copied) {
                Toast.makeText(app, "Could not copy the video", Toast.LENGTH_SHORT).show()
                return@post
            }
            val preview = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, target)
            runCatching { context.startActivity(preview) }
                .recoverCatching { context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) }
                .onFailure { Toast.makeText(app, "Live wallpapers are unavailable", Toast.LENGTH_SHORT).show() }
        }
    }
}
