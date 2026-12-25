package me.yoganata.halo.domain.repository

import kotlinx.coroutines.flow.StateFlow
import me.yoganata.halo.domain.action.RecordingKind
import me.yoganata.halo.domain.action.RecordingState

/** Process-local state of the single active recording session (bubble + recording service). */
interface RecordingRepository {
    val state: StateFlow<RecordingState>

    fun markActive(kind: RecordingKind)

    fun markIdle()
}
