package app.svitlograf

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "uk-w411dp-h891dp-xhdpi")
class GlassTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val sp get() = ctx.getSharedPreferences(Prefs.NAME, 0)
    private val feed = Parser.parse(javaClass.getResource("/sample.json")!!.readText())
    private val now = LocalDateTime.of(2026, 11, 4, 13, 10)
    private val place = Place(1, "Дім", "odeska-oblast", "2.1")

    private fun shot(v: View, w: Int, h: Int, file: String) {
        val width = w * 2
        val height = h * 2
        v.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xff636991.toInt())
        v.draw(canvas)
        val out = File("build/renders").apply { mkdirs() }
        File(out, "glass_$file.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun optIn() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        sp.edit().putBoolean(OnboardingActivity.DONE, true).apply()
        assertFalse(Glass.enabled(ctx))
        val controller = Robolectric.buildActivity(HomeActivity::class.java).setup()
        controller.get().findViewById<CompoundButton>(R.id.set_glass).performClick()
        assertTrue(Glass.enabled(ctx))
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val home = controller.get()
        val toggle = home.findViewById<CompoundButton>(R.id.set_glass)
        assertTrue(toggle.isChecked)
        shot(home.findViewById(R.id.root), 411, 891, "home")
        home.findViewById<View>(R.id.nav_settings).performClick()
        shot(home.findViewById(R.id.root), 411, 891, "settings")
        toggle.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertFalse(Glass.enabled(ctx))
        controller.pause().stop().destroy()
    }

    @Test fun meadowDay() = landscape("day", 0L)
    @Test @Config(qualifiers = "+night") fun meadowNight() = landscape("night", 30000L)

    private fun landscape(name: String, offset: Long) {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        val date = LocalDateTime.now(KYIV).toLocalDate()
        File(ctx.filesDir, "feed.json").writeText(javaClass.getResource("/sample.json")!!.readText()
            .replace("2026-11-04", date.toString()).replace("2026-11-05", date.plusDays(1).toString()))
        sp.edit().putBoolean(OnboardingActivity.DONE, true).putBoolean(Glass.KEY, true).apply()
        Prefs(ctx).apply {
            updatePlace(places.first().copy(name = place.name, region = place.region, group = place.group))
            fetchedAt = System.currentTimeMillis()
        }
        val controller = Robolectric.buildActivity(HomeActivity::class.java).setup()
        try {
            val home = controller.get()
            val pages = home.findViewById<EdgePages>(R.id.pages)
            val bg = pages.getChildAt(0) as MeadowView
            org.robolectric.util.ReflectionHelpers.setField(bg, "scene", Meadow(MeadowArt()))
            bg.demoStart = android.os.SystemClock.uptimeMillis() - offset
            shot(home.findViewById(R.id.root), 411, 891, "meadow_$name")
            assertEquals(pages.height, bg.height)
            assertEquals(pages.width, bg.width)
            if (name == "day") {
                home.findViewById<View>(R.id.edit_glass).performClick()
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                val editor = home.findViewById<View>(R.id.glass_editor)
                assertTrue(editor.height > 0)
                assertTrue(editor.top > pages.height / 3)
                shot(home.findViewById(android.R.id.content), 411, 891, "editor")
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test fun light() = widgets("light")
    @Test @Config(qualifiers = "+night") fun dark() = widgets("dark")

    private fun widgets(mode: String) {
        val prefs = Prefs(ctx)
        prefs.updatePlace(place)
        prefs.fetchedAt = System.currentTimeMillis()
        fun check(w: Int, h: Int, name: String, make: () -> RemoteViews) {
            sp.edit().putBoolean(Glass.KEY, true).apply()
            val view = make().apply(ctx, FrameLayout(ctx))
            shot(view, w, h, "${mode}_$name")
            sp.edit().putBoolean(Glass.KEY, false).apply()
            make().reapply(ctx, view)
        }
        Compact.Bucket.entries.forEach { b ->
            val options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, b.previewW)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, b.previewH)
            }
            repeat(b.count) { i ->
                check(b.previewW, b.previewH, "${b.key}_$i") {
                    Widget.build(ctx, place, options, now, feed.region(place.region), style = { i })
                }
            }
        }
        V2Widgets.Kind.entries.forEach { kind ->
            check(340, 210, kind.name) { V2Widgets.build(ctx, kind, place, 340, 210, now, prefs, feed, 0) }
        }
    }
}
