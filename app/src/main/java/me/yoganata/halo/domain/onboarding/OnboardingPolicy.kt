package me.yoganata.halo.domain.onboarding

enum class OnboardingStep {
    OVERLAY,
    READY,
}

/**
 * Halo shows no notification permission prompt: notifications stay off by default and the
 * overlay permission is the only gate before the bubble can start.
 */
object OnboardingPolicy {
    fun nextStep(overlayGranted: Boolean): OnboardingStep =
        if (overlayGranted) OnboardingStep.READY else OnboardingStep.OVERLAY

    /** Only one permission step remains, so the progress indicator always reads 1 of 1. */
    fun progress(step: OnboardingStep): StepProgress = StepProgress(current = 1, total = 1)
}

data class StepProgress(val current: Int, val total: Int)
