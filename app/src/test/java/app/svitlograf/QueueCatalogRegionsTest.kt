package app.svitlograf

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.LocalDateTime

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [32])
class QueueCatalogRegionsTest(private val id: String, csv: String) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun inventory(): List<Array<String>> =
            QueueCatalogRegionsTest::class.java.getResource("/queue-ids.tsv")!!.readText()
                .lineSequence().filter { it.isNotBlank() }.map { it.split('\t').toTypedArray() }.toList()
    }

    private val expected = csv.split(',')
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val now = LocalDateTime.now(KYIV)
    private val place get() = Prefs(ctx).places.first()
    private val other = when (id) {
        "kyiv" -> "kiivska-oblast"
        "dnipro-cek" -> "dnipropetrovska-oblast"
        "dnipro-dnem", "dnipropetrovska-oblast" -> "dnipro-cek"
        else -> "kyiv"
    }

    @Before fun coldStart() {
        RuntimeEnvironment.setQualifiers("uk-w411dp-h891dp-xxhdpi")
        ctx.getSharedPreferences(Prefs.NAME, 0).edit().clear().commit()
        listOf("feed", "volyn", "backup", "held").forEach { File(ctx.filesDir, "$it.json").delete() }
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx, Configuration.Builder().build())
        assertNull(Store.load(ctx))
        assertFalse(place.configured)
    }

    private fun select(region: MaterialAutoCompleteTextView) {
        val names = listOf("uk", "en").map { QueueCatalog.name(null, id, it) }
        if (id == "dnipro-cek") {
            assertEquals(listOf("Дніпропетровська область (ЦЕК)", "Dnipropetrovsk Region (CEK)"), names)
            assertEquals("6.2", expected.last())
        }
        val pos = (0 until region.adapter.count).single { region.adapter.getItem(it).toString() in names }
        region.onItemClickListener!!.onItemClick(null, null, pos, pos.toLong())
        assertEquals(id, place.region)
    }

    private fun chips(view: ChipGroup, checked: String? = null): List<Chip> {
        assertEquals(View.VISIBLE, view.visibility)
        val all = (0 until view.childCount).map { view.getChildAt(it) as Chip }
        assertEquals(expected, all.map { it.text.toString() })
        assertEquals(listOfNotNull(checked), all.filter { it.isChecked }.map { it.text.toString() })
        return all
    }

    private fun unavailable(group: String) {
        val feed = Store.load(ctx)
        assertEquals(id, place.region)
        assertEquals(group, place.group)
        assertTrue(place.configured)
        val raw = ctx.getSharedPreferences(Prefs.NAME, 0).getString("places", null)!!
        assertEquals(place, Place.listFromJson(raw).single())
        assertEquals(R.string.group_catalog_hint, QueueCatalog.hint(feed, place))
        val snap = Prefs(ctx).displaySnapshot(feed?.region(id), group, now)
        assertEquals(Power.UNKNOWN, snap.power)
        assertNull(snap.today)
        assertNull(snap.nextChange)
    }

    // Artificial slots, never bundled with the app. An unrelated region must not supply status.
    private fun publish(region: String, group: String) {
        val date = now.toLocalDate().toString()
        val slots = JSONObject().apply { for (i in 0 until SLOTS) put(SLOT_HM[i], 2) }
        val row = JSONObject().put("cpu", region).put("schedule", JSONObject().put(group, JSONObject().put(date, slots)))
        val body = JSONObject().put("date_today", date).put("regions", JSONArray().put(row)).toString()
        assertTrue(Store.fetch(ctx) { _, _ -> Net.Reply(200, body, "fixture") } is Store.Result.Updated)
    }

    private fun editor() = Robolectric.buildActivity(MainActivity::class.java,
        Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_PLACE))
        .create().start().also { it.get().refresh() }

    @Test fun coldEditorAndTvCanSelectWithoutRegionData() {
        val c = editor()
        try {
            val screen = c.get()
            select(screen.findViewById(R.id.region))
            val options = chips(screen.findViewById(R.id.groups))
            if (id == "dnipro-cek") {
                options.single { it.text.toString() == "6.2" }.performClick()
                unavailable("6.2")
                screen.refresh()
                chips(screen.findViewById(R.id.groups), "6.2")
            }
            chips(screen.findViewById(R.id.groups), if (id == "dnipro-cek") "6.2" else null).first().performClick()
            unavailable(expected.first())
        } finally {
            c.stop().destroy()
        }
        val tv = Robolectric.buildActivity(app.svitlograf.tv.TvSettingsActivity::class.java).create().start()
        try {
            val pane = tv.get().findViewById<View>(R.id.tv_pane)
            fun pick(target: String) {
                pane.findViewWithTag<ChipGroup>("region").getChildAt(0).performClick()
                val chip = pane.findViewWithTag<Chip>("region:" + target)
                if (target == "dnipro-cek") assertTrue(chip.text.toString() in listOf(
                    "Дніпропетровська область (ЦЕК)", "Dnipropetrovsk Region (CEK)"))
                chip.performClick()
                assertEquals(target, place.region)
                assertNull(place.group)
            }
            chips(pane.findViewWithTag("groups"), expected.first())
            pick(other)
            pane.findViewWithTag<ChipGroup>("groups").getChildAt(0).performClick()
            pick(id)
            chips(pane.findViewWithTag("groups")).last().performClick()
            unavailable(expected.last())
        } finally {
            tv.stop().destroy()
        }
    }

    @Test fun offlineOnboardingAndEditorSurviveRestartAndRecovery() {
        assertEquals(expected, QueueCatalog.groups(null, id))
        assertTrue(Store.fetch(ctx) { _, _ -> throw UnknownHostException("offline") } is Store.Result.Failed)
        val intro = Robolectric.buildActivity(OnboardingActivity::class.java).create().start()
        val first = expected.last()
        try {
            val screen = intro.get()
            screen.findViewById<View>(R.id.onb_next).performClick()
            select(screen.findViewById(R.id.onb_region))
            chips(screen.findViewById(R.id.onb_groups)).last().performClick()
            unavailable(first)
            assertEquals(screen.getString(R.string.group_catalog_hint), screen.findViewById<TextView>(R.id.onb_group_hint).text.toString())
        } finally {
            intro.stop().destroy()
        }
        val edit = editor()
        val second = expected.first()
        try {
            val screen = edit.get()
            fun verify() {
                screen.refresh()
                chips(screen.findViewById(R.id.groups), first)
                unavailable(first)
            }
            verify()
            for (body in listOf("", "{broken", """{"regions":[]}""")) {
                assertTrue(Store.fetch(ctx) { _, _ -> Net.Reply(200, body, null) } is Store.Result.Failed)
                verify()
            }
            assertTrue(Store.fetch(ctx) { _, _ -> throw SocketTimeoutException("offline") } is Store.Result.Failed)
            verify()
            select(screen.findViewById(R.id.region))
            chips(screen.findViewById(R.id.groups), first).first().performClick()
            unavailable(second)
        } finally {
            edit.stop().destroy()
        }
        publish(other, second)
        assertNull(Store.load(ctx)!!.region(id))
        val reopened = editor()
        try {
            val screen = reopened.get()
            chips(screen.findViewById(R.id.groups), second)
            unavailable(second)
            val manual = place.copy(channel = "fixture")
            val hint = Svitlobot.State("fixture", "Test", 100L, null, null, other, "1.1", emptyList(), null)
            assertEquals(manual, QueueCatalog.applyHint(manual, hint))
            val pending = manual.copy(group = null)
            assertEquals(pending, QueueCatalog.applyHint(pending, hint))
            assertEquals(manual, QueueCatalog.applyHint(manual, hint.copy(region = id, group = first)))
            publish(id, first)
            screen.refresh()
            chips(screen.findViewById(R.id.groups), second)
            unavailable(second)
            publish(id, second)
            screen.refresh()
            chips(screen.findViewById(R.id.groups), second)
            assertEquals(second, place.group)
            val feed = Store.load(ctx)!!
            assertEquals(R.string.group_hint, QueueCatalog.hint(feed, place))
            assertEquals(Power.OFF, Prefs(ctx).displaySnapshot(feed.region(id), second, now).power)
        } finally {
            reopened.stop().destroy()
        }
    }
}
