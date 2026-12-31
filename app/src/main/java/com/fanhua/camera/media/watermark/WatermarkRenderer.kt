package com.fanhua.camera.media.watermark

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.fanhua.camera.R
import com.fanhua.camera.debug.DebugLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Pure decisions kept separate from Bitmap/Canvas so they can be tested on the JVM. */
internal object WatermarkLogic {
    fun effectiveRenderMode(requested: RenderMode?, natural: RenderMode): RenderMode =
        requested ?: natural

    fun brandKey(manufacturer: String?): String? {
        val value = manufacturer.orEmpty().lowercase(Locale.US)
        return when {
            value.contains("redmi") -> "redmi"
            value.contains("poco") -> "poco"
            value.contains("xiaomi") -> "xiaomi"
            else -> null
        }
    }

    fun logoResource(candidates: Map<String, String>?, manufacturer: String?): String? {
        if (candidates == null) return null
        val brand = brandKey(manufacturer) ?: return null
        return candidates[brand] ?: candidates["_fallback"]?.takeIf { brand == "xiaomi" }
    }

    /**
     * Brand logo drawable name for fill-type brand logos.
     * Non-Xiaomi/Redmi/POCO devices return null (never a Xiaomi logo).
     */
    fun brandLogoResource(brandLogos: Map<String, String>, manufacturer: String?, variant: String): String? {
        return when (val brand = brandKey(manufacturer)) {
            "xiaomi" -> brandLogos[variant] ?: brandLogos["white"] ?: brandLogos["black"]
            "redmi", "poco" -> brandLogos["brand_${brand}_$variant"]
            else -> null
        }
    }

    /**
     * Picks photo-interior slots for overlay rendering.
     * Orientation variants (9-grid or top/center/bottom triplets) collapse to one canonical position;
     * independent non-layout slots (e.g. center_top + bottom_middle) are all kept.
     * Specs that only have a `layout` slot fall back to `layout` so EMBEDDED still draws something.
     */
    fun overlaySlotNames(slots: Map<String, List<LayoutNode>>): List<String> {
        val nonLayout = slots.keys.filter { it != "layout" && !slots[it].isNullOrEmpty() }
        if (nonLayout.isEmpty()) {
            return if (!slots["layout"].isNullOrEmpty()) listOf("layout") else emptyList()
        }
        val preferred = nonLayout.filter {
            val n = it.lowercase(Locale.US)
            n.contains("top") || n.contains("bottom") || n.contains("overlay")
        }.ifEmpty { nonLayout }

        val lowerSet = preferred.map { it.lowercase(Locale.US) }.toSet()
        // Triplet variants: top / center / bottom belong to one watermark position -> pick bottom.
        if (lowerSet.all { it in setOf("top", "center", "bottom") }) {
            return listOf(preferred.first { it.lowercase(Locale.US) == "bottom" })
        }
        // 9-grid orientation variants: bottom_*, center_*, top_* -> use bottom_middle only.
        if (preferred.size >= 4 && lowerSet.all {
                it.startsWith("bottom_") || it.startsWith("center_") || it.startsWith("top_")
            }
        ) {
            preferred.firstOrNull { it.lowercase(Locale.US) == "bottom_middle" }?.let { return listOf(it) }
            return listOf(preferred.first())
        }
        return preferred
    }

    /** Single external layout slot (never draws layout and layout_loc_off together). */
    fun externalSlotName(slots: Map<String, List<LayoutNode>>, naturalMode: RenderMode): String? {
        fun nonEmpty(name: String) = slots[name]?.isNotEmpty() == true
        if (nonEmpty("layout")) return "layout"
        val candidates = when (naturalMode) {
            RenderMode.SIDE, RenderMode.BORDER -> listOf(
                "outer_border_right", "inner_border_right", "outer_border_left", "inner_border_left"
            )
            else -> emptyList()
        }
        for (c in candidates) if (nonEmpty(c)) return c
        return slots.keys.firstOrNull { it != "layout_loc_off" && nonEmpty(it) }
    }

    fun exifValue(field: String, data: WatermarkRenderer.RenderData): String? {
        val raw = when (field.trim().lowercase(Locale.US)) {
            "focal" -> data.focalLength?.trim()?.removeSuffix("mm")
            "aperture" -> data.aperture?.trim()?.let { a ->
                a.removePrefix("f/").removePrefix("F/")
            }
            "speed", "shutter", "exposuretime" -> data.shutterSpeed?.trim()?.let { s ->
                s.removeSuffix("s").removeSuffix("\"")
            }
            "iso" -> data.iso?.replace(Regex("^ISO\\s*", RegexOption.IGNORE_CASE), "")?.trim()
            "series", "model" -> data.deviceModel
            "versionnumber" -> ""
            "versionname" -> data.appVersion
            "time", "datetime" -> formatTime(data.timeMillis)
            "location" -> data.location
            "filter", "name" -> data.filterName
            "uppercase_name", "uppercase_filter" -> data.filterName?.uppercase(Locale.US)
            else -> null
        }
        // versionNumber may legitimately be an empty suffix after the model name.
        if (field.trim().equals("versionNumber", ignoreCase = true)) return raw?.trim()
        return raw?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** Resolve placeholders, preserving literal labels and spacing; null if a required field is missing. */
    fun template(template: String, fields: List<String>, data: WatermarkRenderer.RenderData): String? {
        if (template.isBlank()) return null
        var resolved = template.replace("\\n", "\n")
        val names = if (fields.isEmpty()) {
            Regex("\\{([^{}]+)}").findAll(template).map { it.groupValues[1] }.toList()
        } else {
            fields
        }
        var missing = false
        for (field in names) {
            val value = exifValue(field, data)
            if (value == null) missing = true
            val replacement = value.orEmpty()
            resolved = resolved.replace("{$field}", replacement)
                .replace("@{$field}", replacement)
                .replace("\${$field}", replacement)
        }
        resolved = Regex("@?\\{[^{}]+}").replace(resolved, "")
        resolved = resolved.replace(Regex("\\$\\{[^{}]+}"), "")
        val cleaned = resolved.lines().joinToString("\n") { it.trim() }.trim('\n')
        return cleaned.takeIf { it.isNotBlank() && !missing }
    }

    fun formatTime(millis: Long): String =
        SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.US).format(Date(millis))

    fun formatTime(millis: Long, pattern: String): String = try {
        SimpleDateFormat(pattern, Locale.US).format(Date(millis))
    } catch (e: Exception) {
        formatTime(millis)
    }
}

class WatermarkRenderer(private val context: Context) {

    data class RenderData(
        val deviceModel: String,
        val appVersion: String,
        val timeMillis: Long,
        val focalLength: String?,
        val aperture: String?,
        val shutterSpeed: String?,
        val iso: String?,
        val location: String?,
        val filterName: String?,
        val themeName: String = "white",
        /** OVERLAY forces embedded output; null follows the selected specification. */
        val requestedRenderMode: RenderMode? = null
    )

    private data class SizeF(val width: Float, val height: Float)

    private class DrawContext(
        val canvas: Canvas,
        val spec: WatermarkSpec,
        val data: RenderData,
        val theme: ThemeSpec?,
        val dp: Float,
        val photoW: Float,
        val photoH: Float,
        val photoRect: RectF,
        val canvasRect: RectF,
        /** True when text/logos are drawn directly on the photograph and must be light + shadowed. */
        val embedded: Boolean
    )

    private val typefaces = HashMap<String, Typeface?>()

    private fun typeface(family: String): Typeface? {
        if (typefaces.containsKey(family)) return typefaces[family]
        val tf = try {
            when (family.lowercase(Locale.US)) {
                "lg1056", "leica" -> ResourcesCompat.getFont(context, R.font.leica_lg1056)
                else -> null
            }
        } catch (e: Exception) {
            DebugLog.log("Watermark", "font load failed: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
        typefaces[family] = tf
        return tf
    }

    /**
     * Returns a newly allocated bitmap on success. The input is never recycled or mutated.
     * On failure returns the original bitmap reference (callers compare identity before recycling).
     */
    fun apply(photo: Bitmap, spec: WatermarkSpec, data: RenderData): Bitmap {
        return try {
            when (WatermarkLogic.effectiveRenderMode(data.requestedRenderMode, spec.renderMode)) {
                RenderMode.OVERLAY -> renderOverlay(photo, spec, data)
                RenderMode.FRAME, RenderMode.SIDE, RenderMode.BORDER, RenderMode.FILMSTRIP -> {
                    if (spec.renderMode == RenderMode.OVERLAY) renderFramedOverlay(photo, spec, data)
                    else renderExternalFrame(photo, spec, data)
                }
            }
        } catch (e: Throwable) {
            DebugLog.log(
                "Watermark",
                "render failed ${spec.id}: ${e.javaClass.simpleName}: ${e.message}; " +
                    (e.stackTrace.firstOrNull()?.toString() ?: "no stack")
            )
            photo
        }
    }

    private fun theme(spec: WatermarkSpec, data: RenderData, embedded: Boolean): ThemeSpec? {
        if (embedded) {
            // Black theme has white foreground on dark backgrounds; fallback to default.
            return spec.themes["black"] ?: spec.themes[data.themeName]
                ?: spec.themes[spec.defaultTheme] ?: spec.themes.values.firstOrNull()
        }
        return spec.themes[data.themeName] ?: spec.themes[spec.defaultTheme]
            ?: spec.themes.values.firstOrNull()
    }

    // ------------------------------------------------------------ Overlay (EMBEDDED / natural OVERLAY)

    private fun renderOverlay(photo: Bitmap, spec: WatermarkSpec, data: RenderData): Bitmap {
        val out = photo.copy(Bitmap.Config.ARGB_8888, true)
            ?: throw IllegalStateException("Unable to copy photo for overlay")
        val canvas = Canvas(out)
        val dp = min(photo.width, photo.height) / 640f
        val photoRect = RectF(0f, 0f, photo.width.toFloat(), photo.height.toFloat())
        drawOverlayScrims(canvas, photoRect, dp)

        val theme = theme(spec, data, embedded = true)
        val ctx = DrawContext(
            canvas, spec, data, theme, dp, photo.width.toFloat(), photo.height.toFloat(),
            photoRect, photoRect, embedded = true
        )
        val names = WatermarkLogic.overlaySlotNames(spec.slots)
        for (name in names) {
            val nodes = spec.slots[name].orEmpty()
            for (node in nodes) {
                if (!node.enabled) continue
                val rect = if (node.type == NodeType.LAYOUT && node.width.kind == DimKind.WRAP) {
                    RectF(photoRect)
                } else {
                    measure(node, photoRect, ctx)
                }
                drawNode(node, rect, ctx)
            }
        }
        return out
    }

    private fun drawOverlayScrims(canvas: Canvas, photoRect: RectF, dp: Float) {
        val band = min(260f * dp, photoRect.height() * 0.30f).coerceAtLeast(40f)
        val topPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, photoRect.top, 0f, photoRect.top + band,
                Color.argb(115, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(photoRect.left, photoRect.top, photoRect.right, photoRect.top + band, topPaint)
        val bottomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, photoRect.bottom - band, 0f, photoRect.bottom,
                Color.TRANSPARENT, Color.argb(135, 0, 0, 0), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(photoRect.left, photoRect.bottom - band, photoRect.right, photoRect.bottom, bottomPaint)
    }

    /** Pure OVERLAY specification used in FRAME mode: wrap in a clean external frame. */
    private fun renderFramedOverlay(photo: Bitmap, spec: WatermarkSpec, data: RenderData): Bitmap {
        val dp = min(photo.width, photo.height) / 640f
        val pad = (40f * dp).toInt().coerceAtLeast(12)
        val bottom = (190f * dp).toInt().coerceAtLeast(90)
        val outW = photo.width + pad * 2
        val outH = photo.height + pad * 2 + bottom
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bgColor = Color.WHITE
        canvas.drawColor(bgColor)
        val photoRect = RectF(pad.toFloat(), pad.toFloat(), (pad + photo.width).toFloat(), (pad + photo.height).toFloat())
        canvas.drawBitmap(photo, null, photoRect, Paint(Paint.FILTER_BITMAP_FLAG))

        val band = RectF(pad.toFloat(), photoRect.bottom, (pad + photo.width).toFloat(), outH.toFloat())
        val theme = theme(spec, data, embedded = false)
        val framedData = data.copy(themeName = "white")
        val ctx = DrawContext(
            canvas, spec, framedData, theme, dp, photo.width.toFloat(), photo.height.toFloat(),
            photoRect, band, embedded = false
        )
        val names = WatermarkLogic.overlaySlotNames(spec.slots)
        val slotNodes = names.flatMap { spec.slots[it].orEmpty() }.filter { it.enabled }
        for (node in slotNodes) {
            drawNode(node, RectF(band), ctx)
        }
        // Guarantee clean readable brand/model/time in the bottom frame even if nodes overflow.
        if (slotNodes.isEmpty()) {
            drawSimpleBottomCaption(canvas, band, data, dp)
        }
        return out
    }

    private fun drawSimpleBottomCaption(canvas: Canvas, band: RectF, data: RenderData, dp: Float) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 22f * dp
        }
        val label = data.filterName?.takeIf { it.isNotBlank() } ?: data.deviceModel
        val baseline = band.centerY() - (paint.ascent() + paint.descent()) / 2f
        canvas.drawText(label.take(48), band.left, baseline, paint)
        val timePaint = TextPaint(paint).apply { color = Color.rgb(90, 90, 90); textAlign = Paint.Align.RIGHT }
        canvas.drawText(WatermarkLogic.formatTime(data.timeMillis), band.right, baseline, timePaint)
    }

    // ------------------------------------------------------------ External frame modes (FRAME/SIDE/BORDER/FILMSTRIP)

    /**
     * Lays out the spec tree with `src_image_view` measuring as a leaf of photo size, locates the
     * measured photo rectangle, allocates the canvas around it and draws photo + frame nodes.
     */
    private fun renderExternalFrame(photo: Bitmap, spec: WatermarkSpec, data: RenderData): Bitmap {
        val dp = min(photo.width, photo.height) / 640f
        val photoW = photo.width.toFloat()
        val photoH = photo.height.toFloat()
        val slotName = WatermarkLogic.externalSlotName(spec.slots, spec.renderMode)
        val rootNodes = slotName?.let { spec.slots[it] }.orEmpty().filter { it.enabled && it.id != "src_image_view" }

        val theme = theme(spec, data, embedded = false)
        // Provisional context for measuring (canvas is replaced after sizing).
        val probeBitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val probeCanvas = Canvas(probeBitmap)
        val rects = IdentityHashMapCompat()
        val probeCtx = DrawContext(
            probeCanvas, spec, data, theme, dp, photoW, photoH,
            RectF(0f, 0f, photoW, photoH), RectF(0f, 0f, photoW, photoH), embedded = false
        )

        val placedRoots = ArrayList<Pair<LayoutNode, RectF>>()
        var cursorY = 0f
        var cursorX = 0f
        var maxRight = photoW
        var maxBottom = photoH
        for (node in rootNodes) {
            val size = measureSize(node, photoW, photoH, probeCtx)
            val left = if (node.orientation == "horizontal" && rootNodes.size > 1) cursorX else 0f
            val rect = RectF(left, cursorY, left + maxOf(size.width, if (node.width.kind == DimKind.MATCH) photoW else size.width), cursorY + size.height)
            placedRoots.add(node to rect)
            measureInto(node, rect, probeCtx, rects)
            maxRight = max(maxRight, rect.right)
            maxBottom = max(maxBottom, rect.bottom)
            if (node.orientation == "horizontal" && rootNodes.size > 1) cursorX = rect.right else cursorY = rect.bottom
        }

        val foundPhoto = rects[NodeType.IMAGE, "src_image_view"]
        if (foundPhoto == null || foundPhoto.width() < 2f || foundPhoto.height() < 2f) {
            probeBitmap.recycle()
            return renderFallbackExternalFrame(photo, spec, data, theme)
        }

        val minLeft = min(0f, rects.minLeft())
        val minTop = min(0f, rects.minTop())
        val boundRight = max(maxRight, rects.maxRight())
        val boundBottom = max(maxBottom, rects.maxBottom())
        val outW = (boundRight - minLeft).toInt().coerceAtLeast(photo.width + 1)
        val outH = (boundBottom - minTop).toInt().coerceAtLeast(photo.height + 1)
        probeBitmap.recycle()

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val shiftedPhotoRect = RectF(
            foundPhoto.left - minLeft, foundPhoto.top - minTop,
            foundPhoto.right - minLeft, foundPhoto.bottom - minTop
        )
        val canvasRect = RectF(0f, 0f, outW.toFloat(), outH.toFloat())
        drawBackground(canvas, canvasRect, theme, photo)

        // Draw decorative node background blocks first so they can never cover the photograph.
        drawNodeBackgrounds(placedRoots.map { it.first }, rects, canvas, theme, minLeft, minTop, photoRect = shiftedPhotoRect)
        canvas.drawBitmap(photo, null, shiftedPhotoRect, Paint(Paint.FILTER_BITMAP_FLAG))

        val ctx = DrawContext(
            canvas, spec, data, theme, dp, photoW, photoH,
            shiftedPhotoRect, canvasRect, embedded = false
        )
        for ((node, _) in placedRoots) {
            drawNodeAt(node, rects, ctx, dx = -minLeft, dy = -minTop, drawBackgrounds = false)
        }
        return out
    }

    private class IdentityHashMapCompat {
        private val map = java.util.IdentityHashMap<LayoutNode, RectF>()
        operator fun get(type: NodeType, id: String): RectF? = map.entries.firstOrNull {
            it.key.type == type && it.key.id == id
        }?.value
        operator fun get(node: LayoutNode): RectF? = map[node]
        operator fun set(node: LayoutNode, rect: RectF) { map[node] = rect }
        fun minLeft(): Float = map.values.minOfOrNull { it.left } ?: 0f
        fun minTop(): Float = map.values.minOfOrNull { it.top } ?: 0f
        fun maxRight(): Float = map.values.maxOfOrNull { it.right } ?: 0f
        fun maxBottom(): Float = map.values.maxOfOrNull { it.bottom } ?: 0f
    }

    private fun drawNodeBackgrounds(
        roots: List<LayoutNode>,
        rects: IdentityHashMapCompat,
        canvas: Canvas,
        theme: ThemeSpec?,
        minLeft: Float,
        minTop: Float,
        photoRect: RectF
    ) {
        for (root in roots) drawBackgroundRecursive(root, rects, canvas, theme, minLeft, minTop, photoRect)
    }

    private fun drawBackgroundRecursive(
        node: LayoutNode,
        rects: IdentityHashMapCompat,
        canvas: Canvas,
        theme: ThemeSpec?,
        minLeft: Float,
        minTop: Float,
        photoRect: RectF
    ) {
        if (!node.enabled || node.id == "src_image_view") return
        val r = rects[node]
        if (r != null && r.width() > 0f && r.height() > 0f) {
            val shifted = RectF(r.left - minLeft, r.top - minTop, r.right - minLeft, r.bottom - minTop)
            // Never paint opaque blocks over the photograph itself.
            val overlapsPhotoCenter = shifted.contains(photoRect.centerX(), photoRect.centerY()) ||
                photoRect.contains(shifted.left + 1f, shifted.top + 1f) &&
                (shifted.width() > photoRect.width() * 0.4f || shifted.height() > photoRect.height() * 0.4f)
            if (!overlapsPhotoCenter) {
                val color = backgroundColor(node, theme)
                if (color != null) canvas.drawRect(shifted, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
            }
        }
        for (child in node.children) {
            drawBackgroundRecursive(child, rects, canvas, theme, minLeft, minTop, photoRect)
        }
    }

    private fun backgroundColor(node: LayoutNode, theme: ThemeSpec?): Int? {
        node.backgroundColor?.let { return parseColor(it) }
        node.background?.let { bg ->
            val color = bg.foregroundIndex?.let { theme?.foregroundAt(it) }
            return parseColor(color)
        }
        return null
    }

    private fun drawNodeAt(
        node: LayoutNode,
        rects: IdentityHashMapCompat,
        ctx: DrawContext,
        dx: Float,
        dy: Float,
        drawBackgrounds: Boolean
    ) {
        if (!node.enabled || node.id == "src_image_view") return
        val r = rects[node] ?: return
        val rect = RectF(r.left + dx, r.top + dy, r.right + dx, r.bottom + dy)
        drawNodeBody(node, rect, ctx, drawBackgrounds)
        for (child in node.children) {
            drawNodeAt(child, rects, ctx, dx, dy, drawBackgrounds)
        }
    }

    private fun renderFallbackExternalFrame(photo: Bitmap, spec: WatermarkSpec, data: RenderData, theme: ThemeSpec?): Bitmap {
        val dp = min(photo.width, photo.height) / 640f
        val frame = spec.frame
        val topH = ((frame?.topH ?: 48f) * dp).toInt().coerceAtLeast(0)
        val bottomH = ((frame?.bottomTotal ?: 140f) * dp).toInt().coerceAtLeast(60)
        val sidePad = ((frame?.paddingH ?: 48f) * dp).toInt().coerceAtLeast((32f * dp).toInt())
        val out = Bitmap.createBitmap(photo.width + sidePad * 2, photo.height + topH + bottomH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawBackground(canvas, RectF(0f, 0f, out.width.toFloat(), out.height.toFloat()), theme, photo)
        val photoRect = RectF(sidePad.toFloat(), topH.toFloat(), (sidePad + photo.width).toFloat(), (topH + photo.height).toFloat())
        canvas.drawBitmap(photo, null, photoRect, Paint(Paint.FILTER_BITMAP_FLAG))
        val ctx = DrawContext(canvas, spec, data, theme, dp, photo.width.toFloat(), photo.height.toFloat(), photoRect, RectF(0f, 0f, out.width.toFloat(), out.height.toFloat()), false)
        val slot = WatermarkLogic.externalSlotName(spec.slots, spec.renderMode)
        for (node in spec.slots[slot].orEmpty()) {
            if (node.enabled) drawNode(node, RectF(0f, 0f, out.width.toFloat(), out.height.toFloat()), ctx)
        }
        if (slot == null) drawSimpleBottomCaption(canvas, RectF(sidePad.toFloat(), photoRect.bottom, (sidePad + photo.width).toFloat(), out.height.toFloat()), data, dp)
        return out
    }

    // ------------------------------------------------------------ Measurement & layout tree

    private fun isPhotoPlaceholder(node: LayoutNode): Boolean = node.id == "src_image_view"

    private fun measureInto(node: LayoutNode, rect: RectF, ctx: DrawContext, rects: IdentityHashMapCompat) {
        rects[node] = rect
        if (node.children.isNotEmpty()) layoutChildrenInto(node, rect, ctx, rects)
    }

    private fun measure(node: LayoutNode, parent: RectF, ctx: DrawContext): RectF {
        val dp = ctx.dp
        val contentW = contentWidth(node, ctx)
        val contentH = contentHeight(node, ctx)
        val w = resolveSize(node.width, parent.width(), contentW, dp)
        val h = resolveSize(node.height, parent.height(), contentH, dp)
        val g = node.layoutGravity + node.gravity
        val left = alignedLeft(g, parent.left, parent.right, w, node.marginLeft * dp, node.marginRight * dp)
        val top = alignedTop(g, parent.top, parent.bottom, h, node.marginTop * dp, node.marginBottom * dp)
        return RectF(left, top, left + w, top + h)
    }

    private fun measureSize(node: LayoutNode, availW: Float, availH: Float, ctx: DrawContext): SizeF {
        if (isPhotoPlaceholder(node)) return SizeF(ctx.photoW, ctx.photoH)
        val dp = ctx.dp
        val contentW = contentWidth(node, ctx)
        val contentH = contentHeight(node, ctx)
        val w = resolveSize(node.width, availW, contentW, dp)
        val h = resolveSize(node.height, availH, contentH, dp)
        return SizeF(w, h)
    }

    private fun layoutChildrenInto(node: LayoutNode, rect: RectF, ctx: DrawContext, rects: IdentityHashMapCompat) {
        val dp = ctx.dp
        val vertical = node.orientation == "vertical"
        val overlap = node.orientation == "overlap" || node.orientation == "none" || node.orientation.isBlank()
        if (!overlap) {
            val mainSize = if (vertical) rect.height() else rect.width()
            var sumMain = 0f
            for (c in node.children) {
                if (!c.enabled) continue
                val s = measureSize(c, rect.width(), rect.height(), ctx)
                sumMain += (if (vertical) s.height else s.width) + mainMargins(c, dp, vertical)
            }
            var cursor = if (vertical) rect.top else rect.left
            val parentG = (node.gravity + node.layoutGravity).map { it.lowercase(Locale.US) }
            if (!overlap) {
                val free = mainSize - sumMain
                if (free > 0f) {
                    if (parentG.any { it == "center" || it == "center_vertical" || it == "center_horizontal" }) cursor += free / 2f
                    else if ((vertical && "bottom" in parentG) || (!vertical && ("right" in parentG || "end" in parentG))) cursor += free
                }
            }
            val ordered = node.children.filter { it.enabled }
            for (child in ordered) {
                val size = measureSize(child, rect.width(), rect.height(), ctx)
                val cw = size.width
                val ch = size.height
                val ml = child.marginLeft * dp
                val mr = child.marginRight * dp
                val mt = child.marginTop * dp
                val mb = child.marginBottom * dp
                val cg = (child.layoutGravity + child.gravity).map { it.lowercase(Locale.US) }
                val hasMainAlign = if (vertical) "bottom" in cg else ("right" in cg || "end" in cg)

                val left: Float
                val top: Float
                if (vertical) {
                    left = alignedLeft(cg, rect.left, rect.right, cw, ml, mr)
                    top = if (hasMainAlign) alignedTop(cg, rect.top, rect.bottom, ch, mt, mb) else cursor + mt
                    if (!hasMainAlign) cursor = top + ch + mb
                } else {
                    top = alignedTop(cg, rect.top, rect.bottom, ch, mt, mb)
                    left = if (hasMainAlign) alignedLeft(cg, rect.left, rect.right, cw, ml, mr) else cursor + ml
                    if (!hasMainAlign) cursor = left + cw + mr
                }
                val childRect = RectF(left, top, left + cw, top + ch)
                rects[child] = childRect
                if (child.children.isNotEmpty()) layoutChildrenInto(child, childRect, ctx, rects)
            }
        } else {
            for (child in node.children) {
                if (!child.enabled) continue
                val size = measureSize(child, rect.width(), rect.height(), ctx)
                val cw = size.width
                val ch = size.height
                val ml = child.marginLeft * dp
                val mr = child.marginRight * dp
                val mt = child.marginTop * dp
                val mb = child.marginBottom * dp
                val cg = child.layoutGravity + child.gravity
                val left = alignedLeft(cg, rect.left, rect.right, cw, ml, mr)
                val top = alignedTop(cg, rect.top, rect.bottom, ch, mt, mb)
                val childRect = RectF(left, top, left + cw, top + ch)
                rects[child] = childRect
                if (child.children.isNotEmpty()) layoutChildrenInto(child, childRect, ctx, rects)
            }
        }
    }

    private fun mainMargins(node: LayoutNode, dp: Float, vertical: Boolean): Float =
        if (vertical) (node.marginTop + node.marginBottom) * dp else (node.marginLeft + node.marginRight) * dp

    private fun alignedLeft(g: List<String>, left: Float, right: Float, w: Float, ml: Float, mr: Float): Float {
        val lg = g.map { it.lowercase(Locale.US) }
        val isRight = ("right" in lg || "end" in lg) && "left" !in lg
        val isCenter = "center" in lg || "center_horizontal" in lg
        return when {
            isRight -> right - mr + minOf(ml, 0f) - w
            isCenter -> left + (right - left - w) / 2f + ml
            else -> left + ml
        }
    }

    private fun alignedTop(g: List<String>, top: Float, bottom: Float, h: Float, mt: Float, mb: Float): Float {
        val lg = g.map { it.lowercase(Locale.US) }
        val isBottom = "bottom" in lg && "top" !in lg
        val isCenter = "center" in lg || "center_vertical" in lg
        return when {
            isBottom -> bottom - mb + minOf(mt, 0f) - h
            isCenter -> top + (bottom - top - h) / 2f + mt
            else -> top + mt
        }
    }

    private fun contentWidth(node: LayoutNode, ctx: DrawContext): Float {
        if (isPhotoPlaceholder(node)) return ctx.photoW
        val w = rawContentWidth(node, ctx)
        val h = rawContentHeight(node, ctx)
        return if (isQuarterTurn(node.degree)) h else w
    }

    private fun contentHeight(node: LayoutNode, ctx: DrawContext): Float {
        if (isPhotoPlaceholder(node)) return ctx.photoH
        val w = rawContentWidth(node, ctx)
        val h = rawContentHeight(node, ctx)
        return if (isQuarterTurn(node.degree)) w else h
    }

    private fun isQuarterTurn(degree: Float): Boolean = (abs(degree) % 180f - 90f).let { abs(it) < 1f }

    private fun rawContentWidth(node: LayoutNode, ctx: DrawContext): Float = when (node.type) {
        NodeType.TEXT -> measureText(node, ctx)?.let { t ->
            val paint = buildTextPaint(node, ctx)
            t.lines().maxOfOrNull { paint.measureText(it) } ?: 0f
        } ?: 0f
        NodeType.IMAGE -> imageAspectSize(node, ctx)?.first ?: defaultIconSize(node, ctx, horizontal = true)
        else -> layoutContentWidth(node, ctx)
    }

    private fun rawContentHeight(node: LayoutNode, ctx: DrawContext): Float = when (node.type) {
        NodeType.TEXT -> measureText(node, ctx)?.let { t ->
            val paint = buildTextPaint(node, ctx)
            (paint.descent() - paint.ascent()) * t.lines().size
        } ?: 0f
        NodeType.IMAGE -> imageAspectSize(node, ctx)?.second ?: defaultIconSize(node, ctx, horizontal = false)
        else -> layoutContentHeight(node, ctx)
    }

    private fun defaultIconSize(node: LayoutNode, ctx: DrawContext, horizontal: Boolean): Float = when {
        horizontal -> (node.displayWidth ?: 0f).takeIf { it > 0f }?.times(ctx.dp)
            ?: (node.displayHeight ?: 24f).times(ctx.dp)
        else -> (node.displayHeight ?: 24f).times(ctx.dp)
    }

    private fun layoutContentWidth(node: LayoutNode, ctx: DrawContext): Float {
        val children = node.children.filter { it.enabled }
        if (children.isEmpty()) return 0f
        val dp = ctx.dp
        return when (node.orientation) {
            "vertical" -> children.maxOf { contentWidth(it, ctx) + (it.marginLeft + it.marginRight) * dp }
            "overlap", "none" -> children.maxOf { contentWidth(it, ctx) + maxOf(it.marginLeft, 0f) * dp }
            else -> children.sumOf {
                (contentWidth(it, ctx) + (it.marginLeft + it.marginRight) * dp).toDouble()
            }.toFloat()
        }
    }

    private fun layoutContentHeight(node: LayoutNode, ctx: DrawContext): Float {
        val children = node.children.filter { it.enabled }
        if (children.isEmpty()) return 0f
        return if (node.orientation == "vertical") {
            children.sumOf { (contentHeight(it, ctx) + (it.marginTop + it.marginBottom) * ctx.dp).toDouble() }.toFloat()
        } else if (node.orientation == "overlap" || node.orientation == "none") {
            children.maxOf { contentHeight(it, ctx) }
        } else {
            children.maxOf { contentHeight(it, ctx) + (it.marginTop + it.marginBottom) * ctx.dp }
        }
    }

    private fun isMainEndAligned(node: LayoutNode, vertical: Boolean): Boolean {
        val g = (node.layoutGravity + node.gravity).map { it.lowercase(Locale.US) }
        return if (vertical) "bottom" in g else ("right" in g || "end" in g)
    }

    private fun resolveSize(dim: Dim, parentSize: Float, contentSize: Float, dp: Float): Float = when (dim.kind) {
        DimKind.DP -> (dim.value ?: 0f) * dp
        DimKind.MATCH -> if (parentSize > 0f) parentSize else contentSize
        DimKind.PERCENT -> if (parentSize > 0f) parentSize * ((dim.value ?: 0f) / 100f) else contentSize
        DimKind.WRAP -> contentSize
    }.coerceAtLeast(0f)

    // ------------------------------------------------------------ Direct node drawing (overlay paths)

    private fun drawNode(node: LayoutNode, rect: RectF, ctx: DrawContext) {
        if (!node.enabled || node.id == "src_image_view") return
        drawNodeBody(node, rect, ctx, drawBackgrounds = !ctx.embedded)
        if (node.children.isEmpty()) return

        val dp = ctx.dp
        val vertical = node.orientation == "vertical"
        val overlap = node.orientation == "overlap" || node.orientation == "none" || node.orientation.isBlank()
        var cursor = if (vertical) rect.top else rect.left
        val parentG = (node.gravity + node.layoutGravity).map { it.lowercase(Locale.US) }
        if (!overlap) {
            val visible = node.children.filter { it.enabled }
            val sumMain = visible.sumOf { c ->
                val s = measureSize(c, rect.width(), rect.height(), ctx)
                ((if (vertical) s.height else s.width) + mainMargins(c, dp, vertical)).toDouble()
            }.toFloat()
            val free = (if (vertical) rect.height() else rect.width()) - sumMain
            if (free > 0f) {
                if (parentG.any { it == "center" || it == "center_vertical" || it == "center_horizontal" }) cursor += free / 2f
                else if ((vertical && "bottom" in parentG) || (!vertical && ("right" in parentG || "end" in parentG))) cursor += free
            }
        }

        for (child in node.children) {
            if (!child.enabled || child.id == "src_image_view") continue
            val size = measureSize(child, rect.width(), rect.height(), ctx)
            val cw = size.width
            val ch = size.height
            val ml = child.marginLeft * dp
            val mr = child.marginRight * dp
            val mt = child.marginTop * dp
            val mb = child.marginBottom * dp
            val cg = (child.layoutGravity + child.gravity).map { it.lowercase(Locale.US) }
            val hasMainAlign = if (vertical) "bottom" in cg else ("right" in cg || "end" in cg)

            val left: Float
            val top: Float
            if (overlap || hasMainAlign) {
                left = alignedLeft(cg, rect.left, rect.right, cw, ml, mr)
            } else {
                left = cursor + ml
            }
            if (overlap || vertical) {
                top = if (overlap) alignedTop(cg, rect.top, rect.bottom, ch, mt, mb)
                    else if (hasMainAlign) alignedTop(cg, rect.top, rect.bottom, ch, mt, mb)
                    else cursor + mt
            } else {
                top = alignedTop(cg, rect.top, rect.bottom, ch, mt, mb)
            }

            if (!overlap && !hasMainAlign) {
                cursor = if (vertical) top + ch + mb else left + cw + mr
            }
            drawNode(child, RectF(left, top, left + cw, top + ch), ctx)
        }
    }

    private fun drawNodeBody(node: LayoutNode, rect: RectF, ctx: DrawContext, drawBackgrounds: Boolean) {
        if (rect.width() <= 0f || rect.height() <= 0f) return
        if (drawBackgrounds) {
            backgroundColor(node, ctx.theme)?.let { c ->
                ctx.canvas.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c })
            }
        }
        when (node.type) {
            NodeType.TEXT -> drawText(node, rect, ctx)
            NodeType.IMAGE -> drawImage(node, rect, ctx)
            else -> Unit
        }
    }

    // ------------------------------------------------------------ Text

    private fun measureText(node: LayoutNode, ctx: DrawContext): String? =
        resolveText(node, ctx)?.takeIf { it.isNotBlank() }

    private fun buildTextPaint(node: LayoutNode, ctx: DrawContext): TextPaint {
        val font = node.fontRef?.let { ctx.spec.fonts[it] }
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (node.textSize ?: font?.size ?: 20f) * ctx.dp
            if (ctx.embedded) {
                color = Color.WHITE
                setShadowLayer(2f * ctx.dp, 0f, 1f * ctx.dp, Color.argb(190, 0, 0, 0))
            } else {
                val fromFont: String? = font?.let { f ->
                    f.colorByTheme[ctx.theme?.name] ?: f.color
                }
                val colorRef: String? = node.textColor ?: fromFont ?: ctx.theme?.foregroundAt(0)
                val parsed = parseColorRef(colorRef, ctx.theme) ?: Color.BLACK
                color = ensureContrast(parsed, backgroundColor(ctx.theme))
            }
            letterSpacing = font?.letterSpacing ?: 0f
            typeface(font?.fontFamily ?: "default")?.let { typeface = it }
        }
    }

    private fun backgroundColor(theme: ThemeSpec?): Int = parseColor(theme?.color) ?: Color.WHITE

    private fun ensureContrast(color: Int, bgColor: Int): Int {
        val fgLum = luminance(color)
        val bgLum = luminance(bgColor)
        return if (abs(fgLum - bgLum) < 0.18f) {
            if (bgLum > 0.5f) Color.BLACK else Color.WHITE
        } else color
    }

    private fun luminance(c: Int): Float {
        val r = Color.red(c) / 255f
        val g = Color.green(c) / 255f
        val b = Color.blue(c) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private fun parseColorRef(raw: String?, theme: ThemeSpec?): Int? {
        if (raw.isNullOrBlank()) return null
        if (raw.startsWith("@foreground=")) {
            val idx = raw.substringAfter("=").toIntOrNull()
            return parseColor(idx?.let { theme?.foregroundAt(it) })
        }
        return parseColor(raw)
    }

    private fun drawText(node: LayoutNode, rect: RectF, ctx: DrawContext) {
        val text = measureText(node, ctx) ?: return
        val paint = buildTextPaint(node, ctx)
        val gravity = (node.layoutGravity + node.gravity).map { it.lowercase(Locale.US) }
        paint.textAlign = when {
            ("right" in gravity || "end" in gravity) && "left" !in gravity -> Paint.Align.RIGHT
            "center" in gravity || "center_horizontal" in gravity -> Paint.Align.CENTER
            else -> Paint.Align.LEFT
        }
        val x = when (paint.textAlign) {
            Paint.Align.RIGHT -> rect.right
            Paint.Align.CENTER -> rect.centerX()
            else -> rect.left
        }
        val saved = ctx.canvas.save()
        if (abs(node.degree) > 0.5f) ctx.canvas.rotate(node.degree, rect.centerX(), rect.centerY())
        val lineHeight = paint.descent() - paint.ascent()
        val lines = text.lines()
        var baseline = rect.centerY() - lineHeight * lines.size / 2f - paint.ascent()
        for (line in lines) {
            if (line.isNotEmpty()) ctx.canvas.drawText(line, x, baseline, paint)
            baseline += lineHeight
        }
        ctx.canvas.restoreToCount(saved)
    }

    private fun resolveText(node: LayoutNode, ctx: DrawContext): String? {
        val d = ctx.data
        val raw = run {
            val tp = node.textParsed
            if (tp == null) {
                return@run when (node.id) {
                    "model" -> d.deviceModel
                    "time", "data" -> WatermarkLogic.formatTime(d.timeMillis)
                    else -> null
                }
            }
            when (tp.kind) {
                TextKind.MODEL -> when {
                    tp.fields.any { it.equals("versionName", true) } ->
                        WatermarkLogic.template(tp.template, listOf("versionName"), d) ?: d.appVersion.takeIf { it.isNotBlank() }
                    tp.template.isNotBlank() ->
                        WatermarkLogic.template(tp.template, tp.fields, d) ?: tp.template
                    else -> null
                }
                TextKind.TIME -> WatermarkLogic.formatTime(d.timeMillis, node.timeFormat ?: "yyyy.MM.dd HH:mm")
                TextKind.LOCATION -> d.location?.takeIf { it.isNotBlank() }
                TextKind.FILTER -> {
                    if (tp.template.isNotBlank()) {
                        WatermarkLogic.template(tp.template, tp.fields, d) ?: d.filterName
                    } else d.filterName
                }
                TextKind.CUSTOM -> null
                TextKind.LITERAL -> tp.template.takeIf { it.isNotBlank() }
                TextKind.EXIF -> {
                    if (tp.template.isNotBlank()) {
                        WatermarkLogic.template(tp.template, tp.fields, d) ?: buildExif(tp, d)
                    } else buildExif(tp, d)
                }
                TextKind.UNKNOWN -> null
            }
        } ?: return null
        val trimmed = raw.trim().takeIf { it.isNotBlank() } ?: return null
        return if (node.textUpper) trimmed.uppercase(Locale.US) else trimmed
    }

    private fun buildExif(tp: TextSpec, d: RenderData): String? = tp.fields.mapNotNull { field ->
        val v = WatermarkLogic.exifValue(field, d) ?: return@mapNotNull null
        when (field.lowercase(Locale.US)) {
            "focal" -> "${v}mm"
            "aperture" -> "f/$v"
            "speed", "shutter" -> "${v}s"
            "iso" -> "ISO $v"
            else -> v
        }
    }.takeIf { it.isNotEmpty() }?.joinToString("  ")

    // ------------------------------------------------------------ Images & brand logos

    private fun imageResName(node: LayoutNode, ctx: DrawContext): String? {
        if (node.logoForegroundIndex != null) {
            val brand = WatermarkLogic.brandKey(android.os.Build.MANUFACTURER) ?: return null
            if (brand == "xiaomi") {
                val variant = if (ctx.embedded) "white" else "black"
                return WatermarkLogic.brandLogoResource(ctx.spec.brandLogos, android.os.Build.MANUFACTURER, variant)
                    ?: ctx.spec.brandLogos["black"]
            }
            // Redmi / POCO have dedicated logos; never substitute a Xiaomi logo.
            val variant = if (ctx.embedded) "white" else "black"
            val specific = "wm_leica_1_${brand}_$variant"
            return if (resId(specific) != 0) specific else null
        }
        node.imageCandidates?.let { candidates ->
            val key = if (ctx.embedded) "black" else "white"
            return candidates[key] ?: candidates["white"] ?: candidates.values.firstOrNull()
        }
        return node.pathRes ?: node.imageRes
    }

    private fun imageAspectSize(node: LayoutNode, ctx: DrawContext): Pair<Float, Float>? {
        if (isPhotoPlaceholder(node)) return ctx.photoW to ctx.photoH
        val resName = imageResName(node, ctx) ?: return null
        val id = resId(resName)
        if (id == 0) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try { BitmapFactory.decodeResource(context.resources, id, opts) } catch (e: Exception) { return null }
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        val wantW = (node.displayWidth ?: 0f) * ctx.dp
        val wantH = (node.displayHeight ?: 0f) * ctx.dp
        return when {
            wantW > 0f && wantH > 0f -> wantW to wantH
            wantH > 0f -> (wantH * opts.outWidth / opts.outHeight) to wantH
            wantW > 0f -> wantW to (wantW * opts.outHeight / opts.outWidth)
            else -> {
                val h = (opts.outHeight.toFloat() * ctx.dp).coerceIn(8f * ctx.dp, 90f * ctx.dp)
                (h * opts.outWidth / opts.outHeight) to h
            }
        }
    }

    private fun drawImage(node: LayoutNode, rect: RectF, ctx: DrawContext) {
        val resName = imageResName(node, ctx) ?: return
        val id = resId(resName)
        if (id == 0) return
        try {
            val bmp = BitmapFactory.decodeResource(context.resources, id) ?: return
            try {
                if (bmp.width <= 0 || bmp.height <= 0) return
                val scale = min(rect.height() / bmp.height, rect.width() / bmp.width).coerceAtLeast(0f)
                val w = bmp.width * scale
                val h = bmp.height * scale
                val dst = RectF(rect.left, rect.centerY() - h / 2f, rect.left + w, rect.centerY() + h / 2f)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                if (node.logoForegroundIndex != null && !ctx.embedded) {
                    val tint = parseColor(ctx.theme?.foregroundAt(node.logoForegroundIndex)) ?: Color.BLACK
                    paint.colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
                } else if (node.logoForegroundIndex != null && ctx.embedded) {
                    paint.colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
                } else if (abs(node.degree) > 0.5f) {
                    val saved = ctx.canvas.save()
                    ctx.canvas.rotate(node.degree, rect.centerX(), rect.centerY())
                    ctx.canvas.drawBitmap(bmp, null, dst, paint)
                    ctx.canvas.restoreToCount(saved)
                    return
                }
                ctx.canvas.drawBitmap(bmp, null, dst, paint)
            } finally {
                bmp.recycle()
            }
        } catch (e: Exception) {
            DebugLog.log("Watermark", "image draw failed $resName: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    // ------------------------------------------------------------ Background & utils

    private fun drawBackground(canvas: Canvas, rect: RectF, theme: ThemeSpec?, photo: Bitmap) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when {
            theme?.gradient != null -> {
                val g = theme.gradient
                val colors = g.colors.mapNotNull { parseColorRef(it, theme) }.toIntArray()
                if (colors.size >= 2) {
                    val rad = Math.toRadians(g.angle.toDouble())
                    val dx = (Math.cos(rad) * rect.width()).toFloat()
                    val dy = (Math.sin(rad) * rect.height()).toFloat()
                    paint.shader = LinearGradient(rect.centerX() - dx / 2, rect.centerY() - dy / 2,
                        rect.centerX() + dx / 2, rect.centerY() + dy / 2, colors,
                        if (g.stops.size == colors.size) g.stops.toFloatArray() else null, Shader.TileMode.CLAMP)
                    canvas.drawRect(rect, paint)
                    paint.shader = null
                    return
                }
            }
            theme?.algo != null -> {
                drawBlurredBackground(canvas, rect, photo, theme.algo)
                return
            }
            theme?.imageRes != null -> {
                val id = resId(theme.imageRes)
                if (id != 0) {
                    val bmp = BitmapFactory.decodeResource(context.resources, id)
                    if (bmp != null) {
                        parseColorRef(theme.color, theme)?.let { canvas.drawColor(it) }
                        canvas.drawBitmap(bmp, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
                        bmp.recycle()
                        return
                    }
                }
            }
        }
        canvas.drawColor(parseColorRef(theme?.color, theme) ?: Color.WHITE)
    }

    private fun drawBlurredBackground(canvas: Canvas, rect: RectF, photo: Bitmap, algo: String) {
        val small = Bitmap.createScaledBitmap(photo, 24, 24, true)
        canvas.drawBitmap(small, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.drawRect(rect, Paint().apply {
            color = when {
                algo.contains("dark", true) -> Color.argb(150, 0, 0, 0)
                algo.contains("light", true) -> Color.argb(150, 255, 255, 255)
                else -> Color.argb(90, 0, 0, 0)
            }
        })
        small.recycle()
    }

    private fun resId(name: String): Int = context.resources.getIdentifier(name, "drawable", context.packageName)

    private fun parseColor(s: String?): Int? {
        if (s.isNullOrBlank()) return null
        val value = s.trim()
        return try {
            when {
                value.startsWith("#") -> Color.parseColor(value)
                value.startsWith("CE9238", true) || value.startsWith("E6A54F", true) || value.startsWith("F4CA32", true) ->
                    Color.parseColor("#$value")
                value.equals("white", true) || value.equals("white_shadow", true) -> Color.WHITE
                value.equals("black", true) -> Color.BLACK
                value.equals("transparent", true) -> Color.TRANSPARENT
                else -> null
            }
        } catch (e: Exception) { null }
    }
}
