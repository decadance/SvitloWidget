package app.svitlograf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.localization.LanguageManager
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Place
import app.svitlograf.model.Region
import app.svitlograf.schedule.FeedParser
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.WidgetRender
import java.io.File
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The classic widget at typical launcher sizes, for visual review (build/renders/gallery_*.png);
 * from Android 12 the narrow sizes show a look by default, which RenderTest renders.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class GalleryTest {
    companion object {
        private const val LIGHT_WALLPAPER = 0xFFB9C7DE.toInt()
        private const val DARK_WALLPAPER = 0xFF20242E.toInt()
        private const val WALLPAPER_MARGIN_PX = 24
    }

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-notnight-xxhdpi")
    fun lightUk() = gallery("gallery_light", LIGHT_WALLPAPER)

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-night-xxhdpi")
    fun darkUk() = gallery("gallery_dark", DARK_WALLPAPER)

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-notnight-xxhdpi")
    fun lightEn() = gallery("gallery_light_en", LIGHT_WALLPAPER)

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-night-xxhdpi")
    fun darkEn() = gallery("gallery_dark_en", DARK_WALLPAPER)

    /** Below Android 12 Glance resolves colours itself and builds containers differently. */
    @Test
    @Config(sdk = [30], qualifiers = "uk-w411dp-h891dp-notnight-xxhdpi")
    fun sdk30LightUk() = gallery("gallery_sdk30_light", LIGHT_WALLPAPER)

    @Test
    @Config(sdk = [30], qualifiers = "uk-w411dp-h891dp-night-xxhdpi")
    fun sdk30DarkUk() = gallery("gallery_sdk30_dark", DARK_WALLPAPER)

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val rendersDir = File(System.getProperty("user.dir"), "build/renders")
        .apply { mkdirs() }
    private val sampleJson = javaClass.getResource("/sample.json")!!.readText()
    private val sampleRegion = FeedParser.parse(sampleJson).region("odeska-oblast")!!
    private val region = Region(
        id = sampleRegion.id,
        nameUk = sampleRegion.nameUk,
        nameEn = sampleRegion.nameEn,
        emergency = false,
        groups = sampleRegion.groups.mapValues { (_, days) ->
            days + days.map { day ->
                DaySlots(day.date.plus(1, DateTimeUnit.DAY), day.off.reversedArray())
            }
        },
    )
    private val sizes = listOf(
        180 to 100,
        180 to 210,
        250 to 140,
        340 to 205,
        340 to 320,
        340 to 430,
        420 to 520,
    )

    /** Renders every size to `<prefix>_<W>x<H>.png` on a [wallpaper]-coloured background. */
    private fun gallery(prefix: String, wallpaper: Int) {
        val prefs = PreferenceStorage(ctx)
        prefs.fetchedAt = System.currentTimeMillis() - 3 * 60_000

        val place = Place(id = 1, name = "", region = region.id, group = "2.1")
        val now = LocalDateTime(2026, 11, 4, 13, 10)
        val data = WidgetData.from(prefs, place, region, LanguageManager.selected(ctx), now)

        sizes.forEach { (widthDp, heightDp) ->
            render("${prefix}_${widthDp}x$heightDp", data, widthDp, heightDp, wallpaper)
        }
    }

    private fun render(
        name: String,
        data: WidgetData,
        widthDp: Int,
        heightDp: Int,
        wallpaper: Int,
    ) {
        val view = WidgetRender.inflateClassic(ctx, data, widthDp, heightDp)

        val density = ctx.resources.displayMetrics.density
        val widthPx = (widthDp * density).toInt()
        val heightPx = (heightDp * density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, widthPx, heightPx)

        val bitmap = Bitmap.createBitmap(
            widthPx + 2 * WALLPAPER_MARGIN_PX,
            heightPx + 2 * WALLPAPER_MARGIN_PX,
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(wallpaper)
        canvas.translate(WALLPAPER_MARGIN_PX.toFloat(), WALLPAPER_MARGIN_PX.toFloat())
        view.draw(canvas)

        File(rendersDir, "$name.png").outputStream().use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
    }
}
