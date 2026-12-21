package app.svitlograf

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.time.format.DateTimeFormatter

class CardProvider : FileProvider()

internal object ScheduleCard {
    private val ink = 0xff152f29.toInt()
    private val green = 0xff238759.toInt()
    private val red = 0xffc33d39.toInt()

    fun render(ctx: Context, region: String, days: List<DaySlots>, warning: String?, art: Bitmap?): Bitmap {
        val date = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", ctx.locale())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        fun label(s: String, size: Float, width: Int = 896, color: Int = ink): StaticLayout {
            val style = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                typeface = Typeface.DEFAULT_BOLD
                this.color = color
            }
            return StaticLayout.Builder.obtain(s, 0, s.length, style, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
        }
        val title = label(region, 44f, if (art == null) 940 else 700)
        val alert = warning?.let { label(it, 36f, 940, red) }
        val blocks = days.map { day ->
            label(day.date.format(date), 45f) to label(Notifier.describe(ctx, day), 42f, color = if (day.off.any { it }) red else green)
        }
        val header = maxOf(280, 162 + title.height)
        val download = if (BuildConfig.PUBLIC_PLAY) label(ctx.getString(R.string.card_download), 33f, 940, green) else null
        val height = header + (alert?.let { it.height + 32 } ?: 0) +
            blocks.sumOf { (a, b) -> 308 + a.height + b.height } + 95 + (download?.let { it.height + 42 } ?: 0)
        val bitmap = Bitmap.createBitmap(1080, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        c.drawColor(0xffe6f5eb.toInt())
        fun put(layout: StaticLayout, x: Int, y: Int) {
            c.save()
            c.translate(x.toFloat(), y.toFloat())
            layout.draw(c)
            c.restore()
        }
        put(label(ctx.getString(R.string.app_name), 58f, color = green), 64, 42)
        put(title, 64, 130)
        art?.let {
            val scale = 256f / maxOf(it.width, it.height)
            val halfW = it.width * scale / 2
            val halfH = it.height * scale / 2
            c.drawBitmap(it, null, RectF(920f - halfW, 140f - halfH, 920f + halfW, 140f + halfH), paint)
        }
        var y = header
        alert?.let { put(it, 64, y); y += it.height + 32 }
        days.forEachIndexed { index, day ->
            val (heading, times) = blocks[index]
            val bottom = y + 280 + heading.height + times.height
            paint.color = android.graphics.Color.WHITE
            c.drawRoundRect(42f, y.toFloat(), 1038f, bottom.toFloat(), 48f, 48f, paint)
            put(heading, 92, y + 38)
            val bar = y + heading.height + 72f
            for ((a, b, off) in V2.runs(day)) {
                paint.color = if (off) red else green
                c.drawRoundRect(96 + a * 37, bar, 94 + b * 37, bar + 50, 8f, 8f, paint)
            }
            for (hour in 0..24 step 4)
                put(label(hour.toString().padStart(2, '0'), 27f), 78 + hour * 37, bar.toInt() + 62)
            put(label(ctx.getString(R.string.card_out), 32f), 92, bar.toInt() + 112)
            put(times, 92, bar.toInt() + 162)
            y = bottom + 28
        }
        paint.color = green
        c.drawCircle(86f, y + 32f, 15f, paint)
        put(label(ctx.getString(R.string.card_on), 31f), 120, y + 10)
        paint.color = red
        c.drawCircle(486f, y + 32f, 15f, paint)
        put(label(ctx.getString(R.string.card_out), 31f), 520, y + 10)
        download?.let {
            paint.color = 0xffc4dfcf.toInt()
            c.drawRect(64f, y + 84f, 1016f, y + 86f, paint)
            put(it, 64, y + 104)
        }
        return bitmap
    }

    fun share(activity: Activity, region: String, days: List<DaySlots>, warning: String?, art: Bitmap?) {
        Thread {
            val send = runCatching {
                val dir = File(activity.cacheDir, "cards").apply { mkdirs() }
                dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000 }
                    ?.forEach { it.delete() }
                val file = File.createTempFile("schedule-", ".png", dir)
                val bitmap = render(activity, region, days, warning, art)
                file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                val uri = FileProvider.getUriForFile(activity, activity.packageName + ".cards", file)
                Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newRawUri(null, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }.getOrNull()
            activity.runOnUiThread {
                if (!activity.isDestroyed && !activity.isFinishing) {
                    if (send != null) activity.startActivity(Intent.createChooser(send, null))
                    else Toast.makeText(activity, R.string.card_fail, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}
