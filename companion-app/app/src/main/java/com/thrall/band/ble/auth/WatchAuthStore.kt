package com.thrall.band.ble.auth

import android.content.Context
import android.content.SharedPreferences
import com.thrall.band.ble.normalizeBandAddress
import com.thrall.band.ble.normalizeBandAddressOrNull
import java.nio.charset.StandardCharsets

/**
 * HiChain PAKE material of one phone identity. [identitySeed] is the phone's Ed25519 identity key, [selfAuthId]
 * is the id the watch binds that key to, and the peer fields hold the watch identity learned at bind.
 * Deliberately not a data class: nothing should print or compare this material.
 */
class WatchAuthCredentials(
    val identitySeed: ByteArray,
    val selfAuthId: ByteArray,
    val peerAuthId: ByteArray?,
    val peerAuthPk: ByteArray?
)

/**
 * Per-device PAKE credentials, keyed by normalized Bluetooth address. The phone identity is created once and
 * then never changes, because the watch's trust is bound to it.
 */
class WatchAuthStore(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE))

    /** Identity for [address], creating and persisting the phone side on first use. */
    @Synchronized
    fun credentialsFor(address: String): WatchAuthCredentials {
        val device = normalizeBandAddress(address)
        val editor = preferences.edit()
        var dirty = false
        fun phoneIdentity(name: String, expectedSize: Int, create: () -> ByteArray): ByteArray {
            read(device, name, expectedSize)?.let { return it }
            return create().also {
                editor.putString(key(device, name), HiChainPakeCrypto.hex(it))
                dirty = true
            }
        }
        val seed = phoneIdentity(KEY_IDENTITY_SEED, KEY_BYTES) { HiChainPakeCrypto.randomBytes(KEY_BYTES) }
        val selfAuthId = phoneIdentity(KEY_SELF_AUTH_ID, AUTH_ID_LENGTH) {
            HiChainPakeCrypto.hex(HiChainPakeCrypto.randomBytes(ID_BYTES)).toByteArray(StandardCharsets.US_ASCII)
        }
        if (dirty) check(editor.commit()) { "Cannot persist the watch PAKE identity" }
        return WatchAuthCredentials(
            seed, selfAuthId,
            read(device, KEY_PEER_AUTH_ID, ANY_LENGTH), read(device, KEY_PEER_AUTH_PK, KEY_BYTES)
        )
    }

    /** Stores the watch identity learned at bind so the next connection can reconnect through STS. */
    fun savePeerIdentity(address: String, authId: ByteArray, authPk: ByteArray): Boolean {
        val device = normalizeBandAddressOrNull(address) ?: return false
        return preferences.edit()
            .putString(key(device, KEY_PEER_AUTH_ID), HiChainPakeCrypto.hex(authId))
            .putString(key(device, KEY_PEER_AUTH_PK), HiChainPakeCrypto.hex(authPk))
            .commit()
    }

    /** Forgets the watch identity, so the next connection requests a full bind. */
    fun clearPeerIdentity(address: String): Boolean = clear(address, setOf(KEY_PEER_AUTH_ID, KEY_PEER_AUTH_PK))

    /** Forgets the watch identity and the phone identity, so the next connection binds as a new phone. */
    fun clearAllForDevice(address: String): Boolean = clear(address, setOf(KEY_IDENTITY_SEED, KEY_SELF_AUTH_ID, KEY_PEER_AUTH_ID, KEY_PEER_AUTH_PK))

    private fun clear(address: String, names: Set<String>): Boolean {
        val device = normalizeBandAddressOrNull(address) ?: return false
        val editor = preferences.edit()
        names.forEach { editor.remove(key(device, it)) }
        return editor.commit()
    }

    /** A stored value of the wrong size is treated as missing, so it is replaced instead of crashing the handshake. */
    private fun read(device: String, name: String, expectedSize: Int = ANY_LENGTH): ByteArray? =
        preferences.getString(key(device, name), null)
            ?.let(HiChainPakeCrypto::unhex)
            ?.takeIf { it.isNotEmpty() && (expectedSize == ANY_LENGTH || it.size == expectedSize) }

    private fun key(device: String, name: String) = "$device|$name"

    private companion object {
        const val PREFERENCES_NAME = "watch_pake_auth"
        const val KEY_IDENTITY_SEED = "identitySeed"
        const val KEY_SELF_AUTH_ID = "selfAuthId"
        const val KEY_PEER_AUTH_ID = "peerAuthId"
        const val KEY_PEER_AUTH_PK = "peerAuthPk"
        const val KEY_BYTES = 32
        const val ID_BYTES = 16
        const val AUTH_ID_LENGTH = 2 * ID_BYTES
        const val ANY_LENGTH = -1
    }
}
