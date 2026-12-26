package com.thrall.band

import com.thrall.band.ble.TlvBuilder
import com.thrall.band.ble.TlvCursor
import com.thrall.band.ble.protocol.SecurityNegotiation
import com.thrall.band.ble.protocol.WatchAuthProtocol
import com.thrall.band.ble.protocol.WatchLinkParams
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchAuthProtocolTest {
    private val serverNonce = ByteArray(16) { (it * 0x11).toByte() }
    private val authId = ByteArray(32) { (it + 1).toByte() }

    /** Link-params reply carrying only the four required tags. */
    private fun linkParams(tag05: ByteArray = byteArrayOf(0, 1) + serverNonce) = TlvBuilder().apply {
        putByte(0x01, 2)
        putU16BE(0x02, 1018)
        putU16BE(0x03, 495)
        putBytes(0x05, tag05)
    }

    private fun withoutTag(body: ByteArray, tag: Int): ByteArray {
        val kept = TlvBuilder()
        val cursor = TlvCursor(body)
        while (cursor.next()) if (cursor.tag != tag) kept.putBytes(cursor.tag, cursor.copyValue())
        return kept.toByteArray()
    }

    @Test
    fun linkParamsRequestIsFourEmptyTagsAndCommandIdsMatchTheWire() {
        assertArrayEquals(
            byteArrayOf(0x01, 0x01, 0x01, 0x00, 0x02, 0x00, 0x03, 0x00, 0x04, 0x00),
            WatchAuthProtocol.buildLinkParamsRequest()
        )
        assertEquals(0x01, WatchAuthProtocol.CMD_LINK_PARAMS)
        assertEquals(0x02, WatchAuthProtocol.CMD_SUPPORTED_SERVICES)
        assertEquals(0x07, WatchAuthProtocol.CMD_PRODUCT_INFO)
        assertEquals(0x08, WatchAuthProtocol.CMD_BATTERY_INFO)
        assertEquals(0x16, WatchAuthProtocol.CMD_DEVICE_STATUS)
        assertEquals(0x28, WatchAuthProtocol.CMD_HICHAIN)
        assertEquals(0x33, WatchAuthProtocol.CMD_SECURITY_NEGOTIATION)
        assertEquals(0x38, WatchAuthProtocol.CMD_PERMISSION_CHECK)
    }

    @Test
    fun linkParamsReplyParsesRequiredAndOptionalFields() {
        val full = linkParams().apply {
            putByte(0x07, 2)
            putByte(0x08, 1)
            putByte(0x09, 1)
            putByte(0x0C, 1)
            putU32BE(0x7F, 100_000)
        }.toByteArray()
        assertEquals(WatchLinkParams(2, 1018, 495, 1, serverNonce, 2, 1, 1, 1), WatchAuthProtocol.parseLinkParams(full))

        val minimal = WatchLinkParams(2, 1018, 495, 1, serverNonce, 0, -1, -1, -1)
        assertEquals(minimal, WatchAuthProtocol.parseLinkParams(linkParams().toByteArray()))
        assertEquals(minimal, WatchAuthProtocol.parseLinkParams(linkParams().putEmpty(0x08).toByteArray()))
        assertEquals(minimal, WatchAuthProtocol.parseLinkParams(linkParams().putBytes(0x05, byteArrayOf(0, 1) + serverNonce + ByteArray(4)).toByteArray()))
        assertNotNull(WatchAuthProtocol.parseLinkParams(linkParams().putContainer(0x81) { putU32BE(0x7F, 100_000) }.toByteArray()))
    }

    @Test
    fun linkParamsReplyRejectsMissingOrBrokenFieldsAndErrorStatus() {
        assertNull(WatchAuthProtocol.parseLinkParams(ByteArray(0)))
        assertNull(WatchAuthProtocol.parseLinkParams(linkParams().putU32BE(0x7F, 108_001).toByteArray()))
        assertNull(WatchAuthProtocol.parseLinkParams(linkParams().putContainer(0x81) { putU32BE(0x7F, 100_004) }.toByteArray()))
        assertNull(WatchAuthProtocol.parseLinkParams(linkParams().toByteArray().copyOf(4)))
        for (missing in listOf(0x01, 0x02, 0x03, 0x05)) {
            assertNull("tag 0x${missing.toString(16)} must be required", WatchAuthProtocol.parseLinkParams(withoutTag(linkParams().toByteArray(), missing)))
        }
        assertNull(WatchAuthProtocol.parseLinkParams(linkParams(ByteArray(17)).toByteArray()))
        assertNull(WatchAuthProtocol.parseLinkParams(linkParams(byteArrayOf(0, 1)).toByteArray()))
    }

    @Test
    fun deviceStatusAndAuthModeRulesMatchTheWatchBehaviour() {
        assertArrayEquals(byteArrayOf(0x01, 0x16, 0x01, 0x00), WatchAuthProtocol.buildDeviceStatusRequest())
        assertEquals(1, WatchAuthProtocol.parseDeviceStatus(TlvBuilder().putByte(0x01, 1).toByteArray()))
        assertEquals(258, WatchAuthProtocol.parseDeviceStatus(TlvBuilder().putU16BE(0x01, 0x0102).toByteArray()))
        assertEquals(-1, WatchAuthProtocol.parseDeviceStatus(ByteArray(0)))
        assertEquals(-1, WatchAuthProtocol.parseDeviceStatus(TlvBuilder().putEmpty(0x02).toByteArray()))
        assertNull(WatchAuthProtocol.parseDeviceStatus(byteArrayOf(0x01, 0x02, 0x00)))

        for (status in listOf(-1, 0, 1)) assertTrue(WatchAuthProtocol.isAuthenticatableStatus(status))
        for (status in listOf(2, 3, 100, -2)) assertFalse(WatchAuthProtocol.isAuthenticatableStatus(status))

        assertEquals(2, WatchAuthProtocol.authModeFor(1))
        assertEquals(2, WatchAuthProtocol.authModeFor(2))
        assertEquals(2, WatchAuthProtocol.authModeFor(3))
        assertEquals(4, WatchAuthProtocol.authModeFor(4))
        for (unsupported in listOf(0, 5, -1)) assertNull(WatchAuthProtocol.authModeFor(unsupported))
    }

    @Test
    fun securityNegotiationCarriesPairTypeAndRoundTripsTheReply() {
        assertArrayEquals(
            byteArrayOf(0x01, 0x33, 0x01, 0x01, 0x02, 0x02, 0x01, 0x01, 0x03, 0x20) + authId,
            WatchAuthProtocol.buildSecurityNegotiationRequest(2, reconnect = false, selfAuthId = authId)
        )
        assertArrayEquals(
            byteArrayOf(0x01, 0x33, 0x01, 0x01, 0x04, 0x02, 0x01, 0x02, 0x03, 0x20) + authId,
            WatchAuthProtocol.buildSecurityNegotiationRequest(4, reconnect = true, selfAuthId = authId)
        )
        val reply = TlvBuilder().putByte(0x01, 2).putByte(0x02, 2).putBytes(0x03, serverNonce).toByteArray()
        assertEquals(SecurityNegotiation(2, 2, serverNonce, -1), WatchAuthProtocol.parseSecurityNegotiation(reply))
        val success = TlvBuilder().putByte(0x01, 2).putByte(0x02, 1).putU32BE(0x7F, 100_000).toByteArray()
        assertEquals(SecurityNegotiation(2, 1, ByteArray(0), 100_000), WatchAuthProtocol.parseSecurityNegotiation(success))
        assertEquals(SecurityNegotiation(-1, -1, ByteArray(0), -1), WatchAuthProtocol.parseSecurityNegotiation(ByteArray(0)))
        assertNull(WatchAuthProtocol.parseSecurityNegotiation(TlvBuilder().putByte(0x01, 2).putU32BE(0x7F, 100_004).toByteArray()))
        assertNull(WatchAuthProtocol.parseSecurityNegotiation(byteArrayOf(0x01, 0x02, 0x01)))
    }

    @Test
    fun permissionCheckRoundTripsAndRejectsBrokenRequests() {
        assertArrayEquals(
            byteArrayOf(0x01, 0x38, 0x01, 0x02, 0x00, 0x08, 0x02, 0x02, 0x00, 0x00),
            WatchAuthProtocol.buildPermissionCheckResponse(0x0008)
        )
        assertEquals(8, WatchAuthProtocol.parsePermissionCheck(TlvBuilder().putU16BE(0x01, 0x0008).toByteArray()))
        assertEquals(5, WatchAuthProtocol.parsePermissionCheck(TlvBuilder().putByte(0x01, 5).toByteArray()))
        assertNull(WatchAuthProtocol.parsePermissionCheck(TlvBuilder().putU16BE(0x02, 0x0008).toByteArray()))
        assertNull(WatchAuthProtocol.parsePermissionCheck(byteArrayOf(0x01, 0x02, 0x00)))
    }

    @Test
    fun normalModeAuthBuildsChallengeAndParsesResponse() {
        assertEquals(0x13, WatchAuthProtocol.CMD_AUTH)
        val clientNonce = ByteArray(16) { (it * 7 + 3).toByte() }
        val challengeV1 = WatchAuthProtocol.computeAuthChallenge(1, serverNonce, clientNonce)
        val challengeV4 = WatchAuthProtocol.computeAuthChallenge(4, serverNonce, clientNonce)
        assertEquals(32, challengeV1.size)
        assertEquals(32, challengeV4.size)
        assertFalse(challengeV1.contentEquals(challengeV4))

        val responseV1 = WatchAuthProtocol.computeAuthExpectedResponse(1, serverNonce, clientNonce)
        val responseV4 = WatchAuthProtocol.computeAuthExpectedResponse(4, serverNonce, clientNonce)
        assertEquals(32, responseV1.size)
        assertArrayEquals(responseV1, responseV4)

        val request = WatchAuthProtocol.buildAuthRequest(4, serverNonce, clientNonce)
        val cursor = TlvCursor(request.copyOfRange(2, request.size))
        var tag01: ByteArray? = null
        var tag02: ByteArray? = null
        while (cursor.next()) {
            if (cursor.tag == 0x01) tag01 = cursor.copyValue()
            if (cursor.tag == 0x02) tag02 = cursor.copyValue()
        }
        assertArrayEquals(challengeV4, tag01)
        assertArrayEquals(byteArrayOf(0x00, 0x04) + clientNonce, tag02)

        val reply = TlvBuilder().putBytes(0x01, responseV4).toByteArray()
        assertArrayEquals(responseV4, WatchAuthProtocol.parseAuthResponse(reply))
        assertNull(WatchAuthProtocol.parseAuthResponse(ByteArray(0)))
        assertNull(WatchAuthProtocol.parseAuthResponse(TlvBuilder().putBytes(0x01, responseV4).putU32BE(0x7F, 100_004).toByteArray()))
    }
}
