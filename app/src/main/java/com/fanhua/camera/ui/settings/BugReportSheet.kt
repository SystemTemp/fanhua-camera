package com.fanhua.camera.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanhua.camera.R
import com.fanhua.camera.ui.common.FanhuaButton
import com.fanhua.camera.ui.common.FanhuaButtonStyle
import com.fanhua.camera.ui.common.FanhuaIcons
import com.fanhua.camera.ui.common.GlassIconButton
import com.fanhua.camera.ui.common.HyperGlassDialog
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Bug 反馈：深色液态玻璃面板与可滚动日志。 */
@Composable
fun BugReportSheet(visible: Boolean, onDismiss: () -> Unit) {
    if (!visible) return
    val context = LocalContext.current
    val deviceInfo = remember { buildDeviceInfo(context) }
    val logText by produceState(initialValue = "loading", key1 = Unit) {
        value = withContext(Dispatchers.IO) { readLogcat() }
    }
    var copied by remember { mutableStateOf(false) }

    HyperGlassDialog(onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(FanhuaIcons.Feedback, null, tint = FanhuaAccent, modifier = Modifier.size(23.dp))
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.bug_feedback), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, modifier = Modifier.weight(1f))
            GlassIconButton(FanhuaIcons.Close, stringResource(R.string.action_close), onDismiss, buttonSize = 36.dp, iconSize = 18.dp)
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.bug_feedback_desc), style = secondaryText())
        Spacer(Modifier.height(16.dp))
        BlockLabel(stringResource(R.string.device_info))
        Spacer(Modifier.height(8.dp))
        LogBlock(deviceInfo, Modifier.heightIn(max = 140.dp))
        Spacer(Modifier.height(16.dp))
        BlockLabel(stringResource(R.string.app_log))
        Spacer(Modifier.height(8.dp))
        LogBlock(logText, Modifier.heightIn(max = 200.dp))
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FanhuaButton(
                text = if (copied) stringResource(R.string.copied) else stringResource(R.string.copy_log),
                onClick = {
                    val clip = ClipData.newPlainText("FanhuaCameraLog", buildReport(deviceInfo, logText))
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
                    copied = true
                    Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                },
                style = FanhuaButtonStyle.Solid,
                modifier = Modifier.weight(1f)
            )
            FanhuaButton(
                text = stringResource(R.string.report_issue),
                onClick = { openUrl(context, "https://github.com/SystemTemp/fanhua-camera/issues/new") },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().continuousClip(16.dp).background(Color.White.copy(alpha = 0.06f))
                .continuousBorder(0.7.dp, Color.White.copy(alpha = 0.10f), 16.dp)
                .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.author), style = secondaryText())
            Spacer(Modifier.width(10.dp))
            Text("SystemTemp", style = secondaryText().copy(color = Color.White))
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(R.string.open_homepage), color = FanhuaAccent, fontSize = 12.sp, letterSpacing = 0.sp,
                modifier = Modifier.clickable { openUrl(context, "https://github.com/SystemTemp") }.padding(10.dp)
            )
        }
    }
}

private fun secondaryText() = TextStyle(color = Color.White.copy(alpha = 0.62f), fontSize = 13.sp, lineHeight = 19.sp, letterSpacing = 0.sp)

@Composable
private fun BlockLabel(text: String) {
    Text(text, color = FanhuaAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp)
}

@Composable
private fun LogBlock(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().continuousClip(16.dp).background(Color.Black.copy(alpha = 0.26f))
            .continuousBorder(0.7.dp, Color.White.copy(alpha = 0.10f), 16.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text,
            color = Color.White.copy(alpha = 0.58f),
            fontSize = 11.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        )
    }
}

private fun buildDeviceInfo(context: Context): String = buildString {
    appendLine("App: " + context.getString(R.string.app_name))
    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
    appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    appendLine("Build: ${Build.DISPLAY}")
}

private fun readLogcat(maxLines: Int = 400): String = try {
    val process = ProcessBuilder("logcat", "-d", "-t", maxLines.toString(), "--pid=${Process.myPid()}")
        .redirectErrorStream(true).start()
    val text = process.inputStream.bufferedReader().readText()
    process.destroy()
    text.ifBlank { "no log entries" }
} catch (e: Exception) {
    "logcat unavailable: ${e.message}"
}

private fun buildReport(deviceInfo: String, logText: String): String = buildString {
    appendLine("=== FanhuaCamera Bug Report ===")
    appendLine(deviceInfo)
    appendLine("--- logcat (this app) ---")
    append(logText)
}

private fun openUrl(context: Context, url: String) {
    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    catch (e: Exception) { Toast.makeText(context, url, Toast.LENGTH_LONG).show() }
}
