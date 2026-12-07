package app.svitlograf

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import app.svitlograf.localization.LanguageManager
import app.svitlograf.model.ChannelState
import app.svitlograf.model.DaySlots
import app.svitlograf.model.GroupMatch
import app.svitlograf.model.Place
import app.svitlograf.model.Region
import app.svitlograf.model.Release
import app.svitlograf.model.WidgetLooks
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.schedule.FeedParser
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.ui.UiClock
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.WidgetRender
import java.io.File
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the widget and the app to PNGs in build/renders for visual review. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class RenderTest {
    companion object {
        private const val DARK_WALLPAPER = 0xFF20242E.toInt()
        private const val LIGHT_WALLPAPER = 0xFFB9C7DE.toInt()

        /** Wallpaper visible around the widget in each render, px. */
        private const val WALLPAPER_MARGIN = 48
    }

    @Before fun setup() {
        File(ctx.filesDir, "feed.json").writeText(json)
        PreferenceStorage(ctx).apply {
            updatePlace(places.first().copy(region = "odeska-oblast", group = "2.1"))
            fetchedAt = System.currentTimeMillis() - 3 * 60_000
        }
    }

    @After fun reset() {
        UiClock.fixed = null
    }

    /** Heights between the old fixed tiers: the interval line must show. */
    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-night-xxhdpi")
    fun heightsDarkUk() {
        val now = LocalDateTime(2026, 11, 4, 17, 58)
        val tomorrowToo = withTomorrow(odesa)

        for (heightDp in listOf(190, 206, 220, 240)) {
            widget(
                "heights_$heightDp",
                now,
                widthDp = 360,
                heightDp = heightDp,
                region = odesa,
                group = "2.1",
                dark = true,
            )
            widget(
                "heights_${heightDp}_tomorrow",
                now,
                widthDp = 360,
                heightDp = heightDp,
                region = tomorrowToo,
                group = "2.1",
                dark = true,
            )
        }
    }

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-notnight-xxhdpi")
    fun multiLightUk() = twoAddresses("light_uk", dark = false)

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-night-xxhdpi")
    fun multiDarkUk() = twoAddresses("dark_uk", dark = true)

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-notnight-xxhdpi")
    fun widgetLightUk() = widgetStates("light_uk", dark = false)

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-night-xxhdpi")
    fun widgetDarkUk() = widgetStates("dark_uk", dark = true)

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-notnight-xxhdpi")
    fun widgetLightEn() = widgetStates("light_en", dark = false)

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-night-xxhdpi")
    fun widgetDarkEn() = widgetStates("dark_en", dark = true)

    /** Every look at its size class's preview size: power on, off, and an address not set up. */
    @Test
    @Config(qualifiers = "en-w411dp-h891dp-notnight-xxhdpi")
    fun looksLightEn() = looks("light", dark = false)

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-night-xxhdpi")
    fun looksDarkEn() = looks("dark", dark = true)

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-notnight-xxhdpi")
    fun appLightUk() = app("app_light_uk")

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-night-xxhdpi")
    fun appDarkUk() = app("app_dark_uk")

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-night-xxhdpi")
    fun appDarkEn() = app("app_dark_en")

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-notnight-xxhdpi")
    fun appMultiUk() {
        val prefs = PreferenceStorage(ctx)
        prefs.updatePlace(prefs.places.first().copy(name = "Дім"))

        val work = prefs.addPlace("Робота").copy(region = "kyiv", group = "3.1")
        prefs.updatePlace(work)
        prefs.selectedPlace = work.id

        app("app_multi_uk")
    }

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-notnight-xxhdpi")
    fun appChannelUk() {
        attachChannel()

        app("app_channel_uk")
    }

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-notnight-xxhdpi", fontScale = 1.3f)
    fun appChannelUkLargeFont() {
        attachChannel()

        app("app_channel_uk_font13")
    }

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-notnight-xxhdpi")
    fun appChannelEn() {
        attachChannel()

        app("app_channel_en")
    }

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-notnight-xxhdpi", fontScale = 1.3f)
    fun appChannelEnLargeFont() {
        attachChannel()

        app("app_channel_en_font13")
    }

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-notnight-xxhdpi")
    fun appUpdateUk() {
        PreferenceStorage(ctx).availableUpdate = Release(
            versionCode = 99,
            versionName = "1.2.0",
            file = "svitlograf-1.2.0.apk",
            bytes = 1,
            sha256 = "00",
            notes = mapOf(
                "uk" to "Кілька адрес і віджетів, оновлення в застосунку.",
                "en" to "Several addresses.",
            ),
        ).toJson()

        app("app_update_uk")
    }

    @Test
    @Config(qualifiers = "uk-w411dp-h891dp-notnight-xxhdpi")
    fun configScreenUk() {
        val prefs = PreferenceStorage(ctx)
        prefs.updatePlace(prefs.places.first().copy(name = "Дім"))
        prefs.updatePlace(prefs.addPlace("Робота").copy(region = "kyiv", group = "3.1"))
        prefs.addPlace("Мама")

        val intent = Intent(ctx, WidgetConfigActivity::class.java)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 7)

        app("config_uk", intent, WidgetConfigActivity::class.java)
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val rendersDir = File(
        System.getProperty("user.dir"),
        "build/renders/${BuildConfig.FLAVOR}",
    ).apply { mkdirs() }
    private val looksDir = File(System.getProperty("user.dir"), "build/renders/looks")
        .apply { mkdirs() }
    private val json = javaClass.getResource("/sample.json")!!.readText()
    private val feed = FeedParser.parse(json)
    private val odesa = feed.region("odeska-oblast")!!

    /** The address follows a channel that read fine: the segment shows Remove next to Check. */
    private fun attachChannel() {
        val prefs = PreferenceStorage(ctx)
        val name = "svitlobot_DesantniyBylv"

        prefs.updatePlace(prefs.places.first().copy(channel = name))
        prefs.setChannelState(
            ChannelState(
                name = name,
                title = "СвітлоБот ⚡ Desantniy_Bulvar",
                checkedAt = System.currentTimeMillis(),
                on = true,
                since = LocalDateTime(2026, 11, 4, 12, 40),
                region = "odeska-oblast",
                group = "2.1",
                candidates = listOf(GroupMatch("odeska-oblast", "2.1")),
                error = null,
            ),
        )
    }

    private fun save(
        view: View,
        widthPx: Int,
        heightPx: Int,
        file: File,
        wallpaper: Int,
    ) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, widthPx, heightPx)

        val bitmap = Bitmap.createBitmap(
            widthPx + 2 * WALLPAPER_MARGIN,
            heightPx + 2 * WALLPAPER_MARGIN,
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(wallpaper)
        canvas.translate(WALLPAPER_MARGIN.toFloat(), WALLPAPER_MARGIN.toFloat())
        view.draw(canvas)

        file.outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun widget(
        name: String,
        now: LocalDateTime,
        widthDp: Int,
        heightDp: Int,
        region: Region? = odesa,
        group: String? = "2.1",
        dark: Boolean,
        place: Place? = null,
        looks: WidgetLooks? = null,
        dir: File = rendersDir,
    ) {
        val prefs = PreferenceStorage(ctx)
        val shown = place ?: Place(id = 1, name = "", region = region?.id, group = group)
        val data = WidgetData.from(
            prefs,
            shown,
            region,
            LanguageManager.selected(ctx),
            now,
            looks = looks ?: prefs.widgets.looks(),
        )
        val view = WidgetRender.inflate(ctx, data, widthDp, heightDp)

        val density = ctx.resources.displayMetrics.density
        save(
            view,
            widthPx = (widthDp * density).toInt(),
            heightPx = (heightDp * density).toInt(),
            file = File(dir, "$name.png"),
            wallpaper = if (dark) DARK_WALLPAPER else LIGHT_WALLPAPER,
        )
    }

    /** `looks/<look>_<state>_<light|dark>.png` for each look that isn't the classic widget. */
    private fun looks(theme: String, dark: Boolean) {
        val scenes = mapOf(
            "on" to Triple(LocalDateTime(2026, 11, 4, 13, 22), odesa, "2.1"),
            "off" to Triple(LocalDateTime(2026, 11, 4, 15, 12), odesa, "2.1"),
            "setup" to Triple(LocalDateTime(2026, 11, 4, 12, 0), null, null),
        )

        for (size in WidgetSizeClass.entries) {
            for ((index, look) in size.looks.withIndex()) {
                if (look.classic) continue

                for ((scene, shown) in scenes) {
                    widget(
                        "${look.name.lowercase()}_${scene}_$theme",
                        shown.first,
                        widthDp = size.previewWidthDp,
                        heightDp = size.previewHeightDp,
                        region = shown.second,
                        group = shown.third,
                        dark = dark,
                        looks = WidgetLooks().with(size, index),
                        dir = looksDir,
                    )
                }
            }
        }
    }

    private fun widgetStates(prefix: String, dark: Boolean) {
        widget(
            "${prefix}_1_on_4x3",
            LocalDateTime(2026, 11, 4, 13, 22),
            widthDp = 360,
            heightDp = 260,
            dark = dark,
        )
        widget(
            "${prefix}_2_off_4x3",
            LocalDateTime(2026, 11, 4, 15, 12),
            widthDp = 360,
            heightDp = 260,
            dark = dark,
        )
        widget(
            "${prefix}_3_medium",
            LocalDateTime(2026, 11, 4, 11, 5),
            widthDp = 360,
            heightDp = 215,
            dark = dark,
        )
        widget(
            "${prefix}_4_compact",
            LocalDateTime(2026, 11, 4, 11, 5),
            widthDp = 330,
            heightDp = 170,
            dark = dark,
        )
        widget(
            "${prefix}_5_tomorrow",
            LocalDateTime(2026, 11, 4, 20, 40),
            widthDp = 360,
            heightDp = 260,
            region = withTomorrow(odesa),
            group = "5.1",
            dark = dark,
        )
        widget(
            "${prefix}_6_setup",
            LocalDateTime(2026, 11, 4, 12, 0),
            widthDp = 360,
            heightDp = 215,
            region = null,
            group = null,
            dark = dark,
        )
        actualState(prefix, dark)
        widget(
            "${prefix}_7_emergency",
            LocalDateTime(2026, 11, 4, 12, 0),
            widthDp = 360,
            heightDp = 260,
            region = Region(
                id = "odeska-oblast",
                nameUk = "",
                nameEn = "",
                emergency = true,
                groups = odesa.groups,
            ),
            group = "2.1",
            dark = dark,
        )
    }

    /** The channel agrees with the schedule (on) and then contradicts it (off since 13:05). */
    private fun actualState(prefix: String, dark: Boolean) {
        val now = LocalDateTime(2026, 11, 4, 13, 22)
        val place = Place(id = 1, name = "", region = "odeska-oblast", group = "2.1")
            .copy(channel = "svitlobot_x")
        val state = ChannelState(
            name = "svitlobot_x",
            title = "СвітлоБот",
            checkedAt = ScheduleCalculator.epochMillis(now) - 5 * 60_000L,
            on = true,
            since = LocalDateTime(2026, 11, 4, 12, 40),
            region = "odeska-oblast",
            group = "2.1",
            candidates = listOf(GroupMatch("odeska-oblast", "2.1")),
            error = null,
        )

        PreferenceStorage(ctx).setChannelState(state)
        widget(
            "${prefix}_10_actual",
            now,
            widthDp = 360,
            heightDp = 215,
            dark = dark,
            place = place,
        )

        PreferenceStorage(ctx).setChannelState(
            state.copy(on = false, since = LocalDateTime(2026, 11, 4, 13, 5)),
        )
        widget(
            "${prefix}_11_actual_mismatch",
            now,
            widthDp = 360,
            heightDp = 260,
            dark = dark,
            place = place,
        )
    }

    /** Two addresses: the header names the one each widget shows. */
    private fun twoAddresses(prefix: String, dark: Boolean) {
        val prefs = PreferenceStorage(ctx)
        val work = prefs.addPlace("Робота").copy(region = "kyiv", group = "3.1")
        prefs.updatePlace(work)
        prefs.updatePlace(prefs.places.first().copy(name = "Дім"))

        val now = LocalDateTime(2026, 11, 4, 15, 12)
        widget(
            "${prefix}_8_multi_home",
            now,
            widthDp = 360,
            heightDp = 260,
            region = odesa,
            group = "2.1",
            dark = dark,
            place = prefs.places.first(),
        )
        widget(
            "${prefix}_9_multi_work",
            now,
            widthDp = 360,
            heightDp = 260,
            region = feed.region("kyiv"),
            group = "3.1",
            dark = dark,
            place = work,
        )
    }

    /** [region] as published (never in an emergency), plus a made-up tomorrow for every group. */
    private fun withTomorrow(region: Region) = Region(
        id = region.id,
        nameUk = region.nameUk,
        nameEn = region.nameEn,
        emergency = false,
        groups = region.groups.mapValues { (_, days) ->
            days + days.map { DaySlots(it.date.plus(1, DateTimeUnit.DAY), it.off.reversedArray()) }
        },
    )

    private fun app(
        name: String,
        intent: Intent? = null,
        activityClass: Class<out Activity> = MainActivity::class.java,
    ) {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        UiClock.fixed = LocalDateTime(2026, 11, 4, 13, 22)
        // No update check: its network answer would race the capture and drop the update card.
        PreferenceStorage(ctx).updateCheckedAt = System.currentTimeMillis()

        val activity = Robolectric.buildActivity(activityClass, intent).setup().get()
        // Runs the widget preview's Glance composition, which lands after the first frame.
        shadowOf(Looper.getMainLooper()).idle()
        // Robolectric isn't in touch mode: the first frame focused the first focusable node, the
        // name field, as the widget preview wasn't there yet. On a phone nothing is focused.
        activity.window.decorView.findFocus()?.clearFocus()
        shadowOf(Looper.getMainLooper()).idle()

        captureFull(activity, File(rendersDir, "$name.png"))
    }
}
