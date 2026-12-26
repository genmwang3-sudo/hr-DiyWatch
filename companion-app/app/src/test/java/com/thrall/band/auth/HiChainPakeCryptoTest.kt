package com.thrall.band.auth

import com.thrall.band.ble.auth.HiChainPakeCrypto
import com.thrall.band.ble.auth.HiChainPakeCrypto.decryptAesGcm
import com.thrall.band.ble.auth.HiChainPakeCrypto.ed25519PublicKey
import com.thrall.band.ble.auth.HiChainPakeCrypto.ed25519PublicToX25519
import com.thrall.band.ble.auth.HiChainPakeCrypto.ed25519SeedToX25519Private
import com.thrall.band.ble.auth.HiChainPakeCrypto.ed25519Sign
import com.thrall.band.ble.auth.HiChainPakeCrypto.ed25519Verify
import com.thrall.band.ble.auth.HiChainPakeCrypto.encryptAesGcm
import com.thrall.band.ble.auth.HiChainPakeCrypto.hashToCurve25519
import com.thrall.band.ble.auth.HiChainPakeCrypto.hkdfSha256
import com.thrall.band.ble.auth.HiChainPakeCrypto.hmacSha256
import com.thrall.band.ble.auth.HiChainPakeCrypto.x25519
import com.thrall.band.ble.auth.SessionKeys
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.math.BigInteger
import java.security.GeneralSecurityException

class HiChainPakeCryptoTest {
    private val alice = "77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a".hexBytes()
    private val alicePublic = "8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a".hexBytes()
    private val bob = "5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb".hexBytes()
    private val bobPublic = "de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f".hexBytes()

    private val ed25519 = listOf(
        Triple(
            "9d61b19deffd5a60ba844af492ec2cc44449c5697b326919703bac031cae7f60",
            "d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a",
            "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e065224901555fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b"
        ) to "",
        Triple(
            "4ccd089b28ff96da9db6c346ec114e0f5b8a319f35aba624da8cf6ed4fb8a6fb",
            "3d4017c3e843895a92b70aa74d1b7ebc9c982ccf2ec4968cc0cd55f12af4660c",
            "92a009a9f0d4cab8720e820b5f642540a2b27b5416503f8fb3762223ebdb69da085ac1e43e15996e458f3613d0f11d8c387b2eaeb4302aeeb00d291612bb0c00"
        ) to "72",
        Triple(
            "c5aa8df43f9f837bedb7442f31dcb7b166d38535076f094b85ce3a2e0b4458f7",
            "fc51cd8e6218a1a38da47ed00230f0580816ed13ba3303ac5deb911548908025",
            "6291d657deec24024827e69c3abe01a30ce548a284743a445e3680d7db5ac3ac18ff9b538d16f290ae67f760984dc6594a7c15e9716ed28dc027beceea1ec40a"
        ) to "af82",
        Triple(
            "000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f",
            "03a107bff3ce10be1d70dd18e74bc09967e4d6309ba50d5f1ddc8664125531b8",
            "3771fe931eacab89e3f74565a75c44ee25722c0c0f5359b01c48f35d419c6940f4966019fad4f4db18ca85e6724062735722465dea3450d758a916c8f1c2130f"
        ) to "deadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeef"
    )

    @Test
    fun x25519MatchesRfc7748Section52Vectors() {
        assertArrayEquals(
            "c3da55379de9c6908e94ea4df28d084f32eccf03491c71f754b4075577a28552".hexBytes(),
            x25519(
                "a546e36bf0527c9d3b16154b82465edd62144c0ac1fc5a18506a2244ba449ac4".hexBytes(),
                "e6db6867583030db3594c1a424b15f7c726624ec26b3353b10a903a6d0ab1c4c".hexBytes()
            )
        )
        assertArrayEquals(
            "95cbde9476e8907d7aade45cb4b873f88b595a68799fa152e6f8f7647aac7957".hexBytes(),
            x25519(
                "4b66e9d4d1b4673c5ad22691957d6af5c11b6421e0ea01d42ca4169e7918ba0d".hexBytes(),
                "e5210f12786811d3f4b7959d0538ae2c31dbe7106fc03c3efc4cd549c715a493".hexBytes()
            )
        )
    }

    @Test
    fun x25519AgreesOnRfc7748Section61DiffieHellman() {
        assertArrayEquals(alicePublic, x25519(alice, X25519_BASE))
        assertArrayEquals(bobPublic, x25519(bob, X25519_BASE))
        val shared = "4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742".hexBytes()
        assertArrayEquals(shared, x25519(alice, bobPublic))
        assertArrayEquals(shared, x25519(bob, alicePublic))
    }

    @Test
    fun x25519ClampsTheScalarAndIgnoresTheHighBitOfU() {
        val reference = x25519(alice, bobPublic)
        for (mask in listOf(0x07, 0x80, 0x87)) {
            val scalar = alice.copyOf()
            scalar[0] = (scalar[0].toInt() xor (mask and 0x07)).toByte()
            scalar[31] = (scalar[31].toInt() xor (mask and 0x80)).toByte()
            assertArrayEquals(reference, x25519(scalar, bobPublic))
        }
        val flipped = bobPublic.copyOf().also { it[31] = (it[31].toInt() or 0x80).toByte() }
        assertArrayEquals(reference, x25519(alice, flipped))
        assertArrayEquals(ByteArray(32), x25519(alice, ByteArray(32)))
    }

    @Test
    fun ed25519MatchesRfc8032TestVectors() {
        for ((vector, message) in ed25519) {
            val (seed, publicKey, signature) = vector
            assertArrayEquals(publicKey.hexBytes(), ed25519PublicKey(seed.hexBytes()))
            val signed = ed25519Sign(seed.hexBytes(), message.hexBytes())
            assertArrayEquals(signature.hexBytes(), signed)
            assertTrue(ed25519Verify(message.hexBytes(), signed, publicKey.hexBytes()))
        }
    }

    @Test
    fun ed25519RejectsTamperedSignaturesAndMalleableEncodings() {
        val (vector, message) = ed25519[1]
        val (seed, publicKey, signature) = vector
        val publicKeyBytes = publicKey.hexBytes()
        val signed = ed25519Sign(seed.hexBytes(), message.hexBytes())
        val messageBytes = message.hexBytes()
        assertTrue(ed25519Verify(messageBytes, signed, publicKeyBytes))

        val flippedSignature = signed.copyOf().also { it[63] = (it[63].toInt() xor 0x01).toByte() }
        assertFalse(ed25519Verify(messageBytes, flippedSignature, publicKeyBytes))
        val flippedMessage = messageBytes.copyOf().also { it[0] = (it[0].toInt() xor 0x01).toByte() }
        assertFalse(ed25519Verify(flippedMessage, signed, publicKeyBytes))
        assertFalse(ed25519Verify(messageBytes, signed.copyOf(63), publicKeyBytes))
        assertFalse(ed25519Verify(messageBytes, signed + ByteArray(1), publicKeyBytes))
        assertFalse(ed25519Verify(messageBytes, signed, ByteArray(32)))

        // S + L satisfies the group equation but is not a canonical encoding, so it must be refused.
        val groupOrder = BigInteger.ONE.shiftLeft(252).add(BigInteger("27742317777372353535851937790883648493"))
        val malleable = signed.copyOf()
        val s = BigInteger(1, signed.copyOfRange(32, 64).reversedArray()).add(groupOrder).toByteArray()
        for (i in 0 until 32) malleable[63 - i] = s[s.size - 1 - i]
        assertFalse(ed25519Verify(messageBytes, malleable, publicKeyBytes))
    }

    @Test
    fun hkdfSha256MatchesRfc5869TestCase1() {
        val ikm = ByteArray(22) { 0x0b }
        val salt = "000102030405060708090a0b0c".hexBytes()
        val info = "f0f1f2f3f4f5f6f7f8f9".hexBytes()
        assertArrayEquals(
            "077709362c2e32df0ddc3f0dc47bba6390b6c73bb50f9c3122ec844ad7c2b3e5".hexBytes(),
            hmacSha256(salt, ikm)
        )
        assertArrayEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865".hexBytes(),
            hkdfSha256(ikm, salt, info, 42)
        )
    }

    @Test
    fun hkdfHandlesMultiBlockOutputAndEmptySalt() {
        val ikm = ByteArray(22) { 0x0b }
        val salt = "000102030405060708090a0b0c".hexBytes()
        val info = "f0f1f2f3f4f5f6f7f8f9".hexBytes()
        assertArrayEquals(ByteArray(0), hkdfSha256(ikm, salt, info, 0))
        val long = hkdfSha256(ikm, salt, info, 100)
        assertEquals(100, long.size)
        assertArrayEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865".hexBytes(),
            long.copyOf(42)
        )
        assertArrayEquals(hkdfSha256(ikm, salt, "abc", 32), hkdfSha256(ikm, salt, "abc".toByteArray(), 32))
        assertArrayEquals(hkdfSha256(ikm, ByteArray(0), "abc", 32), hkdfSha256(ikm, ByteArray(32), "abc", 32))
    }

    @Test
    fun hashToCurve25519MatchesOpenHarmonyVectors() {
        val vectors = listOf(
            "0000000000000000000000000000000000000000000000000000000000000001" to
                "8488ac5e043ea853cd14e1a0d9b13abf534298f96509d669b0ea87cbf09bb673",
            "0102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f20" to
                "4e4c39ac31d3b3b16617427847178670e6afce5430eaa6aa41166cd7b1552525",
            "deadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeef" to
                "281f4575bc3210b5e6031561b1dfdacfadd91220fad52dab911c99e7e8e92d56",
            "fffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff0" to
                "39cefaa8000c28b1501cee3f00eb5b997e897979a0c854ff5924f32de8103a7e",
            "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789" to
                "d3e239d7180ca04349edbd3751eca41fd3c2856bc64319cd5d9649764651a87d"
        )
        for ((input, output) in vectors) {
            assertEquals(32, input.hexBytes().size)
            assertArrayEquals(output.hexBytes(), hashToCurve25519(input.hexBytes()))
        }
    }

    @Test
    fun bindPinIsUppercaseHexOfTheFirstSixBytes() {
        val secret = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789".hexBytes()
        assertEquals("ABCDEF012345", HiChainPakeCrypto.deriveBindPin(secret))
        val stsPin = HiChainPakeCrypto.deriveStsPin("aa".repeat(32).hexBytes(), "bb".repeat(16).hexBytes())
        assertEquals(64, stsPin.length)
        assertEquals(stsPin.lowercase(), stsPin)
        assertEquals(
            hkdfSha256("aa".repeat(32).hexBytes(), "bb".repeat(16).hexBytes(), "hichain_tmp_auth_enc_key", 32).hexText(),
            stsPin
        )
    }

    @Test
    fun ed25519KeysConvertToMatchingX25519Keys() {
        val expected = listOf(
            "d85e07ec22b0ad881537c2f44d662d1a143cf830c57aca4305d85c7a90f6b62e",
            "25c704c594b88afc00a76b69d1ed2b984d7e22550f3ed0802d04fbcd07d38d47",
            "cbb22fc9f790bd3eba9b84680c157ca4950a9894362601701f89c3c4d9fda23a",
            "4701d08488451f545a409fb58ae3e58581ca40ac3f7f114698cd71deac73ca01"
        )
        for ((vector, x25519Value) in ed25519.zip(expected)) {
            val (seed, publicKey, _) = vector.first
            assertArrayEquals(x25519Value.hexBytes(), ed25519PublicToX25519(publicKey.hexBytes()))
            assertArrayEquals(x25519Value.hexBytes(), x25519(ed25519SeedToX25519Private(seed.hexBytes()), X25519_BASE))
        }
    }

    @Test
    fun sessionKeysAndProofsFollowTheHiChainLayout() {
        val shared = "11".repeat(32).hexBytes()
        val salt = "22".repeat(16).hexBytes()
        val keys = HiChainPakeCrypto.sessionKeys(shared, salt)
        val okm = hkdfSha256(shared, salt, "hichain_speke_sessionkey_info", 48)
        assertArrayEquals(okm.copyOf(16), keys.sessionKey)
        assertArrayEquals(okm.copyOfRange(16, 48), keys.kcfKey)
        assertEquals(keys, SessionKeys(okm.copyOf(16), okm.copyOfRange(16, 48)))

        val selfChallenge = "33".repeat(16).hexBytes()
        val peerChallenge = "44".repeat(16).hexBytes()
        val proof = HiChainPakeCrypto.proof(keys.kcfKey, selfChallenge, peerChallenge)
        assertArrayEquals(hmacSha256(keys.kcfKey, selfChallenge + peerChallenge), proof)
        assertTrue(HiChainPakeCrypto.verifyProof(keys.kcfKey, selfChallenge, peerChallenge, proof))
        assertFalse(HiChainPakeCrypto.verifyProof(keys.kcfKey, peerChallenge, selfChallenge, proof))
        assertFalse(HiChainPakeCrypto.verifyProof(keys.kcfKey, selfChallenge, peerChallenge, proof.copyOf(31)))
        assertFalse(
            HiChainPakeCrypto.verifyProof(
                keys.kcfKey, selfChallenge, peerChallenge,
                proof.copyOf().also { it[31] = (it[31].toInt() xor 0x01).toByte() }
            )
        )
        assertArrayEquals(
            hkdfSha256("ABCDEF012345".toByteArray(), salt, "hichain_speke_base_info", 32),
            HiChainPakeCrypto.passwordKey("ABCDEF012345", salt)
        )
    }

    @Test
    fun aesGcmRoundTripsAndRejectsTampering() {
        val key = "55".repeat(16).hexBytes()
        val plain = "6b657272697264".hexBytes() + ByteArray(200) { it.toByte() }
        val sealed = encryptAesGcm(plain, key, HiChainPakeCrypto.EXCHANGE_REQUEST_AAD)
        assertEquals(12 + plain.size + 16, sealed.size)
        assertArrayEquals(plain, decryptAesGcm(sealed, key, HiChainPakeCrypto.EXCHANGE_REQUEST_AAD))
        val second = encryptAesGcm(plain, key, HiChainPakeCrypto.EXCHANGE_REQUEST_AAD)
        assertFalse(sealed.contentEquals(second))

        for (aad in listOf(HiChainPakeCrypto.EXCHANGE_RESPONSE_AAD, "")) {
            try {
                decryptAesGcm(sealed, key, aad)
                fail("wrong AAD must not decrypt")
            } catch (_: GeneralSecurityException) {
            }
        }
        val tampered = sealed.copyOf().also { it[12] = (it[12].toInt() xor 0x01).toByte() }
        try {
            decryptAesGcm(tampered, key, HiChainPakeCrypto.EXCHANGE_REQUEST_AAD)
            fail("tampered ciphertext must not decrypt")
        } catch (_: GeneralSecurityException) {
        }
        try {
            decryptAesGcm(sealed.copyOf(27), key, HiChainPakeCrypto.EXCHANGE_REQUEST_AAD)
            fail("short ciphertext must be refused")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun randomBytesHaveTheRequestedLengthAndHexHelpersRoundTrip() {
        assertEquals(0, HiChainPakeCrypto.randomBytes(0).size)
        val random = HiChainPakeCrypto.randomBytes(32)
        assertEquals(32, random.size)
        assertFalse(random.contentEquals(HiChainPakeCrypto.randomBytes(32)))
        assertEquals("00ff10", HiChainPakeCrypto.hex("00ff10".hexBytes()))
        assertArrayEquals("deadbeef".hexBytes(), HiChainPakeCrypto.unhex("deadbeef"))
        assertArrayEquals("deadbeef".hexBytes(), HiChainPakeCrypto.unhex("DEADBEEF"))
        assertNull(HiChainPakeCrypto.unhex("abc"))
        assertNull(HiChainPakeCrypto.unhex("zz"))
        assertArrayEquals(ByteArray(0), HiChainPakeCrypto.unhex(""))
    }
}
