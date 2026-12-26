package com.thrall.band.ble.auth

import com.thrall.band.ble.TlvCodec
import com.thrall.band.ble.TlvCursor
import com.thrall.band.ble.protocol.SettingProtocol
import com.thrall.band.ble.protocol.WatchAuthProtocol
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException

/**
 * Single-use HiChain client for one `01 28` session. Drive it from one thread: [start] returns the first
 * message to send, each watch reply goes to [onResponse], and the flow ends with one terminal [Step].
 */
class HiChainPakeClient(
    private val identitySeed: ByteArray,
    private val selfAuthId: ByteArray,
    private val random: (Int) -> ByteArray = HiChainPakeCrypto::randomBytes
) {
    sealed interface Step {
        data class Send(val payload: ByteArray, val timeoutMs: Long, val label: String) : Step
        data class Authenticated(val peerIdentity: PakePeerIdentity?) : Step
        data class Failed(val reason: Failure, val detail: String = "") : Step
        data object Ignored : Step
    }

    enum class Failure {
        PEER_REPORTED_ERROR,
        MALFORMED_RESPONSE,
        UNEXPECTED_RESPONSE,
        PROOF_REJECTED,
        PEER_SIGNATURE_INVALID,
        MISSING_PEER_IDENTITY
    }

    data class PakePeerIdentity(val authId: ByteArray, val authPk: ByteArray) {
        override fun equals(other: Any?): Boolean =
            other is PakePeerIdentity && authId.contentEquals(other.authId) && authPk.contentEquals(other.authPk)

        override fun hashCode(): Int = 31 * authId.contentHashCode() + authPk.contentHashCode()
    }

    /** Code the watch displays for the user to confirm; only set between the bind key exchange and the outcome. */
    var bindPin: String? = null
        private set

    init {
        require(identitySeed.size == KEY_BYTES) { "identitySeed must be 32 bytes" }
        require(selfAuthId.isNotEmpty()) { "selfAuthId must not be empty" }
    }

    private enum class Stage { BIND_PEER_KEY, BIND_CHALLENGE, BIND_PROOF, BIND_EXCHANGE, STS_CHALLENGE, STS_PROOF }

    private class Malformed(val detail: String) : RuntimeException(null, null, false, false)

    private class Frame(val dataType: Int, val payload: ByteArray)

    /** Null before [start] and while no reply is awaited, i.e. after a terminal [Step]. */
    private var stage: Stage? = null
    private var started = false
    private var peerAuthPk = EMPTY
    private var keyExchangePrivate = EMPTY
    private var pakePin = ""
    private var selfChallenge = EMPTY
    private var peerChallenge = EMPTY
    private var sessionKey = EMPTY
    private var kcfKey = EMPTY

    fun start(reconnect: Boolean, peerAuthPk: ByteArray?): Step {
        if (started) return finish(Failure.UNEXPECTED_RESPONSE, "already started")
        started = true
        if (reconnect) {
            val peerKey = peerAuthPk?.takeIf { it.size == KEY_BYTES } ?: return finish(Failure.MISSING_PEER_IDENTITY)
            this.peerAuthPk = peerKey
            val stsPrivate = random(KEY_BYTES)
            selfChallenge = random(CHALLENGE_BYTES)
            stage = Stage.STS_CHALLENGE
            return sendJson(MSG_STS_START, true, buildJsonObject {
                put("challenge", hex(selfChallenge))
                put("epk", hex(HiChainPakeCrypto.x25519(stsPrivate, X_BASE_POINT)))
                put("serviceType", "WEAR_MBB")
                put("peerAuthId", hex(selfAuthId))
                put("keyLength", KEY_BYTES)
                put("keyInfoSize", 0)
                put("version", VERSION)
                put("operationCode", 2)
            }, "hichain sts challenge")
        }
        keyExchangePrivate = random(KEY_BYTES)
        stage = Stage.BIND_PEER_KEY
        return send(
            DATA_KEY_EXCHANGE,
            HiChainPakeCrypto.x25519(keyExchangePrivate, X_BASE_POINT),
            "hichain bind key exchange"
        )
    }

    fun onResponse(body: ByteArray): Step = try {
        dispatch(body)
    } catch (e: Malformed) {
        finish(Failure.MALFORMED_RESPONSE, e.detail)
    } catch (e: Exception) {
        finish(Failure.MALFORMED_RESPONSE, "exception=${e::class.java.simpleName}")
    }

    private fun dispatch(body: ByteArray): Step {
        val current = stage ?: return finish(Failure.UNEXPECTED_RESPONSE, "not awaiting a response")
        // The watch may interleave a dataType 3 identity string; its content carries nothing this flow uses.
        if (readDataType(body) == DATA_IDENTITY) return Step.Ignored
        val frame = parseFrame(body)
        return when (current) {
            Stage.BIND_PEER_KEY -> onPeerKey(frame)
            Stage.BIND_CHALLENGE ->
                onJson(frame, MSG_BIND_CHALLENGE) { onPakeChallenge(it, pakePin, Stage.BIND_PROOF, MSG_BIND_CONFIRM, false) }
            Stage.BIND_PROOF -> onJson(frame, MSG_BIND_PROOF) { rejectWrongProof(it) ?: onBindExchange() }
            Stage.BIND_EXCHANGE -> onJson(frame, MSG_BIND_EXCHANGE, ::onPeerIdentity)
            Stage.STS_CHALLENGE -> onJson(frame, MSG_STS_CHALLENGE) {
                val nonce = it.hexField("nonce") ?: malformed("nonce")
                val pin = HiChainPakeCrypto.deriveStsPin(HiChainPakeCrypto.stsPsk(identitySeed, peerAuthPk), nonce)
                onPakeChallenge(it, pin, Stage.STS_PROOF, MSG_STS_CONFIRM, true)
            }
            Stage.STS_PROOF -> onJson(frame, MSG_STS_PROOF) { rejectWrongProof(it) ?: authenticated(null) }
        }
    }

    private fun onPeerKey(frame: Frame): Step {
        if (frame.dataType != DATA_KEY_EXCHANGE) return finish(Failure.UNEXPECTED_RESPONSE, "dataType=${frame.dataType}")
        if (frame.payload.size != KEY_BYTES) malformed("tag=0x02 length=${frame.payload.size}")
        val shared = HiChainPakeCrypto.x25519(keyExchangePrivate, frame.payload)
        if (shared.isAllZero()) malformed("tag=0x02 degenerate key")
        pakePin = HiChainPakeCrypto.deriveBindPin(shared)
        bindPin = pakePin
        stage = Stage.BIND_CHALLENGE
        return sendJson(MSG_BIND_START, false, buildJsonObject {
            put("support256mod", true)
            put("serviceType", "WEAR_MBB")
            put("version", VERSION)
            put("operationCode", 1)
        }, "hichain bind challenge")
    }

    private fun onJson(frame: Frame, expectedMessage: Int, consume: (JsonObject) -> Step): Step {
        if (frame.dataType != DATA_JSON) return finish(Failure.UNEXPECTED_RESPONSE, "dataType=${frame.dataType}")
        val root = parseJson(frame.payload)
        val message = root.intField("message") ?: malformed("message missing")
        val payload = root["payload"] as? JsonObject ?: malformed("payload missing")
        val errorCode = payload.intField("errorCode")
        if (errorCode != null && errorCode != 0) return finish(Failure.PEER_REPORTED_ERROR, "code=$errorCode")
        if (message != expectedMessage) return finish(Failure.UNEXPECTED_RESPONSE, "message=$message")
        return consume(payload)
    }

    private fun onPakeChallenge(payload: JsonObject, pin: String, next: Stage, message: Int, sts: Boolean): Step {
        peerChallenge = payload.hexField("challenge", CHALLENGE_BYTES) ?: malformed("challenge")
        val salt = payload.hexField("salt") ?: malformed("salt")
        val peerEpk = payload.hexField("epk", KEY_BYTES) ?: malformed("epk")
        val selfPrivate = random(KEY_BYTES)
        val selfPublic = HiChainPakeCrypto.x25519(
            selfPrivate,
            HiChainPakeCrypto.hashToCurve25519(HiChainPakeCrypto.passwordKey(pin, salt))
        )
        selfChallenge = random(CHALLENGE_BYTES)
        val shared = HiChainPakeCrypto.x25519(selfPrivate, peerEpk)
        if (shared.isAllZero()) malformed("epk degenerate")
        val keys = HiChainPakeCrypto.sessionKeys(shared, salt)
        sessionKey = keys.sessionKey
        kcfKey = keys.kcfKey
        stage = next
        return sendJson(message, sts, buildJsonObject {
            put("challenge", hex(selfChallenge))
            put("epk", hex(selfPublic))
            put("kcfData", hex(HiChainPakeCrypto.proof(keys.kcfKey, selfChallenge, peerChallenge)))
        }, if (sts) "hichain sts confirm" else "hichain bind confirm")
    }

    private fun rejectWrongProof(payload: JsonObject): Step? {
        val received = payload.hexField("kcfData", KEY_BYTES) ?: malformed("kcfData")
        return if (HiChainPakeCrypto.verifyProof(kcfKey, peerChallenge, selfChallenge, received)) null
        else finish(Failure.PROOF_REJECTED)
    }

    private fun onBindExchange(): Step {
        val info = encodeJson(buildJsonObject {
            put("authId", hex(selfAuthId))
            put("authPk", hex(HiChainPakeCrypto.ed25519PublicKey(identitySeed)))
        }).toByteArray(StandardCharsets.UTF_8)
        val signature = HiChainPakeCrypto.ed25519Sign(
            identitySeed, HiChainPakeCrypto.sha256(selfChallenge + peerChallenge + info)
        )
        val exAuthInfo = HiChainPakeCrypto.encryptAesGcm(
            info + signature, sessionKey, HiChainPakeCrypto.EXCHANGE_REQUEST_AAD
        )
        stage = Stage.BIND_EXCHANGE
        return sendJson(
            MSG_EXCHANGE_REQUEST, false, buildJsonObject { put("exAuthInfo", hex(exAuthInfo)) }, "hichain bind exchange"
        )
    }

    private fun onPeerIdentity(payload: JsonObject): Step {
        val encrypted = payload.hexField("exAuthInfo") ?: malformed("exAuthInfo")
        val plain = try {
            HiChainPakeCrypto.decryptAesGcm(encrypted, sessionKey, HiChainPakeCrypto.EXCHANGE_RESPONSE_AAD)
        } catch (e: GeneralSecurityException) {
            malformed("exAuthInfo decrypt failed")
        } catch (e: IllegalArgumentException) {
            malformed("exAuthInfo decrypt failed")
        }
        if (plain.size <= SIGNATURE_BYTES) malformed("exAuthInfo length=${plain.size}")
        val peerInfo = plain.copyOfRange(0, plain.size - SIGNATURE_BYTES)
        val signature = plain.copyOfRange(plain.size - SIGNATURE_BYTES, plain.size)
        val info = parseJson(peerInfo)
        val peerAuthId = info.hexField("authId") ?: malformed("authId")
        val peerKey = info.hexField("authPk", KEY_BYTES) ?: malformed("authPk")
        val digest = HiChainPakeCrypto.sha256(peerChallenge + selfChallenge + peerInfo)
        if (!HiChainPakeCrypto.ed25519Verify(digest, signature, peerKey)) return finish(Failure.PEER_SIGNATURE_INVALID)
        return authenticated(PakePeerIdentity(peerAuthId, peerKey))
    }

    private fun finish(reason: Failure, detail: String = ""): Step = end(Step.Failed(reason, detail))

    private fun authenticated(peerIdentity: PakePeerIdentity?): Step = end(Step.Authenticated(peerIdentity))

    private fun end(step: Step): Step {
        stage = null
        bindPin = null
        pakePin = ""
        peerAuthPk = EMPTY
        keyExchangePrivate = EMPTY
        selfChallenge = EMPTY
        peerChallenge = EMPTY
        sessionKey = EMPTY
        kcfKey = EMPTY
        return step
    }

    private fun send(dataType: Int, payload: ByteArray, label: String): Step.Send = Step.Send(
        TlvCodec.buildMessage(SettingProtocol.SVC_SETTING, WatchAuthProtocol.CMD_HICHAIN) {
            putByte(0x01, dataType)
            putBytes(0x02, payload)
        },
        TIMEOUT_MS,
        label
    )

    private fun sendJson(message: Int, withAuthForm: Boolean, payload: JsonObject, label: String): Step.Send =
        send(
            DATA_JSON,
            encodeJson(
                buildJsonObject {
                    if (withAuthForm) put("authForm", 0)
                    put("message", message)
                    put("payload", payload)
                }
            ).toByteArray(StandardCharsets.UTF_8),
            label
        )

    private fun encodeJson(value: JsonElement): String = Json.encodeToString(JsonElement.serializer(), value)

    private fun parseJson(bytes: ByteArray): JsonObject = try {
        Json.parseToJsonElement(String(bytes, StandardCharsets.UTF_8)) as? JsonObject
    } catch (e: IllegalArgumentException) {
        null
    } ?: malformed("json")

    private fun readDataType(body: ByteArray): Int {
        val cursor = TlvCursor(body)
        while (cursor.next()) if (cursor.tag == 0x01 && cursor.len == 1) return cursor.asInt()
        return -1
    }

    private fun parseFrame(body: ByteArray): Frame {
        var dataType = -1
        var payload: ByteArray? = null
        val cursor = TlvCursor(body)
        while (cursor.next()) {
            when (cursor.tag) {
                0x01 -> if (cursor.len == 1) dataType = cursor.asInt()
                0x02 -> payload = cursor.copyValue()
            }
        }
        if (!cursor.valid) malformed("tlv")
        if (dataType < 0) malformed("tag=0x01 missing")
        return Frame(dataType, payload ?: malformed("tag=0x02 missing"))
    }

    private fun malformed(detail: String): Nothing = throw Malformed(detail)

    private fun JsonObject.intField(name: String): Int? = (this[name] as? JsonPrimitive)?.intOrNull

    /** Reads a lowercase-hex field; [length] null means any non-empty length. */
    private fun JsonObject.hexField(name: String, length: Int? = null): ByteArray? {
        val text = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        val bytes = HiChainPakeCrypto.unhex(text) ?: return null
        return bytes.takeIf { if (length == null) it.isNotEmpty() else it.size == length }
    }

    private fun hex(bytes: ByteArray): String = HiChainPakeCrypto.hex(bytes)

    private fun ByteArray.isAllZero(): Boolean = all { it == 0.toByte() }

    private companion object {
        const val KEY_BYTES = 32
        const val CHALLENGE_BYTES = 16
        const val SIGNATURE_BYTES = 64
        const val TIMEOUT_MS = 30_000L
        const val DATA_KEY_EXCHANGE = 1
        const val DATA_JSON = 2
        const val DATA_IDENTITY = 3
        const val MSG_BIND_START = 1
        const val MSG_BIND_CONFIRM = 2
        const val MSG_EXCHANGE_REQUEST = 3
        const val MSG_STS_START = 17
        const val MSG_STS_CONFIRM = 18
        const val MSG_BIND_CHALLENGE = 32769
        const val MSG_BIND_PROOF = 32770
        const val MSG_BIND_EXCHANGE = 32771
        const val MSG_STS_CHALLENGE = 32785
        const val MSG_STS_PROOF = 32786
        val EMPTY = ByteArray(0)
        val X_BASE_POINT = ByteArray(KEY_BYTES).also { it[0] = 9 }
        val VERSION: JsonObject = buildJsonObject {
            put("minVersion", "1.0.0")
            put("currentVersion", "2.0.15")
        }
    }
}
