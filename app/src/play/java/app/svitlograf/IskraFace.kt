package app.svitlograf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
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
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Renders Іскра's 2.5D anime face matched to `master/B_neutral.png`:
 * almond anime sclera, sculpted espresso-brown tapered upper lashes with wing flicks,
 * deep chestnut-to-gold vertical irises, center 4-point pale-gold star + bright white catchlight,
 * hatched peach blush, 3/4 nose tick, and D-shaped open smile with upper teeth bar.
 */
class IskraFace {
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
        intArrayOf(Color.argb(255, 244, 146, 128), Color.argb(85, 246, 156, 138), Color.TRANSPARENT),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP,
    )
    private val irisBrightShader = LinearGradient(
        0f, -16f, 0f, 16f,
        intArrayOf(IRIS_DARK_TOP, IRIS_MID_CHESTNUT, IRIS_AMBER, IRIS_GOLD),
        floatArrayOf(0.0f, 0.44f, 0.74f, 1.0f),
        Shader.TileMode.CLAMP,
    )
    private val irisDimShader = LinearGradient(
        0f, -16f, 0f, 16f,
        intArrayOf(IRIS_DARK_TOP, IRIS_MID_CHESTNUT, 0xFF9C5E22.toInt(), IRIS_DIM_LOW),
        floatArrayOf(0.0f, 0.44f, 0.74f, 1.0f),
        Shader.TileMode.CLAMP,
    )
    private val screenShaders = HashMap<Int, RadialGradient>(4)

    fun drawGroundShadow(c: Canvas, bodyX: Float, hopHeight: Float, squash: Float) {
        val hNorm = (hopHeight / 34f).coerceIn(0f, 1.4f)
        val rx = (132f - hNorm * 30f - squash * 12f).coerceAtLeast(60f)
        val ry = (20f - hNorm * 5f).coerceAtLeast(9f)
        val alpha = ((0.22f - hNorm * 0.11f).coerceIn(0.05f, 0.25f) * 255).toInt()
        val cx = 512f + bodyX * 0.7f
        val cy = 984f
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

    fun drawPinGlow(c: Canvas, pinX: Float, pinY: Float, glow: Float, t: Float, live: Boolean) {
        if (glow <= 0.1f) return
        val pulse = if (live) 0.78f + 0.22f * sin(t * 2.3f) else 1f
        val a = (glow * pulse).coerceIn(0f, 1f)
        radialScreen(c, pinX, pinY, 38f, 0xFFFFDF78.toInt(), 0.42f * a, 0f)
        val r = 9f + 4f * pulse
        fill.shader = null
        fill.color = Color.argb((190 * a).toInt().coerceIn(0, 255), 255, 252, 230)
        drawFourPointStar(c, pinX, pinY, r, r * 0.22f)
    }

    fun drawRadiantRays(c: Canvas, t: Float, amount: Float) {
        if (amount <= 0.02f) return
        fill.shader = null
        for (p in RAY_PTS) {
            val pulse = 0.55f + 0.45f * sin(t * 2.8f + p[3])
            val dy = sin(t * 1.4f + p[3]) * 5f
            val a = (amount * pulse * 225).toInt().coerceIn(0, 255)
            fill.color = Color.argb(a, 255, 234, 135)
            drawFourPointStar(c, p[0], p[1] + dy, p[2] * (0.85f + 0.25f * pulse), p[2] * 0.24f)
        }
        fill.alpha = 255
    }

    fun drawCandleFlame(c: Canvas, wickX: Float, wickY: Float, t: Float, alpha: Float, swayDeg: Float) {
        if (alpha <= 0.02f) return
        val f = 0.55f * sin(t * 7.3f) + 0.3f * sin(t * 13.1f + 1f) + 0.15f * sin(t * 29f + 2f)
        val wFlicker = 0.5f * cos(t * 5.7f) + 0.5f * sin(t * 11.3f)

        radialScreen(c, wickX + 112f, wickY - 32f, 112f, 0xFFFFAE42.toInt(), (0.26f + 0.08f * f) * alpha, 0f)
        radialScreen(c, wickX, wickY - 11f, 42f * (1f + 0.08f * f), 0xFFFFEEAA.toInt(), (0.70f * (0.78f + 0.22f * f)) * alpha, 0f)

        c.save()
        c.translate(wickX, wickY)
        c.rotate((swayDeg + wFlicker * 3.5f).coerceIn(-16f, 16f))
        c.scale(1f - 0.06f * f, 1f + 0.11f * f)

        fill.shader = null
        path.reset()
        path.moveTo(0f, 2f)
        path.cubicTo(-10f, -2f, -8.5f, -16f, 0f, -28f)
        path.cubicTo(8.5f, -16f, 10f, -2f, 0f, 2f)
        path.close()
        fill.color = 0xFFFF922B.toInt()
        fill.alpha = (235 * alpha).toInt()
        c.drawPath(path, fill)

        path.reset()
        path.moveTo(0f, 0f)
        path.cubicTo(-6.5f, -2.5f, -5.5f, -12f, 0f, -21f)
        path.cubicTo(5.5f, -12f, 6.5f, -2.5f, 0f, 0f)
        path.close()
        fill.color = 0xFFFFDC66.toInt()
        fill.alpha = (245 * alpha).toInt()
        c.drawPath(path, fill)

        fill.color = 0xFFFFF8DC.toInt()
        fill.alpha = (250 * alpha).toInt()
        oval.set(-3.2f, -10.5f, 3.2f, -1.5f)
        c.drawOval(oval, fill)
        fill.alpha = 255
        c.restore()
    }

    fun drawSleepZzz(c: Canvas, t: Float, amount: Float) {
        if (amount <= 0.02f) return
        val baseX = 602f
        val baseY = 148f
        textPaint.color = 0xFF9CB4E8.toInt()

        for (i in 0..2) {
            val phase = (t * 0.45f + i * 0.33f) % 1f
            val driftY = -phase * 20f
            val driftX = sin(t * 1.6f + i * 1.4f) * 3.5f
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

    /** Blush, eyes, nose, and mouth in face-local coords (z=50, under bangs). */
    fun drawFaceBase(
        c: Canvas,
        p: RigParams,
        lidL: Float,
        lidR: Float,
        dimMood: Boolean,
        squintSmile: Boolean = false,
    ) {
        val yaw = p.headYaw

        // Soft peach cheek glow + 4 fine diagonal anime hatch ticks
        if (p.blush > 0.05f) {
            val r = 14f
            val a0 = (p.blush * 92).toInt().coerceIn(0, 255)
            shaderMatrix.setScale(r, r)
            blushShader.setLocalMatrix(shaderMatrix)
            stroke.color = BLUSH_LINE
            stroke.strokeWidth = 1.25f
            stroke.alpha = (p.blush * 155).toInt().coerceIn(0, 255)
            for (sIdx in 0..1) {
                val bx = (if (sIdx == 0) -35f else 36f) + yaw * 3f
                val by = 16.5f
                fill.color = Color.WHITE
                fill.alpha = a0
                fill.shader = blushShader
                c.save()
                c.translate(bx, by)
                c.scale(1.3f, 0.62f)
                c.drawCircle(0f, 0f, r, fill)
                c.restore()
                fill.shader = null
                fill.alpha = 255

                for (k in -1..2) {
                    val hx = bx - 2.2f + k * 4.2f
                    c.drawLine(hx - 2.0f, by + 3.0f, hx + 2.2f, by - 3.0f, stroke)
                }
            }
            stroke.alpha = 255
        }

        // Large warm starry anime eyes aligned to B_neutral.png (eye centers ~474.5 and 541.5, y=196.5)
        drawEye(c, -33.5f + yaw * 3.5f, -7.5f, isLeft = true, p, lidL, dimMood, squintSmile)
        drawEye(c, 33.5f + yaw * 3.5f, -8.0f, isLeft = false, p, lidR, dimMood, squintSmile)

        // Tiny subtle 3/4 anime nose tick (slightly left of center like B_neutral.png)
        fill.shader = null
        fill.color = NOSE
        oval.set(yaw * 2.5f - 7.5f, 11.2f, yaw * 2.5f - 5.5f, 13.8f)
        c.drawOval(oval, fill)

        // Expressive anime mouth
        drawMouth(c, yaw * 2.2f, p)
    }

    /** Expressive honey-brown anime brows drawn at z=62 so they remain crystal clear at hair cutouts. */
    fun drawBrows(c: Canvas, p: RigParams) {
        val yaw = p.headYaw
        stroke.color = BROW
        stroke.strokeWidth = 2.6f
        stroke.alpha = 235
        drawBrow(c, -31.5f + yaw * 3.5f, -41f + p.browY, isLeft = true, p.browTiltL, 0f)
        drawBrow(c, 32.5f + yaw * 3.5f, -41f + p.browY, isLeft = false, p.browTiltR, p.browArchR)
        stroke.alpha = 255
    }

    private fun drawEye(
        c: Canvas,
        ex: Float,
        ey: Float,
        isLeft: Boolean,
        p: RigParams,
        blinkLid: Float,
        dimMood: Boolean,
        squintSmile: Boolean,
    ) {
        val yaw = p.headYaw
        val perspX = if (isLeft) 1f - max(0f, -yaw) * 0.16f else 1f - max(0f, yaw) * 0.16f

        c.save()
        c.translate(ex, ey)
        c.scale(perspX, 1f)

        val dir = if (isLeft) -1f else 1f

        // Happy curved anime eyes ONLY when squintSmile (JOY hop) — keeps RADIANT showcasing starry golden eyes!
        if (squintSmile && p.eyeSmile > 0.6f) {
            fill.shader = null
            fill.color = LASH
            path.reset()
            path.moveTo(-17f, 3.5f)
            path.quadTo(0f, -15.5f, 17f, 3.5f)
            path.quadTo(0f, -9.5f, -17f, 3.5f)
            path.close()
            c.drawPath(path, fill)

            stroke.color = LASH
            stroke.strokeWidth = 2.6f
            c.drawLine(dir * 15f, 2f, dir * 20.5f, -2.5f, stroke)
            c.restore()
            return
        }

        // Closed peaceful eyes (SLEEP)
        val openFrac = (if (isLeft) p.eyeOpenL else p.eyeOpenR) * blinkLid
        if (openFrac < 0.14f && p.eyeTired > 0.4f) {
            stroke.color = LASH
            stroke.strokeWidth = 3.8f
            path.reset()
            path.moveTo(-17f, -1f)
            path.quadTo(0f, 10.5f, 17f, -1f)
            c.drawPath(path, stroke)
            stroke.strokeWidth = 2.4f
            c.drawLine(dir * 15.5f, -0.5f, dir * 20f, -3.5f, stroke)
            c.drawLine(dir * 12f, 3f, dir * 16f, 1f, stroke)
            c.restore()
            return
        }

        // Authentic B_neutral.png anime eye: almond-rounded sclera + deep vertical-oval starry amber iris
        val lidScale = max(0.08f, openFrac * (1f - p.eyeTired * 0.24f))
        val rx = if (isLeft) 22.5f else 23.5f
        val ry = (if (isLeft) 18.0f else 18.5f) * lidScale

        // Soft upper eyelid crease fold
        stroke.color = CREASE
        stroke.strokeWidth = 1.4f
        path.reset()
        path.moveTo(-rx * 0.72f, -ry * 1.15f)
        path.quadTo(0f, -ry * 1.48f, rx * 0.72f, -ry * 1.15f)
        c.drawPath(path, stroke)

        // Almond-dome anime eye clip (wider arch at top, soft rounded bottom)
        clipPath.reset()
        clipPath.moveTo(-rx * 0.94f, ry * 0.14f)
        clipPath.cubicTo(-rx * 0.72f, -ry * 1.12f, rx * 0.72f, -ry * 1.12f, rx * 0.94f, ry * 0.14f)
        clipPath.cubicTo(rx * 0.80f, ry * 0.96f, -rx * 0.80f, ry * 0.96f, -rx * 0.94f, ry * 0.14f)
        clipPath.close()

        c.save()
        c.clipPath(clipPath)

        // Warm ivory anime sclera
        fill.shader = null
        fill.color = SCLERA
        c.drawRect(-rx - 2f, -ry - 2f, rx + 2f, ry + 2f, fill)

        // Soft lavender-warm lash shadow band at upper sclera
        fill.color = Color.argb(150, 198, 178, 168)
        c.drawRect(-rx - 2f, -ry - 2f, rx + 2f, -ry + 6.5f, fill)

        // Iris center tucked UP slightly under the upper lash so zero white gap shows above the iris
        val ix = p.eyeX * 3.8f + (-dir) * 1.2f
        val iy = p.eyeY * 2.6f - 1.2f
        val irisRx = 14.0f
        val irisRy = 16.0f

        // Dark espresso iris border
        fill.color = IRIS_RIM
        oval.set(ix - irisRx, iy - irisRy, ix + irisRx, iy + irisRy)
        c.drawOval(oval, fill)

        // Rich multi-stop chestnut -> amber -> glowing golden lower crescent
        fill.color = Color.WHITE
        val irisShader = if (dimMood) irisDimShader else irisBrightShader
        shaderMatrix.setTranslate(ix, iy)
        irisShader.setLocalMatrix(shaderMatrix)
        fill.shader = irisShader
        oval.set(ix - (irisRx - 1.7f), iy - (irisRy - 1.7f), ix + (irisRx - 1.7f), iy + (irisRy - 1.7f))
        c.drawOval(oval, fill)
        fill.shader = null

        // Subtle warm dark pupil behind the center star sparkle
        val pupilY = iy * 1.08f - 0.8f + p.eyeTired * 2.2f
        fill.color = PUPIL
        c.drawCircle(ix * 1.08f, pupilY, 5.4f, fill)

        // Soft warm golden glow behind center star catchlight
        val hx = p.eyeX * 2.0f
        val hy = p.eyeY * 1.5f + p.eyeTired * 2.2f
        fill.color = Color.argb(if (dimMood) 55 else 95, 255, 224, 120)
        c.drawCircle(ix + hx * 0.4f, iy + hy * 0.4f + 0.5f, 8.2f, fill)

        // Signature B_neutral.png center 4-point pale-lemon-gold star + bright white upper-left dot
        fill.color = if (dimMood) 0xFFFFE59E.toInt() else STAR_GOLD
        drawFourPointStar(c, ix + hx * 0.4f, iy + hy * 0.4f + 0.4f, 8.4f, 2.7f)

        fill.color = Color.WHITE
        c.drawCircle(ix - 6.8f + hx, iy - 6.0f + hy, 3.8f, fill)
        fill.alpha = 210
        c.drawCircle(ix + 6.4f + hx * 0.5f, iy + 6.6f + hy * 0.5f, 1.8f, fill)
        fill.alpha = 175
        c.drawCircle(ix - 5.4f + hx * 0.5f, iy + 8.0f + hy * 0.5f, 1.2f, fill)
        fill.alpha = 255

        // Drooping skin lid when tired/sad
        if (p.eyeTired > 0.1f) {
            val dropY = -ry + (ry * 2f) * (0.22f * p.eyeTired)
            fill.color = SKIN_LID
            c.drawRect(-rx - 2f, -ry - 2f, rx + 2f, dropY, fill)
            stroke.color = LASH
            stroke.strokeWidth = 2.8f
            c.drawLine(-rx - 1f, dropY, rx + 1f, dropY, stroke)
        }
        c.restore()

        // SCULPTED FILLED TAPERED UPPER EYELASH ARCH + OUTER WING (matched to b_neutral_face_4x.png)
        fill.shader = null
        fill.color = LASH
        val lashW = rx * 0.98f
        val outerX = dir * (lashW + 4.8f)
        val outerTipY = -ry * 0.08f
        val innerX = -dir * lashW
        val innerY = ry * 0.24f

        path.reset()
        // Outer top contour (bold crest)
        path.moveTo(innerX, innerY)
        path.cubicTo(-dir * rx * 0.56f, -ry * 1.46f, dir * rx * 0.56f, -ry * 1.46f, dir * rx * 0.98f, ry * 0.02f)
        // Wing flare outward at temple
        path.lineTo(outerX, outerTipY)
        path.lineTo(dir * rx * 0.88f, ry * 0.24f)
        // Underside lash contour hugging top of sclera
        path.cubicTo(dir * rx * 0.52f, -ry * 1.02f, -dir * rx * 0.52f, -ry * 1.02f, innerX, innerY)
        path.close()
        c.drawPath(path, fill)

        // Delicate upper-outer secondary lash flick
        stroke.color = LASH
        stroke.strokeWidth = 2.0f
        c.drawLine(dir * rx * 0.78f, -ry * 0.42f, dir * (rx + 4.4f), -ry * 0.64f, stroke)

        // Subtle outer-bottom rim only (keeps lower eye open & cute like B_neutral.png)
        stroke.strokeWidth = 1.6f
        stroke.alpha = 115
        path.reset()
        path.moveTo(-rx * 0.42f, ry * 0.86f)
        path.quadTo(dir * rx * 0.22f, ry * 0.96f, dir * rx * 0.70f, ry * 0.64f)
        c.drawPath(path, stroke)
        stroke.alpha = 255

        // Glossy tear sheen on lower rim when SAD
        if (p.eyeTear > 0.05f) {
            fill.color = Color.argb((p.eyeTear * 205).toInt().coerceIn(0, 255), 225, 244, 255)
            oval.set(dir * 5f - 5.8f, ry * 0.56f, dir * 5f + 5.8f, ry * 0.56f + 4.4f)
            c.drawOval(oval, fill)
            fill.color = Color.argb((p.eyeTear * 245).toInt().coerceIn(0, 255), 255, 255, 255)
            c.drawCircle(dir * 7.2f, ry * 0.66f, 1.5f, fill)
        }

        c.restore()
    }

    private fun drawBrow(c: Canvas, bx: Float, by: Float, isLeft: Boolean, tilt: Float, arch: Float) {
        val dir = if (isLeft) -1f else 1f
        val innerX = bx - dir * 11.5f
        val outerX = bx + dir * 12.5f
        val innerY = by - tilt * 4.2f - arch * 2.5f
        val outerY = by + tilt * 4.2f - arch * 1.5f
        val midY = (innerY + outerY) * 0.5f - 3.2f - arch * 6f
        path.reset()
        path.moveTo(innerX, innerY)
        path.quadTo(bx, midY, outerX, outerY)
        c.drawPath(path, stroke)
    }

    private fun drawMouth(c: Canvas, mx: Float, p: RigParams) {
        c.save()
        c.translate(mx, 38.5f)
        stroke.color = MOUTH_LINE
        stroke.strokeWidth = 2.3f

        when {
            p.mouthPucker > 0.5f -> {
                val rw = 4.8f
                val rh = 5.8f
                oval.set(-rw, -rh - 1f, rw, rh - 1f)
                fill.shader = null
                fill.color = MOUTH_IN
                c.drawOval(oval, fill)
                c.drawOval(oval, stroke)
            }
            p.mouthWave > 0.5f -> {
                val w = 12f * p.mouthWidth
                path.reset()
                path.moveTo(-w, 0f)
                path.quadTo(-w * 0.5f, -5.0f, 0f, 0f)
                path.quadTo(w * 0.5f, 5.0f, w, 0f)
                c.drawPath(path, stroke)
            }
            p.mouthOpen > 0.25f -> {
                // Exact D-shaped B_neutral.png smile with crisp white upper teeth highlight + peach tongue
                val w = 15.2f * p.mouthWidth
                val topY = -5.5f
                val depth = 18.0f * p.mouthOpen
                path.reset()
                path.moveTo(-w, topY)
                path.quadTo(0f, topY + 2.0f, w, topY)
                path.quadTo(w * 0.78f, topY + depth, 0f, topY + depth)
                path.quadTo(-w * 0.78f, topY + depth, -w, topY)
                path.close()

                fill.shader = null
                fill.color = MOUTH_IN
                c.drawPath(path, fill)

                c.save()
                c.clipPath(path)
                // White upper teeth strip at top of open mouth
                fill.color = TEETH
                c.drawRect(-w, topY - 1f, w, topY + 3.6f, fill)
                // Soft coral-peach tongue
                fill.color = TONGUE
                oval.set(-w * 0.72f, topY + depth * 0.40f, w * 0.72f, topY + depth * 1.18f)
                c.drawOval(oval, fill)
                c.restore()

                c.drawPath(path, stroke)
            }
            else -> {
                val w = 10.5f * p.mouthWidth
                val curve = p.mouthSmile * 7.5f
                path.reset()
                path.moveTo(-w, -curve * 0.22f)
                path.quadTo(0f, curve, w, -curve * 0.22f)
                c.drawPath(path, stroke)
            }
        }
        c.restore()
    }

    private fun drawFourPointStar(c: Canvas, x: Float, y: Float, outerR: Float, innerR: Float) {
        path.reset()
        path.moveTo(x, y - outerR)
        path.lineTo(x + innerR, y - innerR)
        path.lineTo(x + outerR, y)
        path.lineTo(x + innerR, y + innerR)
        path.lineTo(x, y + outerR)
        path.lineTo(x - innerR, y + innerR)
        path.lineTo(x - outerR, y)
        path.lineTo(x - innerR, y - innerR)
        path.close()
        c.drawPath(path, fill)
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
        private val RAY_PTS = arrayOf(
            floatArrayOf(355f, 128f, 11f, 0f),
            floatArrayOf(652f, 118f, 13f, 1.3f),
            floatArrayOf(336f, 254f, 8.5f, 2.4f),
            floatArrayOf(670f, 236f, 9.5f, 3.6f),
            floatArrayOf(388f, 76f, 7.5f, 4.7f),
        )
        private val ZZZ_SIZES = floatArrayOf(18f, 24f, 30f)
        private val ZZZ_OFFSETS_X = floatArrayOf(0f, 20f, 42f)
        private val ZZZ_OFFSETS_Y = floatArrayOf(0f, -22f, -46f)
        private const val SCLERA = 0xFFFFFDF8.toInt()
        private const val IRIS_RIM = 0xFF452416.toInt()
        private const val IRIS_DARK_TOP = 0xFF3E1F14.toInt()
        private const val IRIS_MID_CHESTNUT = 0xFF6B391C.toInt()
        private const val IRIS_AMBER = 0xFFCC8436.toInt()
        private const val IRIS_GOLD = 0xFFFBD67E.toInt()
        private const val IRIS_DIM_LOW = 0xFFDDA440.toInt()
        private const val PUPIL = 0xFF2D150D.toInt()
        private const val STAR_GOLD = 0xFFFFF8BF.toInt()
        private const val LASH = 0xFF3D2016.toInt()
        private const val CREASE = 0xFF8D5E4B.toInt()
        private const val BROW = 0xFF8E5A35.toInt()
        private const val SKIN_LID = 0xFFFCE4CE.toInt()
        private const val NOSE = 0x779E7462.toInt()
        private const val BLUSH_LINE = 0xFFE78F7E.toInt()
        private const val MOUTH_LINE = 0xFF6A3931.toInt()
        private const val MOUTH_IN = 0xFFB55650.toInt()
        private const val TEETH = 0xFFFFFCF4.toInt()
        private const val TONGUE = 0xFFEC9A8C.toInt()
    }
}
