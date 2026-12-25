package me.yoganata.halo.domain.bloom

import me.yoganata.halo.domain.bubble.BubbleBounds
import me.yoganata.halo.domain.bubble.BubblePoint
import me.yoganata.halo.domain.model.BubbleSide
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

data class BloomTarget(
    val actionIndex: Int,
    val center: BubblePoint,
    val angleDegrees: Float,
)

data class BloomLayout(
    val pivot: BubblePoint,
    val targets: List<BloomTarget>,
    val gaugeCenter: BubblePoint,
)

/** Bounded, screen-absolute window rect for the separate bloom overlay. */
data class BloomWindowBounds(
    val leftPx: Int,
    val topPx: Int,
    val widthPx: Int,
    val heightPx: Int,
)

/**
 * Pure layout math for the radial bloom. It mirrors Xiaomi's OvalPanelLayout: actions sit on a
 * half-circle arc (radius 0.635 x 150dp = 95.25dp) around the bubble, spread with the same
 * 0.18 extra-degree offset per slot as Quick Ball. Angles are relative to the inward horizontal
 * axis. The fan mirrors for a bubble docked on the left, and the pivot shifts vertically when
 * the bubble sits close to the top or bottom so every 52dp disc stays inside the safe area.
 */
object BloomGeometry {
    private const val DEGREE_OFFSET = 0.18f
    private const val HALF_TURN = 180f

    fun anglesFor(actionCount: Int): List<Float> {
        val count = actionCount.coerceIn(0, BloomDefaults.MAX_ACTIONS)
        if (count == 0) return emptyList()
        val step = HALF_TURN / count
        val center = (count - 1) / 2f
        return List(count) { index ->
            step * (index + 0.5f + DEGREE_OFFSET * (index - center)) - 90f
        }
    }

    fun layout(
        bubbleCenter: BubblePoint,
        side: BubbleSide,
        bounds: BubbleBounds,
        actionCount: Int,
        radiusPx: Float,
        iconRadiusPx: Float,
        edgeMarginPx: Float,
        gaugeInsetPx: Float,
        gaugeHalfWidthPx: Float,
        gaugeHalfHeightPx: Float,
    ): BloomLayout {
        val angles = anglesFor(actionCount)
        val inwardSign = if (side == BubbleSide.LEFT) 1f else -1f

        val safeLeft = edgeMarginPx + iconRadiusPx
        val safeRight = max(safeLeft, bounds.screenWidthPx - edgeMarginPx - iconRadiusPx)
        val safeTop = bounds.topInsetPx + edgeMarginPx + iconRadiusPx
        val safeBottom = max(
            safeTop,
            bounds.screenHeightPx - bounds.bottomInsetPx - edgeMarginPx - iconRadiusPx,
        )

        val maxVerticalReach = angles.maxOfOrNull { angle ->
            abs(sin(Math.toRadians(angle.toDouble()))).toFloat() * radiusPx
        } ?: 0f
        val minPivotY = safeTop + maxVerticalReach
        val maxPivotY = max(minPivotY, safeBottom - maxVerticalReach)
        val pivotY = if (minPivotY <= maxPivotY) {
            bubbleCenter.y.coerceIn(minPivotY, maxPivotY)
        } else {
            (safeTop + safeBottom) / 2f
        }
        val pivot = BubblePoint(bubbleCenter.x, pivotY)

        val targets = angles.mapIndexed { index, angle ->
            val radians = Math.toRadians(angle.toDouble())
            val rawX = pivot.x + inwardSign * radiusPx * cos(radians).toFloat()
            val rawY = pivot.y + radiusPx * sin(radians).toFloat()
            BloomTarget(
                actionIndex = index,
                center = BubblePoint(
                    x = rawX.coerceIn(safeLeft, safeRight),
                    y = rawY.coerceIn(safeTop, safeBottom),
                ),
                angleDegrees = angle,
            )
        }

        val gaugeSafeTop = bounds.topInsetPx + edgeMarginPx + gaugeHalfHeightPx
        val gaugeSafeBottom = bounds.screenHeightPx - bounds.bottomInsetPx - edgeMarginPx - gaugeHalfHeightPx
        val gaugeY = if (gaugeSafeTop <= gaugeSafeBottom) {
            bubbleCenter.y.coerceIn(gaugeSafeTop, gaugeSafeBottom)
        } else {
            (gaugeSafeTop + gaugeSafeBottom) / 2f
        }
        val gaugeSafeLeft = edgeMarginPx + gaugeHalfWidthPx
        val gaugeSafeRight = max(gaugeSafeLeft, bounds.screenWidthPx - edgeMarginPx - gaugeHalfWidthPx)
        val gaugeCenter = BubblePoint(
            x = (bubbleCenter.x + inwardSign * gaugeInsetPx).coerceIn(gaugeSafeLeft, gaugeSafeRight),
            y = gaugeY,
        )

        return BloomLayout(pivot = pivot, targets = targets, gaugeCenter = gaugeCenter)
    }

    /**
     * Smallest screen-aligned rectangle that holds the pivot, every 52dp disc, and the volume
     * rail. Coordinates are rounded outward so nothing clips at fractional pixels.
     */
    fun windowBounds(
        layout: BloomLayout,
        gaugeHalfWidthPx: Float,
        gaugeHalfHeightPx: Float,
        iconRadiusPx: Float,
        paddingPx: Float,
        screenWidthPx: Int,
        screenHeightPx: Int,
    ): BloomWindowBounds {
        var minX = minOf(layout.gaugeCenter.x - gaugeHalfWidthPx, layout.pivot.x)
        var maxX = maxOf(layout.gaugeCenter.x + gaugeHalfWidthPx, layout.pivot.x)
        var minY = minOf(layout.gaugeCenter.y - gaugeHalfHeightPx, layout.pivot.y)
        var maxY = maxOf(layout.gaugeCenter.y + gaugeHalfHeightPx, layout.pivot.y)

        val extent = iconRadiusPx + paddingPx
        layout.targets.forEach { target ->
            minX = minOf(minX, target.center.x - extent)
            maxX = maxOf(maxX, target.center.x + extent)
            minY = minOf(minY, target.center.y - extent)
            maxY = maxOf(maxY, target.center.y + extent)
        }
        minX -= paddingPx
        maxX += paddingPx
        minY -= paddingPx
        maxY += paddingPx

        val screenWidth = screenWidthPx.coerceAtLeast(1)
        val screenHeight = screenHeightPx.coerceAtLeast(1)
        val left = floor(minX).toInt().coerceIn(0, screenWidth - 1)
        val right = ceil(maxX).toInt().coerceIn(left + 1, screenWidth)
        val top = floor(minY).toInt().coerceIn(0, screenHeight - 1)
        val bottom = ceil(maxY).toInt().coerceIn(top + 1, screenHeight)
        return BloomWindowBounds(
            leftPx = left,
            topPx = top,
            widthPx = right - left,
            heightPx = bottom - top,
        )
    }
}
