package app.svitlograf

import android.content.Context
import android.graphics.*
import android.os.Build
import android.util.AttributeSet
import android.view.View
import androidx.annotation.RequiresApi
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors

class EdgePages(context: Context, attrs: AttributeSet) : SwipePages(context, attrs) {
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

    // On phones the page covers the root. Paint its gradient once inside the shared
    // recording so the page, blur strips and lens see exactly the same backing.
    private var backdrop: android.graphics.drawable.Drawable? = null
    internal fun takeBackdrop(root: View) {
        backdrop = root.background
        root.background = null
        invalidate()
    }

    private fun drawBackdrop(canvas: Canvas) {
        val fill = backdrop ?: return
        fill.setBounds(0, 0, width, height)
        val view = getChildAt(0) as? MeadowView
        canvas.save()
        if (view != null && view.visibility == VISIBLE && view.alpha == 1f && view.matrix.isIdentity) {
            val covered = view.opaqueSkyHeight()
            if (covered > 0) canvas.clipOutRect(view.left, view.top, view.right, view.top + covered)
        }
        fill.draw(canvas)
        canvas.restore()
    }

    private var glassNav: View? = null
    private var navLeft = 0
    internal var glassStyle = GlassStyle()
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    fun follow(nav: View) {
        if (Build.VERSION.SDK_INT >= 33 && Glass.enabled(context)) glassNav = nav
        viewTreeObserver.addOnPreDrawListener {
            val space = height - nav.top
            val offset = nav.translationY.toInt().coerceIn(0, (space - navigation).coerceAtLeast(0))
            if (room != space || shift != offset || (glassNav != null && navLeft != nav.left)) {
                navLeft = nav.left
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
        if (width == 0 || height == 0 || room <= 0) {
            drawBackdrop(canvas)
            return super.dispatchDraw(canvas)
        }
        val e = edges ?: Edges().also { edges = it }
        val bottom = height - e.bottom + shift
        val blur = e.blur
        if (Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated && blur != null) {
            // Record the page once. Only the two narrow strips need offscreen layers.
            val content = blur.content.beginRecording()
            if (backdrop != null) drawBackdrop(content) else content.drawColor(surface)
            super.dispatchDraw(content)
            blur.content.endRecording()
            // Only clip the final copy. The effects still sample the complete scene.
            canvas.save()
            if (backdrop != null) canvas.clipRect(0, e.coveredTop, width, bottom + e.bottom - e.coveredBottom)
            canvas.drawRenderNode(blur.content)
            canvas.restore()
            blur.draw(canvas, blur.top, 0)
            blur.draw(canvas, blur.bottom, bottom)
            if (Build.VERSION.SDK_INT >= 33) glassNav?.let { blur.refract(canvas, it) }
        } else {
            drawBackdrop(canvas)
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
        val coveredTop = (top * plateau(true) - 2).toInt().coerceAtLeast(0)
        val coveredBottom = (bottom * plateau(false) - 2).toInt().coerceAtLeast(0)
        val topPaint = fade(top, true, surface)
        val bottomPaint = fade(bottom, false, surface)
        val blur = if (Build.VERSION.SDK_INT >= 31 && isHardwareAccelerated) Blur(top, bottom) else null
    }

    private fun plateau(top: Boolean) = if (top) .62f else .64f

    private fun fade(size: Int, top: Boolean, color: Int) = Paint().apply {
        val end = size.coerceAtLeast(1).toFloat()
        shader = LinearGradient(0f, if (top) 0f else end, 0f, if (top) end else 0f,
            intArrayOf(color, color, ColorUtils.setAlphaComponent(color, 0)),
            floatArrayOf(0f, plateau(top), 1f), Shader.TileMode.CLAMP)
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

        private var pill: RenderNode? = null
        private var style: GlassStyle? = null

        @RequiresApi(33)
        fun refract(canvas: Canvas, nav: View) {
            val w = nav.width
            val h = nav.height
            if (w <= 0 || h <= 0 || nav.y >= height) return
            val node = pill ?: RenderNode("Glass navigation").also { pill = it }
            if (node.width != w || node.height != h || style?.sameLens(glassStyle) != true) {
                style = glassStyle
                node.setPosition(0, 0, w, h)
                val lens = Glass.Lens.create() ?: run { pill = null; glassNav = null; return }
                lens.size(w.toFloat(), h.toFloat(), h / 2f, dp, glassStyle)
                node.setRenderEffect(lens.effect(dp, glassStyle))
            }
            val recording = node.beginRecording()
            recording.translate(-nav.x, -nav.y)
            recording.drawRenderNode(content)
            node.endRecording()
            canvas.save()
            canvas.translate(nav.x, nav.y)
            canvas.drawRenderNode(node)
            canvas.restore()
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
