package me.yoganata.halo.data.runtime

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.yoganata.halo.domain.model.BubbleAlert
import me.yoganata.halo.domain.model.BubbleFailure
import me.yoganata.halo.domain.model.BubbleStatus
import me.yoganata.halo.domain.repository.BubbleStatusRepository

/**
 * The bubble service and the activity share one process, so status lives in memory.
 * A process kill resets it to [BubbleStatus.Inactive]; persisted `HaloSettings.bubbleWasActive`
 * lets the UI detect that the system stopped the service.
 */
class InMemoryBubbleStatusRepository : BubbleStatusRepository {

    private val _status = MutableStateFlow<BubbleStatus>(BubbleStatus.Inactive)
    override val status: StateFlow<BubbleStatus> = _status.asStateFlow()

    private val _alert = MutableStateFlow<BubbleAlert?>(null)
    override val alert: StateFlow<BubbleAlert?> = _alert.asStateFlow()

    override fun markStarting() {
        _alert.value = null
        if (_status.value !is BubbleStatus.Active) {
            _status.value = BubbleStatus.Starting
        }
    }

    override fun markActive() {
        _status.value = BubbleStatus.Active
    }

    override fun markStopped() {
        _alert.value = null
        if (_status.value !is BubbleStatus.Failed) {
            _status.value = BubbleStatus.Inactive
        }
    }

    override fun reportFailure(failure: BubbleFailure, detail: String?) {
        _status.value = BubbleStatus.Failed(failure = failure, detail = detail)
    }

    override fun reportAlert(failure: BubbleFailure, detail: String?) {
        _alert.value = BubbleAlert(failure = failure, detail = detail)
    }

    override fun clearAlert() {
        _alert.value = null
    }

    override fun clearFailure() {
        if (_status.value is BubbleStatus.Failed) {
            _status.value = BubbleStatus.Inactive
        }
    }
}
