package app.svitlograf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import java.io.File
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MeadowTest {
    @Test fun backgroundPacing() {
        assertEquals(1050L, MeadowView.nextDeadline(1000L,0L,50L))
        assertEquals(1100L, MeadowView.nextDeadline(1057L,1050L,50L))
        assertEquals(1150L, MeadowView.nextDeadline(1097L,1100L,50L))
        assertEquals(1320L, MeadowView.nextDeadline(1270L,1150L,50L))
        assertEquals(61320L, MeadowView.nextDeadline(1320L,1320L,60000L))
        assertEquals(1400L, MeadowView.nextDeadline(1320L,61320L,80L))
    }

    @Test fun skyOnlyReusesIdenticalColors() {
        val sky = SkyGradient(403f, floatArrayOf(0f, .33f, .72f, .95f, 1f))
        val sunrise = sky.shader(1, 2, 3, 4, 5)
        assertSame(sunrise, sky.shader(1, 2, 3, 4, 5))
        assertNotSame(sunrise, sky.shader(1, 2, 3, 4, 6))
        val four = SkyGradient(621f, floatArrayOf(0f, .48f, .86f, 1f))
        val night = four.shader(0, 0, 0, 0)
        assertSame(night, four.shader(0, 0, 0, 0))
        assertNotSame(night, four.shader(1, 0, 0, 0))
    }

    @Test fun seasons() {
        val winter = Meadow.solar(LocalDateTime.of(2026,12,21,12,0))
        val summer = Meadow.solar(LocalDateTime.of(2026,6,21,12,0))
        assertTrue(winter.first in 3.5f..4.5f)
        assertTrue(summer.first in 7.5f..8.5f)
        assertEquals(1f,summer.second-winter.second,.05f)
    }

    @Test fun trimmedLayersOnlyDiscardClearOrCoveredPixels() {
        for (density in listOf(1f, 1.65f)) {
            val art = MeadowArt(density)
            val images = art.ridges + art.hill + art.turf + art.sprays
            assertEquals(images.size, art.bands.size)
            var nearer: IntArray? = null
            for (i in images.indices.reversed()) {
                val bitmap = images[i]
                val band = art.bands[i]
                assertFalse(band.isEmpty)
                val w = bitmap.width
                val pixels = IntArray(w * bitmap.height)
                bitmap.getPixels(pixels, 0, w, 0, 0, w, bitmap.height)
                for (y in 0 until bitmap.height) {
                    for (x in 0 until w) {
                        if (y in band.top until band.bottom && x in band.left until band.right) continue
                        val index = y*w + x
                        if (pixels[index] ushr 24 == 0) continue
                        if (nearer == null || nearer[index] ushr 24 != 255) {
                            fail("Visible pixel lost at $x,$y in layer $i at $density")
                        }
                    }
                }
                nearer = if (i in art.ridges.indices) pixels else null
            }
            assertTrue(art.bands[0].height() < art.ridges[0].height)
        }
    }

    @Test fun scenes() {
        val m = Meadow(MeadowArt())
        val out = File("build/renders/meadow").apply { mkdirs() }
        val bitmap = Bitmap.createBitmap(720,1500, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap).apply { scale(1.5f,1.5f) }
        fun render(h: Float, t: Float, name: String) {
            m.draw(c,h,t)
            File(out,"$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
        render(11f,4f,"day")
        val noon = Color.red(bitmap.getPixel(520,540))
        render(17.78f,6f,"dusk")
        render(22f,12.7f,"night")
        assertTrue(noon > Color.red(bitmap.getPixel(520,540))+50)
    }
}
