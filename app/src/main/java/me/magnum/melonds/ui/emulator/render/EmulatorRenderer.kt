package me.magnum.melonds.ui.emulator.render

import me.magnum.melonds.domain.model.render.PresentFrameWrapper
import me.magnum.melonds.ui.emulator.model.RuntimeRendererConfiguration

abstract class EmulatorRenderer {
    abstract fun updateRendererConfiguration(newRendererConfiguration: RuntimeRendererConfiguration?)
    abstract fun setLeftRotationEnabled(enabled: Boolean)

    // Window targets and hardware buffers can change independently of the GL context.
    // Called exclusively on the render thread, before onSurfaceChanged.
    private var resourceContext: GlContext? = null

    fun onSurfaceCreated(glContext: GlContext) {
        if (resourceContext === glContext) return
        createGlResources()
        resourceContext = glContext
    }

    protected abstract fun createGlResources()
    abstract fun onSurfaceChanged(width: Int, height: Int)
    abstract fun drawFrame(presentFrameWrapper: PresentFrameWrapper)
}