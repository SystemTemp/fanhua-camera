package com.fanhua.camera.ui.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fanhua.camera.R
import com.fanhua.camera.camera.core.CameraController
import com.fanhua.camera.camera.core.PhotoAspect
import com.fanhua.camera.media.MediaEntry
import com.fanhua.camera.media.MediaRepository
import com.fanhua.camera.media.PhotoProcessor
import com.fanhua.camera.ui.common.FanhuaIcons
import com.fanhua.camera.ui.common.HyperConfirmDialog
import com.fanhua.camera.ui.liquid.LiquidGlassIconButton
import com.fanhua.camera.ui.liquid.LocalGlassBackdrop
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.fanhua.camera.ui.liquid.liquidGlass
import com.fanhua.camera.ui.liquid.rememberAmbientGlassBackdrop
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToLong

private const val PAGE_SIZE = 60
private val ViewerBlack = Color(0xFF050507)

private enum class MediaFilter(val label: String) {
    ALL("全部"), PHOTOS("照片"), VIDEOS("视频")
}

/** Public entry point used by the camera screen. */
@Composable
fun GallerySheet(
    visible: Boolean,
    controller: CameraController,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { MediaRepository(context) }
    val photoProcessor = remember(context) { PhotoProcessor(context) }

    var entries by remember { mutableStateOf<List<MediaEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var loadedOnce by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(MediaFilter.ALL) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var processing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    suspend fun loadPage(reset: Boolean) {
        if (loading || (!reset && !hasMore)) return
        loading = true
        try {
            val offset = if (reset) 0 else entries.size
            val page = withContext(Dispatchers.IO) { repository.recent(PAGE_SIZE, offset) }
            entries = if (reset) page else entries + page
            hasMore = page.size >= PAGE_SIZE
            loadedOnce = true
        } catch (_: Exception) {
            loadedOnce = true
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) { loadPage(reset = true) }

    val filteredEntries = remember(entries, filter) {
        when (filter) {
            MediaFilter.ALL -> entries
            MediaFilter.PHOTOS -> entries.filter { !it.isVideo }
            MediaFilter.VIDEOS -> entries.filter { it.isVideo }
        }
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
                .background(ViewerBlack)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.gallery_title),
                            color = Color.White,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${filteredEntries.size} 项",
                            color = Color.White.copy(alpha = 0.48f),
                            fontSize = 12.sp
                        )
                    }
                    LiquidGlassIconButton(
                        icon = FanhuaIcons.Close,
                        contentDescription = stringResource(R.string.action_close),
                        onClick = onDismiss,
                        backdrop = backdrop,
                        buttonSize = 42.dp,
                        iconSize = 19.dp
                    )
                }

                Row(
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .liquidGlass(
                            backdrop = backdrop,
                            shape = ContinuousRoundedRectangle(22.dp),
                            tint = Color(0xFF18181C).copy(alpha = 0.5f)
                        )
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MediaFilter.entries.forEach { item ->
                        val selected = filter == item
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(ContinuousRoundedRectangle(18.dp))
                                .background(if (selected) FanhuaAccent else Color.Transparent)
                                .then(
                                    if (selected) Modifier.border(
                                        0.7.dp,
                                        FanhuaAccent.copy(alpha = 0.5f),
                                        ContinuousRoundedRectangle(18.dp)
                                    ) else Modifier
                                )
                                .clickable { filter = item; selectedIndex = null }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = item.label,
                                color = if (selected) Color(0xFF141416) else Color.White.copy(alpha = 0.52f),
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }

                when {
                    filteredEntries.isEmpty() && loadedOnce && !loading -> GalleryEmptyState()
                    filteredEntries.isEmpty() -> GalleryLoading(Modifier.fillMaxSize())
                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 28.dp)
                    ) {
                        itemsIndexed(
                            items = filteredEntries,
                            key = { _, entry -> entry.uri.toString() }
                        ) { index, entry ->
                            GalleryCell(
                                entry = entry,
                                repository = repository,
                                onClick = { selectedIndex = index }
                            )
                        }
                        if (hasMore && entries.isNotEmpty()) {
                            item(
                                key = "load_more_sentinel",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                LaunchedEffect(entries.size, filter) { loadPage(reset = false) }
                                GalleryLoading(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(72.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val current = selectedIndex?.let(filteredEntries::getOrNull)
    if (current != null) {
        PhotoDetailSheet(
            entries = filteredEntries,
            initialIndex = selectedIndex ?: 0,
            processing = processing,
            repository = repository,
            onDismiss = { selectedIndex = null },
            onIndexChange = {
                selectedIndex = it
                processing = false
            },
            onDelete = { confirmDelete = true },
            onShare = {
                try {
                    context.startActivity(
                        android.content.Intent.createChooser(
                            repository.shareIntent(current.uri, current.isVideo),
                            context.getString(R.string.gallery_share)
                        )
                    )
                } catch (_: Exception) {
                    Toast.makeText(context, R.string.processing_failed, Toast.LENGTH_SHORT).show()
                }
            },
            onReprocess = {
                if (current.isVideo || processing) return@PhotoDetailSheet
                processing = true
                scope.launch {
                    val state = controller.state.value
                    val newUri = withContext(Dispatchers.IO) {
                        val file = File(
                            context.cacheDir,
                            "fanhua_reprocess_${System.currentTimeMillis()}.jpg"
                        )
                        try {
                            context.contentResolver.openInputStream(current.uri)?.use { input ->
                                file.outputStream().use { output -> input.copyTo(output) }
                            } ?: return@withContext null
                            photoProcessor.process(
                                source = file,
                                preset = state.preset,
                                intensity = state.filterIntensity,
                                upscale = state.superResEnabled,
                                aspect = PhotoAspect.FULL,
                                mirror = false,
                                watermarkMode = state.watermarkMode,
                                applyWatermark = false
                            )
                        } catch (_: Exception) {
                            null
                        } finally {
                            file.delete()
                        }
                    }
                    processing = false
                    Toast.makeText(
                        context,
                        if (newUri != null) R.string.reprocess_done else R.string.message_error_save,
                        Toast.LENGTH_SHORT
                    ).show()
                    if (newUri != null) {
                        selectedIndex = null
                        loadPage(reset = true)
                    }
                }
            },
            onOpenSystem = {
                try {
                    context.startActivity(repository.openIntent(current.uri, current.isVideo))
                } catch (_: Exception) {
                    Toast.makeText(context, R.string.processing_failed, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (confirmDelete && current != null) {
        HyperConfirmDialog(
            title = stringResource(R.string.confirm_delete_title),
            message = stringResource(R.string.confirm_delete_message),
            confirmText = stringResource(R.string.action_confirm),
            dismissText = stringResource(R.string.action_cancel),
            destructive = true,
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    val deleted = withContext(Dispatchers.IO) { repository.delete(current.uri) }
                    if (!deleted) {
                        Toast.makeText(context, R.string.processing_failed, Toast.LENGTH_SHORT).show()
                    }
                    selectedIndex = null
                    loadPage(reset = true)
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun GalleryEmptyState() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = FanhuaIcons.Gallery,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.25f),
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.gallery_empty),
            color = Color.White.copy(alpha = 0.48f),
            fontSize = 14.sp
        )
    }
}

@Composable
private fun GalleryLoading(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(24.dp)) {
            drawArc(
                color = Color.White.copy(alpha = 0.12f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawArc(
                color = FanhuaAccent,
                startAngle = -80f,
                sweepAngle = 95f,
                useCenter = false,
                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
private fun GalleryCell(
    entry: MediaEntry,
    repository: MediaRepository,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 650f),
        label = "galleryCellPress"
    )
    val shape = ContinuousRoundedRectangle(7.dp)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(Color(0xFF141417))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    ) {
        MediaThumbnail(
            entry = entry,
            repository = repository,
            target = 360,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (entry.isVideo) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = FanhuaIcons.Play,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.weight(1f))
                if (entry.durationMs > 0) {
                    Text(
                        text = formatDuration(entry.durationMs),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
internal fun MediaThumbnail(
    entry: MediaEntry,
    repository: MediaRepository,
    target: Int,
    contentScale: ContentScale,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, entry.uri, target) {
        value = withContext(Dispatchers.IO) {
            val decoded = if (entry.isVideo) {
                repository.loadThumbnail(entry.uri, true, target)
            } else {
                decodeSampled(context, entry.uri, target)
            }
            decoded?.asImageBitmap()
        }
    }
    bitmap?.let {
        Image(
            bitmap = it,
            contentDescription = entry.displayName,
            contentScale = contentScale,
            modifier = modifier
        )
    } ?: Box(modifier = modifier.background(Color(0xFF111114)), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = if (entry.isVideo) FanhuaIcons.Play else FanhuaIcons.Gallery,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.25f),
            modifier = Modifier.size(30.dp)
        )
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000.0).roundToLong().coerceAtLeast(0L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}

/** Bounds decoding avoids loading full-resolution camera files into the grid or viewer. */
private fun decodeSampled(context: Context, uri: Uri, target: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > target || bounds.outHeight / sample > target) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    }
}
