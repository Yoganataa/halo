package me.yoganata.halo.ui.bloom

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import me.yoganata.halo.R
import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.bloom.BloomDefaults
import me.yoganata.halo.domain.bloom.BloomLayout
import me.yoganata.halo.domain.bubble.BubblePoint
import me.yoganata.halo.domain.model.BubbleSide
import me.yoganata.halo.ui.AppShortcutState
import me.yoganata.halo.ui.appShortcutActionLabel
import me.yoganata.halo.ui.bubble.BubblePalette

enum class BloomStage { BLOOM, VOLUME }

/** Screen-absolute state for one bloom overlay presentation. */
data class BloomScene(
    val stage: BloomStage,
    val layout: BloomLayout,
    val origin: BubblePoint,
    val bubbleCenter: BubblePoint,
    val side: BubbleSide,
    val actions: List<BloomActionId>,
    val openAppPackage: String? = null,
)

fun bloomActionLabelRes(id: BloomActionId): Int = when (id) {
    BloomActionId.SCREENSHOT -> R.string.bloom_action_screenshot
    BloomActionId.SCREEN_RECORD -> R.string.bloom_action_screen_record
    BloomActionId.VOICE_RECORD -> R.string.bloom_action_voice_record
    BloomActionId.ASSISTANT -> R.string.bloom_action_assistant
    BloomActionId.VOLUME_PANEL -> R.string.bloom_action_volume_panel
    BloomActionId.LOCK_SCREEN -> R.string.bloom_action_lock_screen
    BloomActionId.FLASHLIGHT -> R.string.bloom_action_flashlight
    BloomActionId.NOTIFICATION_PANEL -> R.string.bloom_action_notification_panel
    BloomActionId.OPEN_APP -> R.string.bloom_action_open_app
}

fun bloomActionIcon(id: BloomActionId): ImageVector = when (id) {
    BloomActionId.SCREENSHOT -> Icons.Rounded.Screenshot
    BloomActionId.SCREEN_RECORD -> Icons.Rounded.Videocam
    BloomActionId.VOICE_RECORD -> Icons.Rounded.Mic
    BloomActionId.ASSISTANT -> Icons.Rounded.Assistant
    BloomActionId.VOLUME_PANEL -> Icons.AutoMirrored.Rounded.VolumeUp
    BloomActionId.LOCK_SCREEN -> Icons.Rounded.Lock
    BloomActionId.FLASHLIGHT -> Icons.Rounded.FlashlightOn
    BloomActionId.NOTIFICATION_PANEL -> Icons.Rounded.Notifications
    BloomActionId.OPEN_APP -> Icons.Rounded.Apps
}

private val BloomIconSize = 52.dp
private val BloomPercentWidth = 40.dp

/**
 * Draws the Quick Ball action panel or Halo's quick volume rail inside the dedicated bloom
 * window. The panel stage is a touchable full-screen surface below the bubble [BloomIconSize]
 * discs and exposes one accessible button per action; tapping outside dismisses it. The volume
 * stage is non-touchable and clears its semantics because the bubble handles the hold gesture.
 */
@Composable
fun BloomOverlayContent(
    scene: BloomScene?,
    volumeFraction: Float,
    volumePercent: Int,
    palette: BubblePalette,
    reduceMotion: Boolean,
    openAppShortcut: AppShortcutState,
    onActionSelected: (Int) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPanel = scene?.stage == BloomStage.BLOOM
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (isPanel) Modifier else Modifier.clearAndSetSemantics { }),
    ) {
        if (scene == null) return@Box
        BloomSceneContent(
            scene = scene,
            volumeFraction = volumeFraction,
            volumePercent = volumePercent,
            palette = palette,
            reduceMotion = reduceMotion,
            openAppShortcut = openAppShortcut,
            onActionSelected = onActionSelected,
            onDismissRequest = onDismissRequest,
        )
    }
}

@Composable
private fun BloomSceneContent(
    scene: BloomScene,
    volumeFraction: Float,
    volumePercent: Int,
    palette: BubblePalette,
    reduceMotion: Boolean,
    openAppShortcut: AppShortcutState,
    onActionSelected: (Int) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val density = LocalDensity.current
    val iconHalfPx = with(density) { BloomIconSize.toPx() / 2f }
    val gaugeHalfWidthPx = with(density) { BloomDefaults.GAUGE_HALF_WIDTH_DP.dp.toPx() }
    val gaugeHalfHeightPx = with(density) { BloomDefaults.GAUGE_HALF_HEIGHT_DP.dp.toPx() }
    val percentHalfPx = with(density) { BloomPercentWidth.toPx() / 2f }

    val reveal = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            reveal.snapTo(1f)
        } else {
            reveal.snapTo(0.2f)
            reveal.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 380f),
            )
        }
    }

    val isPanel = scene.stage == BloomStage.BLOOM
    val bloomAlphaTarget = if (isPanel) 1f else 0f
    val bloomScaleTarget = if (isPanel) 1f else 0.7f
    val gaugeAlphaTarget = if (isPanel) 0f else 1f
    val stageMotion: AnimationSpec<Float> = if (reduceMotion) {
        snap()
    } else {
        spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMediumLow)
    }
    val bloomAlpha by animateFloatAsState(bloomAlphaTarget, stageMotion, label = "bloomAlpha")
    val bloomScale by animateFloatAsState(bloomScaleTarget, stageMotion, label = "bloomScale")
    val gaugeAlpha by animateFloatAsState(gaugeAlphaTarget, stageMotion, label = "gaugeAlpha")

    val clampedFill = volumeFraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val fillFraction by animateFloatAsState(
        targetValue = clampedFill,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            spring(dampingRatio = 0.82f, stiffness = 520f)
        },
        label = "gaugeFill",
    )
    val clampedPercent = volumePercent.coerceIn(0, 100)

    val openAppLabel = appShortcutActionLabel(openAppShortcut)
    val openAppPainter = remember(openAppShortcut.icon) {
        openAppShortcut.icon?.let { BitmapPainter(it) }
    }

    val layout = scene.layout
    val origin = scene.origin
    val gaugeCenter = Offset(layout.gaugeCenter.x - origin.x, layout.gaugeCenter.y - origin.y)
    val gaugeAlphaValue = (gaugeAlpha * reveal.value).coerceIn(0f, 1f)
    val bloomVisibility = (bloomAlpha * reveal.value).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize()) {
        if (isPanel) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        detectTapGestures { onDismissRequest() }
                    },
            )
        }

        Canvas(modifier = Modifier.matchParentSize()) {
            // Volume rail: capsule track in Quick Ball's translucent fill, solid white fill.
            if (gaugeAlphaValue > 0.01f) {
                val railRadius = gaugeHalfWidthPx
                val railLeft = gaugeCenter.x - gaugeHalfWidthPx
                val railTop = gaugeCenter.y - gaugeHalfHeightPx
                val railWidth = gaugeHalfWidthPx * 2f
                val railHeight = gaugeHalfHeightPx * 2f
                drawRoundRect(
                    color = palette.railTrack.copy(alpha = palette.railTrack.alpha * gaugeAlphaValue),
                    topLeft = Offset(railLeft, railTop),
                    size = Size(railWidth, railHeight),
                    cornerRadius = CornerRadius(railRadius),
                )

                val fillHeight = railHeight * fillFraction.coerceIn(0f, 1f)
                if (fillHeight > 0.5f) {
                    val trackPath = Path().apply {
                        addRoundRect(
                            RoundRect(
                                rect = Rect(railLeft, railTop, railLeft + railWidth, railTop + railHeight),
                                cornerRadius = CornerRadius(railRadius),
                            ),
                        )
                    }
                    clipPath(trackPath) {
                        drawRect(
                            color = palette.railFill.copy(alpha = palette.railFill.alpha * gaugeAlphaValue),
                            topLeft = Offset(railLeft, railTop + railHeight - fillHeight),
                            size = Size(railWidth, fillHeight),
                        )
                    }
                }
            }
        }

        // Percentage pill floats in the rail end farthest from the bubble.
        if (gaugeAlphaValue > 0.01f) {
            val pillHeightPx = with(density) { 20.dp.toPx() }
            val pillInsetPx = with(density) { 10.dp.toPx() }
            val pillAtBottom = scene.bubbleCenter.y < layout.gaugeCenter.y - 0.5f
            val pillTopPx = if (pillAtBottom) {
                gaugeCenter.y + gaugeHalfHeightPx - pillHeightPx - pillInsetPx
            } else {
                gaugeCenter.y - gaugeHalfHeightPx + pillInsetPx
            }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (gaugeCenter.x - percentHalfPx).roundToInt(),
                            y = pillTopPx.roundToInt(),
                        )
                    }
                    .width(BloomPercentWidth)
                    .height(20.dp)
                    .graphicsLayer { alpha = gaugeAlphaValue }
                    .clip(RoundedCornerShape(50))
                    .background(palette.pillBackground),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "$clampedPercent%",
                    style = TextStyle(
                        color = palette.pillForeground,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                )
            }
        }

        // Quick Ball action discs: 52dp circles on the half-circle arc, white icons, pressed disc.
        if (bloomVisibility > 0.01f) {
            scene.actions.forEachIndexed { index, actionId ->
                val target = layout.targets.getOrNull(index) ?: return@forEachIndexed
                val interactionSource = remember(index, actionId) { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val pressProgress by animateFloatAsState(
                    targetValue = if (pressed) 1f else 0f,
                    animationSpec = if (reduceMotion) snap() else tween(durationMillis = 200),
                    label = "quickBallFocus$index",
                )
                val tileScale = bloomScale * (0.78f + 0.22f * reveal.value) * (1f + 0.15f * pressProgress)
                val targetX = target.center.x - origin.x - iconHalfPx
                val targetY = target.center.y - origin.y - iconHalfPx
                val label = if (actionId == BloomActionId.OPEN_APP) {
                    openAppLabel
                } else {
                    stringResource(bloomActionLabelRes(actionId))
                }
                Box(
                    modifier = Modifier
                        .offset { IntOffset(targetX.roundToInt(), targetY.roundToInt()) }
                        .size(BloomIconSize)
                        .graphicsLayer {
                            scaleX = tileScale
                            scaleY = tileScale
                            alpha = bloomVisibility
                        }
                        .clip(CircleShape)
                        .background(palette.tile)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClickLabel = label,
                            role = Role.Button,
                            onClick = { onActionSelected(index) },
                        )
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                color = palette.tilePressed.copy(alpha = palette.tilePressed.alpha * pressProgress),
                                shape = CircleShape,
                            ),
                    )
                    if (actionId == BloomActionId.OPEN_APP && openAppPainter != null) {
                        Image(
                            painter = openAppPainter,
                            contentDescription = null,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(7.dp)),
                        )
                    } else {
                        Image(
                            imageVector = bloomActionIcon(actionId),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(palette.icon),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
        }
    }
}
