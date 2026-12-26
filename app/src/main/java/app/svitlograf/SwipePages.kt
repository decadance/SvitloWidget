package app.svitlograf

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import androidx.core.view.children
import kotlin.math.abs

open class SwipePages(context: Context, attrs: AttributeSet) : FrameLayout(context, attrs) {
    private val config = ViewConfiguration.get(context)
    private val slop = config.scaledTouchSlop
    private var pages = emptyList<View>()
    private lateinit var prepare: (Int) -> Unit
    private lateinit var select: (Int) -> Unit
    private var from = -1
    private var to = -1
    private var startX = 0f
    private var startY = 0f
    private var eligible = false
    private var settling: ValueAnimator? = null
    private var tracker: VelocityTracker? = null

    fun bind(ids: List<Int>, prepare: (Int) -> Unit, select: (Int) -> Unit) {
        pages = ids.map { findViewById(it) }
        this.prepare = prepare
        this.select = select
    }

    private fun reserved(view: View, x: Int, y: Int, rect: Rect): Boolean {
        if (view.visibility != VISIBLE || !view.getGlobalVisibleRect(rect) || !rect.contains(x, y)) return false
        if (view is androidx.appcompat.widget.SwitchCompat) {
            // A drag on the thumb belongs to the switch. Its full-width label still allows paging.
            val area = (64 * resources.displayMetrics.density).toInt()
            return if (view.layoutDirection == LAYOUT_DIRECTION_RTL) x <= rect.left + area else x >= rect.right - area
        }
        if (view is CompoundButton || view is HorizontalScrollView) return true
        return view is ViewGroup && view.children.any { reserved(it, x, y, rect) }
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (settling != null) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = e.x
                startY = e.y
                val current = pages.firstOrNull { it.visibility == VISIBLE }
                eligible = current != null && !reserved(current, e.rawX.toInt(), e.rawY.toInt(), Rect())
            }
            MotionEvent.ACTION_POINTER_DOWN -> eligible = false
            MotionEvent.ACTION_MOVE -> if (eligible) {
                val dx = e.x - startX
                val dy = e.y - startY
                if (abs(dy) > slop && abs(dy) >= abs(dx)) eligible = false
                if (abs(dx) > slop && abs(dx) > abs(dy) * 1.45f) {
                    val i = pages.indexOfFirst { it.visibility == VISIBLE }
                    val j = i + if (dx < 0) 1 else -1
                    eligible = false
                    if (i < 0 || j !in pages.indices) return false
                    from = i
                    to = j
                    parent?.requestDisallowInterceptTouchEvent(true)
                    tracker = VelocityTracker.obtain().also { it.addMovement(e) }
                    pages[to].visibility = VISIBLE
                    prepare(to)
                    drag(dx)
                    return true
                }
            }
        }
        return false
    }

    private fun drag(delta: Float) {
        val sign = from - to
        val distance = (delta * sign).coerceIn(0f, width.toFloat())
        pages[from].translationX = sign * distance
        pages[to].translationX = sign * (distance - width)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (settling != null) return true
        if (to < 0) {
            if (eligible && e.actionMasked == MotionEvent.ACTION_MOVE) onInterceptTouchEvent(e)
            return true
        }
        tracker?.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> drag(e.x - startX)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                val sign = from - to
                val current = pages[from].translationX
                tracker?.computeCurrentVelocity(1000)
                val speed = (tracker?.xVelocity ?: 0f) * sign
                val fling = 550 * resources.displayMetrics.density
                val commit = e.actionMasked == MotionEvent.ACTION_UP &&
                    (speed > fling || (speed > -fling && abs(current) > width * .27f))
                val target = if (commit) sign * width.toFloat() else 0f
                val index = to
                val animation = ValueAnimator.ofFloat(current, target).apply {
                    duration = 210
                    interpolator = DecelerateInterpolator()
                    addUpdateListener { drag(it.animatedValue as Float) }
                    addListener(object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            resetSwipe()
                            if (commit) select(index)
                        }
                    })
                }
                settling = animation
                animation.start()
            }
        }
        return true
    }

    fun resetSwipe() {
        settling?.apply { removeAllListeners(); removeAllUpdateListeners(); cancel() }
        settling = null
        tracker?.recycle()
        tracker = null
        eligible = false
        if (to >= 0) {
            pages[to].visibility = GONE
            pages[to].translationX = 0f
            pages[from].translationX = 0f
            to = -1
        }
    }

    override fun onDetachedFromWindow() {
        resetSwipe()
        super.onDetachedFromWindow()
    }
}
