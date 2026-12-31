package com.fanhua.camera.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanhua.camera.ui.liquid.LocalGlassBackdrop
import com.fanhua.camera.ui.liquid.liquidGlass
import com.fanhua.camera.ui.liquid.rememberAmbientGlassBackdrop
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousClip

enum class FanhuaButtonStyle { Outline, Solid }

private val AmberButtonInk = Color(0xFF141416)

/** 50dp 液态玻璃胶囊按钮；Solid 使用暖琥珀金底 + 深色文字，Outline 使用白色细描边。 */
@Composable
fun FanhuaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: FanhuaButtonStyle = FanhuaButtonStyle.Outline,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    val backdrop = LocalGlassBackdrop.current ?: rememberAmbientGlassBackdrop()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.96f else 1f, spring(0.55f, 650f), label = "fanhuaButtonPress")
    val shape = remember { ContinuousRoundedRectangle(25.dp) }
    val contentColor = if (style == FanhuaButtonStyle.Solid) AmberButtonInk else Color(0xFFF5F5F6)
    Box(
        modifier.height(50.dp).alpha(if (enabled) 1f else 0.42f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .continuousClip(25.dp)
            .liquidGlass(
                backdrop = backdrop,
                shape = shape,
                tint = if (style == FanhuaButtonStyle.Solid) FanhuaAccent.copy(alpha = 0.95f) else Color(0xFF111114).copy(alpha = 0.45f),
                borderColor = if (style == FanhuaButtonStyle.Solid) FanhuaAccent else Color.White.copy(alpha = 0.16f),
                borderWidth = 0.8.dp
            )
            .then(if (style == FanhuaButtonStyle.Solid) Modifier.background(FanhuaAccent) else Modifier)
            .clickable(interaction, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            leadingIcon?.let {
                Icon(it, null, tint = contentColor, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = contentColor, fontSize = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp)
        }
    }
}
