package com.thrall.band.ble.protocol

import com.thrall.band.ble.BandTransport
import com.thrall.band.ble.MbbPacket
import com.thrall.band.ble.TlvCodec
import com.thrall.band.ble.TlvCursor
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol.CMD_CONSULT
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol.CMD_FILE_INFO
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol.CMD_HASH
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol.CMD_INSTALL_CONFIRM
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol.CMD_RESULT
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol.CMD_UPLOAD_ERROR
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol.CMD_WINDOW
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol.SVC_FILE_UPLOAD
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol.SVC_WATCHFACE
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol.STATUS_SUCCESS
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol.TRANSFER_STATUS_OK
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import java.util.Locale
import kotlin.random.Random

data class InstalledWatchFaceWithName(val face: InstalledWatchFace, val displayName: String?)

sealed interface WatchFacePackageUploadState {
    data object Idle : WatchFacePackageUploadState
    data object Declaring : WatchFacePackageUploadState
    data class Uploading(val sentBytes: Long, val totalBytes: Long, val windowCount: Int) : WatchFacePackageUploadState
    data object Confirming : WatchFacePackageUploadState
    data class Completed(val watchFaceId: String, val activated: Boolean) : WatchFacePackageUploadState
    data class Failed(val reason: String) : WatchFacePackageUploadState
}

data class WatchFacePackageDeployResult(
    val ok: Boolean,
    val watchFaceId: String,
    val version: String,
    val activated: Boolean = false,
    val errorReason: String? = null
)

/** A watch face ID as the official apps name them: nine random digits. */
fun generateWatchFaceId(): String = String.format(Locale.ROOT, "%09d", Random.nextInt(1_000_000_000))

/**
 * Pushes watch face packages to a watch over the 0x28 file upload, then follows its 0x27 reports:
 * the phone declares the file, the watch asks for the hash, the transfer parameters and windows
 * of data, and finally reports the installation, which the phone acknowledges.
 */
class HonorWatchFaceDeployer(
    private val transport: BandTransport,
    private val log: (String) -> Unit = {},
    private val randomIdProvider: () -> String = ::generateWatchFaceId,
    private val confirmTimeoutMs: Long = 8_000L,
    private val eventTimeoutMs: Long = 20_000L
) {
    companion object {
        private const val DEFAULT_VERSION = "1.0.0"
        private const val DEFAULT_UNIT_SIZE = 256
        // Above this the consult's interval is not a pacing hint in milliseconds.
        private const val MAX_INTERVAL_MS = 50L
        private const val CANCEL_TIMEOUT_MS = 2_000L
        private const val DATA_HEADER_BYTES = 8
        private const val REPORT_TYPE_APPLY = 2
    }

    private val uploadMutex = Mutex()
    private val _uploadState = MutableStateFlow<WatchFacePackageUploadState>(WatchFacePackageUploadState.Idle)
    /** Progress of the latest [deploy]; it stays on the result until the next one. */
    val uploadState: StateFlow<WatchFacePackageUploadState> = _uploadState.asStateFlow()

    suspend fun queryParams(): WatchFaceDeviceParams? {
        val reply = transport.request(HonorWatchFaceProtocol.buildParamsRequest())
        val params = reply.takeIf { it.isSuccessful() }?.let { HonorWatchFaceProtocol.parseParams(it.body) }
        log("WATCHFACE_PARAMS ok=${params != null} status=${reply?.errorCode ?: -1}" + (params?.let {
            " ${it.width}x${it.height} maxVersion=${it.maxVersion} fileType=${it.supportFileType} " +
                "sort=${it.sort} otherVersions=${it.otherVersions}"
        } ?: ""))
        return params
    }

    suspend fun listInstalled(): List<InstalledWatchFaceWithName> {
        val reply = transport.request(HonorWatchFaceProtocol.buildInstalledListRequest())
        val faces = reply.takeIf { it.isSuccessful() }?.let { HonorWatchFaceProtocol.parseInstalledList(it.body) }
        if (faces == null) {
            log("WATCHFACE_LIST ok=false status=${reply?.errorCode ?: -1} len=${reply?.body?.size ?: 0}")
            return emptyList()
        }
        val names = if (faces.isEmpty()) emptyMap() else namesOf(faces.map { it.id })
        log("WATCHFACE_LIST_OK count=${faces.size} named=${faces.count { it.id in names }}")
        return faces.map { InstalledWatchFaceWithName(it, names[it.id]) }
    }

    suspend fun activate(id: String, version: String): Boolean =
        operate("WATCHFACE_ACTIVATE", HonorWatchFaceProtocol.buildActivate(id, version), id, version)

    suspend fun delete(id: String, version: String): Boolean =
        operate("WATCHFACE_DELETE", HonorWatchFaceProtocol.buildDelete(id, version), id, version)

    /**
     * Uploads [watchFaceBin] as a new face with a random ID. [activateAfterInstall] applies it
     * once the watch reports the installation; a report of type 2 is applied regardless.
     */
    suspend fun deploy(
        watchFaceBin: ByteArray,
        watchFaceVersion: String = "1.0.0",
        activateAfterInstall: Boolean = true
    ): WatchFacePackageDeployResult = uploadMutex.withLock {
        val id = randomIdProvider()
        val version = cleanVersion(watchFaceVersion)
        fun failed(reason: String): WatchFacePackageDeployResult {
            _uploadState.value = WatchFacePackageUploadState.Failed(reason)
            log("WATCHFACE_PACKAGE_DEPLOY_FAILED id=$id reason=$reason")
            return WatchFacePackageDeployResult(false, id, version, errorReason = reason)
        }
        if (watchFaceBin.isEmpty()) return@withLock failed("表盘文件为空")
        if (!transport.ensureConnected()) return@withLock failed("设备未连接")

        val transfer = Transfer(id, version, watchFaceBin)
        try {
            coroutineScope {
                val collector = launch(start = CoroutineStart.UNDISPATCHED) { transfer.collectRequests() }
                try {
                    transfer.declare()
                    transfer.sendData()
                    val activated = transfer.confirm(activateAfterInstall)
                    _uploadState.value = WatchFacePackageUploadState.Completed(id, activated)
                    log("WATCHFACE_PACKAGE_DEPLOY_OK id=$id version=$version bytes=${watchFaceBin.size} activated=$activated")
                    WatchFacePackageDeployResult(true, id, version, activated)
                } finally {
                    collector.cancel()
                }
            }
        } catch (aborted: TransferAborted) {
            failed(aborted.reason)
        } catch (cancelled: CancellationException) {
            failed("上传已取消")
            throw cancelled
        } catch (failure: Exception) {
            failed("上传中断：${failure.message ?: failure.javaClass.simpleName}")
        } finally {
            transfer.cancelIfIncomplete()
        }
    }

    /** Names are a nicety: a watch that cannot answer 27 06 still gets its list shown. */
    private suspend fun namesOf(ids: List<String>): Map<String, String> {
        val reply = transport.request(HonorWatchFaceProtocol.buildNamesRequest(ids))
        val names = reply.takeIf { it.isSuccessful() }?.let { HonorWatchFaceProtocol.parseNames(it.body) }
        if (names == null) log("WATCHFACE_NAMES ok=false status=${reply?.errorCode ?: -1}")
        return names.orEmpty()
    }

    private suspend fun operate(marker: String, request: ByteArray, id: String, version: String): Boolean {
        val reply = transport.request(request)
        val ok = reply.isSuccessful()
        log("$marker id=$id version=$version ok=$ok status=${reply?.errorCode ?: -1}")
        return ok
    }

    /** Versions travel inside "id_version" names, so a blank one or an underscore would break the pairing. */
    private fun cleanVersion(version: String): String =
        version.trim().takeIf { it.isNotEmpty() && '_' !in it } ?: DEFAULT_VERSION

    private fun abort(reason: String): Nothing = throw TransferAborted(reason)

    /** The 28 02 reply names the file on the band with 0x04; a watch that omits it names it in its first request. */
    private fun fileIdOf(body: ByteArray): Int {
        val cursor = TlvCursor(body)
        while (cursor.next()) {
            if (cursor.tag == 0x04 && cursor.len == 1) return cursor.asInt()
        }
        return -1
    }

    private fun MbbPacket?.isSuccessful(): Boolean =
        this != null && !isEncrypted && (errorCode < 0 || errorCode == STATUS_SUCCESS)

    private class TransferAborted(val reason: String) : Exception(reason)

    /** State of one [deploy], from the declaration up to the watch's installation report. */
    private inner class Transfer(val id: String, val version: String, val bin: ByteArray) {
        private val fileName = "${id}_$version"
        private val events = Channel<MbbPacket>(Channel.UNLIMITED)
        private var fileId = -1
        private var windowCount = 0
        private var pendingConfirm: InstallConfirm? = null
        private var transferComplete = false

        suspend fun collectRequests() {
            transport.incomingPackets.collect { packet ->
                val tracked = !packet.isEncrypted && (
                    (packet.serviceId == SVC_FILE_UPLOAD && packet.commandId in CMD_FILE_INFO..CMD_UPLOAD_ERROR) ||
                        (packet.serviceId == SVC_WATCHFACE && packet.commandId == CMD_INSTALL_CONFIRM)
                    )
                if (tracked) events.trySend(packet)
            }
        }

        suspend fun declare() {
            _uploadState.value = WatchFacePackageUploadState.Declaring
            log("WATCHFACE_PACKAGE_DECLARE id=$id version=$version bytes=${bin.size}")
            val reply = transport.request(HonorWatchFaceProtocol.buildFileInfoRequest(id, version, bin.size))
            if (reply == null || reply.isEncrypted || reply.serviceId != SVC_FILE_UPLOAD || reply.commandId != CMD_FILE_INFO) {
                abort("设备未确认文件声明")
            }
            val info = HonorWatchFaceProtocol.parseFileInfoReply(reply.body) ?: abort("设备未确认文件声明")
            if (info.status != STATUS_SUCCESS) abort(HonorWatchFaceProtocol.describeStatus(info.status))
            fileId = fileIdOf(reply.body)
        }

        suspend fun sendData() {
            val total = bin.size.toLong()
            var unitSize = DEFAULT_UNIT_SIZE
            var intervalMs = 0L
            var sentBytes = 0L
            _uploadState.value = WatchFacePackageUploadState.Uploading(0, total, 0)
            while (!transferComplete) {
                val packet = withTimeoutOrNull(eventTimeoutMs) { events.receiveCatching().getOrNull() }
                    ?: abort("等待设备请求数据超时")
                if (packet.serviceId == SVC_WATCHFACE) {
                    // A report that lands mid-transfer is answered once the transfer has ended.
                    pendingConfirm = HonorWatchFaceProtocol.parseInstallConfirm(packet.body) ?: pendingConfirm
                    continue
                }
                val status = HonorWatchFaceProtocol.statusOf(packet.body)
                if (packet.commandId == CMD_UPLOAD_ERROR || (status >= 0 && status != STATUS_SUCCESS)) {
                    abort(if (status >= 0) HonorWatchFaceProtocol.describeStatus(status) else "设备中止了上传")
                }
                when (packet.commandId) {
                    CMD_HASH -> {
                        fileId = HonorWatchFaceProtocol.parseHashRequest(packet.body) ?: abort("设备的校验请求无法解析")
                        val digest = withContext(Dispatchers.Default) { MessageDigest.getInstance("SHA-256").digest(bin) }
                        send(HonorWatchFaceProtocol.buildHashReply(fileId, digest))
                        log("WATCHFACE_PACKAGE_HASH fileId=$fileId")
                    }
                    CMD_CONSULT -> {
                        val consult = HonorWatchFaceProtocol.parseConsult(packet.body) ?: abort("设备的上传参数无法解析")
                        fileId = consult.fileId
                        unitSize = consult.unitSize
                        intervalMs = consult.interval
                        log(
                            "WATCHFACE_PACKAGE_CONSULT fileId=$fileId unitSize=${consult.unitSize} " +
                                "maxApply=${consult.maxApplyDataSize} noEncrypt=${consult.noEncrypt} " +
                                "bitmap=${consult.bitmapEnabled} interval=${consult.interval}"
                        )
                        send(HonorWatchFaceProtocol.buildConsultAck(fileId, consult.noEncrypt))
                    }
                    CMD_WINDOW -> {
                        val window = HonorWatchFaceProtocol.parseNextWindowRequest(packet.body)
                            ?: abort("设备请求了无效的数据窗口")
                        sentBytes = sendWindow(window, unitSize, intervalMs, sentBytes, total)
                    }
                    CMD_RESULT -> finish(packet.body)
                }
            }
        }

        /** Sends one window and returns how far the upload has reached. */
        private suspend fun sendWindow(
            window: UploadWindow,
            unitSize: Int,
            intervalMs: Long,
            sentBytes: Long,
            total: Long
        ): Long {
            if (window.receivedBytes !in 0..total) abort("设备请求了无效的数据窗口")
            val offset = window.receivedBytes.toInt()
            val requested = window.requestedBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            val packets = withContext(Dispatchers.Default) {
                HonorWatchFaceProtocol.buildDataPackets(fileId, bin, offset, requested, unitSize, window.bitmap)
            }
            log(
                "WATCHFACE_PACKAGE_WINDOW fileId=$fileId offset=$offset requested=${window.requestedBytes} " +
                    "bitmap=${window.bitmap?.size ?: 0} packets=${packets.size}"
            )
            for (index in packets.indices) {
                if (index > 0 && intervalMs in 1..MAX_INTERVAL_MS) delay(intervalMs)
                send(packets[index])
            }
            val last = packets.lastOrNull()
            val reached = if (last == null) sentBytes else {
                maxOf(sentBytes, TlvCodec.readUnsignedBE(last, 4, 4) + last.size - DATA_HEADER_BYTES)
            }
            val clamped = minOf(reached, total)
            _uploadState.value = WatchFacePackageUploadState.Uploading(clamped, total, ++windowCount)
            return clamped
        }

        private suspend fun finish(body: ByteArray) {
            val result = HonorWatchFaceProtocol.parseUploadResult(body) ?: abort("设备的传输结果无法解析")
            send(HonorWatchFaceProtocol.buildUploadResultAck(fileId))
            log("WATCHFACE_PACKAGE_RESULT fileId=$fileId status=${result.status}")
            if (result.status != TRANSFER_STATUS_OK) abort("设备报告传输失败（状态 ${result.status}）")
            transferComplete = true
        }

        /** Acknowledges the watch's 27 05 report and applies the face; returns whether it was applied. */
        suspend fun confirm(activateAfterInstall: Boolean): Boolean {
            _uploadState.value = WatchFacePackageUploadState.Confirming
            val report = pendingConfirm ?: awaitConfirm() ?: run {
                // The transfer itself succeeded, so the face is worth applying even without the report.
                log("INSTALL_CONFIRM_TIMEOUT_FALLBACK id=$id version=$version")
                if (!activateAfterInstall) return false
                val applied = activate(id, version)
                log("WATCHFACE_PACKAGE_ACTIVATE_FALLBACK id=$id ok=$applied")
                return applied
            }
            send(HonorWatchFaceProtocol.buildInstallConfirmReply(report))
            log("WATCHFACE_PACKAGE_CONFIRM id=${report.id} version=${report.version} reportType=${report.reportType}")
            val apply = (activateAfterInstall && report.id == id) || report.reportType == REPORT_TYPE_APPLY
            return apply && activate(report.id, report.version)
        }

        private suspend fun awaitConfirm(): InstallConfirm? = withTimeoutOrNull(confirmTimeoutMs) {
            var report: InstallConfirm? = null
            while (report == null) {
                val packet = events.receiveCatching().getOrNull() ?: return@withTimeoutOrNull null
                if (packet.serviceId == SVC_WATCHFACE) {
                    report = HonorWatchFaceProtocol.parseInstallConfirm(packet.body)
                }
            }
            report
        }

        private suspend fun send(packet: ByteArray) {
            if (!transport.sendNoReply(packet)) abort("向设备发送数据失败")
        }

        /** Tells the watch to drop a transfer that did not end with its 28 07 success. */
        suspend fun cancelIfIncomplete() {
            events.cancel()
            if (fileId < 0 || transferComplete) return
            withContext(NonCancellable) {
                log("WATCHFACE_PACKAGE_CANCEL fileId=$fileId")
                try {
                    withTimeoutOrNull(CANCEL_TIMEOUT_MS) {
                        transport.sendNoReply(HonorWatchFaceProtocol.buildCancelUpload(fileId, fileName))
                    }
                } catch (_: Exception) {
                    // The original failure or cancellation is what the caller must see.
                }
            }
        }
    }
}
