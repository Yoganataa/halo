package me.yoganata.halo.data.runtime

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.yoganata.halo.domain.action.RecordingKind
import me.yoganata.halo.domain.action.RecordingState
import me.yoganata.halo.domain.repository.RecordingRepository

class InMemoryRecordingRepository : RecordingRepository {
    private val _state = MutableStateFlow<RecordingState>(RecordingState.Idle)
    override val state: StateFlow<RecordingState> = _state.asStateFlow()

    override fun markActive(kind: RecordingKind) {
        _state.value = RecordingState.Active(kind)
    }

    override fun markIdle() {
        _state.value = RecordingState.Idle
    }
}
