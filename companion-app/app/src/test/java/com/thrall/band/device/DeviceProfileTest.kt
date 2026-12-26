package com.thrall.band.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class DeviceProfileTest {
    private val band = DeviceProfile.HONOR_BAND_11_PRO
    private val watch = DeviceProfile.HONOR_WATCH_5
    private val fit6 = DeviceProfile.HONOR_WATCH_FIT_6
    private val honorSdp = UUID.fromString("C9770A18-4C3D-453A-8AAF-D7EC7BBD2785")

    @Test
    fun bandProfileKeepsTheBleLinkAndEveryExistingCapability() {
        assertEquals(DeviceFamily.HONOR_BAND_11_PRO, band.family)
        assertEquals("荣耀手环 11 Pro", band.displayName)
        assertEquals(LinkTransport.BLE_GATT, band.transport)
        assertEquals(AuthScheme.NONE, band.auth)
        assertNull(band.rfcommServiceUuid)
        assertEquals(Capability.entries.toSet(), band.capabilities)
        for (capability in Capability.entries) assertTrue(band.supports(capability))
    }

    @Test
    fun watchProfilesUseRfcommWithPakeAuthAndOnlyWatchfacePackages() {
        for (profile in listOf(watch, fit6)) {
            assertEquals(LinkTransport.BR_RFCOMM, profile.transport)
            assertEquals(AuthScheme.HICHAIN_PAKE, profile.auth)
            assertEquals(honorSdp, profile.rfcommServiceUuid)
            assertEquals(setOf(Capability.WATCHFACE_PACKAGE), profile.capabilities)
            assertTrue(profile.supports(Capability.WATCHFACE_PACKAGE))
            for (capability in Capability.entries) {
                assertEquals("$capability", capability == Capability.WATCHFACE_PACKAGE, profile.supports(capability))
            }
        }
        assertEquals(DeviceFamily.HONOR_WATCH_5, watch.family)
        assertEquals("荣耀手表 5", watch.displayName)
        assertEquals(DeviceFamily.HONOR_WATCH_FIT_6, fit6.family)
        assertEquals("荣耀手表 Fit 6", fit6.displayName)
        assertEquals(
            listOf(
                "HEALTH_SYNC", "WEATHER", "CALENDAR_SYNC", "INCOMING_CALLS", "NOTIFICATIONS",
                "MUSIC", "ALARMS", "DEVICE_SETTINGS", "WATCHFACE_STUDIO", "FIND_PHONE", "WATCHFACE_PACKAGE"
            ),
            Capability.entries.map { it.name }
        )
    }

    @Test
    fun familiesMapBackToTheirProfiles() {
        val profiles = listOf(band, watch, fit6)
        assertEquals(profiles, DeviceProfile.entries)
        for (profile in profiles) assertEquals(profile, DeviceProfile.forFamily(profile.family))
        assertEquals(DeviceFamily.entries.toList(), profiles.map { it.family })
    }

    @Test
    fun bluetoothNamesResolveAcrossNamingSchemesAndSuffixes() {
        val watchNames = listOf("HONOR Watch 5", "honor watch 5-1A2B", "HONOR_WATCH_5", "荣耀手表5", "荣耀手表 5-7C9")
        val fit6Names = listOf(
            "Watch Fit 6-BEA", "Watch Fit 6", "watch fit 6", "HONOR Watch Fit 6", "HONOR Watch Fit 6-1A2B",
            "荣耀手表 Fit 6-7C9", "荣耀手表Fit 6", "Watch_Fit_6-BEA", "HONOR WATCH HR-BEA", "honor watch hr-123"
        )
        val bandNames = listOf(
            "HONOR Band 11 Pro", "honor band 11 pro-7C9", "荣耀手环11Pro", "荣耀手环 11 Pro-7C9", "HonorBand_11Pro"
        )
        for (name in watchNames) assertEquals(name, watch, DeviceProfile.fromBluetoothName(name))
        for (name in fit6Names) assertEquals(name, fit6, DeviceProfile.fromBluetoothName(name))
        for (name in bandNames) assertEquals(name, band, DeviceProfile.fromBluetoothName(name))
    }

    @Test
    fun otherProductsAndEmptyNamesResolveToNothing() {
        val names = listOf(
            "HONOR Watch 5 Pro", "HONOR Watch 5 Pro-1A2B", "honorwatch5pro", "荣耀手表5 Pro", "荣耀手表5Pro-001",
            "HONOR Band 11", "HONOR Earbuds", "HONOR Watch 4", "HONOR Watch 6",
            "Honor Magic Watch 5", "", "   ", "_-_", "watch 5",
            "HUAWEI Watch Fit 6", "HUAWEI WATCH FIT 6-BEA", "huawei watch fit 6", "Huawei Watch Fit 6 Pro",
            "HUAWEI Watch Fit 5", "Watch Fit 5", "Watch Fit 4", "HUAWEI Band 11 Pro", "Watch Fit", "Fit 6"
        )
        for (name in names) assertNull(name, DeviceProfile.fromBluetoothName(name))
        assertNull(DeviceProfile.fromBluetoothName(null))
    }

    @Test
    fun bluetoothDeviceFallsBackToHonorSdpUuidWithoutMatchingExcludedProducts() {
        assertEquals(fit6, DeviceProfile.fromBluetoothDevice("HONOR WATCH HR-BEA", null, listOf(honorSdp)))
        assertEquals(fit6, DeviceProfile.fromBluetoothDevice("Unknown Watch", "HONOR Watch Fit 6-BEA", emptyList()))
        assertEquals(fit6, DeviceProfile.fromBluetoothDevice("Unknown Watch", null, listOf(honorSdp)))
        assertEquals(watch, DeviceProfile.fromBluetoothDevice("HONOR Watch 5-1A2B", null, listOf(honorSdp)))
        assertNull(DeviceProfile.fromBluetoothDevice("HUAWEI WATCH FIT 2-867", null, listOf(honorSdp)))
        assertNull(DeviceProfile.fromBluetoothDevice("HONOR Watch 5 Pro-1A2B", null, listOf(honorSdp)))
        assertNull(DeviceProfile.fromBluetoothDevice("HUAWEI WATCH FIT 2-867", null, emptyList()))
    }
}
