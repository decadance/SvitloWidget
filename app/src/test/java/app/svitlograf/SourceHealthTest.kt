package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SourceHealthTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun keepsLastOutcomePerSource() {
        SourceHealth.record(ctx, "feed", false, "all", "HTTP 503")
        val sp = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        val failed = JSONObject(sp.getString("health_feed", null)!!)
        assertFalse(failed.getBoolean("ok"))
        assertEquals("all", failed.getString("via"))
        assertEquals("HTTP 503", failed.getString("error"))

        SourceHealth.record(ctx, "feed", true, "raw.githubusercontent.com")
        val ok = JSONObject(sp.getString("health_feed", null)!!)
        assertTrue(ok.getBoolean("ok"))
        assertEquals("raw.githubusercontent.com", ok.getString("via"))
        assertFalse(ok.has("error"))
        assertNotNull(ok.getLong("at").takeIf { it > 0 })
        assertNull(sp.getString("health_other", null))
    }
}
