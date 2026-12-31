package com.fanhua.camera.media.watermark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatermarkLogicTest {
    private val data = WatermarkRenderer.RenderData(
        deviceModel = "HUAWEI P60",
        appVersion = "1.2.3",
        timeMillis = 0L,
        focalLength = "23mm",
        aperture = "f/1.8",
        shutterSpeed = "1/100",
        iso = "ISO 200",
        location = null,
        filterName = "徕卡经典"
    )

    private fun node(id: String = "text") = LayoutNode(
        NodeType.TEXT, id, Dim.WRAP, Dim.WRAP, "horizontal",
        emptyList(), emptyList(), 0f, 0f, 0f, 0f, null, null, 0f,
        null, null, null, null, null, null, children = emptyList()
    )

    @Test
    fun `非小米设备绝不选择小米品牌图标`() {
        val candidates = mapOf("xiaomi" to "wm_xiaomi_black", "redmi" to "wm_redmi", "_fallback" to "wm_generic")
        assertNull(WatermarkLogic.brandKey("HUAWEI"))
        assertNull(WatermarkLogic.brandKey("samsung"))
        assertNull(WatermarkLogic.logoResource(candidates, "HUAWEI"))
        assertEquals("wm_xiaomi_black", WatermarkLogic.logoResource(candidates, "Xiaomi"))
        assertEquals("wm_redmi", WatermarkLogic.logoResource(candidates, "Redmi"))
        assertNull(WatermarkLogic.logoResource(mapOf("xiaomi" to "wm_xiaomi_black"), "OPPO"))

        val brandLogos = mapOf("white" to "wm_x_white", "black" to "wm_x_black")
        assertNull(WatermarkLogic.brandLogoResource(brandLogos, "HUAWEI", "black"))
        assertEquals("wm_x_black", WatermarkLogic.brandLogoResource(brandLogos, "Xiaomi", "black"))
    }

    @Test
    fun `内嵌模式覆盖任何规格的自然模式`() {
        assertEquals(RenderMode.OVERLAY, WatermarkLogic.effectiveRenderMode(RenderMode.OVERLAY, RenderMode.FRAME))
        assertEquals(RenderMode.FRAME, WatermarkLogic.effectiveRenderMode(null, RenderMode.FRAME))
        assertEquals(RenderMode.SIDE, WatermarkLogic.effectiveRenderMode(null, RenderMode.SIDE))
    }

    @Test
    fun `内嵌只选择照片内部槽位且保留多个槽位`() {
        val slots = linkedMapOf(
            "layout" to listOf(node()),
            "center_top" to listOf(node()),
            "bottom_middle" to listOf(node())
        )
        assertEquals(listOf("center_top", "bottom_middle"), WatermarkLogic.overlaySlotNames(slots))
    }

    @Test
    fun `朝向变体只选一个内嵌位置而仅layout槽位也能回退`() {
        val nineGrid = listOf("bottom_middle", "bottom_left", "bottom_right", "center_left", "center_middle", "center_right", "top_left", "top_middle", "top_right")
            .associateWith { listOf(node()) }
        assertEquals(listOf("bottom_middle"), WatermarkLogic.overlaySlotNames(nineGrid))

        val triplet = linkedMapOf("bottom" to listOf(node()), "center" to listOf(node()), "top" to listOf(node()))
        assertEquals(listOf("bottom"), WatermarkLogic.overlaySlotNames(triplet))

        val layoutOnly = mapOf("layout" to listOf(node()))
        assertEquals(listOf("layout"), WatermarkLogic.overlaySlotNames(layoutOnly))
        assertEquals("layout", WatermarkLogic.externalSlotName(layoutOnly, RenderMode.FRAME))
    }

    @Test
    fun `模板不重复单位且保留文字标签`() {
        assertEquals("23mm  ISO 200", WatermarkLogic.template("{focal}mm  ISO {iso}", listOf("focal", "iso"), data))
        assertEquals("f/1.8  1/100s", WatermarkLogic.template("f/{aperture}  {speed}s", listOf("aperture", "speed"), data))
    }

    @Test
    fun `缺失曝光字段不留下残缺标签`() {
        assertNull(WatermarkLogic.template("f/{aperture}", listOf("aperture"), data.copy(aperture = null)))
        assertNull(WatermarkLogic.template("{focal}mm", listOf("focal"), data.copy(focalLength = null)))
    }

    @Test
    fun `字面换行模板得到真正多行文本`() {
        val result = WatermarkLogic.template("{filter}\\n{model}", listOf("filter", "model"), data)
        assertEquals("徕卡经典\nHUAWEI P60", result)
        assertTrue(result!!.lines().size == 2)
    }

    @Test
    fun `layoutGravity 被独立解析且 literal value 被读取`() {
        val spec = WatermarkRepository {
            """{"groups":{},"watermarks":{"x":{"id":"x","slots":{"bottom":[{"type":"TextView","layoutGravity":["right","center_vertical"],"textParsed":{"kind":"literal","value":"F"}}]}}}}"""
        }.spec("x")!!
        val item = spec.slots["bottom"]!![0]
        assertEquals(listOf("right", "center_vertical"), item.layoutGravity)
        assertEquals("F", item.textParsed?.template)
    }
}
