package app.svitlograf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import androidx.work.testing.WorkManagerTestInitHelper
import app.svitlograf.tv.TvActivity
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.LocalDateTime
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class StoreScreensTest {
    @Test @Config(qualifiers = "uk-w432dp-h768dp-notnight-xxhdpi") fun ukphone() = capture("uk", "phone")
    @Test @Config(qualifiers = "uk-w720dp-h1280dp-night-xhdpi") fun uktablet7() = capture("uk", "tablet7")
    @Test @Config(qualifiers = "uk-w1280dp-h720dp-land-notnight-xhdpi") fun uktablet10() = capture("uk", "tablet10")
    @Test @Config(qualifiers = "uk-w960dp-h540dp-land-night-xhdpi") fun uktv() = capture("uk", "tv")
    @Test @Config(qualifiers = "en-w432dp-h768dp-notnight-xxhdpi") fun enphone() = capture("en", "phone")
    @Test @Config(qualifiers = "en-w720dp-h1280dp-night-xhdpi") fun entablet7() = capture("en", "tablet7")
    @Test @Config(qualifiers = "en-w1280dp-h720dp-land-notnight-xhdpi") fun entablet10() = capture("en", "tablet10")
    @Test @Config(qualifiers = "en-w960dp-h540dp-land-night-xhdpi") fun entv() = capture("en", "tv")

    @Test @Config(qualifiers = "uk-w432dp-h768dp-night-xxhdpi") fun ukDial() = capture("uk", "phoneDark")
    @Test @Config(qualifiers = "en-w432dp-h768dp-night-xxhdpi") fun enDial() = capture("en", "phoneDark")

    private fun capture(lang: String, device: String) {
        val ctx = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        android.os.SystemClock.setCurrentTimeMillis(System.currentTimeMillis())
        val now = LocalDateTime.now(KYIV)
        val day = now.toLocalDate()
        val sample = JSONObject(javaClass.getResource("/sample.json")!!.readText())
        val region = sample.getJSONArray("regions").getJSONObject(0)
        val schedule = region.getJSONObject("schedule")
        val names = if (lang == "uk") listOf("Дім", "Робота", "Батьки", "Дача") else listOf("Home", "Work", "Parents", "Cottage")
        val prefs = Prefs(ctx)
        names.take(if (device.startsWith("phone")) 3 else 4).forEachIndexed { index, name ->
            val group = "${index + 1}.1"
            val days = JSONObject()
            for (offset in 0..1) {
                val slots = JSONObject()
                for (slot in 0..47) {
                    val phase = (slot - now.hour * 2 + 48 + 5 * index + offset * 2) % 16
                    slots.put(String.format(Locale.US, "%02d:%02d", slot / 2, slot % 2 * 30), if (phase in 4..9) 2 else 1)
                }
                days.put(day.plusDays(offset.toLong()).toString(), slots)
            }
            schedule.put(group, days)
            val place = if (index == 0) prefs.places.first() else prefs.addPlace(name)
            prefs.updatePlace(place.copy(name = name, region = region.getString("cpu"), group = group))
        }
        prefs.selectedPlace = prefs.places.first().id
        prefs.fetchedAt = System.currentTimeMillis() - 120000
        File(ctx.filesDir, "feed.json").writeText(sample.put("date_today", day.toString())
            .put("date_tomorrow", day.plusDays(1).toString()).toString())
        ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().putBoolean(OnboardingActivity.DONE, true).commit()
        val folder = device.removeSuffix("Dark")
        val out = File("build/play-shots/$folder/$lang").apply { mkdirs() }
        fun save(view: View, name: String) {
            val dm = ctx.resources.displayMetrics
            val w = dm.widthPixels
            val h = dm.heightPixels
            repeat(3) {
                ShadowLooper.idleMainLooper()
                view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, w, h)
                view.viewTreeObserver.dispatchOnGlobalLayout()
            }
            if (name == "07_day") view.findViewById<View>(R.id.page_now).scrollTo(0, (495 * dm.density).toInt())
            if (name == "02_schedule" && device == "phone") view.findViewById<View>(R.id.sch_scroll).scrollBy(0, (-125 * dm.density).toInt())
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            File(out, "$name.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 98, it) }
            bmp.recycle()
        }
        if (device == "tv") {
            val tv = Robolectric.buildActivity(TvActivity::class.java).setup()
            save(tv.get().window.decorView, "01_board")
            tv.pause().stop().destroy()
            return
        }
        if (device == "phone") {
            val intent = android.content.Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_WIDGETS)
            val looks = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
            save(looks.get().window.decorView, "05_widgets")
            looks.pause().stop().destroy()
            val tour = Robolectric.buildActivity(OnboardingActivity::class.java).setup(Bundle().apply { putInt("page", 4) })
            save(tour.get().window.decorView, "06_tour")
            tour.pause().stop().destroy()
        }
        for ((id, name) in listOf(R.id.nav_now to "01_now", R.id.nav_schedule to "02_schedule",
            R.id.nav_places to "03_places", R.id.nav_settings to "04_settings")) {
            val controller = Robolectric.buildActivity(HomeActivity::class.java).setup(Bundle().apply { putInt("page", id) })
            val home = controller.get()
            home.findViewById<View>(R.id.set_mascot_debug).visibility = View.GONE
            save(home.window.decorView, if (device == "phoneDark") "07_day" else name)
            controller.pause().stop().destroy()
            if (device == "phoneDark") break
        }
    }
}
