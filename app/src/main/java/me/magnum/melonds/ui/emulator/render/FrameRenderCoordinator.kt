package me.magnum.melonds.ui.emulator.render

import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Message
import me.magnum.melonds.MelonDSAndroidInterface
import me.magnum.melonds.MelonEmulator
import me.magnum.melonds.domain.model.render.PresentFrameWrapper
import me.magnum.melonds.domain.model.render.RenderStrategy
import me.magnum.melonds.ui.emulator.EmulatorSurfaceView

// Pooled messages have two primitive arguments. Preserve the full deadline without a Bundle.
internal fun Handler.obtainFrameMessage(what: Int, deadlineNanos: Long?): Message {
    val deadline = deadlineNanos ?: 0L
    return obtainMessage(what, (deadline ushr 32).toInt(), deadline.toInt())
}

internal fun Message.frameDeadlineNanos(): Long =
    (arg1.toLong() shl 32) or (arg2.toLong() and 0xffffffffL)

class FrameRenderCoordinator internal constructor(private val glContext: GlContext) {

    constructor() : this(GlContext(MelonDSAndroidInterface.getEmulatorGlContext()))

    private val frontBufferSupported = FrontBufferCapability.isFrontBufferSupported()
    @Volatile private var currentRenderStrategy: RenderStrategy = computeEffectiveRenderStrategy(RenderStrategy.BACK_BUFFER_RENDERING)

    private val frameRenderThread = FrameRenderThread()
    private val presentFrameWrapper = PresentFrameWrapper()
    private val surfacesLock = Any()
    private val managedSurfaces = mutableListOf<EmulatorSurfaceView>()
    private val surfacesPendingRemoval = mutableListOf<EmulatorSurfaceView>()

    init {
        frameRenderThread.start()
    }

    fun setRenderStrategy(strategy: RenderStrategy) {
        val newRenderStrategy = computeEffectiveRenderStrategy(strategy)
        if (newRenderStrategy != currentRenderStrategy) {
            currentRenderStrategy = newRenderStrategy
            frameRenderThread.requestModeSwitch()
        }
    }

    fun addSurface(surface: EmulatorSurfaceView) {
        synchronized(surfacesLock) {
            surface.setSurfaceRenderer(createRendererForStrategy(currentRenderStrategy), glContext)
            managedSurfaces.add(surface)
        }
    }

    fun removeSurface(surface: EmulatorSurfaceView) {
        synchronized(surfacesLock) {
            if (managedSurfaces.remove(surface)) {
                surfacesPendingRemoval.add(surface)
                frameRenderThread.requestSurfaceDestruction()
            }
        }
    }

    fun renderFrame(frameDeadlineNanos: Long?) {
        frameRenderThread.requestFrameRender(frameDeadlineNanos)
    }

    fun stop() {
        frameRenderThread.requestStop()
        frameRenderThread.quitSafely()
        frameRenderThread.join()
    }

    private fun computeEffectiveRenderStrategy(strategy: RenderStrategy): RenderStrategy {
        return if (strategy == RenderStrategy.FRONT_BUFFER_RENDERING && frontBufferSupported) {
            RenderStrategy.FRONT_BUFFER_RENDERING
        } else {
            RenderStrategy.BACK_BUFFER_RENDERING
        }
    }

    private fun createRendererForStrategy(strategy: RenderStrategy): SurfaceRenderer {
        return if (strategy == RenderStrategy.FRONT_BUFFER_RENDERING && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SurfaceFrontRenderer()
        } else {
            SurfaceBackRenderer()
        }
    }

    private inner class FrameRenderThread : HandlerThread("FrameRenderThread") {

        @Volatile private var handler: Handler? = null
        @Volatile private var running = true
        private val renderStatistics = RenderStatistics()

        private val frameRenderCallback = object : FrameRenderCallback {
            override fun renderFrame(isValidFrame: Boolean, frameTextureId: Int) {
                val renderStart = System.nanoTime()

                presentFrameWrapper.apply {
                    this.isValidFrame = isValidFrame
                    this.textureId = frameTextureId
                }

                managedSurfaces.forEach {
                    it.doFrame(glContext, presentFrameWrapper)
                }

                val renderDuration = System.nanoTime() - renderStart
                renderStatistics.trackRenderEvent(renderDuration)
            }
        }

        override fun run() {
            try {
                super.run()
            } finally {
                // A stop can race onLooperPrepared, before any message can be posted.
                handler = null
                try {
                    synchronized(surfacesLock) {
                        managedSurfaces.forEach { it.stop(glContext) }
                        surfacesPendingRemoval.forEach { it.stop(glContext) }
                        managedSurfaces.clear()
                        surfacesPendingRemoval.clear()
                    }
                } finally {
                    glContext.release()
                    glContext.destroy()
                }
            }
        }

        override fun onLooperPrepared() {
            // JNI waits on the render fence before the first surface callback.
            glContext.useWithoutSurface()
            handler = object : Handler(looper) {
                override fun handleMessage(msg: Message) {
                    when (msg.what) {
                        MSG_RENDER_FRAME -> renderFrame(msg.frameDeadlineNanos())
                        MSG_DESTROY_SURFACES -> destroySurfaces()
                        MSG_RENDER_STRATEGY_SWITCH -> handleModeSwitch()
                    }
                }
            }
        }

        fun requestFrameRender(frameDeadlineNanos: Long?) {
            val target = handler ?: return
            target.removeMessages(MSG_RENDER_FRAME)
            target.obtainFrameMessage(MSG_RENDER_FRAME, frameDeadlineNanos).sendToTarget()
        }

        fun requestSurfaceDestruction() {
            handler?.removeMessages(MSG_DESTROY_SURFACES)
            handler?.sendEmptyMessage(MSG_DESTROY_SURFACES)
        }

        fun requestModeSwitch() {
            handler?.removeMessages(MSG_RENDER_STRATEGY_SWITCH)
            handler?.sendEmptyMessage(MSG_RENDER_STRATEGY_SWITCH)
        }

        fun requestStop() {
            running = false
        }

        private fun renderFrame(frameDeadlineNanos: Long) {
            if (!running)
                return

            synchronized(surfacesLock) {
                val deadline = if (frameDeadlineNanos > 0) {
                    // Use 2 times the average render duration to be safe. A large margin is required because only the CPU time is being measured and the GPU is performing
                    // additional work, which is not being measured. As a future improvement, GPU time can be taken into account as well to obtain a more accurate deadline
                    frameDeadlineNanos - (renderStatistics.getMeanRenderDurationNs() * 2f).toLong()
                } else {
                    0L
                }
                MelonEmulator.presentFrame(deadline, frameRenderCallback)
            }
        }

        private fun destroySurfaces() {
            synchronized(surfacesLock) {
                surfacesPendingRemoval.forEach {
                    it.stop(glContext)
                }
                surfacesPendingRemoval.clear()
            }
        }

        private fun handleModeSwitch() {
            synchronized(surfacesLock) {
                managedSurfaces.forEach { surface ->
                    surface.setSurfaceRenderer(createRendererForStrategy(currentRenderStrategy), glContext)
                }
            }
        }
    }

    private class RenderStatistics {
        private var meanRenderDurationNs = 0L
        private var collectedSamples = 0

        fun trackRenderEvent(durationNs: Long) {
            if (collectedSamples < 60) {
                collectedSamples++
            }

            meanRenderDurationNs = (meanRenderDurationNs * (collectedSamples - 1) + durationNs) / collectedSamples
        }

        fun getMeanRenderDurationNs(): Long {
            return meanRenderDurationNs
        }
    }

    private companion object {
        const val MSG_RENDER_FRAME = 1
        const val MSG_DESTROY_SURFACES = 2
        const val MSG_RENDER_STRATEGY_SWITCH = 3
    }
}