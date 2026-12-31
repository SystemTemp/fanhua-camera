package com.fanhua.camera.ui.gallery

import android.content.Context
import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.fanhua.camera.media.MediaEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Values read from the actual file. Nulls stay null and are rendered as an em dash. */
internal data class PhotoMetadata(
    val width: Int? = null,
    val height: Int? = null,
    val sizeBytes: Long? = null,
    val mimeType: String? = null,
    val capturedAt: Long? = null,
    val make: String? = null,
    val model: String? = null,
    val lens: String? = null,
    val focalLength: String? = null,
    val aperture: String? = null,
    val shutter: String? = null,
    val iso: String? = null,
    val exposureCompensation: String? = null,
    val flash: String? = null,
    val whiteBalance: String? = null,
    val metering: String? = null,
    val scene: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitude: Double? = null
)

internal object ExifInfoReader {
    suspend fun read(context: Context, entry: MediaEntry): PhotoMetadata =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            var width: Int? = null
            var height: Int? = null
            var size: Long? = null
            var mime: String? = null
            runCatching {
                resolver.query(
                    entry.uri,
                    arrayOf(OpenableColumns.SIZE, OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (column >= 0 && !cursor.isNull(column)) size = cursor.getLong(column)
                    }
                }
            }
            runCatching {
                resolver.openAssetFileDescriptor(entry.uri, "r")?.use {
                    if (size == null && it.length >= 0) size = it.length
                }
            }
            runCatching { mime = resolver.getType(entry.uri) }

            var exif: ExifInterface? = null
            runCatching {
                resolver.openInputStream(entry.uri)?.use { input ->
                    exif = ExifInterface(input)
                }
            }
            val attributes = exif
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(entry.uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                width = bounds.outWidth.takeIf { it > 0 }
                height = bounds.outHeight.takeIf { it > 0 }
                if (mime == null) mime = bounds.outMimeType
            }

            fun attribute(tag: String): String? =
                runCatching { attributes?.getAttribute(tag)?.trim()?.takeIf { it.isNotEmpty() } }
                    .getOrNull()

            fun rational(tag: String): Double? = attribute(tag)?.let(::parseRational)

            val focal = rational(ExifInterface.TAG_FOCAL_LENGTH)
            val equivalent = attribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM)
                ?.toDoubleOrNull()
            val seconds = rational(ExifInterface.TAG_EXPOSURE_TIME)
            val bias = rational(ExifInterface.TAG_EXPOSURE_BIAS_VALUE)
            val coordinates = FloatArray(2)
            val hasLocation = attributes != null &&
                runCatching { attributes?.getLatLong(coordinates) == true }.getOrDefault(false)
            val altitude = attributes?.let {
                runCatching { it.getAltitude(Double.NaN) }.getOrDefault(Double.NaN)
            }
            val exifDate = attribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: attribute(ExifInterface.TAG_DATETIME)

            PhotoMetadata(
                width = width,
                height = height,
                sizeBytes = size?.takeIf { it >= 0 },
                mimeType = mime,
                capturedAt = parseExifDate(exifDate) ?: entry.dateTaken.takeIf { it > 0 },
                make = attribute(ExifInterface.TAG_MAKE),
                model = attribute(ExifInterface.TAG_MODEL),
                lens = attribute(ExifInterface.TAG_LENS_MODEL),
                focalLength = when {
                    focal != null && equivalent != null ->
                        "${formatNumber(focal)} mm（等效 ${formatNumber(equivalent)} mm）"
                    focal != null -> "${formatNumber(focal)} mm"
                    equivalent != null -> "等效 ${formatNumber(equivalent)} mm"
                    else -> null
                },
                aperture = rational(ExifInterface.TAG_F_NUMBER)?.let { "f/${formatNumber(it)}" },
                shutter = seconds?.let {
                    if (it > 0 && it < 1) "1/${(1 / it).roundToInt()} s" else "${formatNumber(it)} s"
                },
                iso = attribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                    ?: attribute(ExifInterface.TAG_ISO_SPEED_RATINGS),
                exposureCompensation = bias?.let { "${if (it > 0) "+" else ""}${formatNumber(it)} EV" },
                flash = attribute(ExifInterface.TAG_FLASH)?.let { raw ->
                    val value = raw.toIntOrNull()
                    when {
                        value == null -> raw
                        value and 1 != 0 -> "已闪光"
                        else -> "未闪光"
                    }
                },
                whiteBalance = attribute(ExifInterface.TAG_WHITE_BALANCE)?.let {
                    when (it.toIntOrNull()) {
                        0 -> "自动"
                        1 -> "手动"
                        else -> it
                    }
                },
                metering = attribute(ExifInterface.TAG_METERING_MODE)?.let {
                    when (it.toIntOrNull()) {
                        1 -> "平均测光"
                        2 -> "中央重点"
                        3 -> "点测光"
                        4 -> "多点测光"
                        5 -> "矩阵测光"
                        6 -> "局部测光"
                        0 -> "未知"
                        else -> it
                    }
                },
                scene = attribute(ExifInterface.TAG_SCENE_CAPTURE_TYPE)?.let {
                    when (it.toIntOrNull()) {
                        1 -> "风景"
                        2 -> "人像"
                        3 -> "夜景"
                        0 -> "标准"
                        else -> it
                    }
                },
                latitude = if (hasLocation) coordinates[0].toDouble() else null,
                longitude = if (hasLocation) coordinates[1].toDouble() else null,
                altitude = altitude?.takeUnless { it.isNaN() }
            )
        }
}

internal fun formatDateTime(timestamp: Long?): String = timestamp?.let {
    SimpleDateFormat("yyyy.MM.dd  HH:mm:ss", Locale.getDefault()).format(Date(it))
} ?: "—"

internal fun formatFileSize(bytes: Long?): String = bytes?.let {
    when {
        it >= 1024L * 1024L -> "%.2f MB".format(Locale.getDefault(), it / 1048576.0)
        it >= 1024L -> "%.1f KB".format(Locale.getDefault(), it / 1024.0)
        else -> "$it B"
    }
} ?: "—"

internal fun formatDms(value: Double, positive: String, negative: String): String {
    val absolute = abs(value)
    val degrees = absolute.toInt()
    val minuteValue = (absolute - degrees) * 60
    val minutes = minuteValue.toInt()
    val seconds = (minuteValue - minutes) * 60
    val direction = if (value >= 0) positive else negative
    return "%d°%02d′%05.2f″ %s".format(
        Locale.getDefault(), degrees, minutes, seconds, direction
    )
}

internal fun parseRational(raw: String): Double? {
    val pieces = raw.trim().split('/')
    return if (pieces.size == 2) {
        val numerator = pieces[0].toDoubleOrNull() ?: return null
        val denominator = pieces[1].toDoubleOrNull() ?: return null
        if (denominator == 0.0) null else numerator / denominator
    } else {
        raw.trim().toDoubleOrNull()
    }
}

private fun parseExifDate(raw: String?): Long? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
        SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply {
            isLenient = false
        }.parse(raw.trim())?.time
    }.getOrNull()
}

private fun formatNumber(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString()
    else "%.2f".format(Locale.getDefault(), value).trimEnd('0').trimEnd('.')
