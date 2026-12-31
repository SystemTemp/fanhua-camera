package com.fanhua.camera.ui.onboarding

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fanhua.camera.R
import com.fanhua.camera.camera.core.CameraController
import com.fanhua.camera.camera.core.CameraUiState
import com.fanhua.camera.camera.core.PhotoAspect
import com.fanhua.camera.camera.core.WatermarkMode
import com.fanhua.camera.camera.filters.FilterPreset
import com.fanhua.camera.data.SettingsRepository
import com.fanhua.camera.ui.common.FanhuaIcons
import com.fanhua.camera.ui.theme.FanhuaAccent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val STEP_COUNT = 6

/**
 * 六步首次引导：语言 → 隐私声明 → 权限与开源声明 → 启动页 → 基础设置（画幅/滤镜/水印）
 * → 拍摄增强（超分/AI 构图/辅助线）。完成后写入 onboardingCompleted 并进入 Hero 首页。
 */
@Composable
fun OnboardingFlow(
    controller: CameraController,
    repository: SettingsRepository,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    initialStep: Int = 0
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableIntStateOf(initialStep.coerceIn(0, STEP_COUNT - 1)) }

    val transition = rememberInfiniteTransition(label = "onboardingGlow")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(12000, easing = LinearEasing)),
        label = "onboardingGlowPhase"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF07070A))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawOnboardingGlow(phase)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            // 顶部：步骤计数 + 进度条
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "0${step + 1} / 0$STEP_COUNT",
                    color = Color.White.copy(alpha = 0.55f),
                    style = TextStyle(fontSize = 12.sp, letterSpacing = 2.sp)
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "繁花一瞬",
                    color = Color.White.copy(alpha = 0.55f),
                    style = TextStyle(fontSize = 12.sp, letterSpacing = 2.sp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(STEP_COUNT) { i ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (i <= step) FanhuaAccent else Color.White.copy(alpha = 0.14f)
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220)) { -it / 4 } + fadeOut(tween(180)))
                },
                label = "onboardingStep"
            ) { current ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    when (current) {
                        0 -> LanguageStep()
                        1 -> DeclarationStep()
                        2 -> PermissionStep()
                        3 -> SplashStep(repository = repository)
                        4 -> BasicsStep(controller = controller, state = state)
                        else -> EnhanceStep(controller = controller, state = state)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 底部导航
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { step -= 1 }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = FanhuaIcons.ArrowLeft,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "上一步",
                                color = Color.White.copy(alpha = 0.72f),
                                style = TextStyle(fontSize = 14.sp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(FanhuaAccent)
                        .clickable {
                            if (step >= STEP_COUNT - 1) {
                                scope.launch {
                                    repository.setOnboardingCompleted(true)
                                    onDone()
                                }
                            } else {
                                step += 1
                            }
                        }
                        .padding(horizontal = 26.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (step >= STEP_COUNT - 1) "开始拍摄" else "下一步",
                            color = Color(0xFF141416),
                            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 2.sp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = FanhuaIcons.ArrowRight,
                            contentDescription = null,
                            tint = Color(0xFF141416),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/* ───────────────────────── Step 1 · 语言 ───────────────────────── */

private data class LangOption(val label: String, val tag: String?)

private val LANGUAGE_OPTIONS = listOf(
    LangOption("跟随系统", null),
    LangOption("简体中文", "zh-CN"),
    LangOption("繁體中文", "zh-TW"),
    LangOption("English", "en"),
    LangOption("日本語", "ja"),
    LangOption("한국어", "ko"),
    LangOption("Español", "es"),
    LangOption("Français", "fr"),
    LangOption("Deutsch", "de"),
    LangOption("Русский", "ru")
)

@Composable
private fun LanguageStep() {
    val currentTag = remember {
        AppCompatDelegate.getApplicationLocales().toLanguageTags().takeIf { it.isNotEmpty() }
    }
    var selectedTag by rememberSaveable { mutableStateOf(currentTag) }

    StepTitle(title = "语言", subtitle = "选择应用界面语言，之后可在系统设置中随时更改")
    Spacer(modifier = Modifier.height(18.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LANGUAGE_OPTIONS.forEach { option ->
            val selected = selectedTag == option.tag
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (selected) FanhuaAccent.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.05f)
                    )
                    .border(
                        width = 1.dp,
                        color = if (selected) FanhuaAccent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable {
                        selectedTag = option.tag
                        val locales = if (option.tag == null) {
                            LocaleListCompat.getEmptyLocaleList()
                        } else {
                            LocaleListCompat.forLanguageTags(option.tag)
                        }
                        AppCompatDelegate.setApplicationLocales(locales)
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = option.label,
                    color = Color.White.copy(alpha = if (selected) 1f else 0.86f),
                    style = TextStyle(fontSize = 15.sp)
                )
                Spacer(modifier = Modifier.weight(1f))
                if (selected) {
                    Icon(
                        imageVector = FanhuaIcons.Check,
                        contentDescription = null,
                        tint = FanhuaAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/* ───────────────────────── Step 2 · 声明 ───────────────────────── */

@Composable
private fun DeclarationStep() {
    StepTitle(title = "声明", subtitle = "在开始之前，请了解我们如何对待你的数据")
    Spacer(modifier = Modifier.height(18.dp))
    InfoCard("不收集任何数据", "没有统计 SDK，不联网上报使用行为；拍摄、滤镜与构图全部在本机完成。")
    InfoCard("无广告 · 无追踪", "没有广告、没有用户画像、没有第三方追踪器。")
    InfoCard("照片只存在你的手机", "照片与视频保存在本机相册，不会上传到任何服务器。")
    InfoCard("开源透明", "源码公开托管于 GitHub / Gitee，欢迎任何人审查。")
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "点击「下一步」即表示你已阅读并同意上述声明。",
        color = Color.White.copy(alpha = 0.42f),
        style = TextStyle(fontSize = 12.sp)
    )
}

/* ───────────────────────── Step 3 · 权限与开源 ───────────────────────── */

@Composable
private fun PermissionStep() {
    StepTitle(title = "权限与开源", subtitle = "我们只申请必要的权限，且仅在使用时生效")
    Spacer(modifier = Modifier.height(18.dp))
    InfoCard("相机", "用于取景与拍照、录像。仅在进入相机页且你授权后使用。")
    InfoCard("麦克风", "用于录制带声音的视频。仅录像时使用。")
    InfoCard("照片与视频", "用于浏览相册与保存成片；Android 13 及以上使用系统照片选择器。")
    InfoCard("网络", "仅用于检查应用更新与下载 AI 构图模型。")
    Spacer(modifier = Modifier.height(8.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Column {
            Text(
                text = "开源声明",
                color = Color.White,
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "繁花一瞬 · Fanhua Camera\n主仓库：GitHub SystemTemp/fanhua-camera\n镜像：Gitee TDSI/fanhua-camera\n界面动效参考 HyperOS 与 Liquid Glass 开源实现",
                color = Color.White.copy(alpha = 0.62f),
                style = TextStyle(fontSize = 12.sp, lineHeight = 19.sp)
            )
        }
    }
}

/* ───────────────────────── Step 4 · 启动页 ───────────────────────── */

@Composable
private fun SplashStep(repository: SettingsRepository) {
    val scope = rememberCoroutineScope()
    var splashEnabled by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        splashEnabled = repository.settings.first().splashEnabled
    }
    val transition = rememberInfiniteTransition(label = "splashPreview")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "splashPreviewPhase"
    )

    StepTitle(title = "启动页", subtitle = "光场入场动画会在每次冷启动时播放")
    Spacer(modifier = Modifier.height(18.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        listOf(FanhuaAccent.copy(alpha = 0.55f), Color(0xFFD97757), Color(0xFFFBDCCA))
                    )
                )
        )
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "繁花一瞬",
                color = Color(0xFF5E3B2F),
                style = TextStyle(
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.sp
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "光场入场预览",
                color = Color.White.copy(alpha = 0.55f),
                style = TextStyle(fontSize = 11.sp, letterSpacing = 2.sp)
            )
        }
    }
    Spacer(modifier = Modifier.height(18.dp))
    ToggleRow(
        title = "每次启动播放光场入场",
        subtitle = "首次启动始终会播放；关闭后下次启动直接进入首页",
        checked = splashEnabled,
        onCheckedChange = { value ->
            splashEnabled = value
            scope.launch { repository.setSplashEnabled(value) }
        }
    )
}

/* ───────────────────────── Step 5 · 基础设置（画幅/滤镜/水印） ───────────────────────── */

@Composable
private fun BasicsStep(controller: CameraController, state: CameraUiState) {
    StepTitle(title = "基础设置", subtitle = "先选好默认拍摄偏好，之后可在相机顶栏与设置中修改")
    Spacer(modifier = Modifier.height(18.dp))

    SectionLabel("默认画幅")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        PhotoAspect.entries.forEach { aspect ->
            SelectChip(
                label = stringResource(aspect.labelRes),
                selected = state.photoAspect == aspect,
                onClick = { controller.setPhotoAspect(aspect) }
            )
        }
    }

    Spacer(modifier = Modifier.height(20.dp))
    SectionLabel("默认滤镜")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        FilterPreset.entries.forEach { preset ->
            SelectChip(
                label = stringResource(preset.labelRes),
                selected = state.preset == preset,
                onClick = { controller.setPreset(preset) }
            )
        }
    }

    Spacer(modifier = Modifier.height(20.dp))
    SectionLabel("水印")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WatermarkMode.entries.forEach { mode ->
            SelectChip(
                label = stringResource(mode.labelRes),
                selected = state.watermarkMode == mode,
                onClick = { controller.setWatermarkMode(mode) }
            )
        }
    }
}

/* ───────────────────────── Step 6 · 拍摄增强 ───────────────────────── */

@Composable
private fun EnhanceStep(controller: CameraController, state: CameraUiState) {
    StepTitle(title = "拍摄增强", subtitle = "按需开启，之后可在设置中随时调整")
    Spacer(modifier = Modifier.height(18.dp))
    ToggleRow(
        title = "4K 超分",
        subtitle = "EASU 上采样 + RCAS 锐化，1080p 实时采集输出更清晰的成片",
        checked = state.superResEnabled,
        onCheckedChange = { controller.setSuperResEnabled(it) }
    )
    ToggleRow(
        title = "AI 自动构图",
        subtitle = "识别主体并给出构图建议，首次使用需下载检测模型",
        checked = state.autoCompositionEnabled,
        onCheckedChange = { controller.setAutoCompositionEnabled(it) }
    )
    ToggleRow(
        title = "网格线",
        subtitle = "九宫格辅助线，帮助对齐地平线与主体",
        checked = state.gridEnabled,
        onCheckedChange = { controller.setGridEnabled(it) }
    )
    ToggleRow(
        title = "水平仪",
        subtitle = "横握时提示画面是否水平",
        checked = state.horizonEnabled,
        onCheckedChange = { controller.setHorizonEnabled(it) }
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "全部完成。点击「开始拍摄」进入繁花一瞬。",
        color = Color.White.copy(alpha = 0.42f),
        style = TextStyle(fontSize = 12.sp)
    )
}

/* ───────────────────────── 通用组件 ───────────────────────── */

@Composable
private fun StepTitle(title: String, subtitle: String) {
    Column {
        Text(
            text = title,
            color = Color.White,
            style = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Light, letterSpacing = 3.sp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            color = Color.White.copy(alpha = 0.58f),
            style = TextStyle(fontSize = 13.sp, lineHeight = 20.sp)
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = Color.White.copy(alpha = 0.72f),
        style = TextStyle(fontSize = 13.sp, letterSpacing = 1.sp)
    )
    Spacer(modifier = Modifier.height(10.dp))
}

@Composable
private fun InfoCard(title: String, body: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Column {
            Text(
                text = title,
                color = Color.White,
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = body,
                color = Color.White.copy(alpha = 0.62f),
                style = TextStyle(fontSize = 12.sp, lineHeight = 19.sp)
            )
        }
    }
}

@Composable
private fun SelectChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) FanhuaAccent else Color.White.copy(alpha = 0.08f))
            .border(
                width = 1.dp,
                color = if (selected) FanhuaAccent else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF141416) else Color.White.copy(alpha = 0.82f),
            style = TextStyle(fontSize = 13.sp),
            maxLines = 1
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.58f),
                style = TextStyle(fontSize = 12.sp, lineHeight = 18.sp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF141416),
                checkedTrackColor = FanhuaAccent,
                uncheckedThumbColor = Color.White.copy(alpha = 0.72f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

/** 引导页背景：深色底 + 缓慢漂移的暖铜 / 琥珀金光晕。 */
private fun DrawScope.drawOnboardingGlow(phase: Float) {
    drawRect(color = Color(0xFF07070A))
    val w = size.width
    val h = size.height
    val a = phase * 2f * PI.toFloat()

    fun blob(cx: Float, cy: Float, radius: Float, color: Color, alpha: Float) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                center = Offset(cx, cy),
                radius = radius
            ),
            radius = radius,
            center = Offset(cx, cy)
        )
    }

    blob(
        cx = w * (0.16f + 0.14f * sin(a)),
        cy = h * (0.12f + 0.06f * cos(a)),
        radius = w * 0.85f,
        color = Color(0xFFB87333),
        alpha = 0.28f
    )
    blob(
        cx = w * (0.86f + 0.10f * cos(a * 0.8f)),
        cy = h * (0.34f + 0.08f * sin(a * 1.2f)),
        radius = w * 0.72f,
        color = FanhuaAccent,
        alpha = 0.16f
    )
    blob(
        cx = w * (0.50f + 0.16f * sin(a * 0.7f + 1f)),
        cy = h * (0.88f + 0.05f * cos(a)),
        radius = w * 1.0f,
        color = Color(0xFF43101B),
        alpha = 0.55f
    )
}
