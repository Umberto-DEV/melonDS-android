package me.magnum.melonds.ui.emulator.render

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.opengl.EGL14
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.magnum.melonds.MelonDSApplication
import me.magnum.melonds.domain.model.Background
import me.magnum.melonds.domain.model.RuntimeBackground
import me.magnum.melonds.domain.model.layout.BackgroundMode
import me.magnum.melonds.domain.model.render.PresentFrameWrapper
import me.magnum.melonds.ui.emulator.DSRenderer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class RendererResourcesAndroidTest {
    private val app = ApplicationProvider.getApplicationContext<MelonDSApplication>()

    @Test fun mainBackgroundSurvivesRecreation() = checkBackground { background ->
        DSRenderer(app).apply { setBackground(background) }
    }

    @Test fun externalBackgroundSurvivesRecreation() = checkBackground { background ->
        ExternalLayoutRender(app, null, null, 1, 1, rotateLeft = false).apply { setBackground(background) }
    }

    private fun checkBackground(create: (RuntimeBackground) -> EmulatorRenderer) {
        val file = File.createTempFile("background", ".png", app.cacheDir)
        try {
            val image = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            image.eraseColor(Color.MAGENTA)
            file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            image.recycle()
            val renderer = create(RuntimeBackground(Background(null, "Test", Uri.fromFile(file)), BackgroundMode.STRETCH))
            val texture = renderer.javaClass.getDeclaredField("backgroundTexture").apply { isAccessible = true }
            repeat(2) { contextIndex ->
                val gl = GlContext()
                try {
                    gl.useWithoutSurface()
                    var firstTexture = 0
                    repeat(3) { surfaceIndex ->
                        renderer.onSurfaceCreated(gl)
                        GLES30.glViewport(0, 0, 1, 1)
                        renderer.onSurfaceChanged(1, 1)
                        renderer.drawFrame(PresentFrameWrapper(isValidFrame = true, textureId = 0))
                        val pixel = ByteBuffer.allocateDirect(4)
                        GLES30.glReadPixels(0, 0, 1, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixel)
                        val rgb = (0..2).map { pixel.get(it).toInt() and 255 }
                        assertEquals("context=$contextIndex surface=$surfaceIndex", listOf(255, 0, 255), rgb)
                        val id = texture.getInt(renderer)
                        assertTrue(GLES30.glIsTexture(id))
                        if (surfaceIndex == 0) firstTexture = id
                        assertEquals(firstTexture, id)
                    }
                } finally {
                    gl.release()
                    gl.destroy()
                }
            }
        } finally {
            file.delete()
        }
    }

    @Test fun renderThreadHasEglBeforeFirstNativeFrame() {
        val coordinator = FrameRenderCoordinator(GlContext())
        try {
            val thread = coordinator.javaClass.getDeclaredField("frameRenderThread")
                .apply { isAccessible = true }.get(coordinator) as HandlerThread
            val probe = FutureTask {
                EGL14.eglGetCurrentDisplay() != EGL14.EGL_NO_DISPLAY &&
                    EGL14.eglGetCurrentContext() != EGL14.EGL_NO_CONTEXT
            }
            assertTrue(Handler(thread.looper).post(probe))
            assertTrue(probe.get(5, TimeUnit.SECONDS))
        } finally {
            coordinator.stop()
        }
    }

    @Test fun immediateStopAlwaysDestroysTheContext() {
        val nativeHandle = GlContext::class.java.getDeclaredField("context").apply { isAccessible = true }
        repeat(8) {
            val gl = GlContext()
            FrameRenderCoordinator(gl).stop()
            val remaining = nativeHandle.getLong(gl)
            if (remaining != 0L) gl.destroy()
            assertEquals(0L, remaining)
        }
    }
}
