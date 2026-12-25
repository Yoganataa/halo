package me.yoganata.halo.ui.bubble

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.asin
import kotlin.math.min
import me.yoganata.halo.domain.model.BubbleDefaults

/**
 * Xiaomi Quick Ball palette taken 1:1 from the decompiled com.miui.touchassistant
 * 9.0.4.2.0 resources: 70% #2B2E33 circle/tile fills, #3CFFFFFF pressed disc,
 * #DDFFFFFF ring/cross, #FFFFFFFF icons and the #CCCCCC 60% sidekick arc. Only Halo's own
 * vector artwork is drawn.
 */
@Immutable
data class BubblePalette(
    val ball: Color,
    val glyph: Color,
    val bars: Color,
    val tile: Color,
    val tilePressed: Color,
    val icon: Color,
    val railTrack: Color,
    val railFill: Color,
    val pillBackground: Color,
    val pillForeground: Color,
    val sideKick: Color,
)

val XiaomiBubblePalette = BubblePalette(
    ball = Color(0xB32B2E33),
    glyph = Color(0xDDFFFFFF),
    bars = Color(0xFFFFFFFF),
    tile = Color(0xB32B2E33),
    tilePressed = Color(0x3CFFFFFF),
    icon = Color(0xFFFFFFFF),
    railTrack = Color(0xB32B2E33),
    railFill = Color(0xFFFFFFFF),
    pillBackground = Color(0xFFFFFFFF),
    pillForeground = Color(0xFF2B2E33),
    sideKick = Color(0x99CCCCCC),
)

/** Bright red recording palette used for the edge arc while screen or voice recording is active. */
val XiaomiRecordingBubblePalette = XiaomiBubblePalette.copy(
    ball = Color(0xFFE53935),
    sideKick = Color(0xFFE53935),
)

/**
 * Which Quick Ball glyph the bubble shows: closed ring while idle, the opened cross during
 * bloom, or Halo's volume bars while the volume rail is locked. Recording swaps the whole
 * bubble for the edge arc instead of a circle.
 */
enum class BubbleGlyphMode { IDLE, OPEN, VOLUME }

/** 50dp Xiaomi Quick Ball circle; scales cleanly for the onboarding hero preview. */
@Composable
fun BubbleGlyph(
    volumeFraction: Float,
    modifier: Modifier = Modifier,
    palette: BubblePalette = XiaomiBubblePalette,
    mode: BubbleGlyphMode = BubbleGlyphMode.IDLE,
) {
    val clampedTarget = volumeFraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    // Only the visible volume bars need a spring. While idle or in bloom mode the target is not
    // animated, so system volume changes from other apps never schedule bubble frames.
    val animatedVolume = remember { Animatable(0f) }
    LaunchedEffect(mode) {
        if (mode == BubbleGlyphMode.VOLUME) animatedVolume.snapTo(clampedTarget)
    }
    if (mode == BubbleGlyphMode.VOLUME) {
        LaunchedEffect(clampedTarget) {
            animatedVolume.animateTo(
                targetValue = clampedTarget,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }
    val expandedTarget = if (mode == BubbleGlyphMode.OPEN || mode == BubbleGlyphMode.VOLUME) 1f else 0f
    val openProgress by animateFloatAsState(
        targetValue = expandedTarget,
        animationSpec = tween(durationMillis = 200),
        label = "quickBallMorph",
    )
    val barsTarget = if (mode == BubbleGlyphMode.VOLUME) 1f else 0f
    val barsProgress by animateFloatAsState(
        targetValue = barsTarget,
        animationSpec = tween(durationMillis = 180),
        label = "quickBallBars",
    )

    Canvas(modifier = modifier) {
        val s = min(size.width, size.height)
        if (s <= 0f) return@Canvas
        val cx = size.width / 2f
        val cy = size.height / 2f
        val center = Offset(cx, cy)
        val ballRadius = s / 2f

        drawCircle(
            color = palette.ball,
            radius = ballRadius,
            center = center,
        )

        // Quick Ball vector: 400-unit viewport drawn at 48dp inside the 50dp circle.
        val unit = s * 0.96f / 400f

        val ringProgress = (1f - openProgress).coerceIn(0f, 1f)
        if (ringProgress > 0.001f) {
            drawCircle(
                color = palette.glyph.copy(alpha = palette.glyph.alpha * ringProgress),
                radius = 107f * unit * ringProgress,
                center = center,
                style = Stroke(width = 14f * unit),
            )
        }

        // Ring collapses while the two cross strokes expand from the centre.
        if (openProgress > 0.001f && mode != BubbleGlyphMode.VOLUME) {
            val reach = 40f * openProgress
            val crossColor = palette.glyph.copy(alpha = palette.glyph.alpha * openProgress)
            val stroke = 10f * unit
            drawLine(
                color = crossColor,
                start = Offset(cx - reach * unit, cy - reach * unit),
                end = Offset(cx + reach * unit, cy + reach * unit),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = crossColor,
                start = Offset(cx + reach * unit, cy - reach * unit),
                end = Offset(cx - reach * unit, cy + reach * unit),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }

        if (barsProgress > 0.001f) {
            val barSpacing = s * 0.088f
            val barStroke = s * 0.048f
            val maxBarHeight = s * 0.40f
            val levelFactor = 0.30f + 0.70f * animatedVolume.value
            val factors = floatArrayOf(0.46f, 0.73f, 1.00f, 0.73f, 0.46f)
            val shifts = floatArrayOf(-2f, -1f, 0f, 1f, 2f)
            val barColor = palette.bars.copy(alpha = palette.bars.alpha * barsProgress)
            factors.forEachIndexed { index, factor ->
                val height = (barStroke + (maxBarHeight - barStroke) * factor * levelFactor)
                    .coerceAtLeast(barStroke)
                val x = cx + shifts[index] * barSpacing
                drawLine(
                    color = barColor,
                    start = Offset(x, cy - height / 2f),
                    end = Offset(x, cy + height / 2f),
                    strokeWidth = barStroke,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}


/**
 * Xiaomi Quick Ball sidekick arc shown at the docked edge while the bubble is retracted.
 * Vector equivalent of the decompiled 22x108 sidekick asset (#CCCCCC at 60% alpha): a
 * 7.33dp x 36dp curved capsule drawn 2.9dp from the edge. No Xiaomi bitmap is bundled.
 */
@Composable
fun SideKickGlyph(
    leftDocked: Boolean,
    modifier: Modifier = Modifier,
    palette: BubblePalette = XiaomiBubblePalette,
) {
    Canvas(modifier = modifier) {
        val arcWidth = BubbleDefaults.SIDEKICK_ARC_WIDTH_DP.dp.toPx()
        val arcHeight = BubbleDefaults.SIDEKICK_ARC_HEIGHT_DP.dp.toPx()
        val edgeGap = BubbleDefaults.SIDEKICK_EDGE_GAP_DP.dp.toPx()
        if (arcWidth <= 0f || arcHeight <= 0f) return@Canvas
        val left = if (leftDocked) edgeGap else size.width - edgeGap - arcWidth
        val top = (size.height - arcHeight) / 2f

        val strokeWidth = arcHeight * (10f / 108f)
        val radius = arcHeight * (121f / 108f)
        val halfChord = arcHeight * (48.5f / 108f)
        val halfSweep = Math.toDegrees(asin((halfChord / radius).toDouble())).toFloat()
        val circleCenterX = arcWidth * 0.25f + radius
        val circleCenterY = arcHeight / 2f
        val arcTopLeft = Offset(circleCenterX - radius, circleCenterY - radius)
        val arcSize = Size(radius * 2f, radius * 2f)

        translate(left = left, top = top) {
            scale(
                scaleX = if (leftDocked) -1f else 1f,
                scaleY = 1f,
                pivot = Offset(arcWidth / 2f, arcHeight / 2f),
            ) {
                drawArc(
                    color = palette.sideKick,
                    startAngle = 180f - halfSweep,
                    sweepAngle = halfSweep * 2f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
        }
    }
}
