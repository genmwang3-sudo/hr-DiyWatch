package com.thrall.band.ble.protocol

import com.thrall.band.ble.TlvCodec
import com.thrall.band.ble.TlvCursor
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class WatchLinkParams(
    val protocolVersion: Int,
    val sliceSize: Int,
    val mtu: Int,
    val authVersion: Int,
    val serverNonce: ByteArray,
    val deviceSupportType: Int,
    val authAlgo: Int,
    val bondState: Int,
    val encryptMethod: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WatchLinkParams) return false
        return protocolVersion == other.protocolVersion &&
            sliceSize == other.sliceSize &&
            mtu == other.mtu &&
            authVersion == other.authVersion &&
            serverNonce.contentEquals(other.serverNonce) &&
            deviceSupportType == other.deviceSupportType &&
            authAlgo == other.authAlgo &&
            bondState == other.bondState &&
            encryptMethod == other.encryptMethod
    }

    override fun hashCode(): Int {
        var result = protocolVersion
        result = 31 * result + sliceSize
        result = 31 * result + mtu
        result = 31 * result + authVersion
        result = 31 * result + serverNonce.contentHashCode()
        result = 31 * result + deviceSupportType
        result = 31 * result + authAlgo
        result = 31 * result + bondState
        result = 31 * result + encryptMethod
        return result
    }
}

data class SecurityNegotiation(
    val authType: Int,
    val pairType: Int,
    val nonce: ByteArray,
    val status: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SecurityNegotiation) return false
        return authType == other.authType &&
            pairType == other.pairType &&
            nonce.contentEquals(other.nonce) &&
            status == other.status
    }

    override fun hashCode(): Int {
        var result = authType
        result = 31 * result + pairType
        result = 31 * result + nonce.contentHashCode()
        result = 31 * result + status.hashCode()
        return result
    }
}

/** Settings-service commands shared by the BLE band and the BR/EDR watch. */
object WatchAuthProtocol {
    const val CMD_LINK_PARAMS = 0x01
    const val CMD_SUPPORTED_SERVICES = 0x02
    const val CMD_PRODUCT_INFO = SettingProtocol.CMD_DEVICE_INFO
    const val CMD_BATTERY_INFO = SettingProtocol.CMD_BATTERY_INFO
    const val CMD_AUTH = 0x13
    const val CMD_DEVICE_STATUS = 0x16
    const val CMD_HICHAIN = 0x28
    const val CMD_SECURITY_NEGOTIATION = 0x33
    const val CMD_PERMISSION_CHECK = 0x38

    const val PAIR_FIRST = 1
    const val PAIR_RECONNECT = 2

    private val DIGEST_SECRET_V1 = byteArrayOf(
        0x70, 0xFB.toByte(), 0x6C, 0x24, 0x03, 0x5F, 0xDB.toByte(), 0x55,
        0x2F, 0x38, 0x89.toByte(), 0x8A.toByte(), 0xEE.toByte(), 0xDE.toByte(), 0x3F, 0x69
    )
    private val DIGEST_SECRET_V2 = byteArrayOf(
        0x93.toByte(), 0xAC.toByte(), 0xDE.toByte(), 0xF7.toByte(), 0x6A, 0xCB.toByte(), 0x09, 0x85.toByte(),
        0x7D, 0xBF.toByte(), 0xE5.toByte(), 0x26, 0x1A, 0xAB.toByte(), 0xCD.toByte(), 0x78
    )
    private val DIGEST_SECRET_V3 = byteArrayOf(
        0x9C.toByte(), 0x27, 0x63, 0xA9.toByte(), 0xCC.toByte(), 0xE1.toByte(), 0x34, 0x76,
        0x6D, 0xE3.toByte(), 0xFF.toByte(), 0x61, 0x18, 0x20, 0x05, 0x53
    )
    private val MESSAGE_CHALLENGE = byteArrayOf(0x01, 0x00)
    private val MESSAGE_CHALLENGE_V4 = byteArrayOf(0x04, 0x00)
    private val MESSAGE_RESPONSE = byteArrayOf(0x01, 0x10)

    private fun digestSecret(authVersion: Int): ByteArray = when (authVersion) {
        1, 4 -> DIGEST_SECRET_V1
        2 -> DIGEST_SECRET_V2
        else -> DIGEST_SECRET_V3
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(data)
        }

    fun computeAuthChallenge(authVersion: Int, serverNonce: ByteArray, clientNonce: ByteArray): ByteArray {
        val doubleNonce = serverNonce + clientNonce
        val message = if (authVersion == 4) MESSAGE_CHALLENGE_V4 else MESSAGE_CHALLENGE
        val step1 = hmacSha256(digestSecret(authVersion) + message, doubleNonce)
        return hmacSha256(step1, doubleNonce)
    }

    fun computeAuthExpectedResponse(authVersion: Int, serverNonce: ByteArray, clientNonce: ByteArray): ByteArray {
        val doubleNonce = serverNonce + clientNonce
        val step1 = hmacSha256(digestSecret(authVersion) + MESSAGE_RESPONSE, doubleNonce)
        return hmacSha256(step1, doubleNonce)
    }

    fun buildAuthRequest(authVersion: Int, serverNonce: ByteArray, clientNonce: ByteArray): ByteArray {
        val challenge = computeAuthChallenge(authVersion, serverNonce, clientNonce)
        val nonce = byteArrayOf(
            ((authVersion ushr 8) and 0xFF).toByte(),
            (authVersion and 0xFF).toByte()
        ) + clientNonce
        return TlvCodec.buildMessage(SettingProtocol.SVC_SETTING, CMD_AUTH) {
            putBytes(0x01, challenge)
            putBytes(0x02, nonce)
        }
    }

    fun parseAuthResponse(body: ByteArray): ByteArray? {
        val c = TlvCursor(body)
        var response: ByteArray? = null
        while (c.next()) {
            if (c.tag == 0x01) response = c.copyValue()
        }
        if (!c.valid || response == null || response.isEmpty()) return null
        val status = TlvCodec.readStatus7F(body)
        if (status >= 0 && status != SettingProtocol.STATUS_SUCCESS) return null
        return response
    }

    fun buildLinkParamsRequest(): ByteArray =
        TlvCodec.buildMessage(SettingProtocol.SVC_SETTING, CMD_LINK_PARAMS) {
            putEmpty(0x01)
            putEmpty(0x02)
            putEmpty(0x03)
            putEmpty(0x04)
        }

    fun parseLinkParams(body: ByteArray): WatchLinkParams? {
        val c = TlvCursor(body)
        var version: Int? = null
        var sliceSize: Int? = null
        var mtu: Int? = null
        var authVersion: Int? = null
        var serverNonce: ByteArray? = null
        // Omitted tag 0x07 means no HiChain (0), matching Gadgetbridge's DeviceConfig default.
        var deviceSupportType = 0
        var authAlgo = -1
        var bondState = -1
        var encryptMethod = -1
        while (c.next()) {
            when (c.tag) {
                0x01 -> if (c.len in 1..2) version = c.asInt()
                0x02 -> if (c.len in 1..2) sliceSize = c.asInt()
                0x03 -> if (c.len in 1..2) mtu = c.asInt()
                0x05 -> if (c.len >= 18) {
                    val value = c.copyValue()
                    authVersion = value[1].toInt() and 0xFF
                    serverNonce = value.copyOfRange(2, 18)
                }
                0x07 -> if (c.len in 1..2) deviceSupportType = c.asInt()
                0x08 -> if (c.len in 1..2) authAlgo = c.asInt()
                0x09 -> if (c.len in 1..2) bondState = c.asInt()
                0x0C -> if (c.len in 1..2) encryptMethod = c.asInt()
            }
        }
        if (!c.valid || version == null || sliceSize == null || mtu == null || serverNonce == null) return null
        val status = TlvCodec.readStatus7F(body)
        if (status >= 0 && status != SettingProtocol.STATUS_SUCCESS) return null
        return WatchLinkParams(
            version, sliceSize, mtu, authVersion ?: -1, serverNonce,
            deviceSupportType, authAlgo, bondState, encryptMethod
        )
    }

    fun buildDeviceStatusRequest(): ByteArray =
        TlvCodec.buildMessage(SettingProtocol.SVC_SETTING, CMD_DEVICE_STATUS) { putEmpty(0x01) }

    fun parseDeviceStatus(body: ByteArray): Int? {
        val c = TlvCursor(body)
        var status: Int? = null
        while (c.next()) {
            if (c.tag == 0x01 && c.len in 1..2) status = c.asInt()
        }
        return if (c.valid) status ?: -1 else null
    }

    fun isAuthenticatableStatus(status: Int): Boolean = status == -1 || status == 0 || status == 1

    fun authModeFor(deviceSupportType: Int): Int? = when (deviceSupportType) {
        1, 2, 3 -> 2
        4 -> 4
        else -> null
    }

    fun buildSecurityNegotiationRequest(authMode: Int, reconnect: Boolean, selfAuthId: ByteArray): ByteArray =
        TlvCodec.buildMessage(SettingProtocol.SVC_SETTING, CMD_SECURITY_NEGOTIATION) {
            putByte(0x01, authMode)
            putByte(0x02, if (reconnect) PAIR_RECONNECT else PAIR_FIRST)
            putBytes(0x03, selfAuthId)
        }

    fun parseSecurityNegotiation(body: ByteArray): SecurityNegotiation? {
        val c = TlvCursor(body)
        var authType: Int? = null
        var pairType: Int? = null
        var nonce = ByteArray(0)
        while (c.next()) {
            when (c.tag) {
                0x01 -> if (c.len in 1..2) authType = c.asInt()
                0x02 -> if (c.len in 1..2) pairType = c.asInt()
                0x03 -> nonce = c.copyValue()
            }
        }
        if (!c.valid) return null
        val status = TlvCodec.readStatus7F(body)
        if (status >= 0 && status != SettingProtocol.STATUS_SUCCESS) return null
        return SecurityNegotiation(authType ?: -1, pairType ?: -1, nonce, status)
    }

    fun buildPermissionCheckResponse(permission: Int): ByteArray =
        TlvCodec.buildMessage(SettingProtocol.SVC_SETTING, CMD_PERMISSION_CHECK) {
            putU16BE(0x01, permission)
            putU16BE(0x02, 0)
        }

    fun parsePermissionCheck(body: ByteArray): Int? {
        val c = TlvCursor(body)
        var permission: Int? = null
        while (c.next()) {
            if (c.tag == 0x01 && c.len in 1..4) permission = c.asInt()
        }
        return if (c.valid) permission else null
    }
}
