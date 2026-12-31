package com.fanhua.camera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanhua.camera.R
import com.fanhua.camera.camera.compose.CompositionGuide
import com.fanhua.camera.camera.compose.CompositionGuideLoader
import com.fanhua.camera.camera.compose.SmartCompositionCatalog
import com.fanhua.camera.ui.common.FanhuaIcons
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.fanhua.camera.ui.liquid.LiquidGlassIconButton
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.fanhua.camera.ui.liquid.LocalGlassBackdrop
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.fanhua.camera.ui.liquid.liquidGlass
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.fanhua.camera.ui.liquid.rememberAmbientGlassBackdrop
import com.fanhua.camera.ui.theme.Leica
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 智能构图参考图叠加层。
 *
 * 把选中的构图样张按画幅等比铺在预览上（Fit 保证样张完整可见），
 * [alpha] 控制透明度，让用户能同时看到真实画面和参考构图。
 */
@Composable
fun CompositionGuideOverlay(
    guideId: Int?,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    val guide = SmartCompositionCatalog.find(guideId) ?: return
    val context = LocalContext.current
    val loader = remember { CompositionGuideLoader(context) }
    var bitmap by remember(guide.id) { mutableStateOf<android.graphics.Bitmap?>(null) }

    LaunchedEffect(guide.id) {
        bitmap = withContext(Dispatchers.IO) { loader.load(guide) }
    }

    val bmp = bitmap ?: return
    Image(
        bitmap = bmp.asImageBitmap(),
        contentDescription = stringResource(R.string.composition_guide_overlay),
        contentScale = ContentScale.Fit,
        alpha = alpha,
        modifier = modifier.fillMaxSize()
    )
}

/**
 * 智能构图选择面板（风味相机式）。
 *
 * 顶部两个入口卡片：「AI 构图」（点闪光标图标进入检测构图）与
 * 「无」（清除模板）；下方是 63 个构图模板的两行网格预览，
 * 选中态红色描边。透明度档位固定在底部。
 */
@Composable
fun CompositionGuidePicker(
    selectedId: Int?,
    autoCompositionEnabled: Boolean,
    alpha: Float,
    onSelect: (Int?) -> Unit,
    onAlphaChange: (Float) -> Unit,
    onClose: () -> Unit,
    onAutoComposition: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val loader = remember { CompositionGuideLoader(context) }
    val smart = remember { SmartCompositionCatalog.smartGuides() }
    val creative = remember { SmartCompositionCatalog.creativeGuides() }
    val backdrop = LocalGlassBackdrop.current ?: rememberAmbientGlassBackdrop()
    val panelShape = remember { ContinuousRoundedRectangle(28.dp) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(backdrop, panelShape, tint = Color(0xAA0D0D10))
            .continuousBorder(0.75.dp, Color.White.copy(alpha = 0.16f), 28.dp)
            .padding(vertical = 12.dp)
    ) {
        // 标题行
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.composition_title),
                color = Leica.Text,
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.composition_count, smart.size + creative.size),
                color = Leica.TextFaint,
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(modifier = Modifier.weight(1f))
            LiquidGlassIconButton(
                icon = FanhuaIcons.Close,
                contentDescription = stringResource(R.string.composition_close),
                onClick = onClose,
                backdrop = backdrop,
                buttonSize = 34.dp,
                iconSize = 17.dp
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        // 入口卡片行：AI 构图 / 无
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EntryCard(
                title = stringResource(R.string.composition_entry),
                subtitle = stringResource(R.string.composition_entry_desc),
                selected = autoCompositionEnabled,
                leading = { AiBadge() },
                backdrop = backdrop,
                onClick = {
                    // 一键识别：关面板、开启持续检测引导
                    onClose()
                    onAutoComposition()
                },
                modifier = Modifier.weight(1f)
            )
            EntryCard(
                title = stringResource(R.string.composition_none),
                subtitle = stringResource(R.string.composition_none_desc),
                selected = selectedId == null && !autoCompositionEnabled,
                leading = { NoneBadge() },
                backdrop = backdrop,
                onClick = { onSelect(null) },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        // 模板网格：智能构图（1..48）+ 创意构图（49..63），各占一节
        SectionLabel(stringResource(R.string.composition_smart))
        GuideGrid(
            guides = smart,
            selectedId = selectedId,
            loader = loader,
            onSelect = onSelect
        )
        Spacer(modifier = Modifier.height(8.dp))
        SectionLabel(stringResource(R.string.composition_creative))
        GuideGrid(
            guides = creative,
            selectedId = selectedId,
            loader = loader,
            onSelect = onSelect
        )

        // 透明度：仅选中模板时显示
        if (selectedId != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.composition_opacity),
                    color = Leica.TextFaint,
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(modifier = Modifier.width(10.dp))
                GlassAlphaSlider(
                    value = alpha,
                    onValueChange = onAlphaChange,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "${(alpha.coerceIn(0f, 1f) * 100).toInt()}%",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

/** AI 构图入口卡：左侧发光圆标 + 文案，选中态红色描边。 */
@Composable
private fun EntryCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    leading: @Composable () -> Unit,
    backdrop: GlassBackdrop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = remember { ContinuousRoundedRectangle(16.dp) }
    Row(
        modifier = modifier
            .liquidGlass(backdrop, shape, tint = Color(0x661A1B20))
            .continuousBorder(
                if (selected) 1.5.dp else 0.5.dp,
                if (selected) Color(0xFFF2C94C) else Color.White.copy(alpha = 0.14f),
                16.dp
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = title,
                color = if (selected) FanhuaAccent else Leica.Text,
                style = MaterialTheme.typography.labelMedium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = Leica.TextFaint,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1
            )
        }
    }
}

/** AI 构图徽标：径向光斑 + 中心点，模拟「检测中」的观感。 */
@Composable
private fun AiBadge() {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(FanhuaAccent.copy(alpha = 0.85f), FanhuaAccent.copy(alpha = 0.12f))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(Leica.White)
        )
    }
}

/** 「无」入口徽标：空圆环。 */
@Composable
private fun NoneBadge() {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .border(1.5.dp, Leica.TextDim, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(Leica.TextDim)
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = Leica.TextFaint,
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
        modifier = Modifier.padding(start = 16.dp, bottom = 6.dp)
    )
}

/** 模板网格：4 列，每格是样张缩略 + 编号，选中红框。 */
@Composable
private fun GuideGrid(
    guides: List<CompositionGuide>,
    selectedId: Int?,
    loader: CompositionGuideLoader,
    onSelect: (Int?) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.height(gridHeight(guides.size))
    ) {
        items(guides, key = { it.id }) { guide ->
            val selected = guide.id == selectedId
            var cover by remember(guide.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
            LaunchedEffect(guide.id) {
                cover = withContext(Dispatchers.IO) { loader.loadCover(guide) }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.86f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black)
                        .border(
                            width = if (selected) 1.5.dp else 0.5.dp,
                            color = if (selected) FanhuaAccent else Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(4.dp)
                        )
                        .clickable { onSelect(if (selected) null else guide.id) }
                ) {
                    cover?.let {
                        Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = guide.id.toString(),
                    color = if (selected) FanhuaAccent else Leica.TextFaint,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

/** Hairline glass slider: no Material ripple, track, or oversized thumb. */
@Composable
private fun GlassAlphaSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val fraction = value.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier.height(32.dp).pointerInput(onValueChange) {
            fun update(x: Float) = onValueChange((x / size.width).coerceIn(0.05f, 1f))
            detectDragGestures(
                onDragStart = { update(it.x) },
                onDrag = { change, _ -> change.consume(); update(change.position.x) }
            )
        }.pointerInput(onValueChange) {
            detectTapGestures { onValueChange((it.x / size.width).coerceIn(0.05f, 1f)) }
        }
    ) {
        val y = size.height / 2f
        val end = size.width * fraction
        drawLine(Color.White.copy(alpha = 0.16f), Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), StrokeCap.Round)
        drawLine(Color(0xFFF2C94C), Offset(0f, y), Offset(end, y), 3.dp.toPx(), StrokeCap.Round)
        drawCircle(Color.White.copy(alpha = 0.16f), 8.dp.toPx(), Offset(end, y))
        drawCircle(Color.White, 4.dp.toPx(), Offset(end, y))
    }
}

/** 网格高度：行数 = ceil(n / 4)，每行 ≈ 108dp。 */
private fun gridHeight(itemCount: Int): androidx.compose.ui.unit.Dp {
    val rows = (itemCount + 3) / 4
    return (rows * 108).dp
}
