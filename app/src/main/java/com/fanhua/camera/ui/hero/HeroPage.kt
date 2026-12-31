package com.fanhua.camera.ui.hero

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanhua.camera.R
import com.fanhua.camera.ui.common.FanhuaIcons
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.backdrops.rememberCanvasBackdrop
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.backdrop.shadow.Shadow
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousClip
import com.haooz.softglass.shape.continuousSurface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hero 首页：品牌展示页，也是进入相机前的第一屏。
 *
 * 背景是缓慢流动的极光色块（Canvas），同时作为液态玻璃的采样源（SoftGlass CanvasBackdrop）：
 * 玻璃卡片、主按钮都通过 SoftGlass 的 AGSL 实时玻璃着色器（G2 连续圆角 + 折射 + 方向光）
 * 真实地「透过」极光，没有取景画面时也能看到完整的液态玻璃质感。
 */
@Composable
fun HeroPage(
    onEnter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val phaseState = rememberInfiniteTransition(label = "heroAurora").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing)
        ),
        label = "heroAuroraPhase"
    )
    // 极光画布同时充当玻璃后方的采样源
    val backdrop = rememberCanvasBackdrop {
        drawAurora(phaseState.value)
    }

    // 入场：整体依次浮现
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        reveal.animateTo(1f, tween(durationMillis = 900, easing = FastOutSlowInEasing))
    }
    val revealValue = reveal.value

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF07070A))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawAurora(phaseState.value)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            // 顶部品牌行
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer {
                    alpha = revealValue
                    translationY = (1f - revealValue) * 12f
                }
            ) {
                Image(
                    painter = painterResource(R.drawable.wm_leica),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "FANHUA CAMERA",
                    color = Color.White.copy(alpha = 0.82f),
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 3.sp)
                )
            }

            Spacer(modifier = Modifier.weight(0.8f))

            // Hero 标题
            Column(
                modifier = Modifier.graphicsLayer {
                    alpha = revealValue
                    translationY = (1f - revealValue) * 36f
                }
            ) {
                Text(
                    text = "FANHUA CAMERA · LIQUID GLASS",
                    color = FanhuaAccent,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.4.sp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "繁花一瞬",
                    color = Color.White,
                    style = TextStyle(
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = 6.sp
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "把一瞬，拍成繁花。",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 2.sp)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Hero 液态玻璃卡片
            // 投影画在节点边界之外，祖先带 alpha 的进场图层必须用 ModulateAlpha，避免投影被 bounds 裁掉
            HeroGlassCard(
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = revealValue
                        translationY = (1f - revealValue) * 48f
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
            )

            Spacer(modifier = Modifier.weight(1f))

            // 主 CTA：液态玻璃琥珀金胶囊
            HeroEnterButton(
                backdrop = backdrop,
                onClick = onEnter,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = revealValue
                        translationY = (1f - revealValue) * 24f
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "开源 · 无广告 · 不收集数据",
                color = Color.White.copy(alpha = 0.42f),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

/**
 * 流动的极光光场：暗底 + 暖铜 / 琥珀金 / 深酒红 / 冷蓝四团径向渐变，
 * 叠加缓慢旋转的光束与漂移光斑，保证一眼能看出是动态背景。
 */
private fun DrawScope.drawAurora(phase: Float) {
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
        cx = w * (0.26f + 0.20f * sin(a)),
        cy = h * (0.22f + 0.11f * cos(a)),
        radius = w * 0.82f,
        color = Color(0xFFB87333),
        alpha = 0.48f + 0.08f * sin(a * 1.4f)
    )
    blob(
        cx = w * (0.80f + 0.16f * cos(a * 0.8f)),
        cy = h * (0.30f + 0.13f * sin(a * 1.3f)),
        radius = w * 0.74f,
        color = FanhuaAccent,
        alpha = 0.24f + 0.08f * cos(a * 1.1f)
    )
    blob(
        cx = w * (0.55f + 0.22f * sin(a * 0.7f + 1f)),
        cy = h * (0.72f + 0.10f * cos(a * 0.9f)),
        radius = w * 1.0f,
        color = Color(0xFF3B1220),
        alpha = 0.62f
    )
    blob(
        cx = w * (0.16f + 0.14f * cos(a * 1.1f)),
        cy = h * (0.78f + 0.09f * sin(a * 0.6f)),
        radius = w * 0.66f,
        color = Color(0xFF1C2444),
        alpha = 0.58f
    )

    // 旋转光束：从左上到右下缓慢扫过的暖色光带
    val sweepX = w * (0.5f + 0.9f * sin(a))
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                FanhuaAccent.copy(alpha = 0.10f + 0.06f * sin(a * 2f)),
                Color.Transparent
            ),
            start = Offset(sweepX - w * 0.45f, 0f),
            end = Offset(sweepX + w * 0.45f, h * 0.8f)
        )
    )

    // 漂移光斑：绕中心缓慢公转、明暗呼吸
    val dotCount = 20
    for (i in 0 until dotCount) {
        val r1 = frac(sin(i * 12.9898f) * 43758.5453f)
        val r2 = frac(sin(i * 78.233f) * 12543.123f)
        val r3 = frac(sin(i * 39.425f) * 9812.77f)
        val orbit = w * (0.10f + 0.50f * r1)
        val theta = r2 * 2f * PI.toFloat() + a * (0.35f + 0.65f * r3) * (if (i % 2 == 0) 1f else -1f)
        val px = w * 0.5f + cos(theta) * orbit
        val py = h * 0.42f + sin(theta) * orbit * 1.15f
        val radius = 1.4f + 3.0f * r3
        val twinkle = 0.5f + 0.5f * sin(a * (1.2f + r1) + i)
        val color = when (i % 3) {
            0 -> FanhuaAccent
            1 -> Color.White
            else -> Color(0xFFFFD9C2)
        }
        drawCircle(
            color = color.copy(alpha = 0.30f * twinkle),
            radius = radius,
            center = Offset(px, py)
        )
    }

    // 底部压暗，保证文字可读
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color(0xFF07070A).copy(alpha = 0.72f)),
            startY = h * 0.55f,
            endY = h
        )
    )
}

private fun frac(v: Float): Float = v - kotlin.math.floor(v)

@Composable
private fun HeroGlassCard(
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier
) {
    val glassEffectsOn = NexioMaterial.glassEffectsEnabled()
    val shape = remember { ContinuousRoundedRectangle(28.dp) }
    val shapeBlock: () -> Shape = remember(shape) { { shape } }
    val glassBlur = NexioMaterial.glassPanelBlurDp()
    val glassStyle = remember(glassEffectsOn) {
        NexioMaterial.chromeGlassStyle(isDark = true)
    }
    // drawBackdrop 按引用比较 lambda，必须 remember，否则每次重组都会重建效果链
    val effects: GlassEffectScope.() -> Unit = remember(glassBlur, glassEffectsOn, glassStyle) {
        {
            if (glassEffectsOn) {
                blur(glassBlur.dp.toPx())
                runtimeShaderEffect(
                    key = "FanhuaHeroGlassCard",
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlass(
                        style = glassStyle,
                        width = size.width,
                        height = size.height,
                        radiusPx = 28.dp.toPx(),
                    )
                }
            }
        }
    }
    val shadowBlock: () -> Shadow = remember {
        { Shadow(radius = 24.dp, color = Color.Black, alpha = 0.42f) }
    }
    // 无材质档不跑着色器，保留深色底保证卡片可读
    val fallbackSurface: (DrawScope.() -> Unit) = remember {
        { drawRect(Color(0xFF121218).copy(alpha = 0.32f)) }
    }
    Column(
        modifier = modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = shapeBlock,
                effects = effects,
                shadow = shadowBlock,
                onDrawSurface = if (glassEffectsOn) null else fallbackSurface,
            )
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .continuousClip(12.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(FanhuaAccent, Color(0xFFB87333))
                        )
                    )
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "繁花如梦 · 徕卡一瞬色彩",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "内置 3D LUT · 取景实时生效",
                    color = Color.White.copy(alpha = 0.62f),
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Icon(
                imageVector = FanhuaIcons.Sparkle,
                contentDescription = null,
                tint = FanhuaAccent,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroChip("4K 超分")
            HeroChip("AI 构图")
            HeroChip("液态玻璃")
        }
    }
}

@Composable
private fun HeroChip(text: String) {
    Box(
        modifier = Modifier
            .continuousSurface(Color.White.copy(alpha = 0.10f), 12.dp)
            .continuousBorder(1.dp, Color.White.copy(alpha = 0.14f), 12.dp)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = text,
            color = Color.White.copy(alpha = 0.86f),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1
        )
    }
}

/** 主 CTA：NexioUI 液态玻璃文字按钮（胶囊 G2 轮廓 + SoftGlass 实时玻璃着色器）。 */
@Composable
private fun HeroEnterButton(
    backdrop: GlassBackdrop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TextButton(
        text = "开始拍摄",
        onClick = onClick,
        backdrop = backdrop,
        modifier = modifier.height(58.dp),
        primary = true,
        fillColor = FanhuaAccent.copy(alpha = 0.92f),
        textColor = Color(0xFF141416),
    )
}
