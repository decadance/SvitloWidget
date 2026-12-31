package app.svitlograf

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.net.SocketTimeoutException
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class QueueCatalogTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val id = QueueCatalog.ODESA
    private val now = LocalDateTime.now(KYIV)
    private val expected = listOf("1.1", "1.2", "2.1", "2.2", "3.1", "3.2", "4.1", "4.2", "5.1", "5.2", "6.1", "6.2")
    private val sample get() = javaClass.getResource("/sample.json")!!.readText()
    private val current get() = sample.replace("2026-11-04", now.toLocalDate().toString())
        .replace("2026-11-05", now.toLocalDate().plusDays(1).toString())

    @Before fun setup() {
        ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().clear().commit()
        File(ctx.filesDir, "feed.json").delete()
        RuntimeEnvironment.setQualifiers("uk-w411dp-h891dp-xxhdpi")
        // WorkManager test mode: do not release network constraints, no real source/addresses.
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx, Configuration.Builder().build())
    }

    private fun chips(group: ChipGroup) = (0 until group.childCount).map { group.getChildAt(it) as Chip }
    private fun selectOdesa(view: MaterialAutoCompleteTextView) {
        val index = (0 until view.adapter.count).first { view.adapter.getItem(it).toString() in listOf("Одеська область", "Odesa Region") }
        view.onItemClickListener!!.onItemClick(null, null, index, index.toLong())
    }
    private fun assertQueues(group: ChipGroup) = assertEquals(expected, chips(group).map { it.text.toString() })
    private fun saveGroup(group: ChipGroup, value: String) {
        chips(group).first { it.text.toString() == value }.performClick()
        assertEquals(value, Prefs(ctx).places.first().group)
    }

    @Test fun officialCatalogIsIndependentAndOtherRegionsKeepTheirOwnGroups() {
        val feed = Parser.parse(sample)
        assertEquals(expected, feed.region(id)!!.sortedGroups)
        assertEquals(expected, QueueCatalog.groups(null, id))
        val empty = RegionData(id, "Одеська область", "Odesa Region", false, emptyMap())
        assertEquals(expected, QueueCatalog.groups(Feed(listOf(empty)), id))
        assertTrue(empty.groups.isEmpty())
        val partial = RegionData(id, empty.nameUk, empty.nameEn, false, mapOf("2.2" to emptyList()))
        assertEquals(expected, QueueCatalog.groups(Feed(listOf(partial)), id))
        for (r in feed.regions) assertTrue(QueueCatalog.groups(feed, r.id).containsAll(r.sortedGroups))
        val expectedRegions = Backup.SOURCES.map { it.id }.toSet() + Volyn.ID + "chernivetska-oblast"
        assertEquals(expectedRegions, QueueCatalog.regions(null).map { it.id }.toSet())
        val inventory = javaClass.getResource("/queue-ids.tsv")!!.readText().lines().filter { it.isNotBlank() }
        assertEquals(expectedRegions.sorted(), inventory.map { it.substringBefore('\t') })
        assertEquals(60, QueueCatalog.groups(null, "kyiv", "60.1").size)
        assertFalse("1.2" in QueueCatalog.groups(null, "dnipro-dnem"))
        assertTrue("1.2" in QueueCatalog.groups(feed, "dnipro-dnem")) // historical source numbering
    }

    @Test fun newAndUnconfirmedIdsStaySeparateFromVerifiedGroups() {
        val p = Place(1, "", "unknown", "8.7")
        assertEquals(listOf("8.7"), QueueCatalog.groups(null, p.region, p.group))
        assertEquals(R.string.group_unconfirmed, QueueCatalog.hint(null, p))
        assertTrue(QueueCatalog.groups(null, p.region).isEmpty())
        val extra = RegionData("unknown", "Тест", "Test", false, mapOf("9" to emptyList()))
        val feed = Feed(listOf(extra))
        assertEquals(listOf("8.7", "9"), QueueCatalog.groups(feed, p.region, p.group))
        assertEquals("Test", QueueCatalog.name(feed, p.region, "en"))
        assertEquals(1, QueueCatalog.regions(feed, p.region).count { it.id == p.region })
        assertTrue("8.7" !in QueueCatalog.groups(feed, id))
        assertEquals(R.string.group_unconfirmed, QueueCatalog.hint(null, p.copy(region = id)))
    }

    @Test fun firstRunOnboardingCanChooseAndPersistWithoutFeed() {
        assertNull(Store.load(ctx))
        val c = Robolectric.buildActivity(OnboardingActivity::class.java).create(Bundle().apply { putInt("page", 1) }).start()
        val a = c.get()
        selectOdesa(a.findViewById(R.id.onb_region))
        val g = a.findViewById<ChipGroup>(R.id.onb_groups)
        assertQueues(g)
        saveGroup(g, "6.2")
        assertEquals(id, Prefs(ctx).places.first().region)
        assertTrue(Prefs(ctx).places.first().configured)
        c.stop().destroy()
    }

    @Test fun addressEditorColdCacheAndRefreshKeepManualGroup() {
        val intent = Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_PLACE)
        val c = Robolectric.buildActivity(MainActivity::class.java, intent).create().start()
        val a = c.get()
        // MainActivity normally populates the adapter in onResume. Do that refresh without the GitHub update-check thread.
        a.refresh()
        selectOdesa(a.findViewById(R.id.region))
        assertQueues(a.findViewById(R.id.groups))
        saveGroup(a.findViewById(R.id.groups), "3.1")
        assertEquals(id, Prefs(ctx).places.first().region)
        assertEquals(Power.UNKNOWN, Prefs(ctx).displaySnapshot(null, "3.1", now).power)
        assertNull(Prefs(ctx).displaySnapshot(null, "3.1", now).nextChange)
        a.refresh()
        assertTrue(chips(a.findViewById(R.id.groups)).first { it.text.toString() == "3.1" }.isChecked)
        // Reproduce the exact reported shape: region present, no queue keys in the cached schedule.
        val incomplete = org.json.JSONObject(current)
        val rows = incomplete.getJSONArray("regions")
        for (i in 0 until rows.length()) {
            val r = rows.getJSONObject(i)
            if (r.getString("cpu") == id) r.put("schedule", org.json.JSONObject())
        }
        File(ctx.filesDir, "feed.json").writeText(incomplete.toString())
        assertTrue(Store.load(ctx)!!.region(id)!!.groups.isEmpty())
        a.refresh()
        assertQueues(a.findViewById(R.id.groups))
        assertTrue(chips(a.findViewById(R.id.groups)).first { it.text.toString() == "3.1" }.isChecked)
        assertEquals(Power.UNKNOWN, Prefs(ctx).displaySnapshot(Store.load(ctx)?.region(id), "3.1", now).power)
        assertTrue(Store.fetch(ctx, get = { _, _ -> Net.Reply(200, current, "new") }) is Store.Result.Updated)
        a.refresh()
        assertQueues(a.findViewById(R.id.groups))
        assertTrue(chips(a.findViewById(R.id.groups)).first { it.text.toString() == "3.1" }.isChecked)
        assertNotEquals(Power.UNKNOWN, Prefs(ctx).displaySnapshot(Store.load(ctx)?.region(id), "3.1", now).power)
        c.stop().destroy()
    }

    @Test fun failuresStaleAndRecoveryNeverInventScheduleOrLoseSelection() {
        val p = Prefs(ctx).places.first().copy(region = id, group = "4.2")
        Prefs(ctx).updatePlace(p)
        for (body in listOf("", "{broken", """{"regions":[]}""")) {
            assertTrue(Store.fetch(ctx, get = { _, _ -> Net.Reply(200, body, null) }) is Store.Result.Failed)
            assertEquals(expected, QueueCatalog.groups(Store.load(ctx), id))
            assertNull(Store.load(ctx))
        }
        assertTrue(Store.fetch(ctx, get = { _, _ -> throw SocketTimeoutException("fixture") }) is Store.Result.Failed)
        File(ctx.filesDir, "feed.json").writeText("{broken")
        assertNull(Store.load(ctx))
        assertEquals(expected, QueueCatalog.groups(Store.load(ctx), id))
        File(ctx.filesDir, "feed.json").delete()
        assertTrue(Store.fetch(ctx, get = { _, _ -> Net.Reply(200, current, "fresh") }) is Store.Result.Updated)
        val fresh = Store.load(ctx)!!.region(id)!!
        assertTrue(fresh.days("4.2").isNotEmpty())
        assertTrue(Store.fetch(ctx, get = { _, _ -> Net.Reply(200, sample.replace("2026-11-04", now.toLocalDate().minusDays(3).toString()).replace("2026-11-05", now.toLocalDate().minusDays(2).toString()), "old") }) is Store.Result.Failed)
        assertEquals("4.2", Prefs(ctx).places.first().group)
        assertEquals(expected, QueueCatalog.groups(Store.load(ctx), id))
        assertEquals(fresh.days("4.2").first().signature, Store.load(ctx)!!.region(id)!!.days("4.2").first().signature)
    }

    @Test fun oldCacheDoesNotCreateCurrentStatusOrCountdown() {
        val p = Prefs(ctx).places.first().copy(region = id, group = "2.2")
        Prefs(ctx).updatePlace(p)
        val old = sample.replace("2026-11-04", now.toLocalDate().minusDays(3).toString())
            .replace("2026-11-05", now.toLocalDate().minusDays(2).toString())
        File(ctx.filesDir, "feed.json").writeText(old)
        val feed = Store.load(ctx)!!
        assertEquals(expected, QueueCatalog.groups(feed, id))
        val snap = Prefs(ctx).displaySnapshot(feed.region(id), p.group, now)
        assertEquals(Power.UNKNOWN, snap.power)
        assertNull(snap.nextChange)
        assertTrue(QueueCatalog.missingSchedule(feed, p, now.toLocalDate()))
    }

    @Test fun savedGroupWithNoScheduleRendersUnknownNotSetup() {
        val prefs = Prefs(ctx)
        val p = prefs.places.first().copy(region = id, group = "2.2")
        prefs.updatePlace(p)
        val ui = ctx.localized()
        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 400)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 420)
        }
        val classic = Widget.build(ui, p, opts, now, null, SystemClock.elapsedRealtime(), style = { -1 }).apply(ui, FrameLayout(ui))
        val v2 = V2Widgets.build(ui, V2Widgets.Kind.STATUS, p, 330, 210, now, prefs, null, 1).apply(ui, FrameLayout(ui))
        for (root in listOf(classic, v2)) {
            assertEquals(ui.getString(R.string.power_unknown), root.findViewById<TextView>(R.id.status).text.toString())
            assertNotEquals(View.VISIBLE, root.findViewById<View>(R.id.countdown)?.visibility)
        }
    }

    @Test fun channelHintsNeverOverwriteRegionOrManualQueue() {
        val p = Place(1, "", id, null, channel = "fixture_channel")
        val foreign = Svitlobot.Match("vinnytska-oblast", "1.1")
        val own = Svitlobot.Match(id, "2.2")
        assertNull(Svitlobot.pick(listOf(foreign), p))
        assertEquals(own, Svitlobot.pick(listOf(foreign, own), p))
        fun state(region: String, group: String) = Svitlobot.State("fixture_channel", "Fixture", 100L, null, null, region, group, listOf("$region|$group"), null)
        assertEquals(p, QueueCatalog.applyHint(p, state(foreign.region, foreign.group)))
        assertEquals("2.2", QueueCatalog.applyHint(p, state(id, "2.2")).group)
        val manual = p.copy(group = "6.1")
        assertEquals(manual, QueueCatalog.applyHint(manual, state(id, "2.2")))
    }

    @Test fun legacySelectionMigratesWithoutFeed() {
        ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().putString("region", id).putString("group", "5.2").commit()
        val p = Prefs(ctx).places.first()
        assertEquals(id, p.region)
        assertEquals("5.2", p.group)
        assertTrue("5.2" in QueueCatalog.groups(null, p.region, p.group))
    }
}
