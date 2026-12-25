package me.yoganata.halo.domain.boot

/** Pure gate for the boot receiver so the automatic start stays testable on the JVM. */
object BootStartPolicy {
    fun shouldStart(
        startOnBoot: Boolean,
        overlayGranted: Boolean,
        deviceSupported: Boolean,
    ): Boolean = startOnBoot && overlayGranted && deviceSupported
}
