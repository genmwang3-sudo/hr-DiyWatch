package com.thrall.band.watchface

import org.w3c.dom.Document
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException

data class WatchFaceResolution(val width: Int, val height: Int)

/** Upper bounds that keep a hostile or broken archive from exhausting memory. */
data class PackageLimits(
    val packageBytes: Int = HonorWatchFacePackage.MAX_PACKAGE_BYTES,
    val unpackedBytes: Int = HonorWatchFacePackage.MAX_UNPACKED_BYTES
)

data class HonorWatchFacePackage(
    val title: String,
    val titleCn: String,
    val author: String,
    val designer: String,
    val screenCode: String,
    val version: String,
    val isHonor: Boolean,
    val previewBytes: ByteArray?,
    val watchFaceBin: ByteArray,
    val sourceFileName: String
) {
    val resolution: WatchFaceResolution? get() = resolutionOf(screenCode)

    val displayName: String get() = titleCn.ifBlank { title }

    companion object {
        const val MAX_PACKAGE_BYTES: Int = 25 * 1024 * 1024
        const val MAX_UNPACKED_BYTES: Int = 64 * 1024 * 1024

        // Huawei and Honor sizes as Gadgetbridge lists them, turned from its height*width into width × height.
        private val RESOLUTIONS: Map<String, WatchFaceResolution> = mapOf(
            "HWHD01" to (390 to 390), "HWHD02" to (454 to 454), "HWHD03" to (120 to 240),
            "HWHD04" to (80 to 160), "HWHD05" to (188 to 460), "HWHD06" to (280 to 456),
            "HWHD07" to (194 to 368), "HWHD08" to (320 to 320), "HWHD09" to (466 to 466),
            "HWHD10" to (320 to 360), "HWHD11" to (336 to 480), "HWHD12" to (240 to 240),
            "HWHD13" to (408 to 480), "HWHD14" to (286 to 482),
            "HNHD01" to (466 to 466), "HNHD02" to (194 to 368), "HNHD03" to (390 to 450),
            "HNHD04" to (454 to 454), "HNHD05" to (256 to 402), "HNHD06" to (286 to 482),
            "HNHD07" to (410 to 502), "QXHD01" to (256 to 402), "QXHD02" to (410 to 502)
        ).mapValues { (_, size) -> WatchFaceResolution(size.first, size.second) }

        fun resolutionOf(screenCode: String): WatchFaceResolution? =
            RESOLUTIONS[screenCode.trim().uppercase(Locale.ROOT)]

        fun parse(
            bytes: ByteArray,
            sourceFileName: String = "",
            limits: PackageLimits = PackageLimits()
        ): WatchFacePackageParseResult {
            if (bytes.size > limits.packageBytes) return WatchFacePackageParseResult.Error("表盘包超过 25 MB")
            return parse(ByteArrayInputStream(bytes), sourceFileName, limits)
        }

        fun parse(
            input: InputStream,
            sourceFileName: String = "",
            limits: PackageLimits = PackageLimits()
        ): WatchFacePackageParseResult = try {
            val bytes = readPackage(input, limits.packageBytes)
                ?: return WatchFacePackageParseResult.Error("表盘包超过 25 MB")
            WatchFacePackageParseResult.Ok(PackageReader(sourceFileName, limits).read(bytes))
        } catch (failure: PackageError) {
            WatchFacePackageParseResult.Error(failure.reason)
        } catch (failure: Exception) {
            // ZipInputStream names the exact defect, which is what the author of a broken package needs.
            WatchFacePackageParseResult.Error("表盘包无法读取：${failure.message ?: failure.javaClass.simpleName}")
        }

        /** The whole package, or null once [maxBytes] has been passed. */
        private fun readPackage(input: InputStream, maxBytes: Int): ByteArray? {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(32 * 1024)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxBytes) return null
                out.write(buffer, 0, count)
            }
            return out.toByteArray()
        }
    }
}

sealed interface WatchFacePackageParseResult {
    data class Ok(val pkg: HonorWatchFacePackage) : WatchFacePackageParseResult
    data class Error(val reason: String) : WatchFacePackageParseResult
}

private const val DESCRIPTION = "description.xml"
private const val NESTED_BIN = "watchface.bin"
private const val HONOR_PAYLOAD = "com.honor.watchface"
private const val HUAWEI_PAYLOAD = "com.huawei.watchface"
private const val MAX_DESCRIPTION_BYTES: Int = 1024 * 1024
private const val MAX_PREVIEW_BYTES: Int = 8 * 1024 * 1024

// In priority order: the first entry present wins.
private val PREVIEWS = listOf("preview/cover.jpg", "preview/icon.jpg", "preview/res.png")

private class PackageError(val reason: String) : Exception(reason)

private class PackageDescription(
    val title: String,
    val titleCn: String,
    val author: String,
    val designer: String,
    val screen: String,
    val version: String,
    val isHonor: Boolean
)

/** One pass over the archive: it keeps only the entries a package is made of and counts all the rest. */
private class PackageReader(private val sourceFileName: String, private val limits: PackageLimits) {
    private var unpackedBytes = 0L

    fun read(bytes: ByteArray): HonorWatchFacePackage {
        var description: ByteArray? = null
        var preview: ByteArray? = null
        var previewRank = PREVIEWS.size
        val payloads = HashMap<String, ByteArray>()
        var entries = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                val name = normalize(entry.name)
                // Zero marks an entry that is only counted.
                val keepLimit = when (name) {
                    DESCRIPTION -> MAX_DESCRIPTION_BYTES
                    in PREVIEWS -> MAX_PREVIEW_BYTES
                    HONOR_PAYLOAD, HUAWEI_PAYLOAD -> limits.packageBytes
                    else -> 0
                }
                if (keepLimit == 0) {
                    drain(zip, null, Int.MAX_VALUE, name)
                } else {
                    val content = ByteArrayOutputStream()
                    drain(zip, content, keepLimit, name)
                    val kept = content.toByteArray()
                    // Of entries that share a name, and of previews by priority, the first one wins.
                    when (name) {
                        DESCRIPTION -> if (description == null) description = kept
                        in PREVIEWS -> {
                            val rank = PREVIEWS.indexOf(name)
                            if (rank < previewRank) {
                                preview = kept
                                previewRank = rank
                            }
                        }
                        else -> payloads.putIfAbsent(name, kept)
                    }
                }
                zip.closeEntry()
            }
        }
        if (entries == 0) throw PackageError("不是有效的 .hnt / .hwt 表盘包")
        val info = readDescription(description ?: throw PackageError("缺少 description.xml"))
        val payloadNames = if (info.isHonor) listOf(HONOR_PAYLOAD, HUAWEI_PAYLOAD) else listOf(HUAWEI_PAYLOAD, HONOR_PAYLOAD)
        val payload = payloadNames.firstNotNullOfOrNull { payloads[it] }
            ?: throw PackageError("缺少表盘文件（$HONOR_PAYLOAD / $HUAWEI_PAYLOAD）")
        val bin = if (isZip(payload)) nestedBin(payload) ?: throw PackageError("表盘文件内缺少 $NESTED_BIN") else payload
        if (bin.isEmpty()) throw PackageError("表盘文件为空")
        return HonorWatchFacePackage(
            title = info.title,
            titleCn = info.titleCn,
            author = info.author,
            designer = info.designer,
            screenCode = info.screen,
            version = info.version,
            isHonor = info.isHonor,
            previewBytes = preview,
            watchFaceBin = bin,
            sourceFileName = sourceFileName
        )
    }

    /** Reads [input] to its end, copying at most [limit] bytes into [sink]; every byte counts against the budget. */
    private fun drain(input: InputStream, sink: ByteArrayOutputStream?, limit: Int, name: String) {
        val buffer = ByteArray(32 * 1024)
        var copied = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            unpackedBytes += count
            if (unpackedBytes > limits.unpackedBytes) throw PackageError("表盘包解压后过大")
            if (sink == null) continue
            copied += count
            if (copied > limit) throw PackageError("表盘包内 $name 过大")
            sink.write(buffer, 0, count)
        }
    }

    private fun nestedBin(payload: ByteArray): ByteArray? {
        var bin: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(payload)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (normalize(entry.name) == NESTED_BIN) {
                    val content = ByteArrayOutputStream()
                    drain(zip, content, limits.packageBytes, NESTED_BIN)
                    bin = content.toByteArray()
                } else {
                    drain(zip, null, Int.MAX_VALUE, entry.name)
                }
                zip.closeEntry()
            }
        }
        return bin
    }

    private fun readDescription(bytes: ByteArray): PackageDescription {
        val xml = stripUtf8Bom(bytes)
        if (hasDoctype(xml)) throw PackageError("description.xml 含有 DOCTYPE，已拒绝解析")
        val document = try {
            newDocumentBuilderFactory().newDocumentBuilder().parse(InputSource(ByteArrayInputStream(xml)))
        } catch (_: Exception) {
            throw PackageError("description.xml 不是有效的 XML")
        }
        val root = document.documentElement ?: throw PackageError("description.xml 没有根节点")
        val rootName = root.tagName.substringAfterLast(':')
        val isHonor = when (rootName) {
            "HnTheme" -> true
            "HwTheme" -> false
            else -> throw PackageError("不是荣耀或华为表盘包（根节点为 ${root.tagName}）")
        }
        return PackageDescription(
            title = document.textOf("title"),
            titleCn = document.textOf("title-cn"),
            author = document.textOf("author"),
            designer = document.textOf("designer"),
            screen = document.textOf("screen"),
            version = document.textOf("version"),
            isHonor = isHonor
        )
    }
}

// Backslashes first: tools that write them may also lead with one, as in "\preview\res.png".
private fun normalize(entryName: String): String =
    entryName.trim().replace('\\', '/').trimStart('/').lowercase(Locale.ROOT)

private fun isZip(bytes: ByteArray): Boolean =
    bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
        bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()

private fun stripUtf8Bom(bytes: ByteArray): ByteArray =
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        bytes.copyOfRange(3, bytes.size)
    } else bytes

/**
 * Entity declarations need a DOCTYPE, so a document without one cannot reach outside itself.
 * ASCII survives every charset an XML prolog is written in; UTF-16 hides it behind null bytes.
 */
private fun hasDoctype(bytes: ByteArray): Boolean {
    val text = when {
        bytes.startsWith(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        bytes.startsWith(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        else -> String(bytes, Charsets.ISO_8859_1)
    }
    return text.contains("<!DOCTYPE") || text.contains("<!ENTITY")
}

private fun ByteArray.startsWith(first: Int, second: Int): Boolean =
    size >= 2 && this[0] == first.toByte() && this[1] == second.toByte()

private fun newDocumentBuilderFactory(): DocumentBuilderFactory {
    val factory = DocumentBuilderFactory.newInstance()
    factory.isNamespaceAware = false
    factory.setExpandEntityReferences(false)
    // Android's parser rejects most of these; each call keeps what the running platform supports.
    for ((feature, enabled) in listOf(
        "http://apache.org/xml/features/disallow-doctype-decl" to true,
        "http://xml.org/sax/features/external-general-entities" to false,
        "http://xml.org/sax/features/external-parameter-entities" to false,
        "http://apache.org/xml/features/nonvalidating/load-external-dtd" to false
    )) {
        try {
            factory.setFeature(feature, enabled)
        } catch (_: ParserConfigurationException) {
        }
    }
    try {
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        factory.setXIncludeAware(false)
    } catch (_: RuntimeException) {
    } catch (_: ParserConfigurationException) {
    }
    return factory
}

private fun Document.textOf(tag: String): String {
    val nodes = getElementsByTagName(tag)
    return if (nodes.length > 0) nodes.item(0)?.textContent?.trim().orEmpty() else ""
}
