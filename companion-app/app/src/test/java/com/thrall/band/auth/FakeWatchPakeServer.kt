package com.thrall.band.auth

import com.thrall.band.ble.TlvBuilder
import com.thrall.band.ble.TlvCodec
import com.thrall.band.ble.TlvCursor
import com.thrall.band.ble.auth.HiChainPakeCrypto
import com.thrall.band.ble.auth.HiChainPakeCrypto.EXCHANGE_REQUEST_AAD
import com.thrall.band.ble.auth.HiChainPakeCrypto.EXCHANGE_RESPONSE_AAD
import com.thrall.band.ble.auth.SessionKeys
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.nio.charset.StandardCharsets.UTF_8

private val HEX_DIGITS = "0123456789abcdef".toCharArray()

internal fun String.hexBytes(): ByteArray = ByteArray(length / 2) {
    ((Character.digit(this[2 * it], 16) shl 4) or Character.digit(this[2 * it + 1], 16)).toByte()
}

internal fun ByteArray.hexText(): String {
    val out = CharArray(size * 2)
    for (i in indices) {
        val value = this[i].toInt() and 0xFF
        out[2 * i] = HEX_DIGITS[value ushr 4]
        out[2 * i + 1] = HEX_DIGITS[value and 0xF]
    }
    return String(out)
}

internal fun json(vararg members: Pair<String, Any?>): String =
    members.joinToString(",", "{", "}") { (key, value) -> "\"$key\":${jsonValue(value)}" }

private fun jsonValue(value: Any?): String = when (value) {
    null -> "null"
    is Boolean -> value.toString()
    is Int -> value.toString()
    else -> "\"$value\""
}

/** Deterministic entropy: every call continues one running 0x01..0xFF,0x00 counter. */
internal class CounterRandom(private var next: Int = 1) : (Int) -> ByteArray {
    override fun invoke(size: Int): ByteArray = ByteArray(size) { (next++ and 0xFF).toByte() }
}

internal val X25519_BASE: ByteArray = ByteArray(32).also { it[0] = 9 }

internal fun replyFrame(dataType: Int, payload: ByteArray): ByteArray =
    TlvBuilder().putByte(0x01, dataType).putBytes(0x02, payload).toByteArray()

internal fun jsonReply(message: Int, vararg payload: Pair<String, Any?>): ByteArray =
    replyFrame(2, "{\"message\":$message,\"payload\":${json(*payload)}}".toByteArray(UTF_8))

/** Splits an outgoing `01 28` message into its dataType and payload. */
internal fun ByteArray.hichainData(): Pair<Int, ByteArray> {
    assertEquals(0x01, this[0].toInt() and 0xFF)
    assertEquals(0x28, this[1].toInt() and 0xFF)
    var dataType = -1
    var payload = ByteArray(0)
    val cursor = TlvCursor(copyOfRange(2, size))
    while (cursor.next()) {
        when (cursor.tag) {
            0x01 -> dataType = cursor.asInt()
            0x02 -> payload = cursor.copyValue()
        }
    }
    assertTrue(cursor.valid)
    return dataType to payload
}

internal fun ByteArray.jsonText(): String = String(hichainData().second, UTF_8)

/** Rewrites a JSON reply body while keeping its TLV framing. */
internal fun ByteArray.editJsonReply(edit: (JsonObject) -> JsonObject): ByteArray {
    var dataType = -1
    var payload = ByteArray(0)
    val cursor = TlvCursor(this)
    while (cursor.next()) {
        when (cursor.tag) {
            0x01 -> dataType = cursor.asInt()
            0x02 -> payload = cursor.copyValue()
        }
    }
    val rewritten = edit(Json.parseToJsonElement(String(payload, UTF_8)) as JsonObject)
    return replyFrame(dataType, rewritten.toString().toByteArray(UTF_8))
}

internal fun JsonObject.withField(key: String, value: JsonElement): JsonObject =
    JsonObject(toMap() + (key to value))

/** Watch side of the `01 28` flow, written on the same primitives as the client. */
internal class FakeWatchPakeServer(
    private val watchSeed: ByteArray,
    private val watchAuthId: ByteArray,
    private val phoneSeed: ByteArray,
    entropy: (Int) -> ByteArray = CounterRandom(0xA0)
) {
    /** Added to every JSON reply instead of, or next to, the normal payload. */
    var errorCode: Int? = null
    /** Sends a proof computed over swapped challenges. */
    var corruptProof = false
    /** Signs a different transcript than the one the client verifies. */
    var signOtherTranscript = false
    /** Sends only the 64-byte signature, without the identity JSON in front of it. */
    var identityOmitted = false
    var transformPeerInfo: (String) -> String = { it }
    var rewriteReply: ((ByteArray) -> ByteArray)? = null

    var clientProofAccepted = false
        private set
    var clientIdentityAccepted = false
        private set
    var bindPin: String? = null
        private set
    var salt = ByteArray(0)
        private set
    var nonce = ByteArray(0)
        private set
    var challenge = ByteArray(0)
        private set
    var epk = ByteArray(0)
        private set

    private val random = entropy
    private val keyExchangePrivate = random(32)
    private var pin = ""
    private var pakePrivate = ByteArray(0)
    private var clientChallenge = ByteArray(0)
    private var keys = SessionKeys(ByteArray(0), ByteArray(0))

    fun respond(clientMessage: ByteArray): ByteArray {
        val (dataType, payload) = clientMessage.hichainData()
        val reply = if (dataType == 1) keyExchange(payload) else jsonReply(payload)
        return rewriteReply?.invoke(reply) ?: reply
    }

    private fun keyExchange(clientPublic: ByteArray): ByteArray {
        pin = HiChainPakeCrypto.deriveBindPin(HiChainPakeCrypto.x25519(keyExchangePrivate, clientPublic))
        bindPin = pin
        return replyFrame(1, HiChainPakeCrypto.x25519(keyExchangePrivate, X25519_BASE))
    }

    private fun jsonReply(payload: ByteArray): ByteArray {
        val request = Json.parseToJsonElement(String(payload, UTF_8)) as JsonObject
        val requestPayload = request["payload"] as JsonObject
        val fields = LinkedHashMap<String, Any>()
        val code = when (request.getValue("message").jsonPrimitive.int) {
            1 -> {
                openPakeSession(pin)
                challengeFields(fields)
                32769
            }
            2 -> {
                acceptClientProof(requestPayload)
                fields["kcfData"] = serverProof().hexText()
                32770
            }
            3 -> {
                fields["exAuthInfo"] = exchangeResponse(requestPayload)
                32771
            }
            17 -> {
                nonce = random(16)
                openPakeSession(
                    HiChainPakeCrypto.deriveStsPin(
                        HiChainPakeCrypto.stsPsk(watchSeed, HiChainPakeCrypto.ed25519PublicKey(phoneSeed)),
                        nonce
                    )
                )
                challengeFields(fields)
                fields["nonce"] = nonce.hexText()
                fields["peerAuthId"] = watchAuthId.hexText()
                32785
            }
            18 -> {
                acceptClientProof(requestPayload)
                fields["kcfData"] = serverProof().hexText()
                32786
            }
            else -> error("unexpected client message ${request["message"]}")
        }
        errorCode?.let { fields["errorCode"] = it }
        val body = "{\"message\":$code,\"payload\":${json(*fields.toList().toTypedArray())}}"
        return replyFrame(2, body.toByteArray(UTF_8))
    }

    private fun challengeFields(fields: MutableMap<String, Any>) {
        fields["challenge"] = challenge.hexText()
        fields["salt"] = salt.hexText()
        fields["epk"] = epk.hexText()
    }

    private fun openPakeSession(pakePassword: String) {
        pin = pakePassword
        salt = random(16)
        pakePrivate = random(32)
        challenge = random(16)
        epk = HiChainPakeCrypto.x25519(
            pakePrivate,
            HiChainPakeCrypto.hashToCurve25519(HiChainPakeCrypto.passwordKey(pin, salt))
        )
    }

    private fun acceptClientProof(request: JsonObject) {
        clientChallenge = request.getValue("challenge").jsonPrimitive.content.hexBytes()
        val clientEpk = request.getValue("epk").jsonPrimitive.content.hexBytes()
        keys = HiChainPakeCrypto.sessionKeys(HiChainPakeCrypto.x25519(pakePrivate, clientEpk), salt)
        clientProofAccepted = request.getValue("kcfData").jsonPrimitive.content.hexBytes()
            .contentEquals(HiChainPakeCrypto.proof(keys.kcfKey, clientChallenge, challenge))
    }

    private fun serverProof(): ByteArray = HiChainPakeCrypto.proof(
        keys.kcfKey,
        if (corruptProof) clientChallenge else challenge,
        if (corruptProof) challenge else clientChallenge
    )

    private fun exchangeResponse(request: JsonObject): String {
        val encrypted = request.getValue("exAuthInfo").jsonPrimitive.content.hexBytes()
        val plain = HiChainPakeCrypto.decryptAesGcm(encrypted, keys.sessionKey, EXCHANGE_REQUEST_AAD)
        val info = plain.copyOfRange(0, plain.size - 64)
        val signature = plain.copyOfRange(plain.size - 64, plain.size)
        // Each side signs its own challenge first, so the phone's transcript starts with its challenge.
        clientIdentityAccepted = HiChainPakeCrypto.ed25519Verify(
            HiChainPakeCrypto.sha256(clientChallenge + challenge + info),
            signature,
            HiChainPakeCrypto.ed25519PublicKey(phoneSeed)
        )
        val peerInfo = transformPeerInfo(
            json("authId" to watchAuthId.hexText(), "authPk" to HiChainPakeCrypto.ed25519PublicKey(watchSeed).hexText())
        ).toByteArray(UTF_8)
        val transcript = if (signOtherTranscript) {
            HiChainPakeCrypto.sha256(clientChallenge + challenge + peerInfo)
        } else {
            HiChainPakeCrypto.sha256(challenge + clientChallenge + peerInfo)
        }
        val body = if (identityOmitted) ByteArray(0) else peerInfo
        return HiChainPakeCrypto.encryptAesGcm(
            body + HiChainPakeCrypto.ed25519Sign(watchSeed, transcript),
            keys.sessionKey,
            EXCHANGE_RESPONSE_AAD
        ).hexText()
    }
}

/** Convenience alias so tests can build requests without naming the codec. */
internal fun hichainRequest(dataType: Int, payload: ByteArray): ByteArray =
    TlvCodec.buildMessage(0x01, 0x28) { putByte(0x01, dataType); putBytes(0x02, payload) }
