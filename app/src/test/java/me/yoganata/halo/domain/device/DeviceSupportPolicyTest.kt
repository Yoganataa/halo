package me.yoganata.halo.domain.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceSupportPolicyTest {

    private fun device(
        manufacturer: String = "HUAWEI",
        brand: String = "HUAWEI",
        harmonyVersion: String? = null,
        kernelVersion: String? = "5.10.43",
    ) = DeviceOsInfo(manufacturer, brand, harmonyVersion, kernelVersion)

    @Test
    fun `huawei on harmonyos 2 to 4 remains supported`() {
        val onHarmony4 = device(harmonyVersion = "4.0.0")
        val onHarmony2 = device(harmonyVersion = "HarmonyOS 2.0.1")
        assertEquals(DeviceSupport.SUPPORTED, DeviceSupportPolicy.evaluate(onHarmony4))
        assertEquals(DeviceSupport.SUPPORTED, DeviceSupportPolicy.evaluate(onHarmony2))
    }

    @Test
    fun `huawei on harmonyos 5 or newer is unsupported`() {
        assertEquals(
            DeviceSupport.UNSUPPORTED_HARMONY_NEXT,
            DeviceSupportPolicy.evaluate(device(harmonyVersion = "5.0.0")),
        )
        assertEquals(
            DeviceSupport.UNSUPPORTED_HARMONY_NEXT,
            DeviceSupportPolicy.evaluate(device(harmonyVersion = "7.0.0.109")),
        )
        assertEquals(
            DeviceSupport.UNSUPPORTED_HARMONY_NEXT,
            DeviceSupportPolicy.evaluate(device(harmonyVersion = "5")),
        )
    }

    @Test
    fun `hongmeng kernel marks harmonyos next even without a parseable version`() {
        val info = device(harmonyVersion = null, kernelVersion = "5.10.43-HongMeng")
        assertEquals(DeviceSupport.UNSUPPORTED_HARMONY_NEXT, DeviceSupportPolicy.evaluate(info))
    }

    @Test
    fun `other manufacturers are never flagged by a stray property`() {
        val xiaomi = device(
            manufacturer = "Xiaomi",
            brand = "Redmi",
            harmonyVersion = "5.0.0",
            kernelVersion = "HongMeng",
        )
        assertEquals(DeviceSupport.SUPPORTED, DeviceSupportPolicy.evaluate(xiaomi))
    }

    @Test
    fun `huawei without vendor version markers is treated as supported android`() {
        assertEquals(DeviceSupport.SUPPORTED, DeviceSupportPolicy.evaluate(device(harmonyVersion = null)))
    }

    @Test
    fun `version parser tolerates prefixes, suffixes and blanks`() {
        assertEquals(7, DeviceSupportPolicy.parseMajor("HarmonyOS 7.0.0.109"))
        assertEquals(5, DeviceSupportPolicy.parseMajor("5.0.0.102"))
        assertNull(DeviceSupportPolicy.parseMajor(null))
        assertNull(DeviceSupportPolicy.parseMajor("   "))
        assertNull(DeviceSupportPolicy.parseMajor("unknown"))
    }
}
