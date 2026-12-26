package com.thrall.band.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thrall.band.ble.ConnectionState
import com.thrall.band.ble.protocol.InstalledWatchFaceWithName
import com.thrall.band.ble.protocol.WatchFaceDeviceParams
import com.thrall.band.ble.protocol.WatchFacePackageUploadState
import com.thrall.band.device.Capability
import com.thrall.band.device.DeviceProfile
import com.thrall.band.watchface.HonorWatchFacePackage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/** True for a watch that installs packaged faces (.hnt / .hwt) instead of MagicWF Studio ones. */
internal val DeviceProfile?.showsWatchFacePackages: Boolean
    get() = this != null && !supports(Capability.WATCHFACE_STUDIO) && supports(Capability.WATCHFACE_PACKAGE)

/** True for a device that syncs no health data, so none of the band's device pages applies to it. */
internal val DeviceProfile?.isWatch: Boolean
    get() = this != null && !supports(Capability.HEALTH_SYNC)

internal enum class ResolutionMatch { MATCH, MISMATCH, UNKNOWN_SCREEN, UNKNOWN_DEVICE }

internal fun resolutionMatch(pkg: HonorWatchFacePackage, device: WatchFaceDeviceParams?): ResolutionMatch {
    val resolution = pkg.resolution ?: return ResolutionMatch.UNKNOWN_SCREEN
    val params = device ?: return ResolutionMatch.UNKNOWN_DEVICE
    return if (params.matches(pkg.screenCode)) ResolutionMatch.MATCH else ResolutionMatch.MISMATCH
}

@Composable
internal fun WatchFacePackageTab(viewModel: MainViewModel) {
    val connectionState = viewModel.connectionState.collectAsState().value
    val device = viewModel.watchFaceDeviceParams.collectAsState().value
    val installed = viewModel.watchInstalledFaces.collectAsState().value
    val pkg = viewModel.loadedWatchFacePackage.collectAsState().value
    val packageError = viewModel.watchFacePackageError.collectAsState().value
    val deploying = viewModel.isDeployingWatchFacePackage.collectAsState().value
    val uploadState = viewModel.watchFacePackageUploadState.collectAsState().value
    val logs = viewModel.diagnosticLogs.collectAsState().value
    var pendingDelete by remember { mutableStateOf<InstalledWatchFaceWithName?>(null) }
    var confirmUnmatchedPush by remember { mutableStateOf(false) }
    val packagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importWatchFacePackage(uri)
    }
    val match = pkg?.let { resolutionMatch(it, device) }
    LaunchedEffect(Unit) { viewModel.refreshWatchFacePackages() }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        WatchFaceCard {
            Text(
                viewModel.activeProfile.collectAsState().value?.displayName ?: "手表",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                screenLabel(device, connectionState),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = { packagePicker.launch(arrayOf("*/*")) }, enabled = !deploying) {
                Text("选择表盘包（.hnt / .hwt）")
            }
            if (packageError != null) {
                Text(
                    "无法导入：$packageError",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (pkg != null) {
                PackageDetails(pkg, match)
                val needsConfirm = match != ResolutionMatch.MATCH
                Button(
                    onClick = { if (needsConfirm) confirmUnmatchedPush = true else viewModel.deployLoadedWatchFacePackage() },
                    enabled = !deploying
                ) {
                    Text(if (needsConfirm) "仍尝试推送" else "推送到手表")
                }
                PackageUploadStatus(uploadState)
            }
        }
        WatchFaceCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("已装表盘", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = viewModel::refreshWatchFacePackages, enabled = !deploying) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "刷新表盘")
                }
            }
            if (installed.isEmpty()) {
                WatchFaceHint(if (connectionState == ConnectionState.READY) "手表未返回表盘列表" else "连接手表后刷新查看")
            }
            for (entry in installed) {
                InstalledFaceRow(
                    entry, deploying,
                    onActivate = { viewModel.activateWatchFacePackage(entry.face.id, entry.face.version) },
                    onDelete = { pendingDelete = entry }
                )
            }
        }
        ConnectionDiagnosticsCard(
            logs = logs,
            onCopied = viewModel::onDiagnosticLogsCopied,
            onClear = viewModel::clearDiagnosticLogs,
            onResetAuth = viewModel::resetWatchAuth
        )
    }

    if (confirmUnmatchedPush && pkg != null && match != null) {
        val resolution = pkg.resolution
        AlertDialog(
            onDismissRequest = { confirmUnmatchedPush = false },
            title = { Text("仍要推送吗") },
            text = {
                Text(
                    when (match) {
                        ResolutionMatch.MISMATCH -> "表盘分辨率 ${resolution?.width} × ${resolution?.height} 与手表 " +
                            "${device?.width} × ${device?.height} 不一致，可能显示异常或安装失败。"
                        ResolutionMatch.UNKNOWN_SCREEN -> "无法识别屏幕码「${pkg.screenCode}」，可能显示异常或安装失败。"
                        else -> "尚未读取到手表分辨率，无法核对表盘是否匹配。"
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmUnmatchedPush = false
                    viewModel.deployLoadedWatchFacePackage()
                }) { Text("推送") }
            },
            dismissButton = {
                TextButton(onClick = { confirmUnmatchedPush = false }) { Text("取消") }
            }
        )
    }
    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除表盘") },
            text = { Text("从手表删除「${entry.displayName?.takeIf { it.isNotBlank() } ?: entry.face.id}」？") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    viewModel.deleteWatchFacePackage(entry.face.id, entry.face.version)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }
}

private fun screenLabel(device: WatchFaceDeviceParams?, state: ConnectionState): String = when {
    device != null -> "分辨率 ${device.width} × ${device.height}"
    state == ConnectionState.READY -> "手表未上报分辨率"
    state == ConnectionState.CONNECTING -> "正在连接"
    state == ConnectionState.NEGOTIATING -> "正在认证"
    state == ConnectionState.PERMISSION_REQUIRED -> "缺少蓝牙连接权限"
    state == ConnectionState.BAND_NOT_FOUND -> "未发现已配对设备"
    else -> "待连接"
}

@Composable
private fun PackageDetails(pkg: HonorWatchFacePackage, match: ResolutionMatch?) {
    val preview by produceState<ImageBitmap?>(null, pkg.previewBytes) {
        value = pkg.previewBytes?.let { withContext(Dispatchers.Default) { decodePreview(it) } }
    }
    val image = preview
    val resolution = pkg.resolution
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (image != null) {
            Image(
                image, contentDescription = null,
                modifier = Modifier.size(width = 84.dp, height = 100.dp).clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    pkg.displayName.ifBlank { pkg.sourceFileName.ifBlank { "未命名表盘" } },
                    Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (match != null) {
                    val (label, emphasized, warning) = when (match) {
                        ResolutionMatch.MATCH -> Triple("分辨率匹配", true, false)
                        ResolutionMatch.MISMATCH -> Triple("分辨率不匹配", false, true)
                        ResolutionMatch.UNKNOWN_SCREEN -> Triple("未知屏幕码", false, true)
                        ResolutionMatch.UNKNOWN_DEVICE -> Triple("分辨率未核对", false, false)
                    }
                    WatchFaceBadge(label, emphasized = emphasized, warning = warning)
                }
            }
            val author = pkg.author.takeIf { it.isNotBlank() }?.let { "作者 $it" }
            Text(
                listOfNotNull("版本 ${pkg.version.ifBlank { "1.0.0" }}", author).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val size = resolution?.let { "${it.width} × ${it.height}" } ?: "未知分辨率"
            Text(
                "${pkg.screenCode.ifBlank { "无屏幕码" }} · $size · ${formatBytes(pkg.watchFaceBin.size)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PackageUploadStatus(state: WatchFacePackageUploadState) {
    when (state) {
        WatchFacePackageUploadState.Idle -> Unit
        WatchFacePackageUploadState.Declaring -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            UploadStage("声明中")
        }
        is WatchFacePackageUploadState.Uploading -> {
            val fraction = if (state.totalBytes > 0) (state.sentBytes.toFloat() / state.totalBytes) else 0f
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            UploadStage("上传中 ${(fraction * 100).roundToInt()}%")
        }
        WatchFacePackageUploadState.Confirming -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            UploadStage("等待手表安装确认")
        }
        is WatchFacePackageUploadState.Completed -> UploadStage(if (state.activated) "已安装并启用" else "已安装")
        is WatchFacePackageUploadState.Failed ->
            Text(state.reason, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun UploadStage(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledFaceRow(
    entry: InstalledWatchFaceWithName,
    disabled: Boolean,
    onActivate: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    entry.displayName?.takeIf { it.isNotBlank() } ?: entry.face.id,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "v${entry.face.version}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (entry.face.isCurrent) WatchFaceBadge("当前", emphasized = true)
                    if (entry.face.isFactory) WatchFaceBadge("预装")
                    if (entry.face.isEditable) WatchFaceBadge("可编辑")
                }
            }
            if (!entry.face.isCurrent) {
                TextButton(onClick = onActivate, enabled = !disabled) { Text("切换") }
            }
            if (!entry.face.isFactory) {
                TextButton(onClick = onDelete, enabled = !disabled) { Text("删除") }
            }
        }
    }
}

/** The connection log of a watch, folded away until it is needed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConnectionDiagnosticsCard(
    logs: List<String>,
    onCopied: () -> Unit,
    onClear: () -> Unit,
    onResetAuth: () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    WatchFaceCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("连接诊断", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "收起日志" else "展开日志"
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(
                onClick = {
                    clipboard.setText(AnnotatedString(logs.joinToString("\n")))
                    onCopied()
                },
                enabled = logs.isNotEmpty()
            ) { Text("复制日志") }
            TextButton(onClick = onClear, enabled = logs.isNotEmpty()) { Text("清空") }
            TextButton(onClick = onResetAuth) { Text("重置手表认证") }
        }
        if (expanded) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Text(
                    if (logs.isEmpty()) "暂无日志" else logs.joinToString("\n"),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun WatchFaceCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
private fun WatchFaceBadge(label: String, emphasized: Boolean = false, warning: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when {
        warning -> colors.errorContainer to colors.onErrorContainer
        emphasized -> colors.primaryContainer to colors.onPrimaryContainer
        else -> colors.secondaryContainer to colors.onSecondaryContainer
    }
    Surface(shape = CircleShape, color = container, contentColor = content) {
        Text(label, Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun WatchFaceHint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun formatBytes(bytes: Int): String = if (bytes < 1024 * 1024) {
    "${(bytes / 1024f).roundToInt()} KB"
} else {
    String.format(Locale.getDefault(), "%.1f MB", bytes / 1048576.0)
}

/** Decodes [bytes] to about [maxPx] on its longest side, which is all a thumbnail needs. */
private fun decodePreview(bytes: ByteArray, maxPx: Int = 512): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxPx) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}
