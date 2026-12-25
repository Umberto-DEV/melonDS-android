package me.magnum.melonds.impl.emulator

import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import me.magnum.melonds.domain.model.emulator.EmulatorEvent
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RumbleEventConflatorTest {
    @Test
    fun `identical start pulses are not deduplicated`() = runTest {
        val conflator = RumbleEventConflator()
        val observed = mutableListOf<EmulatorEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            conflator.events.take(2).toList(observed)
        }

        conflator.emit(EmulatorEvent.RumbleStart(16))
        conflator.emit(EmulatorEvent.RumbleStart(16))
        runCurrent()

        assertEquals(
            listOf(EmulatorEvent.RumbleStart(16), EmulatorEvent.RumbleStart(16)),
            observed,
        )
    }

    @Test
    fun `stalled subscriber retains only the last pair`() = runTest {
        val conflator = RumbleEventConflator()
        val observed = mutableListOf<EmulatorEvent>()
        backgroundScope.launch { conflator.events.toList(observed) }
        runCurrent()

        repeat(10_000) {
            conflator.emit(EmulatorEvent.RumbleStart(16))
            conflator.emit(EmulatorEvent.RumbleStop)
        }
        conflator.emit(EmulatorEvent.RumbleStart(32))
        runCurrent()

        assertEquals(listOf(EmulatorEvent.RumbleStop, EmulatorEvent.RumbleStart(32)), observed)
    }

    @Test
    fun `new session never replays previous game's start`() = runTest {
        val conflator = RumbleEventConflator()
        val first = backgroundScope.launch { conflator.events.collect {} }
        runCurrent()
        conflator.emit(EmulatorEvent.RumbleStart(16))
        runCurrent()
        first.cancel()
        runCurrent()

        val observed = mutableListOf<EmulatorEvent>()
        backgroundScope.launch { conflator.events.toList(observed) }
        runCurrent()
        conflator.emit(EmulatorEvent.RumbleStart(32))
        runCurrent()
        assertEquals(listOf(EmulatorEvent.RumbleStart(32)), observed)
    }
}
