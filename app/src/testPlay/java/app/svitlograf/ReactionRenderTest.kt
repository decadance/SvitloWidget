package app.svitlograf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.MascotView.Mood
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReactionRenderTest {
    @Test fun bothCharacters() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val moods = listOf(Mood.CHEERFUL, Mood.THOUGHTFUL, Mood.SAD, Mood.HOPEFUL)
        val sheet = Bitmap.createBitmap(960, 1120, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(0xfff5f4fc.toInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 18f
            color = 0xff242841.toInt()
        }
        for ((row, ch) in MascotView.Character.entries.withIndex()) {
            val view = MascotView(ctx).apply {
                character = ch
                if (ch == MascotView.Character.ISKRA) framing = MascotView.Framing.WAIST
            }
            view.layout(0, 0, 240, 240)
            for (i in 0..7) {
                val reaction = MascotReaction.entries.getOrNull(i - 4)
                view.mood = moods.getOrNull(i) ?: Mood.CALM
                canvas.save()
                canvas.translate(240f * (i % 4), 280f * (row + (i / 4) * 2))
                view.renderAt(canvas, 1.5f, reaction = reaction)
                canvas.drawText(reaction?.name ?: view.mood.name, 120f, 260f, paint)
                canvas.restore()
            }
        }
        val out = File("build/renders/reactions.png")
        out.parentFile!!.mkdirs()
        out.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        sheet.recycle()
    }
}
