package me.yoganata.halo.domain.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingPolicyTest {

    @Test
    fun `missing overlay asks for overlay permission`() {
        assertEquals(
            OnboardingStep.OVERLAY,
            OnboardingPolicy.nextStep(overlayGranted = false),
        )
    }

    @Test
    fun `granted overlay is ready without any notification prompt`() {
        assertEquals(
            OnboardingStep.READY,
            OnboardingPolicy.nextStep(overlayGranted = true),
        )
    }

    @Test
    fun `progress always describes the single overlay step`() {
        assertEquals(StepProgress(1, 1), OnboardingPolicy.progress(OnboardingStep.OVERLAY))
        assertEquals(StepProgress(1, 1), OnboardingPolicy.progress(OnboardingStep.READY))
    }
}
