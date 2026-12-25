package me.yoganata.halo.domain.model

/** Process-local state of the bubble foreground service, observed by the UI. */
sealed interface BubbleStatus {
    data object Inactive : BubbleStatus
    data object Starting : BubbleStatus
    data object Active : BubbleStatus

    /** Fatal: the service stopped (or never started) and the bubble is not on screen. */
    data class Failed(val failure: BubbleFailure, val detail: String? = null) : BubbleStatus
}

/** Non-fatal runtime problem that happened while the bubble stays active. */
data class BubbleAlert(
    val failure: BubbleFailure,
    val detail: String? = null,
)

enum class BubbleFailure {
    OVERLAY_PERMISSION_MISSING,
    OVERLAY_PERMISSION_REVOKED,
    OVERLAY_ATTACH_FAILED,
    FOREGROUND_SERVICE_DENIED,
    SYSTEM_STOPPED,
    VOLUME_PANEL_FAILED,
    VOLUME_CHANGE_FAILED,
    VOLUME_CHANGE_BLOCKED,
    RECORDING_FAILED,
    UNKNOWN,
}
