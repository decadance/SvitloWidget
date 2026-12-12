package app.svitlograf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders Iskra's 8 moods, wardrobe combinations, 2.5D head turns, and waist-up hero mockups to build/renders/iskra/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class IskraRenderTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val out = File(System.getProperty("user.dir"), "build/renders/iskra").apply { mkdirs() }

    private fun renderTile(
        mood: MascotView.Mood,
        framing: MascotView.Framing = MascotView.Framing.FULL,
        wear: Set<IskraItem> = emptySet(),
        yaw: Float = 0f,
        pitch: Float = 0f,
        hopPhase: Float = 0f,
        bg: Int = 0xFFF7F4EC.toInt(),
        w: Int = 380,
        h: Int = 400,
    ): Bitmap {
        val view = MascotView(ctx).apply {
            this.character = MascotView.Character.ISKRA
            this.framing = framing
            this.mood = mood
            this.iskraWear = wear
        }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(bg)
        view.renderAt(c, elapsedSec = 1.25f, yaw = yaw, pitch = pitch, hopPhase = hopPhase)
        return bmp
    }

    private fun saveSheet(filename: String, cols: Int, cellW: Int, cellH: Int, cells: List<Pair<String, Bitmap>>) {
        val rows = (cells.size + cols - 1) / cols
        val sheet = Bitmap.createBitmap(cols * cellW, rows * cellH, Bitmap.Config.ARGB_8888)
        val sc = Canvas(sheet)
        sc.drawColor(0xFF141820.toInt())
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }
        cells.forEachIndexed { idx, (label, bmp) ->
            val col = idx % cols
            val row = idx / cols
            val x = col * cellW.toFloat()
            val y = row * cellH.toFloat()
            sc.drawBitmap(bmp, x, y, null)
            sc.drawText(label, x + cellW * 0.5f, y + cellH - 12f, labelPaint)
            bmp.recycle()
        }
        File(out, filename).outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        sheet.recycle()
    }

    @Test
    fun renderIskraSheets() {
        // 1. All 8 moods: Waist-up row + Full-body row
        val moods = MascotView.Mood.entries
        val moodCells = ArrayList<Pair<String, Bitmap>>(moods.size * 2)
        for (m in moods) {
            val dark = m == MascotView.Mood.CANDLE || m == MascotView.Mood.SLEEP
            val bg = if (dark) 0xFF1F2430.toInt() else 0xFFD7EED8.toInt()
            moodCells += "${m.name} (waist)" to renderTile(m, MascotView.Framing.WAIST, bg = bg, w = 360, h = 360)
        }
        for (m in moods) {
            val dark = m == MascotView.Mood.CANDLE || m == MascotView.Mood.SLEEP
            val bg = if (dark) 0xFF1F2430.toInt() else 0xFFF7F4EC.toInt()
            moodCells += "${m.name} (full)" to renderTile(m, MascotView.Framing.FULL, bg = bg, w = 360, h = 360)
        }
        saveSheet("iskra_moods.png", cols = 4, cellW = 360, cellH = 396, cells = moodCells)

        // 2. Wardrobe gallery (15 cases, 5x3) including tricky conflict checks
        val wardrobeCases = listOf(
            "Default pigtails" to (MascotView.Mood.CALM to emptySet<IskraItem>()),
            "Hair: Waves" to (MascotView.Mood.RADIANT to setOf(IskraItem.HAIR_WAVES)),
            "Hair: Side braid" to (MascotView.Mood.CALM to setOf(IskraItem.HAIR_BRAID)),
            "Outfit: Anorak" to (MascotView.Mood.CALM to setOf(IskraItem.OUTFIT_ANORAK)),
            "Outfit: Vyshyvanka" to (MascotView.Mood.RADIANT to setOf(IskraItem.OUTFIT_VYSHYVANKA)),
            "Acc: Scarf" to (MascotView.Mood.CALM to setOf(IskraItem.ACC_SCARF)),
            "Acc: Headphones" to (MascotView.Mood.CALM to setOf(IskraItem.ACC_HEADPHONES)),
            "Acc: Glasses" to (MascotView.Mood.CALM to setOf(IskraItem.ACC_GLASSES)),
            "Prop: Candle" to (MascotView.Mood.CANDLE to setOf(IskraItem.PROP_CANDLE)),
            "Prop: Phone" to (MascotView.Mood.CALM to setOf(IskraItem.PROP_PHONE)),
            "Prop: Mug" to (MascotView.Mood.CALM to setOf(IskraItem.PROP_MUG)),
            "Anorak + CANDLE" to (MascotView.Mood.CANDLE to setOf(IskraItem.OUTFIT_ANORAK)),
            "Vyshyvanka + CANDLE" to (MascotView.Mood.CANDLE to setOf(IskraItem.OUTFIT_VYSHYVANKA)),
            "Waves+Scarf+Glasses+Mug" to (MascotView.Mood.CALM to setOf(IskraItem.HAIR_WAVES, IskraItem.ACC_SCARF, IskraItem.ACC_GLASSES, IskraItem.PROP_MUG)),
            "Braid+Anorak+Glass+Phones" to (MascotView.Mood.JOY to setOf(IskraItem.HAIR_BRAID, IskraItem.OUTFIT_ANORAK, IskraItem.ACC_GLASSES, IskraItem.ACC_HEADPHONES)),
        )
        val wardrobeCells = wardrobeCases.map { (label, pair) ->
            val (m, wear) = pair
            val bg = if (m == MascotView.Mood.CANDLE) 0xFF1F2430.toInt() else 0xFFF7F4EC.toInt()
            label to renderTile(m, MascotView.Framing.FULL, wear = wear, bg = bg, w = 360, h = 380)
        }
        saveSheet("iskra_wardrobe.png", cols = 5, cellW = 360, cellH = 416, cells = wardrobeCells)

        // 3. 2.5D head turns + waist-up hero card color integration
        val motionCells = listOf(
            "Turn Left (yaw -0.8)" to renderTile(MascotView.Mood.CALM, MascotView.Framing.FULL, yaw = -0.8f, w = 360, h = 360),
            "Center (yaw 0)" to renderTile(MascotView.Mood.CALM, MascotView.Framing.FULL, yaw = 0f, w = 360, h = 360),
            "Turn Right (yaw +0.8)" to renderTile(MascotView.Mood.CALM, MascotView.Framing.FULL, yaw = 0.8f, w = 360, h = 360),
            "Hop + Braid turn" to renderTile(MascotView.Mood.JOY, MascotView.Framing.FULL, setOf(IskraItem.HAIR_BRAID), yaw = 0.45f, hopPhase = 0.5f, w = 360, h = 360),
            "Waist Light Green" to renderTile(MascotView.Mood.RADIANT, MascotView.Framing.WAIST, setOf(IskraItem.ACC_GLASSES), bg = 0xFFD7EED8.toInt(), w = 360, h = 360),
            "Waist Dark Green" to renderTile(MascotView.Mood.CALM, MascotView.Framing.WAIST, setOf(IskraItem.HAIR_WAVES), bg = 0xFF1E3524.toInt(), w = 360, h = 360),
            "Waist Dark Red Candle" to renderTile(MascotView.Mood.CANDLE, MascotView.Framing.WAIST, bg = 0xFF6E1F1B.toInt(), w = 360, h = 360),
            "Waist Dark Red Anorak" to renderTile(MascotView.Mood.CANDLE, MascotView.Framing.WAIST, setOf(IskraItem.OUTFIT_ANORAK, IskraItem.ACC_SCARF), bg = 0xFF6E1F1B.toInt(), w = 360, h = 360),
            "Waist Candle + Mug" to renderTile(MascotView.Mood.CANDLE, MascotView.Framing.WAIST, setOf(IskraItem.PROP_MUG), bg = 0xFF6E1F1B.toInt(), w = 360, h = 360),
            "Full Candle + Phone" to renderTile(MascotView.Mood.CANDLE, MascotView.Framing.FULL, setOf(IskraItem.PROP_PHONE), bg = 0xFF6E1F1B.toInt(), w = 360, h = 360),
        )
        saveSheet("iskra_motion_crops.png", cols = 4, cellW = 360, cellH = 396, cells = motionCells)

        // 4. Close-up FACE framing across all 8 moods (verifying B_neutral.png fidelity)
        val faceCells = moods.map { m ->
            val dark = m == MascotView.Mood.CANDLE || m == MascotView.Mood.SLEEP
            val bg = if (dark) 0xFF1F2430.toInt() else 0xFFFFFBF4.toInt()
            "${m.name} face" to renderTile(m, MascotView.Framing.FACE, bg = bg, w = 360, h = 360)
        }
        saveSheet("iskra_face_compare.png", cols = 4, cellW = 360, cellH = 396, cells = faceCells)

        // 5. Wardrobe studio thumbnails sheet (all 22 Lantern + all 10 Iskra + Default)
        val spec = IskraRigSpec.load(ctx.resources)
        val thumbPaintBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF3F6F2.toInt() }
        fun wrapThumb(src: Bitmap): Bitmap = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888).apply {
            val c = Canvas(this)
            c.drawRoundRect(8f, 8f, 152f, 152f, 22f, 22f, thumbPaintBg)
            c.drawBitmap(src, 16f, 16f, null)
        }
        val thumbCells = buildList {
            add("Default" to wrapThumb(WardrobeThumbs.forDefault(0xFF4F5A50.toInt())))
            for (item in MascotView.Item.entries) {
                add("L:${item.name}" to wrapThumb(WardrobeThumbs.forLantern(ctx.resources, item)))
            }
            for (item in IskraItem.entries) {
                add("I:${item.name}" to wrapThumb(WardrobeThumbs.forIskra(ctx.resources, item, spec)))
            }
        }
        saveSheet("wardrobe_thumbs_sheet.png", cols = 6, cellW = 180, cellH = 200, cells = thumbCells)
    }
}
