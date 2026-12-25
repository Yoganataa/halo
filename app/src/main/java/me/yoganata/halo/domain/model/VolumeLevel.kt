package me.yoganata.halo.domain.model

import kotlin.math.roundToInt

/** Media stream volume snapshot. Values are clamped so a bad HAL reading cannot break the UI. */
data class VolumeLevel(
    val level: Int,
    val maxLevel: Int,
    val isMuted: Boolean = false,
) {
    private val safeMax: Int get() = maxLevel.coerceAtLeast(0)
    private val effectiveLevel: Int get() = if (isMuted) 0 else level.coerceIn(0, safeMax)

    val fraction: Float
        get() = if (safeMax == 0) 0f else effectiveLevel.toFloat() / safeMax

    val percent: Int
        get() = (fraction * 100f).roundToInt().coerceIn(0, 100)
}
