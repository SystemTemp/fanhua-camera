package com.fanhua.camera.ui.liquid

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.fanhua.camera.ui.theme.Leica
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.backdrop.shadow.Shadow
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.SoftGlassStyle
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 应用级玻璃采样源；相机页提供实时取景源，弹窗页回退到环境玻璃源。 */
val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

private const val LIQUID_GLASS_SHADER_KEY = "FanhuaLiquidGlass"
private const val LIQUID_PANEL_SHADER_KEY = "FanhuaLiquidGlassPanel"

/**
 * 环境光液态玻璃采样源（用于弹窗、全屏预览等独立于主窗口图层的场景）。
 * 深色底 + 徕卡红/琥珀/冷灰柔光斑，经过模糊与折射后呈现通透的暗色玻璃质感。
 */
@Composable
fun rememberAmbientGlassBackdrop(): GlassBackdrop {
    return remember { AmbientGlassBackdrop() }
}

/**
 * 用公开接口构造一个 SoftGlass GlassBackdrop：在 [drawContent] 中按全屏坐标绘制内容。
 * 由于 SoftGlass 的 `CanvasBackdrop.isCoordinatesDependent` 为 false，这里直接实现接口并
 * 令 `isCoordinatesDependent = true`，由 SoftGlass 按玻璃节点的窗口位置处理偏移与重绘。
 */
internal class AmbientGlassBackdrop : GlassBackdrop {
    override val isCoordinatesDependent: Boolean get() = false
    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: androidx.compose.ui.layout.LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        drawAmbientField(size.width, size.height)
    }
}


/**
 * 实时取景玻璃采样源：把 TextureView 抽出的缩略取景帧按相机预览在窗口中的真实矩形
 * 映射到屏幕坐标，所有悬浮玻璃控件透过 SoftGlass 折射、模糊、高光采到的都是真实画面。
 */
@Stable
class ViewfinderGlassBackdrop(
    private val previewRectState: MutableState<androidx.compose.ui.geometry.Rect>,
) : GlassBackdrop {
    private var version = mutableIntStateOf(0)
    private var frame: Bitmap? = null
    private var frameImage: ImageBitmap? = null
    private var mirrored: Boolean = false

    override val isCoordinatesDependent: Boolean get() = true
    override val contentVersion: Int get() = version.intValue

    /** 供后台协程投递一帧抽帧结果（复用同一张 Bitmap 降低 GC）。 */
    fun submitFrame(bitmap: Bitmap, isMirrored: Boolean) {
        val target = frame
        frame = bitmap
        if (target !== bitmap) {
            frameImage = bitmap.asImageBitmap()
        }
        mirrored = isMirrored
        version.intValue = version.intValue + 1
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: androidx.compose.ui.layout.LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        val img = frameImage
        val previewRect = previewRectState.value
        run {
            // 取景框外的玻璃按钮先铺深色环境底光，避免采到透明黑底而变成黑块；
            // 若玻璃节点覆盖到取景画面，再叠加真实取景帧折射。
            drawAmbientField(width = size.width.coerceAtLeast(1f), height = size.height.coerceAtLeast(1f))
            if (img != null && previewRect.width > 1f && previewRect.height > 1f) {
                // DrawScope 局部原点即当前玻璃左上角；映射到预览在屏幕上的位置。
                val glassPos = try {
                    coordinates?.let {
                        it.positionInWindow()
                    } ?: Offset.Zero
                } catch (_: Exception) {
                    Offset.Zero
                }
                // SoftGlass 在录制采样层前对画布做了 canvas.translate(+pad, +pad)，
                // 所以这里画入画布原点 (-pad) 即对应屏幕上的玻璃左上角。
                val layoutW = coordinates?.size?.width?.toFloat() ?: size.width
                val layoutH = coordinates?.size?.height?.toFloat() ?: size.height
                val padX = ((size.width - layoutW) / 2f).coerceAtLeast(0f)
                val padY = ((size.height - layoutH) / 2f).coerceAtLeast(0f)
                val dx = previewRect.left - glassPos.x + padX
                val dy = previewRect.top - glassPos.y + padY
                val dst = androidx.compose.ui.geometry.Rect(
                    Offset(dx, dy),
                    Offset(dx + previewRect.width, dy + previewRect.height)
                )
                if (mirrored) {
                    withTransform({
                        scale(-1f, 1f, pivot = Offset(size.width / 2f, 0f))
                    }) {
                        drawImage(
                            image = img,
                            dstOffset = IntOffset(dst.left.roundToInt(), dst.top.roundToInt()),
                            dstSize = IntSize(previewRect.width.roundToInt(), previewRect.height.roundToInt()),
                        )
                    }
                } else {
                    drawImage(
                        image = img,
                        dstOffset = IntOffset(dst.left.roundToInt(), dst.top.roundToInt()),
                        dstSize = IntSize(previewRect.width.roundToInt(), previewRect.height.roundToInt()),
                    )
                }
            } else {
                drawAmbientField(
                    width = (previewRect.width.takeIf { it > 10f } ?: 1080f),
                    height = (previewRect.height.takeIf { it > 10f } ?: 2200f)
                )
            }
        }
    }
}

@Composable
fun rememberViewfinderGlassBackdrop(
    previewRectState: MutableState<androidx.compose.ui.geometry.Rect>
): ViewfinderGlassBackdrop {
    return remember(previewRectState) { ViewfinderGlassBackdrop(previewRectState) }
}

private fun DrawScope.drawAmbientField(width: Float, height: Float) {
    drawRect(color = Color(0xFF08090D))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(FanhuaAccent.copy(alpha = 0.30f), Color.Transparent),
            center = Offset(width * 0.18f, height * 0.12f),
            radius = width * 0.9f
        ),
        radius = width * 0.9f,
        center = Offset(width * 0.18f, height * 0.12f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF6F7B95).copy(alpha = 0.38f), Color.Transparent),
            center = Offset(width * 0.92f, height * 0.38f),
            radius = width * 0.75f
        ),
        radius = width * 0.75f,
        center = Offset(width * 0.92f, height * 0.38f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF3A4668).copy(alpha = 0.45f), Color.Transparent),
            center = Offset(width * 0.3f, height * 0.88f),
            radius = width * 0.9f
        ),
        radius = width * 0.9f,
        center = Offset(width * 0.3f, height * 0.88f)
    )
}

/**
 * 繁花液态玻璃表面（SoftGlass AGSL 着色器 + G2 连续圆角 + 折射方向光）。
 *
 * 所有传给 `drawBackdrop` 的 lambda 都通过 remember 固定引用，避免重组时重建效果链。
 */
@Composable
fun Modifier.liquidGlass(
    backdrop: GlassBackdrop,
    shape: Shape,
    tint: Color = Color(0xFF0D0D10).copy(alpha = 0.36f),
    shadow: Shadow? = Shadow(alpha = 0.30f),
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    blurDp: Dp? = null,
    borderColor: Color? = null,
    borderWidth: Dp = 0.75.dp,
    panelStyle: Boolean = false
): Modifier {
    val glassEffectsOn = NexioMaterial.glassEffectsEnabled()
    val glassBlur = blurDp ?: if (panelStyle) {
        NexioMaterial.glassPanelBlurDp().dp
    } else {
        NexioMaterial.glassBlurDp().dp
    }
    val blurPx = glassBlur.value
    val shapeBlock: () -> Shape = remember(shape) { { shape } }
    val glassStyle: SoftGlassStyle = remember(glassEffectsOn, panelStyle) {
        NexioMaterial.chromeGlassStyle(isDark = true)
    }
    val effects: GlassEffectScope.() -> Unit = remember(glassBlur, glassEffectsOn, glassStyle, blurPx) {
        {
            if (glassEffectsOn) {
                blur(blurPx.dp.toPx())
                runtimeShaderEffect(
                    key = if (panelStyle) LIQUID_PANEL_SHADER_KEY else LIQUID_GLASS_SHADER_KEY,
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlass(
                        style = glassStyle,
                        width = size.width,
                        height = size.height,
                    )
                }
            }
        }
    }
    val fallbackSurface: (DrawScope.() -> Unit)? = remember(tint, glassEffectsOn) {
        if (glassEffectsOn) {
            { drawRect(tint) }
        } else {
            { drawRect(tint) }
        }
    }
    val shadowBlock: (() -> Shadow?)? = remember(shadow) {
        if (shadow == null) null else { { shadow } }
    }
    val base = this.drawBackdrop(
        backdrop = backdrop,
        shape = shapeBlock,
        effects = effects,
        shadow = shadowBlock,
        layerBlock = layerBlock,
        onDrawSurface = fallbackSurface,
    )
    return if (borderColor != null && borderWidth > 0.dp) {
        base.border(borderWidth, borderColor, shape)
    } else {
        base
    }
}

/**
 * 轻量毛玻璃容器修饰符：不做 AGSL 折射，只做 G2 圆角半透明深色表面 + 细高光描边，
 * 适合列表内大量卡片（如 85 个水印预览卡片）避免过多 AGSL pass 掉帧。
 */
@Composable
fun Modifier.liquidSurface(
    shape: Shape = CircleShape,
    tint: Color = Color(0xC81B1C22),
    borderColor: Color = Color.White.copy(alpha = 0.12f),
    borderWidth: Dp = 0.75.dp
): Modifier {
    val borderShape: Shape = shape
    return this
        .background(tint, borderShape)
        .border(borderWidth, borderColor, borderShape)
}



/** 液态玻璃文字胶囊按钮：NexioUI TextButton。 */
@Composable
fun LiquidGlassTextButton(
    text: String,
    onClick: () -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    textColor: Color = Color.Unspecified,
    fillColor: Color = FanhuaAccent.copy(alpha = 0.92f)
) {
    com.haooz.nexioui.textbutton.TextButton(
        text = text,
        onClick = onClick,
        backdrop = backdrop,
        modifier = modifier.graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        primary = primary,
        fillColor = fillColor,
        textColor = if (primary && textColor == Color.White) Color(0xFF141416) else textColor,
    )
}

/** 纯玻璃胶囊（无需 backdrop 的轻量强调按钮，用于底部 dock 中文字按钮）。 */
@Composable
fun GlassCapsuleButton(
    text: String,
    onClick: () -> Unit,
    backdrop: GlassBackdrop? = null,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    textColor: Color = Color.Unspecified
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        label = "glassCapsuleScale"
    )
    val shape: Shape = remember { ContinuousRoundedRectangle(50.dp) }
    val resolvedTextColor = if (textColor != Color.Unspecified) textColor else if (accent) Color(0xFF141416) else Color.White
    val tint = when {
        accent -> FanhuaAccent.copy(alpha = 0.95f)
        pressed -> Color.White.copy(alpha = 0.18f)
        else -> Color(0xFF16171D).copy(alpha = 0.56f)
    }
    val contentModifier = Modifier
        .height(44.dp)
        .padding(horizontal = 16.dp)
    val base = modifier
        .graphicsLayer { scaleX = scale.value; scaleY = scale.value; alpha = if (enabled) 1f else 0.45f }
    if (backdrop != null) {
        RowWithBackdropGlass(
            backdrop = backdrop,
            shape = shape,
            tint = tint,
            modifier = base.clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
            content = {
                if (leadingIcon != null) {
                    Icon(leadingIcon, contentDescription = null, tint = resolvedTextColor, modifier = Modifier.size(17.dp))
                    SpacerWidth(7.dp)
                }
                Text(text = text, color = resolvedTextColor, style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
            }
        )
    } else {
        Box(
            modifier = base
                .then(Modifier.liquidSurface(shape, tint, if (accent) FanhuaAccent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.14f)))
                .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.then(contentModifier), contentAlignment = Alignment.Center) {
                RowInline(leadingIcon, text, resolvedTextColor)
            }
        }
    }
}

@Composable
private fun RowWithBackdropGlass(
    backdrop: GlassBackdrop,
    shape: Shape,
    tint: Color,
    modifier: Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier.liquidGlass(backdrop, shape, tint = tint),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.height(44.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun RowInline(leadingIcon: ImageVector?, text: String, color: Color) {
    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = color, modifier = Modifier.size(17.dp))
            SpacerWidth(7.dp)
        }
        Text(text = text, color = color, style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SpacerWidth(dp: Dp) {
    androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(dp))
}
/** 液态玻璃圆形图标按钮（NexioUI IconButton 直接采样取景/环境背景）。 */
@Composable
fun LiquidGlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    buttonSize: Dp = 48.dp,
    iconSize: Dp = 21.dp
) {
    IconButton(
        onClick = onClick,
        backdrop = backdrop,
        icon = icon,
        contentDescription = contentDescription,
        modifier = modifier,
        iconSize = iconSize,
        buttonHeight = buttonSize,
        iconTint = if (active) FanhuaAccent else Color.White,
    )
}
