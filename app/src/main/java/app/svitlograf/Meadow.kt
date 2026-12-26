package app.svitlograf

import android.graphics.*
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.ColorUtils
import java.time.LocalDateTime
import kotlin.math.*
import kotlin.random.Random

/** A fixed landscape in a 480 x 1000 portrait viewport. */
internal class Meadow(private val art: MeadowArt) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val dst = RectF()
    private val visible = Rect()
    private val rng = Random(774)
    private fun rand() = rng.nextFloat()
    private val stars = FloatArray(280*3) { rand() }
    private val luminance = FloatArray(stars.size / 3) { stars[it*3+2].pow(4) }
    private val flowers = FloatArray(64*4) { rand() }
    private val gradient = SkyGradient(621f, floatArrayOf(0f,.48f,.86f,1f))
    private val filters = Array<ColorFilter?>(24) { null }
    private val keys = IntArray(24)
    private val rays = Array(14) { i ->
        LinearGradient(0f,0f,38+48*stars[i],0f,0xfffdfae4.toInt(),0x00fffade,Shader.TileMode.CLAMP)
    }
    private var day = 0f
    private var twilight = 0f
    private var night = 0f
    private var sx = 0f
    private var sy = 0f
    private var t = 0f
    private var simple = false
    private fun smooth(a: Float, b: Float, v: Float): Float {
        val u = ((v-a)/(b-a)).coerceIn(0f,1f)
        return u*u*(3-2*u)
    }
    private fun rgb(hex: Int) = hex or Color.BLACK
    private fun blend(a: Int, b: Int, f: Float) = ColorUtils.blendARGB(a,b,f.coerceIn(0f,1f))
    private fun light(noon: Int, dusk: Int, dark: Int) =
        blend(blend(rgb(dark),rgb(dusk),twilight),rgb(noon),day)
    private fun set(color: Int, opacity: Float = 1f) {
        p.shader = null
        p.color = color
        p.alpha = (opacity*255).roundToInt().coerceIn(0,255)
    }

    fun draw(canvas: Canvas, hour: Float, seconds: Float, halfDay: Float = 6f,
             noon: Float = 12f, reduced: Boolean = false, viewportWidth: Int = 0, viewportHeight: Int = 0) = with(canvas) {
        if (!getClipBounds(visible)) return@with
        simple = reduced
        t = seconds
        val phase = (hour-noon)/halfDay
        val elevation = (1-abs(phase))*halfDay
        day = smooth(.02f,1.85f,elevation)
        twilight = smooth(-1.5f,.05f,elevation)
        night = 1f-smooth(-1.25f,-.1f,elevation)
        sx = 232f + 183f*phase
        sy = 580f-439f*cos(phase.coerceIn(-1.45f,1.45f)*PI.toFloat()*.5f)
        sky()
        val haze = light(0xc4e2e3,0xffb386,0x236398)
        for (j in 0..3) {
            val fog = .64f - j*.185f
            val low = blend(light(0x122e2c,0x231e32,0x010b18),haze,fog)
            val high = blend(light(0x8caa59,0x995940,0x06374a),haze,fog)
            layer(j,art.ridges[j],0f,550f,480f,134f,low,blend(low,high,.54f),haze)
        }
        val warmth = (1-day)*twilight
        val base = light(0x132d17,0x20191d,0x010911)
        val mid = light(0x759336,0x945f30,0x17474e)
        val rim = light(0xfff6bb,0xffd67d,0xd8ffff)
        layer(4,art.hill,0f,600f,480f,400f,base,mid,rim)
        val wave = sin(t*1.5f)*.5f+sin(t*.78f)*.5f
        for (z in 0..3) {
            save()
            val sway = sin(t*1.76f+z*.8f)*.025f+wave*.054f
            translate(0f,795f+77*z)
            skew(-sway,0f)
            val glow = .76f + .12f*wave + .09f*sin(z+t*1.3f)
            layer(5+z,art.turf[z],-21f,-150f,522f,160f,base,mid,blend(mid,rim,glow))
            restore()
        }
        val x = sx + night*(386f-sx)
        halo(x,811f-x*.18f,208f,light(0xffec80,0xffa34f,0x80faff),.14f+warmth*.12f,.33f)
        if (warmth>.03f) {
            halo(sx,sy,138f,0xff8527,.43f*warmth)
            halo(sx,sy,38f,0xffcd52,.32f*warmth)
        }
        daisies(viewportWidth, viewportHeight)
        if (night>.15f) fireflies()
        branches()
        if (elevation>0f) {
            val reach = smooth(0f,2f,elevation)
            val pulse = .78f+.12f*sin(t*1.6f)+.1f*wave
            halo(sx,sy,175f,0xffec8a,.48f*reach*pulse)
            halo(sx,sy,48f,0xfffecc,.89f*reach*pulse)
            halo(sx,sy,15f,0xffffff,reach*pulse)
        }
    }

    private fun Canvas.layer(i: Int, image: Bitmap, x: Float, y: Float, w: Float, h: Float, a: Int, b: Int, c: Int) {
        val band = art.bands[if (i < 9) i else 9 + (i - 9) % art.sprays.size]
        if (band.isEmpty) return
        dst.set(x + w * band.left / image.width, y + h * band.top / image.height,
            x + w * band.right / image.width, y + h * band.bottom / image.height)
        @Suppress("DEPRECATION")
        if (quickReject(dst, Canvas.EdgeType.AA)) return
        val key = (a*31+b)*31+c
        if (keys[i] != key || filters[i] == null) {
            filters[i] = ColorMatrixColorFilter(floatArrayOf(
                Color.red(a)/255f,Color.red(b)/255f,Color.red(c)/255f,0f,0f,
                Color.green(a)/255f,Color.green(b)/255f,Color.green(c)/255f,0f,0f,
                Color.blue(a)/255f,Color.blue(b)/255f,Color.blue(c)/255f,0f,0f,
                0f,0f,0f,1f,0f))
            keys[i] = key
        }
        set(Color.WHITE)
        p.colorFilter = filters[i]
        if (i < 5) {
            // Axis-aligned scissor. Retain the exact source-to-screen matrix.
            save()
            clipRect(dst)
            dst.set(x,y,x+w,y+h)
            drawBitmap(image,null,dst,p)
            restore()
        } else {
            drawBitmap(image,band,dst,p)
        }
        p.colorFilter = null
    }

    private fun Canvas.halo(x: Float, y: Float, radius: Float, color: Int, opacity: Float, heightScale: Float = 1f) {
        if (opacity < .003f || y + radius*heightScale < visible.top - 1 ||
            y - radius*heightScale > visible.bottom + 1) return
        set(Color.WHITE,opacity)
        p.shader = RadialGradient(x,y,radius,intArrayOf(rgb(color),ColorUtils.setAlphaComponent(color,84),color and 0xffffff),
            floatArrayOf(0f,.39f,1f),Shader.TileMode.CLAMP)
        save()
        scale(1f,heightScale,x,y)
        drawRect(x-radius,y-radius,x+radius,y+radius,p)
        restore()
        p.shader = null
    }

    private fun Canvas.sky() {
        set(Color.WHITE)
        p.shader = gradient.shader(
            light(0x1969c2,0x414c86,0x01091d),light(0x68b1ed,0x9687af,0x072d5a),
            light(0xb2e4ff,0xffb485,0x0a467c),light(0xfffae3,0xffdd87,0x427bac))
        drawRect(0f,0f,480f,686f,p)
        if (night>.02f) {
            for (j in stars.indices step 3) {
                val x = stars[j]*480f
                val y = stars[j+1]*530f
                if (y < visible.top - 7 || y > visible.bottom + 7) continue
                val lum = luminance[j/3]
                set(0xe5faff,night*(.28f+.63f*lum+.088f*sin(t*1.8f+j)))
                drawCircle(x,y,.36f+lum*.63f,p)
                if (lum>.925f && !simple) halo(x,y,5f,0xa2dfff,night*.42f)
            }
            val progress = ((t+1.6f)%13.7f)/1.25f
            if (progress < 1f) {
                val x = 483f-progress*207
                val y = 165f+progress*149+42f*sin(floor((t+1.6f)/13.7f)*11)
                val power = night*sin(progress*PI.toFloat())
                set(Color.WHITE,power)
                p.shader = LinearGradient(x,y,x+78,y-52,Color.WHITE,0x007bbdff,Shader.TileMode.CLAMP)
                p.strokeWidth = 1f
                drawLine(x,y,x+78,y-52,p)
                halo(x,y,9f,0xb0dcff,power)
            }
        }
        repeat(if (simple) 1 else 3) { i ->
            save()
            translate(240f,150f+i*164)
            rotate(-9f+i*2f)
            val drift = sin(t*.027f+i*2)*108
            dst.set(-400f+drift,-95f,400f+drift,95f)
            set(light(0xfffdf5,0xffcfb1,0x9ac7dd),(.14f+.15f*i)*(1-.73f*night))
            drawBitmap(art.cirrus,null,dst,p)
            restore()
        }
        val intensity = smooth(604f,574f,sy)
        if (intensity > 0f) {
            halo(sx,sy,315f,0xffc861,intensity*(.25f+.35f*(1-day)))
            halo(sx,sy,143f,0xfffaaa,intensity*.69f)
            halo(sx,sy,52f,0xfff9c9,intensity)
            set(0xffffec,intensity)
            drawCircle(sx,sy,10.2f,p)
            if (!simple) {
                save()
                translate(sx,sy)
                repeat(14) { j ->
                    rotate(25.71f+.65f*sin(t+j))
                    val len = 38+48*stars[j]
                    set(Color.WHITE,.55f*day)
                    p.shader = rays[j]
                    path.rewind()
                    path.moveTo(0f,-2f); path.lineTo(len,0f); path.lineTo(0f,2f)
                    drawPath(path,p)
                }
                restore()
            }
        }
        val u = (t+4f)%27f
        if (u < 15f && day>.08f) repeat(3) { j ->
            val x = u*43 - 77-j*23
            val y = 338+sin(t*.45f+j*.6f)*15+j*11
            val wing = 2f+sin(t*8+j*4)*2.5f
            set(0x0a2131,day*.87f)
            path.rewind()
            path.moveTo(x-6,y-wing)
            path.quadTo(x-2,y-2,x,y)
            path.quadTo(x+3,y-3,x+6,y-wing*.74f)
            path.quadTo(x+2,y-2,x,y+2)
            path.quadTo(x-3,y-1,x-6,y-wing)
            drawPath(path,p)
        }
    }

    private fun Canvas.branches() {
        val dark = light(0x10220d,0x140f13,0x010813)
        val green = light(0x568117,0x55411d,0x062638)
        val gold = light(0xf6fc61,0xffaf30,0x33848a)
        val bend = sin(t*.86f)+.38f*sin(t*2.35f)
        repeat(14) { i ->
            val left = i%3==0
            val x = if (left) -56f else 10f+(i/3)*78f
            val y = if (left) i*18f else -58f
            val angle = if (left) 28f+25*stars[i] else 23f+stars[15+i]*69
            val load = (1f-hypot(x+70-sx,y+88-sy)/310f).coerceIn(0f,1f)
            val lit = (stars[25+i]*.27f + load*.92f + .06f*sin(t*1.8f+i)).coerceIn(.04f,1f)
            val shade = (lit*30).roundToInt()/30f
            save()
            translate(x,y)
            rotate(angle + bend*1.72f + 1.3f*sin(i*1.3f+t*1.2f))
            skew(0f,sin(t*1.57f+i)*.035f)
            val size = .72f+stars[i+57]*.47f
            scale(size,size)
            layer(9+i,art.sprays[i%8],-3f,-116f,338f,244f,
                blend(dark,green,shade*.24f),blend(dark,green,.48f+shade*.66f),blend(green,gold,.54f+shade*.72f))
            restore()
        }
    }

    private fun Canvas.daisies(viewportWidth: Int, viewportHeight: Int) {
        val petal = light(0xfffef4,0xffdfb5,0xafdcff)
        val seed = light(0xffbe19,0xffab18,0x658691)
        val stem = light(0x719027,0x76602b,0x246267)
        val shaded = blend(petal,stem,.24f)
        val sunny = blend(petal,stem,.06f)
        val breeze = sin(t*.9f)*.082f
        val cached = if (Build.VERSION.SDK_INT >= 29 && isHardwareAccelerated) {
            (cachedHeads ?: Heads().also { cachedHeads = it }).also { it.prepare(shaded, sunny, seed) }
        } else null
        val brush = if (Build.VERSION.SDK_INT >= 33 && isHardwareAccelerated &&
            viewportWidth >= 480 && viewportHeight >= 1000) stems?.also { it.color(stem) } else null
        repeat(if (simple) 32 else 64) { i ->
            val f = flowers[i*4]
            val x = if (i==0) 395f else flowers[i*4+1]*480
            val y = if (i==0) 917f else 786f+f*226
            // All stems extend downwards. Even the largest rotated bloom
            // fits inside a radius of 15 scene units around its head.
            if (y > visible.bottom + 18) return@repeat
            val len = 45f+68*flowers[i*4+2]
            val wave = sin(t*1.8f+x*.012f)*.071f+breeze
            val head = x + len*(.22f+wave)
            val tip = y + abs(wave)*5
            val size = if (i==0) 15f else (1.3f+f*4f)*(.7f+flowers[i*4+3])
            set(stem)
            val stroke = .42f + size*.065f
            if (Build.VERSION.SDK_INT >= 33 && brush != null) {
                brush.draw(this, p, x, y, len, wave, stroke, viewportWidth, viewportHeight)
            } else {
                p.style = Paint.Style.STROKE
                p.strokeWidth = stroke
                path.rewind()
                path.moveTo(x,y+len)
                path.quadTo(x+len*wave,y+len*.36f,head,tip)
                drawPath(path,p)
                p.style = Paint.Style.FILL
            }
            save()
            translate(head,tip)
            rotate(-29+flowers[i*4+3]*42 + wave*53)
            scale(size,size*(.42f+.4f*flowers[i*4+2]))
            if (Build.VERSION.SDK_INT >= 29 && cached != null) cached.draw(this, size < 4)
            else petals(size < 4, shaded, sunny, seed)
            restore()
        }
    }

    private fun Canvas.petals(small: Boolean, shaded: Int, sunny: Int, seed: Int) {
        repeat(if (small) 6 else 11) { j ->
            rotate(if (small) 60f else 32.73f)
            set(if (j%3==0) shaded else sunny)
            drawOval(-.135f,-1f,.135f,-.08f,p)
        }
        set(seed)
        drawCircle(0f,0f,.28f,p)
    }

    // Retain vector commands only. Each bloom still gets its own size, wind and rotation.
    private var cachedHeads: Heads? = null

    @RequiresApi(29)
    private inner class Heads {
        private val nodes = Array(2) { RenderNode("Daisy").apply { setClipToBounds(false) } }
        private var dark = 0
        private var bright = 0
        private var center = 0

        fun prepare(shaded: Int, sunny: Int, seed: Int) {
            val changed = dark != shaded || bright != sunny || center != seed
            nodes.forEachIndexed { index, node ->
                if (changed || !node.hasDisplayList()) {
                    val c = node.beginRecording(2, 2)
                    c.petals(index == 0, shaded, sunny, seed)
                    node.endRecording()
                }
            }
            dark = shaded
            bright = sunny
            center = seed
        }

        fun draw(canvas: Canvas, small: Boolean) {
            canvas.drawRenderNode(nodes[if (small) 0 else 1])
        }
    }

    private val stems by lazy(LazyThreadSafetyMode.NONE) {
        if (Build.VERSION.SDK_INT >= 33) runCatching { StemBrush() }.getOrNull() else null
    }

    // The quadratic is monotone in y. Solve y(u) per pixel, then compute coverage
    // along its normal in screen pixels. Keep both butt caps and the original sway.
    @RequiresApi(33)
    private class StemBrush {
        private val shader = RuntimeShader("""
            uniform float4 origin;
            uniform float4 dims;
            layout(color) uniform half4 ink;
            half4 main(float2 pos) {
                float2 pt = pos - origin.xy;
                float len = origin.z;
                float wave = origin.w;
                float k = 0.28*len+dims.y;
                float a = 1.28*len;
                float u = -2.0*pt.y/(a+sqrt(max(0.0,a*a+4.0*k*pt.y)));
                float x = len*u*(2.0*wave+(.22-wave)*u);
                float dx = 2.0*len*(wave+(.22-wave)*u);
                float dy = 2.0*k*u-a;
                float2 n = normalize(float2(-dy,dx));
                float scale = 1.0/length(n/dims.zw);
                float sd = (.5*dims.x - abs(pt.x-x)*n.x)*scale;
                float cap = min(dot(pt,normalize(float2(2.0*wave,-1.28))),
                                dot(float2(len*(wave+.22),-len+dims.y)-pt, normalize(float2(.44*len,2.0*k-a))))*dims.w;
                return ink*half(clamp(min(sd,cap)+.5,0.0,1.0));
            }
        """)

        fun color(stem: Int) = shader.setColorUniform("ink", stem)

        fun draw(canvas: Canvas, paint: Paint, x: Float, y: Float, len: Float, wave: Float,
                 stroke: Float, width: Int, height: Int) {
            val lift = abs(wave)*5
            shader.setFloatUniform("origin", x, y+len, len, wave)
            shader.setFloatUniform("dims", stroke, lift, width/480f, height/1000f)
            paint.shader = shader
            canvas.drawRect(min(x,x+len*wave)-2f, y+lift-2f, x+len*(.22f+wave)+2f, y+len+2f, paint)
            paint.shader = null
        }
    }

    private fun Canvas.fireflies() {
        repeat(9) { i ->
            val x = stars[34+i]*480f+sin(t*.52f+i)*12
            val y = 656+stars[97+i]*212f+sin(t*.77f+i*3)*10
            val f = night*(.5f+.5f*sin(t*1.51f+4*i)).pow(3)
            halo(x,y,10f,0xbeff79,f*.7f)
            set(0xffffb0,f)
            drawCircle(x,y,1.2f,p)
        }
    }

    companion object {
        fun solar(now: LocalDateTime): Pair<Float, Float> {
            val lat = Math.toRadians(50.45)
            val dec = .4091*sin(2*PI*(now.dayOfYear-81)/365.25)
            val half = acos(-tan(lat)*tan(dec))*12/PI
            val noon = 12.0 + now.atZone(KYIV).offset.totalSeconds/3600.0 - 30.52/15.0
            return half.toFloat() to noon.toFloat()
        }
    }
}
