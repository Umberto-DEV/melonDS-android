package me.magnum.melonds.ui.emulator.input

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import me.magnum.melonds.domain.model.ControllerConfiguration
import me.magnum.melonds.domain.model.Input
import me.magnum.melonds.domain.model.InputConfig
import kotlin.math.absoluteValue

class InputProcessor(private val controllerConfiguration: ControllerConfiguration, private val systemInputListener: IInputListener, private val frontendInputListener: IInputListener) : INativeInputListener {

    private val axisStates: Map<Axis, AxisState>
    private val keyCombinations: List<Pair<Input, InputConfig.Assignment.Key>>
    // A key completing a combo has no standalone press to undo. Earlier keys may have one.
    private val pressedKeys = mutableMapOf<Int, Input?>()
    private val activeKeyCombinations = mutableMapOf<InputConfig.Assignment.Key, Input>()
    private val activeInputCounts = mutableMapOf<Input, Int>()

    init {
        val assignments = controllerConfiguration.inputMapper.flatMap { inputConfig ->
            listOf(inputConfig.assignment, inputConfig.altAssignment)
                .map { inputConfig.input to it }
        }

        val axis = assignments.mapNotNull { (_, assignment) ->
            (assignment as? InputConfig.Assignment.Axis)?.let {
                Axis(it.deviceId, it.axisCode, it.direction)
            }
        }

        axisStates = axis.associateWith { AxisState(0f, false) }
        keyCombinations = assignments.mapNotNull { (input, assignment) ->
            (assignment as? InputConfig.Assignment.Key)
                ?.takeIf { it.modifierKeyCodes.isNotEmpty() }
                ?.let { input to it }
        }
    }

    override fun onKeyEvent(keyEvent: KeyEvent): Boolean {
        val key = keyEvent.keyCode
        when (keyEvent.action) {
            KeyEvent.ACTION_DOWN -> {
                if (keyEvent.repeatCount > 0 || key in pressedKeys) {
                    return keyToInput(key) != null || keyIsInCombination(key)
                }

                pressedKeys[key] = null
                keyCombinationToInput(keyEvent.deviceId, key)?.let { (input, assignment) ->
                    activeKeyCombinations[assignment] = input
                    dispatchInputPressed(input)
                    return true
                }
                val input = keyToInput(key) ?: return keyIsInCombination(key)
                pressedKeys[key] = input
                dispatchInputPressed(input)
                return true
            }
            KeyEvent.ACTION_UP -> {
                val standalone = pressedKeys.remove(key)
                val completed = activeKeyCombinations.keys.filter { key in it.keyCodes }
                for (assignment in completed) {
                    activeKeyCombinations.remove(assignment)?.let(::dispatchInputReleased)
                }
                standalone?.let(::dispatchInputReleased)
                return standalone != null || completed.isNotEmpty() ||
                    keyToInput(key) != null || keyIsInCombination(key)
            }
        }
        return keyIsInCombination(key)
    }

    // Focus loss can swallow key-up and neutral-axis events. Release what was actually
    // dispatched and reset every physical-input state so the next press starts fresh.
    fun clearPressedKeys() {
        pressedKeys.clear()
        activeKeyCombinations.clear()
        axisStates.values.forEach {
            it.active = false
            it.value = 0f
        }
        val released = activeInputCounts.keys.toList()
        activeInputCounts.clear()
        released.forEach(::notifyInputReleased)
    }

    override fun onMotionEvent(motionEvent: MotionEvent): Boolean {
        if (motionEvent.isFromSource(InputDevice.SOURCE_CLASS_JOYSTICK)) {
            val deviceAxis = axisStates.filterKeys { it.deviceId == null || it.deviceId == motionEvent.deviceId }
            deviceAxis.forEach {
                val axis = it.key
                val axisState = it.value

                val newValue = motionEvent.getAxisValue(axis.axisCode)
                val clampedValue = when (axis.direction) {
                    InputConfig.Assignment.Axis.Direction.POSITIVE -> newValue.coerceAtLeast(0f)
                    InputConfig.Assignment.Axis.Direction.NEGATIVE -> newValue.coerceAtMost(0f)
                }

                if (axisState.shouldToggleFor(newValue = clampedValue)) {
                    controllerConfiguration.axisToInput(axis.axisCode, axis.direction)?.let { input ->
                        if (axisState.active) {
                            axisState.active = false
                            dispatchInputReleased(input)
                        } else {
                            axisState.active = true
                            dispatchInputPressed(input)
                        }
                    }
                }
                axisState.value = clampedValue
            }
            return deviceAxis.isNotEmpty()
        } else {
            return false
        }
    }

    private data class Axis(
        val deviceId: Int?,
        val axisCode: Int,
        val direction: InputConfig.Assignment.Axis.Direction,
    )

    private data class AxisState(
        var value: Float,
        var active: Boolean,
    ) {
        fun shouldToggleFor(newValue: Float): Boolean {
            return if (active) {
                newValue.absoluteValue < 0.5f
            } else {
                newValue.absoluteValue >= 0.5f
            }
        }
    }

    private fun keyCombinationToInput(deviceId: Int, key: Int): Pair<Input, InputConfig.Assignment.Key>? {
        return keyCombinations
            .filter { (_, assignment) ->
                val keys = assignment.keyCodes
                (assignment.deviceId == null || assignment.deviceId == deviceId) &&
                    key in keys && pressedKeys.keys.containsAll(keys)
            }
            .maxByOrNull { (_, assignment) -> assignment.modifierKeyCodes.size }
    }

    private fun keyIsInCombination(keyCode: Int): Boolean {
        return keyCombinations.any { (_, assignment) -> assignment.keyCodes.contains(keyCode) }
    }

    private fun keyToInput(keyCode: Int): Input? {
        return controllerConfiguration.inputMapper.firstOrNull { config ->
            listOf(config.assignment, config.altAssignment).any { assignment ->
                (assignment as? InputConfig.Assignment.Key)?.let {
                    it.keyCode == keyCode && it.modifierKeyCodes.isEmpty()
                } == true
            }
        }?.input
    }

    private fun dispatchInputPressed(input: Input) {
        // An axis, a key and a combo can independently hold the same logical input.
        val count = activeInputCounts[input] ?: 0
        activeInputCounts[input] = count + 1
        if (count != 0) return
        if (input.isSystemInput) {
            systemInputListener.onKeyPress(input)
        } else {
            frontendInputListener.onKeyPress(input)
        }
    }

    private fun dispatchInputReleased(input: Input) {
        val count = activeInputCounts[input] ?: return
        if (count > 1) {
            activeInputCounts[input] = count - 1
            return
        }
        activeInputCounts.remove(input)
        notifyInputReleased(input)
    }

    private fun notifyInputReleased(input: Input) {
        if (input.isSystemInput) {
            systemInputListener.onKeyReleased(input)
        } else {
            frontendInputListener.onKeyReleased(input)
        }
    }
}
