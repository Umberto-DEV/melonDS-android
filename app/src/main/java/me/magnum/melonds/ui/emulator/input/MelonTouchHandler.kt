package me.magnum.melonds.ui.emulator.input

import me.magnum.melonds.MelonEmulator
import me.magnum.melonds.domain.model.Input
import me.magnum.melonds.domain.model.Point

class MelonTouchHandler(
    private val sendLidState: (Boolean) -> Unit = { closed ->
        if (closed) MelonEmulator.onInputDown(Input.HINGE) else MelonEmulator.onInputUp(Input.HINGE)
    },
) : IInputListener {
    private var manualLidClosed = false
    private var screenOff = false

    override fun onKeyPress(key: Input) {
        if (key == Input.HINGE) {
            manualLidClosed = !manualLidClosed
            if (!screenOff) sendLidState(manualLidClosed)
        } else {
            MelonEmulator.onInputDown(key)
        }
    }

    override fun onKeyReleased(key: Input) {
        if (key != Input.HINGE) {
            MelonEmulator.onInputUp(key)
        }
    }

    override fun onTouch(point: Point) {
        MelonEmulator.onScreenTouch(point.x, point.y)
    }

    override fun onScreenRelease() {
        MelonEmulator.onScreenRelease()
    }

    fun setScreenOff(off: Boolean) {
        if (screenOff == off) return
        screenOff = off
        if (!manualLidClosed) sendLidState(off)
    }

    // A replacement emulator starts with an open lid. Sending a synthetic
    // release would also raise the native lid-open interrupt.
    fun resetLidForNewSession() {
        manualLidClosed = false
        screenOff = false
    }
}
