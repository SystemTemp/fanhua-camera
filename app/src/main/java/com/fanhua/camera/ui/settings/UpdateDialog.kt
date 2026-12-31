package com.fanhua.camera.ui.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanhua.camera.R
import com.fanhua.camera.data.UpdateManager
import com.fanhua.camera.ui.common.FanhuaButton
import com.fanhua.camera.ui.common.FanhuaButtonStyle
import com.fanhua.camera.ui.common.FanhuaIcons
import com.fanhua.camera.ui.common.HyperGlassDialog
import com.fanhua.camera.ui.common.WaveProgressBar
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousClip
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class Available(val info: UpdateManager.UpdateInfo) : UpdateUiState
    data object Latest : UpdateUiState
    data object Failed : UpdateUiState
    data class Downloading(val progress: Int, val speedBytesPerSec: Long) : UpdateUiState
    data class Ready(val file: File) : UpdateUiState
}

class UpdateController(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val manager = UpdateManager(context)
    var state by mutableStateOf<UpdateUiState>(UpdateUiState.Idle)
        private set

    val currentVersion: String
        get() = manager.currentVersionName()

    fun check(silent: Boolean = false) {
        if (state == UpdateUiState.Checking) return
        scope.launch {
            state = UpdateUiState.Checking
            val info = manager.checkLatest()
            state = when {
                info == null -> {
                    if (!silent) toast(R.string.update_failed)
                    UpdateUiState.Failed
                }
                !manager.hasUpdate(info) -> {
                    if (!silent) toast(R.string.update_latest)
                    UpdateUiState.Latest
                }
                else -> UpdateUiState.Available(info)
            }
        }
    }

    fun download() {
        val info = (state as? UpdateUiState.Available)?.info ?: return
        scope.launch {
            state = UpdateUiState.Downloading(0, 0L)
            var lastBytes = 0L
            var lastTime = 0L
            var avgSpeed = 0L
            var samples = 0
            val file = manager.download(info) { progress ->
                val now = System.currentTimeMillis()
                if (lastTime > 0) {
                    val dt = (now - lastTime).coerceAtLeast(1L)
                    val instant = ((progress.downloadedBytes - lastBytes) * 1000L) / dt
                    avgSpeed = if (samples == 0) instant else (avgSpeed * 3 + instant) / 4
                    samples++
                }
                lastBytes = progress.downloadedBytes
                lastTime = now
                state = UpdateUiState.Downloading(progress.progressPercent, avgSpeed)
            }
            state = if (file != null) {
                UpdateUiState.Ready(file)
            } else {
                toast(R.string.download_failed)
                UpdateUiState.Failed
            }
        }
    }

    fun install() {
        val file = (state as? UpdateUiState.Ready)?.file ?: return
        if (manager.needsInstallPermission()) {
            manager.requestInstallPermission()
            toast(R.string.install_permission_hint)
            return
        }
        if (manager.install(file)) {
            state = UpdateUiState.Idle
        } else {
            toast(R.string.update_failed)
        }
    }

    fun dismiss() {
        state = UpdateUiState.Idle
    }

    private fun toast(resId: Int) {
        try {
            Toast.makeText(context, context.getString(resId), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
        }
    }
}

@Composable
fun UpdateDialog(
    state: UpdateUiState,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        is UpdateUiState.Available -> UpdateCard(
            title = stringResource(R.string.update_available),
            message = "v${state.info.versionName.removePrefix("v")}",
            details = state.info.notes.ifBlank { stringResource(R.string.update_available) },
            confirmText = stringResource(R.string.download_update),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = onDownload,
            onDismiss = onDismiss
        )

        is UpdateUiState.Downloading -> HyperGlassDialog(
            onDismiss = { },
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ) {
            UpdateDialogHeader(
                title = stringResource(R.string.downloading),
                subtitle = null
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${state.progress}%",
                    color = FanhuaAccent,
                    style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = formatSpeed(state.speedBytesPerSec),
                    color = Color.White.copy(alpha = 0.62f),
                    style = TextStyle(fontSize = 12.sp, letterSpacing = 0.sp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            val animated by animateFloatAsState(
                targetValue = state.progress / 100f,
                animationSpec = tween(durationMillis = 300),
                label = "updateProgress"
            )
            WaveProgressBar(
                progress = animated,
                modifier = Modifier.fillMaxWidth(),
                height = 6.dp,
                color = FanhuaAccent,
                trackColor = Color.White.copy(alpha = 0.12f)
            )
        }

        is UpdateUiState.Ready -> UpdateCard(
            title = stringResource(R.string.download_done),
            message = stringResource(R.string.install_update),
            details = null,
            confirmText = stringResource(R.string.install_update),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = onInstall,
            onDismiss = onDismiss
        )

        else -> {
        }
    }
}

/** 液态玻璃更新卡片：标题 + 版本号 + 更新说明 + 胶囊按钮。 */
@Composable
private fun UpdateCard(
    title: String,
    message: String,
    details: String?,
    confirmText: String,
    dismissText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    HyperGlassDialog(onDismiss = onDismiss) {
        UpdateDialogHeader(title = title, subtitle = message)
        if (!details.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .continuousClip(16.dp)
                    .background(Color.White.copy(alpha = 0.05f))
                    .continuousBorder(0.7.dp, Color.White.copy(alpha = 0.10f), 16.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = details,
                    color = Color.White.copy(alpha = 0.78f),
                    style = TextStyle(fontSize = 13.sp, lineHeight = 20.sp, letterSpacing = 0.sp)
                )
            }
        }
        Spacer(modifier = Modifier.height(22.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FanhuaButton(dismissText, onDismiss, modifier = Modifier.weight(1f))
            FanhuaButton(confirmText, onConfirm, modifier = Modifier.weight(1f), style = FanhuaButtonStyle.Solid)
        }
    }
}

@Composable
private fun UpdateDialogHeader(title: String, subtitle: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .continuousClip(20.dp)
                .background(FanhuaAccent.copy(alpha = 0.15f))
                .continuousBorder(0.8.dp, FanhuaAccent.copy(alpha = 0.35f), 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = FanhuaIcons.Refresh,
                contentDescription = null,
                tint = FanhuaAccent,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                style = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = FanhuaAccent,
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp)
                )
            }
        }
    }
}

/** 字节/秒 → 人类可读；速度为 0 时返回占位符「—」。 */
private fun formatSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return "—"
    val mb = bytesPerSec / 1_000_000.0
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB/s", mb)
    } else {
        String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024.0)
    }
}
