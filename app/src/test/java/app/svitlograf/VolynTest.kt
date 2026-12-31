package app.svitlograf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class VolynTest {
    private val date = LocalDate.of(2026, 12, 8)

    /** 08.12.2026, as published at 18:19. */
    private val expected = mapOf(
        "1.1" to "06:00–07:00, 08:00–08:30, 16:00–19:00, 22:30–24:00",
        "1.2" to "06:00–07:00, 08:00–08:30, 22:30–24:00",
        "2.1" to "06:00–07:00, 08:00–08:30, 22:30–24:00",
        "2.2" to "08:30–12:00, 22:30–24:00",
        "3.1" to "08:30–12:00",
        "3.2" to "08:30–10:30, 16:00–19:00",
        "4.1" to "19:30–22:30",
        "4.2" to "19:30–22:30",
        "5.1" to "19:00–22:30",
        "5.2" to "19:00–22:30",
        "6.1" to "19:30–20:00",
        "6.2" to null,
    )

    private fun describe(day: Map<String, BooleanArray>) = day.mapValues { Logic.formatDay(DaySlots(date, it.value)) }

    private fun picture(): Bitmap = javaClass.getResourceAsStream("/volyn_gpv.png")!!.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })!!
    }

    @Test fun readsPictureGrid() {
        val day = Volyn.parsePicture(picture())
        assertNotNull(day)
        assertEquals(expected, describe(day!!))
    }

    @Test fun readsSiteTable() {
        val html = javaClass.getResource("/volyn_site.html")!!.readText()
        val days = Volyn.parseSite(html)
        assertEquals(setOf(date), days.keys)
        assertEquals(expected - "6.2", describe(days.getValue(date)))
        assertTrue(Volyn.region(days).days("6.2").isEmpty())
    }

    @Test fun pictureAndTableAgree() {
        val a = Volyn.parsePicture(picture())!!
        val b = Volyn.parseSite(javaClass.getResource("/volyn_site.html")!!.readText()).getValue(date)
        assertEquals(Volyn.GROUPS.toSet() - "6.2", b.keys)
        b.keys.forEach { assertTrue(it, a.getValue(it).contentEquals(b.getValue(it))) }
    }

    @Test fun badPictureIsRejected() {
        assertNull(Volyn.parsePicture(null))
        assertNull(Volyn.parsePicture(Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }))
        val full = picture()
        // Only the 00–12 block: half of the grid is missing.
        assertNull(Volyn.parsePicture(Bitmap.createBitmap(full, 0, 0, full.width, full.height / 2)))
    }

    @Test fun badSiteInputGivesNothing() {
        assertTrue(Volyn.parseSite("").isEmpty())
        assertTrue(Volyn.parseSite("<html><p>Вибраної адреси у графіках не знайдено.</p></html>").isEmpty())
        assertTrue(Volyn.parseSite("<td>1.1</td><td>soon</td><td>06:00-07:00</td>").isEmpty())
    }

    @Test fun archivePicksNewestPicturePerDay() {
        val json = javaClass.getResource("/volyn_archive.json")!!.readText()
        assertEquals(
            mapOf(
                LocalDate.of(2026, 12, 7) to "/media/2026/12/6b17249c99de1_GPV.png",
                date to "/media/2026/12/6b182e0fd0f0b_GPV.png",
            ),
            Volyn.parseArchive(LocalDate.of(2026, 12, 7), listOf(json)),
        )
        assertEquals(setOf(date), Volyn.parseArchive(date, listOf(json)).keys)
        assertTrue(Volyn.parseArchive(date, listOf("[]")).isEmpty())
        // A newer picture on a later page still wins.
        val page2 = """[{"id":900,"dateGraph":"2026-12-08T00:00:00+00:00","imageUrl":{"contentUrl":"/media/x.png"}}]"""
        assertEquals("/media/x.png", Volyn.parseArchive(date, listOf(json, page2))[date])
        assertTrue(Volyn.parseArchive(date, listOf("""[{"id":1,"dateGraph":"x"},{"id":2}]""")).isEmpty())
    }

    @Test fun cacheRoundTrip() {
        val r = Volyn.region(mapOf(date to Volyn.parsePicture(picture())!!))
        val back = Parser.parse(Volyn.toJson(r)).region(Volyn.ID)!!
        assertEquals("Волинська область", back.nameUk)
        assertEquals(Volyn.GROUPS, back.sortedGroups)
        assertEquals(expected, back.groups.mapValues { Logic.formatDay(it.value.single()) })
    }

    @Test fun mainFeedWins() {
        val base = Parser.parse(javaClass.getResource("/sample.json")!!.readText())
        val ours = Volyn.region(mapOf(date to Volyn.parsePicture(picture())!!))
        val merged = Volyn.merge(base, ours)!!
        assertSame(ours, merged.region(Volyn.ID))
        assertEquals(base.regions.size + 1, merged.regions.size)

        val upstream = RegionData(Volyn.ID, "Волинська", "Volyn", false, emptyMap())
        val withVolyn = Feed(base.regions + upstream)
        assertSame(withVolyn, Volyn.merge(withVolyn, ours))
        assertSame(upstream, Volyn.merge(withVolyn, ours)!!.region(Volyn.ID))
        assertSame(base, Volyn.merge(base, null))
    }

    @Test fun storeMergesCacheAndDropsItWhenFeedHasVolyn() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        File(ctx.filesDir, "feed.json").writeText(javaClass.getResource("/sample.json")!!.readText())
        val cache = File(ctx.filesDir, "volyn.json")
        cache.writeText(Volyn.toJson(Volyn.region(mapOf(date to Volyn.parsePicture(picture())!!))))
        Prefs(ctx).volynFetchedAt = 1234
        val feed = Store.load(ctx)!!
        assertNotNull(feed.region(Volyn.ID))
        assertNotNull(feed.region("odeska-oblast"))
        assertEquals(1234, Prefs(ctx).fetchedAt(Volyn.ID))

        val upstream = Feed(feed.regions.filter { it.id != Volyn.ID } + RegionData(Volyn.ID, "В", "V", false, emptyMap()))
        assertFalse(Volyn.sync(ctx, upstream))
        assertFalse(cache.exists())
        assertEquals(0, Prefs(ctx).volynFetchedAt)
        assertNull(Store.load(ctx)!!.region(Volyn.ID))
    }

    @Test fun keepsCachedDaysTheSourcesStopListing() {
        val today = Volyn.parsePicture(picture())!!
        val old = Volyn.region(mapOf(date to today, date.plusDays(1) to today))
        val fresh = mapOf(date to today.mapValues { BooleanArray(SLOTS) })
        val kept = Volyn.keep(old, fresh, date)
        assertEquals(setOf(date, date.plusDays(1)), kept.keys)
        assertTrue(kept.getValue(date).values.none { it.any { off -> off } })
        assertEquals(describe(today), describe(kept.getValue(date.plusDays(1))))
        assertEquals(setOf(date), Volyn.keep(old, fresh, date.plusDays(2)).keys)
        assertEquals(1, Volyn.keep(old, emptyMap(), date.plusDays(1)).size)
    }
}
