package me.yoganata.halo.domain.volume

import kotlinx.coroutines.flow.Flow
import me.yoganata.halo.domain.model.VolumeLevel

sealed interface VolumePanelResult {
    data object Shown : VolumePanelResult

    /**
     * Android 17 background audio hardening will ignore the volume call silently, so Halo
     * skips the call and warns the user instead.
     */
    data class Blocked(val reason: String) : VolumePanelResult

    data class Failed(val reason: String) : VolumePanelResult
}

sealed interface VolumeAdjustResult {
    /** Positive steps raised the stream, negative steps lowered it, zero was a no-op. */
    data class Applied(val steps: Int) : VolumeAdjustResult

    data class Blocked(val reason: String) : VolumeAdjustResult

    data class Failed(val reason: String) : VolumeAdjustResult
}

interface VolumeController {
    fun currentMusicLevel(): VolumeLevel

    fun observeMusicLevel(): Flow<VolumeLevel>

    /** Asks the platform to show its own volume panel for the media stream. */
    fun showSystemVolumePanel(): VolumePanelResult

    /**
     * Changes the media stream by [steps] without showing the system panel. Used by the
     * hold-up/down volume gesture; callers pass one step per 16 dp of vertical travel.
     */
    fun adjustMusicVolume(steps: Int): VolumeAdjustResult
}
