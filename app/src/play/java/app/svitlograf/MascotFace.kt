package app.svitlograf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders Светлячок's 2.5D shaded face (sclera, chestnut iris, pupil, dual catchlights,
 * continuous eyelids, blush, brows, mouth, tears) plus ground shadow, glow, rays, flame, and Zzz.
 */
class MascotFace {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-rounded", Typeface.BOLD)
    }
    private val oval = RectF()
    private val path = Path()
    private val clipPath = Path()
    private val shaderMatrix = Matrix()
    private val shadowShader = RadialGradient(
        0f, 0f, 1f,
        intArrayOf(Color.argb(255, 20, 26, 44), Color.argb(85, 20, 26, 44), Color.TRANSPARENT),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP,
    )
    private val blushShader = RadialGradient(
        0f, 0f, 1f,
        intArrayOf(Color.argb(255, 255, 122, 102), Color.argb(85, 255, 134, 114), Color.TRANSPARENT),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP,
    )
    private val irisShader = RadialGradient(
        0f, 0f, 8.9f,
        intArrayOf(IRIS_DARK, IRIS_MID, IRIS_WARM),
        floatArrayOf(0.25f, 0.7f, 1f),
        Shader.TileMode.CLAMP,
    )
    private val screenShaders = HashMap<Int, RadialGradient>(4)

    fun drawGroundShadow(c: Canvas, bodyX: Float, hopHeight: Float, squash: Float) {
        val hNorm = (hopHeight / 34f).coerceIn(0f, 1.4f)
        val rx = (138f - hNorm * 32f - squash * 14f).coerceAtLeast(60f)
        val ry = (22f - hNorm * 6f).coerceAtLeast(10f)
        val alpha = ((0.22f - hNorm * 0.11f).coerceIn(0.05f, 0.25f) * 255).toInt()
        val cx = 415f + bodyX * 0.7f
        val cy = 762f
        shaderMatrix.setScale(rx, rx)
        shadowShader.setLocalMatrix(shaderMatrix)
        fill.color = Color.WHITE
        fill.alpha = alpha
        fill.shader = shadowShader
        c.save()
        c.translate(cx, cy)
        c.scale(1f, ry / rx)
        c.drawCircle(0f, 0f, rx, fill)
        c.restore()
        fill.shader = null
        fill.alpha = 255
    }

    fun drawRadiantRays(c: Canvas, t: Float, amount: Float) {
        if (amount <= 0.02f) return
        val cx = 415f
        val cy = 466f
        val angles = RAY_ANGLES
        stroke.color = 0xFFFFE594.toInt()
        for (i in angles.indices) {
            val pulse = 0.72f + 0.28f * sin(t * 2.4f + i * 1.15f)
            val rad = (angles[i] + sin(t * 1.2f + i) * 1.8f) * PI.toFloat() / 180f
            val r0 = 152f + (i % 2) * 6f
            val r1 = r0 + (24f + (i % 3) * 10f) * pulse
            stroke.strokeWidth = 4.5f + (i % 2) * 1.2f
            stroke.alpha = (amount * pulse * 195).toInt().coerceIn(0, 255)
            val cs = cos(rad); val sn = sin(rad)
            c.drawLine(cx + cs * r0, cy + sn * r0, cx + cs * r1, cy + sn * r1, stroke)
        }
        stroke.alpha = 255
    }

    fun drawInnerGlow(c: Canvas, glow: Float, t: Float, live: Boolean) {
        val flicker = if (live) 0.6f * sin(t * 1.7f) + 0.3f * sin(t * 4.3f + 1f) + 0.1f * sin(t * 9.1f + 2f) else 0f
        val g = max(0f, glow * (0.88f + 0.12f * flicker))
        if (g <= 0.01f) return
        radialScreen(c, 415f, 454f, 198f, 0xFFFFD678.toInt(), 0.50f * g, 0.16f * g)
    }

    fun drawCandleFlame(c: Canvas, wickX: Float, wickY: Float, t: Float, alpha: Float, swayDeg: Float) {
        if (alpha <= 0.02f) return
        val f = 0.55f * sin(t * 7.3f) + 0.3f * sin(t * 13.1f + 1f) + 0.15f * sin(t * 29f + 2f)
        val wFlicker = 0.5f * cos(t * 5.7f) + 0.5f * sin(t * 11.3f)

        // Warm reflected light aimed inward across glass/body so it stays inside view bounds
        radialScreen(c, wickX - 118f, wickY + 8f, 135f, 0xFFFFA33B.toInt(), (0.34f + 0.10f * f) * alpha, 0f)
        radialScreen(c, wickX, wickY - 12f, 46f * (1f + 0.08f * f), 0xFFFFEEAA.toInt(), (0.72f * (0.78f + 0.22f * f)) * alpha, 0f)

        c.save()
        c.translate(wickX, wickY)
        c.rotate((swayDeg + wFlicker * 3.5f).coerceIn(-16f, 16f))
        val hScale = 1f + 0.11f * f
        val wScale = 1f - 0.06f * f
        c.scale(wScale, hScale)

        // Outer amber-orange teardrop flame
        path.reset()
        path.moveTo(0f, 2f)
        path.cubicTo(-13f, -2f, -11f, -20f, 0f, -34f)
        path.cubicTo(11f, -20f, 13f, -2f, 0f, 2f)
        path.close()
        fill.color = 0xFFFF922B.toInt()
        fill.alpha = (235 * alpha).toInt()
        c.drawPath(path, fill)

        // Inner golden flame
        path.reset()
        path.moveTo(0f, 0f)
        path.cubicTo(-8.5f, -3f, -7f, -15f, 0f, -26f)
        path.cubicTo(7f, -15f, 8.5f, -3f, 0f, 0f)
        path.close()
        fill.color = 0xFFFFDC66.toInt()
        fill.alpha = (245 * alpha).toInt()
        c.drawPath(path, fill)

        // Bright cream core
        fill.color = 0xFFFFF8DC.toInt()
        fill.alpha = (250 * alpha).toInt()
        oval.set(-4.2f, -12.5f, 4.2f, -1.5f)
        c.drawOval(oval, fill)
        fill.alpha = 255
        c.restore()
    }

    fun drawSleepZzz(c: Canvas, t: Float, amount: Float) {
        if (amount <= 0.02f) return
        val baseX = 562f
        val baseY = 264f
        textPaint.color = 0xFF394D73.toInt()

        for (i in 0..2) {
            val phase = (t * 0.45f + i * 0.33f) % 1f
            val driftY = -phase * 22f
            val driftX = sin(t * 1.6f + i * 1.4f) * 4f
            val fade = sin(phase * PI).toFloat().coerceIn(0.25f, 1f)
            textPaint.textSize = ZZZ_SIZES[i]
            textPaint.alpha = (amount * fade * 235).toInt().coerceIn(0, 255)
            c.save()
            c.translate(baseX + ZZZ_OFFSETS_X[i] + driftX, baseY + ZZZ_OFFSETS_Y[i] + driftY)
            c.rotate(-8f + i * 3f)
            c.drawText("Z", 0f, 0f, textPaint)
            c.restore()
        }
        textPaint.alpha = 255
    }

    /** Draws the full 2.5D face in face-local coordinates (~[-50..+50]). */
    fun drawFace(c: Canvas, p: RigParams, lidL: Float, lidR: Float, darkGlass: Boolean, shades: Boolean = false) {
        val yaw = p.headYaw

        // Soft airbrushed radial cheek blush
        if (p.blush > 0.01f) {
            val r = 13.5f
            val a0 = (p.blush * 130).toInt().coerceIn(0, 255)
            shaderMatrix.setScale(r, r)
            blushShader.setLocalMatrix(shaderMatrix)
            fill.color = Color.WHITE
            fill.alpha = a0
            fill.shader = blushShader
            for (sIdx in 0..1) {
                val side = if (sIdx == 0) -1f else 1f
                val bx = side * 29.5f + yaw * 2.5f
                c.save()
                c.translate(bx, 9.5f)
                c.scale(1.15f, 0.72f)
                c.drawCircle(0f, 0f, r, fill)
                c.restore()
            }
            fill.shader = null
            fill.alpha = 255
        }

        if (shades) {
            drawShades(c, yaw * 3.0f)
        } else {
            // Eyes: smoothly blend between open 3D shaded eyes, happy arcs, and sleepy closed curves
            drawEye(c, -20.5f + yaw * 3.0f, -6f, true, p, lidL, darkGlass)
            drawEye(c, 20.5f + yaw * 3.0f, -6f, false, p, lidR, darkGlass)

            // Brows
            stroke.color = BROW
            stroke.strokeWidth = 3.0f
            drawBrow(c, -20.5f + yaw * 3.2f, -24.5f + p.browY, true, p.browTiltL, 0f)
            drawBrow(c, 20.5f + yaw * 3.2f, -24.5f + p.browY, false, p.browTiltR, p.browArchR)
        }

        // Mouth
        drawMouth(c, yaw * 2.2f, p)
    }

    /** Sunglasses (Гардероб, eyes slot): they replace his eyes and brows. */
    private fun drawShades(c: Canvas, dx: Float) {
        c.save()
        c.translate(dx, 0f)
        fill.shader = null
        fill.color = SHADES_COLOR
        oval.set(-35f, -20f, -5f, 6f); c.drawRoundRect(oval, 10f, 10f, fill)
        oval.set(5f, -20f, 35f, 6f); c.drawRoundRect(oval, 10f, 10f, fill)
        stroke.color = SHADES_COLOR; stroke.strokeWidth = 3f
        path.reset(); path.moveTo(-6f, -13f); path.quadTo(0f, -16f, 6f, -13f); c.drawPath(path, stroke)
        stroke.color = Color.WHITE; stroke.alpha = 140; stroke.strokeWidth = 2.5f
        c.drawLine(-30f, -14f, -22f, -14f, stroke); c.drawLine(10f, -14f, 18f, -14f, stroke)
        stroke.alpha = 255
        c.restore()
    }

    private fun drawEye(c: Canvas, ex: Float, ey: Float, isLeft: Boolean, p: RigParams, blinkLid: Float, darkGlass: Boolean) {
        val yaw = p.headYaw
        // Receding eye narrows subtly for 2.5D head turn
        val perspX = if (isLeft) 1f - max(0f, -yaw) * 0.16f else 1f - max(0f, yaw) * 0.16f

        c.save()
        c.translate(ex, ey)
        c.scale(perspX, 1f)

        // Happy arc eyes (JOY / RADIANT)
        if (p.eyeSmile > 0.6f) {
            stroke.color = LASH
            stroke.strokeWidth = 3.8f
            path.reset()
            path.moveTo(-10.5f, 1.5f)
            path.quadTo(0f, -12.5f, 10.5f, 1.5f)
            c.drawPath(path, stroke)
            c.restore()
            return
        }

        // Sleepy closed eyes (SLEEP)
        val openFrac = (if (isLeft) p.eyeOpenL else p.eyeOpenR) * blinkLid
        if (openFrac < 0.14f && p.eyeTired > 0.4f) {
            stroke.color = LASH
            stroke.strokeWidth = 3.3f
            path.reset()
            path.moveTo(-10.5f, -1.5f)
            path.quadTo(0f, 7.5f, 10.5f, -1.5f)
            c.drawPath(path, stroke)
            // Tiny outer lash ticks matching mood-asleep.jpeg
            stroke.strokeWidth = 2.2f
            val dir = if (isLeft) -1f else 1f
            c.drawLine(dir * 9.5f, -1f, dir * 13f, -3.5f, stroke)
            c.drawLine(dir * 7.5f, 1.5f, dir * 10.8f, 0f, stroke)
            c.restore()
            return
        }

        // 3D-shaded open/blinking eye matching mood-calm.jpeg: large soulful dark-espresso iris
        val lidScale = max(0.08f, openFrac * (1f - p.eyeTired * 0.24f))
        val rx = 11.2f
        val ry = 12.6f * lidScale

        oval.set(-rx, -ry, rx, ry)
        clipPath.reset()
        clipPath.addOval(oval, Path.Direction.CW)

        c.save()
        c.clipPath(clipPath)

        // Warm cream sclera (leaves a soft outer/bottom crescent)
        fill.color = SCLERA
        c.drawRect(-rx - 2f, -ry - 2f, rx + 2f, ry + 2f, fill)

        // Soft upper shadow inside sclera
        fill.color = Color.argb(32, 85, 65, 60)
        c.drawRect(-rx - 2f, -ry - 2f, rx + 2f, -ry + 3.5f, fill)

        // Large espresso iris (reset alpha to 255 so shader isn't multiplied by top-shadow alpha 32!)
        val dir = if (isLeft) 1f else -1f
        val ix = p.eyeX * 2.8f + dir * 0.6f
        val iy = p.eyeY * 2.2f
        val irisR = 8.9f
        fill.color = Color.WHITE
        shaderMatrix.setTranslate(ix, iy + 2.4f)
        irisShader.setLocalMatrix(shaderMatrix)
        fill.shader = irisShader
        c.drawCircle(ix, iy, irisR, fill)
        fill.shader = null

        // Deep pupil
        fill.color = PUPIL
        c.drawCircle(ix * 1.1f, iy * 1.1f, 5.0f, fill)

        // Specular catchlights (shift less than pupil — authentic 2.5D eye reflection parallax)
        val cxOff = p.eyeX * 1.6f
        val cyOff = p.eyeY * 1.2f
        fill.color = Color.WHITE
        c.drawCircle(-3.2f + cxOff, -4.3f + cyOff, 3.2f, fill)
        fill.alpha = 215
        c.drawCircle(3.1f + cxOff, 3.4f + cyOff, 1.35f, fill)
        fill.alpha = 255

        // Sad / tired drooping upper eyelid matched to the glass tone (never a hard rectangle)
        if (p.eyeTired > 0.1f) {
            val dropY = -ry + (ry * 2f) * (0.28f * p.eyeTired)
            fill.color = if (darkGlass) 0xFF425573.toInt() else 0xFFE9CFA0.toInt()
            fill.alpha = 225
            c.drawRect(-rx - 2f, -ry - 2f, rx + 2f, dropY, fill)
            fill.alpha = 255
            stroke.color = LASH
            stroke.strokeWidth = 2.0f
            c.drawLine(-rx - 1f, dropY, rx + 1f, dropY, stroke)
        }
        c.restore()

        // Sculpted dark upper lash rim
        stroke.color = LASH
        stroke.strokeWidth = 2.5f
        path.reset()
        path.moveTo(-rx * 0.95f, 0.5f)
        path.quadTo(0f, -ry * 1.36f, rx * 0.95f, 0.5f)
        c.drawPath(path, stroke)

        // Subtle warm lower rim
        stroke.strokeWidth = 1.0f
        stroke.alpha = 65
        path.reset()
        path.moveTo(-rx * 0.72f, ry * 0.55f)
        path.quadTo(0f, ry * 1.15f, rx * 0.72f, ry * 0.55f)
        c.drawPath(path, stroke)
        stroke.alpha = 255

        // Glossy tear drop on lower outer rim when SAD
        if (p.eyeTear > 0.05f) {
            val tearDir = if (isLeft) -1f else 1f
            fill.color = Color.argb((p.eyeTear * 195).toInt().coerceIn(0, 255), 245, 250, 255)
            oval.set(tearDir * 3.5f - 4.8f, ry * 0.52f, tearDir * 3.5f + 4.8f, ry * 0.52f + 4.2f)
            c.drawOval(oval, fill)
            fill.color = Color.argb((p.eyeTear * 240).toInt().coerceIn(0, 255), 255, 255, 255)
            c.drawCircle(tearDir * 5.2f, ry * 0.62f, 1.3f, fill)
        }

        c.restore()
    }

    private fun drawBrow(c: Canvas, bx: Float, by: Float, isLeft: Boolean, tilt: Float, arch: Float) {
        val dir = if (isLeft) -1f else 1f
        val innerX = bx - dir * 8.5f
        val outerX = bx + dir * 9.5f
        val innerY = by - tilt * 3.5f - arch * 2.5f
        val outerY = by + tilt * 3.5f - arch * 1.5f
        val midY = (innerY + outerY) * 0.5f - 2.6f - arch * 5.5f
        path.reset()
        path.moveTo(innerX, innerY)
        path.quadTo(bx, midY, outerX, outerY)
        c.drawPath(path, stroke)
    }

    private fun drawMouth(c: Canvas, mx: Float, p: RigParams) {
        c.save()
        c.translate(mx, 16.5f)
        stroke.color = MOUTH
        stroke.strokeWidth = 2.8f

        when {
            p.mouthPucker > 0.5f -> {
                val rW = 4.2f
                val rH = 5.2f
                oval.set(-rW, -rH - 1.5f, rW, rH - 1.5f)
                fill.color = MOUTH_IN
                c.drawOval(oval, fill)
                c.drawOval(oval, stroke)
            }
            p.mouthWave > 0.5f -> {
                val w = 10.5f * p.mouthWidth
                path.reset()
                path.moveTo(-w, 0f)
                path.quadTo(-w * 0.5f, -4.8f, 0f, 0f)
                path.quadTo(w * 0.5f, 4.8f, w, 0f)
                c.drawPath(path, stroke)
            }
            p.mouthOpen > 0.25f -> {
                val w = 11.2f * p.mouthWidth
                val topY = -4.2f
                val depth = 13.5f * p.mouthOpen
                path.reset()
                path.moveTo(-w, topY)
                path.quadTo(0f, topY + 2.5f, w, topY)
                path.quadTo(w * 0.65f, topY + depth, 0f, topY + depth)
                path.quadTo(-w * 0.65f, topY + depth, -w, topY)
                path.close()
                fill.color = MOUTH_IN
                c.drawPath(path, fill)

                // Warm coral tongue clipped inside mouth cavity
                c.save()
                c.clipPath(path)
                fill.color = TONGUE
                oval.set(-w * 0.6f, topY + depth * 0.48f, w * 0.6f, topY + depth * 1.15f)
                c.drawOval(oval, fill)
                c.restore()

                c.drawPath(path, stroke)
            }
            else -> {
                val w = 9.2f * p.mouthWidth
                val curve = p.mouthSmile * 7.5f
                path.reset()
                path.moveTo(-w, -curve * 0.22f)
                path.quadTo(0f, curve, w, -curve * 0.22f)
                c.drawPath(path, stroke)
            }
        }
        c.restore()
    }

    private fun radialScreen(c: Canvas, x: Float, y: Float, r: Float, color: Int, a0: Float, @Suppress("UNUSED_PARAMETER") a1: Float = 0f) {
        val alpha = (a0.coerceIn(0f, 1f) * 255).toInt()
        if (alpha <= 0) return
        val shader = screenShaders.getOrPut(color) {
            val cr = Color.red(color); val cg = Color.green(color); val cb = Color.blue(color)
            RadialGradient(
                0f, 0f, 1f,
                intArrayOf(Color.argb(255, cr, cg, cb), Color.argb(92, cr, cg, cb), Color.argb(20, cr, cg, cb), Color.TRANSPARENT),
                floatArrayOf(0f, 0.28f, 0.60f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        shaderMatrix.setScale(r, r)
        shaderMatrix.postTranslate(x, y)
        shader.setLocalMatrix(shaderMatrix)
        glowPaint.alpha = alpha
        glowPaint.shader = shader
        c.drawCircle(x, y, r, glowPaint)
        glowPaint.shader = null
        glowPaint.alpha = 255
    }

    companion object {
        private val RAY_ANGLES = floatArrayOf(-34f, -15f, 6f, 26f, 146f, 168f, 189f, 212f)
        private val ZZZ_SIZES = floatArrayOf(24f, 34f, 46f)
        private val ZZZ_OFFSETS_X = floatArrayOf(0f, 32f, 70f)
        private val ZZZ_OFFSETS_Y = floatArrayOf(0f, -32f, -70f)
        private const val SHADES_COLOR = 0xFF14161F.toInt()
        private const val SCLERA = 0xFFFFFBF4.toInt()
        private const val IRIS_DARK = 0xFF1F1212.toInt()
        private const val IRIS_MID = 0xFF341D18.toInt()
        private const val IRIS_WARM = 0xFF532F21.toInt()
        private const val PUPIL = 0xFF120A0E.toInt()
        private const val LASH = 0xFF24171D.toInt()
        private const val BROW = 0xFF2A1D22.toInt()
        private const val MOUTH = 0xFF3A1C24.toInt()
        private const val MOUTH_IN = 0xFF5B1F2A.toInt()
        private const val TONGUE = 0xFFE0746A.toInt()
    }
}
