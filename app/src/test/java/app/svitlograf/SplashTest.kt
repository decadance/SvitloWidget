package app.svitlograf

import android.content.ComponentName
import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.splashscreen.R as SplashR
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import java.io.File
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SplashTest {
    @Test fun splashIconFitsTheVisibleCircle() {
        val size = 432
        val unit = size / 108f
        val drawable = AppCompatResources.getDrawable(ctx, R.drawable.ic_splash)!!
        drawable.setBounds(0, 0, size, size)

        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        drawable.draw(Canvas(bitmap))
        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)

        var maxRadius = 0f
        val opaque = HashSet<Int>()
        for (y in 0 until size) for (x in 0 until size) {
            val pixel = pixels[y * size + x]
            if ((pixel ushr 24) == 0) continue
            maxRadius = maxOf(maxRadius, hypot((x + 0.5f) / unit - 54f, (y + 0.5f) / unit - 54f))
            if ((pixel ushr 24) == 255) opaque += pixel
        }

        assertTrue("maxR=$maxRadius", maxRadius <= 34f)
        assertTrue("maxR=$maxRadius", maxRadius >= 31f)
        assertTrue(
            opaque.containsAll(
                listOf(0xFF2E9E5B.toInt(), 0xFFE0473F.toInt(), 0xFFF2B705.toInt()),
            ),
        )

        val review = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(review)
        canvas.drawColor(ctx.getColor(R.color.icon_bg))
        drawable.draw(canvas)
        val stroke = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = 0xFFFFFFFF.toInt()
        }
        canvas.drawCircle(size / 2f, size / 2f, 36f * unit, stroke)

        val rendersDir = File(System.getProperty("user.dir"), "build/renders/${BuildConfig.FLAVOR}")
            .apply { mkdirs() }
        File(rendersDir, "splash_icon.png").outputStream().use {
            review.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun startingThemeUsesIconBackgroundAndSplashIcon() {
        val starting = theme(R.style.Theme_Svitlograf_Starting)

        assertEquals(
            ctx.getColor(R.color.icon_bg),
            starting.value(SplashR.attr.windowSplashScreenBackground).data,
        )
        assertEquals(
            R.drawable.ic_splash,
            starting.value(SplashR.attr.windowSplashScreenAnimatedIcon).resourceId,
        )
        assertEquals(
            R.style.Theme_Svitlograf,
            starting.value(SplashR.attr.postSplashScreenTheme).resourceId,
        )
        assertEquals(
            ctx.getColor(R.color.icon_bg),
            starting.value(android.R.attr.windowSplashScreenBackground).data,
        )
    }

    @Test fun configThemeHasNoSplashIcon() {
        val config = theme(R.style.Theme_Svitlograf_Config)

        assertEquals(
            android.R.color.transparent,
            config.value(android.R.attr.windowSplashScreenAnimatedIcon).resourceId,
        )
        assertEquals(
            ctx.getColor(R.color.window_bg),
            config.value(android.R.attr.windowSplashScreenBackground).data,
        )
    }

    @Test fun manifestThemes() {
        assertEquals(
            R.style.Theme_Svitlograf_Starting,
            activityTheme(MainActivity::class.java),
        )
        assertEquals(
            R.style.Theme_Svitlograf_Config,
            activityTheme(WidgetConfigActivity::class.java),
        )
    }

    @Test @Config(sdk = [30]) fun mainActivitySwapsToAppThemeSdk30() = swapsToAppTheme()

    @Test @Config(sdk = [34]) fun mainActivitySwapsToAppThemeSdk34() = swapsToAppTheme()

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun theme(style: Int) = ctx.resources.newTheme().apply { applyStyle(style, true) }

    private fun Resources.Theme.value(attr: Int) =
        TypedValue().also { assertTrue(resolveAttribute(attr, it, true)) }

    private fun activityTheme(activityClass: Class<*>) =
        ctx.packageManager.getActivityInfo(ComponentName(ctx, activityClass), 0).theme

    private fun swapsToAppTheme() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()

        assertEquals(
            activity.getColor(R.color.window_bg),
            activity.theme.value(android.R.attr.windowBackground).data,
        )
    }
}
