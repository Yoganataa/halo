package me.yoganata.halo.ui

import me.yoganata.halo.domain.action.RecordingState
import me.yoganata.halo.domain.action.RootStatus
import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.bloom.BloomDefaults
import me.yoganata.halo.domain.device.DeviceSupport
import me.yoganata.halo.domain.model.BubbleDefaults
import me.yoganata.halo.domain.model.BubbleStatus
import me.yoganata.halo.domain.model.LaunchableApp
import me.yoganata.halo.domain.model.VolumeLevel
import me.yoganata.halo.domain.onboarding.OnboardingStep
import me.yoganata.halo.domain.onboarding.StepProgress

data class HaloUiState(
    val overlayGranted: Boolean = false,
    val serviceNotificationHidden: Boolean = true,
    val step: OnboardingStep = OnboardingStep.OVERLAY,
    val stepProgress: StepProgress = StepProgress(current = 1, total = 1),
    val bubbleStatus: BubbleStatus = BubbleStatus.Inactive,
    val volumeLevel: VolumeLevel = VolumeLevel(level = 0, maxLevel = 15),
    val idleOpacity: Float = BubbleDefaults.DEFAULT_IDLE_OPACITY,
    val errorMessage: String? = null,
    val deviceSupport: DeviceSupport = DeviceSupport.SUPPORTED,
    val recordingState: RecordingState = RecordingState.Idle,
    val rootModeEnabled: Boolean = false,
    val rootStatus: RootStatus = RootStatus.UNKNOWN,
    val rootRequestInProgress: Boolean = false,
    val startOnBoot: Boolean = false,
    val bloomActions: List<BloomActionId> = BloomDefaults.DEFAULT_ACTIONS,
    val openAppPackage: String? = null,
    val launchableApps: List<LaunchableApp> = emptyList(),
) {
    val isActive: Boolean get() = bubbleStatus is BubbleStatus.Active
    val isStarting: Boolean get() = bubbleStatus is BubbleStatus.Starting
    val isRecording: Boolean get() = recordingState is RecordingState.Active
}
