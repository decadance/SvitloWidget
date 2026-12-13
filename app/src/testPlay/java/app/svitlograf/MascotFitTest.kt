package app.svitlograf

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The mascot in the Зараз card never covers its texts or buttons (bug in 2.0.0: an address without SvitloBot,
 * power off with no change until the end of the schedule, and Ліхтарик with his candle reached over
 * «Нагадаю за 30 хв» and the share button; 2.0.2 leaves only «Поділитися»). Every power state, with and without SvitloBot, both characters,
 * every item, uk/en, 360 and 412 dp, font 1.0 and 1.3.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MascotFitTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val sp get() = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
    private val problems = mutableListOf<String>()
    private var checked = 0

    /** Schedule for today (and tomorrow, unless [tomorrow] is false), relative to the current half-hour. */
    private enum class Sched(val tomorrow: Boolean) {
        /** Off now, on in two hours. */
        OFF_COUNTDOWN(true),
        /** On now, off in two hours. */
        ON_COUNTDOWN(true),
        /** Off for the rest of the day and tomorrow isn't published: «До кінця доби · завтра ще невідомо», no countdown. */
        OFF_TO_END(false),
        /** On for the rest of the day, tomorrow not published. */
        ON_TO_END(false),
    }

    /** null: no SvitloBot on the address. */
    private data class Case(val sched: Sched, val fact: Boolean?)

    private val cases = Sched.entries.flatMap { s -> listOf(Case(s, null), Case(s, true), Case(s, false)) }

    @Before fun setup() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        sp.edit().putBoolean(OnboardingActivity.DONE, true).commit()
    }

    private fun feed(s: Sched) {
        val now = LocalDateTime.now(KYIV)
        val today = now.toLocalDate()
        val slot = now.hour * 2 + now.minute / 30
        val change = minOf(slot + 4, 48)
        fun day(on: (Int) -> Boolean) = JSONObject().apply {
            for (i in 0 until 48) put("%02d:%02d".format(i / 2, i % 2 * 30), if (on(i)) 1 else 2)
        }
        val todaySlots = when (s) {
            Sched.OFF_COUNTDOWN -> day { it >= change || it < slot }
            Sched.ON_COUNTDOWN -> day { it < change }
            Sched.OFF_TO_END -> day { it < slot }
            Sched.ON_TO_END -> day { true }
        }
        val days = JSONObject().put(today.toString(), todaySlots)
        val tomorrow: LocalDate = today.plusDays(1)
        if (s.tomorrow) days.put(tomorrow.toString(), day { it % 12 < 8 })
        val region = JSONObject().put("cpu", "odeska-oblast").put("name_ua", "Одеська область").put("name_ru", "Одесская область")
            .put("name_en", "Odesa Oblast").put("emergency", false).put("schedule", JSONObject().put("4.1", days))
        val root = JSONObject().put("date_today", today.toString()).put("date_tomorrow", tomorrow.toString())
            .put("regions", org.json.JSONArray().put(region))
        File(ctx.filesDir, "feed.json").writeText(root.toString())
        Prefs(ctx).fetchedAt = System.currentTimeMillis() - 60_000
    }

    private fun place(fact: Boolean?) {
        val p = Prefs(ctx)
        p.updatePlace(p.places.first().copy(name = "Пацани", region = "odeska-oblast", group = "4.1", channel = if (fact == null) null else "ch"))
        if (fact == null) sp.edit().remove("sb_ch").commit()
        else sp.edit().putString("sb_ch", Svitlobot.State("ch", "Ch", System.currentTimeMillis() - 120_000, fact,
            LocalDateTime.now(KYIV).minusMinutes(40), null, null, emptyList(), null).toJson()).commit()
    }

    private fun idle() = repeat(3) { ShadowLooper.idleMainLooper() }

    private fun rectIn(frame: FrameLayout, v: View): Rect? {
        if (!v.isShown || v.width == 0 || v.height == 0) return null
        val r = Rect(0, 0, v.width, v.height)
        frame.offsetDescendantRectToMyCoords(v, r)
        return r
    }

    /** Opens Зараз for the current prefs and checks the mascot's box against every text and button of the card. */
    private fun check(tag: String, mustShow: Boolean = false, more: (HomeActivity, (String) -> Unit) -> Unit = { _, _ -> }) {
        val c = Robolectric.buildActivity(HomeActivity::class.java).setup().visible()
        idle()
        val a = c.get()
        fun measure(t: String) {
            val frame = a.findViewById<FrameLayout>(R.id.hero_frame)
            val box = rectIn(frame, a.findViewById(R.id.hero_mascot))
            checked++
            if (box == null) {
                if (mustShow) problems += "$t: mascot hidden"
                return
            }
            val others = listOf(R.id.hero_status, R.id.hero_since, R.id.hero_next, R.id.hero_countdown, R.id.hero_fact,
                R.id.hero_wave, R.id.hero_actions, R.id.hero_share)
            for (id in others) {
                val r = rectIn(frame, a.findViewById(id)) ?: continue
                if (Rect.intersects(box, r)) problems += "$t: mascot $box covers ${ctx.resources.getResourceEntryName(id)} $r"
            }
            if (box.bottom > frame.height || box.top < 0) problems += "$t: mascot $box outside the card (h ${frame.height})"
        }
        measure(tag)
        more(a) { t -> idle(); measure("$tag $t") }
        c.pause().stop().destroy()
    }

    private fun report() {
        println("MascotFit: $checked layouts, ${problems.size} problems")
        assertTrue("${problems.size} problems:\n" + problems.take(12).joinToString("\n"), problems.isEmpty())
    }

    /** Every schedule × SvitloBot case at 360 and 412 dp, font 1.0 and 1.3. */
    private fun sweep(lang: String, character: String, framing: String? = null) {
        sp.edit().putString("mascot_character", character).apply { if (framing != null) putString("iskra_hero_framing", framing) }.commit()
        for ((w, font) in listOf(360 to 1f, 360 to 1.3f, 412 to 1f, 412 to 1.3f)) {
            RuntimeEnvironment.setQualifiers("$lang-w${w}dp-h800dp-xxhdpi")
            RuntimeEnvironment.setFontScale(font)
            for (k in cases) {
                feed(k.sched); place(k.fact)
                // The reported case must keep its mascot, not just hide him.
                check("[$lang $character${framing?.let { " $it" } ?: ""} ${w}dp ×$font ${k.sched} fact=${k.fact}]",
                    mustShow = w == 412 && font == 1f && k.sched == Sched.OFF_TO_END && k.fact == null)
            }
        }
        RuntimeEnvironment.setFontScale(1f)
    }

    /** The reported case: «Пацани», no SvitloBot, off with no change until the end of the schedule. */
    @Test fun reportedCase() {
        for (w in listOf(360, 412)) {
            RuntimeEnvironment.setQualifiers("uk-w${w}dp-h800dp-xxhdpi")
            feed(Sched.OFF_TO_END); place(null)
            check("[reported ${w}dp]", mustShow = w == 412)
        }
        report()
    }

    /** No change before midnight and tomorrow not published: the card says so, for both states and languages. */
    @Test fun noChangeWording() {
        for ((lang, want) in listOf("uk" to "До кінця доби · завтра ще невідомо", "en" to "Until midnight · tomorrow unknown")) {
            RuntimeEnvironment.setQualifiers("$lang-w412dp-h800dp-xxhdpi")
            for (s in listOf(Sched.OFF_TO_END, Sched.ON_TO_END)) {
                feed(s); place(null)
                val c = Robolectric.buildActivity(HomeActivity::class.java).setup().visible()
                idle()
                val next = c.get().findViewById<android.widget.TextView>(R.id.hero_next).text.toString()
                if (next != want) problems += "[$lang $s] «$next», want «$want»"
                c.pause().stop().destroy()
            }
        }
        report()
    }

    @Test fun lanternUk() { sweep("uk", "LANTERN"); report() }

    /**
     * English at 360 dp ×1.3 leaves him no room. In 2.0.0 that hung the card in an endless relayout (the stored
     * 1 px size never equalled the negative one), so this test never finished on the old code.
     */
    @Test fun lanternEn() { sweep("en", "LANTERN"); report() }

    @Test fun iskraUk() { sweep("uk", "ISKRA", "WAIST"); sweep("uk", "ISKRA", "FULL"); report() }

    @Test fun iskraEn() { sweep("en", "ISKRA", "WAIST"); sweep("en", "ISKRA", "FULL"); report() }

    /**
     * Every wardrobe item, worn alone, on the narrow screen with a large font in the reported state, with and without
     * SvitloBot. The item goes straight onto the view: his box must not move with what he wears.
     */
    @Test fun everyItem() {
        RuntimeEnvironment.setQualifiers("uk-w360dp-h800dp-xxhdpi")
        RuntimeEnvironment.setFontScale(1.3f)
        for (fact in listOf(null, true)) {
            feed(Sched.OFF_TO_END); place(fact)
            sp.edit().putString("mascot_character", "LANTERN").commit()
            check("[lantern fact=$fact]") { a, measure ->
                val m = a.findViewById<MascotView>(R.id.hero_mascot)
                for (item in MascotView.Item.entries) { m.wear = setOf(item); m.requestLayout(); measure("$item") }
            }
            sp.edit().putString("mascot_character", "ISKRA").commit()
            for (framing in listOf("WAIST", "FULL")) {
                sp.edit().putString("iskra_hero_framing", framing).commit()
                check("[iskra $framing fact=$fact]") { a, measure ->
                    val m = a.findViewById<MascotView>(R.id.hero_mascot)
                    for (item in IskraItem.entries) { m.iskraWear = setOf(item); m.requestLayout(); measure("$item") }
                }
            }
        }
        RuntimeEnvironment.setFontScale(1f)
        report()
    }
}
