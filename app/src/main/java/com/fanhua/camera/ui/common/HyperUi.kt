package com.fanhua.camera.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fanhua.camera.ui.liquid.LiquidGlassIconButton
import com.fanhua.camera.ui.liquid.LocalGlassBackdrop
import com.fanhua.camera.ui.liquid.liquidGlass
import com.fanhua.camera.ui.liquid.liquidSurface
import com.fanhua.camera.ui.liquid.rememberAmbientGlassBackdrop
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.haooz.nexioui.switch.Switch
import com.haooz.nexioui.switch.SwitchDefaults
import com.haooz.softglass.backdrop.backdrops.rememberCanvasBackdrop
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousClip
import kotlinx.coroutines.launch

private val GlassWhite = Color(0xFFF7F7F8)
private val GlassSecondary = Color.White.copy(alpha = 0.62f)
private val GlassHairline = Color.White.copy(alpha = 0.12f)
private val DarkInk = Color(0xFF141416)
private val DangerCoral = Color(0xFFFF7A70)

@Composable
internal fun glassBodyStyle() = TextStyle(
    color = GlassWhite,
    fontSize = 16.sp,
    lineHeight = 22.sp,
    letterSpacing = 0.sp,
    fontWeight = FontWeight.Normal
)

@Composable
internal fun glassSecondaryStyle() = glassBodyStyle().copy(
    color = GlassSecondary,
    fontSize = 13.sp,
    lineHeight = 18.sp
)

/** 自绘底部弹层：独立 Dialog 中使用 CanvasBackdrop，避免父窗口采样坐标错位。 */
@Composable
fun HyperSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(320)) }
    fun dismiss() {
        scope.launch {
            reveal.animateTo(0f, tween(180))
            onDismiss()
        }
    }
    Dialog(
        onDismissRequest = ::dismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        // BackHandler 必须在 Dialog 内容里注册：放在 Dialog 外时返回键会被 Dialog 窗口的
        // onBackPressedDispatcher 先消费，dismissOnBackPress=false 又让它吞掉事件，
        // 导致设置/水印等弹层按返回键毫无反应（只能点 X 才能关）。
        BackHandler(onBack = ::dismiss)
        val sheetBackdrop = rememberCanvasBackdrop {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF1B1B20), Color(0xFF0A0A0D))))
            drawCircle(FanhuaAccent.copy(alpha = 0.13f), radius = size.width * 0.42f, center = Offset(size.width * 0.05f, size.height * 0.12f))
            drawCircle(Color(0xFFFFCE16).copy(alpha = 0.04f), radius = size.width * 0.28f, center = Offset(size.width * 0.95f, size.height * 0.48f))
            drawCircle(Color(0xFF5A6680).copy(alpha = 0.12f), radius = size.width * 0.42f, center = Offset(size.width * 0.55f, size.height))
        }
        val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.90f
        val shape = remember { ContinuousRoundedRectangle(topStart = 32.dp, topEnd = 32.dp) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.60f * reveal.value))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = ::dismiss)
                .statusBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            CompositionLocalProvider(LocalGlassBackdrop provides sheetBackdrop) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxHeight)
                        .graphicsLayer {
                            translationY = (1f - reveal.value) * size.height
                            alpha = reveal.value.coerceIn(0.25f, 1f)
                        }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .liquidGlass(
                            backdrop = sheetBackdrop,
                            shape = shape,
                            tint = Color(0xFF111114).copy(alpha = 0.56f),
                            borderColor = GlassHairline,
                            borderWidth = 0.8.dp,
                            panelStyle = true
                        )
                        .navigationBarsPadding(),
                    content = content
                )
            }
        }
    }
}

/** 毛玻璃拖拽把手。 */
@Composable
fun SheetGrabber() {
    Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(40.dp).height(5.dp).continuousClip(3.dp)
                .background(Color.White.copy(alpha = 0.24f))
        )
    }
}

@Composable
fun SheetHeader(title: String, icon: ImageVector, onDismiss: () -> Unit) {
    Column {
        SheetGrabber()
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(38.dp).continuousClip(19.dp).background(FanhuaAccent.copy(alpha = 0.14f))
                    .continuousBorder(0.7.dp, FanhuaAccent.copy(alpha = 0.34f), 19.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = FanhuaAccent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(13.dp))
            Text(title, color = GlassWhite, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, modifier = Modifier.weight(1f))
            GlassIconButton(FanhuaIcons.Close, null, onDismiss, buttonSize = 38.dp, iconSize = 18.dp)
        }
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    buttonSize: Dp = 40.dp,
    iconSize: Dp = 20.dp
) {
    val backdrop = LocalGlassBackdrop.current
    if (backdrop != null) {
        LiquidGlassIconButton(icon, contentDescription, onClick, backdrop, modifier, active, buttonSize, iconSize)
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.90f else 1f, spring(0.55f, 650f), label = "glassIconPress")
    Box(
        modifier.size(buttonSize).graphicsLayer { scaleX = scale; scaleY = scale }
            .continuousClip(buttonSize / 2)
            .background(if (active) FanhuaAccent.copy(alpha = 0.16f) else Color(0xFF18181C).copy(alpha = 0.72f))
            .continuousBorder(0.8.dp, if (active) FanhuaAccent.copy(alpha = 0.4f) else GlassHairline, buttonSize / 2)
            .clickable(interaction, null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = if (active) FanhuaAccent else GlassWhite, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun SectionHeader(text: String) {
    Row(
        modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.width(3.dp).height(13.dp).continuousClip(2.dp).background(FanhuaAccent)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = GlassSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp
        )
    }
}

@Composable
fun HyperGroup(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 4.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val backdrop = LocalGlassBackdrop.current
    val shape = remember { ContinuousRoundedRectangle(24.dp) }
    Column(
        modifier = modifier.fillMaxWidth()
            .then(
                if (backdrop != null) {
                    Modifier.liquidGlass(
                        backdrop = backdrop,
                        shape = shape,
                        tint = Color(0xFF111114).copy(alpha = 0.50f),
                        borderColor = Color.White.copy(alpha = 0.14f),
                        borderWidth = 0.8.dp
                    )
                } else {
                    Modifier.liquidSurface(
                        shape = shape,
                        tint = Color(0xE017171B),
                        borderColor = Color.White.copy(alpha = 0.14f)
                    )
                }
            )
            .padding(vertical = contentPadding),
        content = content
    )
}

@Composable
fun GroupDivider() {
    Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(0.7.dp).background(Color.White.copy(alpha = 0.08f)))
}

@Composable
private fun GlassSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors().copy(
            checkedThumbColor = DarkInk,
            uncheckedThumbColor = Color(0xFFE4E4E7),
            checkedTrackColor = FanhuaAccent,
            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
            disabledCheckedTrackColor = FanhuaAccent.copy(alpha = 0.35f),
            disabledUncheckedTrackColor = Color.White.copy(alpha = 0.08f),
            focusOutline = Color.White.copy(alpha = 0.18f)
        )
    )
}

@Composable
fun ToggleRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = glassBodyStyle())
            if (description.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(description, style = glassSecondaryStyle())
            }
        }
        Spacer(Modifier.width(16.dp))
        GlassSwitch(checked, onCheckedChange)
    }
}

@Composable
fun HyperSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)? = null) {
    GlassSwitch(checked, onCheckedChange)
}

@Composable
fun SelectableRow(label: String, selected: Boolean, onClick: () -> Unit, trailing: String? = null) {
    Row(
        Modifier.fillMaxWidth().background(if (selected) FanhuaAccent.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) Box(Modifier.width(3.dp).height(20.dp).continuousClip(2.dp).background(FanhuaAccent))
        else Spacer(Modifier.width(3.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            style = glassBodyStyle().copy(
                color = if (selected) FanhuaAccent else GlassWhite,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
            ),
            modifier = Modifier.weight(1f)
        )
        trailing?.let {
            Text(it, style = glassSecondaryStyle())
            Spacer(Modifier.width(8.dp))
        }
        if (selected) Icon(FanhuaIcons.Check, null, tint = FanhuaAccent, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun ValueRow(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = glassBodyStyle())
        Spacer(Modifier.weight(1f))
        Text(value, style = glassSecondaryStyle())
        Spacer(Modifier.width(8.dp))
        Icon(FanhuaIcons.ArrowRight, null, tint = GlassSecondary, modifier = Modifier.size(17.dp))
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = glassSecondaryStyle(), modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(value, style = glassSecondaryStyle().copy(color = GlassWhite, fontWeight = FontWeight.Medium))
    }
}

/** 通用居中玻璃面板，供确认、反馈与更新弹窗复用。 */
@Composable
fun HyperGlassDialog(
    onDismiss: () -> Unit,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val backdrop = rememberAmbientGlassBackdrop()
        val shape = remember { ContinuousRoundedRectangle(30.dp) }
        val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.88f
        CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
            Box(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 360.dp)
                        .heightIn(max = maxHeight)
                        .liquidGlass(
                            backdrop = backdrop,
                            shape = shape,
                            tint = Color(0xFF101014).copy(alpha = 0.72f),
                            borderColor = Color.White.copy(alpha = 0.15f),
                            borderWidth = 0.8.dp,
                            panelStyle = true
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                        content = content
                    )
                }
            }
        }
    }
}

@Composable
fun HyperConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    dismissText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false
) {
    HyperGlassDialog(onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (destructive) {
                Box(
                    Modifier.width(3.dp).height(22.dp).continuousClip(2.dp).background(DangerCoral)
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(title, color = GlassWhite, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text(message, style = glassSecondaryStyle().copy(fontSize = 14.sp, lineHeight = 21.sp))
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FanhuaButton(dismissText, onDismiss, modifier = Modifier.weight(1f))
            FanhuaButton(confirmText, onConfirm, modifier = Modifier.weight(1f), style = FanhuaButtonStyle.Solid)
        }
    }
}
