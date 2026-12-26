package app.svitlograf

import android.graphics.*
import kotlin.math.*
import kotlin.random.Random

/** RGB encodes the weights of shadow, body and translucent highlights, respectively. */
internal class MeadowArt(private val density: Float = 1.65f) {
    private val rng = Random(2037)
    private fun rand(a: Float = 0f, b: Float = 1f) = a + rng.nextFloat() * (b-a)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val noise = FloatArray(256*256) { rand() }
    private fun n(x: Float, y: Float): Float {
        val i = floor(x).toInt()
        val j = floor(y).toInt()
        val a = x - i
        val b = y - j
        fun at(u: Int, v: Int) = noise[(u and 255) + ((v and 255) shl 8)]
        return (at(i,j)*(1-a)+at(i+1,j)*a)*(1-b) + (at(i,j+1)*(1-a)+at(i+1,j+1)*a)*b
    }

    private fun tone(v: Float, alpha: Int = 255): Int {
        val lum = (v * 510f).toInt().coerceIn(0,510)
        return Color.argb(alpha, (255-lum).coerceAtLeast(0), 255-abs(255-lum), (lum-255).coerceAtLeast(0))
    }

    private fun layer(w: Int, h: Int, draw: Canvas.() -> Unit): Bitmap {
        val b = Bitmap.createBitmap((w*density).roundToInt(), (h*density).roundToInt(), Bitmap.Config.ARGB_8888)
        ink.reset()
        ink.isAntiAlias = true
        Canvas(b).apply { scale(this@MeadowArt.density, this@MeadowArt.density); draw() }
        return b
    }

    val cirrus = Bitmap.createBitmap(768, 256, Bitmap.Config.ALPHA_8).apply {
        val bytes = java.nio.ByteBuffer.allocate(rowBytes * height)
        for (y in 0 until height) for (x in 0 until width) {
            val u = x*.012f
            val v = y*.036f + .7f*sin(u*.53f) + n(u*.7f,y*.011f)*1.4f
            var f = 0f
            var freq = 1f
            repeat(6) {
                f += (n(u*freq, v*freq)-.5f) * freq.pow(-.72f)
                freq *= 2.15f
            }
            val fall = sin(PI*y/height).toFloat()
            bytes.put(((f-.035f)*430f*fall).toInt().coerceIn(0,255).toByte())
        }
        bytes.rewind()
        copyPixelsFromBuffer(bytes)
    }

    val ridges = List(4) { i ->
        layer(480, 134) {
            val depth = (i+1f)/4
            fun hill(x: Float) = 28f + 18*i + 9*sin(x*.012f+i*.82f) + 16*(n(x*.009f, i+1f)-.5f)
            path.rewind()
            path.moveTo(0f,134f)
            for (x in 0..480) path.lineTo(x.toFloat(),hill(x.toFloat()))
            path.lineTo(480f,134f)
            ink.color = tone(.22f)
            drawPath(path,ink)
            repeat(3) { row ->
                for (x in -5..965) {
                    val xx = x*.5f
                    val yy = hill(xx)+row*(4+depth*8)+5*(n(xx*.086f,row+5f)-.5f)
                    val size = rand(1f,6f)*depth + n(xx*.09f,row.toFloat()) * depth*9
                    ink.color = tone(.10f + n(xx*.032f,row.toFloat())*.31f + rand(-.04f,.04f))
                    drawOval(xx-size*.36f,yy-size*.85f,xx+size*.36f,yy+3,ink)
                    if (rand() > .48f) {
                        ink.strokeWidth = rand(.45f,.95f)
                        drawLine(xx,yy,xx,yy-size*1.25f,ink)
                        repeat(9) {
                            val v = rand(.2f,1f)
                            drawLine(xx,yy-size*v,xx+rand(-1f,1f)*size*.38f*(1-v),yy-size*v+size*.15f,ink)
                        }
                    }
                }
            }
            ink.shader = LinearGradient(0f,46f+18*i,0f,134f,tone(.37f,0),tone(.61f,139),Shader.TileMode.CLAMP)
            ink.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            drawRect(0f,0f,480f,134f,ink)
            ink.xfermode = null
        }
    }

    private fun slope(x: Float) = 665f + 14f*sin(x*.009f+1) - .035f*x
    private fun lightStrip(x: Float) = 811f - .18f*x + 11*sin(.012f*x)
    val hill = layer(480, 400) {
        translate(0f,-600f)
        for (i in 0..960) {
            val x = i*.5f
            val horizon = slope(x)
            ink.strokeWidth = 1.3f
            if (i%16==0) ink.shader = LinearGradient(0f,horizon,0f,925f, intArrayOf(tone(.59f),tone(.29f),tone(.48f),tone(.03f)),
                floatArrayOf(0f,.17f,.42f,1f),Shader.TileMode.CLAMP)
            drawLine(x,horizon,x,1000f,ink)
        }
        ink.shader = null
        for (i in 0..25000) {
            val x = rand(0f,480f)
            val y = rand(slope(x),915f)
            val t = (y-650f)/270f
            val shade = n(x*.025f,y*.068f)*.21f+rand(-.08f,.12f)
            val band = exp(-((y-lightStrip(x))/45).pow(2))
            ink.color = tone(.27f - t*.42f + shade + .49f*band,rand(50f,161f).toInt())
            ink.strokeWidth = rand(.35f,1.1f)
            drawLine(x,y,x+rand(1f,6f),y-1-t*rand(1f,12f),ink)
        }
    }

    private fun Canvas.blade(x: Float, y: Float, dx: Float, h: Float, w: Float, k: Float) {
        ink.color = tone(k)
        path.rewind()
        path.moveTo(x-w, y)
        path.quadTo(x+dx*.42f-w, y-h*.88f, x+dx, y-h)
        path.quadTo(x+dx*.42f+w,y-h*.79f,x+w,y)
        drawPath(path,ink)
    }

    val turf = List(4) { z ->
        layer(522, 160) {
            val span = 20f+z*10
            repeat(if (z == 0) 5100 else 2450) {
                val x = rand(0f,522f)
                val y = rand(63f,158f)
                val dx = rand(-.15f,.65f) + .18f*sin(x*.062f+z)
                val h = rand(span*.48f,span*1.64f)
                val line = y+z*77+645-h-lightStrip(x) + 12*sin(x*.016f+z*.4f)
                val scatter = n(x*.048f,y*.055f)
                val value = .20f + .21f*scatter + rand(-.17f,.15f) +
                    exp(-(line/51).pow(2)) * (.18f+.47f*scatter) - z*.052f
                val head = rand() < .052f
                blade(x,y,dx*h,h,rand(.21f,.91f),value)
                if (head) {
                    ink.strokeWidth = rand(.28f,.8f)
                    val a = x + dx*h
                    val b = y-h
                    ink.color = tone(value+rand(.06f,.34f))
                    drawLine(a,b,a+dx*9,b-9,ink)
                    repeat(7) { j ->
                        val u = a + dx*j
                        drawLine(u,b-j,u+rand(-1.1f,1.4f),b-j-2,ink)
                    }
                }
            }
        }
    }

    private fun Canvas.leaf(len: Float, tint: Float) {
        val w = len*rand(.16f,.35f)
        val tip = rand(-.4f,.35f)*w
        ink.shader = LinearGradient(0f,-w,len*.64f,w*.45f,
            intArrayOf(tone(tint+.24f), tone(tint+.05f), tone(tint-.12f), tone(tint+.12f)),
            floatArrayOf(0f,.55f,.56f,1f),Shader.TileMode.CLAMP)
        path.rewind()
        path.moveTo(0f,0f)
        path.cubicTo(len*.22f,-w*1.54f,len*.72f,-w*.78f,len,tip)
        path.cubicTo(len*.73f,w*.34f,len*.31f,w*1.74f,0f,0f)
        drawPath(path,ink)
        ink.shader = null
        ink.color = tone(tint+.32f, 175)
        ink.strokeWidth = .42f
        drawLine(0f,0f,len,tip,ink)
        repeat(4) { j ->
            val f = .15f+j*.15f
            ink.strokeWidth = .23f
            drawLine(len*f,tip*f,len*(f+.17f),-.52f*w+tip*f,ink)
            drawLine(len*f,tip*f,len*(f+.14f),.49f*w+tip*f,ink)
        }
    }

    private fun Canvas.twig(len: Float, level: Int) {
        val bend = rand(-.17f,.22f)*len
        ink.color = tone(if (level==0) .24f else .055f)
        ink.strokeWidth = .65f+level*level*.41f
        val curve = Path().apply { moveTo(0f,0f); quadTo(len*.55f, bend, len, bend) }
        ink.style = Paint.Style.STROKE
        drawPath(curve,ink)
        ink.style = Paint.Style.FILL
        val count = if (level == 0) 7 else 5
        val pos = FloatArray(2)
        val m = PathMeasure(curve,false)
        repeat(count) { j ->
            val fraction = (j+rand(.25f,.95f))/count
            m.getPosTan(fraction*m.length,pos,null)
            save()
            translate(pos[0],pos[1])
            val sign = if (j%2==0) 1 else -1
            rotate(sign*rand(18f,72f) + 9)
            if (level == 0) leaf(rand(9f,25f),rand(.15f,.79f)+.1f*fraction)
            else twig(len*rand(.29f,.56f),level-1)
            restore()
        }
    }

    val sprays = List(8) { i ->
        layer(338, 244) {
            translate(3f,116f)
            twig(if (i < 4) 170f else 137f,2)
        }
    }

    // Generated once on the art worker. Keep two source rows around coverage
    // transitions for texture filtering, rounding and antialiasing.
    val bands: List<Rect> = run {
        val layers = ridges + hill + turf + sprays
        val pixels = IntArray(layers.maxOf { it.width } * 16)
        var opaqueFrom = Int.MAX_VALUE
        val bounds = Array(layers.size) { Rect() }
        for (i in layers.indices.reversed()) {
            val image = layers[i]
            val w = image.width
            val h = image.height
            var top = h
            var left = w
            var right = 0
            var bottom = 0
            var lastGap = -1
            for (y in 0 until h step 16) {
                val rows = minOf(16, h - y)
                image.getPixels(pixels, 0, w, 0, y, w, rows)
                for (row in 0 until rows) {
                    var start = w
                    var end = -1
                    for (x in 0 until w) {
                        val alpha = pixels[row*w+x] ushr 24
                        if (alpha < 255) lastGap = y + row
                        if (alpha > 0) {
                            start = minOf(start, x)
                            end = x
                        }
                    }
                    if (end >= 0) {
                        left = minOf(left, start)
                        right = maxOf(right, end + 1)
                        top = minOf(top, y + row)
                        bottom = y + row + 1
                    }
                }
            }
            // Ridges share one coordinate system. The nearer ridge hides the
            // tail of the previous one only where every column is opaque.
            val limit = if (i in ridges.indices) opaqueFrom else h
            bounds[i].set(maxOf(0, left-2), maxOf(0, top-2), minOf(w, right+2), minOf(limit, h, bottom+2))
            if (i in ridges.indices) opaqueFrom = lastGap + 3
        }
        bounds.asList()
    }
}
