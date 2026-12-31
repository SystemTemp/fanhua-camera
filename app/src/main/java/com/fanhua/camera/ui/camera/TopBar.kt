package com.fanhua.camera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanhua.camera.R
import com.fanhua.camera.camera.core.CameraUiState
import com.fanhua.camera.camera.core.FlashMode
import com.fanhua.camera.camera.core.PhotoAspect
import com.fanhua.camera.ui.common.FanhuaIcons
import com.fanhua.camera.ui.common.GlassIconButton
import com.fanhua.camera.ui.liquid.LocalGlassBackdrop
import com.fanhua.camera.ui.liquid.liquidGlass
import com.fanhua.camera.ui.liquid.liquidSurface
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.haooz.softglass.shape.ContinuousRoundedRectangle

/**
 * 取景框上方的独立顶栏（不遮挡取景画面）：
 * 左：返回首页（可选） + 闪光；中：画幅胶囊；右：网格 / 设置 / 隐藏控件。
 */
@Composable
fun TopBar(
    state: CameraUiState,
    deviceAngle: Int = 0,
    onFlashToggle: () -> Unit,
    onTorchToggle: () -> Unit,
    onAspectToggle: () -> Unit,
    onAutoCompositionToggle: () -> Unit,
    onSuperResToggle: () -> Unit,
    onSettings: () -> Unit,
    onHideControls: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onGridToggle: (() -> Unit)? = null
) {
    val amber = FanhuaAccent
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            PlainTopIcon(FanhuaIcons.ArrowLeft, stringResource(R.string.action_cancel), onBack)
        }
        val flashActive = state.torchEnabled || state.flashMode != FlashMode.OFF
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onFlashToggle)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (state.torchEnabled) FanhuaIcons.Torch else flashIcon(state.flashMode),
                contentDescription = stringResource(R.string.flash_auto),
                tint = if (flashActive) amber else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(17.dp)
            )
            if (flashActive || state.flashMode == FlashMode.AUTO) {
                Text(
                    text = if (state.torchEnabled) stringResource(R.string.torch_on) else stringResource(state.flashMode.labelRes),
                    color = if (flashActive) amber else Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }

        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            AspectPill(aspect = state.photoAspect, onClick = onAspectToggle)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (onGridToggle != null) {
                PlainTopIcon(
                    icon = FanhuaIcons.Grid,
                    contentDescription = stringResource(R.string.grid),
                    onClick = onGridToggle,
                    active = state.gridEnabled
                )
            }
            PlainTopIcon(
                icon = FanhuaIcons.Settings,
                contentDescription = stringResource(R.string.action_settings),
                onClick = onSettings
            )
            PlainTopIcon(
                icon = FanhuaIcons.VisibilityOff,
                contentDescription = stringResource(R.string.hide_controls),
                onClick = onHideControls
            )
        }
    }
}


@Composable
private fun AspectPill(aspect: PhotoAspect, onClick: () -> Unit) {
    val label = when (aspect) {
        PhotoAspect.RATIO_4_3 -> "4:3"
        PhotoAspect.RATIO_16_9 -> "16:9"
        PhotoAspect.RATIO_1_1 -> "1:1"
        PhotoAspect.FULL -> "MAX"
    }
    val glassBackdrop = LocalGlassBackdrop.current
    val shape = remember { ContinuousRoundedRectangle(20.dp) }
    val surfaceModifier = if (glassBackdrop != null) {
        Modifier.liquidGlass(
            backdrop = glassBackdrop,
            shape = shape,
            tint = Color(0xFF1B1C20).copy(alpha = 0.42f),
            borderColor = Color.White.copy(alpha = 0.14f)
        )
    } else {
        Modifier.liquidSurface(shape, Color(0xFF1B1C20), Color.White.copy(alpha = 0.12f), 0.7.dp)
    }
    Row(
        modifier = Modifier
            .then(surfaceModifier)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = FanhuaIcons.Aspect,
            contentDescription = stringResource(R.string.settings_photo_aspect),
            tint = FanhuaAccent,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 5.dp)
        )
    }
}

@Composable
private fun PlainTopIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    active: Boolean = false,
    gridHandler: Any? = null
) {
    GlassIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        active = active,
        buttonSize = 38.dp,
        iconSize = 20.dp
    )
}

private fun flashIcon(mode: FlashMode): ImageVector = when (mode) {
    FlashMode.AUTO -> FanhuaIcons.FlashAuto
    FlashMode.ON -> FanhuaIcons.FlashOn
    FlashMode.OFF -> FanhuaIcons.FlashOff
}
