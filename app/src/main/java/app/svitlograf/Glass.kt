package app.svitlograf

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.PaintDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.annotation.RequiresApi
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.core.view.doOnLayout
import com.google.android.material.R.attr
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors

internal object Glass {
    const val KEY = "glass"
    fun enabled(ctx: Context) = ctx.getSharedPreferences(Prefs.NAME, 0).getBoolean(KEY, false)
    private fun View.color(id: Int) = MaterialColors.getColor(this, id)
    private fun Int.alpha(a: Int) = ColorUtils.setAlphaComponent(this, a)

    fun install(root: ViewGroup, nav: View? = null, rail: Boolean = false,
                style: GlassStyle = GlassStyle.load(root.context)) {
        backdrop(root)
        cards(root, style)
        if (nav != null) navigation(nav, rail, style)
    }

    fun backdrop(root: ViewGroup) {
        val surface = root.color(attr.colorSurface)
        val a = ColorUtils.blendARGB(surface, root.color(androidx.appcompat.R.attr.colorPrimary), .30f)
        val b = ColorUtils.blendARGB(surface, root.color(attr.colorTertiary), .34f)
        root.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(a, surface, b))
    }

    fun cards(root: ViewGroup, style: GlassStyle) {
        fun decorate(v: View) {
            when (v) {
                is MaterialCardView -> card(v, style)
                is ViewGroup -> v.children.forEach(::decorate)
            }
        }
        decorate(root)
    }

    fun navigation(nav: View, rail: Boolean, style: GlassStyle) {
        val surface = nav.color(attr.colorSurface)
        nav.backgroundTintList = null
        val alpha = (100 - style[GlassSetting.BAR]) * 255 / 100
        nav.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(surface.alpha(alpha), surface.alpha((alpha * (1 + style.shine * .5f)).toInt().coerceAtMost(255)))).apply {
            cornerRadius = if (rail) 0f else 1000f
            setStroke(style.pixels(nav.resources.displayMetrics.density), style.line)
        }
    }

    fun card(card: MaterialCardView, style: GlassStyle) {
        val pane = card.getChildAt(0)?.background as? Pane
        if (pane == null) card.setCardBackgroundColor(card.cardBackgroundColor.defaultColor.alpha(style.alpha))
        else pane.update(style)
        card.strokeWidth = style.pixels(card.resources.displayMetrics.density)
        card.strokeColor = style.line
    }

    fun tint(card: MaterialCardView, color: Int, enabled: Boolean, style: GlassStyle) {
        if (!enabled) return card.setCardBackgroundColor(color)
        val child = card.getChildAt(0) ?: return
        card.setCardBackgroundColor(Color.TRANSPARENT)
        if ((child.background as? Pane)?.tone != color) child.background = Pane(card, color, style)
        Glass.card(card, style)
    }

    private class Pane(val card: MaterialCardView, val tone: Int, private var style: GlassStyle) : PaintDrawable() {
        private val dp = card.resources.displayMetrics.density
        private val surface = card.color(attr.colorSurface)
        private val a = ColorUtils.blendARGB(surface, card.color(androidx.appcompat.R.attr.colorPrimary), .30f)
        private val b = ColorUtils.blendARGB(surface, card.color(attr.colorTertiary), .34f)
        init { setCornerRadius(card.radius) }
        private val lens = if (Build.VERSION.SDK_INT >= 33) Lens.create() else null
        private val xy = IntArray(2)
        private var fieldWidth = 0
        private var fieldHeight = 0

        fun update(next: GlassStyle) {
            if (next.alpha == style.alpha && next.shine == style.shine && next.tint == style.tint) return
            style = next
            onBoundsChange(bounds)
            invalidateSelf()
        }

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0 || h <= 0) return
            val fill = ColorUtils.blendARGB(surface, tone, style.tint)
            paint.shader = LinearGradient(0f, 0f, w, h, intArrayOf(
                ColorUtils.blendARGB(fill, Color.WHITE, style.shine * .45f).alpha(style.alpha),
                fill.alpha(style.alpha), ColorUtils.blendARGB(fill, b, style.shine * .25f).alpha(style.alpha)),
                null, Shader.TileMode.CLAMP)
            if (Build.VERSION.SDK_INT >= 33 && lens != null) {
                lens.size(w, h, card.radius, dp, style)
                fieldWidth = 0
            }
        }

        override fun draw(canvas: Canvas) {
            if (Build.VERSION.SDK_INT >= 33 && lens != null && canvas.isHardwareAccelerated) {
                // In split screen the window can resize without changing this card's bounds.
                val root = card.rootView
                if (fieldWidth != root.width || fieldHeight != root.height || fieldWidth == 0) {
                    fieldWidth = root.width.coerceAtLeast(1)
                    fieldHeight = root.height.coerceAtLeast(1)
                    lens.field(fieldWidth, fieldHeight, a, surface, b, tone, style)
                }
                card.getLocationInWindow(xy)
                lens.draw(canvas, xy[0], xy[1], bounds)
            } else super.draw(canvas)
        }
    }

    fun chips(group: ChipGroup, style: GlassStyle = GlassStyle.load(group.context)) {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val fill = ColorStateList(states, intArrayOf(group.color(attr.colorSecondaryContainer).alpha(style.alpha),
            group.color(attr.colorSurface).alpha(style.alpha)))
        group.children.filterIsInstance<Chip>().forEach {
            it.chipBackgroundColor = fill
            it.chipStrokeWidth = group.resources.displayMetrics.density * style.width
            it.chipStrokeColor = ColorStateList.valueOf(style.line)
        }
    }

    fun move(group: ChipGroup, from: Int, to: Int) {
        if (from == to || from < 0 || to < 0 || !ValueAnimator.areAnimatorsEnabled()) return
        val start = group.getChildAt(from) ?: return
        val end = group.getChildAt(to) ?: return
        group.doOnLayout {
            if (end.parent !== group || start.parent !== group) return@doOnLayout
            val blob = GradientDrawable().apply {
                cornerRadius = 1000f
                setColor(group.color(androidx.appcompat.R.attr.colorPrimary).alpha(60))
            }
            val x = start.x + start.width / 2
            val y = start.y + start.height / 2
            val dx = end.x + end.width / 2 - x
            val dy = end.y + end.height / 2 - y
            group.overlay.add(blob)
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 310
                addUpdateListener {
                    val t = it.animatedFraction
                    val stretch = t * (1 - t)
                    val w = (start.width * (1 - t) + end.width * t) / 2 +
                        minOf(kotlin.math.abs(dx), end.width.toFloat()) * stretch * 1.65f
                    val h = end.height * (.36f - stretch * .24f)
                    val cx = x + dx * t
                    val cy = y + dy * t
                    blob.setBounds((cx-w).toInt(), (cy-h).toInt(), (cx+w).toInt(), (cy+h).toInt())
                    blob.alpha = (60 * 4 * stretch).toInt()
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) { group.overlay.remove(blob) }
                })
                start()
            }
        }
    }

    @RequiresApi(33)
    class Lens private constructor() {
        companion object {
            @Volatile private var supported = true
            fun create(): Lens? = if (!supported) null else try {
                Lens()
            } catch (e: IllegalArgumentException) {
                supported = false
                android.util.Log.w("Glass", "Shader unavailable", e)
                null
            }
        }
        private val shader = RuntimeShader("""
            uniform shader scene;
            uniform float2 extent;
            uniform float2 origin;
            uniform float radius;
            uniform float dp;
            uniform float4 tint;
            uniform float opacity;
            uniform float gloss;
            uniform float bend;
            half4 main(float2 p) {
                float2 c = p - extent * 0.5;
                float2 q = abs(c) - extent * 0.5 + radius;
                float side = max(q.x, q.y);
                // The flat interior has a zero normal, zero gloss and full coverage.
                if (side <= min(0.0, radius - 14.0 * dp)) {
                    return half4(mix(scene.eval(origin + p).rgb, tint.rgb, tint.a), 1.0) * opacity;
                }
                float2 v = max(q, 0.0);
                float len = length(v);
                float d = radius - len - min(side, 0.0);
                if (d <= -0.5) return half4(0.0);
                float2 n = sign(c) * v / max(len, 0.001);
                float edge = 1.0 - smoothstep(0.0, 14.0 * dp, d);
                float2 uv = p - n * edge * bend * dp;
                float3 base = scene.eval(origin + uv).rgb;
                float shine = max(0.0, dot(n, float2(-0.6, -0.8)));
                float3 col = mix(base, tint.rgb, tint.a);
                col = mix(col, float3(1.0), gloss * edge * (0.12 + shine * 0.66));
                return half4(col, 1.0) * (opacity * smoothstep(-0.5, 0.5, d));
            }
        """)
        private val paint = Paint()
        fun size(w: Float, h: Float, radius: Float, dp: Float, style: GlassStyle) {
            shader.setFloatUniform("extent", w, h)
            shader.setFloatUniform("radius", minOf(radius, w / 2, h / 2))
            shader.setFloatUniform("dp", dp)
            shader.setFloatUniform("gloss", style.shine)
            shader.setFloatUniform("bend", style[GlassSetting.BEND] * .2f)
        }
        fun field(w: Int, h: Int, a: Int, surface: Int, b: Int, tone: Int, style: GlassStyle) {
            shader.setInputShader("scene", LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(a, surface, b), null, Shader.TileMode.CLAMP))
            shader.setFloatUniform("tint", Color.red(tone) / 255f, Color.green(tone) / 255f, Color.blue(tone) / 255f, style.tint)
            shader.setFloatUniform("opacity", style.alpha / 255f)
            shader.setFloatUniform("bend", 10f)
        }
        fun draw(canvas: Canvas, x: Int, y: Int, bounds: Rect) {
            shader.setFloatUniform("origin", x.toFloat(), y.toFloat())
            paint.shader = shader
            canvas.drawRect(bounds, paint)
        }
        fun effect(dp: Float, style: GlassStyle): RenderEffect {
            shader.setFloatUniform("opacity", 1f)
            shader.setFloatUniform("origin", 0f, 0f)
            shader.setFloatUniform("tint", 0f, 0f, 0f, 0f)
            val refraction = RenderEffect.createRuntimeShaderEffect(shader, "scene")
            val blur = style[GlassSetting.BLUR] * dp
            return if (blur == 0f) refraction else RenderEffect.createChainEffect(refraction,
                RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP))
        }
    }
}
