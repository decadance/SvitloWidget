package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StabilityTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val sp get() = ctx.getSharedPreferences(Prefs.NAME, 0)
    private val today = LocalDate.now(KYIV)
    private val sample get() = javaClass.getResource("/sample.json")!!.readText()

    @Test fun dateAfterMetadataIsReadFromDiskAnd304DoesNotRenewYesterday() {
        val day = today.minusDays(1)
        val body = sample.replace("2026-11-04", day.toString())
            .replaceFirst("{", """{"pad":"${"x".repeat(450)}","nested":{"date_today":"$today"},""")
        File(ctx.filesDir, "feed.json").writeText(body)
        val prefs = Prefs(ctx)
        prefs.recordFetch("previous", 123L)
        assertTrue(Store.mainFrozen(ctx))
        assertEquals(day, Store.feedDay(body))
        assertTrue(Store.fetch(ctx) { _, tag ->
            assertEquals("previous", tag)
            Net.Reply(304, "", tag)
        } is Store.Result.Unchanged)
        assertEquals(123L, prefs.fetchedAt)
        assertFalse(JSONObject(sp.getString("health_feed", null)!!).getBoolean("ok"))
        assertTrue(prefs.isStale("kyiv", "1.1"))
    }

    @Test fun invalidRegionsCannotReplaceTheLastGoodFeed() {
        val day = """{"date_today":"$today","regions":["""
        val ok = """{"cpu":"kyiv","emergency":true}"""
        val valid = "$day$ok]}"
        assertTrue(Store.fetch(ctx) { _, _ -> Net.Reply(200, valid, "good") } is Store.Result.Updated)
        for (bad in listOf("{}", """{"cpu":"x"}""", """{"cpu":" ","emergency":true}""", "$ok,$ok")) {
            assertTrue(Store.fetch(ctx) { _, _ -> Net.Reply(200, "$day$bad]}", "bad") } is Store.Result.Failed)
            assertEquals("good", Prefs(ctx).etag)
            assertEquals(valid, File(ctx.filesDir, "feed.json").readText())
        }
        assertTrue(Store.load(ctx)!!.region("kyiv")!!.emergency)
    }

    @Test fun sharedStateSurvivesUntilTheLastReferenceAndLateResponsesAreIgnored() {
        val prefs = Prefs(ctx)
        val a = prefs.places.first().copy(region = "kyiv", group = "1.1", channel = "sample",
            address = Dtek.Address("kem", null, "Example", "1", true))
        prefs.updatePlace(a)
        val b = prefs.addPlace().copy(region = a.region, group = a.group, channel = a.channel)
        prefs.updatePlace(b)
        val state = Svitlobot.State("sample", "", System.currentTimeMillis(), true, LocalDateTime.now(KYIV).minusHours(1),
            null, null, emptyList(), null)
        Svitlobot.record(ctx, state)
        prefs.setLastReminded(a.scheduleKey!!, 42L)
        Dtek.save(ctx, a.id, Dtek.House("test", null, null, emptyList()), null)
        assertNotNull(Dtek.state(ctx, a.id))
        val result = Dtek.check(ctx, a) { _, _, _, _, _ ->
            prefs.deletePlace(a.id)
            error("late")
        }
        assertNull(result)
        assertNull(Dtek.state(ctx, a.id))
        assertFalse(sp.contains("dtek_${a.id}"))
        assertNotNull(Svitlobot.state(ctx, a.channel))
        assertEquals(42L, prefs.lastReminded(a.scheduleKey!!))
        prefs.addPlace()
        prefs.deletePlace(b.id)
        Svitlobot.record(ctx, state)
        assertNull(Svitlobot.state(ctx, a.channel))
        assertFalse(sp.contains("sb_sample"))
        assertEquals(0L, prefs.lastReminded(a.scheduleKey!!))
    }

    @Test fun upgradeSweepsOnlyOrphanedRecords() {
        val prefs = Prefs(ctx)
        val first = prefs.places.first()
        prefs.updatePlace(first.copy(channel = "active"))
        sp.edit().remove("place_cleanup_1").putString("sb_old", "x").putString("sb_active", "x")
            .putString("dtek_120", "unused").putString("dtek_s_kem", "shared")
            .putLong("reminded_unused", 123L).apply()
        prefs.removeOrphans()
        assertFalse(sp.contains("sb_old"))
        assertFalse(sp.contains("dtek_120"))
        assertFalse(sp.contains("reminded_unused"))
        assertTrue(sp.contains("sb_active"))
        assertTrue(sp.contains("dtek_s_kem"))
    }

    @Test fun diagnosticsUseOnlyAllowlistedFieldsAndChooserIsNotDelivery() {
        sp.edit().putBoolean("log_has_crash", true).apply()
        SourceHealth.record(ctx, "feed", false, "private.test", "street-name")
        SourceHealth.record(ctx, "private-id", false, "secret")
        val report = AppLog.buildReport(ctx)
        assertTrue(report.contains("feed failed"))
        assertFalse(report.contains("private"))
        assertFalse(report.contains("street-name"))
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        AppLog.share(activity)
        assertTrue(AppLog.hasCrash(ctx))
        AppLog.clearCrashFlag(ctx)
        assertFalse(AppLog.hasCrash(ctx))
    }
}
