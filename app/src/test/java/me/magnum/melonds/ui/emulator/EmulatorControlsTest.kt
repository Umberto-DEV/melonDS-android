package me.magnum.melonds.ui.emulator

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import me.magnum.melonds.domain.model.Input
import me.magnum.melonds.ui.emulator.input.MelonTouchHandler
import org.junit.Assert.*
import org.junit.Test

class EmulatorControlsTest {
    private val events = mutableListOf<Boolean>()
    private val touch = MelonTouchHandler { events.add(it) }

    private class Panel : SoftInputPanel {
        var visible = true
        override fun setSoftInputVisibility(visible: Boolean) {
            this.visible = visible
        }
    }

    private fun controls(store: ViewModelStore): EmulatorControlsViewModel =
        ViewModelProvider(store, ViewModelProvider.NewInstanceFactory())[EmulatorControlsViewModel::class.java]

    @Test fun reconnectAndActivityRecreationRestoreHiddenControlsBeforeNextToggle() {
        val store = ViewModelStore()
        val first = controls(store)
        val primary = Panel()
        first.toggleControls(primary, null)
        assertFalse(primary.visible)
        val external = Panel()
        first.attach(external)
        first.attach(external)
        assertFalse(external.visible)

        val recreated = controls(store)
        val newPrimary = Panel()
        val newExternal = Panel()
        recreated.attach(newPrimary)
        recreated.attach(newExternal)
        assertFalse(newPrimary.visible)
        assertFalse(newExternal.visible)
        recreated.toggleControls(newPrimary, newExternal)
        assertTrue(newPrimary.visible)
        assertTrue(newExternal.visible)
        assertFalse(external.visible)
        store.clear()
    }

    @Test fun recreationKeepsTheSameTouchOwnerButANewSessionDoesNot() {
        val store = ViewModelStore()
        val original = controls(store).touch
        assertSame(original, controls(store).touch)
        store.clear()
        assertNotSame(original, controls(store).touch)
        store.clear()
    }

    @Test fun sleepWakePairsAreIdempotentAndOrdinaryResumeDoesNothing() {
        touch.setScreenOff(false)
        touch.setScreenOff(true)
        touch.setScreenOff(true)
        touch.setScreenOff(false)
        touch.setScreenOff(false)
        assertEquals(listOf(true, false), events)
    }

    @Test fun automaticWakeDoesNotOpenAManuallyClosedLid() {
        touch.onKeyPress(Input.HINGE)
        touch.onKeyReleased(Input.HINGE)
        touch.setScreenOff(true)
        touch.setScreenOff(false)
        assertEquals(listOf(true), events)
        touch.onKeyPress(Input.HINGE)
        assertEquals(listOf(true, false), events)
    }

    @Test fun aLateManualCloseDoesNotDuplicateTheAutomaticClose() {
        touch.setScreenOff(true)
        touch.onKeyPress(Input.HINGE)
        touch.setScreenOff(false)
        assertEquals(listOf(true), events)
        touch.onKeyPress(Input.HINGE)
        assertEquals(listOf(true, false), events)
    }

    @Test fun replacingTheSessionDiscardsBothOwnersWithoutSendingAnOpen() {
        touch.onKeyPress(Input.HINGE)
        touch.setScreenOff(true)
        touch.resetLidForNewSession()
        touch.setScreenOff(false)
        assertEquals(listOf(true), events)
        touch.setScreenOff(true)
        touch.setScreenOff(false)
        assertEquals(listOf(true, true, false), events)
    }
}
