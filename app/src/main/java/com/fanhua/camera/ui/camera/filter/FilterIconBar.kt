package com.fanhua.camera.ui.camera.filter

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanhua.camera.camera.core.CameraUiState
import com.fanhua.camera.camera.filters.FilterGroup
import com.fanhua.camera.camera.filters.FilterPreset
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Characteristic cast retained as a tiny color cue when no thumbnail is available. */
fun presetPreviewTint(preset: FilterPreset): Color = when (preset) {
    FilterPreset.ORIGINAL, FilterPreset.FILM_NEUTRAL, FilterPreset.SDR -> Color(0xFFD8DADF)
    FilterPreset.DREAM -> Color(0xFFE5A8C8)
    FilterPreset.FILM_BW -> Color(0xFFA5A5A8)
    FilterPreset.FILM_COLD_WHITE, FilterPreset.FILM_TEAL_BLUE, FilterPreset.LEICA_TEAL -> Color(0xFF69BCD1)
    FilterPreset.FILM_BLACKGOLD, FilterPreset.LEICA_BRASS -> Color(0xFFD6A44E)
    FilterPreset.FILM_RED -> Color(0xFFF2C94C)
    FilterPreset.FILM_WHITENING, FilterPreset.FILM_CLEAR -> Color(0xFFE2EDF2)
    FilterPreset.FILM_FRESH, FilterPreset.FILM_NATURE -> Color(0xFF8FCB9A)
    FilterPreset.FILM_VIVID, FilterPreset.LEICA_CHROME -> Color(0xFFF07A58)
    FilterPreset.LEICA_M9, FilterPreset.KODAK_PORTRA -> Color(0xFFE2A079)
    FilterPreset.LEICA_M3, FilterPreset.FUJI_CLASSIC, FilterPreset.LEICA_ETERNAL -> Color(0xFFC6A886)
    FilterPreset.TEAL_ORANGE -> Color(0xFF66B5B3)
    FilterPreset.CINEMATIC -> Color(0xFF779AA5)
    FilterPreset.APPLE_LOG -> Color(0xFF9D9DA2)
    FilterPreset.CUSTOM_LUT -> Color(0xFFC398E3)
    else -> when (preset.group) {
        FilterGroup.LEICA -> Color(0xFFD4B18A)
        FilterGroup.TONE -> Color(0xFFB9A4C9)
        FilterGroup.FILM -> Color(0xFF9EAFBE)
        else -> Color(0xFFD0D0D4)
    }
}

/** 加载并缓存某个滤镜的方形效果预览图（首次在 IO 线程渲染）。 */
@Composable
fun rememberFilterThumbnail(preset: FilterPreset): ImageBitmap? {
    val context = LocalContext.current
    val thumb by produceState<ImageBitmap?>(initialValue = FilterThumbnailLoader.cached(preset), key1 = preset) {
        value = FilterThumbnailLoader.cached(preset) ?: withContext(Dispatchers.IO) { FilterThumbnailLoader.load(context, preset) }
    }
    return thumb
}

/**
 * 滤镜横向列表：每项是一张方形实拍预览图，下方是该滤镜的实时名称。
 */
@Composable
fun FilterIconBar(
    state: CameraUiState,
    onSelect: (FilterPreset) -> Unit,
    backdrop: com.haooz.softglass.backdrop.GlassBackdrop? = null,
    modifier: Modifier = Modifier,
    group: FilterGroup? = null
) {
    val presets = remember(group) { if (group == null) FilterPreset.entries else FilterPreset.ofGroup(group) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndexFor(group, state.preset))
    val selectedIndex = presets.indexOf(state.preset).coerceAtLeast(0)
    LaunchedEffect(state.preset, group) {
        if (selectedIndex >= 0) listState.animateScrollToItem(selectedIndex)
    }
    Box(
        modifier = modifier.fillMaxWidth().height(110.dp),
        contentAlignment = Alignment.Center
    ) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            items(presets, key = { it.name }) { preset ->
                FilterPreviewTile(
                    preset = preset,
                    selected = preset == state.preset,
                    onSelect = { onSelect(preset) }
                )
            }
        }
    }
}

@Composable
private fun FilterPreviewTile(
    preset: FilterPreset,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "filterThumbPress"
    )
    val thumbShape: Shape = remember { ContinuousRoundedRectangle(10.dp) }
    val label = stringResource(preset.labelRes)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(80.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(ContinuousRoundedRectangle(12.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onSelect)
            .padding(vertical = 2.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            val thumb = rememberFilterThumbnail(preset)
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(thumbShape)
                    .background(presetPreviewTint(preset).copy(alpha = 0.28f))
                    .then(
                        if (selected) Modifier.border(2.dp, FanhuaAccent, thumbShape)
                        else Modifier.continuousBorder(1.dp, Color.White.copy(alpha = 0.14f), 10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb,
                        contentDescription = label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(72.dp)
                    )
                } else {
                    Box(
                        Modifier.size(18.dp)
                            .clip(ContinuousRoundedRectangle(6.dp))
                            .background(presetPreviewTint(preset))
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = if (selected) FanhuaAccent else Color.White.copy(alpha = 0.85f),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            letterSpacing = 0.sp,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

private fun selectedIndexFor(group: FilterGroup?, preset: FilterPreset): Int {
    val list = if (group == null) FilterPreset.entries else FilterPreset.ofGroup(group)
    return list.indexOf(preset).coerceAtLeast(0)
}
