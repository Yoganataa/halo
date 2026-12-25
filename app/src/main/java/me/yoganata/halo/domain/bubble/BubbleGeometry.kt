package me.yoganata.halo.domain.bubble

import me.yoganata.halo.domain.model.BubbleAnchor
import me.yoganata.halo.domain.model.BubbleDefaults
import me.yoganata.halo.domain.model.BubbleSide
import kotlin.math.min

/** Screen area available to the bubble, in pixels. */
data class BubbleBounds(
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val topInsetPx: Int,
    val bottomInsetPx: Int,
    val bubbleSizePx: Int,
    val edgeMarginPx: Int,
) {
    private val half: Float get() = bubbleSizePx / 2f

    val minCenterX: Float get() = edgeMarginPx + half
    val maxCenterX: Float get() = maxOf(minCenterX, screenWidthPx - edgeMarginPx - half)
    val minCenterY: Float get() = topInsetPx + edgeMarginPx + half
    val maxCenterY: Float get() = maxOf(minCenterY, screenHeightPx - bottomInsetPx - edgeMarginPx - half)
}

data class BubblePoint(val x: Float, val y: Float)

/** Pure pixel math shared by drag handling, edge snapping and restoring the saved anchor. */
object BubbleGeometry {
    fun centerFor(anchor: BubbleAnchor, bounds: BubbleBounds): BubblePoint {
        val normalized = anchor.normalized()
        val x = if (normalized.side == BubbleSide.LEFT) bounds.minCenterX else bounds.maxCenterX
        val y = lerp(bounds.minCenterY, bounds.maxCenterY, normalized.yFraction)
        return BubblePoint(x, y)
    }

    fun clampCenter(point: BubblePoint, bounds: BubbleBounds): BubblePoint = BubblePoint(
        x = if (point.x.isFinite()) point.x.coerceIn(bounds.minCenterX, bounds.maxCenterX) else bounds.minCenterX,
        y = if (point.y.isFinite()) point.y.coerceIn(bounds.minCenterY, bounds.maxCenterY) else bounds.minCenterY,
    )

    /** Closest edge wins; the vertical fraction is measured inside the clamped travel range. */
    fun anchorFor(point: BubblePoint, bounds: BubbleBounds): BubbleAnchor {
        val clamped = clampCenter(point, bounds)
        val distanceToLeft = clamped.x - bounds.minCenterX
        val distanceToRight = bounds.maxCenterX - clamped.x
        val side = if (distanceToLeft <= distanceToRight) BubbleSide.LEFT else BubbleSide.RIGHT
        val span = bounds.maxCenterY - bounds.minCenterY
        val yFraction = if (span <= 0f) {
            BubbleDefaults.DEFAULT_Y_FRACTION
        } else {
            ((clamped.y - bounds.minCenterY) / span).coerceIn(0f, 1f)
        }
        return BubbleAnchor(side = side, yFraction = yFraction)
    }

    /** Top-left window coordinates for [WindowManager.LayoutParams.x] and `y`. */
    fun topLeft(center: BubblePoint, bubbleSizePx: Int): BubblePoint = BubblePoint(
        x = center.x - bubbleSizePx / 2f,
        y = center.y - bubbleSizePx / 2f,
    )

    /** Top-left of the narrow sidekick window: flush to the docked screen edge, same centre Y. */
    fun sideKickTopLeft(
        center: BubblePoint,
        side: BubbleSide,
        screenWidthPx: Int,
        widthPx: Int,
        heightPx: Int,
    ): BubblePoint = BubblePoint(
        x = if (side == BubbleSide.LEFT) 0f else (screenWidthPx - widthPx).coerceAtLeast(0).toFloat(),
        y = center.y - heightPx / 2f,
    )

    private fun lerp(start: Float, end: Float, fraction: Float): Float =
        start + (end - start) * min(1f, fraction.coerceAtLeast(0f))
}
