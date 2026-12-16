package app.svitlograf

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Generates and caches crisp 128x128 tightly-cropped preview thumbnails for every wardrobe item
 * of both Ліхтарик and Іскра, including code-drawn items (Shades, Garland) and the Default tile.
 */
object WardrobeThumbs {
    private const val SIZE = 128
    private val cache = HashMap<String, Bitmap>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun forLantern(res: Resources, item: MascotView.Item): Bitmap =
        cache.getOrPut("L:${item.name}") {
            when (item) {
                MascotView.Item.SHADES -> drawShadesThumb()
                MascotView.Item.GARLAND -> drawGarlandThumb()
                else -> cropDrawableThumb(res, item.layer!!)
            }
        }

    fun forIskra(res: Resources, item: IskraItem, spec: IskraRigSpec): Bitmap =
        cache.getOrPut("I:${item.name}") {
            val part = spec.parts.getValue(item.partId)
            cropDrawableThumb(res, part.drawableRes)
        }

    fun forDefault(color: Int): Bitmap =
        cache.getOrPut("D:$color") {
            val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val s = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = 6f
                this.color = color
            }
            val cx = SIZE * 0.5f
            val cy = SIZE * 0.5f
            val r = 24f
            c.drawCircle(cx, cy, r, s)
            c.drawLine(cx - 16f, cy + 16f, cx + 16f, cy - 16f, s)
            out
        }

    private fun cropDrawableThumb(res: Resources, drawableRes: Int): Bitmap {
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        val src = BitmapFactory.decodeResource(res, drawableRes, opts)
            ?: return Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        var t = 0
        top@ while (t < h) {
            val row = t * w
            for (x in 0 until w) if ((px[row + x] ushr 24) > 20) break@top
            t++
        }
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        if (t < h) {
            var b = h - 1
            bot@ while (b > t) {
                val row = b * w
                for (x in 0 until w) if ((px[row + x] ushr 24) > 20) break@bot
                b--
            }
            var l = w - 1
            var r = 0
            for (y in t..b) {
                val row = y * w
                var x = 0
                while (x < l) { if ((px[row + x] ushr 24) > 20) { l = x; break }; x++ }
                x = w - 1
                while (x > r) { if ((px[row + x] ushr 24) > 20) { r = x; break }; x-- }
            }
            val bw = r - l + 1
            val bh = b - t + 1
            val avail = SIZE * 0.84f
            val scale = min(avail / bw, avail / bh)
            val dw = bw * scale
            val dh = bh * scale
            val left = (SIZE - dw) * 0.5f
            val top = (SIZE - dh) * 0.5f
            Canvas(out).drawBitmap(
                src,
                Rect(l, t, r + 1, b + 1),
                RectF(left, top, left + dw, top + dh),
                paint,
            )
        }
        src.recycle()
        return out
    }

    private fun drawShadesThumb(): Bitmap {
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val f = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A1D28.toInt() }
        val st = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = 0xFF1A1D28.toInt()
            strokeWidth = 6f
        }
        c.drawRoundRect(RectF(14f, 44f, 58f, 84f), 14f, 14f, f)
        c.drawRoundRect(RectF(70f, 44f, 114f, 84f), 14f, 14f, f)
        val bridge = Path().apply { moveTo(54f, 54f); quadTo(64f, 47f, 74f, 54f) }
        c.drawPath(bridge, st)
        st.color = 0x99FFFFFF.toInt()
        st.strokeWidth = 4.5f
        c.drawLine(23f, 56f, 36f, 52f, st)
        c.drawLine(79f, 56f, 92f, 52f, st)
        return out
    }

    private fun drawGarlandThumb(): Bitmap {
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val wire = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = 0xFF334129.toInt()
            strokeWidth = 4f
        }
        val strand = Path().apply { moveTo(14f, 46f); quadTo(64f, 74f, 114f, 42f) }
        c.drawPath(strand, wire)

        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFD66B }
        val bulb = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFEB99.toInt() }
        val core = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        val count = 5
        for (i in 0 until count) {
            val u = (i + 0.5f) / count
            val v = 1f - u
            val x = v * v * 14f + 2 * v * u * 64f + u * u * 114f
            val y = v * v * 46f + 2 * v * u * 74f + u * u * 42f
            c.drawCircle(x, y, 16f, halo)
            c.drawCircle(x, y, 7.5f, bulb)
            c.drawCircle(x - 2f, y - 2f, 2.5f, core)
        }
        return out
    }
}
