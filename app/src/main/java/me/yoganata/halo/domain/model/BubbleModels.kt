package me.yoganata.halo.domain.model

import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.bloom.BloomActionPolicy
import me.yoganata.halo.domain.bloom.BloomDefaults

/** Edge of the screen the bubble is docked to. */
enum class BubbleSide {
    LEFT,
    RIGHT,
    ;

    companion object {
        fun fromStorage(value: String?): BubbleSide =
            entries.firstOrNull { it.name == value } ?: RIGHT
    }
}

/** Persisted bubble position: docked edge plus vertical center within the usable range. */
data class BubbleAnchor(
    val side: BubbleSide = BubbleSide.RIGHT,
    val yFraction: Float = BubbleDefaults.DEFAULT_Y_FRACTION,
) {
    fun normalized(): BubbleAnchor = copy(
        yFraction = if (yFraction.isFinite()) {
            yFraction.coerceIn(0f, 1f)
        } else {
            BubbleDefaults.DEFAULT_Y_FRACTION
        },
    )
}

object BubbleDefaults {
    const val DEFAULT_IDLE_OPACITY = 0.35f
    const val MIN_IDLE_OPACITY = 0.15f
    const val MAX_IDLE_OPACITY = 1.0f

    /** Xiaomi PANEL_IDLE_DELAY: the ball dims after 1.5s, then retracts at 3s. */
    const val IDLE_FADE_DELAY_MS = 1_500L
    const val IDLE_FADE_DURATION_MS = 650

    /** Xiaomi THREE_SECONDS_AUTO_HIDE_DELAY: slide off the docked edge into the sidekick arc. */
    const val IDLE_RETRACT_DELAY_MS = 3_000L
    const val SIDEKICK_SLIDE_DURATION_MS = 300
    const val SIDEKICK_FADE_DURATION_MS = 300

    const val BUBBLE_SIZE_DP = 50
    const val EDGE_MARGIN_DP = 8
    const val DEFAULT_Y_FRACTION = 0.56f

    /**
     * Quick Ball sidekick: a 48dp touch window flush to the docked edge (minimum Halo target).
     * The visible vector arc is 7.33dp x 36dp, 2.9dp from the screen edge (Xiaomi 22x108 px
     * xxhdpi drawable drawn with a 10dp start padding).
     */
    const val SIDEKICK_WINDOW_WIDTH_DP = 48
    const val SIDEKICK_ARC_WIDTH_DP = 7.33f
    const val SIDEKICK_ARC_HEIGHT_DP = 36f
    const val SIDEKICK_EDGE_GAP_DP = 2.9f

    fun clampIdleOpacity(value: Float): Float =
        if (value.isFinite()) value.coerceIn(MIN_IDLE_OPACITY, MAX_IDLE_OPACITY) else DEFAULT_IDLE_OPACITY
}

/** All user-controlled state persisted in DataStore. */
data class HaloSettings(
    val idleOpacity: Float = BubbleDefaults.DEFAULT_IDLE_OPACITY,
    val bubbleAnchor: BubbleAnchor = BubbleAnchor(),
    val bubbleWasActive: Boolean = false,
    val rootModeEnabled: Boolean = false,
    val startOnBoot: Boolean = false,
    val bloomActions: List<BloomActionId> = BloomDefaults.DEFAULT_ACTIONS,
    val openAppPackage: String? = null,
) {
    fun normalized(): HaloSettings = copy(
        idleOpacity = BubbleDefaults.clampIdleOpacity(idleOpacity),
        bubbleAnchor = bubbleAnchor.normalized(),
        bloomActions = BloomActionPolicy.normalize(bloomActions),
        openAppPackage = openAppPackage?.trim()?.takeIf { it.isNotEmpty() },
    )
}
