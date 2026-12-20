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
        val folder = device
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
            if (name == "03_schedule" && device == "phone") view.findViewById<View>(R.id.sch_scroll).scrollBy(0, (-125 * dm.density).toInt())
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            if (device == "phone") {
                val captions = if (lang == "uk") listOf("Коли повернеться світло?", "Графік завжди під рукою",
                    "Плануйте свій день", "Дім, робота та рідні", "Відлік до відключення", "СвітлоБот і графік", "Аварії за адресою")
                else listOf("When will power return?", "Widgets at a glance", "Plan your day", "Home, work and family",
                    "Live outage countdown", "SvitloBot vs. schedule", "Outages at your address")
                canvas.drawColor(0xffe2e6ff.toInt())
                val title = captions[name.take(2).toInt() - 1]
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xff192558.toInt()
                    typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, 700, false)
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = 29 * dm.density
                    textSize *= minOf(1f, w * .92f / measureText(title))
                }
                canvas.drawText(title, w * .5f, h * .073f, paint)
                canvas.translate(w * .06f, h * .108f)
                canvas.scale(.88f, .88f)
                val radius = dm.density * 28
                canvas.clipPath(android.graphics.Path().apply {
                    addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, android.graphics.Path.Direction.CW)
                })
            }
            view.draw(canvas)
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
            val first = prefs.places.first()
            val dm = ctx.resources.displayMetrics
            val box = android.widget.LinearLayout(ctx).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setBackgroundColor(0xfff8f8ff.toInt())
            }
            fun widget(kind: V2Widgets.Kind, height: Int, at: LocalDateTime = now) {
                val rv = V2Widgets.build(ctx, kind, first, 384, height, at, prefs, Store.load(ctx), 0)
                box.addView(rv.apply(ctx, box), android.widget.LinearLayout.LayoutParams(
                    (384 * dm.density).toInt(), (height * dm.density).toInt()).apply { bottomMargin = (14 * dm.density).toInt() })
            }
            widget(V2Widgets.Kind.STATUS, 180)
            widget(V2Widgets.Kind.NEXT, 200)
            widget(V2Widgets.Kind.PLACES, 260)
            save(box, "02_widgets")
            box.removeAllViews()
            val iv = Logic.intervals(Store.load(ctx)!!.region(first.region)!!.days(first.group!!))
                .first { it.start.isAfter(now) }
            val at = iv.start.minusMinutes(12)
            val notif = Live.build(ctx, Schedules.followed(listOf(first)).first(), Live.Phase.Before(iv), at, 15, true)
                .setWhen(System.currentTimeMillis() + 12 * 60_000L)
            val card = notif.createBigContentView() ?: notif.createContentView()
            box.addView(card.apply(ctx, box), (390 * dm.density).toInt(), -2)
            widget(V2Widgets.Kind.DAY, 360, at)
            save(box, "05_live")
        }
        val screens = if (device == "phone") listOf(R.id.nav_now to "01_now", R.id.nav_schedule to "03_schedule",
            R.id.nav_places to "04_places", R.id.nav_now to "06_fact", R.id.nav_now to "07_dtek")
        else listOf(R.id.nav_now to "01_now", R.id.nav_schedule to "02_schedule", R.id.nav_places to "03_places", R.id.nav_settings to "04_settings")
        for ((id, name) in screens) {
            if (name == "06_fact") {
                val first = prefs.places.first()
                prefs.updatePlace(first.copy(channel = "sample"))
                val state = Svitlobot.State("sample", "Sample", System.currentTimeMillis(), false,
                    now.minusMinutes(17), first.region, first.group, emptyList(), null)
                ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().putString("sb_sample", state.toJson()).commit()
            }
            if (name == "07_dtek") {
                val first = prefs.places.first()
                val address = Dtek.Address("oem", "Example", "Example", "1", consented = true)
                prefs.updatePlace(first.copy(channel = null, address = address))
                Dtek.save(ctx, first.id, Dtek.House("Аварія", now.minusMinutes(29), now.plusMinutes(75), emptyList()), null)
            }
            val controller = Robolectric.buildActivity(HomeActivity::class.java).setup(Bundle().apply { putInt("page", id) })
            val home = controller.get()
            home.findViewById<View>(R.id.set_mascot_debug).visibility = View.GONE
            save(home.window.decorView, name)
            controller.pause().stop().destroy()
        }
    }
}
