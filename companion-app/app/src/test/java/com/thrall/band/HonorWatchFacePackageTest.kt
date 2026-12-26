package com.thrall.band

import com.thrall.band.ble.protocol.WatchFaceDeviceParams
import com.thrall.band.ui.ResolutionMatch
import com.thrall.band.ui.resolutionMatch
import com.thrall.band.watchface.HonorWatchFacePackage
import com.thrall.band.watchface.PackageLimits
import com.thrall.band.watchface.WatchFacePackageParseResult
import com.thrall.band.watchface.WatchFaceResolution
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class HonorWatchFacePackageTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun resolutionTableListsEveryHuaweiAndHonorScreen() {
        val screens = mapOf(
            "HWHD01" to (390 to 390), "HWHD02" to (454 to 454), "HWHD03" to (120 to 240),
            "HWHD04" to (80 to 160), "HWHD05" to (188 to 460), "HWHD06" to (280 to 456),
            "HWHD07" to (194 to 368), "HWHD08" to (320 to 320), "HWHD09" to (466 to 466),
            "HWHD10" to (320 to 360), "HWHD11" to (336 to 480), "HWHD12" to (240 to 240),
            "HWHD13" to (408 to 480), "HWHD14" to (286 to 482),
            "HNHD01" to (466 to 466), "HNHD02" to (194 to 368), "HNHD03" to (390 to 450),
            "HNHD04" to (454 to 454), "HNHD05" to (256 to 402), "HNHD06" to (286 to 482),
            "HNHD07" to (410 to 502), "QXHD01" to (256 to 402), "QXHD02" to (410 to 502)
        )

        screens.forEach { (code, size) ->
            assertEquals(code, WatchFaceResolution(size.first, size.second), HonorWatchFacePackage.resolutionOf(code))
        }
        // QXHD02 names the same 410 × 502 screen as HNHD07, as Gadgetbridge's table has it.
        assertEquals(HonorWatchFacePackage.resolutionOf("HNHD07"), HonorWatchFacePackage.resolutionOf("QXHD02"))
        assertEquals(WatchFaceResolution(410, 502), HonorWatchFacePackage.resolutionOf(" hnhd07 "))
        assertEquals(WatchFaceResolution(410, 502), HonorWatchFacePackage.resolutionOf("qxhd02"))
        assertNull(HonorWatchFacePackage.resolutionOf("HNHD08"))
        assertNull(HonorWatchFacePackage.resolutionOf(""))
        assertNull(HonorWatchFacePackage.resolutionOf("410x502"))
    }

    @Test
    fun parseReadsAnHonorPackageWithANestedPayload() {
        val bin = ByteArray(3000) { (it * 13).toByte() }
        val cover = "cover".toByteArray()
        val icon = "icon".toByteArray()
        val bytes = zip(
            "description.xml" to description(),
            "com.honor.watchface" to zip("watchface.bin" to bin, "description.xml" to description(root = "HwTheme")),
            "preview/cover.jpg" to cover,
            "preview/icon.jpg" to icon,
            "com.huawei.watchface" to "huawei".toByteArray()
        )

        val result = HonorWatchFacePackage.parse(bytes, "极光.hnt")

        val pkg = (result as WatchFacePackageParseResult.Ok).pkg
        assertEquals("Aurora", pkg.title)
        assertEquals("极光", pkg.titleCn)
        assertEquals("极光", pkg.displayName)
        assertEquals("someone", pkg.author)
        assertEquals("studio", pkg.designer)
        assertEquals("HNHD07", pkg.screenCode)
        assertEquals("1.2.0", pkg.version)
        assertTrue(pkg.isHonor)
        assertEquals(WatchFaceResolution(410, 502), pkg.resolution)
        assertArrayEquals(cover, pkg.previewBytes)
        assertArrayEquals(bin, pkg.watchFaceBin)
        assertEquals("极光.hnt", pkg.sourceFileName)
    }

    @Test
    fun previewPrefersCoverThenIconThenRes() {
        fun previewOf(vararg names: String): ByteArray? {
            val entries = names.map { it to it.toByteArray() } + ("description.xml" to description()) +
                ("com.honor.watchface" to "bin".toByteArray())
            val result = HonorWatchFacePackage.parse(zip(*entries.toTypedArray())) as WatchFacePackageParseResult.Ok
            return result.pkg.previewBytes
        }

        assertEquals("preview/cover.jpg", String(previewOf("preview/cover.jpg", "preview/icon.jpg", "preview/res.png")!!, Charsets.UTF_8))
        assertEquals("preview/icon.jpg", String(previewOf("preview/res.png", "preview/icon.jpg")!!, Charsets.UTF_8))
        assertEquals("preview/res.png", String(previewOf("preview/res.png")!!, Charsets.UTF_8))
        assertNull(previewOf("preview/other.png"))
    }

    @Test
    fun entryNamesIgnoreLeadingSlashesAndCaseAndTheDescriptionItsByteOrderMark() {
        val bin = "payload".toByteArray()
        val bytes = zip(
            "/Description.XML" to byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + description(),
            "\\PREVIEW\\RES.PNG" to "res".toByteArray(),
            "/COM.HONOR.WATCHFACE" to bin
        )

        val pkg = (HonorWatchFacePackage.parse(bytes) as WatchFacePackageParseResult.Ok).pkg

        assertEquals("极光", pkg.displayName)
        assertArrayEquals(bin, pkg.watchFaceBin)
        assertArrayEquals("res".toByteArray(), pkg.previewBytes)
    }

    @Test
    fun aUtf16DescriptionParsesAsWell() {
        val text = String(description(), StandardCharsets.UTF_8).replace("utf-8", "UTF-16")
        val bytes = zip(
            "description.xml" to byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(StandardCharsets.UTF_16LE),
            "com.huawei.watchface" to "bin".toByteArray()
        )

        val pkg = (HonorWatchFacePackage.parse(bytes) as WatchFacePackageParseResult.Ok).pkg

        assertEquals("Aurora", pkg.title)
        assertEquals("1.2.0", pkg.version)
    }

    @Test
    fun huaweiPackagesPreferTheHuaweiPayloadAndHonorFallsBackToIt() {
        val huawei = "huawei".toByteArray()
        val honor = "honor".toByteArray()
        val huaweiPackage = zip(
            "description.xml" to description(root = "HwTheme", screen = "HWHD02"),
            "com.huawei.watchface" to huawei,
            "com.honor.watchface" to honor
        )
        val honorFallback = zip(
            "description.xml" to description(),
            "com.huawei.watchface" to huawei
        )

        val fromHuawei = (HonorWatchFacePackage.parse(huaweiPackage) as WatchFacePackageParseResult.Ok).pkg
        val fromHonor = (HonorWatchFacePackage.parse(honorFallback) as WatchFacePackageParseResult.Ok).pkg

        assertFalse(fromHuawei.isHonor)
        assertArrayEquals(huawei, fromHuawei.watchFaceBin)
        assertEquals(WatchFaceResolution(454, 454), fromHuawei.resolution)
        assertTrue(fromHonor.isHonor)
        assertArrayEquals(huawei, fromHonor.watchFaceBin)
    }

    @Test
    fun brokenPackagesSayWhatIsWrong() {
        fun reasonOf(vararg entries: Pair<String, ByteArray>): String? =
            (HonorWatchFacePackage.parse(zip(*entries)) as? WatchFacePackageParseResult.Error)?.reason

        assertEquals("不是有效的 .hnt / .hwt 表盘包", reasonOf())
        assertEquals("缺少 description.xml", reasonOf("com.honor.watchface" to "bin".toByteArray()))
        assertEquals("description.xml 不是有效的 XML", reasonOf("description.xml" to "<HnTheme>".toByteArray()))
        assertEquals(
            "description.xml 不是有效的 XML",
            reasonOf("description.xml" to "<HnTheme><title>a & b</title></HnTheme>".toByteArray())
        )
        assertEquals("不是荣耀或华为表盘包（根节点为 Theme）", reasonOf("description.xml" to description(root = "Theme")))
        assertEquals("缺少表盘文件（com.honor.watchface / com.huawei.watchface）", reasonOf("description.xml" to description()))
        assertEquals("表盘文件为空", reasonOf("description.xml" to description(), "com.honor.watchface" to ByteArray(0)))
        assertEquals(
            "表盘文件内缺少 watchface.bin",
            reasonOf("description.xml" to description(), "com.honor.watchface" to zip("other.bin" to "x".toByteArray()))
        )
    }

    @Test
    fun filesThatAreNoArchiveAtAllAreReportedNotThrown() {
        assertEquals(
            WatchFacePackageParseResult.Error("不是有效的 .hnt / .hwt 表盘包"),
            HonorWatchFacePackage.parse("not a zip at all".toByteArray(), "face.hnt")
        )
        // Cut short inside the first local header, which is how a interrupted download looks.
        assertEquals(
            WatchFacePackageParseResult.Error("不是有效的 .hnt / .hwt 表盘包"),
            HonorWatchFacePackage.parse(zip("description.xml" to description()).copyOf(20), "face.hnt")
        )
        val failing = object : InputStream() {
            override fun read(): Int = throw IOException("disk gone")
        }
        assertEquals(
            WatchFacePackageParseResult.Error("表盘包无法读取：disk gone"),
            HonorWatchFacePackage.parse(failing, "face.hwt")
        )
    }

    @Test
    fun anUnknownScreenCodeIsNotAnError() {
        val bytes = zip(
            "description.xml" to description(screen = "BRANDNEW"),
            "com.honor.watchface" to "bin".toByteArray()
        )

        val pkg = (HonorWatchFacePackage.parse(bytes) as WatchFacePackageParseResult.Ok).pkg

        assertEquals("BRANDNEW", pkg.screenCode)
        assertNull(pkg.resolution)
    }

    @Test
    fun aDescriptionWithoutNamesFallsBackToTheFileForDisplay() {
        val bytes = zip("description.xml" to "<HnTheme/>".toByteArray(), "com.honor.watchface" to "bin".toByteArray())

        val pkg = (HonorWatchFacePackage.parse(bytes, "nameless.hnt") as WatchFacePackageParseResult.Ok).pkg

        assertEquals("", pkg.displayName)
        assertEquals("", pkg.version)
        assertEquals("nameless.hnt", pkg.sourceFileName)
    }

    @Test
    fun documentsWithEntitiesAreRefused() {
        val secret = temporaryFolder.newFile("secret.txt").apply { writeText("SENTINEL-4f9c") }
        val external = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE HnTheme [<!ENTITY xxe SYSTEM "file://${secret.absolutePath.replace('\\', '/')}">]>
            <HnTheme version="2.0"><title>&xxe;</title><screen>HNHD07</screen><version>1.0.0</version></HnTheme>
        """.trimIndent()
        val internal = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE HnTheme [<!ENTITY a "aaaaaaaaaa"><!ENTITY b "&a;&a;&a;&a;&a;&a;&a;&a;&a;&a;">]>
            <HnTheme version="2.0"><title>&b;</title><screen>HNHD07</screen></HnTheme>
        """.trimIndent()

        val documents = listOf(
            external.toByteArray(),
            internal.toByteArray(),
            internal.replace("UTF-8", "UTF-16").toByteArray(StandardCharsets.UTF_16)
        )
        for (document in documents) {
            val result = HonorWatchFacePackage.parse(zip("description.xml" to document, "com.honor.watchface" to "bin".toByteArray()))
            assertEquals(WatchFacePackageParseResult.Error("description.xml 含有 DOCTYPE，已拒绝解析"), result)
            assertFalse(result.toString().contains("SENTINEL-4f9c"))
        }
    }

    @Test
    fun oversizedPackagesAreRefusedBeforeTheyAreUnpacked() {
        val limits = PackageLimits(packageBytes = 1_000, unpackedBytes = 100_000)

        assertEquals(
            WatchFacePackageParseResult.Error("表盘包超过 25 MB"),
            HonorWatchFacePackage.parse(ByteArray(1_001), "big.hnt", limits)
        )
        assertEquals(
            WatchFacePackageParseResult.Error("表盘包超过 25 MB"),
            HonorWatchFacePackage.parse(ByteArrayInputStream(ByteArray(50_000)), "big.hwt", limits)
        )
    }

    @Test
    fun anArchiveThatInflatesPastTheBudgetIsCutOff() {
        val filler = ByteArray(5_000_000)

        val bomb = HonorWatchFacePackage.parse(zip("filler.bin" to filler), "bomb.hnt", PackageLimits(unpackedBytes = 100_000))

        assertEquals(WatchFacePackageParseResult.Error("表盘包解压后过大"), bomb)
    }

    @Test
    fun aHugeDescriptionIsRefusedOnItsOwn() {
        val padded = description() + ByteArray(2_000_000) { ' '.code.toByte() }

        val result = HonorWatchFacePackage.parse(zip("description.xml" to padded), "wide.hnt", PackageLimits())

        assertEquals(WatchFacePackageParseResult.Error("表盘包内 description.xml 过大"), result)
    }

    @Test
    fun nestedPayloadsCountTowardTheBudget() {
        val payload = zip("watchface.bin" to ByteArray(600), "padding.bin" to ByteArray(3000))
        val bytes = zip("description.xml" to description(), "com.honor.watchface" to payload)

        val result = HonorWatchFacePackage.parse(bytes, "nested.hnt", PackageLimits(unpackedBytes = 2_000))

        assertEquals(WatchFacePackageParseResult.Error("表盘包解压后过大"), result)
    }

    @Test
    fun resolutionMatchDecidesWhatTheInstallButtonSays() {
        val fit6 = WatchFaceDeviceParams("2.1.0", 410, 502, 1, 1, "")
        fun packageFor(screen: String) = HonorWatchFacePackage(
            "Aurora", "", "", "", screen, "1.0.0", true, null, byteArrayOf(1), "a.hnt"
        )

        assertEquals(ResolutionMatch.MATCH, resolutionMatch(packageFor("HNHD07"), fit6))
        assertEquals(ResolutionMatch.MATCH, resolutionMatch(packageFor("QXHD02"), fit6))
        assertEquals(ResolutionMatch.MISMATCH, resolutionMatch(packageFor("HNHD06"), fit6))
        assertEquals(ResolutionMatch.UNKNOWN_SCREEN, resolutionMatch(packageFor("BRANDNEW"), fit6))
        assertEquals(ResolutionMatch.UNKNOWN_DEVICE, resolutionMatch(packageFor("HNHD07"), null))
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().apply {
        ZipOutputStream(this).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }.toByteArray()

    private fun description(
        root: String = "HnTheme",
        title: String = "Aurora",
        titleCn: String = "极光",
        author: String = "someone",
        designer: String = "studio",
        screen: String = "HNHD07",
        version: String = "1.2.0"
    ): ByteArray = """
        <?xml version="1.0" encoding="utf-8"?>
        <$root version="2.0">
            <title>$title</title>
            <title-cn>$titleCn</title-cn>
            <author>$author</author>
            <designer>$designer</designer>
            <screen>$screen</screen>
            <version>$version</version>
        </$root>
    """.trimIndent().toByteArray()
}
