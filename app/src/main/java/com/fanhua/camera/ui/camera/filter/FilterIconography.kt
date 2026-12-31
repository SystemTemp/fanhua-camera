package com.fanhua.camera.ui.camera.filter

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fanhua.camera.camera.filters.FilterPreset
import com.fanhua.camera.ui.theme.FanhuaAccent

/** A deliberately small visual vocabulary; every LUT has a photographic metaphor. */
enum class FilterIconKind {
    ORIGINAL, DREAM, LEICA_BADGE, LEICA_CLASSIC, VIVID, CONTEMPORARY,
    ETERNAL, BRASS, TEAL, CCD, RANGE_FINDER, MONOCHROME, MONO_SOFT,
    SNOWFLAKE, SUN, PORTRAIT, NIGHT, CINEMA, RETRO, SPARKLE,
    CONTRAST, TEXTURE, BLACK_GOLD, RED, FRESH, CLEAR, WHITENING,
    NEUTRAL, GRAIN, TEAL_ORANGE, LOG, SDR, CUSTOM, PALETTE
}

/** Kept free of Compose and Android so mapping can be checked by a local unit test. */
internal object FilterIconMapping {
    fun iconKindForPreset(name: String, groupName: String): FilterIconKind = when (name) {
        "ORIGINAL" -> FilterIconKind.ORIGINAL
        "DREAM" -> FilterIconKind.DREAM
        "LEICA_IA", "LEICA_CLASSIC" -> FilterIconKind.LEICA_CLASSIC
        "LEICA_CHROME" -> FilterIconKind.VIVID
        "LEICA_CONTEMPORARY" -> FilterIconKind.CONTEMPORARY
        "LEICA_ETERNAL" -> FilterIconKind.ETERNAL
        "LEICA_BRASS" -> FilterIconKind.BRASS
        "LEICA_TEAL" -> FilterIconKind.TEAL
        "LEICA_M9" -> FilterIconKind.CCD
        "LEICA_M3" -> FilterIconKind.RANGE_FINDER
        "FILM_VIVID" -> FilterIconKind.VIVID
        "FILM_CLASSIC", "FUJI_CLASSIC" -> FilterIconKind.RETRO
        "FILM_NATURE" -> FilterIconKind.FRESH
        "FILM_NEUTRAL" -> FilterIconKind.NEUTRAL
        "FILM_FRESH" -> FilterIconKind.FRESH
        "FILM_CLEAR" -> FilterIconKind.CLEAR
        "FILM_WHITENING" -> FilterIconKind.WHITENING
        "FILM_COLD_WHITE" -> FilterIconKind.SNOWFLAKE
        "FILM_BLACKGOLD" -> FilterIconKind.BLACK_GOLD
        "FILM_RED" -> FilterIconKind.RED
        "FILM_TEAL_BLUE" -> FilterIconKind.TEAL
        "FILM_HIGH_CONTRAST" -> FilterIconKind.CONTRAST
        "FILM_TEXTURE" -> FilterIconKind.TEXTURE
        "FILM_BW" -> FilterIconKind.MONOCHROME
        "KODAK_PORTRA" -> FilterIconKind.PORTRAIT
        "FILM_GRAIN" -> FilterIconKind.GRAIN
        "TEAL_ORANGE" -> FilterIconKind.TEAL_ORANGE
        "CINEMATIC" -> FilterIconKind.CINEMA
        "APPLE_LOG" -> FilterIconKind.LOG
        "SDR" -> FilterIconKind.SDR
        "CUSTOM_LUT" -> FilterIconKind.CUSTOM
        else -> when {
            name == "TONE_0" -> FilterIconKind.ORIGINAL
            name == "TONE_1" -> FilterIconKind.LEICA_BADGE
            name == "TONE_2" -> FilterIconKind.VIVID
            name == "TONE_3" -> FilterIconKind.PORTRAIT
            name == "TONE_4" -> FilterIconKind.MONO_SOFT
            name == "TONE_5" -> FilterIconKind.SUN
            name == "TONE_6" -> FilterIconKind.SNOWFLAKE
            name == "TONE_7" -> FilterIconKind.CINEMA
            name == "TONE_8" -> FilterIconKind.RETRO
            name == "TONE_9" -> FilterIconKind.SPARKLE
            name == "TONE_10" -> FilterIconKind.CONTRAST
            name == "TONE_11" -> FilterIconKind.FRESH
            name == "TONE_12" -> FilterIconKind.TEAL
            name == "TONE_13" -> FilterIconKind.BRASS
            name == "TONE_14" -> FilterIconKind.MONOCHROME
            name == "TONE_15" -> FilterIconKind.NIGHT
            name == "TONE_16" -> FilterIconKind.CLEAR
            name == "TONE_17" -> FilterIconKind.ETERNAL
            name == "TONE_18" -> FilterIconKind.BLACK_GOLD
            name == "TONE_19" -> FilterIconKind.RED
            name == "TONE_20" -> FilterIconKind.NEUTRAL
            name == "TONE_21" -> FilterIconKind.CONTEMPORARY
            name == "TONE_22" -> FilterIconKind.GRAIN
            groupName == "LEICA" -> FilterIconKind.LEICA_BADGE
            groupName == "FILM" -> FilterIconKind.CINEMA
            groupName == "CUSTOM" -> FilterIconKind.CUSTOM
            else -> FilterIconKind.PALETTE
        }
    }
}

internal fun iconKindForPreset(name: String, groupName: String): FilterIconKind =
    FilterIconMapping.iconKindForPreset(name, groupName)

private fun filterVector(name: String, build: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(build).build()

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx + r, cy)
    arcToRelative(r, r, 0f, false, true, -2f * r, 0f)
    arcToRelative(r, r, 0f, false, true, 2f * r, 0f)
    close()
}

private fun ImageVector.Builder.outlined(data: String, width: Float = 1.8f) {
    path(
        stroke = SolidColor(Color.Black), strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
    ) { addPath(addPathNodes(data)) }
}

private fun ImageVector.Builder.filled(data: String, evenOdd: Boolean = false) {
    path(fill = SolidColor(Color.Black), pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero) {
        addPath(addPathNodes(data))
    }
}

private fun ImageVector.Builder.ring(cx: Float, cy: Float, r: Float, width: Float = 1.8f) {
    path(stroke = SolidColor(Color.Black), strokeLineWidth = width) { circle(cx, cy, r) }
}

private fun ImageVector.Builder.dot(cx: Float, cy: Float, r: Float) {
    path(fill = SolidColor(Color.Black)) { circle(cx, cy, r) }
}

/** All vectors are cached; no icon font or material-icons-extended dependency. */
object FilterIconography {
    private val icons: Map<FilterIconKind, ImageVector> = buildMap {
        put(FilterIconKind.ORIGINAL, filterVector("Original") {
            ring(12f, 12f, 8.4f); ring(12f, 12f, 3.4f)
            outlined("M12 1.8V5 M12 19V22.2 M1.8 12H5 M19 12H22.2")
        })
        put(FilterIconKind.DREAM, filterVector("Dream") {
            outlined("M4 18C2 15 4 11 7 11C7 6 12 4 15 7C20 6 22 11 20 14C22 18 18 20 15 19C11 22 6 20 4 18Z")
            outlined("M8 15C10 13 13 13 16 15")
        })
        put(FilterIconKind.LEICA_BADGE, filterVector("LeicaBadge") {
            ring(12f, 12f, 9f); ring(12f, 12f, 5.5f); dot(12f, 12f, 1.8f)
        })
        put(FilterIconKind.LEICA_CLASSIC, filterVector("LeicaClassic") {
            ring(12f, 12f, 9f); outlined("M12 3A9 9 0 0 0 12 21Z"); filled("M12 3A9 9 0 0 0 12 21Z"); dot(12f, 12f, 1.7f)
        })
        put(FilterIconKind.VIVID, filterVector("Vivid") {
            ring(12f, 12f, 8.5f); outlined("M12 3.5V20.5 M3.5 12H20.5"); filled("M12 3.5A8.5 8.5 0 0 1 20.5 12H12Z")
        })
        put(FilterIconKind.CONTEMPORARY, filterVector("Contemporary") {
            outlined("M12 2L21 7V17L12 22L3 17V7Z M3 7L12 12L21 7 M12 12V22")
        })
        put(FilterIconKind.ETERNAL, filterVector("Eternal") {
            outlined("M7.5 5C1 5 1 19 7.5 19C12 19 12 5 16.5 5C23 5 23 19 16.5 19C12 19 12 5 7.5 5Z")
        })
        put(FilterIconKind.BRASS, filterVector("Brass") {
            ring(12f, 12f, 8.5f); outlined("M12 5V8 M12 16V19 M5 12H8 M16 12H19 M7 7L9 9 M15 15L17 17 M17 7L15 9 M9 15L7 17"); dot(12f,12f,2f)
        })
        put(FilterIconKind.TEAL, filterVector("Teal") {
            outlined("M12 2C9 7 5 10 5 15A7 7 0 0 0 19 15C19 10 15 7 12 2Z M8 15C8 17 10 18 12 18")
        })
        put(FilterIconKind.CCD, filterVector("CCD") {
            outlined("M5 5H19V19H5Z M9 5V19 M15 5V19 M5 9H19 M5 15H19")
        })
        put(FilterIconKind.RANGE_FINDER, filterVector("RangeFinder") {
            outlined("M3 7H7L9 4H15L17 7H21V20H3Z M7 12H11 M15 12H19"); ring(13f,13f,3.2f)
        })
        put(FilterIconKind.MONOCHROME, filterVector("Monochrome") {
            ring(12f, 12f, 9f); filled("M12 3A9 9 0 0 0 12 21Z")
        })
        put(FilterIconKind.MONO_SOFT, filterVector("MonoSoft") {
            ring(9f,12f,6.5f); ring(15f,12f,6.5f)
        })
        put(FilterIconKind.SNOWFLAKE, filterVector("Snowflake") {
            outlined("M12 2V22 M3.34 7L20.66 17 M3.34 17L20.66 7 M9 4L12 7L15 4 M9 20L12 17L15 20 M4 10L8 9L7 5 M17 19L16 15L20 14 M4 14L8 15L7 19 M17 5L16 9L20 10")
        })
        put(FilterIconKind.SUN, filterVector("Sun") {
            ring(12f,10f,4f); outlined("M12 1V3 M12 17V19 M3 10H5 M19 10H21 M5.6 3.6L7 5 M17 15L18.4 16.4 M18.4 3.6L17 5 M2 20H22 M5 23H19")
        })
        put(FilterIconKind.PORTRAIT, filterVector("Portrait") {
            outlined("M15 3C8 3 6 7 7 11L4 15L8 16V20H14V17C19 16 20 12 19 8C18 5 17 3 15 3Z M14 9H14.1")
        })
        put(FilterIconKind.NIGHT, filterVector("Night") {
            filled("M16 3A9 9 0 1 0 21 17A7 7 0 0 1 16 3Z"); filled("M18 3L19 5L21 6L19 7L18 9L17 7L15 6L17 5Z")
        })
        put(FilterIconKind.CINEMA, filterVector("Cinema") {
            outlined("M3 5H21V19H3Z M3 9H21 M3 15H21 M7 5V9 M12 5V9 M17 5V9 M7 15V19 M12 15V19 M17 15V19")
        })
        put(FilterIconKind.RETRO, filterVector("Retro") {
            ring(12f,13f,7f); outlined("M12 13V8 M12 13L16 15 M9 2H15 M12 2V6 M5 4L7 6 M19 4L17 6")
        })
        put(FilterIconKind.SPARKLE, filterVector("Sparkle") {
            filled("M11 2C12 9 14 11 21 12C14 13 12 15 11 22C10 15 8 13 1 12C8 11 10 9 11 2Z M19 2C19.3 4 20 4.7 22 5C20 5.3 19.3 6 19 8C18.7 6 18 5.3 16 5C18 4.7 18.7 4 19 2Z")
        })
        put(FilterIconKind.CONTRAST, filterVector("Contrast") {
            ring(12f,12f,9f); filled("M13 4L7 13H11L10 20L17 10H13Z")
        })
        put(FilterIconKind.TEXTURE, filterVector("Texture") {
            outlined("M4 18L9 5L14 18L19 5 M4 13L8 22 M10 2L16 15 M16 17L18 22")
        })
        put(FilterIconKind.BLACK_GOLD, filterVector("BlackGold") {
            outlined("M12 3L21 12L12 21L3 12Z"); filled("M12 3L21 12H12Z M12 21L3 12H12Z")
        })
        put(FilterIconKind.RED, filterVector("Red") {
            filled("M12 21C4 16 2 12 4 7C6 3 10 4 12 7C14 4 18 3 20 7C22 12 20 16 12 21Z")
        })
        put(FilterIconKind.FRESH, filterVector("Fresh") {
            outlined("M20 3C10 3 4 7 4 14C4 19 9 21 13 18C19 14 20 3 20 3Z M4 21C7 15 11 12 17 8")
        })
        put(FilterIconKind.CLEAR, filterVector("Clear") {
            outlined("M12 3L21 12L12 21L3 12Z M8 12L11 15L17 8")
        })
        put(FilterIconKind.WHITENING, filterVector("Whitening") {
            ring(12f,12f,8.5f); outlined("M7 16C8 10 11 7 17 7 M9 17C10 13 13 11 17 10")
        })
        put(FilterIconKind.NEUTRAL, filterVector("Neutral") {
            outlined("M12 3V21 M4 7H20 M4 17H20 M7 7L3 13H11Z M17 7L13 13H21Z")
        })
        put(FilterIconKind.GRAIN, filterVector("Grain") {
            outlined("M4 4H20V20H4Z M8 4V8 M16 4V8 M4 16H8 M16 20V16"); dot(9f,11f,1f); dot(15f,10f,1.2f); dot(12f,16f,1f)
        })
        put(FilterIconKind.TEAL_ORANGE, filterVector("TealOrange") {
            ring(12f,12f,9f); filled("M3 12A9 9 0 0 1 21 12Z"); outlined("M3 12H21")
        })
        put(FilterIconKind.LOG, filterVector("Log") {
            outlined("M4 19V12C4 5 20 5 20 12V19 M4 15C8 11 16 11 20 15 M8 19V16 M16 19V16")
        })
        put(FilterIconKind.SDR, filterVector("Sdr") {
            outlined("M4 4H20V20H4Z M4 15L9 10L13 14L16 11L20 15"); dot(16f,8f,1.5f)
        })
        put(FilterIconKind.CUSTOM, filterVector("Custom") {
            outlined("M12 2L21 7V17L12 22L3 17V7Z M3 7L12 12L21 7 M12 12V22 M7.5 4.5L16.5 9.5")
        })
        put(FilterIconKind.PALETTE, filterVector("Palette") {
            outlined("M4 4H10V10H4Z M14 4H20V10H14Z M4 14H10V20H4Z M14 14H20V20H14Z")
        })
    }

    fun icon(preset: FilterPreset): ImageVector = icon(iconKindForPreset(preset.name, preset.group.name))

    fun icon(kind: FilterIconKind): ImageVector = icons.getValue(kind)
}

/** Tinted filter glyph plus a tiny LUT-character color cue. */
@Composable
fun FilterPresetBadge(
    preset: FilterPreset,
    selected: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 25.dp,
    tint: Color = if (selected) Color.White else Color.White.copy(alpha = 0.80f),
    accent: Color = FanhuaAccent
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (selected) {
            Box(Modifier.size(iconSize + 10.dp).border(1.5.dp, accent, CircleShape))
        }
        Icon(
            imageVector = FilterIconography.icon(preset),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
        Box(
            Modifier.align(Alignment.BottomCenter)
                .size(5.dp).clip(CircleShape)
                .background(if (selected) accent else presetPreviewTint(preset))
        )
    }
}
