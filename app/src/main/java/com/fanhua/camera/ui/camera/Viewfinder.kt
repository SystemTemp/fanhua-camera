package com.fanhua.camera.ui.camera

import android.graphics.Bitmap
import android.view.TextureView
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.fanhua.camera.R
import com.fanhua.camera.camera.core.CameraController
import com.fanhua.camera.camera.core.CameraUiState
import com.fanhua.camera.camera.core.CompositionHint
import com.fanhua.camera.camera.core.PhotoAspect
import com.fanhua.camera.camera.core.WatermarkMode
import com.fanhua.camera.ui.liquid.ViewfinderGlassBackdrop
import com.fanhua.camera.ui.liquid.liquidSurface
import com.fanhua.camera.ui.theme.Leica
import com.fanhua.camera.ui.theme.FanhuaAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

private val LevelGreen = Color(0xFF4CD964)

/**
 * 独立取景框内的取景画面（非全屏，外部由 CameraScreen 按画幅比例居中摆放）：
 * - 预览只绘制在取景框内，所有按钮/状态提示由外部放在取景框外的深色背景上；
 * - 点按对焦、双指捏合变焦、双击切换前后摄；
 * - 将 TextureView 的小尺寸抽帧持续投递给 [glassBackdrop]，让框外液态玻璃折射真实取景画面。
 */
@Composable
fun Viewfinder(
    controller: CameraController,
    state: CameraUiState,
    modifier: Modifier = Modifier,
    glassBackdrop: ViewfinderGlassBackdrop? = null,
    onPreviewRectChanged: ((Rect) -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val focusProgress = remember { Animatable(0f) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    val zoomHint = remember { mutableStateOf<Float?>(null) }
    var textureView by remember { mutableStateOf<TextureView?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    val accent = FanhuaAccent

    // 抽帧循环：~7fps、宽 360px 的小缩略帧足够玻璃模糊折射采样，开销极低。
    LaunchedEffect(textureView, glassBackdrop) {
        val tv = textureView ?: return@LaunchedEffect
        val backdrop = glassBackdrop ?: return@LaunchedEffect
        var reusable: Bitmap? = null
        while (isActive) {
            withContext(Dispatchers.IO) {
                runCatching {
                    if (tv.isAvailable && tv.width > 0 && tv.height > 0) {
                        val aspect = tv.height.toFloat() / tv.width.toFloat()
                        val targetW = 360
                        val targetH = (targetW * aspect).toInt().coerceAtLeast(1)
                        val bmp = reusable?.takeIf { it.width == targetW && it.height == targetH }
                            ?: Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also { reusable = it }
                        val grabbed = tv.getBitmap(bmp)
                        if (grabbed != null) backdrop.submitFrame(grabbed, isMirrored = false)
                    }
                }
            }
            delay(140)
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { context ->
                PreviewView(context).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    controller.attachCameraXPreview(this)
                    previewViewRef = this
                    post { textureView = findTextureView(this) }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInWindow()
                    onPreviewRectChanged?.invoke(Rect(b.left, b.top, b.right, b.bottom))
                },
            update = { view ->
                view.post { textureView = findTextureView(view) }
            }
        )

        // 前置镜像兜底（预览由 PreviewView 处理，这里仅画幅角标不需要翻转）
        state.autoCropRect?.let { crop ->
            AutoCropMask(crop = crop, accent = accent)
        }


        // 手势层
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state.minZoomRatio, state.maxZoomRatio) {
                    detectTransformGestures { _, _, zoom, _ ->
                        val target = (controller.state.value.zoomRatio * zoom)
                            .coerceIn(state.minZoomRatio, state.maxZoomRatio)
                        controller.setZoomRatio(target)
                        zoomHint.value = target
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { controller.switchCamera() },
                        onTap = { offset ->
                            val nx = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val ny = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                            controller.tapToFocus(nx, ny)
                            focusPoint = offset
                            scope.launch {
                                focusProgress.snapTo(0f)
                                focusProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 950, easing = LinearEasing)
                                )
                                focusPoint = null
                            }
                        }
                    )
                }
        )

        focusPoint?.let { point ->
            FocusReticle(center = point, progress = { focusProgress.value }, accent = accent)
        }

        if (state.gridEnabled) {
            GridOverlay()
        }
        if (state.horizonEnabled) {
            val roll by controller.horizonRoll.collectAsState()
            HorizonLevel(roll = roll, accent = accent)
        }

        val hint = state.compositionHint
        if (state.autoCompositionEnabled && hint != null) {
            CompositionGuide(hint = hint, subjectLabel = state.subjectLabel, accent = accent)
        } else if (state.autoComposing) {
            ComposingIndicator(accent = accent)
        }

        // 变焦提示：悬浮在屏幕中央偏下，玻璃胶囊样式
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 80.dp)
        ) {
            ZoomHintOverlay(zoomHint)
        }

    }
}

private fun findTextureView(root: ViewGroup): TextureView? {
    for (i in 0 until root.childCount) {
        val child = root.getChildAt(i)
        if (child is TextureView) return child
        if (child is ViewGroup) {
            val nested = findTextureView(child)
            if (nested != null) return nested
        }
    }
    return null
}


/**
 * 画幅指示：只在目标比例区域四角画细角标 + 极轻外侧暗角，**不压暗遮挡取景内容**。
 */

@Composable
private fun FocusReticle(
    center: Offset,
    progress: () -> Float,
    accent: Color
) {
    Box(
        modifier = Modifier
            .size(88.dp)
            .graphicsLayer {
                val p = progress()
                translationX = center.x - size.width / 2f
                translationY = center.y - size.height / 2f
                val s = 1.18f - 0.18f * p.coerceAtMost(1f)
                scaleX = s
                scaleY = s
                alpha = if (p < 0.78f) 1f else ((1f - p) / 0.22f).coerceIn(0f, 1f)
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val inset = 8f
            val arm = 20.dp.toPx()
            val radius = 9.dp.toPx()
            val stroke = Stroke(width = 1.8.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            fun bracketPath(startX: Float, startY: Float, horizontalDir: Float, verticalDir: Float): Path {
                return Path().apply {
                    moveTo(startX + horizontalDir * (arm - radius), startY)
                    lineTo(startX + horizontalDir * radius, startY)
                    quadraticTo(startX, startY, startX, startY + verticalDir * radius)
                    lineTo(startX, startY + verticalDir * (arm - radius))
                }
            }
            val left = inset
            val top = inset
            val right = size.width - inset
            val bottom = size.height - inset
            drawPath(bracketPath(left, top, 1f, 1f), accent, style = stroke)
            drawPath(bracketPath(right, top, -1f, 1f), accent, style = stroke)
            drawPath(bracketPath(left, bottom, 1f, -1f), accent, style = stroke)
            drawPath(bracketPath(right, bottom, -1f, -1f), accent, style = stroke)
            drawCircle(color = accent.copy(alpha = 0.85f), radius = 2.dp.toPx(), center = Offset(size.width / 2f, size.height / 2f))
        }
    }
}

@Composable
private fun ZoomHintOverlay(state: MutableState<Float?>) {
    val value = state.value
    LaunchedEffect(value) {
        if (value != null) {
            delay(850)
            state.value = null
        }
    }
    AnimatedVisibility(
        visible = value != null,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(200))
    ) {
        Text(
            text = String.format(Locale.US, "%.1fx", value ?: 1f),
            color = Color.White,
            fontSize = 14.sp,
            style = androidx.compose.ui.text.TextStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            modifier = Modifier
                .liquidSurface(CircleShape, tint = Color(0x9914151A), borderColor = Color.White.copy(alpha = 0.16f))
                .padding(horizontal = 16.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun GridOverlay() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val color = Color.White.copy(alpha = 0.16f)
        for (i in 1..2) {
            val x = size.width * i / 3f
            val y = size.height * i / 3f
            drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
    }
}

@Composable
private fun HorizonLevel(roll: Float, accent: Color) {
    val aligned = abs(roll) <= 0.6f
    val color = if (aligned) LevelGreen else accent
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val half = min(size.width, size.height) * 0.22f
            val gap = 28.dp.toPx()
            rotate(degrees = -roll, pivot = Offset(cx, cy)) {
                drawLine(color, Offset(cx - half, cy), Offset(cx - gap, cy), strokeWidth = 2.5f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color, Offset(cx + gap, cy), Offset(cx + half, cy), strokeWidth = 2.5f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color, Offset(cx, cy - 9.dp.toPx()), Offset(cx, cy + 9.dp.toPx()), strokeWidth = 2f)
            }
        }
        Text(
            text = String.format(Locale.US, "%+.1f°", roll),
            color = color,
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
                .liquidSurface(CircleShape, tint = Color(0x9914151A), borderColor = Color.White.copy(alpha = 0.12f))
                .padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun CompositionGuide(hint: CompositionHint, subjectLabel: String?, accent: Color) {
    val guideColor = if (hint.aligned) LevelGreen else accent
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            for (i in 1..2) {
                val x = width * i / 3f
                val y = height * i / 3f
                drawLine(Color.White.copy(alpha = 0.12f), Offset(x, 0f), Offset(x, height), strokeWidth = 1f)
                drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, y), Offset(width, y), strokeWidth = 1f)
            }
            hint.faces.forEach { face ->
                val rect = Rect(face.rect.left * width, face.rect.top * height, face.rect.right * width, face.rect.bottom * height)
                drawRoundRect(
                    color = guideColor,
                    topLeft = Offset(rect.left, rect.top),
                    size = Size(rect.width, rect.height),
                    cornerRadius = CornerRadius(16f),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            subjectLabel?.let { label ->
                Text(
                    text = label,
                    color = guideColor,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .liquidSurface(CircleShape, tint = Color(0xB314151A), borderColor = guideColor.copy(alpha = 0.35f))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            Text(
                text = if (hint.aligned) stringResource(R.string.composition_aligned_shoot) else stringResource(hint.suggestionRes),
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .liquidSurface(CircleShape, tint = Color(0xB314151A), borderColor = Color.White.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun ComposingIndicator(accent: Color) {
    val transition = rememberInfiniteTransition(label = "composing")
    val breathe by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(900, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
        label = "composingBreathe"
    )
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(160.dp).graphicsLayer { alpha = breathe }) {
            val arm = 24.dp.toPx()
            val stroke = 2.dp.toPx()
            fun corner(cx: Float, cy: Float, dx: Float, dy: Float) {
                drawLine(accent, Offset(cx, cy), Offset(cx + dx * arm, cy), strokeWidth = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(accent, Offset(cx, cy), Offset(cx, cy + dy * arm), strokeWidth = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            corner(0f, 0f, 1f, 1f)
            corner(size.width, 0f, -1f, 1f)
            corner(0f, size.height, 1f, -1f)
            corner(size.width, size.height, -1f, -1f)
        }
        Text(
            text = stringResource(R.string.composition_detecting),
            color = accent,
            fontSize = 12.sp,
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer { translationY = 110.dp.toPx() }
                .liquidSurface(CircleShape, tint = Color(0xB314151A), borderColor = accent.copy(alpha = 0.3f))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun AutoCropMask(crop: com.fanhua.camera.camera.detect.NormRect, accent: Color) {
    val transition = rememberInfiniteTransition(label = "autoCrop")
    val breathe by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(1200, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
        label = "cropBreathe"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val left = crop.left * w
        val top = crop.top * h
        val right = crop.right * w
        val bottom = crop.bottom * h
        val arm = 24.dp.toPx()
        val stroke = 2.5.dp.toPx()
        val color = accent.copy(alpha = breathe)
        fun corner(cx: Float, cy: Float, dx: Float, dy: Float) {
            drawLine(color, Offset(cx, cy), Offset(cx + dx * arm, cy), strokeWidth = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(color, Offset(cx, cy), Offset(cx, cy + dy * arm), strokeWidth = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
        corner(left, top, 1f, 1f)
        corner(right, top, -1f, 1f)
        corner(left, bottom, 1f, -1f)
        corner(right, bottom, -1f, -1f)
    }
}
