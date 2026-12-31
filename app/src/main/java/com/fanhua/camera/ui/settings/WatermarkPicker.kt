package com.fanhua.camera.ui.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanhua.camera.R
import com.fanhua.camera.media.watermark.RenderMode
import com.fanhua.camera.media.watermark.WatermarkGroup
import com.fanhua.camera.media.watermark.WatermarkItem
import com.fanhua.camera.media.watermark.WatermarkRegistry
import com.fanhua.camera.media.watermark.WatermarkRenderer
import com.fanhua.camera.ui.common.FanhuaIcons
import com.fanhua.camera.ui.common.HyperSheet
import com.fanhua.camera.ui.common.SheetHeader
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 水印选择器（液态玻璃双列缩略预览网格）。
 *
 * 列出全部水印，按分类分组折叠/展开，实时在合成示例照片上渲染预览。
 * 选中的 id 存进 [WatermarkRegistry]，拍照时由 WatermarkRenderer 使用。
 */
@Composable
fun WatermarkPicker(
    visible: Boolean,
    onDismiss: () -> Unit,
    onChanged: () -> Unit = {}
) {
    if (!visible) return
    val context = LocalContext.current
    val groups by produceState(initialValue = emptyList<WatermarkGroup>()) {
        value = withContext(Dispatchers.IO) { WatermarkRegistry.catalog(context) }
    }
    var selectedId by remember { mutableStateOf(WatermarkRegistry.currentId(context)) }
    var expandedGroups by remember { mutableStateOf<Set<String>>(emptySet()) }
    var initializedExpansion by remember { mutableStateOf(false) }
    val thumbCache = remember { mutableStateMapOf<String, ImageBitmap>() }
    val scope = rememberCoroutineScope()
    val renderMutex = remember { Mutex() }
    val samplePhoto = remember { createWatermarkSamplePhoto() }
    val previewScope = rememberCoroutineScope()

    androidx.compose.runtime.LaunchedEffect(groups) {
        if (!initializedExpansion && groups.isNotEmpty()) {
            val selectedGroup = groups.firstOrNull { g -> g.items.any { it.id == selectedId } }
            expandedGroups = setOf((selectedGroup ?: groups.first()).key)
            initializedExpansion = true
        }
    }

    HyperSheet(onDismiss = onDismiss) {
        SheetHeader(
            title = stringResource(R.string.watermark_picker_title),
            icon = FanhuaIcons.Sparkle,
            onDismiss = onDismiss
        )
        Text(
            text = if (groups.isEmpty()) "正在加载水印样式…"
            else stringResource(R.string.watermark_picker_desc, groups.sumOf { it.items.size }),
            color = Color.White.copy(alpha = 0.62f),
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 2.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(min = 220.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            for (group in groups) {
                val expanded = expandedGroups.contains(group.key)
                val hasSelected = group.items.any { it.id == selectedId }
                item(key = "hdr_${group.key}", span = { GridItemSpan(maxLineSpan) }) {
                    GroupHeaderPill(
                        group = group,
                        expanded = expanded,
                        hasSelected = hasSelected,
                        onClick = {
                            expandedGroups =
                                if (expanded) expandedGroups - group.key else expandedGroups + group.key
                            if (!expanded) {
                                preloadThumbnails(
                                    scope = previewScope,
                                    context = context,
                                    items = group.items,
                                    samplePhoto = samplePhoto,
                                    renderMutex = renderMutex,
                                    cache = thumbCache
                                )
                            }
                        }
                    )
                }
                if (expanded) {
                    items(items = group.items, key = { it.id }, span = { GridItemSpan(1) }) { item ->
                        val image = thumbCache[item.id]
                        androidx.compose.runtime.LaunchedEffect(item.id, expanded) {
                            if (image == null) {
                                val bmp = withContext(Dispatchers.Default) {
                                    renderSinglePreview(context, item.id, samplePhoto, renderMutex)
                                }
                                if (bmp != null) thumbCache[item.id] = bmp
                            }
                        }
                        WatermarkPreviewCard(
                            item = item,
                            image = image,
                            selected = item.id == selectedId,
                            onClick = {
                                selectedId = item.id
                                WatermarkRegistry.select(context, item.id)
                                onChanged()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupHeaderPill(
    group: WatermarkGroup,
    expanded: Boolean,
    hasSelected: Boolean,
    onClick: () -> Unit
) {
    val shape = remember { ContinuousRoundedRectangle(18.dp) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (expanded) FanhuaAccent.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.05f))
            .border(0.8.dp, if (expanded) FanhuaAccent.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.10f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = group.displayName,
            color = if (expanded) FanhuaAccent else Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (hasSelected) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(FanhuaAccent)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(text = "${group.items.size}", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = if (expanded) FanhuaIcons.ArrowUp else FanhuaIcons.ArrowDown,
            contentDescription = null,
            tint = if (expanded) FanhuaAccent else Color.White.copy(alpha = 0.62f),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun WatermarkPreviewCard(
    item: WatermarkItem,
    image: ImageBitmap?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = remember { ContinuousRoundedRectangle(20.dp) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) FanhuaAccent.copy(alpha = 0.10f) else Color(0xFF141418).copy(alpha = 0.92f))
            .border(
                width = if (selected) 1.6.dp else 0.8.dp,
                color = if (selected) FanhuaAccent else Color.White.copy(alpha = 0.10f),
                shape = shape
            )
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.32f)
                .background(Color(0xFF0B0B0E)),
            contentAlignment = Alignment.Center
        ) {
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(104.dp).padding(4.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, FanhuaAccent.copy(alpha = 0.45f), CircleShape)
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(FanhuaAccent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = FanhuaIcons.Check,
                        contentDescription = null,
                        tint = Color(0xFF141416),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                text = item.displayName,
                color = if (selected) FanhuaAccent else Color(0xFFF5F5F5),
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(modeAccent(item.renderMode).copy(alpha = 0.16f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = modeLabel(item.renderMode),
                    color = modeAccent(item.renderMode),
                    fontSize = 10.sp
                )
            }
        }
    }
}

private fun preloadThumbnails(
    scope: CoroutineScope,
    context: android.content.Context,
    items: List<WatermarkItem>,
    samplePhoto: Bitmap,
    renderMutex: Mutex,
    cache: androidx.compose.runtime.snapshots.SnapshotStateMap<String, ImageBitmap>
) {
    scope.launch {
        coroutineScope {
            val deferred = items.filter { !cache.containsKey(it.id) }.map { item ->
                async {
                    val bmp = renderSinglePreview(context, item.id, samplePhoto, renderMutex)
                    item.id to bmp
                }
            }
            deferred.forEach { def ->
                val (id, bmp) = def.await()
                if (bmp != null) withContext(Dispatchers.Main) { cache[id] = bmp }
            }
        }
    }
}

private suspend fun renderSinglePreview(
    context: android.content.Context,
    id: String,
    samplePhoto: Bitmap,
    mutex: Mutex
): ImageBitmap? = mutex.withLock {
    withContext(Dispatchers.IO) {
        runCatching {
            val spec = WatermarkRegistry.repository(context).spec(id) ?: return@runCatching null
            val renderer = WatermarkRenderer(context)
            val data = WatermarkRenderer.RenderData(
                deviceModel = "Xiaomi 15 Ultra",
                appVersion = "1.0",
                timeMillis = 1740000000000L,
                focalLength = "23mm",
                aperture = "f/1.6",
                shutterSpeed = "1/250s",
                iso = "ISO 100",
                location = null,
                filterName = null,
                themeName = "white"
            )
            val out = renderer.apply(samplePhoto, spec, data)
            val copy = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(copy)
            canvas.drawBitmap(out, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
            if (out !== samplePhoto) out.recycle()
            copy.asImageBitmap()
        }.getOrNull()
    }
}

private fun createWatermarkSamplePhoto(): Bitmap {
    val w = 480
    val h = 320
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(
        0f, 0f, w.toFloat() * 0.4f, h.toFloat(),
        intArrayOf(0xFF2E4756.toInt(), 0xFFD9A566.toInt(), 0xFFF2C94C.toInt()),
        floatArrayOf(0f, 0.62f, 1f),
        Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
    paint.shader = null
    paint.color = 0x88FFF4D6.toInt()
    canvas.drawCircle(w * 0.72f, h * 0.38f, 28f, paint)
    paint.color = 0xFF364653.toInt()
    drawMountain(canvas, paint, w, h, 0.62f, 0.08f, 0.28f, 0.78f)
    paint.color = 0xFF232D35.toInt()
    drawMountain(canvas, paint, w, h, 0.72f, 0.55f, 0.85f, 0.35f)
    paint.color = 0xFF141A20.toInt()
    canvas.drawRect(0f, h * 0.88f, w.toFloat(), h.toFloat(), paint)
    return bmp
}

private fun drawMountain(
    canvas: Canvas,
    paint: Paint,
    w: Int,
    h: Int,
    baseY: Float,
    p1x: Float,
    peakX: Float,
    p2x: Float
) {
    val path = android.graphics.Path()
    path.moveTo(0f, h.toFloat())
    path.lineTo(0f, h * baseY)
    path.lineTo(w * p1x, h * (baseY - 0.12f))
    path.lineTo(w * peakX, h * (baseY - 0.32f))
    path.lineTo(w * p2x, h * (baseY - 0.14f))
    path.lineTo(w.toFloat(), h * (baseY - 0.05f))
    path.lineTo(w.toFloat(), h.toFloat())
    path.close()
    canvas.drawPath(path, paint)
}

@Composable
private fun modeLabel(mode: RenderMode): String = when (mode) {
    RenderMode.FRAME -> stringResource(R.string.wm_mode_frame)
    RenderMode.SIDE -> stringResource(R.string.wm_mode_side)
    RenderMode.OVERLAY -> stringResource(R.string.wm_mode_overlay)
    RenderMode.BORDER -> stringResource(R.string.wm_mode_border)
    RenderMode.FILMSTRIP -> stringResource(R.string.wm_mode_filmstrip)
}

private fun modeAccent(mode: RenderMode): Color = when (mode) {
    RenderMode.FRAME -> FanhuaAccent
    RenderMode.SIDE -> Color(0xFFE3C878)
    RenderMode.OVERLAY -> Color(0xFFBFD4D6)
    RenderMode.BORDER -> Color(0xFFD7C7A6)
    RenderMode.FILMSTRIP -> Color(0xFFE8B39E)
}
