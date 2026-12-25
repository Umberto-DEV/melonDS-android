package me.magnum.melonds.ui.emulator.input

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.Vibrator
import androidx.core.content.getSystemService
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.magnum.melonds.common.vibration.Api26VibratorDelegate
import me.magnum.melonds.common.vibration.OldVibratorDelegate
import me.magnum.melonds.common.vibration.VibratorDelegate
import me.magnum.melonds.ui.emulator.model.RumbleEvent

internal class EmulatorRumbleManager<T : Any>(
    private val controllers: Flow<List<T>>,
    private val fallback: T?,
    private val now: () -> Long,
    private val delegate: (T) -> VibratorDelegate,
) {
    companion object {
        private const val SILENCE_MS = 50L

        fun create(context: Context, manager: ConnectedControllerManager): EmulatorRumbleManager<Vibrator> {
            val motors = manager.managedControllers.map { devices ->
                devices.mapNotNull { device ->
                    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        device.vibratorManager.defaultVibrator
                    } else {
                        device.vibrator
                    }
                    vibrator.takeIf { it.hasVibrator() }
                }
            }
            val fallback = context.getSystemService<Vibrator>()?.takeIf { it.hasVibrator() }
            return EmulatorRumbleManager(motors, fallback, SystemClock::uptimeMillis) { vibrator ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Api26VibratorDelegate(vibrator)
                } else {
                    OldVibratorDelegate(vibrator)
                }
            }
        }
    }

    // One main-thread collection per RESUMED interval. Keep the handle that started
    // each repeating effect so that only departing motors receive a cancellation.
    suspend fun run(events: Flow<RumbleEvent>) = coroutineScope {
        val active = mutableMapOf<T, VibratorDelegate>()
        var targets = emptySet<T>()
        var deadline = 0L
        var timer: Job? = null

        fun drive(requested: Set<T>) {
            val iterator = active.iterator()
            while (iterator.hasNext()) {
                val (motor, output) = iterator.next()
                if (motor !in requested) {
                    output.stopVibrating()
                    iterator.remove()
                }
            }
            for (motor in requested) {
                if (motor !in active) {
                    val output = delegate(motor)
                    active[motor] = output
                    output.startVibrating()
                }
            }
        }

        val tracking = launch(start = CoroutineStart.UNDISPATCHED) {
            controllers.collect { motors ->
                targets = motors.toSet().ifEmpty { setOfNotNull(fallback) }
                drive(if (now() < deadline) targets else emptySet())
            }
        }

        try {
            events.collect { event ->
                val time = now()
                // The Pak sends Stop/Start pairs on changes. Silence ends a burst.
                if (event !is RumbleEvent.RumbleStart && time >= deadline) return@collect
                deadline = time + SILENCE_MS
                if (timer == null) {
                    timer = launch {
                        var remaining = deadline - now()
                        while (remaining > 0) {
                            delay(remaining)
                            remaining = deadline - now()
                        }
                        drive(emptySet())
                        timer = null
                    }
                }
                drive(targets)
            }
        } finally {
            tracking.cancel()
            timer?.cancel()
            drive(emptySet())
        }
    }
}
