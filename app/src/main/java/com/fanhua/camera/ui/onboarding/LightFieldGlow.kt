package com.fanhua.camera.ui.onboarding

import android.graphics.RuntimeShader
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas as BitmapCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.haooz.softglass.platform.isRuntimeShaderEffectSupported
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 开场暖色网格光场 + 径向波纹扩散 + 底部圆形玻璃按钮的焦散投影。
 *
 * 移植自 Pexiov（https://github.com/Rinrroy/Pexiov）开场的 ActivationGlow / GlowMesh（AGPL-3.0）。
 * Android 13 以下或不支持 AGSL 的设备自动退回纯位图网格绘制，功能不受影响。
 */
@Composable
internal fun LightFieldGlow(
    motion: IntroMotion,
    diameter: Dp,
    bottom: Dp,
    modifier: Modifier = Modifier
) {
    val engine = remember { GlowEngine() }
    val postLayer = rememberGraphicsLayer()
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos { frame = it }
    }
    Canvas(modifier) {
        engine.drawField(
            scope = this,
            postLayer = postLayer,
            frame = frame,
            motion = motion,
            diameter = diameter.toPx(),
            buttonY = size.height - bottom.toPx()
        )
    }
}

private const val LOW_RES_SCALE = 0.3f

private class GlowEngine {
    private val springOn = SpringSkia(0.018f, 0.19000006f)
    private val springGlow = SpringSkia(0.027f, 0.31937504f)
    private val lights = Array(8) { FloatArray(2) }
    private var chipRotation = 0f
    private val lightXBias = floatArrayOf(
        0.014157542f, 0.059622217f, 0.43998376f, 0.17611521f,
        0.090856686f, 0.12005536f, 0.0061947918f, -0.009828722f,
    )
    private val lightXScale = floatArrayOf(
        0.9861065f, 0.9450211f, 0.69757277f, 0.85146916f,
        0.9174249f, 0.8930299f, 0.99426275f, 0.99026734f,
    )
    private val chipRandomOffset = floatArrayOf(
        -80.79679f, -151.77667f, 289.53015f, 133.59625f, 152.01352f, 90.91115f,
        -256.38846f, 78.98083f, 230.8243f, -136.37402f, -38.153152f, 159.89685f,
        -13.360941f, -157.33534f, -135.0559f, -84.44102f, -200.09569f, -8.089579f,
        238.59375f, 245.52487f, -263.6614f, 242.79184f, 2.7137518f, 9.775186f,
    )

    private val paletteHex = arrayOf(
        arrayOf("#F2C94C", "#F2C94C", "#F2C94C", "#FFE2B8", "#F2C94C", "#F2C94C", "#F2C94C", "#FFE2B8"),
        arrayOf("#F0A48B", "#F0A48B", "#F0A48B", "#F7C3AE", "#F0A48B", "#F0A48B", "#F0A48B", "#F7C3AE"),
        arrayOf("#FFAD5B", "#FFAD5B", "#FFAD5B", "#FFD2C6", "#FFAD5B", "#FFAD5B", "#FFAD5B", "#FFD2C6"),
        arrayOf("#D97757", "#D97757", "#D97757", "#F0A48B", "#D97757", "#D97757", "#D97757", "#F0A48B"),
    )
    private val labPalettes: Array<Array<FloatArray>> = Array(paletteHex.size) { p ->
        Array(8) { i -> rgb2lab(hex2rgb(paletteHex[p][i])) }
    }
    private val currentLab = Array(8) { labPalettes[0][it].copyOf() }
    private val fromLab = Array(8) { labPalettes[0][it].copyOf() }
    private val targetLab = Array(8) { labPalettes[0][it].copyOf() }
    private val transStart = FloatArray(8) { -10f }
    private val phaseOffsets = FloatArray(8) {
        val v = sin(it * 311.7 + 3.1) * 43758.5453
        ((v - floor(v)) * 0.7).toFloat()
    }
    private var paletteIndex = 0
    private var colorTime = 0f
    private val lightColors = Array(8) { lab2rgb(currentLab[it]) }

    private var postTime = 0f
    private var postTimeDir = 1f
    private var lastNano = 0L
    private var physicsFrames = 0f
    private var meshAnimTime = 0f
    private val meshPositions = Array(20) { FloatArray(2) }
    private val mesh = GlowMesh()
    private val meshPaint = Paint().apply { color = Color.White }
    private var field: ImageBitmap? = null
    private var fieldCanvas: BitmapCanvas? = null

    private var settingFromLab: Array<FloatArray>? = null
    private val settingTargetLab = rgb2lab(floatArrayOf(1f, 0.955f, 0.925f))

    private val postShader = if (isRuntimeShaderEffectSupported()) {
        runCatching { RuntimeShader(POST_SHADER) }.getOrNull()
    } else null

    fun drawField(
        scope: DrawScope,
        postLayer: GraphicsLayer,
        frame: Long,
        motion: IntroMotion,
        diameter: Float,
        buttonY: Float,
    ) = with(scope) {
        if (size.isEmpty()) return@with
        val w = max(1, (size.width * LOW_RES_SCALE).roundToInt())
        val h = max(1, (size.height * LOW_RES_SCALE).roundToInt())
        val bitmap = field?.takeIf { it.width == w && it.height == h } ?: ImageBitmap(w, h).also {
            field = it
            fieldCanvas = BitmapCanvas(it)
        }
        tick(frame, motion)
        mesh.update(meshPositions, w, h, lights, lightColors, springGlow.value, 15f)
        fieldCanvas?.drawVertices(mesh.vertices, BlendMode.Modulate, meshPaint)
        val canvas = drawContext.canvas.nativeCanvas
        if (postShader == null || !canvas.isHardwareAccelerated) {
            drawImage(bitmap, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
        } else {
            postShader.setInputShader("uMeshGradient", ImageShader(bitmap))
            updateUniforms(postShader, w, h, motion, diameter, buttonY)
            postLayer.compositingStrategy = CompositingStrategy.Offscreen
            postLayer.record(size = IntSize(w, h)) {
                drawRect(ShaderBrush(postShader))
            }
            scale(size.width / w, size.height / h, pivot = Offset.Zero) { drawLayer(postLayer) }
        }
    }

    private fun tick(now: Long, state: IntroMotion) {
        val dt = if (lastNano == 0L) 0f else ((now - lastNano) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastNano = now
        updateMesh(dt, state.lightProgress)
        update(dt)
        val blend = state.settingProgress.coerceIn(0f, 1f)
        if (blend > 0.0005f) {
            if (settingFromLab == null) settingFromLab = Array(8) { currentLab[it].copyOf() }
            val from = settingFromLab
            for (i in 0 until 8) {
                for (c in 0 until 3) {
                    currentLab[i][c] = from!![i][c] + (settingTargetLab[c] - from[i][c]) * blend
                }
                System.arraycopy(lab2rgb(currentLab[i]), 0, lightColors[i], 0, 3)
            }
        } else {
            if (settingFromLab != null) {
                for (i in 0 until 8) {
                    System.arraycopy(currentLab[i], 0, fromLab[i], 0, 3)
                    System.arraycopy(currentLab[i], 0, targetLab[i], 0, 3)
                    transStart[i] = colorTime
                }
                settingFromLab = null
            }
            for (i in 0 until 8) {
                val t = ((colorTime - transStart[i]) / 3f).coerceIn(0f, 1f)
                for (c in 0 until 3) {
                    currentLab[i][c] = fromLab[i][c] + (targetLab[i][c] - fromLab[i][c]) * t
                }
                System.arraycopy(lab2rgb(currentLab[i]), 0, lightColors[i], 0, 3)
            }
        }
    }

    private fun updateMesh(dt: Float, lightProgress: Float) {
        if (lightProgress <= 0f) {
            for (i in 0 until 20) {
                meshPositions[i][0] = MESH_POINTS[i][0]
                meshPositions[i][1] = MESH_POINTS[i][1]
            }
        } else {
            meshAnimTime += dt * 0.8f
            for (i in 0 until 20) {
                val d = MESH_SPEEDS[i] * meshAnimTime + i
                meshPositions[i][0] = MESH_POINTS[i][0] + MESH_OFFSETS[i][0] * cos(d) * lightProgress
                meshPositions[i][1] = MESH_POINTS[i][1] + MESH_OFFSETS[i][1] * sin(d) * lightProgress
            }
        }
    }

    private fun updateUniforms(shader: RuntimeShader, lowW: Int, lowH: Int, state: IntroMotion, size: Float, buttonY: Float) {
        val fs = LOW_RES_SCALE
        shader.setFloatUniform("uResolution", lowW.toFloat(), lowH.toFloat())
        shader.setFloatUniform("uTime", postTime)
        shader.setFloatUniform("uRippleMaskProgress", state.rippleProgress)
        shader.setFloatUniform("uRippleMaskOpacity", state.rippleOpacity)
        shader.setFloatUniform("uRippleMaskCenter", lowW * 0.5f, lowH * state.waveCenterY)
        shader.setFloatUniform("uWaveProgress", state.waveProgress)
        shader.setFloatUniform("uWaveOpacity", state.waveOpacity)
        shader.setFloatUniform("uWaveCenter", lowW * 0.5f, lowH * state.waveCenterY)

        val half = size * fs / 2f
        shader.setFloatUniform("uBtnCenter", lowW * 0.5f, buttonY * fs)
        shader.setFloatUniform("uBtnHalfSize", half, half)
        shader.setFloatUniform("uBtnRadius", half)
        shader.setFloatUniform("uShadowOpacity", if (size > 0f) state.buttonAlpha else 0f)
        shader.setFloatUniform("uShadowColor", lightColors[0])
        val diameter = half * 2f
        shader.setFloatUniform("uDropSpread", diameter * 0.155f)
        shader.setFloatUniform("uDropBlur", diameter * 0.057f)
        shader.setFloatUniform("uDropOffset", diameter * 0.3f, diameter * 0.3f)
        shader.setFloatUniform("uDropScale", 1f)
        shader.setFloatUniform("uDropOpacity", 0.5f)
        shader.setFloatUniform("uCausticSpread", 0f)
        shader.setFloatUniform("uCausticBlur", diameter * 0.09f)
        shader.setFloatUniform("uCausticOffset", diameter * 0.3f, diameter * 0.3f)
        shader.setFloatUniform("uCausticScale", 1f)
        shader.setFloatUniform("uCausticOpacity", 1f)
    }

    private fun update(dt: Float) {
        physicsFrames += 60f * dt
        while (physicsFrames >= 1f) {
            updateSpring(springOn, 1f)
            updateSpring(springGlow, (6f * springOn.curVelocity).coerceIn(0f, 1.3f))
            chipRotation += 0.7f / 60f
            finalizeLightPositions()
            physicsFrames -= 1f
        }
        if (dt > 0f) {
            colorTime += dt * 0.8f
            if (settingFromLab == null && colorTime >= 3f) updatePaletteCycling()
            postTime += dt * postTimeDir
            if (postTime >= 2f) {
                postTime = 2f
                postTimeDir = -1f
            } else if (postTime <= 0f) {
                postTime = 0f
                postTimeDir = 1f
            }
        }
    }

    private fun updatePaletteCycling() {
        val next = ((floor((colorTime - 3f) / 3f).toInt()) + 1) % labPalettes.size
        if (next == paletteIndex) return
        paletteIndex = next
        for (i in 0 until 8) {
            System.arraycopy(currentLab[i], 0, fromLab[i], 0, 3)
            System.arraycopy(labPalettes[next][i], 0, targetLab[i], 0, 3)
            transStart[i] = colorTime + phaseOffsets[i] * 3f
        }
    }

    private fun updateSpring(s: SpringSkia, target: Float) {
        val value = s.value
        val amount = s.springAmount
        val f4 = ((1f - amount) * value) + (target * amount) - value
        if (f4 == 0f) return
        val velocity = s.curVelocity
        val maxAccel = s.maxAcceleration
        val diff = f4 - velocity
        val f8 = when {
            diff > maxAccel -> velocity + maxAccel
            diff < -maxAccel -> velocity - maxAccel
            else -> f4
        }
        s.curVelocity = f8
        val applied = if (f4 >= 0f) {
            if (f4 < f8) s.curVelocity = f4
            f8
        } else {
            if (f8 < f4) s.curVelocity = f4
            f8
        }
        s.value = value + applied
    }

    private fun finalizeLightPositions() {
        val g1 = FloatArray(2)
        val g2 = FloatArray(2)
        var i = 0
        var lightIndex = 0
        while (i < 24 && lightIndex < 8) {
            val f4 = chipRotation * 0.05f
            val n1 = noise2Final(i - 8.5f, chipRandomOffset[i] + f4, g1, g2)
            val n2 = noise2Final(i + 1 - 8.5f, chipRandomOffset[i + 1] + f4, g1, g2)
            val n3 = noise2Final(i + 2 - 8.5f, chipRandomOffset[i + 2] + f4, g1, g2)
            val a = n1 * 12.56637f
            val b = n2 * 12.56637f
            val c = n3 * 12.56637f
            val sinA = sin(a)
            val sinB = sin(b)
            val cosA = cos(a)
            val cosB = cos(b)
            val sinC = sin(c)
            val cosC = ((-sinB) * sinC * sinA) + (cos(c) * cosB)
            val x = (cosC - lightXBias[lightIndex]) * lightXScale[lightIndex]
            val y = -cosA * sinC
            lights[lightIndex][0] = x * 0.3f * 0.9f
            lights[lightIndex][1] = (if (lightIndex <= 3) 0.22f * y + 0.35f else 0.1f * y - 0.31f) * 0.9f
            lightIndex++
            i += 3
        }
    }

    private companion object {
        val MESH_POINTS = arrayOf(
            floatArrayOf(-0.09f, -0.02f), floatArrayOf(0.4f, -0.03f), floatArrayOf(0.72f, -0.04f), floatArrayOf(1.09f, -0.04f),
            floatArrayOf(-0.09f, 0.26f), floatArrayOf(0.33f, 0.32f), floatArrayOf(0.72f, 0.36f), floatArrayOf(1.09f, 0.25f),
            floatArrayOf(-0.09f, 0.5f), floatArrayOf(0.33f, 0.66f), floatArrayOf(0.71f, 0.65f), floatArrayOf(1.09f, 0.5f),
            floatArrayOf(-0.09f, 0.8f), floatArrayOf(0.29f, 0.87f), floatArrayOf(0.82f, 0.85f), floatArrayOf(1.09f, 0.75f),
            floatArrayOf(-0.09f, 1.06f), floatArrayOf(0.4f, 1.06f), floatArrayOf(0.72f, 1.05f), floatArrayOf(1.09f, 1.06f),
        )
        val MESH_OFFSETS = arrayOf(
            floatArrayOf(0f, 0f), floatArrayOf(0.1f, 0f), floatArrayOf(0f, 0f), floatArrayOf(0f, 0f),
            floatArrayOf(0f, 0.09f), floatArrayOf(0.15f, 0.14f), floatArrayOf(0.13f, 0.13f), floatArrayOf(0f, 0f),
            floatArrayOf(0f, 0.09f), floatArrayOf(0.1f, 0.09f), floatArrayOf(0.08f, 0.1f), floatArrayOf(0f, 0f),
            floatArrayOf(0f, 0f), floatArrayOf(0.1f, 0f), floatArrayOf(0f, 0f), floatArrayOf(0f, 0f),
            floatArrayOf(0f, 0f), floatArrayOf(0f, 0f), floatArrayOf(0f, 0f), floatArrayOf(0f, 0f),
        )
        val MESH_SPEEDS = floatArrayOf(
            1f, 1f, 1f, 1f, 1f, 0.8f, 1f, 1f, 1f, -1f,
            1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f,
        )
        val PERM = intArrayOf(
            151, 160, 137, 91, 90, 15, 131, 13, 201, 95, 96, 53, 194, 233, 7, 225,
            140, 36, 103, 30, 69, 142, 8, 99, 37, 240, 21, 10, 23, 190, 6, 148,
            247, 120, 234, 75, 0, 26, 197, 62, 94, 252, 219, 203, 117, 35, 11, 32,
            57, 177, 33, 88, 237, 149, 56, 87, 174, 20, 125, 136, 171, 168, 68, 175,
            74, 165, 71, 134, 139, 48, 27, 166, 77, 146, 158, 231, 83, 111, 229, 122,
            60, 211, 133, 230, 220, 105, 92, 41, 55, 46, 245, 40, 244, 102, 143, 54,
            65, 25, 63, 161, 1, 216, 80, 73, 209, 76, 132, 187, 208, 89, 18, 169,
            200, 196, 135, 130, 116, 188, 159, 86, 164, 100, 109, 198, 173, 186, 3, 64,
            52, 217, 226, 250, 124, 123, 5, 202, 38, 147, 118, 126, 255, 82, 85, 212,
            207, 206, 59, 227, 47, 16, 58, 17, 182, 189, 28, 42, 223, 183, 170, 213,
            119, 248, 152, 2, 44, 154, 163, 70, 221, 153, 180, 155, 167, 43, 172, 9,
            129, 22, 39, 253, 19, 98, 108, 110, 79, 113, 224, 232, 178, 185, 112, 104,
            218, 246, 97, 228, 251, 34, 242, 193, 238, 210, 144, 12, 191, 179, 162, 241,
            81, 51, 145, 235, 249, 14, 239, 107, 49, 192, 214, 31, 181, 199, 106, 157,
            184, 84, 204, 176, 115, 121, 50, 45, 127, 4, 150, 254, 138, 236, 205, 93,
            222, 114, 67, 29, 24, 72, 243, 141, 128, 195, 78, 66, 215, 61, 156, 180,
        )
        val PERM512 = IntArray(512) { PERM[it and 255] }

        fun noise2Final(f: Float, f2: Float, g1: FloatArray, g2: FloatArray): Float {
            val i = f.toInt() - if (f <= 0.0) 1 else 0
            val j = f2.toInt() - if (f2 <= 0.0) 1 else 0
            val fx = f - i
            val fy = f2 - j
            val x1 = fx - 1f
            val y1 = fy - 1f
            val u = fx * fx * fx * (fx * (fx * 6f - 15f) + 10f)
            val v = fy * fy * fy * (fy * (fy * 6f - 15f) + 10f)
            val p = PERM512
            val pi = p[j and 255]
            val ii = i and 255
            val lo1 = p[pi + ii]
            val hi1 = p[(pi + ii + 1) and 255]
            val pj = p[(j + 1) and 255]
            val lo2 = p[ii + pj]
            val hi2 = p[(ii + 1 + pj) and 255]
            calcGrad(lo1, hi1, fx, fy, x1, y1, g1, false)
            calcGrad(lo2, hi2, fx, fy, x1, y1, g2, true)
            val low = g1[1] + (g2[1] - g1[1]) * v
            val high = g1[0] + (g2[0] - g1[0]) * v
            return (low + u * (high - low)) * 0.507f
        }

        fun calcGrad(lo: Int, hi: Int, fx: Float, fy: Float, x1: Float, y1: Float, out: FloatArray, second: Boolean) {
            val b4 = lo and 4
            val b2 = lo and 2
            val b1 = lo and 1
            val h4 = hi and 4
            val h2 = hi and 2
            val h1 = hi and 1
            val edge = if (second) y1 else fy
            var f5 = if (b4 != 0) x1 else edge
            var f6 = if (h4 != 0) fx else edge
            var f3 = x1
            var f = fx
            if (b4 != 0) f3 = edge
            if (h4 != 0) f = edge
            val f7 = if (b2 != 0) -2f else 2f
            val f8 = if (h2 != 0) -2f else 2f
            if (b1 != 0) f3 = -f3
            if (h1 != 0) f = -f
            out[0] = f7 * f5 + f3
            out[1] = f8 * f6 + f
        }
    }
}

private class SpringSkia(val maxAcceleration: Float, val springAmount: Float) {
    var value = 0f
    var curVelocity = 0f
}

private class GlowMesh {
    private val segments = 12
    private val columns = 3 * segments + 1
    private val rows = 4 * segments + 1
    val vertices: Vertices
    private val weight = FloatArray(segments + 1) { i ->
        val t = i.toFloat() / segments
        t * t * (3f - 2f * t)
    }

    init {
        val points = List(columns * rows) { Offset.Zero }
        val indices = buildList {
            for (y in 0 until rows - 1) {
                for (x in 0 until columns - 1) {
                    val i = y * columns + x
                    add(i); add(i + 1); add(i + columns)
                    add(i + columns); add(i + 1); add(i + columns + 1)
                }
            }
        }
        vertices = Vertices(VertexMode.Triangles, points, points, List(points.size) { Color.White }, indices)
    }

    fun update(
        control: Array<FloatArray>,
        width: Int,
        height: Int,
        lights: Array<FloatArray>,
        colors: Array<FloatArray>,
        power: Float,
        lightness: Float,
    ) {
        val brightness = 1f + power * 0.25f
        val gain = 0.75f + 0.025f * lightness
        for (y in 0 until rows) {
            val row = (y / segments).coerceAtMost(3)
            val v = y - row * segments
            val ty = weight[v]
            val dy = (v.toFloat() / segments - ty) / 4f
            val lightY = 0.5f - y.toFloat() / (rows - 1)
            for (x in 0 until columns) {
                val col = (x / segments).coerceAtMost(2)
                val u = x - col * segments
                val tx = weight[u]
                val dx = (u.toFloat() / segments - tx) / 3f
                val corner = row * 4 + col
                val a = control[corner]
                val b = control[corner + 1]
                val c = control[corner + 4]
                val d = control[corner + 5]
                val index = y * columns + x
                val px = mix(mix(a[0], b[0], tx), mix(c[0], d[0], tx), ty) + dx
                val py = mix(mix(a[1], b[1], tx), mix(c[1], d[1], tx), ty) + dy
                vertices.positions[2 * index] = px * width
                vertices.positions[2 * index + 1] = (1f - py) * height
                val lightX = x.toFloat() / (columns - 1) - 0.5f
                vertices.colors[index] = lightColor(lightX, lightY, lights, colors, brightness, gain)
            }
        }
    }

    private fun lightColor(
        x: Float, y: Float, lights: Array<FloatArray>, colors: Array<FloatArray>,
        brightness: Float, gain: Float,
    ): Int {
        var r = 0.949f
        var g = 0.961f
        var b = 0.984f
        for (i in lights.indices) {
            val dx = lights[i][0] - x
            val dy = lights[i][1] - y
            val dist2 = dx * dx + dy * dy
            if (dist2 >= 0.25f) continue
            val t = 1f - 2f * sqrt(dist2)
            val s = t * t * (3f - 2f * t)
            r = mix(r, colors[i][0], s)
            g = mix(g, colors[i][1], s)
            b = mix(b, colors[i][2], s)
        }
        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        fun channel(value: Float) = (mix(luma, value, brightness) * gain * 255f).roundToInt().coerceIn(0, 255)
        return (0xff shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
    }

    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
}

private val WHITE = floatArrayOf(95.047f, 100f, 108.883f)

private fun hex2rgb(hex: String): FloatArray = floatArrayOf(
    hex.substring(1, 3).toInt(16) / 255f,
    hex.substring(3, 5).toInt(16) / 255f,
    hex.substring(5, 7).toInt(16) / 255f,
)

private fun linearize(f: Float): Float =
    if (f > 0.04045f) ((f + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat() else f / 12.92f

private fun delinearize(f: Float): Float =
    if (f > 0.0031308f) f.toDouble().pow(0.4166666666666667).toFloat() * 1.055f - 0.055f else f * 12.92f

private fun labF(f: Float): Float =
    if (f > 0.008856f) f.toDouble().pow(1.0 / 3.0).toFloat() else f * 7.787f + 0.13793103f

private fun labFInv(f: Float): Float {
    val f2 = f * f * f
    return if (f2 > 0.008856f) f2 else (f - 0.13793103f) / 7.787f
}

private fun rgb2lab(rgb: FloatArray): FloatArray {
    val r = linearize(rgb[0]) * 100f
    val g = linearize(rgb[1]) * 100f
    val b = linearize(rgb[2]) * 100f
    val x = 0.4124f * r + 0.3576f * g + 0.1805f * b
    val y = 0.2126f * r + 0.7152f * g + 0.0722f * b
    val z = 0.0193f * r + 0.1192f * g + 0.9505f * b
    val fx = labF(x / WHITE[0])
    val fy = labF(y / WHITE[1])
    val fz = labF(z / WHITE[2])
    return floatArrayOf(116f * fy - 16f, (fx - fy) * 500f, (fy - fz) * 200f)
}

private fun lab2rgb(lab: FloatArray): FloatArray {
    val fy = (lab[0] + 16f) / 116f
    val fx = lab[1] / 500f + fy
    val fz = fy - lab[2] / 200f
    val x = labFInv(fx) * WHITE[0] / 100f
    val y = labFInv(fy) * WHITE[1] / 100f
    val z = labFInv(fz) * WHITE[2] / 100f
    return floatArrayOf(
        min(1f, max(0f, delinearize(3.2406f * x + (-1.5372f) * y + (-0.4986f) * z))),
        min(1f, max(0f, delinearize((-0.9689f) * x + 1.8758f * y + 0.0415f * z))),
        min(1f, max(0f, delinearize(0.0557f * x + (-0.204f) * y + 1.057f * z))),
    )
}

private const val POST_SHADER = """
uniform shader uMeshGradient;
uniform float2 uResolution;
uniform float  uTime;
uniform float  uRippleMaskProgress;
uniform float  uRippleMaskOpacity;
uniform float2 uRippleMaskCenter;
uniform float  uWaveProgress;
uniform float  uWaveOpacity;
uniform float2 uWaveCenter;
uniform float2 uBtnCenter;
uniform float2 uBtnHalfSize;
uniform float  uBtnRadius;
uniform float  uShadowOpacity;
uniform float3 uShadowColor;
uniform float  uDropSpread;
uniform float  uDropBlur;
uniform float2 uDropOffset;
uniform float  uDropScale;
uniform float  uDropOpacity;
uniform float  uCausticSpread;
uniform float  uCausticBlur;
uniform float2 uCausticOffset;
uniform float  uCausticScale;
uniform float  uCausticOpacity;

half luminance(half3 color) { return dot(color, half3(0.2126, 0.7152, 0.0722)); }

half calculateRippleMask(float2 xy, float2 center, float2 resolution, half progress, half opacity) {
    float2 rippleScale = float2(1.0, 0.95);
    half dist = half(length((xy - center) * rippleScale));
    float maxRadius = 0.0;
    maxRadius = max(maxRadius, length((float2(0.0, 0.0) - center) * rippleScale));
    maxRadius = max(maxRadius, length((float2(resolution.x, 0.0) - center) * rippleScale));
    maxRadius = max(maxRadius, length((float2(0.0, resolution.y) - center) * rippleScale));
    maxRadius = max(maxRadius, length((resolution - center) * rippleScale));
    half width = half(maxRadius);
    half u = mix(-width * 0.5, half(maxRadius), progress);
    half b = 1.0 - smoothstep(0.0, 1.0, (dist - u) / width);
    return b * opacity;
}

half calculateRippleWave(float2 xy, float2 center, float2 resolution, half progress, half opacity) {
    float2 rippleScale = float2(1.0, 0.95);
    half dist = half(length((xy - center) * rippleScale));
    float maxRadius = length((float2(resolution.x, 0.0) - center) * rippleScale);
    half radius = mix(half(0.0), half(maxRadius), progress);
    half waveDist = abs(dist - radius);
    half halo = exp(-pow(waveDist / half(60.0), half(2.0)));
    return min(halo, half(1.0)) * opacity;
}

float hash2D(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.13);
    p3 += dot(p3, p3.yzx + 3.333);
    return fract((p3.x + p3.y) * p3.z);
}

float valueNoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash2D(i);
    float b = hash2D(i + float2(1.0, 0.0));
    float c = hash2D(i + float2(0.0, 1.0));
    float d = hash2D(i + float2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbmNoise(float2 p) {
    float v = 0.5 * valueNoise(p);
    p *= 2.01;
    v += 0.25 * valueNoise(p);
    return v * 1.333;
}

half boxSdf(half2 p, half2 b, half r) {
    half2 d = abs(p) - b + r;
    return min(max(d.x, d.y), 0.0) + length(max(d, half2(0.0))) - r;
}

half drawInnerGlow(half d, half strength) { return clamp(exp(d * strength) * step(d, 0.0), 0.0, 1.0); }
half buttonSdf(half2 xy, half2 center, half2 halfSize, half radius) { return boxSdf(xy - center, halfSize, radius); }
half sdfExpFalloff(half sdf, half blurWidth) { return exp(-max(sdf, 0.0) / max(blurWidth, 0.001)); }

half4 drawSoftShadow(float2 xy, float2 center, float2 halfSize, float radius,
                     float spread, float blur, float2 offset,
                     float opacity, half3 tint, float scale, float maxDispersion) {
    float2 scaledHalf = halfSize * scale;
    float scaledRadius = min(max(radius * scale, 1.0), min(scaledHalf.x, scaledHalf.y));
    half baseSdf = buttonSdf(half2(xy), half2(center), half2(scaledHalf), half(scaledRadius));
    half outsideMask = smoothstep(-1.0, 1.0, baseSdf);
    float energy = scaledRadius / (scaledRadius + max(blur, 1.0) * 0.01);
    float2 offsetCenter = center + offset;
    float2 dir = offsetCenter - center;
    float dirLen = length(dir);
    dir = dirLen > 0.0001 ? dir / dirLen : float2(0.0, -1.0);
    float2 p = xy - offsetCenter;
    float drift01 = clamp((dot(p, dir) + scaledRadius) / max(2.0 * scaledRadius, 0.001), 0.0, 1.0);
    float dispersion = mix(1.0, maxDispersion, drift01);
    float dispersionEnergy = 1.0 / mix(1.0, 2.0, drift01);
    float shapeScale = 1.0 - clamp(blur / max(scaledRadius, 1.0) * 4.0, 0.0, 1.0);
    float2 shrunkHalf = max(scaledHalf * shapeScale, float2(0.0));
    float shrunkR = max(1.0, scaledRadius * shapeScale);
    half sdf = (buttonSdf(half2(xy), half2(offsetCenter), half2(shrunkHalf), half(shrunkR)) - half(spread)) / half(dispersion);
    half alpha = sdfExpFalloff(sdf, half(blur)) * outsideMask * half(opacity) * half(energy) * half(dispersionEnergy);
    return half4(tint * alpha, alpha);
}

half4 blendNormal(half4 src, half4 dst) {
    return half4(src.rgb + dst.rgb * (1.0 - src.a), src.a + dst.a * (1.0 - src.a));
}
half4 blendScreen(half4 src, half4 dst) {
    return half4(1.0 - (1.0 - src.rgb) * (1.0 - dst.rgb), src.a + dst.a * (1.0 - src.a));
}

half4 main(float2 fragCoord) {
    float2 xy = fragCoord;
    float2 fieldRes = uResolution;
    float2 uv = xy / fieldRes;
    float flippedY = 1.0 - uv.y;
    half4 color = half4(uMeshGradient.eval(fragCoord));
    color.rgb *= color.a;
    half rippleMask = calculateRippleMask(xy, uRippleMaskCenter, fieldRes, half(uRippleMaskProgress), half(uRippleMaskOpacity));
    color = mix(half4(0.0, 0.0, 0.0, 1.0), color, rippleMask);
    half wave = calculateRippleWave(xy, uWaveCenter, fieldRes, half(uWaveProgress), half(uWaveOpacity));
    color = blendScreen(half4(half3(wave), wave), color);
    half2 center = half2(fieldRes * 0.5);
    half sdf = boxSdf(half2(xy) - center, center, 0.0) / 100.0;
    float2 noiseCoord = float2(uv.x, flippedY) * 0.9 + float2(uTime * 0.3, uTime * 0.21);
    half noiseMod = half(smoothstep(0.0, 1.0, fbmNoise(noiseCoord)));
    half innerGlow = drawInnerGlow(sdf, 3.0) * noiseMod;
    innerGlow = mix(innerGlow, 1.0, 1.0 - smoothstep(0.0, 0.02, -sdf));
    innerGlow = mix(1.0, innerGlow, smoothstep(0.0, 0.8, flippedY));
    innerGlow = mix(0.0, innerGlow, smoothstep(0.2, 0.75, luminance(color.rgb)));
    color = mix(color, half4(1.0, 1.0, 1.0, 1.0), innerGlow * smoothstep(0.6, 1.0, rippleMask));
    if (uShadowOpacity > 0.001) {
        half4 shadow = drawSoftShadow(xy, uBtnCenter, uBtnHalfSize, uBtnRadius, uDropSpread, uDropBlur, uDropOffset, uDropOpacity * uShadowOpacity, half3(uShadowColor), uDropScale, 10.0);
        color = blendNormal(shadow, color);
        half4 caustic = drawSoftShadow(xy, uBtnCenter, uBtnHalfSize, uBtnRadius, uCausticSpread, uCausticBlur, uCausticOffset, uCausticOpacity * uShadowOpacity, half3(1.0), uCausticScale, 4.0);
        color = blendScreen(caustic, color);
    }
    return color;
}
"""
