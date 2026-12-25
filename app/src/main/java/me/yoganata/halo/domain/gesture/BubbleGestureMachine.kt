package me.yoganata.halo.domain.gesture

import kotlin.math.hypot

enum class GesturePhase {
    IDLE,
    PENDING,
    DRAGGING,
    VOLUME,
}

object GestureDefaults {
    const val HOLD_DURATION_MS = 400L
    const val VOLUME_STEP_DP = 16f
}

data class GestureConfig(
    val touchSlopPx: Float,
    val holdDurationMs: Long = GestureDefaults.HOLD_DURATION_MS,
    val volumeStepPx: Float,
)

sealed interface GestureEffect {
    data object Tap : GestureEffect
    data class DragStarted(val x: Float, val y: Float) : GestureEffect
    data class DragMoved(val x: Float, val y: Float) : GestureEffect
    data class DragEnded(val x: Float, val y: Float) : GestureEffect
    data object DragCancelled : GestureEffect
    data object VolumeStarted : GestureEffect
    data class VolumeStep(val delta: Int) : GestureEffect
    data object VolumeEnded : GestureEffect
    data object Cancelled : GestureEffect
}

/**
 * Touch state machine for the bubble: tap opens and closes the bloom panel, drag moves it, and a
 * 400 ms hold opens the quick volume rail.
 *
 * Pure Kotlin with no Android types so the thresholds are unit-testable. Coordinates are raw
 * screen pixels:
 *  - move past touch slop before the hold fires -> drag;
 *  - hold fires at 400 ms -> volume mode; the rail appears immediately with the finger's current
 *    Y as the anchor;
 *  - volume changes one step per 16 dp of vertical travel from the anchor (up = raise);
 *  - release before the hold fires -> tap; release after it ends volume.
 */
class BubbleGestureMachine(private val config: GestureConfig) {

    var phase: GesturePhase = GesturePhase.IDLE
        private set

    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var downTimeMs = 0L
    private var volumeAnchorY = 0f
    private var lastVolumeStep = 0

    fun onDown(x: Float, y: Float, timeMs: Long): List<GestureEffect> {
        phase = GesturePhase.PENDING
        downX = x
        downY = y
        lastY = y
        downTimeMs = timeMs
        lastVolumeStep = 0
        return emptyList()
    }

    fun onMove(x: Float, y: Float): List<GestureEffect> {
        lastY = y
        return when (phase) {
            GesturePhase.IDLE -> emptyList()

            GesturePhase.PENDING -> {
                if (hypot(x - downX, y - downY) > config.touchSlopPx) {
                    phase = GesturePhase.DRAGGING
                    listOf(GestureEffect.DragStarted(x, y))
                } else {
                    emptyList()
                }
            }

            GesturePhase.DRAGGING -> listOf(GestureEffect.DragMoved(x, y))

            GesturePhase.VOLUME -> {
                val delta = consumeVolumeDelta(y)
                if (delta != 0) listOf(GestureEffect.VolumeStep(delta)) else emptyList()
            }
        }
    }

    /**
     * Called by the host's hold timer. Does nothing before [GestureConfig.holdDurationMs] or
     * when the pointer has already turned into a drag/tap. The current finger Y becomes the
     * volume anchor so the rail does not jump if the touch landed off-centre.
     */
    fun onHoldElapsed(nowMs: Long): List<GestureEffect> {
        if (phase != GesturePhase.PENDING) return emptyList()
        if (nowMs - downTimeMs < config.holdDurationMs) return emptyList()
        phase = GesturePhase.VOLUME
        volumeAnchorY = lastY
        lastVolumeStep = 0
        return listOf(GestureEffect.VolumeStarted)
    }

    fun onUp(x: Float, y: Float): List<GestureEffect> {
        lastY = y
        val effects = when (phase) {
            GesturePhase.IDLE -> return emptyList()

            GesturePhase.PENDING -> listOf(GestureEffect.Tap)

            GesturePhase.DRAGGING -> listOf(GestureEffect.DragEnded(x, y))

            GesturePhase.VOLUME -> {
                val delta = consumeVolumeDelta(y)
                buildList {
                    if (delta != 0) add(GestureEffect.VolumeStep(delta))
                    add(GestureEffect.VolumeEnded)
                }
            }
        }
        reset()
        return effects
    }

    fun onCancel(): List<GestureEffect> {
        val effect = when (phase) {
            GesturePhase.IDLE -> null
            GesturePhase.PENDING -> GestureEffect.Cancelled
            GesturePhase.DRAGGING -> GestureEffect.DragCancelled
            GesturePhase.VOLUME -> GestureEffect.VolumeEnded
        }
        reset()
        return listOfNotNull(effect)
    }

    private fun reset() {
        phase = GesturePhase.IDLE
        lastVolumeStep = 0
    }

    private fun consumeVolumeDelta(rawY: Float): Int {
        val steps = ((volumeAnchorY - rawY) / config.volumeStepPx).toInt()
        val delta = steps - lastVolumeStep
        if (delta != 0) lastVolumeStep = steps
        return delta
    }
}
