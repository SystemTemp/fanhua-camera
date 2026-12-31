package com.fanhua.camera.ui.camera

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanhua.camera.R
import com.fanhua.camera.camera.core.CameraController
import com.fanhua.camera.camera.core.CameraUiState
import com.fanhua.camera.camera.core.CaptureMode
import com.fanhua.camera.camera.core.OutputSpec
import com.fanhua.camera.camera.filters.FilterGroup
import com.fanhua.camera.camera.filters.FilterPreset
import com.fanhua.camera.media.MediaRepository
import com.fanhua.camera.ui.camera.filter.FilterIconBar
import com.fanhua.camera.ui.camera.filter.FilterIconography
import com.fanhua.camera.ui.common.FanhuaIcons
import com.fanhua.camera.ui.common.GlassIconButton
import com.fanhua.camera.ui.liquid.LocalGlassBackdrop
import com.fanhua.camera.ui.liquid.liquidGlass
import com.fanhua.camera.ui.liquid.liquidSurface
import com.fanhua.camera.ui.theme.FanhuaAccent
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

private val ShutterRed = Color(0xFFE20612)
private val DockBg = Color(0xFF000000)

/**
 * 底部控制台（参考小米 / iPhone 相机分层，全部位于取景框外，不遮挡取景画面）。
 * 点击滤镜入口时，图标滤镜抽屉覆盖底部控制台弹出，取景框尺寸与画面保持不变。
 */
@Composable
fun BottomControls(
    controller: CameraController,
    state: CameraUiState,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier,
    deviceAngle: Int = 0,
    onOpenSettings: (() -> Unit)? = null
) {
    var filterDrawerOpen by rememberSaveable { mutableStateOf(false) }
    var filterGroupName by rememberSaveable { mutableStateOf(state.preset.group.name) }
    val filterGroup = remember(filterGroupName) {
        FilterGroup.entries.firstOrNull { it.name == filterGroupName } ?: state.preset.group
    }
    val drawerShape = remember { ContinuousRoundedRectangle(28.dp) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF07080A))
            .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            QuickRibbon(
                state = state,
                controller = controller,
                onOpenFilters = {
                    filterGroupName = state.preset.group.name
                    filterDrawerOpen = true
                },
                onOpenSettings = onOpenSettings
            )

            AnimatedVisibility(visible = state.mode == CaptureMode.PRO) {
                ProPanel(controller = controller, state = state)
            }
            AnimatedVisibility(visible = state.mode == CaptureMode.VIDEO && state.availableSpecs.isNotEmpty()) {
                VideoSpecBar(
                    specs = state.availableSpecs,
                    selected = state.selectedSpec,
                    onSelect = controller::selectSpec
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LensPills(state = state, onSelect = controller::setLens, modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(8.dp))
                CurrentFilterChip(
                    preset = state.preset,
                    active = filterDrawerOpen,
                    onClick = {
                        filterGroupName = state.preset.group.name
                        filterDrawerOpen = !filterDrawerOpen
                    }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            ModeSelector(
                state = state,
                onSelect = {
                    filterDrawerOpen = false
                    controller.setMode(it)
                }
            )
            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    GalleryButton(
                        captureCount = state.captureCount,
                        lastCaptureUri = state.lastCaptureUri,
                        size = 50.dp,
                        onClick = {
                            filterDrawerOpen = false
                            onOpenGallery()
                        }
                    )
                }
                ShutterButton(state = state, controller = controller)
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    CircleGlassAction(
                        icon = FanhuaIcons.SwitchCamera,
                        contentDescription = stringResource(R.string.flip_camera),
                        onClick = {
                            filterDrawerOpen = false
                            controller.switchCamera()
                        },
                        active = state.frontCamera
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = filterDrawerOpen,
            enter = expandVertically(animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)) + fadeIn(tween(160)),
            exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(140))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        backdrop = LocalGlassBackdrop.current ?: rememberGlassFallback(),
                        shape = drawerShape,
                        tint = Color(0xAA111114),
                        borderColor = Color.White.copy(alpha = 0.14f),
                        panelStyle = true
                    )
                    .padding(bottom = 10.dp, top = 8.dp)
            ) {
                // 当前选中滤镜的方形预览图 + 实时名称，右侧提供明确的收起入口
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, FanhuaAccent.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val headerThumb = com.fanhua.camera.ui.camera.filter.rememberFilterThumbnail(state.preset)
                        val headerShape = remember { ContinuousRoundedRectangle(10.dp) }
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(headerShape)
                                .background(Color(0xFF1E1F24)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (headerThumb != null) {
                                Image(
                                    bitmap = headerThumb,
                                    contentDescription = stringResource(state.preset.labelRes),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(46.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(state.preset.labelRes),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        Text(
                            text = stringResource(filterGroup.labelRes),
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable { filterDrawerOpen = false }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.composition_close),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterGroup.entries.forEach { group ->
                        val selected = group == filterGroup
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) FanhuaAccent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f))
                                .then(if (selected) Modifier.border(1.dp, FanhuaAccent.copy(alpha = 0.55f), CircleShape) else Modifier)
                                .clickable { filterGroupName = group.name }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = stringResource(group.labelRes),
                                color = if (selected) FanhuaAccent else Color.White.copy(alpha = 0.75f),
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    }
                }
                FilterIconBar(
                    state = state,
                    onSelect = { preset ->
                        controller.setPreset(preset)
                        filterGroupName = preset.group.name
                    },
                    backdrop = null,
                    group = filterGroup
                )
                Row(modifier = Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.Center) {
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(14.dp)
                            .clickable { filterDrawerOpen = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.25f))
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickRibbon(
    state: CameraUiState,
    controller: CameraController,
    onOpenFilters: () -> Unit,
    onOpenSettings: (() -> Unit)?
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RibbonChip(icon = FilterIconography.icon(state.preset), label = stringResource(state.preset.labelRes), active = state.preset != FilterPreset.ORIGINAL, onClick = onOpenFilters)
        RibbonChip(
            icon = FanhuaIcons.Sparkle,
            label = stringResource(R.string.settings_autocomposition),
            active = state.autoCompositionEnabled || state.compositionGuideId != null,
            onClick = { controller.applyAutoComposition() },
            onLongClick = { controller.setCompositionPickerVisible(!state.compositionPickerVisible) }
        )
        RibbonChip(
            icon = FanhuaIcons.Timer,
            label = if (state.timerSeconds > 0) "${state.timerSeconds}s" else stringResource(R.string.timer_off),
            active = state.timerSeconds > 0,
            onClick = {
                val next = when (state.timerSeconds) { 0 -> 3; 3 -> 5; 5 -> 10; else -> 0 }
                controller.setTimerSeconds(next)
            }
        )
        if (state.mode == CaptureMode.PHOTO) {
            RibbonChip(icon = FanhuaIcons.LivePhoto, label = stringResource(R.string.live_photo), active = state.livePhotoEnabled, onClick = { controller.setLivePhotoEnabled(!state.livePhotoEnabled) })
        }
        RibbonChip(
            icon = FanhuaIcons.Composition,
            label = stringResource(R.string.composition_entry),
            active = state.compositionPickerVisible,
            onClick = { controller.setCompositionPickerVisible(!state.compositionPickerVisible) }
        )
        if (onOpenSettings != null) {
            RibbonChip(icon = FanhuaIcons.Settings, label = stringResource(R.string.action_settings), active = false, onClick = onOpenSettings)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RibbonChip(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) FanhuaAccent.copy(alpha = 0.16f) else Color(0xFF18191D))
            .then(if (active) Modifier.border(0.8.dp, FanhuaAccent.copy(alpha = 0.45f), CircleShape) else Modifier)
            .then(if (onLongClick != null) Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick) else Modifier.clickable(onClick = onClick))
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = if (active) FanhuaAccent else Color.White.copy(alpha = 0.78f), modifier = Modifier.size(14.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(text = label, color = if (active) FanhuaAccent else Color.White.copy(alpha = 0.86f), fontSize = 11.sp, maxLines = 1)
    }
}
@Composable
private fun LensPills(state: CameraUiState, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    if (state.lensOptions.isEmpty()) return
    Row(modifier = modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        state.lensOptions.forEach { lens ->
            val selected = lens.id == state.activeLensId
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (selected) Color(0xFF2B2A23) else Color.Transparent)
                    .then(if (selected) Modifier.border(1.dp, FanhuaAccent.copy(alpha = 0.65f), CircleShape) else Modifier)
                    .clickable { onSelect(lens.id) }
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = lens.label, color = if (selected) FanhuaAccent else Color.White.copy(alpha = 0.78f), fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun CurrentFilterChip(preset: FilterPreset, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) FanhuaAccent.copy(alpha = 0.18f) else Color(0xFF18191D))
            .border(0.8.dp, if (active) FanhuaAccent.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.12f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = FilterIconography.icon(preset), contentDescription = null, tint = FanhuaAccent, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(text = stringResource(preset.labelRes), color = Color.White, fontSize = 11.sp, maxLines = 1)
        Spacer(modifier = Modifier.width(2.dp))
        Icon(imageVector = if (active) FanhuaIcons.ArrowDown else FanhuaIcons.ArrowUp, contentDescription = null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(12.dp))
    }
}

@Composable
private fun ModeSelector(state: CameraUiState, onSelect: (CaptureMode) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        CaptureMode.entries.forEach { mode ->
            val selected = state.mode == mode
            val color by animateColorAsState(targetValue = if (selected) FanhuaAccent else Color.White.copy(alpha = 0.62f), animationSpec = tween(180), label = "modeColor")
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelect(mode) }.padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(text = stringResource(mode.labelRes), color = color, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal, maxLines = 1)
                Spacer(modifier = Modifier.height(4.dp))
                Box(modifier = Modifier.size(if (selected) 4.dp else 0.dp).clip(CircleShape).background(if (selected) FanhuaAccent else Color.Transparent))
            }
        }
    }
}

@Composable
private fun CircleGlassAction(icon: ImageVector, contentDescription: String, onClick: () -> Unit, active: Boolean = false, size: Dp = 50.dp) {
    GlassIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        active = active,
        buttonSize = size,
        iconSize = 22.dp
    )
}

@Composable
private fun rememberGlassFallback() = androidx.compose.runtime.remember {
    com.fanhua.camera.ui.liquid.AmbientGlassBackdrop()
}

@Composable
private fun ShutterButton(state: CameraUiState, controller: CameraController) {
    val haptic = LocalHapticFeedback.current
    var holding by remember { mutableStateOf(false) }
    val showRecord = state.mode == CaptureMode.VIDEO || state.recording || holding
    Crossfade(targetState = showRecord, animationSpec = tween(220), label = "shutterMode") { isRecord ->
        if (isRecord) {
            RecordButton(
                recording = state.recording,
                paused = state.recordingPaused,
                durationMs = state.recordingDurationMs,
                onTap = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (state.recording) controller.stopRecording() else controller.startRecording()
                },
                onPauseToggle = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (state.recordingPaused) controller.resumeRecording() else controller.pauseRecording()
                }
            )
        } else {
            PhotoShutter(
                onTap = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); controller.takePhoto() },
                onHoldStart = { holding = true; haptic.performHapticFeedback(HapticFeedbackType.LongPress); controller.startRecording() },
                onHoldEnd = { holding = false; controller.stopRecording() }
            )
        }
    }
}

@Composable
private fun PhotoShutter(onTap: () -> Unit, onHoldStart: () -> Unit, onHoldEnd: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (pressed) 0.91f else 1f, animationSpec = spring(dampingRatio = 0.5f, stiffness = 620f), label = "photoShutterScale")
    Box(
        modifier = Modifier.size(78.dp).pointerInput(Unit) {
            detectTapGestures(onPress = { pressed = true; tryAwaitRelease(); pressed = false; onTap() })
        },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .border(2.dp, Color.White, CircleShape)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.size(62.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
private fun RecordButton(recording: Boolean, paused: Boolean, durationMs: Long, onTap: () -> Unit, onPauseToggle: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val corner by animateDpAsState(targetValue = if (recording) 14.dp else 8.dp, animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f), label = "recordCorner")
    val innerSize by animateDpAsState(targetValue = if (recording) 30.dp else 50.dp, animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f), label = "recordSize")
    Row(verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(visible = recording) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(34.dp).liquidSurface(CircleShape, tint = Color(0xFF24252A)).clip(CircleShape).clickable(onClick = onPauseToggle),
                    contentAlignment = Alignment.Center
                ) { Icon(imageVector = if (paused) FanhuaIcons.Play else FanhuaIcons.Pause, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp)) }
                Spacer(modifier = Modifier.width(10.dp))
            }
        }
        Box(
            modifier = Modifier.size(76.dp).clip(CircleShape).border(2.5.dp, Color.White, CircleShape).clickable(interactionSource = interaction, indication = null, onClick = onTap),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.size(innerSize).clip(RoundedCornerShape(corner)).background(ShutterRed))
        }
        AnimatedVisibility(visible = recording) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(10.dp))
                Text(text = formatDuration(durationMs), color = ShutterRed, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun VideoSpecBar(specs: List<OutputSpec>, selected: OutputSpec?, onSelect: (OutputSpec) -> Unit) {
    LazyRow(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
        items(specs, key = { "${it.width}x${it.height}@${it.fps}" }) { spec ->
            SpecChip(label = shortLabel(spec), selected = selected == spec, onClick = { onSelect(spec) })
        }
    }
}

@Composable
private fun SpecChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(modifier = Modifier.clip(CircleShape).background(if (selected) FanhuaAccent.copy(alpha = 0.2f) else Color(0xFF18191D)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(text = label, color = if (selected) FanhuaAccent else Color.White.copy(alpha = 0.8f), fontSize = 11.sp, maxLines = 1)
    }
}

private fun shortLabel(spec: OutputSpec): String {
    val res = when { spec.height >= 2160 -> "4K"; spec.height >= 1080 -> "1080P"; else -> "720P" }
    return "$res ${spec.fps}fps"
}

@Composable
private fun ProPanel(controller: CameraController, state: CameraUiState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .liquidSurface(shape = ContinuousRoundedRectangle(22.dp), tint = Color(0xFF16171B), borderColor = Color.White.copy(alpha = 0.10f))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.pro_exposure), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, modifier = Modifier.width(56.dp))
            if (state.exposure.available) {
                Slider(
                    value = state.exposure.index.toFloat(),
                    onValueChange = { controller.setExposureCompensation(it.toInt()) },
                    valueRange = state.exposure.minIndex.toFloat()..state.exposure.maxIndex.toFloat(),
                    steps = (state.exposure.maxIndex - state.exposure.minIndex - 1).coerceAtLeast(0),
                    colors = SliderDefaults.colors(thumbColor = FanhuaAccent, activeTrackColor = FanhuaAccent, inactiveTrackColor = Color.White.copy(alpha = 0.2f)),
                    modifier = Modifier.weight(1f)
                )
                Text(formatEv(state.exposure.ev), color = FanhuaAccent, fontSize = 11.sp, modifier = Modifier.width(40.dp))
            } else {
                Text(stringResource(R.string.value_unsupported), color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.pro_manual_focus), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, modifier = Modifier.width(56.dp))
            Slider(
                value = state.manualFocusPosition,
                onValueChange = controller::setManualFocus,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = if (state.manualFocusActive) FanhuaAccent else Color.White, activeTrackColor = FanhuaAccent, inactiveTrackColor = Color.White.copy(alpha = 0.2f)),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.pro_focus_auto),
                color = if (state.manualFocusActive) FanhuaAccent else Color.White.copy(alpha = 0.7f),
                fontSize = 11.sp,
                modifier = Modifier.clip(CircleShape).background(if (state.manualFocusActive) FanhuaAccent.copy(alpha = 0.16f) else Color(0xFF24252A)).clickable { controller.resetManualFocus() }.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun GalleryButton(captureCount: Int, lastCaptureUri: String?, size: Dp, onClick: () -> Unit) {
    val context = LocalContext.current
    val repository = remember(context) { MediaRepository(context) }
    val thumbnail by produceState<ImageBitmap?>(initialValue = null, key1 = captureCount, key2 = lastCaptureUri) {
        value = withContext(Dispatchers.IO) {
            val uri = lastCaptureUri?.let { Uri.parse(it) } ?: repository.latestPhoto()
            if (uri != null) runCatching { repository.loadThumbnail(uri, isVideo = false, sizePx = 200)?.asImageBitmap() }.getOrNull() else null
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(targetValue = if (pressed) 0.92f else 1f, animationSpec = spring(dampingRatio = 0.6f, stiffness = 700f), label = "galleryScale")
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .border(1.5.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(3.dp)
            .clip(CircleShape)
            .background(Color(0xFF1A1B1F)),
        contentAlignment = Alignment.Center
    ) {
        val image = thumbnail
        if (image != null) {
            Image(bitmap = image, contentDescription = stringResource(R.string.gallery_title), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(size))
        } else {
            Icon(imageVector = FanhuaIcons.Gallery, contentDescription = stringResource(R.string.gallery_title), tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

private fun formatEv(ev: Float): String = if (abs(ev) < 0.01f) "±0" else String.format(Locale.US, "%+.1f", ev)
private fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1000
    return String.format(Locale.US, "%02d:%02d", totalSeconds / 60, totalSeconds % 60)
}
