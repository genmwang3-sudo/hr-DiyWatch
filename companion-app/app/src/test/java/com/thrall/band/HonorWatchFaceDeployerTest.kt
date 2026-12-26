package com.thrall.band

import com.thrall.band.ble.BandTransport
import com.thrall.band.ble.MbbPacket
import com.thrall.band.ble.TlvBuilder
import com.thrall.band.ble.protocol.HonorWatchFaceDeployer
import com.thrall.band.ble.protocol.HonorWatchFaceProtocol
import com.thrall.band.ble.protocol.InstallConfirm
import com.thrall.band.ble.protocol.InstalledWatchFace
import com.thrall.band.ble.protocol.InstalledWatchFaceWithName
import com.thrall.band.ble.protocol.WatchFaceDeviceParams
import com.thrall.band.ble.protocol.WatchFacePackageDeployResult
import com.thrall.band.ble.protocol.WatchFacePackageUploadState
import com.thrall.band.ble.protocol.generateWatchFaceId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class HonorWatchFaceDeployerTest {
    @Test
    fun deployUploadsWhatTheWatchAsksForAndAppliesTheInstalledFace() = runTest(timeout = 10.seconds) {
        val file = ByteArray(700) { (it * 31).toByte() }
        val transport = ScriptedTransport()
        val logs = mutableListOf<String>()
        val deployer = HonorWatchFaceDeployer(transport, logs::add, randomIdProvider = { ID })
        val states = mutableListOf<WatchFacePackageUploadState>()
        transport.onExchange = { states.add(deployer.uploadState.value) }
        transport.expectRequest(fileInfo("1.2.0", file.size), declared(), hashRequest())
        transport.expectWrite(hashReply(file), consult())
        transport.expectWrite(consultAck, window(0, 700))
        transport.expectWrite(dataPacket(0, 0, file.copyOfRange(0, 256)))
        transport.expectWrite(dataPacket(1, 256, file.copyOfRange(256, 512)))
        transport.expectWrite(dataPacket(2, 512, file.copyOfRange(512, 700)), result(1))
        transport.expectWrite(resultAck, confirm(version = "1.2.0"))
        transport.expectWrite(confirmReply(version = "1.2.0"))
        transport.expectRequest(HonorWatchFaceProtocol.buildActivate(ID, "1.2.0"), packet(0x27, 0x03, SUCCESS))

        val result = deployer.deploy(file, "1.2.0")

        assertEquals(WatchFacePackageDeployResult(true, ID, "1.2.0", activated = true), result)
        assertEquals(WatchFacePackageUploadState.Completed(ID, true), deployer.uploadState.value)
        // States as the deployer held them when each exchange started.
        assertEquals(WatchFacePackageUploadState.Declaring, states[0])
        assertEquals(WatchFacePackageUploadState.Uploading(0, 700, 0), states[3])
        assertEquals(WatchFacePackageUploadState.Uploading(700, 700, 1), states[6])
        assertEquals(WatchFacePackageUploadState.Confirming, states[7])
        assertTrue("WATCHFACE_PACKAGE_DEPLOY_OK id=$ID version=1.2.0 bytes=700 activated=true" in logs)
        assertTrue("WATCHFACE_ACTIVATE id=$ID version=1.2.0 ok=true status=100000" in logs)
        assertTrue(logs.any { it.startsWith("WATCHFACE_PACKAGE_CONSULT fileId=$FILE_ID unitSize=256") })
        transport.assertComplete()
    }

    @Test
    fun deploySendsOnlyTheBlocksTheBitmapMarksAsMissing() = runTest(timeout = 10.seconds) {
        val file = ByteArray(1024)
        val transport = ScriptedTransport()
        val deployer = HonorWatchFaceDeployer(transport, confirmTimeoutMs = 1_000L, randomIdProvider = { ID })
        transport.expectRequest(fileInfo("1.0.0", 1024), declared(), hashRequest())
        transport.expectWrite(hashReply(file), consult(unitSize = 128))
        transport.expectWrite(consultAck, window(0, 1024, byteArrayOf(0x55)))
        transport.expectWrite(dataPacket(1, 128, file.copyOfRange(128, 256)))
        transport.expectWrite(dataPacket(3, 384, file.copyOfRange(384, 512)))
        transport.expectWrite(dataPacket(5, 640, file.copyOfRange(640, 768)))
        transport.expectWrite(dataPacket(7, 896, file.copyOfRange(896, 1024)), result(1))
        transport.expectWrite(resultAck)
        transport.expectRequest(HonorWatchFaceProtocol.buildActivate(ID, "1.0.0"), packet(0x27, 0x03, SUCCESS))

        val result = deployer.deploy(file)

        assertEquals(WatchFacePackageDeployResult(true, ID, "1.0.0", activated = true), result)
        assertEquals(WatchFacePackageUploadState.Completed(ID, true), deployer.uploadState.value)
        transport.assertComplete()
    }

    @Test
    fun progressCountsOnlyWhatWasSent() = runTest(timeout = 10.seconds) {
        val file = ByteArray(1024)
        val transport = ScriptedTransport()
        val deployer = HonorWatchFaceDeployer(transport, confirmTimeoutMs = 1_000L, randomIdProvider = { ID })
        val states = mutableListOf<WatchFacePackageUploadState>()
        transport.onExchange = { states.add(deployer.uploadState.value) }
        transport.expectRequest(fileInfo("1.0.0", 1024), declared(), hashRequest())
        transport.expectWrite(hashReply(file), consult())
        transport.expectWrite(consultAck, window(0, 256))
        transport.expectWrite(dataPacket(0, 0, file.copyOfRange(0, 256)), window(256, 256))
        transport.expectWrite(dataPacket(0, 256, file.copyOfRange(256, 512)), window(512, 512))
        transport.expectWrite(dataPacket(0, 512, file.copyOfRange(512, 768)))
        transport.expectWrite(dataPacket(1, 768, file.copyOfRange(768, 1024)), result(1))
        transport.expectWrite(resultAck)

        val result = deployer.deploy(file, activateAfterInstall = false)

        assertTrue(result.ok)
        assertEquals(WatchFacePackageUploadState.Uploading(0, 1024, 0), states[3])
        assertEquals(WatchFacePackageUploadState.Uploading(256, 1024, 1), states[4])
        assertEquals(WatchFacePackageUploadState.Uploading(512, 1024, 2), states[5])
        assertEquals(WatchFacePackageUploadState.Uploading(1024, 1024, 3), states[7])
        transport.assertComplete()
    }

    @Test
    fun aRefusedDeclarationReportsTheWatchReason() = runTest {
        val refusals = listOf(
            packet(0x28, 0x02, 140004L) to "表盘数量已达上限",
            packet(0x28, 0x02, 140008L) to "表盘已存在",
            packet(0x28, 0x02, 140009L) to "存储空间不足",
            null to "设备未确认文件声明",
            packet(0x28, 0x02) { putByte(0x04, FILE_ID) } to "设备未确认文件声明"
        )
        for ((reply, reason) in refusals) {
            val transport = ScriptedTransport()
            val deployer = HonorWatchFaceDeployer(transport, eventTimeoutMs = 1_000L, randomIdProvider = { ID })
            transport.expectRequest(fileInfo("1.0.0", 300), reply)

            val result = deployer.deploy(ByteArray(300))

            assertEquals(WatchFacePackageDeployResult(false, ID, "1.0.0", errorReason = reason), result)
            assertEquals(WatchFacePackageUploadState.Failed(reason), deployer.uploadState.value)
            // No file ID was ever known, so there is nothing to cancel.
            transport.assertComplete()
        }
    }

    @Test
    fun aWatchThatStopsAskingGetsItsTransferCancelled() = runTest {
        val transport = ScriptedTransport()
        val logs = mutableListOf<String>()
        val deployer = HonorWatchFaceDeployer(transport, logs::add, eventTimeoutMs = 1_000L, randomIdProvider = { ID })
        transport.expectRequest(fileInfo("1.0.0", 300), declared())
        transport.expectWrite(cancel("1.0.0"))

        val result = deployer.deploy(ByteArray(300))

        assertEquals("等待设备请求数据超时", result.errorReason)
        assertEquals(WatchFacePackageUploadState.Failed("等待设备请求数据超时"), deployer.uploadState.value)
        assertEquals(listOf("WATCHFACE_PACKAGE_CANCEL fileId=$FILE_ID"), logs.filter { it.startsWith("WATCHFACE_PACKAGE_CANCEL") })
        transport.assertComplete()
    }

    @Test
    fun aFailingRequestOrResultEndsTheTransferWithItsStatus() = runTest {
        val failures = listOf(
            packet(0x28, 0x08, 140009L) { putByte(0x01, FILE_ID) } to "存储空间不足",
            packet(0x28, 0x04, 140008L) { putByte(0x01, FILE_ID) } to "表盘已存在",
            window(200, 100) to "设备请求了无效的数据窗口"
        )
        for ((event, reason) in failures) {
            val transport = ScriptedTransport()
            transport.expectRequest(fileInfo("1.0.0", 100), declared(), hashRequest())
            transport.expectWrite(hashReply(ByteArray(100)), event)
            transport.expectWrite(cancel("1.0.0"))

            val result = HonorWatchFaceDeployer(transport, randomIdProvider = { ID }).deploy(ByteArray(100))

            assertEquals(reason, result.errorReason)
            transport.assertComplete()
        }

        // A failing result is acknowledged before the transfer is given up.
        val transport = ScriptedTransport()
        transport.expectRequest(fileInfo("1.0.0", 100), declared(), hashRequest())
        transport.expectWrite(hashReply(ByteArray(100)), result(0))
        transport.expectWrite(resultAck)
        transport.expectWrite(cancel("1.0.0"))

        val result = HonorWatchFaceDeployer(transport, randomIdProvider = { ID }).deploy(ByteArray(100))

        assertEquals("设备报告传输失败（状态 0）", result.errorReason)
        transport.assertComplete()
    }

    @Test
    fun aFailedWriteCancelsTheTransfer() = runTest {
        val transport = ScriptedTransport()
        val deployer = HonorWatchFaceDeployer(transport, randomIdProvider = { ID })
        transport.expectRequest(fileInfo("1.0.0", 100), declared(), hashRequest())
        transport.expectWrite(hashReply(ByteArray(100)), consult())
        transport.expectWrite(consultAck, window(0, 100))
        transport.expectFailedWrite(dataPacket(0, 0, ByteArray(100)))
        transport.expectWrite(cancel("1.0.0"))

        val result = deployer.deploy(ByteArray(100))

        assertEquals("向设备发送数据失败", result.errorReason)
        assertEquals(WatchFacePackageUploadState.Failed("向设备发送数据失败"), deployer.uploadState.value)
        transport.assertComplete()
    }

    @Test
    fun encryptedAndUnrelatedPacketsNeverReachTheTransfer() = runTest(timeout = 10.seconds) {
        val file = ByteArray(100)
        val transport = ScriptedTransport()
        val deployer = HonorWatchFaceDeployer(transport, randomIdProvider = { ID })
        transport.expectRequest(
            fileInfo("1.0.0", 100), declared(),
            packet(0x28, 0x08, 140009L, encrypted = true) { putByte(0x01, FILE_ID) },
            packet(0x27, 0x03, SUCCESS),
            packet(0x28, 0x01, 140008L) { putUtf8(0x01, "other.bin") },
            packet(0x27, 0x05, 140008L) { putUtf8(0x01, ID); putUtf8(0x02, "1.0.0") },
            hashRequest()
        )
        transport.expectWrite(hashReply(file), consult())
        transport.expectWrite(consultAck, window(0, 100))
        transport.expectWrite(dataPacket(0, 0, file), result(1))
        transport.expectWrite(resultAck, confirm())
        transport.expectWrite(confirmReply())

        val result = deployer.deploy(file, activateAfterInstall = false)

        assertEquals(WatchFacePackageDeployResult(true, ID, "1.0.0", activated = false), result)
        transport.assertComplete()
    }

    @Test
    fun withoutAConfirmReportTheFaceIsAppliedAfterTheTimeout() = runTest {
        val transport = ScriptedTransport()
        val logs = mutableListOf<String>()
        val deployer = HonorWatchFaceDeployer(transport, logs::add, confirmTimeoutMs = 1_000L, randomIdProvider = { ID })
        transport.expectTransfer(ByteArray(100))
        transport.expectRequest(HonorWatchFaceProtocol.buildActivate(ID, "1.0.0"), packet(0x27, 0x03, SUCCESS))

        val result = deployer.deploy(ByteArray(100))

        assertEquals(WatchFacePackageDeployResult(true, ID, "1.0.0", activated = true), result)
        assertEquals(WatchFacePackageUploadState.Completed(ID, true), deployer.uploadState.value)
        assertTrue("INSTALL_CONFIRM_TIMEOUT_FALLBACK id=$ID version=1.0.0" in logs)
        transport.assertComplete()
    }

    @Test
    fun withoutActivationRequestedAFallbackLeavesTheFaceUnapplied() = runTest {
        val transport = ScriptedTransport()
        val deployer = HonorWatchFaceDeployer(transport, confirmTimeoutMs = 1_000L, randomIdProvider = { ID })
        transport.expectTransfer(ByteArray(100))

        val result = deployer.deploy(ByteArray(100), activateAfterInstall = false)

        assertEquals(WatchFacePackageDeployResult(true, ID, "1.0.0", activated = false), result)
        assertEquals(WatchFacePackageUploadState.Completed(ID, false), deployer.uploadState.value)
        transport.assertComplete()
    }

    @Test
    fun anApplyReportIsFollowedEvenWhenActivationWasNotRequested() = runTest {
        val transport = ScriptedTransport()
        val deployer = HonorWatchFaceDeployer(transport, randomIdProvider = { ID })
        transport.expectTransfer(ByteArray(100), report = confirm(reportType = 2))
        transport.expectWrite(confirmReply())
        transport.expectRequest(HonorWatchFaceProtocol.buildActivate(ID, "1.0.0"), packet(0x27, 0x03, SUCCESS))

        val result = deployer.deploy(ByteArray(100), activateAfterInstall = false)

        assertTrue(result.ok)
        assertTrue(result.activated)
        transport.assertComplete()
    }

    @Test
    fun aPlainReportIsOnlyAcknowledgedWhenActivationWasNotRequested() = runTest {
        val transport = ScriptedTransport()
        val deployer = HonorWatchFaceDeployer(transport, randomIdProvider = { ID })
        transport.expectTransfer(ByteArray(100), report = confirm(reportType = 1))
        transport.expectWrite(confirmReply())

        val result = deployer.deploy(ByteArray(100), activateAfterInstall = false)

        assertEquals(WatchFacePackageDeployResult(true, ID, "1.0.0", activated = false), result)
        transport.assertComplete()
    }

    @Test
    fun aReportForAnotherFaceIsAcknowledgedButNotApplied() = runTest {
        val transport = ScriptedTransport()
        val deployer = HonorWatchFaceDeployer(transport, randomIdProvider = { ID })
        transport.expectTransfer(ByteArray(100), report = confirm(id = "000000099", version = "9.9.9", reportType = 0))
        transport.expectWrite(confirmReply(id = "000000099", version = "9.9.9"))

        val result = deployer.deploy(ByteArray(100))

        assertEquals(WatchFacePackageDeployResult(true, ID, "1.0.0", activated = false), result)
        transport.assertComplete()
    }

    @Test
    fun anEmptyFileOrAMissingConnectionNeverReachesTheLink() = runTest {
        val transport = ScriptedTransport()
        val deployer = HonorWatchFaceDeployer(transport, randomIdProvider = { ID })

        assertEquals("表盘文件为空", deployer.deploy(ByteArray(0)).errorReason)
        transport.connected = false
        assertEquals("设备未连接", deployer.deploy(ByteArray(10)).errorReason)
        assertEquals(WatchFacePackageUploadState.Failed("设备未连接"), deployer.uploadState.value)
        transport.assertComplete()
    }

    @Test
    fun aCancelledDeployCancelsTheTransferOnTheWatch() = runTest {
        val transport = ScriptedTransport()
        val deployer = HonorWatchFaceDeployer(transport, randomIdProvider = { ID })
        transport.expectRequest(fileInfo("1.0.0", 100), declared())
        transport.expectWrite(cancel("1.0.0"))
        val job = launch { deployer.deploy(ByteArray(100)) }
        runCurrent()

        job.cancelAndJoin()

        assertEquals(WatchFacePackageUploadState.Failed("上传已取消"), deployer.uploadState.value)
        transport.assertComplete()
    }

    @Test
    fun deploysRunOneAtATime() = runTest(timeout = 10.seconds) {
        val ids = ArrayDeque(listOf("000000001", "000000002"))
        val transport = ScriptedTransport()
        val deployer = HonorWatchFaceDeployer(transport, confirmTimeoutMs = 1_000L, randomIdProvider = { ids.removeFirst() })
        for ((id, version) in listOf("000000001" to "1.0.0", "000000002" to "2.0.0")) {
            transport.expectRequest(fileInfo(version, 100, id), declared(), hashRequest())
            transport.expectWrite(hashReply(ByteArray(100)), consult())
            transport.expectWrite(consultAck, window(0, 100))
            transport.expectWrite(dataPacket(0, 0, ByteArray(100)), result(1))
            transport.expectWrite(resultAck)
            transport.expectRequest(HonorWatchFaceProtocol.buildActivate(id, version), packet(0x27, 0x03, SUCCESS))
        }

        val first = async { deployer.deploy(ByteArray(100), "1.0.0") }
        val second = async { deployer.deploy(ByteArray(100), "2.0.0") }

        assertEquals(WatchFacePackageDeployResult(true, "000000001", "1.0.0", activated = true), first.await())
        assertEquals(WatchFacePackageDeployResult(true, "000000002", "2.0.0", activated = true), second.await())
        transport.assertComplete()
    }

    @Test
    fun versionsThatWouldBreakTheFileNameFallBackToTheDefault() = runTest {
        for ((given, expected) in listOf("1_0" to "1.0.0", "  " to "1.0.0", " 2.3.1 " to "2.3.1")) {
            val transport = ScriptedTransport()
            transport.expectRequest(fileInfo(expected, 100), packet(0x28, 0x02, 140008L))

            val result = HonorWatchFaceDeployer(transport, randomIdProvider = { ID }).deploy(ByteArray(100), given)

            assertEquals(WatchFacePackageDeployResult(false, ID, expected, errorReason = "表盘已存在"), result)
            transport.assertComplete()
        }
    }

    @Test
    fun queryParamsLogWhatTheWatchReports() = runTest {
        val transport = ScriptedTransport()
        val logs = mutableListOf<String>()
        val deployer = HonorWatchFaceDeployer(transport, logs::add, randomIdProvider = { ID })
        transport.expectRequest(HonorWatchFaceProtocol.buildParamsRequest(), packet(0x27, 0x01, SUCCESS) {
            putUtf8(0x01, "2.1.0")
            putU16BE(0x02, 410)
            putU16BE(0x03, 502)
            putByte(0x04, 1)
            putByte(0x05, 1)
            putUtf8(0x06, "2.0.0,1.0.0")
        })
        transport.expectRequest(HonorWatchFaceProtocol.buildParamsRequest(), packet(0x27, 0x01, 140008L))

        val params = deployer.queryParams()

        assertEquals(WatchFaceDeviceParams("2.1.0", 410, 502, 1, 1, "2.0.0,1.0.0"), params)
        assertNull(deployer.queryParams())
        assertEquals(
            listOf(
                "WATCHFACE_PARAMS ok=true status=100000 410x502 maxVersion=2.1.0 fileType=1 sort=1 otherVersions=2.0.0,1.0.0",
                "WATCHFACE_PARAMS ok=false status=140008"
            ),
            logs
        )
        transport.assertComplete()
    }

    @Test
    fun listInstalledMergesTheNamesTheWatchReports() = runTest {
        val transport = ScriptedTransport()
        transport.expectRequest(HonorWatchFaceProtocol.buildInstalledListRequest(), installedList())
        transport.expectRequest(HonorWatchFaceProtocol.buildNamesRequest(listOf("000000001", "000000002")), packet(0x27, 0x06, SUCCESS) {
            putContainer(0x82) { putContainer(0x83) { putUtf8(0x04, "000000001"); putUtf8(0x05, "星河") } }
        })

        val faces = HonorWatchFaceDeployer(transport, randomIdProvider = { ID }).listInstalled()

        assertEquals(
            listOf(
                InstalledWatchFaceWithName(InstalledWatchFace("000000001", "1.0.0", 0x03, 0), "星河"),
                InstalledWatchFaceWithName(InstalledWatchFace("000000002", "2.0.0", 0x01, 0), null)
            ),
            faces
        )
        transport.assertComplete()
    }

    @Test
    fun namesAreOptionalWhenTheWatchCannotAnswer() = runTest {
        val transport = ScriptedTransport()
        val logs = mutableListOf<String>()
        transport.expectRequest(HonorWatchFaceProtocol.buildInstalledListRequest(), installedList())
        transport.expectRequest(HonorWatchFaceProtocol.buildNamesRequest(listOf("000000001", "000000002")), null)

        val faces = HonorWatchFaceDeployer(transport, logs::add, randomIdProvider = { ID }).listInstalled()

        assertEquals(listOf("000000001", "000000002"), faces.map { it.face.id })
        assertTrue(faces.all { it.displayName == null })
        assertEquals(listOf("WATCHFACE_NAMES ok=false status=-1", "WATCHFACE_LIST_OK count=2 named=0"), logs)
        transport.assertComplete()
    }

    @Test
    fun anUnreadableOrEmptyListAsksForNoNames() = runTest {
        val transport = ScriptedTransport()
        val logs = mutableListOf<String>()
        val deployer = HonorWatchFaceDeployer(transport, logs::add, randomIdProvider = { ID })
        transport.expectRequest(HonorWatchFaceProtocol.buildInstalledListRequest(), packet(0x27, 0x02, 140008L))
        transport.expectRequest(HonorWatchFaceProtocol.buildInstalledListRequest(), packet(0x27, 0x02, SUCCESS) { putEmpty(0x81) })

        assertEquals(emptyList<InstalledWatchFaceWithName>(), deployer.listInstalled())
        assertEquals(emptyList<InstalledWatchFaceWithName>(), deployer.listInstalled())

        assertEquals(
            listOf("WATCHFACE_LIST ok=false status=140008 len=6", "WATCHFACE_LIST_OK count=0 named=0"),
            logs
        )
        transport.assertComplete()
    }

    @Test
    fun activateAndDeleteReportTheWatchAnswer() = runTest {
        val transport = ScriptedTransport()
        val logs = mutableListOf<String>()
        val deployer = HonorWatchFaceDeployer(transport, logs::add, randomIdProvider = { ID })
        transport.expectRequest(HonorWatchFaceProtocol.buildActivate(ID, "1.0.0"), packet(0x27, 0x03, SUCCESS))
        transport.expectRequest(HonorWatchFaceProtocol.buildActivate(ID, "1.0.0"), packet(0x27, 0x03, 140008L))
        transport.expectRequest(HonorWatchFaceProtocol.buildDelete(ID, "1.0.0"), null)

        assertTrue(deployer.activate(ID, "1.0.0"))
        assertFalse(deployer.activate(ID, "1.0.0"))
        assertFalse(deployer.delete(ID, "1.0.0"))

        assertEquals(
            listOf(
                "WATCHFACE_ACTIVATE id=$ID version=1.0.0 ok=true status=100000",
                "WATCHFACE_ACTIVATE id=$ID version=1.0.0 ok=false status=140008",
                "WATCHFACE_DELETE id=$ID version=1.0.0 ok=false status=-1"
            ),
            logs
        )
        transport.assertComplete()
    }

    @Test
    fun generatedIdsAreNineDigits() {
        val ids = List(500) { generateWatchFaceId() }

        assertTrue(ids.all { Regex("\\d{9}").matches(it) })
        assertTrue("Ids repeat too soon", ids.toSet().size > 450)
    }

    /** Declares [file], answers the hash and the consult, sends it in one window and acknowledges the result. */
    private fun ScriptedTransport.expectTransfer(file: ByteArray, report: MbbPacket? = null) {
        expectRequest(fileInfo("1.0.0", file.size), declared(), hashRequest())
        expectWrite(hashReply(file), consult())
        expectWrite(consultAck, window(0, file.size.toLong()))
        expectWrite(dataPacket(0, 0, file.copyOf()), result(1))
        if (report == null) expectWrite(resultAck) else expectWrite(resultAck, report)
    }

    /**
     * Scripted like the real link: the reply to a request reaches the packet flow before the
     * request itself returns, so the deployer sees its own exchanges come back.
     */
    private class ScriptedTransport : BandTransport {
        private class Step(
            val payload: ByteArray,
            val isRequest: Boolean,
            val reply: MbbPacket?,
            val events: List<MbbPacket>,
            val fails: Boolean
        )

        private val packets = MutableSharedFlow<MbbPacket>(extraBufferCapacity = 64)
        private val steps = ArrayDeque<Step>()
        override val incomingPackets: SharedFlow<MbbPacket> = packets
        var connected = true
        /** Runs as each expected exchange starts, which shows the deployer's state at that moment. */
        var onExchange: () -> Unit = {}

        fun expectRequest(payload: ByteArray, reply: MbbPacket? = null, vararg events: MbbPacket) =
            add(payload, isRequest = true, reply, events, fails = false)

        fun expectWrite(payload: ByteArray, vararg events: MbbPacket) =
            add(payload, isRequest = false, null, events, fails = false)

        fun expectFailedWrite(payload: ByteArray) = add(payload, isRequest = false, null, emptyArray(), fails = true)

        override suspend fun ensureConnected(): Boolean = connected

        override suspend fun request(mbbPayload: ByteArray, timeoutMs: Long): MbbPacket? {
            val step = consume(mbbPayload, isRequest = true)
            (listOfNotNull(step.reply) + step.events).forEach(packets::tryEmit)
            return step.reply
        }

        override suspend fun sendNoReply(mbbPayload: ByteArray): Boolean {
            val step = consume(mbbPayload, isRequest = false)
            step.events.forEach(packets::tryEmit)
            return !step.fails
        }

        fun assertComplete() = assertTrue("Missing expected packets", steps.isEmpty())

        private fun add(payload: ByteArray, isRequest: Boolean, reply: MbbPacket?, events: Array<out MbbPacket>, fails: Boolean) {
            steps.addLast(Step(payload, isRequest, reply, events.toList(), fails))
        }

        private fun consume(payload: ByteArray, isRequest: Boolean): Step {
            assertTrue("Unexpected packet ${payload[0].toInt() and 0xFF} ${payload[1].toInt() and 0xFF}", steps.isNotEmpty())
            val step = steps.removeFirst()
            assertArrayEquals("Wrong packet for this exchange", step.payload, payload)
            assertEquals("Wrong kind of exchange", step.isRequest, isRequest)
            onExchange()
            return step
        }
    }

    private companion object {
        const val ID = "000000042"
        const val FILE_ID = 7
        const val SUCCESS = 100000L

        /** A packet as the link decodes it: the 7F status of a plain body is the packet's error code. */
        fun packet(service: Int, command: Int, status: Long = -1L, encrypted: Boolean = false, fields: TlvBuilder.() -> Unit = {}): MbbPacket {
            val body = TlvBuilder().apply {
                fields()
                if (status >= 0) putU32BE(0x7F, status)
            }.toByteArray()
            return MbbPacket(service, command, body, encrypted, status)
        }

        fun fileInfo(version: String, size: Int, id: String = ID) =
            HonorWatchFaceProtocol.buildFileInfoRequest(id, version, size)

        /** The watch accepts the file and, as the band does, names its ID. */
        fun declared() = packet(0x28, 0x02, SUCCESS) { putByte(0x04, FILE_ID) }

        fun hashRequest() = packet(0x28, 0x03) { putByte(0x01, FILE_ID); putByte(0x02, 3) }

        fun hashReply(file: ByteArray) = HonorWatchFaceProtocol.buildHashReply(FILE_ID, MessageDigest.getInstance("SHA-256").digest(file))

        fun consult(unitSize: Int = 256) = packet(0x28, 0x04) {
            putByte(0x01, FILE_ID)
            putUtf8(0x02, "1.0")
            putU32BE(0x03, 5000L)
            putByte(0x04, 1)
            putU16BE(0x05, unitSize)
            putU32BE(0x06, 2_097_152L)
            putU32BE(0x07, 0L)
            putU32BE(0x08, 0L)
            putByte(0x09, 1)
        }

        val consultAck = hex("28 04 7F 04 00 01 86 A0 01 01 07 09 01 01")
        val resultAck = hex("28 07 7F 04 00 01 86 A0 01 01 07")

        fun window(offset: Long, length: Long, bitmap: ByteArray? = null) = packet(0x28, 0x05) {
            putByte(0x01, FILE_ID)
            putU32BE(0x02, offset)
            putU32BE(0x03, length)
            bitmap?.let { putBytes(0x04, it) }
        }

        /** 28 06 with its eight header bytes written out by hand: service, command, file, sequence, offset. */
        fun dataPacket(sequence: Int, offset: Int, chunk: ByteArray): ByteArray = hex("28 06 07") + byteArrayOf(sequence.toByte()) +
            byteArrayOf((offset ushr 24).toByte(), (offset ushr 16).toByte(), (offset ushr 8).toByte(), offset.toByte()) + chunk

        fun result(status: Int) = packet(0x28, 0x07) { putByte(0x01, FILE_ID); putByte(0x02, status) }

        fun cancel(version: String, id: String = ID) = HonorWatchFaceProtocol.buildCancelUpload(FILE_ID, "${id}_$version")

        fun confirm(id: String = ID, version: String = "1.0.0", reportType: Int = 1) = packet(0x27, 0x05) {
            putUtf8(0x01, id)
            putUtf8(0x02, version)
            putByte(0x03, reportType)
        }

        fun confirmReply(id: String = ID, version: String = "1.0.0") =
            HonorWatchFaceProtocol.buildInstallConfirmReply(InstallConfirm(id, version, 1))

        fun installedList() = packet(0x27, 0x02, SUCCESS) {
            putContainer(0x81) {
                putContainer(0x82) { putUtf8(0x03, "000000001"); putUtf8(0x04, "1.0.0"); putByte(0x05, 0x03) }
                putContainer(0x82) { putUtf8(0x03, "000000002"); putUtf8(0x04, "2.0.0"); putByte(0x05, 0x01) }
            }
        }

        fun hex(value: String): ByteArray = value.split(' ').map { it.toInt(16).toByte() }.toByteArray()
    }
}
