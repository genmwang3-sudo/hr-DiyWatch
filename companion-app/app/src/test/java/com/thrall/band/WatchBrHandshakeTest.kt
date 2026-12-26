package com.thrall.band

import com.thrall.band.auth.FakeWatchPakeServer
import com.thrall.band.auth.hexBytes
import com.thrall.band.auth.hexText
import com.thrall.band.auth.hichainData
import com.thrall.band.auth.replyFrame
import com.thrall.band.ble.LinkV2Codec
import com.thrall.band.ble.LinkV2StreamAssembler
import com.thrall.band.ble.MbbPacket
import com.thrall.band.ble.TlvCodec
import com.thrall.band.ble.WatchBrHandshake
import com.thrall.band.ble.WatchFrameChannel
import com.thrall.band.ble.WatchHandshakeResult
import com.thrall.band.ble.WatchHandshakeResult.Authenticated
import com.thrall.band.ble.WatchHandshakeResult.Rejected
import com.thrall.band.ble.WatchHandshakeTimeouts
import com.thrall.band.ble.auth.HiChainPakeClient.PakePeerIdentity
import com.thrall.band.ble.auth.HiChainPakeCrypto
import com.thrall.band.ble.auth.WatchAuthCredentials
import com.thrall.band.ble.protocol.WatchAuthProtocol
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchBrHandshakeTest {
    private val phoneSeed = "11".repeat(32).hexBytes()
    private val phoneAuthId = "22".repeat(32).hexBytes()
    private val watchSeed = "33".repeat(32).hexBytes()
    private val watchAuthId = "44".repeat(32).hexBytes()
    private val watchIdentity = PakePeerIdentity(watchAuthId, HiChainPakeCrypto.ed25519PublicKey(watchSeed))

    /** Honor watch on an in-memory link. Every answer travels through the real Link V2 framing and reassembly. */
    private inner class FakeWatchBr(
        val supportType: Int,
        val pairType: Int,
        val deviceStatus: Int? = 1,
        val authVersion: Int = 1
    ) : WatchFrameChannel {
        val server = FakeWatchPakeServer(watchSeed, watchAuthId, phoneSeed)
        val sent = mutableListOf<ByteArray>()
        val logs = mutableListOf<String>()
        var maxFrameSize = 0
        var mtuSize = 0
        var sliceSize = 1018
        var mtu = 495
        var tamperNormalAuthResponse = false
        private val linkServerNonce = ByteArray(16) { 0x55 }
        /** Commands this watch leaves unanswered. */
        var silent = emptySet<Int>()
        /** Commands answered with a truncated body instead of the payload. */
        var malformed = emptySet<Int>()
        /** Watch-initiated packets pushed ahead of the answer to a phone message; [phoneMessages] counts from 1. */
        var pushBeforeReply: (phoneMessages: Int, command: Int) -> List<ByteArray> = { _, _ -> emptyList() }
        /** Error status (tag 0x7F) answered instead of the payload, per command. */
        var errorStatus = emptyMap<Int, Long>()

        private val toPhone = Channel<ByteArray>(Channel.UNLIMITED)

        val commands get() = sent.map { it[1].toInt() and 0xFF }
        val hichainTypes get() = sent.filter { it[1] == 0x28.toByte() }.map { it.hichainData().first }

        override suspend fun send(mbbPayload: ByteArray): Boolean {
            sent += mbbPayload
            val command = mbbPayload[1].toInt() and 0xFF
            pushBeforeReply(sent.size, command).forEach { toPhone.send(it) }
            if (command !in silent) answer(mbbPayload)?.let { toPhone.send(it) }
            return true
        }

        override suspend fun receive(timeoutMs: Long): MbbPacket? {
            val payload = withTimeoutOrNull(timeoutMs) { toPhone.receiveCatching() }?.getOrNull() ?: return null
            return packet(payload)
        }

        override fun updateLinkParams(maxFrameSize: Int, mtuSize: Int) {
            this.maxFrameSize = maxFrameSize
            this.mtuSize = mtuSize
        }

        fun answer(payload: ByteArray): ByteArray? {
            val command = payload[1].toInt() and 0xFF
            errorStatus[command]?.let { return TlvCodec.buildMessage(0x01, command) { putU32BE(0x7F, it) } }
            if (command in malformed) return byteArrayOf(0x01, command.toByte(), 0x01, 0x01, 0x02)
            return when (command) {
                0x01 -> TlvCodec.buildMessage(0x01, 0x01) {
                    putByte(0x01, 2)
                    putU16BE(0x02, sliceSize)
                    putU16BE(0x03, mtu)
                    putBytes(0x05, byteArrayOf(0, authVersion.toByte()) + linkServerNonce)
                    putByte(0x07, supportType)
                    putByte(0x08, 1)
                    putByte(0x09, 1)
                    putByte(0x0C, 1)
                }
                0x13 -> {
                    val cursor = com.thrall.band.ble.TlvCursor(payload.copyOfRange(2, payload.size))
                    var challenge = ByteArray(0)
                    var nonce = ByteArray(0)
                    while (cursor.next()) {
                        if (cursor.tag == 0x01) challenge = cursor.copyValue()
                        if (cursor.tag == 0x02) nonce = cursor.copyValue()
                    }
                    val clientNonce = nonce.copyOfRange(2, nonce.size)
                    val expected = WatchAuthProtocol.computeAuthChallenge(authVersion, linkServerNonce, clientNonce)
                    if (!challenge.contentEquals(expected)) {
                        TlvCodec.buildMessage(0x01, 0x13) { putU32BE(0x7F, 100_004) }
                    } else {
                        val response = WatchAuthProtocol.computeAuthExpectedResponse(authVersion, linkServerNonce, clientNonce)
                        if (tamperNormalAuthResponse) response[0] = (response[0].toInt() xor 0xFF).toByte()
                        TlvCodec.buildMessage(0x01, 0x13) { putBytes(0x01, response) }
                    }
                }
                0x16 -> TlvCodec.buildMessage(0x01, 0x16) { deviceStatus?.let { putByte(0x01, it) } }
                0x33 -> TlvCodec.buildMessage(0x01, 0x33) {
                    putByte(0x01, 2)
                    putByte(0x02, pairType)
                    putBytes(0x03, ByteArray(16) { 0x66 })
                }
                0x28 -> byteArrayOf(0x01, 0x28) + server.respond(payload)
                else -> null
            }
        }
    }

    private fun credentials(bound: Boolean = false) = WatchAuthCredentials(
        phoneSeed, phoneAuthId, if (bound) watchAuthId else null, if (bound) watchIdentity.authPk else null
    )

    private suspend fun handshake(
        watch: FakeWatchBr,
        bound: Boolean = false,
        replyPermissionChecks: Boolean = false,
        timeouts: WatchHandshakeTimeouts = WatchHandshakeTimeouts()
    ): WatchHandshakeResult =
        WatchBrHandshake(watch, credentials(bound), { watch.logs += it }, replyPermissionChecks, timeouts).run()

    /** Frames the message like the watch would, then reassembles it from arbitrary stream chunks. */
    private fun packet(mbb: ByteArray): MbbPacket {
        var parsed: MbbPacket? = null
        val assembler = LinkV2StreamAssembler(onPacket = { parsed = it })
        val stream = LinkV2Codec.pack(mbb, 96).fold(byteArrayOf()) { acc, frame -> acc + frame }
        stream.toList().chunked(5).forEach { assembler.feed(it.toByteArray()) }
        return checkNotNull(parsed)
    }

    private fun permissionCheck(permission: Int) = TlvCodec.buildMessage(0x01, WatchAuthProtocol.CMD_PERMISSION_CHECK) {
        putU16BE(0x01, permission)
    }

    private fun assertNoKeyMaterialInLogs(watch: FakeWatchBr) {
        val secrets = listOfNotNull(
            watch.server.bindPin, phoneSeed.hexText(), phoneAuthId.hexText(), watchIdentity.authPk.hexText()
        )
        secrets.forEach { secret ->
            watch.logs.forEach { line -> assertFalse("log leaks key material: $line", line.contains(secret, ignoreCase = true)) }
        }
    }

    @Test
    fun firstBindRunsLinkStatusNegotiationAndPakeThenReturnsThePeerIdentity() = runBlocking {
        val watch = FakeWatchBr(supportType = 2, pairType = WatchAuthProtocol.PAIR_FIRST)

        val result = handshake(watch)

        assertEquals(Authenticated(watchIdentity), result)
        assertEquals(listOf(0x01, 0x16, 0x33, 0x28, 0x28, 0x28, 0x28), watch.commands)
        assertArrayEquals(WatchAuthProtocol.buildLinkParamsRequest(), watch.sent[0])
        assertArrayEquals(WatchAuthProtocol.buildDeviceStatusRequest(), watch.sent[1])
        assertArrayEquals(WatchAuthProtocol.buildSecurityNegotiationRequest(2, reconnect = false, selfAuthId = phoneAuthId), watch.sent[2])
        assertEquals(listOf(1, 2, 2, 2), watch.hichainTypes)
        assertEquals(1018, watch.maxFrameSize)
        assertEquals(495, watch.mtuSize)
        assertTrue(watch.server.clientProofAccepted)
        assertTrue(watch.server.clientIdentityAccepted)
        assertTrue(
            watch.logs.any {
                it.startsWith("LINK_PARAMS proto=2 slice=1018 mtu=495 authVer=1 supportType=2 authAlgo=1 bondState=1 encryptMethod=1")
            }
        )
        assertTrue(watch.logs.any { it.contains("pairType=1 stsReconnect=false") })
        assertFalse(watch.logs.any { it.contains("skip HiChain") })
        assertNoKeyMaterialInLogs(watch)
    }

    @Test
    fun stsReconnectAnswersAPermissionCheckThatArrivesBeforeTheStsResponseWhenAskedTo() = runBlocking {
        val watch = FakeWatchBr(supportType = 2, pairType = WatchAuthProtocol.PAIR_RECONNECT)
        // Seen on a real Honor watch: the request lands behind AUTH_START (the 4th phone message), before its response.
        watch.pushBeforeReply = { phoneMessages, _ ->
            if (phoneMessages == 4) listOf(permissionCheck(0x0002)) else emptyList()
        }

        val result = handshake(watch, bound = true, replyPermissionChecks = true)

        assertEquals(Authenticated(null), result)
        assertEquals(listOf(0x01, 0x16, 0x33, 0x28, 0x38, 0x28), watch.commands)
        assertArrayEquals(WatchAuthProtocol.buildSecurityNegotiationRequest(2, reconnect = true, selfAuthId = phoneAuthId), watch.sent[2])
        assertArrayEquals(WatchAuthProtocol.buildPermissionCheckResponse(0x0002), watch.sent[4])
        assertEquals(listOf(2, 2), watch.hichainTypes)
        assertTrue(watch.server.clientProofAccepted)
        assertFalse(watch.server.clientIdentityAccepted)
        assertTrue(watch.logs.any { it.contains("stsReconnect=true") })
        assertTrue(watch.logs.any { it.startsWith("PERMISSION_CHECK permission=2") && it.endsWith("answered=true") })
        assertNoKeyMaterialInLogs(watch)
    }

    @Test
    fun aPermissionCheckIsLoggedButLeftUnansweredDuringTheHandshakeByDefault() = runBlocking {
        val watch = FakeWatchBr(supportType = 2, pairType = WatchAuthProtocol.PAIR_RECONNECT)
        watch.pushBeforeReply = { phoneMessages, _ ->
            if (phoneMessages == 4) listOf(permissionCheck(0x0002), permissionCheck(0x0001)) else emptyList()
        }

        val result = handshake(watch, bound = true)

        assertEquals(Authenticated(null), result)
        assertEquals(listOf(0x01, 0x16, 0x33, 0x28, 0x28), watch.commands)
        assertEquals(
            listOf(2, 1),
            watch.logs.filter { it.startsWith("PERMISSION_CHECK permission=") && it.endsWith("answered=false") }
                .map { it.substringAfter("permission=").substringBefore(' ').toInt() }
        )
        assertNoKeyMaterialInLogs(watch)
    }

    @Test
    fun aReconnectTheWatchDowngradesToFirstPairFallsBackToAFullBind() = runBlocking {
        val watch = FakeWatchBr(supportType = 2, pairType = WatchAuthProtocol.PAIR_FIRST)

        val result = handshake(watch, bound = true)

        assertEquals(Authenticated(watchIdentity), result)
        assertArrayEquals(WatchAuthProtocol.buildSecurityNegotiationRequest(2, reconnect = true, selfAuthId = phoneAuthId), watch.sent[2])
        assertEquals(listOf(1, 2, 2, 2), watch.hichainTypes)
        assertTrue(watch.server.clientIdentityAccepted)
        assertTrue(watch.logs.any { it.contains("pairType=1 stsReconnect=false") })
    }

    @Test
    fun aDeviceStatusThatCannotAuthenticateAbortsBeforeAnyNegotiation() = runBlocking {
        for (status in listOf(2, 3, 100)) {
            val watch = FakeWatchBr(supportType = 2, pairType = 1, deviceStatus = status)

            assertEquals(Rejected("device-status", "deviceStatus=$status"), handshake(watch))

            assertEquals(listOf(0x01, 0x16), watch.commands)
        }
        // No status tag at all reads as -1, which some watches answer instead of 0 or 1.
        for (status in listOf(null, 0, 1)) {
            val watch = FakeWatchBr(supportType = 0, pairType = 1, deviceStatus = status)
            assertEquals(Authenticated(null), handshake(watch))
        }
    }

    @Test
    fun aWatchWithoutHichainIsReadyAfterTheStatusCheck() = runBlocking {
        val watch = FakeWatchBr(supportType = 0, pairType = 1)

        assertEquals(Authenticated(null), handshake(watch, bound = true))

        assertEquals(listOf(0x01, 0x16, 0x13), watch.commands)
        assertTrue(watch.logs.any { it == "NORMAL_AUTH_OK authVer=1" })
        assertNull(watch.server.bindPin)
    }

    @Test
    fun normalModeAuthVersion4SucceedsAndRejectsTamperedReply() = runBlocking {
        val okWatch = FakeWatchBr(supportType = 0, pairType = 1, authVersion = 4)
        assertEquals(Authenticated(null), handshake(okWatch))
        assertEquals(listOf(0x01, 0x16, 0x13), okWatch.commands)
        assertTrue(okWatch.logs.any { it == "NORMAL_AUTH_OK authVer=4" })

        val badWatch = FakeWatchBr(supportType = 0, pairType = 1, authVersion = 4).apply {
            tamperNormalAuthResponse = true
        }
        assertEquals(Rejected("normal-auth", "challenge mismatch"), handshake(badWatch))
    }

    @Test
    fun theAuthModeFollowsTheSupportedAuthType() = runBlocking {
        for ((supportType, authMode) in listOf(1 to 2, 3 to 2, 4 to 4)) {
            val watch = FakeWatchBr(supportType = supportType, pairType = 1)

            assertEquals(Authenticated(watchIdentity), handshake(watch))

            assertArrayEquals(
                WatchAuthProtocol.buildSecurityNegotiationRequest(authMode, reconnect = false, selfAuthId = phoneAuthId),
                watch.sent[2]
            )
        }
    }

    @Test
    fun anUnknownAuthTypeIsRejectedAfterTheStatusCheck() = runBlocking {
        for (supportType in listOf(5, 255)) {
            val watch = FakeWatchBr(supportType = supportType, pairType = 1)

            assertEquals(Rejected("link-params", "unsupported deviceSupportType=$supportType"), handshake(watch))

            assertEquals(listOf(0x01, 0x16), watch.commands)
        }
    }

    @Test
    fun identityFramesFromTheWatchAreSkippedWhileWaitingForPakeReplies() = runBlocking {
        val watch = FakeWatchBr(supportType = 2, pairType = 1)
        val identity = byteArrayOf(0x01, WatchAuthProtocol.CMD_HICHAIN.toByte()) + replyFrame(3, "device-id".toByteArray())
        watch.pushBeforeReply = { _, command -> if (command == 0x28) listOf(identity, identity) else emptyList() }

        assertEquals(Authenticated(watchIdentity), handshake(watch))

        assertEquals(listOf(1, 2, 2, 2), watch.hichainTypes)
        assertEquals(8, watch.logs.count { it == "HICHAIN_IDENTITY_FRAME skipped" })
    }

    @Test
    fun aWatchThatStopsAnsweringIsRejectedAtTheStepThatTimedOut() = runBlocking {
        val quick = WatchHandshakeTimeouts(stepMs = 60L, hichainStepMs = 60L)

        val linkParams = FakeWatchBr(2, 1).apply { silent = setOf(0x01) }
        assertEquals(Rejected("link-params", "timeout"), handshake(linkParams, timeouts = quick))
        assertEquals(listOf(0x01), linkParams.commands)

        val status = FakeWatchBr(2, 1).apply { silent = setOf(0x16) }
        assertEquals(Rejected("device-status", "timeout"), handshake(status, timeouts = quick))
        assertEquals(listOf(0x01, 0x16), status.commands)

        val negotiation = FakeWatchBr(2, 1).apply { silent = setOf(0x33) }
        assertEquals(Rejected("security-negotiation", "timeout"), handshake(negotiation, timeouts = quick))
        assertEquals(listOf(0x01, 0x16, 0x33), negotiation.commands)

        val pake = FakeWatchBr(2, 1).apply { silent = setOf(0x28) }
        assertEquals(Rejected("hichain", "timeout"), handshake(pake, timeouts = quick))
        assertEquals(listOf(0x01, 0x16, 0x33, 0x28), pake.commands)
    }

    @Test
    fun errorStatusRepliesRejectTheStepThatReceivedThem() = runBlocking {
        val negotiation = FakeWatchBr(2, 1).apply { errorStatus = mapOf(0x33 to 100_004L) }
        assertEquals(Rejected("security-negotiation", "status=100004"), handshake(negotiation))
        assertEquals(listOf(0x01, 0x16, 0x33), negotiation.commands)

        val status = FakeWatchBr(2, 1).apply { errorStatus = mapOf(0x16 to 108_001L) }
        assertEquals(Rejected("device-status", "status=108001"), handshake(status))

        val linkParams = FakeWatchBr(2, 1).apply { errorStatus = mapOf(0x01 to 108_001L) }
        assertEquals(Rejected("link-params", "status=108001"), handshake(linkParams))
    }

    @Test
    fun unreadableLinkParametersAreRejectedWithoutTouchingTheLinkLimits() = runBlocking {
        val watch = FakeWatchBr(2, 1).apply { malformed = setOf(0x01) }

        assertEquals(Rejected("link-params", "unreadable reply len=3"), handshake(watch))

        assertEquals(listOf(0x01), watch.commands)
        assertEquals(0, watch.maxFrameSize)
        assertEquals(0, watch.mtuSize)
    }

    @Test
    fun linkLimitsAreClampedToWhatTheLinkCodecAndRfcommCanCarry() = runBlocking {
        val huge = FakeWatchBr(2, 1).apply {
            sliceSize = 4000
            mtu = 1
        }
        assertEquals(Authenticated(watchIdentity), handshake(huge))
        assertEquals(2048, huge.maxFrameSize)
        assertEquals(23, huge.mtuSize)

        val tiny = FakeWatchBr(2, 1).apply {
            sliceSize = 10
            mtu = 9999
        }
        assertEquals(Authenticated(watchIdentity), handshake(tiny))
        assertEquals(64, tiny.maxFrameSize)
        assertEquals(2048, tiny.mtuSize)
    }

    @Test
    fun aFailedPakeStepIsReportedWithItsReason() = runBlocking {
        val watch = FakeWatchBr(2, 1).apply { server.corruptProof = true }

        assertEquals(Rejected("hichain", "PROOF_REJECTED"), handshake(watch))

        assertEquals(listOf(0x01, 0x16, 0x33, 0x28, 0x28, 0x28), watch.commands)
        assertTrue(watch.logs.any { it == "WATCH_HANDSHAKE_REJECTED stage=hichain reason=PROOF_REJECTED" })
        assertNoKeyMaterialInLogs(watch)
    }
}
