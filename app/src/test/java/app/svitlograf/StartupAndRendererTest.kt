package app.svitlograf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class StartupAndRendererTest {
    @Test @Config(sdk = [30,32,34])
    fun noStartupCollectionOnFreshInstall() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(CloudReports.enabled(ctx))
        CloudReports.resumeMonitoring(ctx)
        assertNull(CloudReports.beginHomeDraw(ctx))
        if (CloudReports.available) {
            val firebase = Class.forName("com.google.firebase.FirebaseApp")
            val apps = firebase.getMethod("getApps", Context::class.java).invoke(null, ctx) as List<*>
            assertTrue(apps.isEmpty())
        }
    }

    @Test @Config(sdk = [30,32,34])
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun softwareFrameUnaffectedByViewport() {
        val meadow = Meadow(MeadowArt())
        val bitmap = Bitmap.createBitmap(720,1500, Bitmap.Config.ARGB_8888)
        val check = Bitmap.createBitmap(720,1500, Bitmap.Config.ARGB_8888)
        val a = Canvas(bitmap).apply { scale(1.5f,1.5f) }
        val b = Canvas(check).apply { scale(1.5f,1.5f) }
        listOf(12f, 17.75f, 22f).forEach { hour ->
            meadow.draw(a, hour, 5.625f)
            meadow.draw(b, hour, 5.625f, viewportWidth = 720, viewportHeight = 1500)
            assertTrue(check.sameAs(bitmap))
            assertEquals(255, Color.alpha(check.getPixel(275,120)))
        }
    }
}
