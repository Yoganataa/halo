package me.yoganata.halo.domain.bloom

/** Actions that can sit in the bloom fan. Each one maps to a [BubbleAction] implementation. */
enum class BloomActionId {
    SCREENSHOT,
    SCREEN_RECORD,
    VOICE_RECORD,
    ASSISTANT,
    VOLUME_PANEL,
    LOCK_SCREEN,
    FLASHLIGHT,
    NOTIFICATION_PANEL,
    OPEN_APP,
}

/** One glow/action slot in the bloom. Gesture code only calls [perform]; actions stay swappable. */
interface BubbleAction {
    val id: BloomActionId

    fun perform()
}

object BloomDefaults {
    const val MAX_ACTIONS = 5

    /** Xiaomi Quick Ball fan radius: 0.635 x (300dp panel / 2) = 95.25dp. */
    const val ACTION_RADIUS_DP = 95.25f
    const val EDGE_MARGIN_DP = 8f

    /** 52dp Quick Ball action disc radius (26dp), icon drawn at 26dp. */
    const val ICON_RADIUS_DP = 26f
    const val HIT_RADIUS_DP = 34f
    const val WINDOW_PADDING_DP = 8f

    // The volume rail sits directly behind the bubble; the bloom window is below the bubble window.
    const val GAUGE_INSET_DP = 0f
    const val GAUGE_HALF_WIDTH_DP = 20f
    const val GAUGE_HALF_HEIGHT_DP = 100f

    val DEFAULT_ACTIONS: List<BloomActionId> = listOf(
        BloomActionId.SCREENSHOT,
        BloomActionId.SCREEN_RECORD,
        BloomActionId.VOICE_RECORD,
        BloomActionId.ASSISTANT,
        BloomActionId.VOLUME_PANEL,
    )

    /** Optional slots implemented in Stage 3; Stage 4 lets the user choose which five appear. */
    val OPTIONAL_ACTIONS: List<BloomActionId> = listOf(
        BloomActionId.LOCK_SCREEN,
        BloomActionId.FLASHLIGHT,
        BloomActionId.NOTIFICATION_PANEL,
        BloomActionId.OPEN_APP,
    )
}
