package com.thrall.band.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.thrall.band.ble.auth.WatchAuthCredentials
import com.thrall.band.ble.auth.WatchAuthStore
import com.thrall.band.ble.protocol.LinkNegotiationResult
import com.thrall.band.ble.protocol.SettingProtocol
import com.thrall.band.ble.protocol.WatchAuthProtocol
import com.thrall.band.device.DeviceFamily
import com.thrall.band.device.DeviceProfile
import com.thrall.band.device.LinkTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    NEGOTIATING,
    READY,
    PERMISSION_REQUIRED,
    BAND_NOT_FOUND
}

/** [profile] defaults to the band, which is the only device that connects without a resolved profile. */
internal data class BandSession(
    val generation: Long,
    val deviceKey: String,
    val profile: DeviceProfile = DeviceProfile.HONOR_BAND_11_PRO
)

/** Bounded, timestamped connection log for the UI. Messages must already be free of key material. */
internal class DiagnosticLog(private val capacity: Int = 120) {
    private val clock = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private val buffer = ArrayDeque<String>()
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    @Synchronized
    fun append(message: String) {
        buffer.addLast("${clock.format(Date())} $message")
        while (buffer.size > capacity) buffer.removeFirst()
        _lines.value = buffer.toList()
    }

    @Synchronized
    fun clear() {
        buffer.clear()
        _lines.value = emptyList()
    }
}

/** Runs blocking RFCOMM connect() with a timeout; null means connected, and timeout/cancel closes the socket. */
internal suspend fun awaitRfcommConnect(
    timeoutMs: Long,
    connect: () -> Unit,
    close: () -> Unit
): IOException? {
    val result: Result<Unit> = withTimeoutOrNull(timeoutMs) {
        try {
            coroutineScope {
                val connector = launch(Dispatchers.IO) { connect() }
                try {
                    connector.join()
                } finally {
                    if (!connector.isCompleted) runCatching { close() }
                }
            }
            Result.success(Unit)
        } catch (e: IOException) {
            Result.failure(e)
        }
    } ?: return IOException("connect timed out")
    return result.exceptionOrNull() as? IOException
}

class BandConnectionManager(private val context: Context) : BandTransport {
    private companion object {
        const val TAG = "BandCompanion"
        const val ATTEMPT_TIMEOUT_MS = 15_000L
        const val TARGET_ADDRESS = "paired_address"
        const val TARGET_FAMILY = "paired_family"
        // The PAKE handshake allows 30 s per HiChain step, so the safety net sits well above the GATT budget.
        const val BR_ATTEMPT_TIMEOUT_MS = 60_000L
        const val RFCOMM_CONNECT_TIMEOUT_MS = 20_000L
        const val RFCOMM_READ_BUFFER_BYTES = 1024
        val HUAWEI_SDP_UUID: UUID = UUID.fromString("82FF3820-8411-400C-B85A-55BDB32CF060")
    }

    private enum class Phase { CONNECTING, DISCOVERING, WAITING_MTU, ENABLING_RX, NEGOTIATING, READY }

    private class ConnectionRound(
        val device: BluetoothDevice,
        val address: String,
        val reason: BandConnectReason,
        val profile: DeviceProfile
    ) {
        val result = CompletableDeferred<Boolean>()
        val wake = Channel<Unit>(Channel.CONFLATED)
        var waiting = false
        var job: Job? = null
    }

    /** Exactly one of [gatt] (BLE) and [socket] (BR/EDR) is set; the link object is the identity of a connection. */
    private class Link private constructor(
        val gatt: BluetoothGatt?,
        val socket: BluetoothSocket?,
        val address: String,
        val profile: DeviceProfile
    ) {
        constructor(gatt: BluetoothGatt, address: String, profile: DeviceProfile) : this(gatt, null, address, profile)
        constructor(socket: BluetoothSocket, address: String, profile: DeviceProfile) : this(null, socket, address, profile)

        val ready = CompletableDeferred<Boolean>()
        var phase = Phase.CONNECTING
        var descriptor: BluetoothGattDescriptor? = null
        var sentNegotiation = false
        var negotiation: LinkNegotiationResult? = null
        // BR/EDR only: the socket reader publishes parsed packets here, and the router hands them to the
        // handshake until the session is ready.
        val incoming = Channel<MbbPacket>(Channel.UNLIMITED)
        val handshake = Channel<MbbPacket>(Channel.UNLIMITED)
        var reader: Job? = null
        var router: Job? = null
        var negotiator: Job? = null
    }

    private data class PendingReply(val link: Link, val key: Int, val result: CompletableDeferred<MbbPacket?>)
    private data class PendingWrite(val gatt: BluetoothGatt, val result: CompletableDeferred<Int>)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val preferences = context.getSharedPreferences("band_target", Context.MODE_PRIVATE)
    private val authStore = WatchAuthStore(context)
    private val requestMutex = Mutex()
    private val writeMutex = Mutex()
    private val pendingReply = AtomicReference<PendingReply?>()
    private val pendingWrite = AtomicReference<PendingWrite?>()
    private val assembler = LinkV2StreamAssembler(
        onPacket = ::handleIncomingPacket,
        onProtocolWarning = { Log.w(TAG, "RX_WARN code=$it") }
    )

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()
    private val _session = MutableStateFlow<BandSession?>(null)
    internal val session = _session.asStateFlow()
    private val _target = MutableStateFlow(normalizeBandAddressOrNull(preferences.getString(TARGET_ADDRESS, null)))
    internal val target = _target.asStateFlow()
    private val _activeProfile = MutableStateFlow<DeviceProfile?>(null)
    /** Profile of the selected device, or null until one is chosen; it does not follow the connection state. */
    val activeProfile: StateFlow<DeviceProfile?> = _activeProfile.asStateFlow()
    private val _pairedBands = MutableStateFlow<List<PairedBand>>(emptyList())
    val pairedBands = _pairedBands.asStateFlow()
    private var sessionGeneration = 0L
    // Volatile because requests and writes on worker threads compare it against their own link.
    @Volatile private var link: Link? = null
    private var round: ConnectionRound? = null
    private var automaticAttemptsExhausted = false

    private val _incomingPackets = MutableSharedFlow<MbbPacket>(extraBufferCapacity = 64)
    override val incomingPackets: SharedFlow<MbbPacket> = _incomingPackets.asSharedFlow()
    internal var onSessionPacket: ((BandSession, MbbPacket, Boolean) -> Unit)? = null
    private val diagnostics = DiagnosticLog()
    /** Last 120 timestamped connection and protocol messages, already free of key material. */
    val diagnosticLogs: StateFlow<List<String>> = diagnostics.lines
    // Debug builds mirror the log into app storage, so a field session can be pulled with adb.
    private val isDebuggable: Boolean = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    private val debugLogFile: File = File(context.filesDir, "connection_diagnostics.log")
    private val debugLogLock = Mutex()

    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var txChar: BluetoothGattCharacteristic? = null
    @Volatile private var attMtuSize = 23
    @Volatile private var linkMtuSize = 495
    @Volatile private var maxFrameSize = 1018
    @Volatile private var failedWriteGatt: BluetoothGatt? = null

    internal fun connectFrom(reason: BandConnectReason) {
        scope.launch { beginRound(reason) }
    }

    suspend fun connectManually(): Boolean = connectFor(BandConnectReason.MANUAL)

    override suspend fun ensureConnected(): Boolean = connectFor(BandConnectReason.OPERATION)

    /** Forgets the PAKE binding of a watch so its next connection binds again as a new phone. */
    fun resetWatchAuth(address: String? = target.value) {
        val device = normalizeBandAddressOrNull(address) ?: return
        appendDiagnostic("WATCH_AUTH_RESET ok=${authStore.clearAllForDevice(device)}")
    }

    fun appendDiagnostic(message: String) {
        diagnostics.append(message)
        persistDiagnosticsIfDebug()
    }

    fun clearDiagnostics() {
        diagnostics.clear()
        persistDiagnosticsIfDebug()
    }

    /** Rewrites the whole log file; the lock keeps parallel writers from ending on an older snapshot. */
    private fun persistDiagnosticsIfDebug() {
        if (!isDebuggable) return
        scope.launch(Dispatchers.IO) {
            debugLogLock.withLock { runCatching { debugLogFile.writeText(diagnostics.lines.value.joinToString("\n")) } }
        }
    }

    private suspend fun connectFor(reason: BandConnectReason): Boolean {
        val completion = withContext(Dispatchers.Main.immediate) { beginRound(reason) } ?: return false
        return completion.await()
    }

    internal fun onAdapterState(state: Int) {
        scope.launch {
            when (state) {
                BluetoothAdapter.STATE_ON -> beginRound(BandConnectReason.BLUETOOTH_ON)
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> {
                    cancelRound()
                    releaseLink()
                    _connectionState.value = ConnectionState.DISCONNECTED
                }
            }
        }
    }

    internal fun onAclConnected(address: String?) {
        scope.launch {
            val bonded = readPairedDevices()
            if (bonded == null) {
                losePermission()
                return@launch
            }
            if (!eligibleAclTarget(address, _target.value, bonded.keys)) {
                Log.d(TAG, "BAND_ACL_IGNORED")
                return@launch
            }
            Log.i(TAG, "BAND_ACL_TARGET")
            beginRound(BandConnectReason.TARGET_ACL)
        }
    }

    internal fun onBondState(address: String?, bonded: Boolean) {
        scope.launch {
            refreshPairedBands()
            val normalized = normalizeBandAddressOrNull(address) ?: return@launch
            if (!bonded && normalized == _target.value) {
                cancelRound()
                releaseLink()
                _connectionState.value = ConnectionState.BAND_NOT_FOUND
                Log.i(TAG, "BAND_TARGET_UNPAIRED")
            } else if (bonded) {
                onAclConnected(normalized)
            }
        }
    }

    suspend fun refreshPairedBands() {
        val bands = withContext(Dispatchers.IO) { readPairedDevices()?.keys.orEmpty().toList() }
        _pairedBands.value = if (hasPermission()) bands else emptyList()
    }

    internal suspend fun selectBand(address: String): Boolean = withContext(Dispatchers.Main.immediate) {
        val normalized = normalizeBandAddressOrNull(address) ?: return@withContext false
        val paired = readPairedDevices()?.keys.orEmpty()
        val selected = paired.firstOrNull { normalizeBandAddress(it.address) == normalized } ?: return@withContext false
        val canonical = normalizeBandAddress(selected.address)
        if (canonical != _target.value) {
            cancelRound()
            releaseLink()
            saveTarget(canonical)
            _connectionState.value = ConnectionState.DISCONNECTED
            Log.i(TAG, "BAND_TARGET_CHANGED")
        }
        beginRound(BandConnectReason.TARGET_SELECTED)
        true
    }

    private fun saveTarget(address: String) {
        val normalized = normalizeBandAddress(address)
        preferences.edit().apply {
            // The remembered family belongs to whichever device was the target before.
            if (normalized != _target.value) remove(TARGET_FAMILY)
            putString(TARGET_ADDRESS, normalized)
        }.apply()
        _target.value = normalized
    }

    /**
     * Profile of a paired device. Name, alias and SDP records decide; when [allowRememberedFallback] is set and
     * none of them is cached, the family remembered from the last resolved target keeps a nameless watch from
     * being dialed over GATT.
     */
    @SuppressLint("MissingPermission")
    private fun deviceProfileFor(device: BluetoothDevice, allowRememberedFallback: Boolean): DeviceProfile? {
        val uuids = device.uuids?.map { it.uuid }.orEmpty()
        val resolved = DeviceProfile.fromBluetoothDevice(device.name, device.alias, uuids)
        if (resolved != null && allowRememberedFallback && resolved.family.name != preferences.getString(TARGET_FAMILY, null)) {
            preferences.edit().putString(TARGET_FAMILY, resolved.family.name).apply()
        }
        if (resolved != null || !allowRememberedFallback) return resolved
        return preferences.getString(TARGET_FAMILY, null)
            ?.let { remembered -> DeviceFamily.entries.firstOrNull { it.name == remembered } }
            ?.let(DeviceProfile::forFamily)
    }

    /** The alias when it names a supported product; otherwise the name, or the alias when the name is blank. */
    @SuppressLint("MissingPermission")
    private fun displayNameFor(device: BluetoothDevice): String? {
        val alias = device.alias?.takeIf { it.isNotBlank() }
        val name = device.name?.takeIf { it.isNotBlank() }
        return if (alias != null && DeviceProfile.fromBluetoothName(alias) != null) alias else name ?: alias
    }

    private fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun adapter(): BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter

    @SuppressLint("MissingPermission")
    private fun readPairedDevices(): Map<PairedBand, BluetoothDevice>? {
        if (!hasPermission()) return null
        val adapter = adapter() ?: return emptyMap()
        return try {
            adapter.bondedDevices.mapNotNull { device ->
                val address = normalizeBandAddress(device.address)
                if (address == _target.value) {
                    _activeProfile.value = deviceProfileFor(device, allowRememberedFallback = true)
                    PairedBand(address, displayNameFor(device) ?: "已配对设备") to device
                } else {
                    deviceProfileFor(device, allowRememberedFallback = false)?.let {
                        PairedBand(address, displayNameFor(device) ?: "荣耀手表") to device
                    }
                }
            }.sortedWith(compareBy({ it.first.name }, { it.first.address })).toMap()
        } catch (_: SecurityException) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun beginRound(reason: BandConnectReason): CompletableDeferred<Boolean>? {
        if (!hasPermission()) {
            losePermission()
            return null
        }
        if (adapter()?.isEnabled != true) {
            cancelRound()
            releaseLink()
            _connectionState.value = ConnectionState.DISCONNECTED
            return null
        }
        if (_session.value != null) return CompletableDeferred(true)
        round?.let { active ->
            if (active.waiting && reason.expedites) active.wake.trySend(Unit)
            return active.result
        }
        if (reason == BandConnectReason.OPERATION && automaticAttemptsExhausted) return null

        val paired = readPairedDevices()
        if (paired == null) {
            losePermission()
            return null
        }
        _pairedBands.value = paired.keys.toList()
        val selection = resolveBandTarget(_target.value, paired.keys)
        val device = selection?.let(paired::get)
        if (selection == null || device == null) {
            _connectionState.value = ConnectionState.BAND_NOT_FOUND
            Log.i(TAG, "BAND_TARGET_UNAVAILABLE choices=${paired.size}")
            appendDiagnostic("BAND_TARGET_UNAVAILABLE choices=${paired.size}")
            return null
        }
        if (_target.value == null) saveTarget(selection.address)
        val known = deviceProfileFor(device, allowRememberedFallback = true)
        _activeProfile.value = known
        automaticAttemptsExhausted = false
        // A target whose family stays unknown is treated as the band, which is the GATT path.
        val active = ConnectionRound(device, selection.address, reason, known ?: DeviceProfile.HONOR_BAND_11_PRO)
        round = active
        _connectionState.value = ConnectionState.CONNECTING
        appendDiagnostic("CONNECT_START reason=$reason profile=${active.profile.family} transport=${active.profile.transport}")
        active.job = scope.launch { runRound(active) }
        return active.result
    }

    @SuppressLint("MissingPermission")
    private suspend fun runRound(active: ConnectionRound) {
        try {
            for ((index, delayMs) in active.reason.delaysMs.withIndex()) {
                _connectionState.value = ConnectionState.CONNECTING
                if (delayMs > 0) {
                    active.waiting = true
                    try {
                        withTimeoutOrNull(delayMs) { active.wake.receive() }
                    } finally {
                        active.waiting = false
                    }
                }
                if (round !== active || _target.value != active.address) return
                if (!hasPermission()) {
                    losePermission()
                    return
                }
                if (adapter()?.isEnabled != true) return
                if (readPairedDevices()?.keys?.none { it.address == active.address } != false) {
                    _connectionState.value = ConnectionState.BAND_NOT_FOUND
                    return
                }
                Log.i(TAG, "BAND_CONNECT_ATTEMPT cause=${active.reason} attempt=${index + 1}")
                if (active.profile.transport == LinkTransport.BR_RFCOMM) {
                    if (connectBrEdr(active)) return
                    continue
                }
                val connection = try {
                    active.device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
                } catch (_: SecurityException) {
                    losePermission()
                    return
                }
                if (connection == null) {
                    Log.w(TAG, "BAND_GATT_CREATE_FAILED")
                    continue
                }
                val attempt = Link(connection, active.address, active.profile)
                link = attempt
                gatt = connection
                val connected = withTimeoutOrNull(ATTEMPT_TIMEOUT_MS) { attempt.ready.await() }
                if (connected == true && link === attempt && _session.value != null) {
                    active.result.complete(true)
                    return
                }
                if (link === attempt) releaseLink()
                if (connected == null) Log.w(TAG, "BAND_HANDSHAKE_TIMEOUT phase=${attempt.phase}")
            }
            automaticAttemptsExhausted = true
            Log.i(TAG, "BAND_CONNECT_EXHAUSTED cause=${active.reason}")
        } finally {
            if (round === active) {
                round = null
                if (_session.value == null && _connectionState.value != ConnectionState.PERMISSION_REQUIRED &&
                    _connectionState.value != ConnectionState.BAND_NOT_FOUND) {
                    _connectionState.value = ConnectionState.DISCONNECTED
                }
            }
            active.wake.close()
            active.result.complete(false)
        }
    }

    private fun cancelRound() {
        val active = round ?: return
        round = null
        active.job?.cancel()
        active.wake.close()
        active.result.complete(false)
    }

    private fun losePermission() {
        cancelRound()
        releaseLink()
        _pairedBands.value = emptyList()
        _connectionState.value = ConnectionState.PERMISSION_REQUIRED
        Log.w(TAG, "BAND_PERMISSION_MISSING")
    }

    /** One BR/EDR attempt: open the RFCOMM channel, then authenticate. Returns true when the round ended here. */
    private suspend fun connectBrEdr(active: ConnectionRound): Boolean {
        val credentials = guarded("WATCH_AUTH_STORE_FAILED") {
            withContext(Dispatchers.IO) { authStore.credentialsFor(active.address) }
        } ?: return false
        val socket = try {
            openRfcomm(active.device, active.profile)
        } catch (_: SecurityException) {
            losePermission()
            return true
        } ?: return false
        val attempt = Link(socket, active.address, active.profile)
        link = attempt
        appendDiagnostic("RFCOMM_CONNECTED profile=${active.profile.family} reconnect=${credentials.peerAuthPk != null}")
        attempt.router = scope.launch { routeRfcomm(attempt) }
        attempt.negotiator = scope.launch { negotiateWatch(attempt, credentials) }
        // The reader only publishes packets; link state stays on the main thread, as with the GATT callbacks.
        attempt.reader = scope.launch(Dispatchers.IO) { readRfcomm(attempt) }
        val connected = withTimeoutOrNull(BR_ATTEMPT_TIMEOUT_MS) { attempt.ready.await() }
        if (connected == true && link === attempt && _session.value != null) {
            active.result.complete(true)
            return true
        }
        if (connected == null) appendDiagnostic("WATCH_HANDSHAKE_TIMEOUT phase=${attempt.phase}")
        if (link === attempt) releaseLink()
        return false
    }

    /** Opens the RFCOMM channel on the profile's SDP record and, if that fails, once on the Huawei record. */
    @SuppressLint("MissingPermission")
    private suspend fun openRfcomm(device: BluetoothDevice, profile: DeviceProfile): BluetoothSocket? {
        val primary = profile.rfcommServiceUuid
        val records = listOfNotNull(primary, HUAWEI_SDP_UUID.takeIf { it != primary })
        for ((index, uuid) in records.withIndex()) {
            val socket = device.createRfcommSocketToServiceRecord(uuid)
            appendDiagnostic("RFCOMM_DIALING record=${if (index == 0) "profile" else "huawei"} uuid=$uuid")
            val failure = try {
                connectRfcomm(socket)
            } catch (e: SecurityException) {
                runCatching { socket.close() }
                throw e
            }
            if (failure == null) return socket
            runCatching { socket.close() }
            appendDiagnostic(
                "RFCOMM_CONNECT_FAILED record=${if (index == 0) "profile" else "huawei"} uuid=$uuid " +
                    "error=${failure.message ?: failure::class.java.simpleName}"
            )
            if (index == 0) {
                appendDiagnostic("RFCOMM_SDP_RECORDS uuids=${device.uuids?.joinToString { it.uuid.toString() }.orEmpty()}")
            }
        }
        return null
    }

    /** Blocks until the channel is up. A timeout or cancellation closes the socket, the only way to unblock connect(). */
    private suspend fun connectRfcomm(socket: BluetoothSocket): IOException? =
        awaitRfcommConnect(RFCOMM_CONNECT_TIMEOUT_MS, socket::connect, socket::close)

    /** Publishes the packets parsed from the socket; it is the only coroutine that reads from it. */
    private suspend fun readRfcomm(attempt: Link) {
        val socket = attempt.socket ?: return
        val assembler = LinkV2StreamAssembler(
            onPacket = { attempt.incoming.trySend(it) },
            onProtocolWarning = { appendDiagnostic("RFCOMM_RX_WARN code=$it") }
        )
        val buffer = ByteArray(RFCOMM_READ_BUFFER_BYTES)
        val reason = try {
            val input = socket.inputStream
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) assembler.feed(buffer.copyOf(count))
            }
            "rfcomm-closed"
        } catch (failure: Exception) {
            "rfcomm-read error=${failure.message ?: failure::class.java.simpleName}"
        }
        mainHandler.post { failLink(attempt, reason) }
    }

    /** Hands packets to the handshake until the session is ready, then to the session. */
    private suspend fun routeRfcomm(attempt: Link) {
        for (packet in attempt.incoming) {
            if (link !== attempt) break
            if (attempt.phase == Phase.READY) routeSessionPacket(packet) else attempt.handshake.trySend(packet)
        }
    }

    private suspend fun negotiateWatch(attempt: Link, credentials: WatchAuthCredentials) {
        val channel = object : WatchFrameChannel {
            override suspend fun send(mbbPayload: ByteArray) = writeSocketPayload(attempt, mbbPayload)

            override suspend fun receive(timeoutMs: Long): MbbPacket? =
                withTimeoutOrNull(timeoutMs) { attempt.handshake.receiveCatching() }?.getOrNull()

            override fun updateLinkParams(maxFrameSize: Int, mtuSize: Int) {
                this@BandConnectionManager.maxFrameSize = maxFrameSize
                linkMtuSize = mtuSize
            }
        }
        _connectionState.value = ConnectionState.NEGOTIATING
        val result = guarded("WATCH_HANDSHAKE_ERROR") { WatchBrHandshake(channel, credentials, ::appendDiagnostic).run() }
        if (link !== attempt) return
        if (result !is WatchHandshakeResult.Authenticated) {
            attempt.ready.complete(false)
            return
        }
        result.peerIdentity?.let { identity ->
            val saved = guarded("PEER_IDENTITY_SAVE_ERROR") {
                withContext(Dispatchers.IO) { authStore.savePeerIdentity(attempt.address, identity.authId, identity.authPk) }
            } == true
            if (!saved) appendDiagnostic("PEER_IDENTITY_SAVE_FAILED")
        }
        attempt.phase = Phase.READY
        _session.value = BandSession(++sessionGeneration, attempt.address, attempt.profile)
        _connectionState.value = ConnectionState.READY
        // Packets queued behind the last handshake reply, such as a permission check, belong to the session.
        while (true) {
            val packet = attempt.handshake.tryReceive().getOrNull() ?: break
            routeSessionPacket(packet)
        }
        Log.i(TAG, "LINK_READY profile=${attempt.profile.family} maxFrame=$maxFrameSize")
        appendDiagnostic("LINK_READY profile=${attempt.profile.family} maxFrame=$maxFrameSize")
        attempt.ready.complete(true)
    }

    /** Writes one MBB message as whole Link V2 frames: RFCOMM has no ATT limit to split for. */
    private suspend fun writeSocketPayload(attempt: Link, payload: ByteArray): Boolean {
        val written = writeMutex.withLock {
            val socket = attempt.socket ?: return@withLock false
            if (link !== attempt) return@withLock false
            withContext(NonCancellable + Dispatchers.IO) {
                try {
                    val output = socket.outputStream
                    for (frame in LinkV2Codec.pack(payload, maxFrameSize)) output.write(frame)
                    output.flush()
                    Log.d(TAG, "BAND_TX svc=${payload[0].toInt() and 0xff} cmd=${payload[1].toInt() and 0xff}")
                    true
                } catch (e: IOException) {
                    appendDiagnostic(
                        "RFCOMM_WRITE_FAILED svc=${payload[0].toInt() and 0xff} cmd=${payload[1].toInt() and 0xff} " +
                            "error=${e.message ?: e::class.java.simpleName}"
                    )
                    false
                }
            }
        }
        if (!written && link === attempt) scope.launch { failLink(attempt, "write") }
        return written
    }

    /** Runs one link step for the app-wide scope, where an escaping exception would crash the app. */
    private suspend fun <T> guarded(marker: String, block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        appendDiagnostic("$marker error=$failure")
        null
    }

    override suspend fun request(mbbPayload: ByteArray, timeoutMs: Long): MbbPacket? {
        if (mbbPayload.size < 2 || !ensureConnected()) return null
        return requestInSession(session.value ?: return null, mbbPayload, timeoutMs)
    }

    internal fun transportFor(session: BandSession): BandTransport = object : BandTransport {
        override val incomingPackets = this@BandConnectionManager.incomingPackets
        override suspend fun ensureConnected() = sessionIsCurrent(session)
        override suspend fun request(mbbPayload: ByteArray, timeoutMs: Long) =
            requestInSession(session, mbbPayload, timeoutMs)
        override suspend fun sendNoReply(mbbPayload: ByteArray) = sendInSession(session, mbbPayload)
    }

    private fun sessionIsCurrent(session: BandSession): Boolean {
        if (this.session.value != session) return false
        if (hasPermission()) return true
        scope.launch { if (this@BandConnectionManager.session.value == session) losePermission() }
        return false
    }

    private suspend fun requestInSession(session: BandSession, payload: ByteArray, timeoutMs: Long): MbbPacket? {
        if (payload.size < 2) return null
        return requestMutex.withLock {
            if (!sessionIsCurrent(session)) return@withLock null
            val current = link ?: return@withLock null
            if (current.gatt != null && txChar == null) return@withLock null
            val service = payload[0].toInt() and 0xff
            val command = payload[1].toInt() and 0xff
            val reply = PendingReply(current, (service shl 8) or command, CompletableDeferred())
            pendingReply.set(reply)
            try {
                if (!writePayload(current, payload)) return@withLock null
                withTimeoutOrNull(timeoutMs) { reply.result.await() }.takeIf { sessionIsCurrent(session) }.also {
                    if (!reply.result.isCompleted) Log.w(TAG, "REQ_TIMEOUT svc=$service cmd=$command")
                }
            } finally {
                pendingReply.compareAndSet(reply, null)
            }
        }
    }

    override suspend fun sendNoReply(mbbPayload: ByteArray): Boolean {
        return sendInSession(session.value ?: return false, mbbPayload)
    }

    private suspend fun sendInSession(session: BandSession, payload: ByteArray): Boolean {
        if (payload.size < 2 || !sessionIsCurrent(session)) return false
        val current = link ?: return false
        return writePayload(current, payload)
    }

    /** Routes [payload] over the transport that owns [current]. */
    private suspend fun writePayload(current: Link, payload: ByteArray): Boolean {
        val connection = current.gatt ?: return writeSocketPayload(current, payload)
        val characteristic = txChar ?: return false
        return writePayload(connection, characteristic, payload)
    }

    private suspend fun writePayload(
        connection: BluetoothGatt, characteristic: BluetoothGattCharacteristic, payload: ByteArray
    ): Boolean = writeMutex.withLock {
        if (gatt !== connection || txChar !== characteristic || failedWriteGatt === connection) return@withLock false
        val frames = LinkV2Codec.pack(payload, maxFrameSize)
        val limit = minOf((attMtuSize - 3).coerceAtLeast(20), linkMtuSize.coerceAtLeast(20))
        withContext(NonCancellable) {
            for (chunk in LinkV2Codec.splitAttChunks(frames, limit)) {
                if (gatt !== connection) return@withContext false
                if (!writeChunk(connection, characteristic, chunk)) {
                    failedWriteGatt = connection
                    scope.launch { failLink(connection, "write") }
                    return@withContext false
                }
            }
            Log.d(TAG, "BAND_TX svc=${payload[0].toInt() and 0xff} cmd=${payload[1].toInt() and 0xff}")
            true
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun writeChunk(
        connection: BluetoothGatt, characteristic: BluetoothGattCharacteristic, bytes: ByteArray
    ): Boolean {
        val write = PendingWrite(connection, CompletableDeferred())
        pendingWrite.set(write)
        return try {
            connection.writeCharacteristic(characteristic, bytes, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) ==
                BluetoothStatusCodes.SUCCESS && withTimeoutOrNull(4_000L) {
                    write.result.await() == BluetoothGatt.GATT_SUCCESS
                } == true
        } catch (_: SecurityException) {
            false
        } finally {
            pendingWrite.compareAndSet(write, null)
        }
    }

    @SuppressLint("MissingPermission")
    private fun releaseLink() {
        val old = link
        link = null
        _session.value = null
        gatt = null
        txChar = null
        failedWriteGatt = null
        attMtuSize = 23
        linkMtuSize = 495
        maxFrameSize = 1018
        assembler.reset()
        pendingReply.getAndSet(null)?.result?.complete(null)
        pendingWrite.getAndSet(null)?.result?.complete(BluetoothGatt.GATT_FAILURE)
        if (old != null) {
            runCatching { old.gatt?.disconnect() }
            runCatching { old.gatt?.close() }
            old.router?.cancel()
            old.negotiator?.cancel()
            old.reader?.cancel()
            // Closing the socket is what ends the reader.
            runCatching { old.socket?.close() }
            old.ready.complete(false)
        }
    }

    private fun failLink(connection: BluetoothGatt, reason: String) {
        val current = link?.takeIf { it.gatt === connection } ?: return
        failLink(current, reason)
    }

    private fun failLink(attempt: Link, reason: String) {
        if (link !== attempt) return
        val wasReady = attempt.phase == Phase.READY
        Log.w(TAG, "BAND_LINK_FAILED phase=${attempt.phase} reason=$reason")
        appendDiagnostic("LINK_FAILED phase=${attempt.phase} reason=$reason")
        if (!hasPermission()) {
            losePermission()
            return
        }
        releaseLink()
        _connectionState.value = ConnectionState.DISCONNECTED
        if (wasReady) {
            cancelRound()
            beginRound(BandConnectReason.GATT_LOST)
        }
    }

    private fun readyIfNegotiated(current: Link) {
        val parameters = current.negotiation ?: return
        if (link !== current || current.phase != Phase.NEGOTIATING || !current.sentNegotiation) return
        linkMtuSize = parameters.mtuSize
        maxFrameSize = parameters.maxFrameSize
        current.phase = Phase.READY
        _session.value = BandSession(++sessionGeneration, current.address, current.profile)
        _connectionState.value = ConnectionState.READY
        Log.i(TAG, "LINK_READY proto=${parameters.protocolVersion} attMtu=$attMtuSize maxFrame=$maxFrameSize")
        current.ready.complete(true)
    }

    private fun handleIncomingPacket(packet: MbbPacket) {
        val current = link ?: return
        if (current.phase == Phase.NEGOTIATING &&
            packet.serviceId == SettingProtocol.SVC_SETTING && packet.commandId == SettingProtocol.CMD_LINK_NEGOTIATE
        ) {
            val parameters = if (!packet.isEncrypted &&
                (packet.errorCode < 0 || packet.errorCode == SettingProtocol.STATUS_SUCCESS)
            ) SettingProtocol.parseLinkNegotiate(packet.body) else null
            if (parameters == null) {
                // Release after the assembler has finished handling this notification.
                mainHandler.post { failLink(current, "negotiation-response") }
            } else {
                current.negotiation = parameters
                readyIfNegotiated(current)
            }
            return
        }
        routeSessionPacket(packet)
    }

    /** Delivers one packet of a ready link: to the waiting request, the session listeners and the packet flow. */
    private fun routeSessionPacket(packet: MbbPacket) {
        val current = link ?: return
        if (current.phase != Phase.READY) return
        val session = _session.value ?: return
        val key = (packet.serviceId shl 8) or packet.commandId
        // A watch asks on its own initiative whether the phone grants a capability; no request waits for this.
        if (current.gatt == null && packet.serviceId == SettingProtocol.SVC_SETTING &&
            packet.commandId == WatchAuthProtocol.CMD_PERMISSION_CHECK
        ) {
            answerPermissionCheck(current, packet)
            return
        }
        val reply = pendingReply.get()?.takeIf { it.link === current && it.key == key && !it.result.isCompleted }
        onSessionPacket?.invoke(session, packet, reply != null)
        _incomingPackets.tryEmit(packet)
        reply?.result?.complete(packet)
    }

    private fun answerPermissionCheck(current: Link, packet: MbbPacket) {
        val permission = WatchAuthProtocol.parsePermissionCheck(packet.body)
        appendDiagnostic("PERMISSION_CHECK permission=${permission ?: "unreadable"} len=${packet.body.size}")
        if (permission == null) return
        scope.launch {
            if (link === current && !writePayload(current, WatchAuthProtocol.buildPermissionCheckResponse(permission))) {
                appendDiagnostic("PERMISSION_CHECK_REPLY_FAILED")
            }
        }
    }

    private fun inPhase(connection: BluetoothGatt, phase: Phase, block: (Link) -> Unit) {
        mainHandler.post {
            val current = link?.takeIf { it.gatt === connection && it.phase == phase } ?: return@post
            try {
                block(current)
            } catch (_: SecurityException) {
                failLink(connection, "permission")
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(connection: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS || newState == BluetoothProfile.STATE_DISCONNECTED) {
                mainHandler.post { failLink(connection, "gatt-state-$status") }
            } else if (newState == BluetoothProfile.STATE_CONNECTED) {
                inPhase(connection, Phase.CONNECTING) { current ->
                    current.phase = Phase.DISCOVERING
                    if (!connection.discoverServices()) failLink(connection, "services-start")
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(connection: BluetoothGatt, status: Int) {
            inPhase(connection, Phase.DISCOVERING) { current ->
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    failLink(connection, "services-$status")
                    return@inPhase
                }
                current.phase = Phase.WAITING_MTU
                scope.launch {
                    delay(50)
                    if (link !== current || current.phase != Phase.WAITING_MTU) return@launch
                    try {
                        if (!connection.requestMtu(517)) failLink(connection, "mtu-start")
                    } catch (_: SecurityException) {
                        failLink(connection, "permission")
                    }
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onMtuChanged(connection: BluetoothGatt, mtu: Int, status: Int) {
            inPhase(connection, Phase.WAITING_MTU) { current ->
                if (status != BluetoothGatt.GATT_SUCCESS || mtu !in 23..517) {
                    failLink(connection, "mtu-$status")
                    return@inPhase
                }
                attMtuSize = mtu
                val service = connection.getService(BandProtocol.VENDOR_SERVICE_UUID)
                val rx = service?.getCharacteristic(BandProtocol.VENDOR_RX_UUID)
                val tx = service?.getCharacteristic(BandProtocol.VENDOR_TX_UUID)
                val descriptor = rx?.getDescriptor(BandProtocol.CCCD_UUID)
                if (rx == null || tx == null || descriptor == null) {
                    failLink(connection, "vendor-service")
                    return@inPhase
                }
                if (!connection.setCharacteristicNotification(rx, true)) {
                    failLink(connection, "subscribe-rx")
                    return@inPhase
                }
                txChar = tx
                current.descriptor = descriptor
                current.phase = Phase.ENABLING_RX
                val result = connection.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                if (result != BluetoothStatusCodes.SUCCESS) failLink(connection, "cccd-start-$result")
            }
        }

        override fun onDescriptorWrite(connection: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            inPhase(connection, Phase.ENABLING_RX) { current ->
                if (current.descriptor !== descriptor) return@inPhase
                val characteristic = txChar
                if (status != BluetoothGatt.GATT_SUCCESS || characteristic == null) {
                    failLink(connection, "cccd-$status")
                    return@inPhase
                }
                current.phase = Phase.NEGOTIATING
                _connectionState.value = ConnectionState.NEGOTIATING
                scope.launch {
                    val sent = writePayload(connection, characteristic, SettingProtocol.buildLinkNegotiate())
                    if (link !== current) return@launch
                    if (!sent) failLink(connection, "negotiation-write")
                    else {
                        current.sentNegotiation = true
                        readyIfNegotiated(current)
                    }
                }
            }
        }

        override fun onCharacteristicWrite(
            connection: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int
        ) {
            if (gatt !== connection || txChar !== characteristic) return
            pendingWrite.get()?.takeIf { it.gatt === connection }?.result?.complete(status)
        }

        override fun onCharacteristicChanged(
            connection: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray
        ) {
            if (characteristic.uuid != BandProtocol.VENDOR_RX_UUID) return
            mainHandler.post { if (link?.gatt === connection) assembler.feed(value) }
        }
    }
}
