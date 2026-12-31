package com.fanhua.camera.ui.settings

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.fanhua.camera.ui.theme.Leica
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fanhua.camera.R
import com.fanhua.camera.camera.core.CameraController
import com.fanhua.camera.camera.detect.DetectorModels
import com.fanhua.camera.camera.detect.DetectorStore
import com.fanhua.camera.camera.detect.ModelDefinition
import com.fanhua.camera.ui.common.FanhuaButton
import com.fanhua.camera.ui.common.WaveProgressBar
import com.fanhua.camera.ui.common.FanhuaButtonStyle
import com.fanhua.camera.ui.common.FanhuaIcons
import com.fanhua.camera.ui.common.GroupDivider
import com.fanhua.camera.ui.common.HyperGroup
import com.fanhua.camera.ui.common.SectionHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * AI 自动构图模型管理区。
 *
 * 模型不内嵌在安装包里（APK 体积可控），用户点一下按钮从多源下载；
 * 也支持导入自备的 .tflite（例如自己转换的 YOLOv8n）。
 */
@Composable
fun DetectorSection(
    controller: CameraController,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by controller.state.collectAsStateWithLifecycle()

    // 本地文件系统状态不是 Compose 可观察的，用版本号强制刷新
    var refreshTick by remember { mutableStateOf(0) }
    val downloaded = remember(refreshTick, state.detectorModelId, state.detectorDownloadPercent) {
        DetectorStore.downloaded(context)
    }
    var note by remember { mutableStateOf<String?>(null) }
    var busyModelId by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                note = context.getString(R.string.detector_import_invalid)
                return@launch
            }
            val ok = controller.importDetectorModel(bytes)
            note = context.getString(
                if (ok) R.string.detector_import_done else R.string.detector_import_invalid
            )
            refreshTick++
        }
    }

    Column(modifier = modifier) {
        SectionHeader(stringResource(R.string.detector_title))
        HyperGroup {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                // 状态行
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (state.detectorReady) {
                                    FanhuaAccent
                                } else {
                                    Color.White.copy(alpha = 0.62f)
                                }
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.detectorReady) {
                            stringResource(R.string.detector_ready)
                        } else {
                            stringResource(R.string.detector_need_model)
                        },
                        color = if (state.detectorReady) {
                            FanhuaAccent
                        } else {
                            Color.White.copy(alpha = 0.62f)
                        },
                        style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.detector_desc),
                    color = Color.White.copy(alpha = 0.62f),
                    style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, letterSpacing = 0.sp)
                )
            }

            // 下载进度：波浪进度条 + 速度 + 已下载/总量
            val percent = state.detectorDownloadPercent
            AnimatedVisibility(visible = percent != null) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.detector_downloading),
                            color = FanhuaAccent,
                            style = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, letterSpacing = 0.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        // 速度：始终显示，未知时显示占位
                        Text(
                            text = formatSpeed(state.detectorDownloadSpeed),
                            color = Color.White.copy(alpha = 0.62f),
                            style = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, letterSpacing = 0.sp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "${percent ?: 0}%",
                            color = FanhuaAccent,
                            style = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, letterSpacing = 0.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val animated by animateFloatAsState(
                        targetValue = (percent ?: 0) / 100f,
                        animationSpec = tween(durationMillis = 300),
                        label = "downloadProgress"
                    )
                    // 液态玻璃琥珀金波浪进度条：进度从左往右增长，波浪流动表示进行中
                    WaveProgressBar(
                        progress = animated,
                        modifier = Modifier.fillMaxWidth(),
                        height = 6.dp,
                        color = FanhuaAccent,
                        trackColor = Color.White.copy(alpha = 0.12f)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = formatBytes(state.detectorDownloadedBytes),
                            color = Color.White.copy(alpha = 0.62f),
                            style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, letterSpacing = 0.sp)
                        )
                        Text(
                            text = " / " + formatBytes(state.detectorTotalBytes),
                            color = Color.White.copy(alpha = 0.62f),
                            style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, letterSpacing = 0.sp)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        val remain = remainingSeconds(state)
                        if (remain > 0) {
                            Text(
                                text = "剩余 " + formatDuration(remain),
                                color = Color.White.copy(alpha = 0.62f),
                                style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, letterSpacing = 0.sp)
                            )
                        }
                    }
                }
            }

            // 模型列表
            DetectorModels.all.forEach { definition ->
                GroupDivider()
                ModelRow(
                    definition = definition,
                    isDownloaded = downloaded.contains(definition.id),
                    isActive = state.detectorModelId == definition.id,
                    isBusy = busyModelId == definition.id || (
                        percent != null && state.detectorModelId == null &&
                            busyModelId == definition.id
                        ),
                    onDownload = {
                        busyModelId = definition.id
                        scope.launch {
                            val ok = controller.downloadDetectorModel(definition.id)
                            if (!ok) note = context.getString(R.string.detector_download_failed)
                            busyModelId = null
                            refreshTick++
                        }
                    },
                    onUse = {
                        controller.useDetectorModel(definition.id)
                        refreshTick++
                    },
                    onDelete = {
                        controller.deleteDetectorModel(definition.id)
                        refreshTick++
                    }
                )
            }

            // 自定义模型
            if (downloaded.contains(DetectorModels.CUSTOM_ID)) {
                GroupDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { controller.useDetectorModel(DetectorModels.CUSTOM_ID) }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "自定义模型（.tflite）",
                        color = if (state.detectorModelId == DetectorModels.CUSTOM_ID) {
                            FanhuaAccent
                        } else {
                            Color.White
                        },
                        style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
                        modifier = Modifier.weight(1f)
                    )
                    if (state.detectorModelId == DetectorModels.CUSTOM_ID) {
                        Icon(
                            imageVector = FanhuaIcons.Check,
                            contentDescription = null,
                            tint = FanhuaAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FanhuaButton(
                text = stringResource(R.string.detector_import),
                onClick = {
                    importLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                },
                style = FanhuaButtonStyle.Outline,
                modifier = Modifier.weight(1f),
                leadingIcon = FanhuaIcons.ArrowDown
            )
            if (!state.detectorReady && downloaded.isEmpty()) {
                FanhuaButton(
                    text = stringResource(R.string.detector_download),
                    onClick = {
                        val target = DetectorModels.default
                        busyModelId = target.id
                        scope.launch {
                            val ok = controller.downloadDetectorModel(target.id)
                            if (!ok) note = context.getString(R.string.detector_download_failed)
                            busyModelId = null
                            refreshTick++
                        }
                    },
                    style = FanhuaButtonStyle.Solid,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        note?.let { text ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = text,
                color = FanhuaAccent,
                style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.detector_download_failed_hint),
            color = Color.White.copy(alpha = 0.62f),
            style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, letterSpacing = 0.sp),
            modifier = Modifier.padding(horizontal = 6.dp)
        )
    }
}

@Composable
private fun ModelRow(
    definition: ModelDefinition,
    isDownloaded: Boolean,
    isActive: Boolean,
    isBusy: Boolean,
    onDownload: () -> Unit,
    onUse: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = isDownloaded) { onUse() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(definition.displayNameRes),
                    color = if (isActive) {
                        FanhuaAccent
                    } else {
                        Color.White
                    },
                    style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp)
                )
                if (isActive) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.detector_model_selected),
                        color = FanhuaAccent,
                        style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, letterSpacing = 0.sp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(FanhuaAccent.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = buildString {
                    append(definition.sizeMb)
                    append(" · ")
                    append(definition.inputSize)
                    append("px · ")
                    append(stringResource(R.string.detector_accuracy))
                    append(" ")
                    append(String.format(java.util.Locale.US, "%.1f", definition.accuracy))
                },
                color = Color.White.copy(alpha = 0.62f),
                style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        when {
            isBusy -> {
                Text(
                    text = stringResource(R.string.detector_downloading),
                    color = FanhuaAccent,
                    style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, letterSpacing = 0.sp)
                )
            }
            isDownloaded -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.detector_model_delete),
                        color = Leica.RedBright,
                        style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, letterSpacing = 0.sp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Leica.RedBright.copy(alpha = 0.14f))
                            .clickable { onDelete() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            else -> {
                Text(
                    text = stringResource(R.string.detector_download),
                    color = Color(0xFF141416),
                    style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, letterSpacing = 0.sp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(FanhuaAccent)
                        .clickable { onDownload() }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
    }
}


/** 字节数 → 人类可读（B / KB / MB）。 */
private fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
}

/** 下载速度 → 人类可读，速度未知时返回「—」。 */
private fun formatSpeed(bytesPerSecond: Long): String = when {
    bytesPerSecond <= 0L -> "—"
    bytesPerSecond < 1024L -> "$bytesPerSecond B/s"
    bytesPerSecond < 1024L * 1024L ->
        String.format(java.util.Locale.US, "%.0f KB/s", bytesPerSecond / 1024.0)
    else -> String.format(java.util.Locale.US, "%.1f MB/s", bytesPerSecond / 1024.0 / 1024.0)
}

/** 按当前速度估算剩余秒数。 */
private fun remainingSeconds(state: com.fanhua.camera.camera.core.CameraUiState): Long {
    val speed = state.detectorDownloadSpeed
    val total = state.detectorTotalBytes
    val done = state.detectorDownloadedBytes
    if (speed <= 0L || total <= done) return 0L
    return (total - done) / speed
}

/** 秒数 → mm:ss。 */
private fun formatDuration(seconds: Long): String {
    if (seconds <= 0L) return "0:00"
    val m = seconds / 60
    val s = seconds % 60
    return String.format(java.util.Locale.US, "%d:%02d", m, s)
}
