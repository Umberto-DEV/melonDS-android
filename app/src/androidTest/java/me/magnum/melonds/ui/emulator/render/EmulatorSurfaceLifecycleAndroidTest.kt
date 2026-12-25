package me.magnum.melonds.ui.emulator.render

import android.graphics.PixelFormat
import android.media.ImageReader
import android.opengl.GLES30
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import me.magnum.melonds.MelonDSApplication
import me.magnum.melonds.domain.model.render.PresentFrameWrapper
import me.magnum.melonds.ui.emulator.EmulatorSurfaceView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask

@RunWith(AndroidJUnit4::class)
class EmulatorSurfaceLifecycleAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    // The target Application loads melonDS-android-frontend before GlContext's JNI calls.
    private val app = ApplicationProvider.getApplicationContext<MelonDSApplication>()
    private val frame = PresentFrameWrapper(isValidFrame = true, textureId = 1)

    @Test
    fun destructionBetweenFramesReleasesOnlyTheRecreatedSurfaceEvenAtTheSameSize() {
        withGlContext { gl ->
            ImageReader.newInstance(64, 48, PixelFormat.RGBA_8888, 2).use { first ->
                ImageReader.newInstance(64, 48, PixelFormat.RGBA_8888, 2).use { next ->
                    ImageReader.newInstance(32, 24, PixelFormat.RGBA_8888, 2).use { other ->
                        val main = Screen(gl)
                        val secondary = Screen(gl)
                        main.create(first.surface, 64, 48)
                        secondary.create(other.surface, 32, 24)
                        main.draw()
                        secondary.draw()

                        main.destroy()
                        main.create(next.surface, 64, 48)
                        secondary.resize(24, 32)
                        secondary.draw()
                        main.draw()
                        main.draw()
                        assertEquals(listOf(Draw(other.surface, 32, 24), Draw(other.surface, 24, 32)),
                            secondary.events)
                        assertEquals(listOf(Draw(first.surface, 64, 48), Released,
                            Draw(next.surface, 64, 48), Draw(next.surface, 64, 48)), main.events)
                    }
                }
            }
        }
    }

    @Test
    fun reusedSurfaceWrapperWaitsForFreshDimensionsAndReleasesOnce() {
        withGlContext { gl ->
            ImageReader.newInstance(64, 48, PixelFormat.RGBA_8888, 2).use { reader ->
                val screen = Screen(gl)
                val wrapper = reader.surface
                screen.create(wrapper, 64, 48)
                screen.draw()
                screen.destroy()
                screen.create(wrapper)
                screen.draw()
                screen.resize(0, 48)
                screen.draw()
                screen.resize(48, 0)
                screen.draw()
                screen.resize(48, 64)
                screen.draw()
                assertEquals(listOf(Draw(wrapper, 64, 48), Released, Draw(wrapper, 48, 64)), screen.events)
            }
        }
    }

    private fun withGlContext(test: (GlContext) -> Unit) {
        val gl = GlContext()
        try {
            gl.useWithoutSurface()
            assertNotNull(GLES30.glGetString(GLES30.GL_VERSION))
            test(gl)
        } finally {
            gl.release()
            gl.destroy()
        }
    }

    private fun <T> onMain(block: () -> T): T {
        val task = FutureTask<T> { block() }
        instrumentation.runOnMainSync(task)
        return task.get()
    }

    private inner class Screen(private val gl: GlContext) {
        private val view = onMain { EmulatorSurfaceView(app) }
        private lateinit var holder: SurfaceHolder
        val events = mutableListOf<Event>()

        init {
            view.setSurfaceRenderer(object : SurfaceRenderer() {
                override fun doFrame(
                    glContext: GlContext,
                    surfaceView: SurfaceView,
                    surface: Surface?,
                    surfaceWidth: Int,
                    surfaceHeight: Int,
                    renderer: EmulatorRenderer?,
                    presentFrameWrapper: PresentFrameWrapper,
                ) {
                    events.add(if (surface == null) Released else Draw(surface, surfaceWidth, surfaceHeight))
                }

                override fun stop(glContext: GlContext) {
                    events.add(Released)
                }
            }, gl)
        }

        fun create(target: Surface) = onMain {
            holder = object : SurfaceHolder by view.holder {
                override fun getSurface(): Surface = target
            }
            view.surfaceCreated(holder)
        }

        fun create(target: Surface, width: Int, height: Int) {
            create(target)
            resize(width, height)
        }

        fun resize(width: Int, height: Int) = onMain {
            view.surfaceChanged(holder, PixelFormat.RGBA_8888, width, height)
        }

        fun destroy() = onMain { view.surfaceDestroyed(holder) }

        fun draw() = view.doFrame(gl, frame)
    }

    private sealed interface Event
    private object Released : Event
    private data class Draw(val surface: Surface, val width: Int, val height: Int) : Event
}
