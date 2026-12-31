package com.fanhua.camera.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import com.fanhua.camera.R
import com.fanhua.camera.data.LocaleManager
import com.fanhua.camera.ui.common.FanhuaIcons
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.pressfeedback.SinkFeedback
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.glass.BrightLargeTone
import com.haooz.softglass.glass.NoneFill
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousClip
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private const val INTRO_MS = 2150
private const val MORPH_MS = 1500
private const val BACK_MS = 520
private val MorphCurve = CubicBezierEasing(0.35f, 0.55f, 0.4f, 1f)
private val IntroFade = CubicBezierEasing(0.32f, 0.94f, 0.6f, 1f)
private val SlideCurve = CubicBezierEasing(0.17f, 0.89f, 0.32f, 1f)
private val RowCurve = CubicBezierEasing(0.4f, 0.8f, 0.74f, 1f)

private val ButtonTint = Color(0x66FFFFFF)
private val CardTint = Color(0xD9FFFFFF)
private val CardRadius = 20.dp
private val CardShape = ContinuousRoundedRectangle(CardRadius)
private val CardHeight = 60.dp
private val CardGap = 8.dp
private val BrandInk = Color(0xFF5E3B2F)
private val AccentCoral = Color(0xFFD97757)
private val IntroBottomBg = Color(0xFFFFF3EB)

internal fun Float.introSegment(start: Int, duration: Int): Float =
    ((this - start) / duration).coerceIn(0f, 1f)

private fun Float.quadOut(): Float = this * (2f - this)

/** 阻尼比 0.9 的弹簧阶跃响应（Pexiov ActivationMotion.rise）。 */
internal fun Float.rise(delay: Int, period: Int): Float {
    val t = (this - delay).coerceAtLeast(0f) * 6.283185f / period
    return (1f - exp(-0.9f * t) * (cos(0.43589f * t) + 2.06474f * sin(0.43589f * t))).coerceIn(0f, 1f)
}

/**
 * Pexiov 风格开场的运动状态机：intro 管光场点亮/波纹扩散/字标与按钮入场，
 * page 管圆形玻璃按钮形变为第一张语言卡片 + 其余条目模糊浮现，back 管返回收回。
 */
internal class IntroMotion {
    val intro = Animatable(0f)
    val page = Animatable(0f)
    private val back = Animatable(0f)

    val lightProgress get() = intro.value.rise(0, 600)
    val rippleProgress get() = intro.value.segmentCompat(120, 1000).quadOut()
    val rippleOpacity get() = intro.value.segmentCompat(120, 850).quadOut()
    val waveProgress get() = intro.value.segmentCompat(150, 2000).quadOut() * 1.2f
    val waveOpacity get() = intro.value.segmentCompat(150, 1800).quadOut() * 0.8f
    val waveCenterY get() = 0.4425f + 0.0575f * brandEnter
    val brandEnter get() = intro.value.rise(300, 900)
    val buttonEnter get() = intro.value.rise(700, 780)
    val exit get() = FastOutSlowInEasing.transform(back.value / BACK_MS)
    val settingProgress get() = page.value / MORPH_MS * (1f - exit)
    val morph get() = MorphCurve.transform(page.value.segmentCompat(0, 780)) * (1f - exit)
    val pageAlpha get() = IntroFade.transform(page.value.segmentCompat(0, 430)) * (1f - 1.15f * exit).coerceAtLeast(0f)
    val handoff get() = ((exit - 0.72f) / 0.28f).coerceIn(0f, 1f)
    val buttonAlpha get() = if (back.value > 0f) handoff else buttonEnter * (1f - page.value.segmentCompat(0, 120).quadOut().quadOut())
    val buttonDrop get() = if (back.value > 0f) (-92).dp * (1f - sin(handoff * 1.5707964f)) else 0.dp
    val showGlow by derivedStateOf { settingProgress < 1f }
    val showPage by derivedStateOf { page.value > 0f }
    val showButton by derivedStateOf { buttonAlpha > 0.01f }
    val ready by derivedStateOf { page.value >= 580f && back.value == 0f }

    suspend fun move(open: Boolean) {
        if (open) {
            if (page.value == 0f) page.animateTo(MORPH_MS.toFloat(), tween(MORPH_MS, easing = LinearEasing))
        } else if (page.value > 0f) {
            back.animateTo(BACK_MS.toFloat(), tween(BACK_MS, easing = LinearEasing))
            page.snapTo(0f)
            back.snapTo(0f)
        }
    }

    fun Modifier.brand(screenHeight: Dp) = graphicsLayer {
        val ms = page.value
        val restore = IntroFade.transform(back.value.segmentCompat(90, 280))
        val fade = IntroFade.transform(ms.segmentCompat(83, 280)) * (1f - restore)
        alpha = brandEnter * (1f - fade)
        scaleX = 0.848f + 0.152f * brandEnter + 0.1f * IntroFade.transform(ms.segmentCompat(233, 330)) * (1f - restore)
        scaleY = scaleX
        translationY = 234f / 2608f * size.height * (1f - brandEnter) - 199.dp.toPx() * ms.rise(83, 800) * (1f - restore)
        val blur = 80f * IntroFade.transform(ms.segmentCompat(167, 250)) * (1f - restore)
        renderEffect = if (alpha > 0f && blur > 0.5f) BlurEffect(blur, blur) else null
    }
}

private fun Float.segmentCompat(start: Int, duration: Int): Float = introSegment(start, duration)

private data class IntroLanguage(val label: String, val tag: String)

private val INTRO_LANGUAGES = listOf(
    IntroLanguage("简体中文", "zh-CN"),
    IntroLanguage("繁體中文", "zh-TW"),
    IntroLanguage("English", "en"),
    IntroLanguage("日本語", "ja"),
    IntroLanguage("한국어", "ko"),
    IntroLanguage("Español", "es"),
    IntroLanguage("Français", "fr"),
    IntroLanguage("Deutsch", "de"),
    IntroLanguage("Русский", "ru"),
)

/**
 * 启动/入场页（参考 Pexiov 开场）：
 * 黑幕径向波纹揭开暖色网格光场 → 应用图标与「繁花一瞬」弹簧升起 → 底部 NexioUI 大透镜玻璃圆钮浮现。
 *
 * - [expandOnTap] = true（首次使用）：点圆钮，圆形玻璃原地形变成语言选择第一张卡片，
 *   选定语言后由 [onLanguageSelected] 进入后续引导（或由 [onNext] 直接继续）。
 * - [expandOnTap] = false（老用户「启动时播放」）：点圆钮经柔光形变转场直接 [onNext]，不会误入引导。
 */
@Composable
fun LightFieldPage(
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    expandOnTap: Boolean = false,
    onLanguageSelected: ((tag: String) -> Unit)? = null,
    onBackToHost: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val motion = remember { IntroMotion() }
    val scope = rememberCoroutineScope()
    var opened by rememberSaveable { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }
    var selectedTag by remember {
        mutableStateOf(LocaleManager.storedTag(context).let { if (it == LocaleManager.SYSTEM) LocaleManager.resolveSystemTag(context) else it })
    }

    LaunchedEffect(Unit) {
        motion.intro.animateTo(INTRO_MS.toFloat(), tween(INTRO_MS, easing = LinearEasing))
    }

    fun open() {
        if (exiting || opened) return
        if (expandOnTap) {
            opened = true
            scope.launch { motion.move(true) }
        } else {
            exiting = true
            scope.launch {
                motion.page.animateTo(MORPH_MS.toFloat(), tween(MORPH_MS, easing = LinearEasing))
                onNext()
            }
        }
    }

    fun back() {
        if (!opened || exiting) return
        scope.launch {
            motion.move(false)
            opened = false
        }
    }

    BackHandler(enabled = opened || onBackToHost != null) {
        if (opened) back() else onBackToHost?.invoke()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val screenHeight = maxHeight
        val safe = WindowInsets.safeDrawing.asPaddingValues()
        val topInset = safe.calculateTopPadding()
        val navInset = safe.calculateBottomPadding()
        val diameter = minOf(96.dp, screenHeight * 0.22f, maxWidth * 0.32f).coerceAtLeast(56.dp)
        val iconSize = minOf(98.dp, screenHeight * 0.215f, maxWidth * 0.26f)
        val bottom = maxOf(minOf(148.dp, screenHeight * 0.21f), navInset + diameter / 2)
        val contentTop = maxOf(topInset + 56.dp, screenHeight * 0.13f)
        val listWidth = (maxWidth - 56.dp).coerceIn(0.dp, 420.dp)
        val backdrop = rememberLayerBackdrop()
        val buttonBackdrop: GlassBackdrop = backdrop
            val listTop = contentTop + 16.dp + 56.dp + 88.dp + 20.dp
            val scrollState = rememberScrollState()
        val active = motion.showGlow

        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop, recordKey = active, mustRecord = { active })
                    .background(Brush.verticalGradient(listOf(Color(0xFFFBDCCA), IntroBottomBg))),
            ) {
                if (active) {
                    LightFieldGlow(
                        motion = motion,
                        diameter = diameter,
                        bottom = bottom,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = 1f - motion.settingProgress }
                    )
                }
            }

            // 品牌区：图标 + 字标（独立绘制，不录入玻璃采样层，与 Pexiov GuideBrand 一致）
            if (active) {
                Box(
                    with(motion) { Modifier.fillMaxSize().brand(screenHeight) }
                        .then(if (opened) Modifier.clearAndSetSemantics {} else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier.offset(y = screenHeight * -0.09f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = androidx.compose.ui.res.painterResource(R.mipmap.ic_launcher_foreground),
                            contentDescription = null,
                            modifier = Modifier
                                .size(iconSize)
                                .continuousClip(iconSize * 0.26f)
                        )
                        NexioText(
                            text = "繁花一瞬",
                            modifier = Modifier
                                .padding(top = iconSize * 0.16f)
                                .semantics { heading() },
                            color = BrandInk,
                            fontSize = (iconSize * 0.44f).let { with(androidx.compose.ui.platform.LocalDensity.current) { it.toSp() } },
                            letterSpacing = 4.sp,
                            lineHeight = 48.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        NexioText(
                            text = "FANHUA CAMERA",
                            color = BrandInk.copy(alpha = 0.62f),
                            fontSize = 12.sp,
                            letterSpacing = 3.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            // 展开态：语言列表（第一行承载圆形玻璃的形变，其余行从按钮处模糊浮现）
            if (opened || motion.showPage) {
                val interactive = opened && motion.ready
                Box(Modifier.fillMaxSize().then(if (opened) Modifier else Modifier.clearAndSetSemantics {})) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState, enabled = interactive)
                            .padding(top = contentTop)
                            .padding(bottom = 140.dp + navInset),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier
                            .zIndex(2f)
                                .graphicsLayer {
                                    val slide = SlideCurve.transform(motion.page.value.segmentCompat(0, 780))
                                    translationY = (1f - slide + motion.exit * 0.62f) * screenHeight.toPx()
                                    alpha = motion.page.value.segmentCompat(40, 200) * motion.pageAlpha
                                },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = FanhuaIcons.Language,
                                contentDescription = null,
                                tint = AccentCoral,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            NexioText(
                                text = "选择语言",
                                color = Color(0xE6000000),
                                fontSize = 32.sp,
                                lineHeight = 42.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).semantics { heading() },
                            )
                            NexioText(
                                text = "Language",
                                color = Color(0x88000000),
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Column(
                            modifier = Modifier.width(listWidth).selectableGroup(),
                            verticalArrangement = Arrangement.spacedBy(CardGap)
                        ) {
                            INTRO_LANGUAGES.forEachIndexed { index, language ->
                                val first = index == 0
                                val position = if (first) {
                                    Modifier
                                        .graphicsLayer {
                            val offsetPx = (screenHeight - bottom - listTop - (CardHeight / 2)).toPx() + scrollState.value
                            translationY = offsetPx * (1f - motion.morph)
                                            alpha = 1f - motion.handoff
                                        }
                                        .introGlass(diameter) { motion.morph }
                                        .introArrow {
                                            if (opened) 1f - IntroFade.transform(motion.page.value.segmentCompat(0, 167))
                                            else (1f - motion.morph / 0.28f).coerceIn(0f, 1f)
                                        }
                                } else {
                                    val rowTop = listTop + (CardHeight + CardGap) * index
                                    Modifier.graphicsLayer {
                                        val ms = motion.page.value
                                        val start = index * 83
                                        alpha = IntroFade.transform(ms.segmentCompat(start, 300)) * motion.pageAlpha
                                        val radius = 80f * (1f - IntroFade.transform(ms.segmentCompat(start, 200)))
                                        renderEffect = if (alpha > 0.001f && radius > 0.5f) BlurEffect(null, radius, radius) else null
                                        scaleX = 0.6f + 0.4f * RowCurve.transform(ms.segmentCompat(start, 330))
                                        scaleY = scaleX
                                        translationY = (screenHeight - 168.8.dp - rowTop).toPx() * (1f - ms.rise(start + 83, 800)) + motion.exit * screenHeight.toPx() * 0.62f
                                    }.introGlass(diameter)
                                }
                                val reveal = if (first) Modifier.graphicsLayer {
                                    alpha = ((motion.morph - 0.8f) / 0.2f).coerceIn(0f, 1f) * motion.pageAlpha
                                } else Modifier

                                IntroLanguageRow(
                                    text = language.label,
                                    selected = selectedTag == language.tag,
                                    enabled = interactive,
                                    modifier = position.then(reveal),
                                    onSelect = {
                                        selectedTag = language.tag
                                        onLanguageSelected?.invoke(language.tag)
                                    }
                                )
                            }
                        }
                    }

                    // 返回按钮（左上，Liquid Glass）
                    if (opened || motion.showPage) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(top = maxOf(topInset, 16.dp))
                                .padding(start = 16.dp)
                        ) {
                            IconButton(
                                onClick = { back() },
                                backdrop = buttonBackdrop,
                                icon = NexioIcons.ChevronBackward,
                                contentDescription = "返回",
                                iconSize = 22.dp,
                                buttonHeight = 48.dp,
                                iconTint = Color(0xE6000000),
                                containerColor = Color.White.copy(alpha = 0.32f),
                                shadowAlpha = 0.12f,
                                modifier = Modifier.graphicsLayer {
                                    alpha = IntroFade.transform(motion.page.value.segmentCompat(100, 200)) * motion.pageAlpha
                                }
                            )
                        }
                    }

                    // 底部确认 CTA（NexioUI TextButton，液态玻璃）
                    if (onLanguageSelected != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(bottom = navInset + 24.dp)
                                .graphicsLayer {
                                    val t = 1f - motion.page.value.segmentCompat(300, 280)
                                    alpha = (1f - t * t * t * t) * motion.pageAlpha
                                    translationY = motion.exit * screenHeight.toPx() * 0.62f
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            TextButton(
                                text = "继续",
                                onClick = {
                                    if (!interactive) return@TextButton
                                    onLanguageSelected.invoke(selectedTag)
                                },
                                enabled = interactive,
                                backdrop = buttonBackdrop,
                                minHeight = 52.dp,
                                fillColor = AccentCoral,
                                textColor = Color.White,
                                modifier = Modifier.width(listWidth)
                            )
                        }
                    }
                }
            }

            // 未展开：底部圆形液态玻璃按钮（NexioUI IconButton + SoftGlass 采样）
            if (!opened && motion.showButton) {
                val arrowColor = if (expandOnTap) Color(0xFF6B5A42) else Color(0xFF6B4A2A)
                IconButton(
                    onClick = { open() },
                    enabled = !motion.showPage,
                    backdrop = buttonBackdrop,
                    contentDescription = "继续",
                    buttonHeight = diameter,
                    iconSize = diameter * 0.45f,
                    iconTint = arrowColor,
                    icon = FanhuaIcons.ArrowRight,
                    shadowAlpha = 0f,
                    containerColor = ButtonTint,
                    fill = NoneFill,
                    tone = BrightLargeTone,
                    performHapticFeedback = false,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = bottom - diameter / 2)
                        .graphicsLayer {
                            translationY = motion.buttonDrop.toPx()
                            alpha = motion.buttonAlpha
                            scaleX = 0.8f + 0.2f * motion.buttonEnter
                            scaleY = scaleX
                        }
                )
                NexioText(
                    text = if (expandOnTap) "轻触开启" else "轻触进入",
                    color = BrandInk.copy(alpha = 0.58f * motion.buttonAlpha),
                    fontSize = 12.sp,
                    letterSpacing = 2.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = (bottom - diameter / 2) + diameter + 10.dp)
                        .graphicsLayer { alpha = motion.buttonAlpha * (1f - motion.pageAlpha) }
                )
            }
        }
    }
}

@Composable
private fun IntroLanguageRow(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onSelect: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Dp(CardHeight.value))
            .clip(CardShape)
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = remember { SinkFeedback() },
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onSelect
            )
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NexioText(
            text = text,
            modifier = Modifier.weight(1f),
            color = Color(0xFF1A1A1A),
            fontSize = 17.sp
        )
        if (selected) {
            Icon(
                imageVector = FanhuaIcons.Check,
                contentDescription = null,
                tint = AccentCoral,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun Modifier.introGlass(buttonSize: Dp, progress: () -> Float = { 1f }) = drawWithCache {
    val diameter = buttonSize.toPx()
    val stroke = Stroke(0.7.dp.toPx())
    val inset = stroke.width / 2f
    val center = Offset(size.width / 2f, size.height / 2f)
    val light = Offset(diameter * 0.433f, diameter * 0.433f)
    val rim = Brush.linearGradient(
        listOf(Color.White.copy(alpha = 0.2f), Color.White),
        start = center - light,
        end = center + light
    )
    onDrawBehind {
        val t = progress()
        val w = diameter + (size.width - diameter) * t
        val h = diameter + (size.height - diameter) * t
        val r = diameter / 2f * (1f - t) + CardRadius.toPx() * t
        val topLeft = Offset(center.x - w / 2f, center.y - h / 2f)
        val tint = Color(
            red = ButtonTint.red + (CardTint.red - ButtonTint.red) * t,
            green = ButtonTint.green + (CardTint.green - ButtonTint.green) * t,
            blue = ButtonTint.blue + (CardTint.blue - ButtonTint.blue) * t,
            alpha = ButtonTint.alpha + (CardTint.alpha - ButtonTint.alpha) * t
        )
        drawRoundRect(tint, topLeft, Size(w, h), CornerRadius(r))
        drawRoundRect(
            brush = rim,
            topLeft = topLeft + Offset(inset, inset),
            size = Size(w - stroke.width, h - stroke.width),
            cornerRadius = CornerRadius((r - inset).coerceAtLeast(0f)),
            style = stroke
        )
    }
}

private fun Modifier.introArrow(alpha: () -> Float): Modifier = drawWithCache {
    val arrowStroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
    val half = 19.dp.toPx()
    val delta = 18.dp.toPx() * 0.70710677f
    val arrow = androidx.compose.ui.graphics.Path()
    onDrawBehind {
        val opacity = alpha()
        if (opacity <= 0.01f) return@onDrawBehind
        arrow.reset()
        val cy = size.height / 2f
        val startX = size.width / 2f - half
        val tip = startX + half * 2f
        arrow.moveTo(startX, cy)
        arrow.lineTo(tip, cy)
        arrow.moveTo(tip, cy)
        arrow.lineTo(tip - delta, cy - delta)
        arrow.moveTo(tip, cy)
        arrow.lineTo(tip - delta, cy + delta)
        drawPath(arrow, Color(0xFF6B5A42), alpha = opacity, style = arrowStroke)
    }
}
