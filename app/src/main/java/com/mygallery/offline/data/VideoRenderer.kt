package com.mygallery.offline.data

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.SurfaceHolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

private const val VERTEX = """
attribute vec2 position;
attribute vec2 coordinate;
uniform mat4 transform;
varying vec2 uv;
void main() {
    gl_Position = vec4(position, 0.0, 1.0);
    uv = (transform * vec4(coordinate, 0.0, 1.0)).xy;
}
"""

private const val FRAGMENT = """
#extension GL_OES_EGL_image_external : require
precision mediump float;
uniform samplerExternalOES picture;
varying vec2 uv;
void main() {
    gl_FragColor = texture2D(picture, uv);
}
"""

private fun floats(vararg values: Float): FloatBuffer =
    ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(values)
        position(0)
    }

/** Plays a muted, trimmed, looping video and draws only the cropped part. Everything runs on its own thread. */
internal class VideoRenderer(file: File, holder: SurfaceHolder, private val edit: LiveEdit, private var shown: Boolean) : LiveRenderer {
    private val thread = HandlerThread("video-wallpaper").apply { start() }
    private val handler = Handler(thread.looper)
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var window: EGLSurface = EGL14.EGL_NO_SURFACE
    private var program = 0
    private var texture: SurfaceTexture? = null
    private var input: Surface? = null
    private var player: MediaPlayer? = null
    private var ready = false
    private var width = 0
    private var height = 0
    private val matrix = FloatArray(16)
    private val watch = object : Runnable {
        override fun run() {
            val current = player ?: return
            if (!ready || !shown) return
            if (edit.endMs > 0 && current.currentPosition >= edit.endMs) rewind(current)
            handler.postDelayed(this, 20L)
        }
    }

    init {
        handler.post {
            runCatching {
                setUpGl(holder.surface)
                open(file)
            }.onFailure { releaseAll() }
        }
    }

    private fun setUpGl(target: Surface) {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1))
        val wanted = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        check(EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, count, 0) && count[0] > 0)
        context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        window = EGL14.eglCreateWindowSurface(display, configs[0], target, intArrayOf(EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(display, window, window, context))
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, VERTEX))
        GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT))
        GLES20.glLinkProgram(program)
        val names = IntArray(1)
        GLES20.glGenTextures(1, names, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, names[0])
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        texture = SurfaceTexture(names[0]).also { created ->
            created.setOnFrameAvailableListener({ draw() }, handler)
            input = Surface(created)
        }
    }

    private fun shader(type: Int, source: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, source)
        GLES20.glCompileShader(id)
        return id
    }

    private fun open(file: File) {
        val created = MediaPlayer()
        player = created
        created.setDataSource(file.path)
        created.setSurface(input)
        created.setVolume(0f, 0f)
        created.setOnPreparedListener {
            ready = true
            it.seekTo(edit.startMs.toLong(), MediaPlayer.SEEK_CLOSEST)
            if (shown) play()
        }
        created.setOnCompletionListener {
            rewind(it)
            if (shown) play()
        }
        created.setOnErrorListener { _, _, _ -> true }
        created.prepareAsync()
    }

    private fun rewind(current: MediaPlayer) {
        current.seekTo(edit.startMs.toLong(), MediaPlayer.SEEK_CLOSEST)
    }

    private fun play() {
        player?.start()
        handler.removeCallbacks(watch)
        handler.post(watch)
    }

    private fun draw() {
        val frames = texture ?: return
        val video = player ?: return
        frames.updateTexImage()
        frames.getTransformMatrix(matrix)
        if (width <= 0 || height <= 0 || video.videoWidth <= 0 || video.videoHeight <= 0) return
        val crop = edit.cropFor(video.videoWidth, video.videoHeight, width, height)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glUseProgram(program)
        val position = GLES20.glGetAttribLocation(program, "position")
        val coordinate = GLES20.glGetAttribLocation(program, "coordinate")
        GLES20.glEnableVertexAttribArray(position)
        GLES20.glEnableVertexAttribArray(coordinate)
        GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, floats(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        // texture space counts upwards, the crop counts downwards
        val low = 1f - crop[3]
        val high = 1f - crop[1]
        GLES20.glVertexAttribPointer(coordinate, 2, GLES20.GL_FLOAT, false, 0, floats(crop[0], low, crop[2], low, crop[0], high, crop[2], high))
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "transform"), 1, false, matrix, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        EGL14.eglSwapBuffers(display, window)
    }

    override fun resize(width: Int, height: Int) {
        handler.post {
            this.width = width
            this.height = height
        }
    }

    override fun visible(visible: Boolean) {
        handler.post {
            shown = visible
            if (ready) {
                if (visible) play() else player?.pause()
            }
        }
    }

    /** Waits, because the window surface must not be used once this returns. */
    override fun release() {
        val done = CountDownLatch(1)
        handler.post {
            releaseAll()
            done.countDown()
        }
        done.await(2L, TimeUnit.SECONDS)
        thread.quitSafely()
    }

    private fun releaseAll() {
        ready = false
        handler.removeCallbacks(watch)
        player?.release()
        player = null
        input?.release()
        input = null
        texture?.release()
        texture = null
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (window != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, window)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
        }
        display = EGL14.EGL_NO_DISPLAY
        window = EGL14.EGL_NO_SURFACE
        context = EGL14.EGL_NO_CONTEXT
    }
}
