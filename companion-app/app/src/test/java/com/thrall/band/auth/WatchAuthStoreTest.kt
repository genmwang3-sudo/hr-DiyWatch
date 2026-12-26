package com.thrall.band.auth

import android.content.SharedPreferences
import com.thrall.band.ble.auth.WatchAuthStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchAuthStoreTest {
    private val watch = "AA:BB:CC:DD:EE:FF"
    private val other = "11:22:33:44:55:66"
    private val preferences = MemoryPreferences()
    private val store = WatchAuthStore(preferences)
    private val peerId = "aa".repeat(16).hexBytes()
    private val peerPk = "bb".repeat(32).hexBytes()

    @Test
    fun phoneIdentityHasTheExpectedShapeAndIsCreatedOnlyOnce() {
        val first = store.credentialsFor(" ${watch.lowercase()}\t")
        assertEquals(32, first.identitySeed.size)
        assertEquals(32, first.selfAuthId.size)
        val selfAuthId = String(first.selfAuthId, Charsets.US_ASCII)
        assertTrue(selfAuthId, selfAuthId.matches(Regex("[0-9a-f]{32}")))
        assertNull(first.peerAuthId)
        assertNull(first.peerAuthPk)

        // The address is normalized, so every spelling and a reopened store hand back the same identity.
        val again = WatchAuthStore(preferences).credentialsFor(watch)
        assertArrayEquals(first.identitySeed, again.identitySeed)
        assertArrayEquals(first.selfAuthId, again.selfAuthId)
        assertFalse(first.identitySeed.contentEquals(store.credentialsFor(other).identitySeed))
        assertFalse(first.selfAuthId.contentEquals(store.credentialsFor(other).selfAuthId))
        assertEquals(
            setOf("$watch|identitySeed", "$watch|selfAuthId", "$other|identitySeed", "$other|selfAuthId"),
            preferences.stored.keys
        )
        // Stored as hex, one value per key, under the normalized address only.
        assertTrue(preferences.getString("$watch|identitySeed", null)!!.matches(Regex("[0-9a-f]{64}")))
        assertTrue(preferences.getString("$watch|selfAuthId", null)!!.matches(Regex("[0-9a-f]{64}")))
    }

    @Test
    fun peerIdentityRoundTripsPerDeviceAndOnlyThePeerIsForgottenByClearPeerIdentity() {
        val phone = store.credentialsFor(watch)
        val untouched = store.credentialsFor(other)

        assertTrue(store.savePeerIdentity(" $watch ", peerId, peerPk))

        val bound = store.credentialsFor(watch)
        assertArrayEquals(peerId, bound.peerAuthId)
        assertArrayEquals(peerPk, bound.peerAuthPk)
        assertArrayEquals(phone.identitySeed, bound.identitySeed)

        assertTrue(store.clearPeerIdentity(watch))

        val unbound = WatchAuthStore(preferences).credentialsFor(watch)
        assertNull(unbound.peerAuthId)
        assertNull(unbound.peerAuthPk)
        assertArrayEquals(phone.identitySeed, unbound.identitySeed)
        assertArrayEquals(phone.selfAuthId, unbound.selfAuthId)
        assertArrayEquals(untouched.identitySeed, store.credentialsFor(other).identitySeed)
    }

    @Test
    fun clearAllForDeviceRotatesThePhoneIdentityOfThatDeviceOnly() {
        val before = store.credentialsFor(watch)
        val untouched = store.credentialsFor(other)
        store.savePeerIdentity(watch, peerId, peerPk)

        assertTrue(store.clearAllForDevice(watch))

        val after = store.credentialsFor(watch)
        assertNull(after.peerAuthId)
        assertNull(after.peerAuthPk)
        assertFalse(before.identitySeed.contentEquals(after.identitySeed))
        assertFalse(before.selfAuthId.contentEquals(after.selfAuthId))
        assertArrayEquals(untouched.identitySeed, store.credentialsFor(other).identitySeed)
        assertArrayEquals(untouched.selfAuthId, store.credentialsFor(other).selfAuthId)
    }

    @Test
    fun blankAddressesAreRefusedByTheClearingCalls() {
        assertFalse(store.clearPeerIdentity("  "))
        assertFalse(store.clearAllForDevice(""))
        assertFalse(store.savePeerIdentity("", peerId, peerPk))
    }

    @Test
    fun storedValuesOfTheWrongSizeAreReplacedInsteadOfBreakingTheHandshake() {
        preferences.edit()
            .putString("$watch|identitySeed", "aabb")
            .putString("$watch|selfAuthId", "zz".repeat(16))
            .putString("$watch|peerAuthPk", "cc".repeat(31))
            .commit()

        val repaired = store.credentialsFor(watch)

        assertEquals(32, repaired.identitySeed.size)
        assertEquals(32, repaired.selfAuthId.size)
        assertNull(repaired.peerAuthPk)
        // The replacement is what a following connection will see.
        val reloaded = WatchAuthStore(preferences).credentialsFor(watch)
        assertArrayEquals(repaired.identitySeed, reloaded.identitySeed)
        assertArrayEquals(repaired.selfAuthId, reloaded.selfAuthId)
    }

    @Test
    fun credentialsDoNotPrintTheirMaterial() {
        val text = store.credentialsFor(watch).also { store.savePeerIdentity(watch, peerId, peerPk) }.toString() +
            store.credentialsFor(watch).toString()
        assertFalse(text.contains(preferences.getString("$watch|identitySeed", null)!!))
        assertFalse(text.contains(peerPk.hexText()))
        assertFalse(text.contains("identitySeed"))
    }
}

/** In-memory SharedPreferences; the plain JVM has no framework behind the interface. */
private class MemoryPreferences : SharedPreferences {
    private val values = HashMap<String, Any?>()

    val stored: Map<String, Any?> get() = values

    override fun getAll(): MutableMap<String, Any?> = HashMap(values)
    override fun getString(key: String?, defValue: String?): String? = (values[key] as? String) ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String?>?): MutableSet<String?>? =
        (values[key] as? Set<String?>)?.toMutableSet() ?: defValues
    override fun getInt(key: String?, defValue: Int): Int = (values[key] as? Int) ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = (values[key] as? Long) ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = (values[key] as? Float) ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = (values[key] as? Boolean) ?: defValue
    override fun contains(key: String?) = values.containsKey(key)
    override fun edit(): SharedPreferences.Editor = Batch()
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    /** Staged like the framework does: nothing is visible before commit() or apply(). */
    private inner class Batch : SharedPreferences.Editor {
        private val staged = LinkedHashMap<String, Any?>()
        private var clearFirst = false

        override fun putString(key: String?, value: String?): SharedPreferences.Editor = stage(key, value)
        override fun putStringSet(key: String?, values: MutableSet<String?>?): SharedPreferences.Editor = stage(key, values)
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = stage(key, value)
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = stage(key, value)
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = stage(key, value)
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = stage(key, value)
        override fun remove(key: String?): SharedPreferences.Editor = stage(key, null)
        override fun clear(): SharedPreferences.Editor = also { clearFirst = true }
        override fun commit(): Boolean {
            write()
            return true
        }

        override fun apply() = write()

        private fun stage(key: String?, value: Any?): SharedPreferences.Editor = also { staged[key!!] = value }

        private fun write() {
            if (clearFirst) values.clear()
            // A staged null is a removal, exactly as for putString(key, null).
            staged.forEach { (key, value) -> if (value == null) values.remove(key) else values[key] = value }
            staged.clear()
            clearFirst = false
        }
    }
}
