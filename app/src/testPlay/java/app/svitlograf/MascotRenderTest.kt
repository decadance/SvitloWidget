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

/** Renders all mascot moods, 2.5D head-turn poses, and outfit stacks to build/renders/mascot/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MascotRenderTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val out = File(System.getProperty("user.dir"), "build/renders/mascot").apply { mkdirs() }

    private fun renderPose(
        name: String,
        mood: MascotView.Mood,
        wear: Set<MascotView.Item> = emptySet(),
        yaw: Float = 0f,
        pitch: Float = 0f,
        hopPhase: Float = 0f,
        bg: Int = 0xFFF7F4EC.toInt(),
        elapsedSec: Float = 1.25f,
    ): Pair<String, Bitmap> {
        val size = 420
        val view = MascotView(ctx).apply {
            this.mood = mood
            this.wear = wear
        }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(bg)
        view.renderAt(c, elapsedSec = elapsedSec, yaw = yaw, pitch = pitch, hopPhase = hopPhase)
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return name to bmp
    }

    @Test @Config(qualifiers = "uk") fun sharedPortraitIgnoresHeroAspectRatio() {
        val day = DaySlots(java.time.LocalDate.of(2026, 12, 20), BooleanArray(48) { it < 15 || it in 21..35 || it >= 42 })
        for (ch in MascotView.Character.entries) {
            val view = MascotView(ctx).apply { character = ch; mood = MascotView.Mood.CANDLE }
            view.layout(0, 0, 240, 520)
            val tall = view.cardPortrait()
            view.layout(0, 0, 520, 240)
            org.junit.Assert.assertTrue(tall.sameAs(view.cardPortrait()))
            val card = ScheduleCard.render(ctx, "м. Дніпро (ДнЕМ) · черга 13.1", listOf(day), null, tall)
            File(out, "card_$ch.png").outputStream().use { card.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun renderMascotGallery() {
        val tiles = mutableListOf<Pair<String, Bitmap>>()

        // 8 moods
        tiles += renderPose("mood_radiant", MascotView.Mood.RADIANT)
        tiles += renderPose("mood_calm", MascotView.Mood.CALM)
        tiles += renderPose("mood_alert", MascotView.Mood.ALERT)
        tiles += renderPose("mood_sad", MascotView.Mood.SAD)
        tiles += renderPose("mood_candle", MascotView.Mood.CANDLE, bg = 0xFF1F2430.toInt())
        tiles += renderPose("mood_joy", MascotView.Mood.JOY, hopPhase = 0.45f)
        tiles += renderPose("mood_confused", MascotView.Mood.CONFUSED)
        tiles += renderPose("mood_sleep", MascotView.Mood.SLEEP, bg = 0xFF232836.toInt())

        // 2.5D turns & dynamics
        tiles += renderPose("pose_turn_left", MascotView.Mood.CALM, yaw = -0.85f)
        tiles += renderPose("pose_turn_right", MascotView.Mood.CALM, yaw = 0.85f)
        tiles += renderPose("pose_turn_up", MascotView.Mood.ALERT, pitch = -0.7f)
        tiles += renderPose("pose_hop", MascotView.Mood.JOY, hopPhase = 0.5f, yaw = 0.35f)

        // Modular outfits & conflict-free stacks
        tiles += renderPose("outfit_winter", MascotView.Mood.CALM, setOf(MascotView.Item.BEANIE, MascotView.Item.SCARF, MascotView.Item.THERMOS), yaw = 0.35f)
        tiles += renderPose("outfit_ukrainian", MascotView.Mood.RADIANT, setOf(MascotView.Item.WREATH, MascotView.Item.VYSHYVANKA, MascotView.Item.SUNFLOWER), yaw = -0.35f)
        tiles += renderPose("outfit_blackout", MascotView.Mood.CANDLE, setOf(MascotView.Item.HEADLAMP, MascotView.Item.BLANKET, MascotView.Item.STATION), bg = 0xFF1D222D.toInt())
        tiles += renderPose("conflict_scarf_book", MascotView.Mood.CALM, setOf(MascotView.Item.SCARF, MascotView.Item.BOOK, MascotView.Item.SHADES))
        tiles += renderPose("conflict_flag_station", MascotView.Mood.RADIANT, setOf(MascotView.Item.FLAG_SCARF, MascotView.Item.POWERBANK, MascotView.Item.STATION))
        tiles += renderPose("conflict_headphones_blanket", MascotView.Mood.SAD, setOf(MascotView.Item.HEADPHONES, MascotView.Item.BLANKET, MascotView.Item.GENERATOR))
        tiles += renderPose("conflict_garland_borscht", MascotView.Mood.CALM, setOf(MascotView.Item.WHEAT_WREATH, MascotView.Item.GARLAND, MascotView.Item.BORSCHT))
        tiles += renderPose("conflict_candle_scarf", MascotView.Mood.CANDLE, setOf(MascotView.Item.SCARF, MascotView.Item.GENERATOR), bg = 0xFF1D222D.toInt())
        tiles += renderPose("candle_powerbank", MascotView.Mood.CANDLE, setOf(MascotView.Item.POWERBANK, MascotView.Item.STATION), bg = 0xFF1D222D.toInt())
        tiles += renderPose("candle_thermos", MascotView.Mood.CANDLE, setOf(MascotView.Item.BEANIE, MascotView.Item.SCARF, MascotView.Item.THERMOS), bg = 0xFF1D222D.toInt())
        tiles += renderPose("candle_sunflower", MascotView.Mood.CANDLE, setOf(MascotView.Item.WREATH, MascotView.Item.VYSHYVANKA, MascotView.Item.SUNFLOWER), bg = 0xFF1D222D.toInt())
        tiles += renderPose("candle_book", MascotView.Mood.CANDLE, setOf(MascotView.Item.SHADES, MascotView.Item.BOOK), bg = 0xFF1D222D.toInt())
        tiles += renderPose("candle_borscht", MascotView.Mood.CANDLE, setOf(MascotView.Item.FLAG_SCARF, MascotView.Item.BORSCHT, MascotView.Item.GENERATOR), bg = 0xFF1D222D.toInt())

        // Contact sheet (5 cols x 3 rows)
        val cols = 5
        val rows = (tiles.size + cols - 1) / cols
        val cellW = 360
        val cellH = 396
        val sheet = Bitmap.createBitmap(cols * cellW, rows * cellH, Bitmap.Config.ARGB_8888)
        val sc = Canvas(sheet)
        sc.drawColor(0xFF141820.toInt())
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        tiles.forEachIndexed { idx, (label, bmp) ->
            val col = idx % cols
            val row = idx / cols
            val x = col * cellW
            val y = row * cellH
            val scaled = Bitmap.createScaledBitmap(bmp, cellW - 16, cellW - 16, true)
            sc.drawBitmap(scaled, x + 8f, y + 8f, null)
            sc.drawText(label, x + cellW * 0.5f, y + cellH - 12f, labelPaint)
        }
        File(out, "mascot_sheet.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
