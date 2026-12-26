package com.thrall.band.device

import java.util.Locale
import java.util.UUID

enum class DeviceFamily { HONOR_BAND_11_PRO, HONOR_WATCH_5, HONOR_WATCH_FIT_6 }

enum class LinkTransport { BLE_GATT, BR_RFCOMM }

enum class AuthScheme { NONE, HICHAIN_PAKE }

enum class Capability {
    HEALTH_SYNC,
    WEATHER,
    CALENDAR_SYNC,
    INCOMING_CALLS,
    NOTIFICATIONS,
    MUSIC,
    ALARMS,
    DEVICE_SETTINGS,
    WATCHFACE_STUDIO,
    FIND_PHONE,
    WATCHFACE_PACKAGE
}

data class DeviceProfile(
    val family: DeviceFamily,
    val displayName: String,
    val transport: LinkTransport,
    val auth: AuthScheme,
    val rfcommServiceUuid: UUID?,
    val capabilities: Set<Capability>
) {
    fun supports(capability: Capability) = capability in capabilities

    companion object {
        // Declared first: the profiles below read it while the companion initializes.
        val HONOR_SDP_UUID: UUID = UUID.fromString("C9770A18-4C3D-453A-8AAF-D7EC7BBD2785")

        val HONOR_BAND_11_PRO: DeviceProfile = DeviceProfile(
            family = DeviceFamily.HONOR_BAND_11_PRO,
            displayName = "荣耀手环 11 Pro",
            transport = LinkTransport.BLE_GATT,
            auth = AuthScheme.NONE,
            rfcommServiceUuid = null,
            capabilities = Capability.entries.toSet()
        )

        val HONOR_WATCH_5: DeviceProfile = DeviceProfile(
            family = DeviceFamily.HONOR_WATCH_5,
            displayName = "荣耀手表 5",
            transport = LinkTransport.BR_RFCOMM,
            auth = AuthScheme.HICHAIN_PAKE,
            rfcommServiceUuid = HONOR_SDP_UUID,
            capabilities = setOf(Capability.WATCHFACE_PACKAGE)
        )

        val HONOR_WATCH_FIT_6: DeviceProfile = DeviceProfile(
            family = DeviceFamily.HONOR_WATCH_FIT_6,
            displayName = "荣耀手表 Fit 6",
            transport = LinkTransport.BR_RFCOMM,
            auth = AuthScheme.HICHAIN_PAKE,
            rfcommServiceUuid = HONOR_SDP_UUID,
            capabilities = setOf(Capability.WATCHFACE_PACKAGE)
        )

        val entries: List<DeviceProfile> = listOf(HONOR_BAND_11_PRO, HONOR_WATCH_5, HONOR_WATCH_FIT_6)

        fun forFamily(family: DeviceFamily): DeviceProfile? = entries.firstOrNull { it.family == family }

        fun fromBluetoothName(name: String?): DeviceProfile? {
            if (isExcluded(name)) return null
            val normalized = normalize(name) ?: return null
            return when {
                normalized.startsWith("honorwatch5") || normalized.startsWith("荣耀手表5") -> HONOR_WATCH_5
                normalized.startsWith("honorband11pro") || normalized.startsWith("荣耀手环11pro") -> HONOR_BAND_11_PRO
                // The Fit 6 advertises no vendor prefix ("Watch Fit 6-BEA"), unlike "HUAWEI Watch Fit 6-...".
                normalized.startsWith("watchfit6") || normalized.startsWith("honorwatchfit6") ||
                    normalized.startsWith("荣耀手表fit6") -> HONOR_WATCH_FIT_6
                // Over BR/EDR the Fit 6 reports "HONOR WATCH HR-BEA", with no "Fit 6" in the name.
                normalized.startsWith("honorwatchhr") -> HONOR_WATCH_FIT_6
                else -> null
            }
        }

        /** Name first, then alias, then the HONOR SDP record, which never adopts an excluded product. */
        fun fromBluetoothDevice(name: String?, alias: String? = null, uuids: Collection<UUID> = emptyList()): DeviceProfile? {
            if (isExcluded(name) || isExcluded(alias)) return null
            return fromBluetoothName(name) ?: fromBluetoothName(alias)
                ?: if (HONOR_SDP_UUID in uuids) HONOR_WATCH_FIT_6 else null
        }

        private fun normalize(raw: String?): String? = raw?.lowercase(Locale.ROOT)
            ?.filterNot { it.isWhitespace() || it == '_' || it == '-' }
            ?.takeIf { it.isNotEmpty() }

        /** Products that never resolve, not even through the SDP record: the Watch 5 Pro and Huawei devices. */
        private fun isExcluded(raw: String?): Boolean {
            val normalized = normalize(raw) ?: return false
            return normalized.startsWith("honorwatch5pro") || normalized.startsWith("荣耀手表5pro") ||
                normalized.startsWith("huawei") || normalized.startsWith("华为")
        }
    }
}
