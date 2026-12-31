package com.fanhua.camera.ui.camera.filter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.fanhua.camera.camera.filters.FilterGrade
import com.fanhua.camera.camera.filters.FilterPreset
import com.fanhua.camera.lut.LutData
import com.fanhua.camera.lut.LutStore
import java.util.concurrent.ConcurrentHashMap

/**
 * 为滤镜列表生成方形效果缩略图：把真实 3D LUT 或参数化调色应用到一张实拍样片上，
 * 让每项直接呈现「加了这个滤镜后的画面」而不是抽象图标。
 */
object FilterThumbnailLoader {

    private const val THUMB_PX = 180
    private val cache = ConcurrentHashMap<String, ImageBitmap>()
    @Volatile
    private var baseBitmap: Bitmap? = null

    /** 内置实拍样片（drawable-nodpi/look_std1.webp），未叠加任何滤镜的原图。 */
    private fun base(context: Context): Bitmap? {
        baseBitmap?.let { return it }
        val resId = context.resources.getIdentifier("look_std1", "drawable", context.packageName)
        if (resId == 0) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, resId, opts)
        val sample = (maxOf(opts.outWidth, opts.outHeight) / THUMB_PX).coerceAtLeast(1)
        val decoded = BitmapFactory.decodeResource(
            context.resources,
            resId,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null
        // 中心裁成正方形，方便方形缩略图不拉伸变形
        val side = minOf(decoded.width, decoded.height)
        val cropped = Bitmap.createBitmap(
            decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side
        )
        val scaled = Bitmap.createScaledBitmap(cropped, THUMB_PX, THUMB_PX, true)
        baseBitmap = scaled
        return scaled
    }

    /** 同步读取缓存（主线程安全，仅 O(1) 查询）。 */
    fun cached(preset: FilterPreset): ImageBitmap? = cache[preset.name]

    /** 在 IO 协程中调用；首次渲染后写入内存缓存。 */
    fun load(context: Context, preset: FilterPreset): ImageBitmap? {
        cache[preset.name]?.let { return it }
        val src = base(context.applicationContext) ?: return null
        val bitmap = if (preset == FilterPreset.ORIGINAL) {
            src.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            render(context.applicationContext, src, preset)
        }
        val image = bitmap.asImageBitmap()
        cache[preset.name] = image
        return image
    }

    private fun render(context: Context, src: Bitmap, preset: FilterPreset): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val lut: LutData? = preset.lutAsset?.let { LutStore.builtin(context, it) }
        val grade: FilterGrade = FilterGrade.of(preset)
        val lutMix = preset.lutStrength.coerceIn(0f, 1f)

        for (i in pixels.indices) {
            val p = pixels[i]
            var r = ((p shr 16) and 0xFF) / 255f
            var g = ((p shr 8) and 0xFF) / 255f
            var b = (p and 0xFF) / 255f

            if (lut != null) {
                val mapped = lutLookup(lut, r, g, b)
                r = r + (mapped[0] - r) * lutMix
                g = g + (mapped[1] - g) * lutMix
                b = b + (mapped[2] - b) * lutMix
            }
            val graded = grade.apply(r, g, b)
            pixels[i] = (0xFF shl 24) or
                ((graded[0].coerceIn(0f, 1f) * 255f).toInt() shl 16) or
                ((graded[1].coerceIn(0f, 1f) * 255f).toInt() shl 8) or
                (graded[2].coerceIn(0f, 1f) * 255f).toInt()
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        // FilterGrade.apply 是逐像素的纯调色，因此不再做暗角/颗粒叠加，保持缩略图干净
        return out
    }

    /** 三线性插值采样 3D LUT（data 索引顺序：R 最快，其次 G，最后 B）。 */
    private fun lutLookup(lut: LutData, r: Float, g: Float, b: Float): FloatArray {
        val n = lut.size
        val maxIdx = n - 1
        val rf = r.coerceIn(0f, 1f) * maxIdx
        val gf = g.coerceIn(0f, 1f) * maxIdx
        val bf = b.coerceIn(0f, 1f) * maxIdx
        val r0 = rf.toInt().coerceAtMost(maxIdx - 1)
        val g0 = gf.toInt().coerceAtMost(maxIdx - 1)
        val b0 = bf.toInt().coerceAtMost(maxIdx - 1)
        val r1 = r0 + 1
        val g1 = g0 + 1
        val b1 = b0 + 1
        val dr = rf - r0
        val dg = gf - g0
        val db = bf - b0
        val out = FloatArray(3)
        for (c in 0..2) {
            val c000 = lut.data[((b0 * n + g0) * n + r0) * 3 + c]
            val c100 = lut.data[((b0 * n + g0) * n + r1) * 3 + c]
            val c010 = lut.data[((b0 * n + g1) * n + r0) * 3 + c]
            val c110 = lut.data[((b0 * n + g1) * n + r1) * 3 + c]
            val c001 = lut.data[((b1 * n + g0) * n + r0) * 3 + c]
            val c101 = lut.data[((b1 * n + g0) * n + r1) * 3 + c]
            val c011 = lut.data[((b1 * n + g1) * n + r0) * 3 + c]
            val c111 = lut.data[((b1 * n + g1) * n + r1) * 3 + c]
            val c00 = c000 + (c100 - c000) * dr
            val c10 = c010 + (c110 - c010) * dr
            val c01 = c001 + (c101 - c001) * dr
            val c11 = c011 + (c111 - c011) * dr
            val c0 = c00 + (c10 - c00) * dg
            val c1 = c01 + (c11 - c01) * dg
            out[c] = c0 + (c1 - c0) * db
        }
        return out
    }
}
