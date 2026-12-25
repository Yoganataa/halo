package me.yoganata.halo.domain.device

data class DeviceOsInfo(
    val manufacturer: String,
    val brand: String,
    val harmonyVersion: String?,
    val kernelVersion: String?,
)

enum class DeviceSupport {
    SUPPORTED,
    UNSUPPORTED_HARMONY_NEXT,
}

/**
 * HarmonyOS 2-4 are Android based and supported. HarmonyOS 5+ (NEXT) uses a HongMeng kernel and
 * does not provide the Android audio/overlay behaviour Halo depends on.
 */
object DeviceSupportPolicy {
    const val HARMONY_NEXT_MAJOR = 5

    fun evaluate(info: DeviceOsInfo): DeviceSupport {
        val isHuawei = info.manufacturer.equals("HUAWEI", ignoreCase = true) ||
            info.brand.equals("HUAWEI", ignoreCase = true)
        if (!isHuawei) return DeviceSupport.SUPPORTED

        val major = parseMajor(info.harmonyVersion)
        val hongMengKernel = info.kernelVersion?.contains("HongMeng", ignoreCase = true) == true
        return if (hongMengKernel || (major != null && major >= HARMONY_NEXT_MAJOR)) {
            DeviceSupport.UNSUPPORTED_HARMONY_NEXT
        } else {
            DeviceSupport.SUPPORTED
        }
    }

    fun parseMajor(version: String?): Int? {
        if (version.isNullOrBlank()) return null
        return Regex("""(\d+)""").find(version)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }
}
