package app.svitlograf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class CardProviderTest {
    @Test fun onlyRenderedCardsAreShared() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val authority = ctx.packageName + ".cards"
        val day = DaySlots(LocalDate.now(KYIV), BooleanArray(48) { it in 14..19 })
        val bitmap = ScheduleCard.render(ctx, "Example", listOf(day), null, null)
        val dir = File(ctx.cacheDir, "cards").apply { mkdirs() }
        val file = File.createTempFile("test", ".png", dir)
        try {
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            val uri = FileProvider.getUriForFile(ctx, authority, file)
            assertEquals("image/png", ctx.contentResolver.getType(uri))
            val decoded = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
            assertEquals(bitmap.width, decoded.width)
            assertEquals(bitmap.height, decoded.height)
            try {
                FileProvider.getUriForFile(ctx, authority, File(ctx.filesDir, "feed.json"))
                fail("Private cache must not be shareable")
            } catch (_: IllegalArgumentException) {
                // Outside the provider root.
            }
        } finally {
            file.delete()
        }
    }
}
