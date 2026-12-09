package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HeldTest {
    private val sample = javaClass.getResource("/sample.json")!!.readText()

    private fun without(vararg ids: String): String {
        val o = JSONObject(sample)
        val arr = o.getJSONArray("regions")
        val kept = JSONArray()
        for (i in 0 until arr.length()) arr.getJSONObject(i).let { if (it.optString("cpu") !in ids) kept.put(it) }
        return o.put("regions", kept).toString()
    }

    private fun ids(a: JSONArray) = (0 until a.length()).map { a.getJSONObject(it).optString("cpu") }

    @Test fun keepsDroppedRegionsUntilTheyReturn() {
        val dropped = Held.next(JSONObject(sample), 1000, null, JSONObject(without("odeska-oblast")))
        assertEquals(listOf("odeska-oblast"), ids(dropped))
        assertEquals(1000, dropped.getJSONObject(0).getLong("held_at"))

        // Still missing on later fetches, however long: keeps the time it was last seen.
        val held = JSONObject().put("regions", dropped)
        val again = Held.next(JSONObject(without("odeska-oblast")), 9_000_000_000, held, JSONObject(without("odeska-oblast")))
        assertEquals(listOf("odeska-oblast"), ids(again))
        assertEquals(1000, again.getJSONObject(0).getLong("held_at"))

        assertEquals(0, Held.next(JSONObject(without("odeska-oblast")), 5000, held, JSONObject(sample)).length())
    }

    @Test fun storeShowsHeldRegionWithItsOwnTime() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val feed = File(ctx.filesDir, "feed.json")
        feed.writeText(sample)
        Held.update(ctx, sample, 1234, without("odeska-oblast", "kyiv"))
        feed.writeText(without("odeska-oblast", "kyiv"))
        val prefs = Prefs(ctx)
        prefs.fetchedAt = 5678

        val loaded = Store.load(ctx)!!
        assertNotNull(loaded.region("odeska-oblast"))
        assertTrue(loaded.region("odeska-oblast")!!.groups.isNotEmpty())
        assertNotNull(loaded.region("kyiv"))
        assertEquals(1234, prefs.fetchedAt("odeska-oblast"))
        assertEquals(5678, prefs.fetchedAt("lvivska-oblast"))
        assertTrue(prefs.isStale("odeska-oblast"))

        Held.update(ctx, without("odeska-oblast", "kyiv"), 5678, sample)
        feed.writeText(sample)
        assertFalse(File(ctx.filesDir, "held.json").exists())
        assertNull(Held.heldAt(ctx, "odeska-oblast"))
        assertEquals(5678, prefs.fetchedAt("odeska-oblast"))
        prefs.fetchedAt = System.currentTimeMillis()
        assertFalse(prefs.isStale("odeska-oblast"))
    }
}
