package app.svitlograf

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Ліхтарик: the lantern mascot. Body is a picture, the face is drawn on top so it can blink and change mood. */
class MascotView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    enum class Body { LIT, DIM, DARK, CANDLE }
    enum class Eyes { OPEN, HAPPY, CLOSED, TIRED }
    enum class Mouth { SMILE, GRIN, O, FROWN, FLAT, WAVE, SMALL }
    enum class Brows { NONE, SAD, WORRY, RAISED }

    enum class Mood(
        val body: Body, val glow: Float, val eyes: Eyes, val mouth: Mouth, val brows: Brows = Brows.NONE,
        val breath: Float = 4.2f, val amp: Float = 1f, val look: Boolean = false, val lookY: Float = 0f,
        val hop: Boolean = false, val blush: Boolean = true, val label: Int,
    ) {
        RADIANT(Body.LIT, 1f, Eyes.HAPPY, Mouth.GRIN, breath = 3.4f, amp = 1.2f, label = R.string.mascot_radiant),
        CALM(Body.LIT, .8f, Eyes.OPEN, Mouth.SMILE, label = R.string.mascot_calm),
        ALERT(Body.LIT, .75f, Eyes.OPEN, Mouth.O, Brows.WORRY, breath = 2.6f, amp = 1.1f, look = true, label = R.string.mascot_alert),
        SAD(Body.DIM, .3f, Eyes.OPEN, Mouth.FROWN, Brows.SAD, breath = 5.2f, amp = .7f, lookY = 3f, label = R.string.mascot_sad),
        CANDLE(Body.CANDLE, 0f, Eyes.TIRED, Mouth.FLAT, breath = 5f, amp = .7f, blush = false, label = R.string.mascot_candle),
        JOY(Body.LIT, 1f, Eyes.HAPPY, Mouth.GRIN, breath = 2.2f, amp = 1.6f, hop = true, label = R.string.mascot_joy),
        CONFUSED(Body.LIT, .55f, Eyes.OPEN, Mouth.WAVE, Brows.RAISED, label = R.string.mascot_confused),
        SLEEP(Body.DIM, .35f, Eyes.CLOSED, Mouth.SMALL, breath = 6.5f, amp = .9f, label = R.string.mascot_sleep),
    }

    var mood: Mood = Mood.CALM
        set(v) {
            if (v == field) return
            prevBody = field.body; fadeAt = SystemClock.uptimeMillis(); field = v
            contentDescription = context.getString(R.string.mascot_desc, context.getString(v.label))
            invalidate()
        }

    private val bodies = HashMap<Body, Bitmap>()
    private fun body(b: Body): Bitmap = bodies.getOrPut(b) {
        BitmapFactory.decodeResource(resources, when (b) {
            Body.LIT -> R.drawable.mascot_lit; Body.DIM -> R.drawable.mascot_dim
            Body.DARK -> R.drawable.mascot_dark; Body.CANDLE -> R.drawable.mascot_candle
        })
    }

    private var prevBody: Body? = null
    private var fadeAt = 0L
    private val t0 = SystemClock.uptimeMillis()
    private var blinkAt = t0 + 2500
    private var blinkStart = -1L
    private var lookAt = t0 + 6000
    private var lookBackAt = -1L
    private var lx = 0f; private var ly = 0f; private var ltx = 0f; private var lty = 0f
    private var tapAt = -1L

    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val src = Rect(); private val dst = RectF(); private val oval = RectF()
    private val path = Path()

    init {
        isClickable = true
        contentDescription = context.getString(R.string.mascot_desc, context.getString(mood.label))
    }

    private fun animating() = isAttachedToWindow && windowVisibility == VISIBLE && isShown && ValueAnimator.areAnimatorsEnabled()

    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); invalidate() }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) { tapAt = SystemClock.uptimeMillis(); blinkAt = tapAt + 120 }
        return super.onTouchEvent(e)
    }

    override fun onDraw(c: Canvas) {
        val s = min(width, height).toFloat()
        if (s <= 0f) return
        val left = (width - s) / 2f; val top = (height - s) / 2f
        val m = mood
        val now = SystemClock.uptimeMillis()
        val live = animating()
        val t = (now - t0) / 1000f

        // breathing, hop and tap spring
        var sy = 1f; var sx = 1f; var ty = 0f
        if (live) {
            val b = sin(t * 2 * PI.toFloat() / m.breath)
            sy += 0.014f * m.amp * b; sx -= 0.007f * m.amp * b
            if (m.hop) { val h = max(0f, sin(t * PI.toFloat() * 2 / 1.1f)); ty -= h * h * s * 0.037f }
            if (tapAt >= 0) {
                val d = (now - tapAt) / 1000f
                if (d > 1.1f) tapAt = -1 else {
                    val k = exp(-5f * d) * cos(d * 18f)
                    sy -= 0.10f * k; sx += 0.07f * k
                    ty -= max(0f, sin(min(d, .45f) / .45f * PI.toFloat())) * s * 0.047f
                }
            }
        }
        c.save()
        c.translate(0f, ty)
        c.scale(sx, sy, left + s / 2f, top + s * 0.88f)

        // body, cross-faded on mood change
        dst.set(left, top, left + s, top + s)
        val fade = if (prevBody != null) min(1f, (now - fadeAt) / 600f) else 1f
        prevBody?.let { if (fade < 1f && it != m.body) drawBody(c, it, 1f) }
        drawBody(c, m.body, fade)
        if (fade >= 1f) prevBody = null

        // inner glow, flickering softly
        val n = if (live) 0.6f * sin(t * 1.7f) + 0.3f * sin(t * 4.3f + 1) + 0.1f * sin(t * 9.1f + 2) else 0f
        val g = max(0f, m.glow * (0.88f + 0.12f * n))
        if (g > 0f) radial(c, left + s * 0.50f, top + s * 0.545f, s * 0.24f, 0xFFFFD678.toInt(), 0.55f * g, 0.18f * g)

        // candle light on the body
        if (m.body == Body.CANDLE) {
            val f = if (live) 0.55f * sin(t * 7.3f) + 0.3f * sin(t * 13.1f + 1) + 0.15f * sin(t * 29f + 2) else 0f
            val fx = left + s * 0.742f; val fy = top + s * 0.612f
            radial(c, fx - s * 0.08f, fy, s * 0.31f, 0xFFFFA53C.toInt(), 0.6f + 0.25f * f, 0.28f)
            radial(c, fx, fy, s * 0.045f * (1 + 0.1f * f), 0xFFFFF0B4.toInt(), 0.9f * (0.7f + 0.3f * f), 0f)
        }

        // eyes: blink and look around
        var lid = 1f
        if (live) {
            if (now >= blinkAt && blinkStart < 0) blinkStart = now
            if (blinkStart >= 0) {
                val d = (now - blinkStart).toFloat()
                if (d < 150f) lid = 1f - sin(d / 150f * PI.toFloat()) * 0.92f
                else { blinkStart = -1; blinkAt = now + if (Random.nextFloat() < .2f) 180 else 2800 + Random.nextLong(4200) }
            }
            if (now >= lookAt) {
                val r = Random.nextFloat()
                ltx = if (m.look) 4f else if (r < .4f) -3.5f else if (r < .8f) 3.5f else 0f
                lty = (Random.nextFloat() - .5f) * 2f
                lookAt = now + if (m.look) 1800 else 5000 + Random.nextLong(7000)
                lookBackAt = if (!m.look && ltx != 0f) now + 1400 else -1
            }
            if (lookBackAt in 0..now) { ltx = 0f; lty = 0f; lookBackAt = -1 }
            lx += (ltx - lx) * 0.12f; ly += (lty - ly) * 0.12f
        } else { lx = 0f; ly = 0f }

        val u = s * 0.336f / 120f
        c.save()
        c.translate(left + s * 0.50f, top + s * 0.555f)
        c.scale(u, u)
        drawFace(c, m, lid, lx, ly + m.lookY)
        c.restore()
        c.restore()

        if (live) postInvalidateOnAnimation()
    }

    private fun drawBody(c: Canvas, b: Body, alpha: Float) {
        val bmp = body(b)
        src.set(0, 0, bmp.width, bmp.height)
        bmpPaint.alpha = (alpha * 255).toInt()
        c.drawBitmap(bmp, src, dst, bmpPaint)
    }

    private fun radial(c: Canvas, x: Float, y: Float, r: Float, color: Int, a0: Float, a1: Float) {
        fun a(v: Float) = Color.argb((v.coerceIn(0f, 1f) * 255).toInt(), Color.red(color), Color.green(color), Color.blue(color))
        glowPaint.shader = RadialGradient(x, y, r, intArrayOf(a(a0), a(a1), a(0f)), floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, glowPaint)
    }

    private fun drawFace(c: Canvas, m: Mood, lid: Float, lx: Float, ly: Float) {
        stroke.color = EYE
        when (m.eyes) {
            Eyes.HAPPY, Eyes.CLOSED -> {
                stroke.strokeWidth = 3.5f
                for (ex in floatArrayOf(-20f, 20f)) {
                    path.reset()
                    if (m.eyes == Eyes.HAPPY) { path.moveTo(ex - 10, -4f); path.quadTo(ex, -16f, ex + 10, -4f) }
                    else { path.moveTo(ex - 10, -8f); path.quadTo(ex, 2f, ex + 10, -8f) }
                    c.drawPath(path, stroke)
                }
            }
            else -> {
                val k = max(.06f, lid * if (m.eyes == Eyes.TIRED) .62f else 1f)
                for (ex in floatArrayOf(-20f, 20f)) {
                    c.save(); c.translate(ex, -6f); c.scale(1f, k)
                    fill.color = EYE; oval.set(-10f, -12f, 10f, 12f); c.drawOval(oval, fill)
                    fill.color = PUPIL; oval.set(-6.5f + lx * .6f, -7.5f + ly * .6f, 6.5f + lx * .6f, 7.5f + ly * .6f); c.drawOval(oval, fill)
                    fill.color = Color.WHITE
                    c.drawCircle(-3.5f + lx * .8f, -5f + ly * .8f, 3.2f, fill)
                    fill.alpha = 204; c.drawCircle(3.5f + lx * .8f, 4f + ly * .8f, 1.4f, fill); fill.alpha = 255
                    c.restore()
                }
            }
        }
        stroke.color = EYE; stroke.strokeWidth = 3f
        when (m.brows) {
            Brows.SAD -> { line(c, -31f, -24f, -12f, -29f); line(c, 12f, -29f, 31f, -24f) }
            Brows.WORRY -> { line(c, -30f, -26f, -12f, -23f); line(c, 12f, -23f, 30f, -26f) }
            Brows.RAISED -> { line(c, -29f, -24f, -12f, -24f); path.reset(); path.moveTo(12f, -27f); path.quadTo(21f, -36f, 30f, -29f); c.drawPath(path, stroke) }
            Brows.NONE -> {}
        }
        if (m.blush) {
            fill.color = BLUSH; fill.alpha = 115
            oval.set(-38f, 3.5f, -22f, 12.5f); c.drawOval(oval, fill)
            oval.set(22f, 3.5f, 38f, 12.5f); c.drawOval(oval, fill)
            fill.alpha = 255
        }
        stroke.color = MOUTH; stroke.strokeWidth = 3f
        path.reset()
        when (m.mouth) {
            Mouth.SMILE -> { path.moveTo(-9f, 14f); path.quadTo(0f, 22f, 9f, 14f) }
            Mouth.GRIN -> { path.moveTo(-11f, 12f); path.quadTo(0f, 28f, 11f, 12f); path.close() }
            Mouth.O -> path.addOval(RectF(-4f, 8f, 4f, 18f), Path.Direction.CW)
            Mouth.FROWN -> { path.moveTo(-9f, 20f); path.quadTo(0f, 11f, 9f, 20f) }
            Mouth.FLAT -> { path.moveTo(-7f, 17f); path.lineTo(7f, 17f) }
            Mouth.WAVE -> { path.moveTo(-11f, 16f); path.quadTo(-5.5f, 11f, 0f, 16f); path.quadTo(5.5f, 21f, 11f, 16f) }
            Mouth.SMALL -> { path.moveTo(-5f, 15f); path.quadTo(0f, 19f, 5f, 15f) }
        }
        if (m.mouth == Mouth.GRIN || m.mouth == Mouth.O) { fill.color = MOUTH_IN; c.drawPath(path, fill) }
        c.drawPath(path, stroke)
    }

    private fun line(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) = c.drawLine(x1, y1, x2, y2, stroke)

    companion object {
        private const val EYE = 0xFF1E1A22.toInt()
        private const val PUPIL = 0xFF3A2A26.toInt()
        private const val BLUSH = 0xFFFF8A78.toInt()
        private const val MOUTH = 0xFF3A1C24.toInt()
        private const val MOUTH_IN = 0xFF5B1F2A.toInt()

        /** Picks the mood from the schedule, first match wins. */
        fun moodFor(configured: Boolean, power: Power, now: LocalDateTime, since: LocalDateTime?, next: LocalDateTime?, offTodayMin: Int): Mood {
            if (!configured || power == Power.UNKNOWN) return Mood.CONFUSED
            if (power == Power.ON && since != null && !since.isAfter(now) && !since.plusMinutes(10).isBefore(now)) return Mood.JOY
            if (power == Power.OFF) return Mood.CANDLE
            if (next != null && !next.isAfter(now.plusMinutes(30))) return Mood.ALERT
            val night = now.hour >= 23 || now.hour < 7
            if (night) {
                val morning = (if (now.hour >= 23) now.toLocalDate().plusDays(1) else now.toLocalDate()).atTime(7, 0)
                if (next == null || !next.isBefore(morning)) return Mood.SLEEP
            }
            return when {
                offTodayMin == 0 -> Mood.RADIANT
                offTodayMin <= 360 -> Mood.CALM
                offTodayMin <= 720 -> Mood.SAD
                else -> Mood.CANDLE
            }
        }
    }
}
