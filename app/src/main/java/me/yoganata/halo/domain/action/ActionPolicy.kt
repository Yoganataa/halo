package me.yoganata.halo.domain.action

import me.yoganata.halo.domain.bloom.BloomActionId

/** Decides which backend and permission each bloom action needs before it runs. */
object ActionPolicy {
    /** Screenshot, lock screen and notification shade have reliable fixed shell equivalents. */
    val ROOT_CAPABLE_ACTIONS: Set<BloomActionId> = setOf(
        BloomActionId.SCREENSHOT,
        BloomActionId.LOCK_SCREEN,
        BloomActionId.NOTIFICATION_PANEL,
    )

    /** Android 10 (API 29) introduced scoped MediaStore writes without storage permission. */
    const val SCOPED_MEDIA_STORE_SDK = 29

    fun backendFor(
        actionId: BloomActionId,
        rootModeEnabled: Boolean,
        rootStatus: RootStatus,
    ): ActionBackend = if (
        rootModeEnabled &&
        rootStatus == RootStatus.GRANTED &&
        actionId in ROOT_CAPABLE_ACTIONS
    ) {
        ActionBackend.ROOT
    } else {
        ActionBackend.STANDARD
    }

    fun requiredPermission(actionId: BloomActionId, backend: ActionBackend): ActionPermission? =
        when (actionId) {
            BloomActionId.SCREENSHOT,
            BloomActionId.LOCK_SCREEN,
            BloomActionId.NOTIFICATION_PANEL,
            -> if (backend == ActionBackend.ROOT) null else ActionPermission.ACCESSIBILITY

            BloomActionId.SCREEN_RECORD -> ActionPermission.SCREEN_CAPTURE
            BloomActionId.VOICE_RECORD -> ActionPermission.MICROPHONE
            BloomActionId.ASSISTANT,
            BloomActionId.FLASHLIGHT,
            BloomActionId.OPEN_APP,
            BloomActionId.VOLUME_PANEL,
            -> null
        }

    /** API 28 still needs WRITE_EXTERNAL_STORAGE before publishing media or a root screenshot. */
    fun needsLegacyStoragePermission(
        actionId: BloomActionId,
        backend: ActionBackend,
        sdkInt: Int,
    ): Boolean {
        if (sdkInt >= SCOPED_MEDIA_STORE_SDK) return false
        return when (actionId) {
            BloomActionId.VOICE_RECORD,
            BloomActionId.SCREEN_RECORD,
            -> true

            BloomActionId.SCREENSHOT -> backend == ActionBackend.ROOT
            else -> false
        }
    }
}

object RecordingPolicy {
    sealed interface RequestDecision {
        data object Start : RequestDecision

        data object StopCurrent : RequestDecision

        data class Busy(val activeKind: RecordingKind) : RequestDecision
    }

    /** Choosing the active recording kind stops it; choosing another one is rejected while busy. */
    fun request(kind: RecordingKind, state: RecordingState): RequestDecision =
        when (state) {
            RecordingState.Idle -> RequestDecision.Start
            is RecordingState.Active ->
                if (state.kind == kind) RequestDecision.StopCurrent else RequestDecision.Busy(state.kind)
        }

    fun tapShouldStopRecording(state: RecordingState): Boolean = state is RecordingState.Active
}
