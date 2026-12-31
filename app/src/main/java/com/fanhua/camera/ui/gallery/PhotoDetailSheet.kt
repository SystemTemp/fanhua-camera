package com.fanhua.camera.ui.gallery

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fanhua.camera.R
import com.fanhua.camera.media.MediaEntry
import com.fanhua.camera.media.MediaRepository
import com.fanhua.camera.ui.common.FanhuaIcons
import com.fanhua.camera.ui.liquid.LiquidGlassIconButton
import com.fanhua.camera.ui.liquid.LocalGlassBackdrop
import com.fanhua.camera.ui.liquid.liquidGlass
import com.fanhua.camera.ui.liquid.rememberAmbientGlassBackdrop
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val DetailBlack = Color(0xFF050507)
private val DetailDestructive = Color(0xFFE5534B)

@Composable
internal fun PhotoDetailSheet(
    entries: List<MediaEntry>,
    initialIndex: Int,
    processing: Boolean,
    repository: MediaRepository,
    onDismiss: () -> Unit,
    onIndexChange: (Int) -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onReprocess: () -> Unit,
    onOpenSystem: () -> Unit
) {
    if (entries.isEmpty()) return
    var index by remember(initialIndex) { mutableStateOf(initialIndex.coerceIn(0, entries.lastIndex)) }
    val entry = entries.getOrNull(index) ?: return
    var chromeVisible by remember { mutableStateOf(true) }
    var showDetails by remember { mutableStateOf(false) }
    var scale by remember(index) { mutableStateOf(1f) }
    var offset by remember(index) { mutableStateOf(Offset.Zero) }
    val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }
    val filmstripState = rememberLazyListState()

    val density = LocalDensity.current
    LaunchedEffect(index) {
        onIndexChange(index)
        scale = 1f
        offset = Offset.Zero
        filmstripState.animateScrollToItem(
            index = index,
            scrollOffset = -with(density) { 150.dp.roundToPx() }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val backdrop = LocalGlassBackdrop.current ?: rememberAmbientGlassBackdrop()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DetailBlack)
        ) {
            AnimatedContent(
                targetState = index,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(240)) { -it / 3 } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally(tween(260)) { -it / 3 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(240)) { it / 3 } + fadeOut(tween(180)))
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .pointerInput(entries.size, index) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var totalX = 0f
                            var multiTouch = false
                            var workingScale = scale
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.size > 1) multiTouch = true
                                if (multiTouch || workingScale > 1.001f) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    workingScale = (workingScale * zoom).coerceIn(1f, 6f)
                                    scale = workingScale
                                    offset = if (workingScale > 1f) {
                                        val limitX = size.width * (workingScale - 1f) / 2f
                                        val limitY = size.height * (workingScale - 1f) / 2f
                                        Offset(
                                            (offset.x + pan.x).coerceIn(-limitX, limitX),
                                            (offset.y + pan.y).coerceIn(-limitY, limitY)
                                        )
                                    } else Offset.Zero
                                    event.changes.forEach { it.consume() }
                                } else {
                                    totalX += event.calculatePan().x
                                }
                                if (event.changes.none { it.pressed }) break
                            }
                            if (!multiTouch && workingScale <= 1.001f && abs(totalX) > swipeThreshold) {
                                if (totalX < 0 && index < entries.lastIndex) index++
                                if (totalX > 0 && index > 0) index--
                            }
                        }
                    }
                    .pointerInput(index) {
                        detectTapGestures(
                            onTap = { chromeVisible = !chromeVisible },
                            onDoubleTap = { tap ->
                                if (scale > 1f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                    offset = Offset(
                                        ((size.width / 2f - tap.x) * 1.5f).coerceIn(
                                            -size.width * 0.75f, size.width * 0.75f
                                        ),
                                        ((size.height / 2f - tap.y) * 1.5f).coerceIn(
                                            -size.height * 0.75f, size.height * 0.75f
                                        )
                                    )
                                }
                            }
                        )
                    },
                label = "photoPager"
            ) { target ->
                val targetEntry = entries.getOrNull(target) ?: entry
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MediaThumbnail(
                        entry = targetEntry,
                        repository = repository,
                        target = 2400,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            }
                    )
                    if (targetEntry.isVideo) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .liquidGlass(backdrop, CircleShape, Color.Black.copy(alpha = 0.24f))
                                .clickable(onClick = onOpenSystem),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = FanhuaIcons.Play,
                                contentDescription = stringResource(R.string.gallery_open),
                                tint = Color.White,
                                modifier = Modifier.size(31.dp)
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
            )
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(160)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidGlassIconButton(
                        icon = FanhuaIcons.ArrowLeft,
                        contentDescription = stringResource(R.string.action_close),
                        onClick = onDismiss,
                        backdrop = backdrop,
                        buttonSize = 44.dp,
                        iconSize = 20.dp
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = SimpleDateFormat("yyyy.MM.dd  HH:mm", Locale.getDefault())
                                .format(Date(entry.dateTaken)),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${index + 1} / ${entries.size}",
                            color = Color.White.copy(alpha = 0.52f),
                            fontSize = 11.sp
                        )
                    }
                    LiquidGlassIconButton(
                        icon = FanhuaIcons.Info,
                        contentDescription = "详情",
                        onClick = { showDetails = true },
                        backdrop = backdrop,
                        active = showDetails,
                        buttonSize = 44.dp,
                        iconSize = 20.dp
                    )
                }
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(160)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                            )
                        )
                        .navigationBarsPadding()
                        .padding(bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LazyRow(
                        state = filmstripState,
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(entries, key = { _, item -> item.uri.toString() }) { itemIndex, item ->
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(ContinuousRoundedRectangle(7.dp))
                                    .then(
                                        if (itemIndex == index) Modifier.border(
                                            1.6.dp,
                                            FanhuaAccent,
                                            ContinuousRoundedRectangle(7.dp)
                                        ) else Modifier.border(
                                            0.5.dp,
                                            Color.White.copy(alpha = 0.15f),
                                            ContinuousRoundedRectangle(7.dp)
                                        )
                                    )
                                    .clickable { index = itemIndex }
                            ) {
                                MediaThumbnail(
                                    entry = item,
                                    repository = repository,
                                    target = 160,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (itemIndex != index) {
                                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(13.dp))
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .liquidGlass(
                                backdrop = backdrop,
                                shape = ContinuousRoundedRectangle(28.dp),
                                tint = Color(0xFF17171B).copy(alpha = 0.58f)
                            )
                            .padding(horizontal = 5.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DockAction(GalleryIcons.Share, stringResource(R.string.gallery_share), onShare, accent = true)
                        DockAction(FanhuaIcons.Info, "详情", onClick = { showDetails = true })
                        if (!entry.isVideo) {
                            DockAction(
                                FanhuaIcons.Refresh,
                                if (processing) stringResource(R.string.message_processing)
                                else stringResource(R.string.reprocess),
                                onReprocess,
                                accent = true
                            )
                        }
                        DockAction(GalleryIcons.Open, "系统打开", onOpenSystem)
                        DockAction(GalleryIcons.Delete, stringResource(R.string.delete), onDelete, true)
                    }
                }
            }
        }

        if (showDetails) {
            ExifInfoPanel(
                entry = entry,
                repository = repository,
                backdrop = backdrop,
                onDismiss = { showDetails = false }
            )
        }
    }
}

@Composable
private fun DockAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    destructive: Boolean = false,
    accent: Boolean = false
) {
    Column(
        modifier = Modifier
            .clip(ContinuousRoundedRectangle(22.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 3.dp, vertical = 7.dp)
            .width(52.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (destructive) DetailDestructive else if (accent) FanhuaAccent else Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            color = if (destructive) DetailDestructive else if (accent) FanhuaAccent else Color.White.copy(alpha = 0.68f),
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExifInfoPanel(
    entry: MediaEntry,
    repository: MediaRepository,
    backdrop: GlassBackdrop,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val metadata by produceState<PhotoMetadata?>(initialValue = null, entry.uri) {
        value = ExifInfoReader.read(context, entry)
    }
    val preset = remember(entry.displayName) {
        runCatching {
            com.fanhua.camera.camera.filters.FilterPreset.valueOf(
                entry.displayName.substringBeforeLast('.').split('_').last()
            )
        }.getOrNull()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.64f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .liquidGlass(
                    backdrop = backdrop,
                    shape = ContinuousRoundedRectangle(30.dp),
                    tint = Color(0xFF111114).copy(alpha = 0.92f)
                )
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(ContinuousRoundedRectangle(10.dp))
                ) {
                    MediaThumbnail(
                        entry = entry,
                        repository = repository,
                        target = 240,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.displayName.ifBlank { "—" },
                        color = Color.White,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = preset?.let { stringResource(it.labelRes) + " · 含后期滤镜" } ?: "拍摄参数",
                        color = Color.White.copy(alpha = 0.48f),
                        fontSize = 11.sp
                    )
                }
                LiquidGlassIconButton(
                    icon = FanhuaIcons.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    backdrop = backdrop,
                    buttonSize = 38.dp,
                    iconSize = 17.dp
                )
            }
            Spacer(Modifier.height(20.dp))
            if (metadata == null) {
                Text("正在读取…", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
            } else {
                val data = metadata ?: return@Column
                SpecSection("文件")
                SpecRow("拍摄时间", formatDateTime(data.capturedAt))
                SpecRow("分辨率", data.width?.let { width -> data.height?.let { "${width} × ${it}" } } ?: "—")
                SpecRow("文件大小", formatFileSize(data.sizeBytes))
                SpecRow("格式", data.mimeType ?: "—")
                SpecSection("镜头与曝光")
                SpecRow("相机品牌", data.make ?: "—")
                SpecRow("相机型号", data.model ?: "—")
                SpecRow("镜头", data.lens ?: "—")
                SpecRow("焦距", data.focalLength ?: "—")
                SpecRow("光圈", data.aperture ?: "—")
                SpecRow("快门", data.shutter ?: "—")
                SpecRow("ISO", data.iso ?: "—")
                SpecRow("曝光补偿", data.exposureCompensation ?: "—")
                SpecSection("拍摄设置")
                SpecRow("闪光灯", data.flash ?: "—")
                SpecRow("白平衡", data.whiteBalance ?: "—")
                SpecRow("测光", data.metering ?: "—")
                SpecRow("场景", data.scene ?: "—")
                SpecSection("位置")
                SpecRow(
                    "纬度",
                    data.latitude?.let { "${formatDms(it, "N", "S")}\n${"%.6f".format(Locale.getDefault(), it)}°" } ?: "—"
                )
                SpecRow(
                    "经度",
                    data.longitude?.let { "${formatDms(it, "E", "W")}\n${"%.6f".format(Locale.getDefault(), it)}°" } ?: "—"
                )
                SpecRow("海拔", data.altitude?.let { "%.1f m".format(Locale.getDefault(), it) } ?: "—")
            }
        }
    }
}

@Composable
private fun SpecSection(title: String) {
    Text(
        text = title,
        color = FanhuaAccent,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
        modifier = Modifier.padding(top = 14.dp, bottom = 3.dp)
    )
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.43f),
            fontSize = 12.sp,
            modifier = Modifier.width(92.dp)
        )
        Text(
            text = value,
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
    }
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.08f)))
}
