package com.thrall.band.auth

import com.thrall.band.ble.TlvBuilder
import com.thrall.band.ble.auth.HiChainPakeClient
import com.thrall.band.ble.auth.HiChainPakeClient.Failure.MALFORMED_RESPONSE
import com.thrall.band.ble.auth.HiChainPakeClient.Failure.MISSING_PEER_IDENTITY
import com.thrall.band.ble.auth.HiChainPakeClient.Failure.PEER_REPORTED_ERROR
import com.thrall.band.ble.auth.HiChainPakeClient.Failure.PEER_SIGNATURE_INVALID
import com.thrall.band.ble.auth.HiChainPakeClient.Failure.PROOF_REJECTED
import com.thrall.band.ble.auth.HiChainPakeClient.Failure.UNEXPECTED_RESPONSE
import com.thrall.band.ble.auth.HiChainPakeClient.PakePeerIdentity
import com.thrall.band.ble.auth.HiChainPakeClient.Step
import com.thrall.band.ble.auth.HiChainPakeClient.Step.Failed
import com.thrall.band.ble.auth.HiChainPakeCrypto
import com.thrall.band.ble.auth.HiChainPakeCrypto.EXCHANGE_REQUEST_AAD
import com.thrall.band.ble.auth.HiChainPakeCrypto.decryptAesGcm
import com.thrall.band.ble.auth.HiChainPakeCrypto.deriveStsPin
import com.thrall.band.ble.auth.HiChainPakeCrypto.ed25519PublicKey
import com.thrall.band.ble.auth.HiChainPakeCrypto.ed25519Sign
import com.thrall.band.ble.auth.HiChainPakeCrypto.hashToCurve25519
import com.thrall.band.ble.auth.HiChainPakeCrypto.passwordKey
import com.thrall.band.ble.auth.HiChainPakeCrypto.proof
import com.thrall.band.ble.auth.HiChainPakeCrypto.sha256
import com.thrall.band.ble.auth.HiChainPakeCrypto.stsPsk
import com.thrall.band.ble.auth.HiChainPakeCrypto.x25519
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets.UTF_8

class HiChainPakeClientTest {
    private val phoneSeed = "11".repeat(32).hexBytes()
    private val phoneAuthId = "22".repeat(32).hexBytes()
    private val watchSeed = "33".repeat(32).hexBytes()
    private val watchAuthId = "44".repeat(32).hexBytes()
    private val watchPublic = ed25519PublicKey(watchSeed)
    private val watchIdentity = PakePeerIdentity(watchAuthId, watchPublic)
    private val identityFrame = replyFrame(3, "device-id".toByteArray())

    private inner class Harness {
        val server = FakeWatchPakeServer(watchSeed, watchAuthId, phoneSeed)
        val client = HiChainPakeClient(phoneSeed, phoneAuthId, CounterRandom())
        val sent = mutableListOf<ByteArray>()
        val seen = mutableListOf<Step>()

        fun begin(reconnect: Boolean): Step =
            client.start(reconnect, if (reconnect) watchPublic else null).also { seen += it }

        /** Sends one client message to the fake watch and feeds its reply back. */
        fun round(step: Step): Step {
            val send = step as Step.Send
            assertEquals(30_000L, send.timeoutMs)
            sent += send.payload
            return client.onResponse(server.respond(send.payload)).also { seen += it }
        }

        fun run(reconnect: Boolean, rounds: Int): Step {
            var step = begin(reconnect)
            repeat(rounds) { step = round(step) }
            return step
        }

        fun sentJson() = sent.map { it.jsonText() }
    }

    /** Plays [rounds] normal rounds, then hands [reply] to the client instead of the watch's answer. */
    private fun replyAfter(reconnect: Boolean, rounds: Int, reply: ByteArray): Step {
        val h = Harness()
        val step = h.run(reconnect, rounds)
        assertTrue("flow ended early with $step", step is Step.Send)
        return h.client.onResponse(reply)
    }

    /** Rewrites only the [index]-th reply, counting from zero, and passes the others through. */
    private fun nthReply(index: Int, transform: (ByteArray) -> ByteArray): (ByteArray) -> ByteArray {
        var seen = 0
        return { body -> if (seen++ == index) transform(body) else body }
    }

    private fun bindChallengeReply(message: Int = 32769) = jsonReply(
        message, "challenge" to "aa".repeat(16), "salt" to "bb".repeat(16), "epk" to "cc".repeat(32)
    )

    @Test
    fun bindFlowAuthenticatesAndReturnsTheWatchIdentity() {
        val h = Harness()
        assertNull(h.client.bindPin)
        val bindConfirm = h.run(false, 2)
        assertEquals(h.server.bindPin, h.client.bindPin)
        assertTrue(h.client.bindPin!!.matches(Regex("[0-9A-F]{12}")))
        val exchange = h.round(bindConfirm)
        assertEquals(Step.Authenticated(watchIdentity), h.round(exchange))
        assertTrue(h.server.clientProofAccepted)
        assertTrue(h.server.clientIdentityAccepted)
        assertNull(h.client.bindPin)
        assertEquals(listOf(1, 2, 2, 2), h.sent.map { it.hichainData().first })
        assertEquals(Failed(UNEXPECTED_RESPONSE, "not awaiting a response"), h.client.onResponse(identityFrame))
        assertEquals(Failed(UNEXPECTED_RESPONSE, "already started"), h.begin(false))

        val pin = h.server.bindPin!!
        assertFalse(h.client.toString().contains(pin))
        assertFalse(h.seen.joinToString { it.toString() }.contains(pin))
    }

    @Test
    fun reconnectFlowAuthenticatesWithoutReturningAnIdentity() {
        val h = Harness()
        val stsConfirm = h.run(true, 1)
        assertNull(h.client.bindPin)
        assertNull(h.server.bindPin)
        assertEquals(Step.Authenticated(null), h.round(stsConfirm))
        assertNull(h.client.bindPin)
        assertTrue(h.server.clientProofAccepted)
        assertFalse(h.server.clientIdentityAccepted)
        assertEquals(listOf(2, 2), h.sent.map { it.hichainData().first })
        assertEquals(Failed(UNEXPECTED_RESPONSE, "not awaiting a response"), h.client.onResponse(ByteArray(0)))
    }

    @Test
    fun wrongServerProofIsRejectedInBothFlows() {
        for (reconnect in listOf(false, true)) {
            val h = Harness()
            h.server.corruptProof = true
            val confirm = h.run(reconnect, if (reconnect) 1 else 2)
            assertEquals(Failed(PROOF_REJECTED), h.round(confirm))
            assertTrue(h.server.clientProofAccepted)
        }
    }

    @Test
    fun signatureOverAnotherTranscriptIsRejected() {
        val h = Harness()
        h.server.signOtherTranscript = true
        val exchange = h.run(false, 3)
        assertEquals(Failed(PEER_SIGNATURE_INVALID), h.round(exchange))
        assertTrue(h.server.clientIdentityAccepted)
    }

    @Test
    fun unreadablePeerIdentityIsMalformed() {
        val tampered: (ByteArray) -> ByteArray = { body ->
            body.editJsonReply { root ->
                val payload = root["payload"] as JsonObject
                val text = payload.getValue("exAuthInfo").jsonPrimitive.content
                val otherIvByte = if (text.startsWith("ff")) "00" else "ff"
                root.withField("payload", payload.withField("exAuthInfo", JsonPrimitive(otherIvByte + text.drop(2))))
            }
        }
        val cases = listOf<Pair<(Harness) -> Unit, Failed>>(
            Pair({ h: Harness -> h.server.rewriteReply = nthReply(3, tampered) },
                Failed(MALFORMED_RESPONSE, "exAuthInfo decrypt failed")),
            Pair({ h: Harness -> h.server.identityOmitted = true },
                Failed(MALFORMED_RESPONSE, "exAuthInfo length=64")),
            Pair({ h: Harness -> h.server.transformPeerInfo = { info: String -> info.replace("authId", "device") } },
                Failed(MALFORMED_RESPONSE, "authId")),
            Pair({ h: Harness -> h.server.transformPeerInfo = { info: String -> info.dropLast(4) + "\"}" } },
                Failed(MALFORMED_RESPONSE, "authPk"))
        )
        for ((configure, expected) in cases) {
            val h = Harness()
            configure(h)
            assertEquals(expected, h.round(h.run(false, 3)))
        }
    }

    @Test
    fun peerErrorCodeStopsTheFlowAtAnyStep() {
        assertEquals(Failed(PEER_REPORTED_ERROR, "code=1"), replyAfter(false, 1, jsonReply(32769, "errorCode" to 1)))
        assertEquals(Failed(PEER_REPORTED_ERROR, "code=7"), replyAfter(true, 0, jsonReply(32785, "errorCode" to 7)))
        // A reported code wins over a message number that does not fit the step.
        val h = Harness()
        h.server.rewriteReply = nthReply(2) { jsonReply(1, "errorCode" to 100004) }
        assertEquals(Failed(PEER_REPORTED_ERROR, "code=100004"), h.round(h.run(false, 2)))

        val tolerated = Harness()
        tolerated.server.errorCode = 0
        assertEquals(Step.Authenticated(watchIdentity), tolerated.round(tolerated.run(false, 3)))
    }

    @Test
    fun framesThatDoNotMatchTheCurrentStepAreUnexpected() {
        val finished = Failed(UNEXPECTED_RESPONSE, "not awaiting a response")
        assertEquals(finished, Harness().client.onResponse(bindChallengeReply()))
        assertEquals(finished, Harness().client.onResponse(ByteArray(0)))
        assertEquals(Failed(UNEXPECTED_RESPONSE, "dataType=2"), replyAfter(false, 0, bindChallengeReply()))
        assertEquals(Failed(UNEXPECTED_RESPONSE, "dataType=1"), replyAfter(false, 1, replyFrame(1, ByteArray(32))))
        assertEquals(Failed(UNEXPECTED_RESPONSE, "dataType=4"), replyAfter(false, 1, replyFrame(4, ByteArray(0))))
        assertEquals(Failed(UNEXPECTED_RESPONSE, "message=32770"), replyAfter(false, 1, bindChallengeReply(32770)))
        assertEquals(Failed(UNEXPECTED_RESPONSE, "message=32769"), replyAfter(true, 0, bindChallengeReply()))
        assertEquals(Failed(UNEXPECTED_RESPONSE, "message=32786"), replyAfter(false, 2, jsonReply(32786, "kcfData" to "00".repeat(32))))
    }

    @Test
    fun malformedFramesAreRejectedWithANonSensitiveDetail() {
        fun frame(vararg fields: Pair<Int, Any>) = TlvBuilder().apply {
            fields.forEach { (tag, value) ->
                if (value is Int) putByte(tag, value) else putBytes(tag, value as ByteArray)
            }
        }.toByteArray()

        /** A PAKE challenge reply; [change] overrides fields and [remove] drops one. */
        fun challengeReply(message: Int, change: Map<String, Any?> = emptyMap(), remove: String? = null): ByteArray {
            val payload = linkedMapOf<String, Any?>(
                "challenge" to "aa".repeat(16), "salt" to "bb".repeat(16), "epk" to "cc".repeat(32)
            )
            change.forEach { payload[it.key] = it.value }
            remove?.let { payload -= it }
            val payloadText = json(*payload.toList().toTypedArray())
            return replyFrame(2, "{\"message\":$message,\"payload\":$payloadText}".toByteArray(UTF_8))
        }

        assertEquals(Failed(MALFORMED_RESPONSE, "tlv"), replyAfter(false, 0, byteArrayOf(0x01, 0x01, 0x01, 0x02, 0x20, 0x01)))
        assertEquals(Failed(MALFORMED_RESPONSE, "tag=0x01 missing"), replyAfter(false, 0, frame(0x02 to ByteArray(32))))
        assertEquals(Failed(MALFORMED_RESPONSE, "tag=0x02 missing"), replyAfter(false, 0, frame(0x01 to 1)))
        assertEquals(Failed(MALFORMED_RESPONSE, "tag=0x02 length=31"), replyAfter(false, 0, replyFrame(1, ByteArray(31))))
        assertEquals(Failed(MALFORMED_RESPONSE, "tag=0x02 degenerate key"), replyAfter(false, 0, replyFrame(1, ByteArray(32))))

        assertEquals(Failed(MALFORMED_RESPONSE, "json"), replyAfter(false, 1, replyFrame(2, "not json".toByteArray())))
        assertEquals(Failed(MALFORMED_RESPONSE, "json"), replyAfter(false, 1, replyFrame(2, "[]".toByteArray())))
        assertEquals(Failed(MALFORMED_RESPONSE, "message missing"), replyAfter(false, 1, replyFrame(2, "{}".toByteArray())))
        assertEquals(Failed(MALFORMED_RESPONSE, "payload missing"), replyAfter(false, 1, replyFrame(2, """{"message":32769}""".toByteArray())))
        assertEquals(Failed(MALFORMED_RESPONSE, "payload missing"), replyAfter(false, 1, replyFrame(2, """{"message":32769,"payload":7}""".toByteArray())))

        assertEquals(Failed(MALFORMED_RESPONSE, "challenge"), replyAfter(false, 1, challengeReply(32769, change = mapOf("challenge" to "aa".repeat(15)))))
        assertEquals(Failed(MALFORMED_RESPONSE, "challenge"), replyAfter(false, 1, challengeReply(32769, remove = "challenge")))
        assertEquals(Failed(MALFORMED_RESPONSE, "salt"), replyAfter(false, 1, challengeReply(32769, change = mapOf("salt" to ""))))
        assertEquals(Failed(MALFORMED_RESPONSE, "epk"), replyAfter(false, 1, challengeReply(32769, change = mapOf("epk" to "zz".repeat(32)))))
        assertEquals(Failed(MALFORMED_RESPONSE, "epk"), replyAfter(false, 1, challengeReply(32769, change = mapOf("epk" to "cc".repeat(31)))))
        assertEquals(Failed(MALFORMED_RESPONSE, "epk degenerate"), replyAfter(false, 1, challengeReply(32769, change = mapOf("epk" to "00".repeat(32)))))
        assertEquals(Failed(MALFORMED_RESPONSE, "nonce"), replyAfter(true, 0, challengeReply(32785)))
        assertEquals(Failed(MALFORMED_RESPONSE, "kcfData"), replyAfter(false, 2, jsonReply(32770)))
        assertEquals(Failed(MALFORMED_RESPONSE, "kcfData"), replyAfter(false, 2, jsonReply(32770, "kcfData" to "00".repeat(31))))
        assertEquals(Failed(MALFORMED_RESPONSE, "exAuthInfo"), replyAfter(false, 3, jsonReply(32771)))
        assertEquals(Failed(MALFORMED_RESPONSE, "exAuthInfo decrypt failed"), replyAfter(false, 3, jsonReply(32771, "exAuthInfo" to "aaff")))
    }

    @Test
    fun identityFramesAreIgnoredWhileTheFlowIsWaiting() {
        val bareIdentity = TlvBuilder().putByte(0x01, 3).toByteArray()
        for (reconnect in listOf(false, true)) {
            val h = Harness()
            var step = h.begin(reconnect)
            var rounds = 0
            while (step is Step.Send && rounds < 4) {
                assertEquals(Step.Ignored, h.client.onResponse(identityFrame))
                assertEquals(Step.Ignored, h.client.onResponse(bareIdentity))
                step = h.round(step)
                rounds++
            }
            assertEquals(Step.Authenticated(if (reconnect) null else watchIdentity), step)
            assertEquals(if (reconnect) 2 else 4, rounds)
        }
    }

    @Test
    fun reconnectNeedsAPersistedPeerIdentity() {
        val missing = HiChainPakeClient(phoneSeed, phoneAuthId, CounterRandom())
        assertEquals(Failed(MISSING_PEER_IDENTITY), missing.start(true, null))
        assertEquals(Failed(UNEXPECTED_RESPONSE, "already started"), missing.start(false, null))
        for (unusable in listOf(watchPublic.copyOf(31), watchPublic + ByteArray(1))) {
            assertEquals(Failed(MISSING_PEER_IDENTITY), HiChainPakeClient(phoneSeed, phoneAuthId).start(true, unusable))
        }
    }

    @Test
    fun rejectsUnusableIdentityMaterialUpFront() {
        assertThrows(IllegalArgumentException::class.java) { HiChainPakeClient(ByteArray(31), phoneAuthId) }
        assertThrows(IllegalArgumentException::class.java) { HiChainPakeClient(phoneSeed, ByteArray(0)) }
    }

    @Test
    fun bindMessagesMatchTheHiChainWireFormat() {
        val h = Harness()
        assertEquals(Step.Authenticated(watchIdentity), h.round(h.run(false, 3)))
        assertEquals(listOf(1, 2, 2, 2), h.sent.map { it.hichainData().first })

        val keyExchangePrivate = ByteArray(32) { (it + 1).toByte() }
        assertArrayEquals(hichainRequest(1, x25519(keyExchangePrivate, X25519_BASE)), h.sent[0])
        assertArrayEquals(byteArrayOf(0x01, 0x28, 0x01, 0x01, 0x01, 0x02, 0x20), h.sent[0].copyOfRange(0, 7))
        assertEquals(39, h.sent[0].size)

        val selfPrivate = ByteArray(32) { (it + 0x21).toByte() }
        val selfChallenge = ByteArray(16) { (it + 0x41).toByte() }
        val salt = h.server.salt
        val keys = HiChainPakeCrypto.sessionKeys(x25519(selfPrivate, h.server.epk), salt)
        val selfPublic = x25519(selfPrivate, hashToCurve25519(passwordKey(h.server.bindPin!!, salt)))
        val json = h.sentJson()
        assertEquals(
            """{"message":1,"payload":{"support256mod":true,"serviceType":"WEAR_MBB","version":{"minVersion":"1.0.0","currentVersion":"2.0.15"},"operationCode":1}}""",
            json[1]
        )
        assertEquals(
            """{"message":2,"payload":{"challenge":"${selfChallenge.hexText()}","epk":"${selfPublic.hexText()}","kcfData":"${proof(keys.kcfKey, selfChallenge, h.server.challenge).hexText()}"}}""",
            json[2]
        )

        val exAuthInfo = json[3].substringAfter("\"exAuthInfo\":\"").substringBefore('"')
        assertEquals("""{"message":3,"payload":{"exAuthInfo":"$exAuthInfo"}}""", json[3])
        val info = """{"authId":"${phoneAuthId.hexText()}","authPk":"${ed25519PublicKey(phoneSeed).hexText()}"}"""
        val signature = ed25519Sign(phoneSeed, sha256(selfChallenge + h.server.challenge + info.toByteArray(UTF_8)))
        assertArrayEquals(
            info.toByteArray(UTF_8) + signature,
            decryptAesGcm(exAuthInfo.hexBytes(), keys.sessionKey, EXCHANGE_REQUEST_AAD)
        )
    }

    @Test
    fun reconnectMessagesMatchTheHiChainWireFormat() {
        val h = Harness()
        assertEquals(Step.Authenticated(null), h.round(h.run(true, 1)))
        assertEquals(listOf(2, 2), h.sent.map { it.hichainData().first })

        val stsPrivate = ByteArray(32) { (it + 1).toByte() }
        val firstChallenge = ByteArray(16) { (it + 0x21).toByte() }
        val selfPrivate = ByteArray(32) { (it + 0x31).toByte() }
        val selfChallenge = ByteArray(16) { (it + 0x51).toByte() }
        val salt = h.server.salt
        val pin = deriveStsPin(stsPsk(phoneSeed, watchPublic), h.server.nonce)
        val keys = HiChainPakeCrypto.sessionKeys(x25519(selfPrivate, h.server.epk), salt)
        val selfPublic = x25519(selfPrivate, hashToCurve25519(passwordKey(pin, salt)))
        val json = h.sentJson()
        assertEquals(
            """{"authForm":0,"message":17,"payload":{"challenge":"${firstChallenge.hexText()}","epk":"${x25519(stsPrivate, X25519_BASE).hexText()}","serviceType":"WEAR_MBB","peerAuthId":"${phoneAuthId.hexText()}","keyLength":32,"keyInfoSize":0,"version":{"minVersion":"1.0.0","currentVersion":"2.0.15"},"operationCode":2}}""",
            json[0]
        )
        assertEquals(
            """{"authForm":0,"message":18,"payload":{"challenge":"${selfChallenge.hexText()}","epk":"${selfPublic.hexText()}","kcfData":"${proof(keys.kcfKey, selfChallenge, h.server.challenge).hexText()}"}}""",
            json[1]
        )
    }
}
