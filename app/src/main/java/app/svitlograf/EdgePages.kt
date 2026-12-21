package app.svitlograf

import android.content.Context
import android.graphics.*
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors

class EdgePages(context: Context, attrs: AttributeSet) : FrameLayout(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val surface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface)
    private var status = 0
    private var navigation = 0
    private var room = 0
    private var shift = 0
    private var edges: Edges? = null

    fun setBars(top: Int, bottom: Int) {
        if (status == top && navigation == bottom) return
        status = top
        navigation = bottom
        edges = null
        invalidate()
    }

    fun follow(nav: View) {
        viewTreeObserver.addOnPreDrawListener {
            val space = height - nav.top
            val offset = nav.translationY.toInt().coerceIn(0, (space - navigation).coerceAtLeast(0))
            if (room != space || shift != offset) {
                if (room != space) edges = null
                room = space
                shift = offset
                invalidate()
            }
            true
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        edges = null
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (width == 0 || height == 0 || room <= 0) return super.dispatchDraw(canvas)
        val e = edges ?: Edges().also { edges = it }
        val bottom = height - e.bottom + shift
        val blur = e.blur
        if (Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated && blur != null) {
            // Record the page once. Only the two narrow strips need offscreen layers.
            val content = blur.content.beginRecording()
            content.drawColor(surface)
            super.dispatchDraw(content)
            blur.content.endRecording()
            canvas.drawRenderNode(blur.content)
            blur.draw(canvas, blur.top, 0)
            blur.draw(canvas, blur.bottom, bottom)
        } else {
            super.dispatchDraw(canvas)
            canvas.drawRect(0f, 0f, width.toFloat(), e.top.toFloat(), e.topPaint)
            canvas.save()
            canvas.translate(0f, bottom.toFloat())
            canvas.drawRect(0f, 0f, width.toFloat(), e.bottom.toFloat(), e.bottomPaint)
            canvas.restore()
        }
    }

    private inner class Edges {
        val top = if (status > 0) status + (12 * dp).toInt() else 0
        val bottom = room + (12 * dp).toInt()
        val topPaint = fade(top, true, surface)
        val bottomPaint = fade(bottom, false, surface)
        val blur = if (Build.VERSION.SDK_INT >= 31 && isHardwareAccelerated) Blur(top, bottom) else null
    }

    private fun fade(size: Int, top: Boolean, color: Int) = Paint().apply {
        val end = size.coerceAtLeast(1).toFloat()
        shader = LinearGradient(0f, if (top) 0f else end, 0f, if (top) end else 0f,
            intArrayOf(color, color, ColorUtils.setAlphaComponent(color, 0)),
            floatArrayOf(0f, if (top) .62f else .64f, 1f), Shader.TileMode.CLAMP)
    }

    @RequiresApi(31)
    private inner class Blur(topSize: Int, bottomSize: Int) {
        val content = RenderNode("Pages").apply {
            setPosition(0, 0, this@EdgePages.width, this@EdgePages.height)
        }
        val top = strip(topSize, true)
        val bottom = strip(bottomSize, false)

        private fun strip(size: Int, top: Boolean) = RenderNode("Edge").apply {
            setPosition(0, 0, this@EdgePages.width, size)
            val blur = RenderEffect.createBlurEffect(9 * dp, 9 * dp, Shader.TileMode.CLAMP)
            val tint = BlendModeColorFilter(ColorUtils.setAlphaComponent(surface, if (top) 146 else 78), BlendMode.SRC_OVER)
            val tinted = RenderEffect.createColorFilterEffect(tint, blur)
            val mask = RenderEffect.createShaderEffect(fade(size, top, Color.WHITE).shader)
            setRenderEffect(RenderEffect.createBlendModeEffect(tinted, mask, BlendMode.DST_IN))
        }

        fun draw(canvas: Canvas, strip: RenderNode, y: Int) {
            if (strip.height == 0) return
            val recording = strip.beginRecording()
            recording.translate(0f, -y.toFloat())
            recording.drawRenderNode(content)
            strip.endRecording()
            canvas.save()
            canvas.translate(0f, y.toFloat())
            canvas.drawRenderNode(strip)
            canvas.restore()
        }
    }
}
