package com.thrall.band.ble.auth

import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal data class SessionKeys(val sessionKey: ByteArray, val kcfKey: ByteArray) {
    override fun equals(other: Any?): Boolean =
        other is SessionKeys && sessionKey.contentEquals(other.sessionKey) && kcfKey.contentEquals(other.kcfKey)

    override fun hashCode(): Int = 31 * sessionKey.contentHashCode() + kcfKey.contentHashCode()
}

/**
 * Public-standard primitives behind the HiChain PAKE (RFC 7748, RFC 8032, RFC 5869, NIST SP 800-38D).
 * Every 32-byte key and coordinate is little-endian.
 */
internal object HiChainPakeCrypto {
    const val EXCHANGE_REQUEST_AAD = "hichain_exchange_request"
    const val EXCHANGE_RESPONSE_AAD = "hichain_exchange_response"

    private const val HEX_DIGITS = "0123456789abcdef"
    private const val KEY_BYTES = 32
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BYTES = 16
    private const val MAX_HKDF_BYTES = 255 * 32

    private val secureRandom = SecureRandom()
    private val P: BigInteger = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val L: BigInteger = BigInteger.ONE.shiftLeft(252)
        .add(BigInteger("27742317777372353535851937790883648493"))
    private val A: BigInteger = BigInteger.valueOf(486662)
    private val A24: BigInteger = BigInteger.valueOf(121665)
    private val ED_D: BigInteger =
        BigInteger.valueOf(-121665).multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P)
    private val SQRT_M1: BigInteger = BigInteger.valueOf(2).modPow(P.subtract(BigInteger.ONE).shiftRight(2), P)
    private val ED25519_BASE = CurvePoint(
        BigInteger("15112221349535400772501151409588531511454012693041857206046113283949847762202"),
        BigInteger.valueOf(4).multiply(BigInteger.valueOf(5).modInverse(P)).mod(P)
    )

    fun randomBytes(count: Int): ByteArray = ByteArray(count).also(secureRandom::nextBytes)

    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    fun sha512(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-512").digest(data)

    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").apply {
        // An empty HMAC key equals a zero block, but the JDK provider refuses the empty form.
        init(SecretKeySpec(if (key.isEmpty()) ByteArray(32) else key, "HmacSHA256"))
    }.doFinal(data)

    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: String, length: Int): ByteArray =
        hkdfSha256(ikm, salt, info.toByteArray(StandardCharsets.UTF_8), length)

    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        require(length in 0..MAX_HKDF_BYTES) { "invalid HKDF length" }
        val prk = hmacSha256(salt, ikm)
        val output = ByteArray(length)
        var block = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            block = hmacSha256(prk, block + info + byteArrayOf(counter.toByte()))
            val chunk = minOf(block.size, length - offset)
            System.arraycopy(block, 0, output, offset, chunk)
            offset += chunk
            counter++
        }
        return output
    }

    fun x25519(scalar: ByteArray, u: ByteArray): ByteArray {
        require(scalar.size == KEY_BYTES && u.size == KEY_BYTES) { "x25519 inputs must be 32 bytes" }
        val k = decodeLittleEndian(clamp(scalar))
        val x1 = decodeLittleEndian(u).clearBit(255).mod(P)
        var x2 = BigInteger.ONE
        var z2 = BigInteger.ZERO
        var x3 = x1
        var z3 = BigInteger.ONE
        var swap = false
        for (bit in 254 downTo 0) {
            val current = k.testBit(bit)
            if (swap != current) {
                x2 = x3.also { x3 = x2 }
                z2 = z3.also { z3 = z2 }
            }
            swap = current
            val a = x2.add(z2).mod(P)
            val aa = a.multiply(a).mod(P)
            val b = x2.subtract(z2).mod(P)
            val bb = b.multiply(b).mod(P)
            val e = aa.subtract(bb).mod(P)
            val c = x3.add(z3).mod(P)
            val d = x3.subtract(z3).mod(P)
            val da = d.multiply(a).mod(P)
            val cb = c.multiply(b).mod(P)
            x3 = da.add(cb).mod(P).let { it.multiply(it).mod(P) }
            z3 = x1.multiply(da.subtract(cb).mod(P).let { it.multiply(it) }).mod(P)
            x2 = aa.multiply(bb).mod(P)
            z2 = e.multiply(aa.add(A24.multiply(e)).mod(P)).mod(P)
        }
        if (swap) {
            x2 = x3.also { x3 = x2 }
            z2 = z3.also { z3 = z2 }
        }
        return encodeLittleEndian(x2.multiply(z2.modPow(P.subtract(BigInteger.valueOf(2)), P)).mod(P))
    }

    fun ed25519PublicKey(seed: ByteArray): ByteArray = encodePoint(multiply(secretScalar(seed), ED25519_BASE))

    fun ed25519Sign(seed: ByteArray, message: ByteArray): ByteArray {
        val secret = secretScalar(seed)
        val publicKey = encodePoint(multiply(secret, ED25519_BASE))
        val r = decodeLittleEndian(sha512(expand(seed).second + message)).mod(L)
        val encodedR = encodePoint(multiply(r, ED25519_BASE))
        val k = decodeLittleEndian(sha512(encodedR + publicKey + message)).mod(L)
        return encodedR + encodeLittleEndian(r.add(k.multiply(secret)).mod(L))
    }

    fun ed25519Verify(message: ByteArray, signature: ByteArray, publicKey: ByteArray): Boolean {
        if (signature.size != 64) return false
        val peer = decodePoint(publicKey) ?: return false
        val r = decodePoint(signature.copyOfRange(0, 32)) ?: return false
        val s = decodeLittleEndian(signature.copyOfRange(32, 64))
        if (s >= L) return false
        val encodedR = signature.copyOfRange(0, 32)
        val k = decodeLittleEndian(sha512(encodedR + publicKey + message)).mod(L)
        return samePoint(multiply(s, ED25519_BASE), add(multiply(k, peer), r))
    }

    fun ed25519SeedToX25519Private(seed: ByteArray): ByteArray = clamp(expand(seed).first)

    fun ed25519PublicToX25519(publicKey: ByteArray): ByteArray {
        require(publicKey.size == KEY_BYTES) { "ed25519 public key must be 32 bytes" }
        val y = decodeLittleEndian(publicKey).clearBit(255)
        require(y != BigInteger.ONE) { "ed25519 public key is the identity" }
        return encodeLittleEndian(
            BigInteger.ONE.add(y).multiply(BigInteger.ONE.subtract(y).modInverse(P)).mod(P)
        )
    }

    fun stsPsk(seed: ByteArray, peerEd25519Public: ByteArray): ByteArray =
        x25519(ed25519SeedToX25519Private(seed), ed25519PublicToX25519(peerEd25519Public))

    fun deriveBindPin(sharedSecret: ByteArray): String =
        hex(sharedSecret.copyOf(6)).uppercase(Locale.ROOT)

    fun deriveStsPin(psk: ByteArray, nonce: ByteArray): String =
        hex(hkdfSha256(psk, nonce, "hichain_tmp_auth_enc_key", 32))

    fun passwordKey(pin: String, salt: ByteArray): ByteArray =
        hkdfSha256(pin.toByteArray(StandardCharsets.US_ASCII), salt, "hichain_speke_base_info", 32)

    /** EC-SPEKE base-point map; reproduces the OpenHarmony byte layout exactly. */
    fun hashToCurve25519(secret: ByteArray): ByteArray {
        require(secret.size == KEY_BYTES) { "hashToCurve25519 input must be 32 bytes" }
        val h = secret.copyOf()
        h[31] = (h[31].toInt() and 0x3F).toByte()
        val r = decodeLittleEndian(h)
        val denominator = r.multiply(r).shiftLeft(1).add(BigInteger.ONE).mod(P)
        val b = denominator.modInverse(P).multiply(A.negate()).mod(P)
        val square = b.multiply(b).mod(P)
        val a = square.multiply(b).add(A.multiply(square)).add(b).mod(P)
        val onCurve = a.signum() == 0 || a.modPow(P.subtract(BigInteger.ONE).shiftRight(1), P) == BigInteger.ONE
        // A non-residue lands on the twist, where the matching x is -b - A.
        val x = if (onCurve) b else b.negate().subtract(A).mod(P)
        val bigEndian = x.toByteArray()
        val leading = bigEndian.indexOfFirst { it != 0.toByte() }.let { if (it < 0) 0 else it }
        val length = bigEndian.size - leading
        // Left-aligned big-endian bytes in a zeroed buffer, then reversed as a whole.
        val buffer = ByteArray(KEY_BYTES)
        System.arraycopy(bigEndian, leading, buffer, 0, length)
        buffer.reverse()
        return buffer
    }

    fun sessionKeys(sharedSecret: ByteArray, salt: ByteArray): SessionKeys {
        val okm = hkdfSha256(sharedSecret, salt, "hichain_speke_sessionkey_info", 48)
        return SessionKeys(okm.copyOfRange(0, 16), okm.copyOfRange(16, 48))
    }

    fun proof(kcfKey: ByteArray, selfChallenge: ByteArray, peerChallenge: ByteArray): ByteArray =
        hmacSha256(kcfKey, selfChallenge + peerChallenge)

    fun verifyProof(kcfKey: ByteArray, first: ByteArray, second: ByteArray, received: ByteArray): Boolean =
        MessageDigest.isEqual(proof(kcfKey, first, second), received)

    fun encryptAesGcm(plaintext: ByteArray, key16: ByteArray, aad: String): ByteArray {
        val iv = randomBytes(GCM_IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey(key16), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        return iv + cipher.doFinal(plaintext)
    }

    fun decryptAesGcm(ciphertext: ByteArray, key16: ByteArray, aad: String): ByteArray {
        require(ciphertext.size >= GCM_IV_BYTES + GCM_TAG_BYTES) { "ciphertext too short" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, aesKey(key16), GCMParameterSpec(128, ciphertext, 0, GCM_IV_BYTES))
        cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        return cipher.doFinal(ciphertext, GCM_IV_BYTES, ciphertext.size - GCM_IV_BYTES)
    }

    fun hex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val value = bytes[i].toInt() and 0xFF
            out[2 * i] = HEX_DIGITS[value ushr 4]
            out[2 * i + 1] = HEX_DIGITS[value and 0xF]
        }
        return String(out)
    }

    /** Accepts either letter case; odd length or non-hex characters yield null. */
    fun unhex(text: String): ByteArray? {
        if (text.length % 2 != 0) return null
        val out = ByteArray(text.length / 2)
        for (i in out.indices) {
            val high = Character.digit(text[2 * i], 16)
            val low = Character.digit(text[2 * i + 1], 16)
            if (high < 0 || low < 0) return null
            out[i] = ((high shl 4) or low).toByte()
        }
        return out
    }

    private fun aesKey(key16: ByteArray): SecretKeySpec {
        require(key16.size == 16) { "AES key must be 16 bytes" }
        return SecretKeySpec(key16, "AES")
    }

    private fun clamp(scalar: ByteArray): ByteArray = scalar.copyOf().also {
        it[0] = (it[0].toInt() and 0xF8).toByte()
        it[31] = ((it[31].toInt() and 0x7F) or 0x40).toByte()
    }

    private fun expand(seed: ByteArray): Pair<ByteArray, ByteArray> {
        require(seed.size == KEY_BYTES) { "ed25519 seed must be 32 bytes" }
        val digest = sha512(seed)
        return digest.copyOfRange(0, KEY_BYTES) to digest.copyOfRange(KEY_BYTES, 2 * KEY_BYTES)
    }

    /** RFC 8032 5.1.5: the pruned first half of the seed digest is the secret scalar. */
    private fun secretScalar(seed: ByteArray): BigInteger = decodeLittleEndian(clamp(expand(seed).first))

    private fun decodeLittleEndian(bytes: ByteArray): BigInteger = BigInteger(1, bytes.reversedArray())

    private fun encodeLittleEndian(value: BigInteger): ByteArray {
        val bigEndian = value.toByteArray()
        val significant = if (bigEndian.first() == 0.toByte()) bigEndian.copyOfRange(1, bigEndian.size) else bigEndian
        val out = ByteArray(KEY_BYTES)
        for (i in significant.indices) out[i] = significant[significant.size - 1 - i]
        return out
    }

    private fun add(p: CurvePoint, q: CurvePoint): CurvePoint {
        val a = p.y.subtract(p.x).multiply(q.y.subtract(q.x)).mod(P)
        val b = p.y.add(p.x).multiply(q.y.add(q.x)).mod(P)
        val c = p.t.multiply(q.t).multiply(ED_D).shiftLeft(1).mod(P)
        val d = p.z.multiply(q.z).shiftLeft(1).mod(P)
        val e = b.subtract(a).mod(P)
        val f = d.subtract(c).mod(P)
        val g = d.add(c).mod(P)
        val h = b.add(a).mod(P)
        return CurvePoint(e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P))
    }

    private fun twice(p: CurvePoint): CurvePoint {
        val a = p.x.multiply(p.x).mod(P)
        val b = p.y.multiply(p.y).mod(P)
        val c = p.z.multiply(p.z).shiftLeft(1).mod(P)
        val h = a.add(b)
        val e = h.subtract(p.x.add(p.y).mod(P).let { it.multiply(it) }).mod(P)
        val g = a.subtract(b)
        val f = c.add(g)
        return CurvePoint(e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P))
    }

    private fun multiply(scalar: BigInteger, point: CurvePoint): CurvePoint {
        if (scalar.signum() == 0) return CurvePoint(BigInteger.ZERO, BigInteger.ONE)
        var result = point
        for (bit in scalar.bitLength() - 2 downTo 0) {
            result = twice(result)
            if (scalar.testBit(bit)) result = add(result, point)
        }
        return result
    }

    private fun samePoint(p: CurvePoint, q: CurvePoint): Boolean =
        p.x.multiply(q.z).mod(P) == q.x.multiply(p.z).mod(P) &&
            p.y.multiply(q.z).mod(P) == q.y.multiply(p.z).mod(P)

    private fun encodePoint(point: CurvePoint): ByteArray {
        val zInverse = point.z.modPow(P.subtract(BigInteger.valueOf(2)), P)
        val x = point.x.multiply(zInverse).mod(P)
        val y = point.y.multiply(zInverse).mod(P)
        return encodeLittleEndian(y).also { if (x.testBit(0)) it[31] = (it[31].toInt() or 0x80).toByte() }
    }

    private fun decodePoint(encoded: ByteArray): CurvePoint? {
        if (encoded.size != KEY_BYTES) return null
        val y = decodeLittleEndian(encoded).clearBit(255)
        if (y >= P) return null
        val odd = (encoded[31].toInt() and 0x80) != 0
        val y2 = y.multiply(y).mod(P)
        val x2 = y2.subtract(BigInteger.ONE)
            .multiply(ED_D.multiply(y2).add(BigInteger.ONE).modInverse(P)).mod(P)
        var x = x2.modPow(P.add(BigInteger.valueOf(3)).shiftRight(3), P)
        if (x.multiply(x).mod(P) != x2) {
            x = x.multiply(SQRT_M1).mod(P)
            if (x.multiply(x).mod(P) != x2) return null
        }
        if (x.signum() == 0 && odd) return null
        if (x.testBit(0) != odd) x = P.subtract(x)
        return CurvePoint(x, y)
    }

    private class CurvePoint(
        val x: BigInteger,
        val y: BigInteger,
        val z: BigInteger = BigInteger.ONE,
        val t: BigInteger = x.multiply(y).mod(P)
    )
}
