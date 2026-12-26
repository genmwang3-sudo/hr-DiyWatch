package com.thrall.band.ble

import com.thrall.band.ble.auth.HiChainPakeClient
import com.thrall.band.ble.auth.WatchAuthCredentials
import com.thrall.band.ble.protocol.SettingProtocol
import com.thrall.band.ble.protocol.WatchAuthProtocol
import com.thrall.band.ble.protocol.WatchLinkParams
import java.security.SecureRandom

/** Request/reply exchange over one watch link, before any session exists. */
internal interface WatchFrameChannel {
    /** Writes one MBB message; false when the link dropped it. */
    suspend fun send(mbbPayload: ByteArray): Boolean

    /** Next packet from the watch, or null when none arrives within [timeoutMs]. */
    suspend fun receive(timeoutMs: Long): MbbPacket?

    /** Applies the frame and payload limits negotiated in the link parameters. */
    fun updateLinkParams(maxFrameSize: Int, mtuSize: Int)
}

internal data class WatchHandshakeTimeouts(val stepMs: Long = 10_000L, val hichainStepMs: Long = 30_000L)

internal sealed interface WatchHandshakeResult {
    /** [peerIdentity] is present after a full bind and null after an STS reconnect. */
    data class Authenticated(val peerIdentity: HiChainPakeClient.PakePeerIdentity?) : WatchHandshakeResult

    /** [stage] is the step that gave up; [reason] never contains key material. */
    data class Rejected(val stage: String, val reason: String) : WatchHandshakeResult
}

/**
 * BR/EDR watch authentication: link parameters, device status, security negotiation, then HiChain PAKE.
 * A stored peer identity makes it request an STS reconnect, but the watch decides through the negotiated
 * pair type and may downgrade the connection to a full bind.
 *
 * A permission check (0x38) the watch sends meanwhile is only answered when [replyPermissionChecks] is set:
 * the reference implementation reports that the Honor Watch 5 rejects an answer during authentication and
 * then never sends the STS response, so by default such requests are logged and left alone.
 */
internal class WatchBrHandshake(
    private val channel: WatchFrameChannel,
    private val credentials: WatchAuthCredentials,
    private val log: (String) -> Unit,
    private val replyPermissionChecks: Boolean = false,
    private val timeouts: WatchHandshakeTimeouts = WatchHandshakeTimeouts(),
    private val clientNonceProvider: () -> ByteArray = { ByteArray(16).also(SecureRandom()::nextBytes) }
) {
    suspend fun run(): WatchHandshakeResult = try {
        authenticate()
    } catch (e: Rejection) {
        log("WATCH_HANDSHAKE_REJECTED stage=${e.stage} reason=${e.reason}")
        WatchHandshakeResult.Rejected(e.stage, e.reason)
    }

    private suspend fun authenticate(): WatchHandshakeResult {
        val params = exchange(
            STAGE_LINK_PARAMS, WatchAuthProtocol.CMD_LINK_PARAMS, WatchAuthProtocol.buildLinkParamsRequest(), timeouts.stepMs
        ) { WatchAuthProtocol.parseLinkParams(it.body) }
        val maxFrameSize = params.sliceSize.coerceIn(MIN_FRAME_SIZE, MAX_FRAME_SIZE)
        val mtuSize = params.mtu.coerceIn(MIN_MTU, MAX_MTU)
        channel.updateLinkParams(maxFrameSize, mtuSize)
        log(
            "LINK_PARAMS proto=${params.protocolVersion} slice=${params.sliceSize} mtu=${params.mtu} " +
                "authVer=${params.authVersion} supportType=${params.deviceSupportType} authAlgo=${params.authAlgo} " +
                "bondState=${params.bondState} encryptMethod=${params.encryptMethod}"
        )
        val status = exchange(
            STAGE_DEVICE_STATUS, WatchAuthProtocol.CMD_DEVICE_STATUS, WatchAuthProtocol.buildDeviceStatusRequest(), timeouts.stepMs
        ) { WatchAuthProtocol.parseDeviceStatus(it.body) }
        log("DEVICE_STATUS status=$status")
        if (!WatchAuthProtocol.isAuthenticatableStatus(status)) reject(STAGE_DEVICE_STATUS, "deviceStatus=$status")
        val authMode = WatchAuthProtocol.authModeFor(params.deviceSupportType)
        if (authMode == null) {
            if (params.deviceSupportType != 0) {
                reject(STAGE_LINK_PARAMS, "unsupported deviceSupportType=${params.deviceSupportType}")
            }
            return authenticateNormalMode(params)
        }
        val reconnect = credentials.peerAuthPk != null
        val negotiation = exchange(
            STAGE_SECURITY_NEGOTIATION, WatchAuthProtocol.CMD_SECURITY_NEGOTIATION,
            WatchAuthProtocol.buildSecurityNegotiationRequest(authMode, reconnect, credentials.selfAuthId), timeouts.stepMs
        ) { WatchAuthProtocol.parseSecurityNegotiation(it.body) }
        val stsReconnect = negotiation.pairType == WatchAuthProtocol.PAIR_RECONNECT && reconnect
        log("SECURITY_NEGOTIATION authType=${negotiation.authType} pairType=${negotiation.pairType} stsReconnect=$stsReconnect")
        return authenticateHiChain(stsReconnect)
    }

    private suspend fun authenticateNormalMode(params: WatchLinkParams): WatchHandshakeResult {
        val clientNonce = clientNonceProvider()
        val request = WatchAuthProtocol.buildAuthRequest(params.authVersion, params.serverNonce, clientNonce)
        val actual = exchange(
            STAGE_NORMAL_AUTH, WatchAuthProtocol.CMD_AUTH, request, timeouts.stepMs
        ) { WatchAuthProtocol.parseAuthResponse(it.body) }
        val expected = WatchAuthProtocol.computeAuthExpectedResponse(params.authVersion, params.serverNonce, clientNonce)
        if (!actual.contentEquals(expected)) reject(STAGE_NORMAL_AUTH, "challenge mismatch")
        log("NORMAL_AUTH_OK authVer=${params.authVersion}")
        return WatchHandshakeResult.Authenticated(null)
    }

    private suspend fun authenticateHiChain(stsReconnect: Boolean): WatchHandshakeResult {
        val client = HiChainPakeClient(credentials.identitySeed, credentials.selfAuthId)
        var step = client.start(stsReconnect, credentials.peerAuthPk)
        while (step is HiChainPakeClient.Step.Send) step = hichainRoundTrip(client, step)
        return when (step) {
            is HiChainPakeClient.Step.Authenticated -> {
                log("HICHAIN_AUTHENTICATED sts=$stsReconnect bound=${step.peerIdentity != null}")
                WatchHandshakeResult.Authenticated(step.peerIdentity)
            }
            is HiChainPakeClient.Step.Failed -> {
                val detail = step.detail.takeIf { it.isNotEmpty() }?.let { " $it" } ?: ""
                reject(STAGE_HICHAIN, "${step.reason}$detail")
            }
            // The loop above leaves no Send behind, and start() never ignores.
            is HiChainPakeClient.Step.Send, HiChainPakeClient.Step.Ignored -> reject(STAGE_HICHAIN, "unexpected step")
        }
    }

    private suspend fun hichainRoundTrip(client: HiChainPakeClient, send: HiChainPakeClient.Step.Send): HiChainPakeClient.Step {
        if (!channel.send(send.payload)) reject(STAGE_HICHAIN, "send failed: ${send.label}")
        log("HICHAIN_TX ${send.label}")
        val deadline = Deadline(minOf(send.timeoutMs, timeouts.hichainStepMs))
        while (true) {
            val step = client.onResponse(awaitReply(STAGE_HICHAIN, WatchAuthProtocol.CMD_HICHAIN, deadline).body)
            // The watch may interleave a dataType 3 identity frame; it carries nothing this flow uses.
            if (step != HiChainPakeClient.Step.Ignored) return step
            log("HICHAIN_IDENTITY_FRAME skipped")
        }
    }

    /** Sends [request], waits for the watch's answer to [command] and parses it. */
    private suspend fun <T : Any> exchange(
        stage: String, command: Int, request: ByteArray, timeoutMs: Long, parse: (MbbPacket) -> T?
    ): T {
        if (!channel.send(request)) reject(stage, "send failed")
        val reply = awaitReply(stage, command, Deadline(timeoutMs))
        return parse(reply) ?: reject(stage, "unreadable reply len=${reply.body.size}")
    }

    /**
     * Waits for the settings-service reply to [command]. Packets the watch initiates meanwhile are handled
     * or logged, never mistaken for that reply.
     */
    private suspend fun awaitReply(stage: String, command: Int, deadline: Deadline): MbbPacket {
        while (true) {
            val remaining = deadline.remainingMs()
            if (remaining <= 0L) break
            val packet = channel.receive(remaining) ?: break
            if (packet.serviceId == SettingProtocol.SVC_SETTING && packet.commandId == WatchAuthProtocol.CMD_PERMISSION_CHECK) {
                onPermissionCheck(packet)
                continue
            }
            if (packet.serviceId != SettingProtocol.SVC_SETTING || packet.commandId != command) {
                log("RX_UNEXPECTED svc=${hex(packet.serviceId)} cmd=${hex(packet.commandId)} awaiting=${hex(command)}")
                continue
            }
            if (packet.isEncrypted) reject(stage, "encrypted reply")
            if (packet.errorCode >= 0 && packet.errorCode != SettingProtocol.STATUS_SUCCESS) {
                reject(stage, "status=${packet.errorCode}")
            }
            return packet
        }
        return reject(stage, "timeout")
    }

    private suspend fun onPermissionCheck(packet: MbbPacket) {
        val permission = WatchAuthProtocol.parsePermissionCheck(packet.body)
        log("PERMISSION_CHECK permission=${permission ?: "unreadable"} len=${packet.body.size} answered=$replyPermissionChecks")
        if (permission == null || !replyPermissionChecks) return
        if (!channel.send(WatchAuthProtocol.buildPermissionCheckResponse(permission))) log("PERMISSION_CHECK_REPLY_FAILED")
    }

    private fun reject(stage: String, reason: String): Nothing = throw Rejection(stage, reason)

    private fun hex(value: Int) = value.toString(16).padStart(2, '0')

    private class Rejection(val stage: String, val reason: String) : RuntimeException(null, null, false, false)

    private class Deadline(timeoutMs: Long) {
        private val atNanos = System.nanoTime() + timeoutMs * 1_000_000L
        fun remainingMs(): Long = ((atNanos - System.nanoTime()) / 1_000_000L).coerceAtLeast(0L)
    }

    private companion object {
        const val STAGE_LINK_PARAMS = "link-params"
        const val STAGE_DEVICE_STATUS = "device-status"
        const val STAGE_NORMAL_AUTH = "normal-auth"
        const val STAGE_SECURITY_NEGOTIATION = "security-negotiation"
        const val STAGE_HICHAIN = "hichain"
        const val MIN_FRAME_SIZE = 64
        const val MAX_FRAME_SIZE = 2048
        const val MIN_MTU = 23
        const val MAX_MTU = 2048
    }
}
