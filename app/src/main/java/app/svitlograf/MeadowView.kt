package app.svitlograf

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import java.lang.ref.WeakReference
import java.time.LocalDateTime
import java.util.concurrent.Executors

// A 480 x 1000 scene is framed in the content pane, excluding the navigation rail.
internal class SceneFrame {
    var sx = 1f
        private set
    var sy = 1f
        private set
    var x = 0f
        private set
    var y = 0f
        private set

    fun fit(w: Int, h: Int) {
        sx = w / 480f
        sy = h / 1000f
        x = 0f
        y = 0f
        // Keep the original portrait composition on regular phones and in the small preview.
        if (w <= 0 || h <= 0 || w.toFloat() / h in .40f..0.54f) return
        sx = maxOf(sx, sy)
        sy = sx
        val focus = 686f
        val cx = 240f
        x = (w / 2f - cx * sx).coerceIn(minOf(0f, w - sx * 480f), 0f)
        y = (h / 2f - focus * sy).coerceIn(minOf(0f, h - sy * 1000f), 0f)
    }
}

internal class MeadowView(context: Context, private val clear: Boolean = false) : View(context) {
    private val power = context.getSystemService(PowerManager::class.java)
    private val lowRam = context.getSystemService(ActivityManager::class.java).isLowRamDevice
    private var reduced = lowRam
    private var scene: Meadow? = null
    var forcedHour: Float? = null
        set(value) {
            field = value
            refresh()
        }
    private val ready get() = scene != null
    private val frame = SceneFrame()
    private fun fitted(): SceneFrame {
        frame.fit(width, height)
        return frame
    }

    internal fun opaqueSkyHeight(): Int {
        if (!ready) return 0
        val end = 686
        val f = fitted()
        return ((f.y + f.sy * end).toInt() - 1).coerceIn(0, height)
    }

    private var visible = false
    private var requested = false
    private var paused = true
    private var frameDelay = 40L
    private var lastCheck = -5000L
    private var deadline = 0L
    private var heldAt = 0L
    private val wash = Paint()
    private var washWidth = 0
    private var washColor = 0
    private fun drawVeil(canvas: Canvas, color: Int) {
        val fill = ((veil * 255 / 100) shl 24) or color
        if (resources.configuration.screenWidthDp < 600) {
            canvas.drawColor(fill)
            return
        }
        // Only strengthen the leading edge under headings and time labels on rail layouts.
        if (washWidth != width || washColor != fill) {
            val density = resources.displayMetrics.density
            val edge = (maxOf(veil * 255 / 100, (veil * 9).coerceAtMost(205)) shl 24) or color
            wash.shader = LinearGradient(100f * density, 0f, minOf(width.toFloat(), 500f * density), 0f,
                edge, fill, Shader.TileMode.CLAMP)
            washWidth = width
            washColor = fill
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), wash)
    }

    var veil = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var hold = false
        set(value) {
            if (field == value) return
            field = value
            if (value) heldAt = SystemClock.uptimeMillis()
            refresh()
        }

    fun canMeasure() = active() && ready && !power.isPowerSaveMode &&
        ValueAnimator.areAnimatorsEnabled() && demoStart == null
    private var local = LocalDateTime.now(KYIV)
    private var solar = Meadow.solar(local)
    var demoStart: Long? = null
        set(value) {
            field = value
            lastCheck = -5000L
            refresh()
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = false
    }

    fun resume(active: Boolean) {
        paused = !active
        if (active) lastCheck = -5000L
        refresh()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        visible = isVisible
        refresh()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        refresh()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // Reuse one full-resolution frame across the page, blur strips and navigation lens.
        // A preview draws only once, so a second full-screen buffer would just add bandwidth.
        if (!clear && !lowRam && isHardwareAccelerated) setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(next)
        super.onDetachedFromWindow()
    }

    private val next = Runnable { if (active()) invalidate() }
    private fun active() = !paused && visible && isAttachedToWindow && hasWindowFocus()

    private fun refresh() {
        removeCallbacks(next)
        deadline = 0L
        if (!active()) return
        if (!requested && !ready && isHardwareAccelerated) {
            requested = true
            val density = if (lowRam) 1f else 1.65f
            val ref = WeakReference(this)
            worker.execute {
                val art = cache.get() ?: MeadowArt(density).also { cache = WeakReference(it) }
                ref.get()?.post {
                    ref.get()?.apply {
                        scene = Meadow(art)
                        (parent as? EdgePages)?.invalidate()
                        invalidate()
                    }
                }
            }
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!requested && !ready && active() && isHardwareAccelerated) refresh()
        if (!ready) return
        if (width <= 0 || height <= 0) return
        val ms = if (hold) heldAt else SystemClock.uptimeMillis()
        if (ms-lastCheck >= 2000) {
            val hot = Build.VERSION.SDK_INT >= 29 && power.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
            val freeze = power.isPowerSaveMode || !ValueAnimator.areAnimatorsEnabled()
            reduced = hot || lowRam || freeze
            frameDelay = when {
                freeze -> 60000L
                reduced -> 80L
                clear || demoStart != null -> 38L
                else -> 50L
            }
            local = LocalDateTime.now(KYIV)
            solar = Meadow.solar(local)
            lastCheck = ms
        }
        val hour = if (demoStart != null && frameDelay < 60000L)
            (10f + ((ms-demoStart!!)%60000)/2500f)%24f
        else ((local.toLocalTime().toNanoOfDay()/1_000_000L + ms-lastCheck)%86_400_000L)/3_600_000f
        val time = if (frameDelay >= 60000L) 3f else (ms % 3600000)/1000f
        canvas.save()
        val f = fitted()
        canvas.translate(f.x, f.y)
        canvas.scale(f.sx, f.sy)
        scene?.draw(canvas,forcedHour ?: hour,time,solar.first,solar.second,reduced,(480f*f.sx).toInt(),(1000f*f.sy).toInt())
        canvas.restore()
        if (!clear && veil > 0) {
            val dark = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            drawVeil(canvas, if (dark) 0x08101f else 0xffffff)
        }
        removeCallbacks(next)
        if (active() && !hold) {
            // Aim just ahead of vsync. Keep the background clock independent of UI invalidation.
            deadline = nextDeadline(ms, deadline, frameDelay)
            postDelayed(next, (deadline - SystemClock.uptimeMillis() - 7L).coerceAtLeast(1))
        }
    }

    companion object {
        internal fun nextDeadline(now: Long, previous: Long, period: Long): Long {
            val drift = now - previous
            return if (period == 50L && drift in -8L..16L) previous + period else now + period
        }

        private val worker = Executors.newSingleThreadExecutor()
        private var cache = WeakReference<MeadowArt>(null)
    }
}
