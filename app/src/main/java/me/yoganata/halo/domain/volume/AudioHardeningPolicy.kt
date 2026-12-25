package me.yoganata.halo.domain.volume

/**
 * Android 17 (API 37) background audio hardening silently ignores volume calls while the app is
 * in the background without a valid while-in-use foreground service. AudioManager exposes no
 * error, so before asking for the system volume panel we read the same AppOps gates
 * (`android:control_audio_partial` for any background FGS, `android:control_audio` for
 * while-in-use capability) and surface a warning instead of a dead tap.
 */
object AudioHardeningPolicy {
    const val MODE_ALLOWED = 0
    const val MODE_IGNORED = 1
    const val MODE_ERRORED = 2

    fun blockedReason(partialMode: Int, fullMode: Int): String? = when {
        isDenied(partialMode) -> "control_audio_partial=$partialMode"
        isDenied(fullMode) -> "control_audio=$fullMode"
        else -> null
    }

    private fun isDenied(mode: Int): Boolean = mode == MODE_IGNORED || mode == MODE_ERRORED
}
