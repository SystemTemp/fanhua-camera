package com.fanhua.camera.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fanhua.camera.R
import com.fanhua.camera.camera.core.CameraController
import com.fanhua.camera.data.SettingsRepository
import com.fanhua.camera.data.LocaleManager
import com.fanhua.camera.camera.core.CameraUiState
import com.fanhua.camera.camera.core.CapabilityProbe
import com.fanhua.camera.camera.core.CaptureMode
import com.fanhua.camera.camera.core.SuperMoonMode
import com.fanhua.camera.camera.core.FlashMode
import com.fanhua.camera.camera.core.WatermarkMode
import com.fanhua.camera.camera.core.PhotoAspect
import com.fanhua.camera.ui.camera.BottomControls
import com.fanhua.camera.ui.camera.CompositionGuideOverlay
import com.fanhua.camera.ui.camera.CompositionGuidePicker
import com.fanhua.camera.ui.camera.TopBar
import com.fanhua.camera.ui.camera.Viewfinder
import com.fanhua.camera.ui.common.FanhuaButton
import com.fanhua.camera.ui.common.FanhuaButtonStyle
import com.fanhua.camera.ui.common.FanhuaIcons
import com.fanhua.camera.ui.common.GlassIconButton
import com.fanhua.camera.ui.gallery.GallerySheet
import com.fanhua.camera.ui.hero.HeroPage
import com.fanhua.camera.ui.navigation.HyperOsPageTransition
import com.fanhua.camera.ui.onboarding.LightFieldPage
import com.fanhua.camera.ui.onboarding.OnboardingFlow
import com.fanhua.camera.ui.settings.BugReportSheet
import com.fanhua.camera.ui.settings.SettingsSheet
import com.fanhua.camera.ui.settings.UpdateController
import com.fanhua.camera.ui.settings.UpdateDialog
import com.fanhua.camera.ui.theme.FanhuaGold
import com.fanhua.camera.ui.theme.FanhuaInk
import com.fanhua.camera.ui.theme.FanhuaOutline
import com.fanhua.camera.ui.theme.FanhuaRose
import com.fanhua.camera.ui.theme.FanhuaStroke
import com.fanhua.camera.ui.theme.FanhuaText
import com.fanhua.camera.ui.theme.FanhuaTextDim
import com.fanhua.camera.ui.theme.Leica
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.fanhua.camera.ui.liquid.liquidSurface
import com.fanhua.camera.ui.liquid.LiquidGlassIconButton
import com.fanhua.camera.ui.liquid.LocalGlassBackdrop
import com.fanhua.camera.ui.liquid.rememberAmbientGlassBackdrop
import com.fanhua.camera.ui.liquid.rememberViewfinderGlassBackdrop
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import com.fanhua.camera.ui.common.IndeterminateWaveBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class AppPage { LIGHT_FIELD, ONBOARDING, HERO, CAMERA }

/**
 * 应用根：
 * - 首次启动：Pexiov 风格暖光开场（点击玻璃圆钮展开语言选择）→ 后续引导 → Hero 首页 ↔ 相机页；
 * - 已完成引导：开启「启动时播放」时先播暖光开场（点圆钮直接进 Hero，不进引导），否则直接 Hero 首页。
 * Hero ↔ 相机使用澎湃 OS（HyperOS）风格翻页切换；未进入相机页时不触发相机初始化与权限请求。
 */
@Composable
fun FanhuaCameraApp(controller: CameraController) {
    val context = LocalContext.current
    val repository = remember { SettingsRepository(context) }
    var initialSettings by remember { mutableStateOf<com.fanhua.camera.data.AppSettings?>(null) }
    // null = 还在读取引导/启动页设置，先显示纯黑避免闪屏
    var initialPage by remember { mutableStateOf<AppPage?>(null) }
    LaunchedEffect(Unit) {
        val s = repository.settings.first()
        initialSettings = s
        initialPage = when {
            !s.onboardingCompleted && s.onboardingStarted -> AppPage.ONBOARDING
            !s.onboardingCompleted -> AppPage.LIGHT_FIELD
            s.splashEnabled -> AppPage.LIGHT_FIELD
            else -> AppPage.HERO
        }
    }
    val page = initialPage ?: return Box(modifier = Modifier.fillMaxSize().background(FanhuaInk))

    var current by rememberSaveable(page) { mutableStateOf(page) }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = current == AppPage.CAMERA) {
        current = AppPage.HERO
    }
    BackHandler(enabled = current == AppPage.ONBOARDING) {
        // 引导中返回：退回启动页
        current = AppPage.LIGHT_FIELD
    }

    HyperOsPageTransition(
        targetState = current,
        modifier = Modifier.fillMaxSize(),
        direction = { from, to -> if (to.ordinal > from.ordinal) 1 else -1 }
    ) { target ->
        when (target) {
            AppPage.LIGHT_FIELD -> LightFieldPage(
            expandOnTap = initialSettings?.onboardingCompleted == false,
            onNext = {
                val firstRun = initialSettings?.onboardingCompleted == false
                scope.launch {
                    repository.setOnboardingStarted(true)
                    if (firstRun) repository.setOnboardingInitialStep(0)
                }
                current = if (firstRun) AppPage.ONBOARDING else AppPage.HERO
            },
            onLanguageSelected = { tag ->
                // 先落盘引导进度，再切语言；切语言会重建 Activity，重建后直接进入引导第 2 步
                scope.launch {
                    repository.setOnboardingInitialStep(1)
                    repository.setOnboardingStarted(true)
                    LocaleManager.apply(context, tag)
                    current = AppPage.ONBOARDING
                }
            },
            onBackToHost = if (initialSettings?.onboardingCompleted == true) {
                { current = AppPage.HERO }
            } else null
        )
            AppPage.ONBOARDING -> OnboardingFlow(
                controller = controller,
                repository = repository,
                onDone = { current = AppPage.HERO },
                initialStep = initialSettings?.onboardingInitialStep ?: 0
            )
            AppPage.HERO -> HeroPage(onEnter = { current = AppPage.CAMERA })
            AppPage.CAMERA -> CameraScreen(controller, onBack = { current = AppPage.HERO })
        }
    }
}

@Composable
private fun CameraScreen(controller: CameraController, onBack: (() -> Unit)? = null) {
    val state by controller.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // 界面锁定竖屏：布局永远用竖排结构，不再读系统横竖屏配置。
    // 横握手机时由 OrientationTracker 感知物理朝向，只旋转文字。
    val orientationTracker = remember(context) { OrientationTracker(context) }
    val deviceAngle by orientationTracker.angle.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { orientationTracker.start() }
    DisposableEffect(Unit) {
        onDispose { orientationTracker.stop() }
    }
    val capability = remember {
        CapabilityProbe(context).probe(CameraSelector.LENS_FACING_BACK)
    }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showGallery by rememberSaveable { mutableStateOf(false) }
    var showBugReport by rememberSaveable { mutableStateOf(false) }
    // 启动动画至少展示 1.2 秒，否则相机 ready 太快会让动画一闪而过甚至看不到
    var splashMinElapsed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(1200)
        splashMinElapsed = true
    }
    var controlsVisible by rememberSaveable { mutableStateOf(true) }

    val scope = rememberCoroutineScope()
    val updateController = remember { UpdateController(context, scope) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        controller.onPermissionResult(result[Manifest.permission.CAMERA] == true)
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            controller.onPermissionResult(true)
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
        updateController.check(silent = true)
    }

    // 非全屏独立取景框布局（绝不遮挡取景框）：
    // 顶栏、参数信息条、状态提示、底部控制台全部放在取景框外的深色背景上；
    // 中间是一块按当前画幅比例居中的独立取景框，框内只有画面与构图辅助线。
    // 同时提供 ViewfinderGlassBackdrop，让框外液态玻璃能折射取景画面边缘色彩。
    val previewRectState = remember { mutableStateOf(Rect.Zero) }
    val vfBackdrop = rememberViewfinderGlassBackdrop(previewRectState)
    val captureQuiet = state.busy || state.countdownRemaining > 0
    CompositionLocalProvider(LocalGlassBackdrop provides vfBackdrop) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF07080A))) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                // 顶部独立工具栏 + 取景框外信息条（都在深色背景上，不占取景画面）
                AnimatedVisibility(
                    visible = controlsVisible && !captureQuiet,
                    enter = fadeIn(animationSpec = tween(180)),
                    exit = fadeOut(animationSpec = tween(160)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        TopBar(
                            state = state,
                            deviceAngle = deviceAngle,
                            onFlashToggle = {
                                if (state.frontCamera) {
                                    controller.setTorchEnabled(!state.torchEnabled)
                                } else {
                                    val next = when (state.flashMode) {
                                        FlashMode.AUTO -> FlashMode.ON
                                        FlashMode.ON -> FlashMode.OFF
                                        FlashMode.OFF -> FlashMode.AUTO
                                    }
                                    controller.setFlashMode(next)
                                }
                            },
                            onTorchToggle = { controller.setTorchEnabled(!state.torchEnabled) },
                            onAspectToggle = {
                                val next = when (state.photoAspect) {
                                    PhotoAspect.RATIO_4_3 -> PhotoAspect.RATIO_16_9
                                    PhotoAspect.RATIO_16_9 -> PhotoAspect.RATIO_1_1
                                    PhotoAspect.RATIO_1_1 -> PhotoAspect.FULL
                                    PhotoAspect.FULL -> PhotoAspect.RATIO_4_3
                                }
                                controller.setPhotoAspect(next)
                            },
                            onAutoCompositionToggle = { controller.applyAutoComposition() },
                            onSuperResToggle = { controller.setSuperResEnabled(!state.superResEnabled) },
                            onSettings = { showSettings = true },
                            onHideControls = { controlsVisible = false },
                            onBack = onBack,
                            onGridToggle = { controller.setGridEnabled(!state.gridEnabled) }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(state.photoAspect.labelRes) + "  ·  " + stringResource(state.preset.labelRes),
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            if (state.moonDetected && state.superMoonMode == SuperMoonMode.AUTO) {
                                Text(
                                    text = stringResource(R.string.supermoon_badge),
                                    color = FanhuaAccent,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(end = 10.dp)
                                )
                            }
                            if (state.recording) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 10.dp)) {
                                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(Leica.RedBright))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(text = "REC", color = Leica.RedBright, fontSize = 11.sp)
                                }
                            }
                            if (state.watermarkMode != WatermarkMode.OFF) {
                                Text(
                                    text = if (state.watermarkMode == WatermarkMode.FRAME) stringResource(R.string.watermark_frame) else stringResource(R.string.watermark_embedded),
                                    color = FanhuaAccent.copy(alpha = 0.9f),
                                    fontSize = 10.sp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            if (state.timerSeconds > 0) {
                                Text(
                                    text = "${state.timerSeconds}s",
                                    color = FanhuaAccent,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                // 独立取景框：竖屏宽/高比 = 1 / PhotoAspect.ratio（FULL 铺满可用区域，不裁切）
                BoxWithConstraints(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val portraitRatio = if (state.photoAspect.isFull) {
                        maxWidth.value / maxHeight.value
                    } else {
                        1f / state.photoAspect.ratio
                    }
                    val targetW = minOf(maxWidth - 16.dp, maxHeight * portraitRatio)
                    val targetH = targetW / portraitRatio
                    val animW by animateDpAsState(
                        targetValue = targetW,
                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
                        label = "finderWidth"
                    )
                    val animH by animateDpAsState(
                        targetValue = targetH,
                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
                        label = "finderHeight"
                    )
                    Box(
                        modifier = Modifier
                            .size(animW, animH)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                    ) {
                        Viewfinder(
                            controller = controller,
                            state = state,
                            modifier = Modifier.fillMaxSize(),
                            glassBackdrop = vfBackdrop,
                            onPreviewRectChanged = { rect -> previewRectState.value = rect }
                        )
                        CompositionGuideOverlay(
                            guideId = state.compositionGuideId,
                            alpha = state.compositionGuideAlpha,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // 取景框下方的独立状态提示槽（黑底区域，永远不压取景框）
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .padding(bottom = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    StatusOverlay(
                        messageRes = state.statusMessage?.resId,
                        isError = state.statusMessage?.isError == true
                    )
                }

                // 底部控制区：独立深色区域，不遮挡取景框
                AnimatedVisibility(
                    visible = controlsVisible && !captureQuiet,
                    enter = fadeIn(animationSpec = tween(180)),
                    exit = fadeOut(animationSpec = tween(160)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BottomControls(
                        controller = controller,
                        state = state,
                        deviceAngle = deviceAngle,
                        onOpenGallery = { showGallery = true },
                        onOpenSettings = { showSettings = true }
                    )
                }

                // 隐藏控件后只在取景框下方保留一条黑底恢复栏，取景画面依然 0 遮挡
                if (!controlsVisible && !captureQuiet) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LiquidGlassIconButton(
                            icon = FanhuaIcons.Visibility,
                            contentDescription = stringResource(R.string.show_controls),
                            onClick = { controlsVisible = true },
                            backdrop = vfBackdrop,
                            buttonSize = 42.dp,
                            iconSize = 19.dp
                        )
                    }
                }
            }
        // 构图模板选择面板：从底部弹出，盖住底部控制区
        AnimatedVisibility(
            visible = state.compositionPickerVisible,
            enter = fadeIn(animationSpec = tween(160)),
            exit = fadeOut(animationSpec = tween(140)),
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding()
        ) {
            CompositionGuidePicker(
                selectedId = state.compositionGuideId,
                autoCompositionEnabled = state.autoCompositionEnabled,
                alpha = state.compositionGuideAlpha,
                onSelect = controller::setCompositionGuide,
                onAlphaChange = controller::setCompositionGuideAlpha,
                onClose = { controller.setCompositionPickerVisible(false) },
                onAutoComposition = { controller.applyAutoComposition() }
            )
        }

        // 启动动画放在最上层（在所有控件之后绘制），避免被滤镜条等控件遮挡
        val showSplash = state.permissionGranted &&
            state.cameraAvailable &&
            (!state.ready || !splashMinElapsed)
        if (showSplash) {
            CameraStartingOverlay(modifier = Modifier.fillMaxSize().zIndex(10f))
        }

        CountdownOverlay(
            remaining = state.countdownRemaining,
            onCancel = controller::cancelCountdown,
            modifier = Modifier.fillMaxSize()
        )

        CaptureFlash(
            captureCount = state.captureCount,
            modifier = Modifier.fillMaxSize()
        )

        if (!state.permissionGranted) {
            PermissionGate(
                onRequest = {
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                    )
                }
            )
        }
    }
    }

    SettingsSheet(
        visible = showSettings,
        controller = controller,
        capability = capability,
        onBugReport = { showBugReport = true },
        onDismiss = { showSettings = false }
    )

    GallerySheet(
        visible = showGallery,
        controller = controller,
        onDismiss = { showGallery = false }
    )

    BugReportSheet(
        visible = showBugReport,
        onDismiss = { showBugReport = false }
    )

    UpdateDialog(
        state = updateController.state,
        onDownload = updateController::download,
        onInstall = updateController::install,
        onDismiss = updateController::dismiss
    )
}

/**
 * 实时取景水印标识：真实徕卡红圆标 + 一轮参数小字。
 *
 * 徕卡圆标用 APK 内提取的原图 `wm_leica.webp`（240×240，红底白字），
 * 下方是当前滤镜 / 画幅 / 机型信息，模拟徕卡一瞬取景时左下的品牌标识区。
 * 该标识只做视觉提示，不写入照片；照片水印由 WatermarkRenderer 处理。
 *
 * 界面锁定竖屏后控件位置不再变化；横握设备时把文字条绕自身中心
 * 旋转 [textRotation] 度（由物理朝向决定），圆标保持正立。
 */
@Composable
private fun LeicaBadge(
    modifier: Modifier = Modifier,
    filterName: String? = null,
    /** 文字条旋转角：0 / -90 / 90 / 180，来自 OrientationTracker 的量化角度。 */
    textRotation: Float = 0f
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.wm_leica),
            contentDescription = "Leica",
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(7.dp))
        // 旋转前内容按 96dp 宽排版，外层占位按旋转后的包围盒给出：
        // 0/180 → 宽 96 高 13；±90 → 宽 13 高 96。
        val rotated = textRotation % 180f != 0f
        Box(
            modifier = Modifier
                .width(if (rotated) 13.dp else 96.dp)
                .height(if (rotated) 96.dp else 13.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(96.dp)
                    .graphicsLayer { rotationZ = textRotation }
            ) {
                FanhuaWordmark(height = 10.dp, width = 66.dp)
                if (!filterName.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = filterName,
                        color = com.fanhua.camera.ui.theme.Leica.TextDim,
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** FANHUA 矢量字标（细笔画、宽字距）。 */
@Composable
private fun FanhuaWordmark(height: androidx.compose.ui.unit.Dp, width: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(R.drawable.wordmark_fanhua),
        contentDescription = "FANHUA",
        modifier = Modifier
            .height(height)
            .width(width)
    )
}

/**
 * 启动动画（徕卡一瞬风格）。
 *
 * 参照徕卡一瞬的开机表现：**纯黑底、极简、无花哨动效**。
 * 秩序上只做三件事：
 *   1. 徕卡红圆标从 0.9 轻微放大浮现（250ms）；
 *   2. FANHUA 矢量字标随后淡入，字距由宽收紧（克制、不夸张）；
 *   3. 底部一条 0.5dp 的红色进度线从左向右匀速走满，代替转圈。
 *
 * 去掉了旧版的衬线字体、白底、以及"无限进步"标语——
 * 那些元素让启动页看起来像海报，而不是相机 App。
 */
@Composable
private fun CameraStartingOverlay(modifier: Modifier = Modifier) {
    // 圆标浮现
    val markIn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        markIn.animateTo(1f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
    }
    // 字标淡入
    val wordIn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(180)
        wordIn.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
    }
    // 进度线：循环匀速推进
    val transition = rememberInfiniteTransition(label = "starting")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "progress"
    )

    Box(
        modifier = modifier.background(Leica.Ink),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // 徕卡红圆标
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.wm_leica),
                contentDescription = null,
                modifier = Modifier
                    .size(54.dp)
                    .graphicsLayer {
                        val p = markIn.value
                        scaleX = 0.90f + 0.10f * p
                        scaleY = 0.90f + 0.10f * p
                        alpha = p
                    }
            )
            Spacer(modifier = Modifier.height(18.dp))
            // FANHUA 矢量字标
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.wordmark_fanhua),
                contentDescription = null,
                modifier = Modifier
                    .height(13.dp)
                    .width(86.dp)
                    .graphicsLayer {
                        alpha = wordIn.value
                        translationY = (1f - wordIn.value) * 4f
                    }
            )
        }

        // 底部进度线：细、克制，只占屏幕 84dp 宽
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 56.dp)
                .width(84.dp)
                .height(1.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(Color.White.copy(alpha = 0.10f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(84.dp * progress)
                    .clip(RoundedCornerShape(1.dp))
                    .background(Leica.Red)
            )
        }
    }
}

/**
 * 超级月亮标识。
 *
 * 只在「模式=自动 且 实时检测到月亮」时出现，告诉用户这一张会走月亮增强直出。
 * 用琥珀色描边 + 细进度条表示置信度，避免遮挡取景。
 */
@Composable
private fun MoonBadge(
    confidence: Float,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xCC0B0B0D))
            .border(1.dp, FanhuaAccent.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = FanhuaIcons.Sparkle,
                contentDescription = null,
                tint = FanhuaAccent,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = stringResource(R.string.supermoon_badge),
                color = FanhuaAccent,
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 1.2.sp
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .width(74.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(50))
                .background(scheme.onSurface.copy(alpha = 0.18f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(confidence.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(FanhuaAccent)
            )
        }
    }
}

@Composable
private fun StatusOverlay(
    messageRes: Int?,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = messageRes != null,
        enter = fadeIn(animationSpec = tween(220)),
        exit = fadeOut(animationSpec = tween(320)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .liquidSurface(CircleShape, tint = Color(0xE61A1B20), borderColor = Color.White.copy(alpha = 0.15f))
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isError) FanhuaRose else FanhuaAccent)
            )
            Spacer(modifier = Modifier.width(9.dp))
            Text(
                text = messageRes?.let { stringResource(it) } ?: "",
                color = FanhuaText,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun RecordingBadge(modifier: Modifier = Modifier) {
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        while (true) {
            pulse.animateTo(0.25f, tween(durationMillis = 620, easing = LinearEasing))
            pulse.animateTo(1f, tween(durationMillis = 620, easing = LinearEasing))
        }
    }
    Row(
        modifier = modifier
            .liquidSurface(CircleShape, tint = Color(0xE61A1B20), borderColor = Color.White.copy(alpha = 0.15f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(
                    color = Color(0xFFFF453A).copy(alpha = 0.35f + 0.65f * pulse.value),
                    shape = CircleShape
                )
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.message_recording_started),
            color = FanhuaText,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun CountdownOverlay(
    remaining: Int,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (remaining <= 0) return
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .background(Color(0x40000000))
            .clickable(interactionSource = interaction, indication = null, onClick = onCancel),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = remaining.toString(),
                color = FanhuaAccent,
                style = MaterialTheme.typography.displayLarge
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.countdown_cancel),
                color = FanhuaTextDim,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun CaptureFlash(
    captureCount: Int,
    modifier: Modifier = Modifier
) {
    val flash = remember { Animatable(0f) }
    var previous by remember { mutableStateOf(captureCount) }
    LaunchedEffect(captureCount) {
        if (captureCount > previous) {
            flash.snapTo(0.62f)
            flash.animateTo(0f, tween(durationMillis = 260, easing = LinearEasing))
        }
        previous = captureCount
    }
    if (flash.value > 0.01f) {
        Box(modifier = modifier.background(Color.White.copy(alpha = flash.value)))
    }
}

@Composable
private fun ModeNotice(textRes: Int) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(textRes),
            color = FanhuaTextDim,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun PermissionGate(onRequest: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF2000000)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 30.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF1B1C21), Color(0xFF0E0F12)))
                )
                .border(1.dp, FanhuaStroke, RoundedCornerShape(32.dp))
                .padding(horizontal = 28.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(FanhuaAccent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = FanhuaIcons.Aperture,
                    contentDescription = null,
                    tint = FanhuaAccent,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.permission_title),
                color = FanhuaText,
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = stringResource(R.string.permission_message),
                color = FanhuaTextDim,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            FanhuaButton(
                text = stringResource(R.string.permission_grant),
                onClick = onRequest,
                style = FanhuaButtonStyle.Solid
            )
        }
    }
}
