package com.thrall.band.ble.protocol

import com.thrall.band.ble.TlvCodec
import com.thrall.band.ble.TlvCursor
import com.thrall.band.watchface.HonorWatchFacePackage
import com.thrall.band.watchface.WatchFaceResolution

/** Screen parameters of 27 01. Tag 0x02 is the width and 0x03 the height, as Gadgetbridge reads them. */
data class WatchFaceDeviceParams(
    val maxVersion: String,
    val width: Int,
    val height: Int,
    val supportFileType: Int,
    val sort: Int,
    val otherVersions: String
) {
    fun matches(screenCode: String): Boolean =
        HonorWatchFacePackage.resolutionOf(screenCode) == WatchFaceResolution(width, height)
}

// type bits: 0 current, 1 factory, 3 editable, 4 video, 5 album, 6 trial, 7 kaleidoscope.
data class InstalledWatchFace(
    val id: String,
    val version: String,
    val type: Int,
    val expandedType: Int
) {
    val isCurrent: Boolean get() = (type and 0x01) != 0
    val isFactory: Boolean get() = (type and 0x02) != 0
    val isEditable: Boolean get() = (type and 0x08) != 0
    val isVideo: Boolean get() = (type and 0x10) != 0
    val isAlbum: Boolean get() = (type and 0x20) != 0
    val isTrial: Boolean get() = (type and 0x40) != 0
    val isKaleidoscope: Boolean get() = (type and 0x80) != 0
}

/** The watch's 27 05 report for an installed face; [reportType] 2 asks the phone to apply it. */
data class InstallConfirm(val id: String, val version: String, val reportType: Int?)

data class StatusReply(val status: Long)

/** Parameters of the 28 04 consult, which the phone acknowledges before the watch asks for data. */
data class UploadConsult(
    val fileId: Int,
    val protocolVersion: String,
    val appWaitTime: Long,
    val bitmapEnabled: Boolean,
    val unitSize: Int,
    val maxApplyDataSize: Long,
    val interval: Long,
    val receivedFileSize: Long,
    val noEncrypt: Boolean
)

/** One 28 05 request: the watch holds [receivedBytes] and asks for [requestedBytes] from there. */
data class UploadWindow(val receivedBytes: Long, val requestedBytes: Long, val bitmap: ByteArray? = null) {
    // Arrays compare by reference, which would make equal windows look different.
    override fun equals(other: Any?): Boolean = other is UploadWindow &&
        receivedBytes == other.receivedBytes && requestedBytes == other.requestedBytes && bitmap.contentEquals(other.bitmap)

    override fun hashCode(): Int = 31 * (31 * receivedBytes.hashCode() + requestedBytes.hashCode()) + bitmap.contentHashCode()
}

data class TransferResult(val status: Int)

data class UploadError(val fileId: Int, val code: Long)

/**
 * Watch half of the Huawei/Honor watch face protocol (service 0x27 and file upload 0x28), as
 * Gadgetbridge speaks it. Parsers return null on malformed TLV or a missing required field, and
 * on a 7F status other than 100000 unless that status is the result; read it with [statusOf].
 */
object HonorWatchFaceProtocol {
    const val SVC_WATCHFACE = 0x27
    const val SVC_FILE_UPLOAD = 0x28
    const val STATUS_SUCCESS = SettingProtocol.STATUS_SUCCESS
    const val TRANSFER_STATUS_OK = 1
    const val SOURCE_OVERSEAS = 3
    const val OPERATION_ACTIVATE = 1
    const val OPERATION_DELETE = 2

    const val CMD_PARAMS = 0x01
    const val CMD_INSTALLED_LIST = 0x02
    const val CMD_OPERATION = 0x03
    const val CMD_INSTALL_CONFIRM = 0x05
    const val CMD_NAMES = 0x06
    const val CMD_FILE_INFO = 0x02
    const val CMD_HASH = 0x03
    const val CMD_CONSULT = 0x04
    const val CMD_WINDOW = 0x05
    const val CMD_DATA = 0x06
    const val CMD_RESULT = 0x07
    const val CMD_UPLOAD_ERROR = 0x08
    const val CMD_CANCEL = 0x09

    private const val FILE_TYPE_WATCHFACE = 1

    fun buildParamsRequest(): ByteArray = TlvCodec.buildMessage(SVC_WATCHFACE, CMD_PARAMS) {
        for (tag in intArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x0E, 0x0F)) putEmpty(tag)
    }

    fun parseParams(body: ByteArray): WatchFaceDeviceParams? {
        if (rejects(body)) return null
        var maxVersion: String? = null
        var width = -1L
        var height = -1L
        var supportFileType = -1
        var sort = -1
        var otherVersions = ""
        val valid = readFields(body) { field ->
            when (field.tag) {
                0x01 -> maxVersion = field.asUtf8()
                0x02 -> width = field.uint()
                0x03 -> height = field.uint()
                0x04 -> supportFileType = field.byte()
                0x05 -> sort = field.byte()
                0x06 -> otherVersions = field.asUtf8()
            }
        }
        val version = maxVersion
        return if (valid && version != null && width > 0 && height > 0 && supportFileType >= 0 && sort >= 0) {
            WatchFaceDeviceParams(version, width.toInt(), height.toInt(), supportFileType, sort, otherVersions)
        } else null
    }

    fun buildInstalledListRequest(source: Int = SOURCE_OVERSEAS): ByteArray =
        TlvCodec.buildMessage(SVC_WATCHFACE, CMD_INSTALLED_LIST) {
            putEmpty(0x01)
            putByte(0x06, source)
        }

    fun parseInstalledList(body: ByteArray): List<InstalledWatchFace>? {
        if (rejects(body)) return null
        val faces = ArrayList<InstalledWatchFace>()
        val valid = readEntries(body) { entry ->
            var id: String? = null
            var version: String? = null
            var type = -1
            var expandedType = 0
            val complete = entry.readChildren { field ->
                when (field.tag) {
                    0x03 -> id = field.asUtf8()
                    0x04 -> version = field.asUtf8()
                    0x05 -> type = field.byte()
                    0x07 -> if (field.len == 1) expandedType = field.asInt()
                }
            } && id != null && version != null && type >= 0
            if (complete) faces.add(InstalledWatchFace(id!!, version!!, type, expandedType))
            complete
        }
        return if (valid) faces else null
    }

    fun buildNamesRequest(ids: List<String>): ByteArray =
        TlvCodec.buildMessage(SVC_WATCHFACE, CMD_NAMES) {
            putByte(0x01, 0x01)
            putContainer(0x82) {
                for (id in ids) putContainer(0x83) { putUtf8(0x04, id) }
            }
        }

    fun parseNames(body: ByteArray): Map<String, String>? {
        if (rejects(body)) return null
        val names = HashMap<String, String>()
        val valid = readEntries(body) { list ->
            val items = list.children()
            while (items.next()) {
                if (items.tag != 0x83) continue
                var id: String? = null
                var name: String? = null
                val complete = items.readChildren { field ->
                    when (field.tag) {
                        0x04 -> id = field.asUtf8()
                        0x05 -> name = field.asUtf8()
                    }
                }
                // A face the watch left nameless must not hide the names of the others.
                if (complete && id != null && name != null) names[id!!] = name!!
            }
            items.valid
        }
        return if (valid) names else null
    }

    fun buildActivate(id: String, version: String): ByteArray = buildOperation(id, version, OPERATION_ACTIVATE)

    fun buildDelete(id: String, version: String): ByteArray = buildOperation(id, version, OPERATION_DELETE)

    private fun buildOperation(id: String, version: String, operation: Int): ByteArray =
        TlvCodec.buildMessage(SVC_WATCHFACE, CMD_OPERATION) {
            putUtf8(0x01, id)
            putUtf8(0x02, version)
            putByte(0x03, operation)
        }

    fun parseInstallConfirm(body: ByteArray): InstallConfirm? {
        if (rejects(body)) return null
        var id: String? = null
        var version: String? = null
        var reportType: Int? = null
        val valid = readFields(body) { field ->
            when (field.tag) {
                0x01 -> id = field.asUtf8()
                0x02 -> version = field.asUtf8()
                0x03 -> reportType = field.uint().toInt().takeIf { it >= 0 }
            }
        }
        return if (valid) InstallConfirm(id ?: return null, version ?: return null, reportType) else null
    }

    fun buildInstallConfirmReply(confirm: InstallConfirm): ByteArray =
        TlvCodec.buildMessage(SVC_WATCHFACE, CMD_INSTALL_CONFIRM) {
            putUtf8(0x01, confirm.id)
            putUtf8(0x02, confirm.version)
            putU32BE(0x7F, STATUS_SUCCESS)
        }

    fun buildFileInfoRequest(id: String, version: String, fileSize: Int): ByteArray =
        TlvCodec.buildMessage(SVC_FILE_UPLOAD, CMD_FILE_INFO) {
            putUtf8(0x01, "${id}_$version")
            putU32BE(0x02, fileSize.toLong())
            putByte(0x03, FILE_TYPE_WATCHFACE)
            putUtf8(0x05, id)
            putUtf8(0x06, version)
        }

    fun parseFileInfoReply(body: ByteArray): StatusReply? {
        var status = -1L
        val valid = readFields(body) { field -> if (field.tag == 0x7F) status = field.uint(8) }
        return if (valid && status >= 0) StatusReply(status) else null
    }

    fun parseHashRequest(body: ByteArray): Int? {
        if (rejects(body)) return null
        var fileId = -1
        val valid = readFields(body) { field -> if (field.tag == 0x01) fileId = field.byte() }
        return if (valid && fileId >= 0) fileId else null
    }

    fun buildHashReply(fileId: Int, sha256: ByteArray): ByteArray =
        TlvCodec.buildMessage(SVC_FILE_UPLOAD, CMD_HASH) {
            putByte(0x01, fileId)
            putBytes(0x03, sha256)
        }

    fun parseConsult(body: ByteArray): UploadConsult? {
        if (rejects(body)) return null
        var fileId = -1
        var protocolVersion: String? = null
        var appWaitTime = -1L
        var bitmapEnabled = -1
        var unitSize = -1L
        var maxApplyDataSize = -1L
        var interval = -1L
        var receivedFileSize = -1L
        var noEncrypt = false
        val valid = readFields(body) { field ->
            when (field.tag) {
                0x01 -> fileId = field.byte()
                0x02 -> protocolVersion = field.asUtf8()
                0x03 -> appWaitTime = field.uint()
                0x04 -> bitmapEnabled = field.byte()
                0x05 -> unitSize = field.uint()
                0x06 -> maxApplyDataSize = field.uint()
                0x07 -> interval = field.uint()
                0x08 -> receivedFileSize = field.uint()
                0x09 -> noEncrypt = field.byte() == 1
            }
        }
        val version = protocolVersion
        return if (valid && fileId >= 0 && version != null && appWaitTime >= 0 && bitmapEnabled >= 0 &&
            unitSize > 0 && maxApplyDataSize >= 0 && interval >= 0 && receivedFileSize >= 0
        ) {
            UploadConsult(
                fileId, version, appWaitTime, bitmapEnabled == 1, unitSize.toInt(),
                maxApplyDataSize, interval, receivedFileSize, noEncrypt
            )
        } else null
    }

    fun buildConsultAck(fileId: Int, noEncrypt: Boolean): ByteArray =
        TlvCodec.buildMessage(SVC_FILE_UPLOAD, CMD_CONSULT) {
            putU32BE(0x7F, STATUS_SUCCESS)
            putByte(0x01, fileId)
            if (noEncrypt) putByte(0x09, 0x01)
        }

    fun parseNextWindowRequest(body: ByteArray): UploadWindow? {
        if (rejects(body)) return null
        var received = -1L
        var requested = -1L
        var bitmap: ByteArray? = null
        val valid = readFields(body) { field ->
            when (field.tag) {
                0x02 -> received = field.uint()
                0x03 -> requested = field.uint()
                // An absent-length bitmap means none; an empty one would skip every block.
                0x04 -> bitmap = field.copyValue().takeIf { it.isNotEmpty() }
            }
        }
        return if (valid && received >= 0 && requested >= 0) UploadWindow(received, requested, bitmap) else null
    }

    /**
     * One window of 28 06 messages: 28 06, fileId, sequence, absolute offset (4 bytes BE), data.
     * Blocks of [unitSize] run from [offset]; a set bit in [bitmap] skips its block, the first bit
     * being the first block of the window. Same packets as [CommonUploadEngine.buildWindowPackets].
     */
    fun buildDataPackets(
        fileId: Int,
        data: ByteArray,
        offset: Int,
        length: Int,
        unitSize: Int,
        bitmap: ByteArray? = null
    ): List<ByteArray> = CommonUploadEngine.buildWindowPackets(fileId, data, offset.toLong(), length.toLong(), unitSize, bitmap)

    fun parseUploadResult(body: ByteArray): TransferResult? {
        if (rejects(body)) return null
        var status = -1
        val valid = readFields(body) { field -> if (field.tag == 0x02) status = field.byte() }
        return if (valid && status >= 0) TransferResult(status) else null
    }

    fun buildUploadResultAck(fileId: Int): ByteArray =
        TlvCodec.buildMessage(SVC_FILE_UPLOAD, CMD_RESULT) {
            putU32BE(0x7F, STATUS_SUCCESS)
            putByte(0x01, fileId)
        }

    fun parseUploadError(body: ByteArray): UploadError? {
        var fileId = -1
        var code = -1L
        val valid = readFields(body) { field ->
            when (field.tag) {
                0x01 -> fileId = field.byte()
                0x7F -> code = field.uint(8)
            }
        }
        return if (valid && fileId >= 0 && code >= 0) UploadError(fileId, code) else null
    }

    fun buildCancelUpload(fileId: Int, fileName: String): ByteArray =
        TlvCodec.buildMessage(SVC_FILE_UPLOAD, CMD_CANCEL) {
            putByte(0x01, fileId)
            putUtf8(0x02, fileName)
        }

    fun statusOf(body: ByteArray): Long = TlvCodec.readStatus7F(body)

    fun describeStatus(code: Long): String = when (code) {
        STATUS_SUCCESS -> "成功"
        140004L -> "表盘数量已达上限"
        140008L -> "表盘已存在"
        140009L -> "存储空间不足"
        else -> "操作失败（代码 $code）"
    }

    private fun rejects(body: ByteArray): Boolean = statusOf(body).let { it >= 0 && it != STATUS_SUCCESS }

    private inline fun readFields(body: ByteArray, read: (TlvCursor) -> Unit): Boolean {
        val cursor = TlvCursor(body)
        while (cursor.next()) read(cursor)
        return cursor.valid
    }

    /**
     * Visits every 0x82 list entry. Devices wrap the list in an 0x81 container, but entries sent
     * at the top level are accepted as well. Returns false once the TLV is invalid or the
     * visitor rejects an entry.
     */
    private inline fun readEntries(body: ByteArray, visit: (TlvCursor) -> Boolean): Boolean {
        val root = TlvCursor(body)
        while (root.next()) {
            if (root.tag == 0x81) {
                val inner = root.children()
                while (inner.next()) {
                    if (inner.tag == 0x82 && !visit(inner)) return false
                }
                if (!inner.valid) return false
            } else if (root.tag == 0x82 && !visit(root)) {
                return false
            }
        }
        return root.valid
    }
}

// -1 marks a field that is absent or has an unexpected width.
private fun TlvCursor.byte(): Int = if (len == 1) asInt() else -1

private fun TlvCursor.uint(maxBytes: Int = 4): Long = if (len in 1..maxBytes) asUInt() else -1L

private inline fun TlvCursor.readChildren(read: (TlvCursor) -> Unit): Boolean {
    val fields = children()
    while (fields.next()) read(fields)
    return fields.valid
}
