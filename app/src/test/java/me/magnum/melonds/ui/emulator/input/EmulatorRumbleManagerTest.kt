package me.magnum.melonds.ui.emulator.input

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.magnum.melonds.common.vibration.VibratorDelegate
import me.magnum.melonds.ui.emulator.model.RumbleEvent
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EmulatorRumbleManagerTest {
    private class Rig(private val scope: TestScope, fallback: String? = "phone") {
        val commands = mutableListOf<String>()
        val pads = MutableStateFlow(emptyList<String>())
        val events = MutableSharedFlow<RumbleEvent>(extraBufferCapacity = 100)
        var clockOffset = 0L
        private val manager = EmulatorRumbleManager(pads, fallback, { scope.currentTime + clockOffset }) { id ->
            object : VibratorDelegate {
                override fun supportsVibration() = true
                override fun supportsVibrationAmplitude() = false
                override fun vibrate(duration: Int, amplitude: Int) = error("Unexpected one-shot")
                override fun startVibrating() { commands.add("+$id") }
                override fun stopVibrating() { commands.add("-$id") }
            }
        }

        fun resume() = scope.backgroundScope.launch { manager.run(events) }.also { scope.runCurrent() }

        fun pulse() {
            events.tryEmit(RumbleEvent.RumbleStop)
            events.tryEmit(RumbleEvent.RumbleStart(16))
            scope.runCurrent()
        }
    }

    @Test
    fun replacementDuringContinuousPulsesPreservesSilenceDeadline() = runTest {
        val rig = Rig(this)
        rig.pads.value = listOf("A")
        rig.resume()
        rig.pulse()
        advanceTimeBy(16)
        rig.pulse()
        advanceTimeBy(16)
        rig.pads.value = listOf("B")
        runCurrent()
        assertEquals(listOf("+A", "-A", "+B"), rig.commands)
        rig.pulse()
        advanceTimeBy(16)
        rig.pulse()
        advanceTimeBy(49)
        runCurrent()
        assertEquals(listOf("+A", "-A", "+B"), rig.commands)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("+A", "-A", "+B", "-B"), rig.commands)
    }

    @Test
    fun onlyChangesMotorsThatJoinOrLeaveTheActiveSet() = runTest {
        val rig = Rig(this)
        rig.resume()
        rig.pulse()
        rig.pads.value = listOf("A")
        runCurrent()
        rig.pads.value = listOf("A", "B", "A")
        runCurrent()
        rig.pads.value = listOf("B")
        runCurrent()
        rig.pads.value = emptyList()
        runCurrent()
        assertEquals(listOf("+phone", "-phone", "+A", "+B", "-A", "-B", "+phone"), rig.commands)
    }

    @Test
    fun cancellationReleasesRepeatedEffectAndResumeRequiresFreshPulse() = runTest {
        val rig = Rig(this)
        val first = rig.resume()
        rig.pulse()
        advanceTimeBy(10)
        first.cancel()
        rig.pads.value = listOf("B")
        runCurrent()
        rig.pulse()
        val second = rig.resume()
        assertEquals(listOf("+phone", "-phone"), rig.commands)
        advanceTimeBy(10)
        rig.pulse()
        advanceTimeBy(30)
        runCurrent()
        assertEquals(listOf("+phone", "-phone", "+B"), rig.commands)
        second.cancel()
        runCurrent()
        assertEquals(listOf("+phone", "-phone", "+B", "-B"), rig.commands)
        rig.pads.value = emptyList()
        rig.pulse()
        advanceTimeBy(100)
        runCurrent()
        assertEquals(listOf("+phone", "-phone", "+B", "-B"), rig.commands)
    }

    @Test
    fun queuedStartCannotEscapeCancelledCollection() = runTest {
        val rig = Rig(this)
        val first = rig.resume()
        rig.events.tryEmit(RumbleEvent.RumbleStart(16))
        first.cancel()
        rig.resume()
        advanceTimeBy(60)
        runCurrent()
        assertEquals(emptyList<String>(), rig.commands)
    }

    @Test
    fun delayedControllerCallbackCannotTransferExpiredPulse() = runTest {
        val rig = Rig(this, fallback = null)
        rig.resume()
        rig.pulse()
        rig.clockOffset = 50 // The main thread has not yet run the scheduled timeout.
        rig.pads.value = listOf("A")
        runCurrent()
        assertEquals(emptyList<String>(), rig.commands)
        rig.pulse()
        advanceTimeBy(50)
        runCurrent()
        assertEquals(listOf("+A", "-A"), rig.commands)
    }

    @Test
    fun stopAloneNeverStartsAndLastStopExtendsAnActiveBurst() = runTest {
        val rig = Rig(this)
        rig.resume()
        rig.events.tryEmit(RumbleEvent.RumbleStop)
        runCurrent()
        rig.pads.value = listOf("A")
        runCurrent()
        assertEquals(emptyList<String>(), rig.commands)
        rig.pulse()
        advanceTimeBy(16)
        rig.events.tryEmit(RumbleEvent.RumbleStop)
        runCurrent()
        advanceTimeBy(49)
        runCurrent()
        assertEquals(listOf("+A"), rig.commands)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("+A", "-A"), rig.commands)
    }
}
