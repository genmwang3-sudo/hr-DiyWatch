package com.thrall.band

import com.thrall.band.ble.TlvBuilder
import com.thrall.band.ble.TlvCodec
import com.thrall.band.ble.protocol.CommonUploadEngine
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol
import com.thrall.band.ble.protocol.InstallConfirm
import com.thrall.band.ble.protocol.InstalledWatchFace
import com.thrall.band.ble.protocol.StatusReply
import com.thrall.band.ble.protocol.TransferResult
import com.thrall.band.ble.protocol.UploadConsult
import com.thrall.band.ble.protocol.UploadError
import com.thrall.band.ble.protocol.UploadWindow
import com.thrall.band.ble.protocol.WatchFaceDeviceParams
import com.thrall.band.watchface.WatchFaceResolution
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HonorWatchFaceProtocolTest {
    @Test
    fun paramsRequestAsksForTheTagsGadgetbridgeAsks() {
        assertArrayEquals(hex("27 01 01 00 02 00 03 00 04 00 05 00 0E 00 0F 00"), HonorWatchFaceProtocol.buildParamsRequest())
    }

    @Test
    fun parseParamsReadsScreenAndVersions() {
        val params = HonorWatchFaceProtocol.parseParams(tlv {
            putUtf8(0x01, "2.1.0")
            putU16BE(0x02, 410)
            putU16BE(0x03, 502)
            putByte(0x04, 1)
            putByte(0x05, 1)
            putUtf8(0x06, "2.0.0,1.0.0")
            putU32BE(0x7F, 100000L)
        })

        assertEquals(WatchFaceDeviceParams("2.1.0", 410, 502, 1, 1, "2.0.0,1.0.0"), params)
        // Tag 0x02 is the width: 410 × 502 is HNHD07, and QXHD02 names the same screen.
        assertTrue(params!!.matches("HNHD07"))
        assertTrue(params.matches(" qxhd02 "))
        assertFalse(params.matches("HNHD06"))
        assertFalse(params.matches("HWHD07"))
        assertFalse(params.matches("NOPE01"))
    }

    @Test
    fun parseParamsRejectsErrorsAndIncompleteReplies() {
        assertNull(HonorWatchFaceProtocol.parseParams(tlv { putU32BE(0x7F, 140008L) }))
        assertNull(HonorWatchFaceProtocol.parseParams(tlv {
            putUtf8(0x01, "2.1.0")
            putU16BE(0x02, 410)
            putU16BE(0x03, 502)
            putByte(0x04, 1)
        }))
        assertNull(HonorWatchFaceProtocol.parseParams(tlv {
            putUtf8(0x01, "2.1.0")
            putU16BE(0x02, 0)
            putU16BE(0x03, 502)
            putByte(0x04, 1)
            putByte(0x05, 1)
        }))
        assertNull(HonorWatchFaceProtocol.parseParams(hex("01 03 32 2E")))
    }

    @Test
    fun installedListReadsWrappedAndTopLevelEntries() {
        val first = InstalledWatchFace("000000001", "1.0.0", 0x03, 5)
        val second = InstalledWatchFace("000000002", "2.0.0", 0x09, 0)

        val wrapped = HonorWatchFaceProtocol.parseInstalledList(tlv {
            putContainer(0x81) {
                putContainer(0x82) {
                    putUtf8(0x03, first.id)
                    putUtf8(0x04, first.version)
                    putByte(0x05, first.type)
                    putByte(0x07, first.expandedType)
                }
                putContainer(0x82) {
                    putUtf8(0x03, second.id)
                    putUtf8(0x04, second.version)
                    putByte(0x05, second.type)
                }
            }
            putU32BE(0x7F, 100000L)
        })
        val topLevel = HonorWatchFaceProtocol.parseInstalledList(tlv { putContainer(0x82) {
            putUtf8(0x03, second.id)
            putUtf8(0x04, second.version)
            putByte(0x05, second.type)
        } })

        assertEquals(listOf(first, second), wrapped)
        assertEquals(listOf(second), topLevel)
        assertEquals(emptyList<InstalledWatchFace>(), HonorWatchFaceProtocol.parseInstalledList(tlv { putEmpty(0x81) }))

        assertTrue(first.isCurrent)
        assertTrue(first.isFactory)
        assertFalse(first.isEditable)
        assertTrue(second.isCurrent)
        assertFalse(second.isFactory)
        assertTrue(second.isEditable)
    }

    @Test
    fun installedListRejectsAnErrorStatusOrABrokenEntry() {
        assertNull(HonorWatchFaceProtocol.parseInstalledList(tlv { putU32BE(0x7F, 140008L) }))
        assertNull(HonorWatchFaceProtocol.parseInstalledList(tlv { putContainer(0x82) { putUtf8(0x03, "1") } }))
        assertNull(HonorWatchFaceProtocol.parseInstalledList(hex("82 03 03 01 30")))
    }

    @Test
    fun listAndNamesRequestsFollowTheWireFormat() {
        assertArrayEquals(hex("27 02 01 00 06 01 03"), HonorWatchFaceProtocol.buildInstalledListRequest())
        assertArrayEquals(
            hex("27 06 01 01 01 82 1A 83 0B 04 09 30 30 30 30 30 30 30 30 31 83 0B 04 09 30 30 30 30 30 30 30 30 32"),
            HonorWatchFaceProtocol.buildNamesRequest(listOf("000000001", "000000002"))
        )
    }

    @Test
    fun parseNamesKeepsTheNamedFaces() {
        val body = tlv {
            putContainer(0x82) {
                putContainer(0x83) {
                    putUtf8(0x04, "000000001")
                    putUtf8(0x05, "星河")
                }
                putContainer(0x83) { putUtf8(0x04, "000000002") }
                putContainer(0x83) {
                    putUtf8(0x04, "000000003")
                    putUtf8(0x05, "极光")
                }
            }
            putU32BE(0x7F, 100000L)
        }

        assertEquals(mapOf("000000001" to "星河", "000000003" to "极光"), HonorWatchFaceProtocol.parseNames(body))
        assertNull(HonorWatchFaceProtocol.parseNames(tlv { putU32BE(0x7F, 140008L) }))
    }

    @Test
    fun operationRequestsCarryIdVersionAndOperation() {
        val activate = hex("27 03 01 09 30 30 30 30 30 30 30 30 31 02 05 31 2E 30 2E 30 03 01 01")
        val delete = hex("27 03 01 09 30 30 30 30 30 30 30 30 31 02 05 31 2E 30 2E 30 03 01 02")

        assertArrayEquals(activate, HonorWatchFaceProtocol.buildActivate("000000001", "1.0.0"))
        assertArrayEquals(delete, HonorWatchFaceProtocol.buildDelete("000000001", "1.0.0"))
    }

    @Test
    fun installConfirmParsesAndIsAnswered() {
        val confirm = HonorWatchFaceProtocol.parseInstallConfirm(tlv {
            putUtf8(0x01, "000000001")
            putUtf8(0x02, "1.0.0")
            putByte(0x03, 2)
        })

        assertEquals(InstallConfirm("000000001", "1.0.0", 2), confirm)
        assertEquals(
            InstallConfirm("000000001", "1.0.0", null),
            HonorWatchFaceProtocol.parseInstallConfirm(tlv {
                putUtf8(0x01, "000000001")
                putUtf8(0x02, "1.0.0")
            })
        )
        assertNull(HonorWatchFaceProtocol.parseInstallConfirm(tlv { putUtf8(0x02, "1.0.0") }))
        assertArrayEquals(
            hex("27 05 01 09 30 30 30 30 30 30 30 30 31 02 05 31 2E 30 2E 30 7F 04 00 01 86 A0"),
            HonorWatchFaceProtocol.buildInstallConfirmReply(confirm!!)
        )
    }

    @Test
    fun fileInfoRequestNamesTheFileAndItsWatchFace() {
        // 28 02: "id_version" (15 bytes), 3800 bytes, file type 1, the ID, then the version.
        val expected = hex("28 02 01 0F") + "000000042_1.0.0".toByteArray() +
            hex("02 04 00 00 0E D8 03 01 01 05 09") + "000000042".toByteArray() + hex("06 05") + "1.0.0".toByteArray()

        assertArrayEquals(expected, HonorWatchFaceProtocol.buildFileInfoRequest("000000042", "1.0.0", 3800))
    }

    @Test
    fun fileInfoReplyReturnsItsStatus() {
        assertEquals(StatusReply(100000L), HonorWatchFaceProtocol.parseFileInfoReply(hex("7F 04 00 01 86 A0")))
        assertEquals(StatusReply(140008L), HonorWatchFaceProtocol.parseFileInfoReply(hex("01 01 07 7F 04 00 02 22 E8")))
        assertNull(HonorWatchFaceProtocol.parseFileInfoReply(hex("01 01 07")))
    }

    @Test
    fun hashRequestGivesTheFileIdAndTheReplyCarriesTheDigest() {
        assertEquals(7, HonorWatchFaceProtocol.parseHashRequest(tlv { putByte(0x01, 7); putByte(0x02, 3) }))
        assertNull(HonorWatchFaceProtocol.parseHashRequest(tlv { putByte(0x01, 7); putU32BE(0x7F, 140008L) }))
        assertNull(HonorWatchFaceProtocol.parseHashRequest(tlv { putU16BE(0x01, 7) }))

        val digest = ByteArray(32) { it.toByte() }
        assertArrayEquals(hex("28 03 01 01 07 03 20") + digest, HonorWatchFaceProtocol.buildHashReply(7, digest))
    }

    @Test
    fun consultParsesEveryFieldAndDefaultsToEncryptedWithoutTheFlag() {
        fun consult(bitmap: Int = 0, extra: TlvBuilder.() -> Unit = {}) = tlv {
            putByte(0x01, 7)
            putUtf8(0x02, "1.0")
            putU32BE(0x03, 5000L)
            putByte(0x04, bitmap)
            putU16BE(0x05, 424)
            putU32BE(0x06, 2_097_152L)
            putU32BE(0x07, 0L)
            putU32BE(0x08, 0L)
            extra()
        }

        assertEquals(
            UploadConsult(7, "1.0", 5000L, true, 424, 2_097_152L, 0L, 0L, noEncrypt = true),
            HonorWatchFaceProtocol.parseConsult(consult(bitmap = 1) { putByte(0x09, 1) })
        )
        val encrypted = HonorWatchFaceProtocol.parseConsult(consult())!!
        assertFalse(encrypted.noEncrypt)
        assertFalse(encrypted.bitmapEnabled)
        // Later tags win, so an empty 0x05 replaces the unit size with nothing.
        assertNull(HonorWatchFaceProtocol.parseConsult(consult { putEmpty(0x05) }))
        assertNull(HonorWatchFaceProtocol.parseConsult(consult { putU32BE(0x7F, 140008L) }))

        assertArrayEquals(hex("28 04 7F 04 00 01 86 A0 01 01 07 09 01 01"), HonorWatchFaceProtocol.buildConsultAck(7, true))
        assertArrayEquals(hex("28 04 7F 04 00 01 86 A0 01 01 07"), HonorWatchFaceProtocol.buildConsultAck(7, false))
    }

    @Test
    fun windowRequestReadsOffsetLengthAndBitmap() {
        val bitmap = byteArrayOf(0x05)
        assertEquals(
            UploadWindow(512L, 1024L, bitmap),
            HonorWatchFaceProtocol.parseNextWindowRequest(tlv {
                putByte(0x01, 7)
                putU32BE(0x02, 512L)
                putU32BE(0x03, 1024L)
                putBytes(0x04, bitmap)
            })
        )
        assertEquals(
            UploadWindow(0L, 4096L),
            HonorWatchFaceProtocol.parseNextWindowRequest(tlv { putU32BE(0x02, 0L); putU32BE(0x03, 4096L) })
        )
        // An empty bitmap would otherwise mean "every block is already there".
        assertNull(
            HonorWatchFaceProtocol.parseNextWindowRequest(tlv {
                putU32BE(0x02, 0L)
                putU32BE(0x03, 10L)
                putEmpty(0x04)
            })!!.bitmap
        )
        assertNull(HonorWatchFaceProtocol.parseNextWindowRequest(tlv { putU32BE(0x02, 0L) }))
    }

    @Test
    fun dataPacketsSplitAWindowIntoUnitBlocks() {
        val data = ByteArray(600) { (it * 7).toByte() }

        val packets = HonorWatchFaceProtocol.buildDataPackets(3, data, 40, 600, 256)

        assertEquals(3, packets.size)
        assertArrayEquals(hex("28 06 03 00 00 00 00 28") + data.copyOfRange(40, 296), packets[0])
        assertArrayEquals(hex("28 06 03 01 00 00 01 28") + data.copyOfRange(296, 552), packets[1])
        assertArrayEquals(hex("28 06 03 02 00 00 02 28") + data.copyOfRange(552, 600), packets[2])
        assertTrue(HonorWatchFaceProtocol.buildDataPackets(3, data, 600, 100, 256).isEmpty())
        assertTrue(HonorWatchFaceProtocol.buildDataPackets(3, data, 0, 0, 256).isEmpty())
    }

    @Test
    fun dataPacketsSkipTheBlocksTheBitmapMarksAsReceived() {
        val data = ByteArray(1024)

        val retransmit = HonorWatchFaceProtocol.buildDataPackets(1, data, 256, 2048, 128, byteArrayOf(0x55))

        assertEquals(listOf(384L, 640L, 896L), retransmit.map { TlvCodec.readUnsignedBE(it, 4, 4) })
        assertEquals(listOf(1, 3, 5), retransmit.map { it[3].toInt() and 0xFF })

        // Blocks past the bitmap's reach are sent like those of a window without one.
        val shortBitmap = HonorWatchFaceProtocol.buildDataPackets(1, data, 0, 2048, 128, byteArrayOf(0x01))
        assertEquals(listOf(128L, 256L, 384L, 512L, 640L, 768L, 896L), shortBitmap.map { TlvCodec.readUnsignedBE(it, 4, 4) })
    }

    @Test
    fun dataPacketsMatchTheBandUploadEngine() {
        val random = Random(2026)
        repeat(40) {
            val data = ByteArray(random.nextInt(1, 5000)).also(random::nextBytes)
            val offset = random.nextInt(0, data.size)
            val length = random.nextInt(0, 6000)
            val unitSize = random.nextInt(1, 600)
            val bitmap = if (random.nextBoolean()) ByteArray(random.nextInt(0, 3)).also(random::nextBytes) else null

            val expected = CommonUploadEngine.buildWindowPackets(9, data, offset.toLong(), length.toLong(), unitSize, bitmap)

            assertEquals(
                expected.map { it.toList() },
                HonorWatchFaceProtocol.buildDataPackets(9, data, offset, length, unitSize, bitmap).map { it.toList() }
            )
        }
    }

    @Test
    fun uploadResultAndErrorCarryTheirStatuses() {
        assertEquals(TransferResult(1), HonorWatchFaceProtocol.parseUploadResult(tlv { putByte(0x01, 7); putByte(0x02, 1) }))
        assertNull(HonorWatchFaceProtocol.parseUploadResult(tlv { putByte(0x02, 1); putU32BE(0x7F, 140008L) }))
        assertArrayEquals(hex("28 07 7F 04 00 01 86 A0 01 01 07"), HonorWatchFaceProtocol.buildUploadResultAck(7))

        assertEquals(
            UploadError(7, 140009L),
            HonorWatchFaceProtocol.parseUploadError(hex("01 01 07 7F 04 00 02 22 E9"))
        )
        assertNull(HonorWatchFaceProtocol.parseUploadError(hex("01 01 07")))
    }

    @Test
    fun cancelUploadNamesTheFileAndItsId() {
        val expected = hex("28 09 01 01 07 02 0F") + "000000042_1.0.0".toByteArray()

        assertArrayEquals(expected, HonorWatchFaceProtocol.buildCancelUpload(7, "000000042_1.0.0"))
    }

    @Test
    fun describeStatusNamesTheKnownCodes() {
        assertEquals("成功", HonorWatchFaceProtocol.describeStatus(100000L))
        assertEquals("表盘数量已达上限", HonorWatchFaceProtocol.describeStatus(140004L))
        assertEquals("表盘已存在", HonorWatchFaceProtocol.describeStatus(140008L))
        assertEquals("存储空间不足", HonorWatchFaceProtocol.describeStatus(140009L))
        assertEquals("操作失败（代码 123001）", HonorWatchFaceProtocol.describeStatus(123001L))
    }

    private fun tlv(block: TlvBuilder.() -> Unit): ByteArray = TlvBuilder().apply(block).toByteArray()

    private fun hex(value: String): ByteArray = value.split(' ').map { it.toInt(16).toByte() }.toByteArray()
}
