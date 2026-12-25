package me.yoganata.halo.data.device

import android.os.Build
import android.util.Log
import me.yoganata.halo.domain.device.DeviceOsInfo

/** Best-effort read of vendor OS markers. Reflection failures are logged and treated as unknown. */
object AndroidDeviceInfo {
    private const val TAG = "HaloDeviceInfo"
    private val HARMONY_VERSION_KEYS = listOf(
        "hw_sc.build.platform.version",
        "ro.build.version.harmony",
        "hw_sc.build.os.version",
    )

    fun read(): DeviceOsInfo {
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val brand = Build.BRAND.orEmpty()
        val isHuawei = manufacturer.equals("HUAWEI", ignoreCase = true) ||
            brand.equals("HUAWEI", ignoreCase = true)
        val harmonyVersion = if (isHuawei) {
            HARMONY_VERSION_KEYS.firstNotNullOfOrNull(::readSystemProperty)
        } else {
            null
        }
        return DeviceOsInfo(
            manufacturer = manufacturer,
            brand = brand,
            harmonyVersion = harmonyVersion,
            kernelVersion = System.getProperty("os.version"),
        )
    }

    private fun readSystemProperty(key: String): String? = try {
        val propertiesClass = Class.forName("android.os.SystemProperties")
        val getter = propertiesClass.getMethod("get", String::class.java)
        (getter.invoke(null, key) as? String)?.trim()?.takeIf { it.isNotEmpty() }
    } catch (error: ReflectiveOperationException) {
        Log.w(TAG, "Vendor property $key is unavailable", error)
        null
    } catch (error: RuntimeException) {
        Log.w(TAG, "Vendor property $key could not be read", error)
        null
    }
}
