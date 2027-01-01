package app.svitlograf

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.descendants
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SvitlobotHistoryTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val name = "sample_channel"
    private val now = LocalDateTime.now(KYIV).withSecond(0).withNano(0)
    private val stamp = DateTimeFormatter.ofPattern("HH:mm", java.util.Locale.US)
    private val prefs get() = Prefs(ctx)
    private fun place() = prefs.places.first().copy(region = "kyiv", group = "4.1", channel = name)
        .also { prefs.updatePlace(it) }

    private fun event(id: Int, at: LocalDateTime, on: Boolean, channel: String = name): String =
        """<div data-post="$channel/$id"><div class="tgme_widget_message_text">${at.format(stamp)} Світло ${if (on) "з’явилося" else "зникло"}</div><time datetime="${at.atZone(KYIV).toOffsetDateTime()}"></time></div>"""

    private fun check(p: Place, html: String) = Svitlobot.check(ctx, name, p, fetchPage = { html })

    @Test fun completePulseBetweenPollsSurvivesRestartEvenWhenOffMatchesPlan() {
        val p = place()
        val t = now.minusDays(1).toLocalDate()
        val off = event(40, t.atTime(18, 7), false)
        val on = event(41, t.atTime(19, 3), true)
        val back = event(42, t.atTime(19, 8), false)
        val first = check(p, off)
        val saved = check(p, back + on + off + on)
        assertEquals(listOf(40, 41, 42), saved.history.map { it.postId })
        assertFalse(Svitlobot.shouldNotify(first, saved, System.currentTimeMillis()))
        assertFalse(Facts.resolve(Power.OFF, saved, System.currentTimeMillis()).offSchedule)
        Svitlobot.forgetCached(name)
        val loaded = requireNotNull(Svitlobot.state(ctx, name))
        assertEquals(saved, loaded)
        val rows = ChannelHistory.entries(loaded, t.atTime(19, 10))
        assertEquals(ChannelHistory.Entry(true, t.atTime(19, 3), t.atTime(19, 8)), rows[1])
        assertEquals(saved.history, check(p, back + on).history)
    }

    @Test fun proportionalForOneFiveAndThirtyMinutesInOneOrMultipleReads() {
        val p = place()
        val day = now.minusDays(1).toLocalDate()
        for ((i, minutes) in listOf(1, 5, 30).withIndex()) {
            val start = day.atTime(10 + i, 2)
            val end = start.plusMinutes(minutes.toLong())
            val a = event(2 * i + 1, start, true)
            val b = event(2 * i + 2, end, false)
            if (i == 1) check(p, a)
            val saved = check(p, if (i == 1) b else a + b)
            val bands = ChannelHistory.bands(saved, end, System.currentTimeMillis())
            val band = bands.last { !it.off }
            assertEquals(V2.nowHours(start), band.from, 0.00001f)
            assertEquals(minutes.toFloat(), (band.to - band.from) * 60, 0.001f)
        }
    }

    @Test fun durationCanCorroborateTwoKnownEventsAcrossSkippedIdsButNeverInventTheStart() {
        val p = place()
        val t = now.minusDays(1).toLocalDate().atTime(12, 0)
        val a = event(21, t, true)
        val b = event(23, t.plusMinutes(5), false).replace("зникло", "зникло<br>🕓 Воно було 5хв")
        val lone = check(p, b)
        assertEquals(1, lone.history.size)
        assertNull(ChannelHistory.entries(lone, t.plusMinutes(5)).single().end)
        val state = check(p, a + b)
        val restored = requireNotNull(Svitlobot.State.fromJson(state.toJson()))
        assertTrue(restored.history.last().closes(restored.history.first()))
        assertFalse(restored.history.last().copy(postId = 22, previousMinutes = 7).closes(restored.history.first()))
        val realFormat = Svitlobot.parseChannel("svitlobot_DesantniyBylv",
            javaClass.getResource("/svitlobot_channel.html")!!.readText())
        assertEquals(120, realFormat.events[1].previousMinutes)
        assertTrue(realFormat.events[1].closes(realFormat.events.first()))
        assertEquals(208, realFormat.events.last().previousMinutes)
        assertFalse(realFormat.events.last().closes(realFormat.events[2]))
    }

    @Test fun gapsRepeatsBadTimesAndForeignPostsDoNotCreateIntervals() {
        val p = place()
        val day = now.minusDays(1).toLocalDate()
        fun post(id: Int, minute: Int, on: Boolean) = event(id, day.atTime(13, minute), on)
        val saved = check(p, post(1, 0, true) + post(3, 4, false) + post(4, 6, false) +
            post(2, 2, false).replace("13:02 Світло", "25:71 Світло") +
            event(6, day.atTime(13, 8), true, "foreign_channel"))
        assertEquals(listOf(1, 3, 4), saved.history.map { it.postId })
        assertTrue(ChannelHistory.entries(saved, day.atTime(14, 0)).all { it.end == null })
        for (bad in listOf(post(4, 8, true), post(5, 5, true), post(5, 6, true), event(5, now.plusHours(1), true))) {
            val failed = check(p, bad)
            assertNotNull(failed.error)
            assertEquals(saved.history, failed.history)
            assertEquals(saved.since, failed.since)
        }
    }

    @Test fun brokenLatestSwitchCannotReconfirmAnOlderReport() {
        val p = place()
        val day = now.minusDays(1).toLocalDate()
        val a = event(1, day.atTime(12, 0), true)
        val b = event(2, day.atTime(12, 5), false)
        val c = event(3, day.atTime(12, 9), true)
        val saved = check(p, a + b)
        val error = check(p, c.replace("12:09 Світло", "25:71 Світло") + b + a)
        assertEquals("invalid_event", error.error)
        assertEquals(saved.checkedAt, error.checkedAt)
        assertEquals(saved.history, error.history)
        assertNull(Facts.fresh(error, System.currentTimeMillis()))
        assertEquals(listOf(1, 2, 3), check(p, c + b).history.map { it.postId })
    }

    @Test fun failedAndExpiredReadsKeepClosedIntervalsWithoutExtendingTheCurrentOne() {
        val p = place()
        val display = now.minusDays(1).toLocalDate().atTime(14, 0)
        val saved = check(p, event(1, display.minusMinutes(10), true) + event(2, display.minusMinutes(5), false))
        val failed = Svitlobot.check(ctx, name, p, fetchPage = { error("offline") })
        for ((state, time) in listOf(failed to saved.checkedAt, saved to saved.checkedAt + Facts.OVERRIDE_MS)) {
            assertNull(Facts.fresh(state, time))
            assertEquals(saved.history, state.history)
            val bands = ChannelHistory.bands(state, display, time)
            assertTrue(bands.first().to > bands.first().from)
            assertEquals(bands.last().from, bands.last().to, 0f)
        }
        val schedule = event(3, now, false).replace("${now.format(stamp)} Світло зникло",
            "Розклад: на сьогодні, 01.01.2027")
        val restored = check(p, schedule)
        assertEquals(saved.history, restored.history)
        assertEquals(false, Facts.fresh(restored, restored.checkedAt))
    }

    @Test fun kyivMidnightClipsTheTrackButRetainsBothActualTimes() {
        val midnight = now.toLocalDate().atStartOfDay()
        val a = Svitlobot.Event(true, midnight.minusMinutes(2), 1)
        val b = Svitlobot.Event(false, midnight.plusMinutes(3), 2)
        val checked = midnight.plusMinutes(6).atZone(KYIV).toInstant().toEpochMilli()
        val state = Svitlobot.State(name, "", checked, false, b.at, null, null, emptyList(), null, history = listOf(a, b))
        val display = midnight.plusMinutes(12)
        val bands = ChannelHistory.bands(state, display, checked + 6 * 60_000)
        assertEquals(DayScheduleView.Fact(0f, 3 / 60f, false), bands.first())
        assertEquals(6 / 60f, bands.last().to, .0001f)
        val row = ChannelHistory.entries(state, display).first()
        assertEquals(5 * 60_000L, kyivMillisBetween(row.at, row.end!!))
    }

    @Test fun olderCacheAndMalformedHistoryKeepTheCurrentStateWithoutCreatingPastIntervals() {
        val p = place()
        val saved = check(p, event(1, now.minusDays(3), true))
        assertTrue(saved.history.isEmpty())
        val json = org.json.JSONObject(saved.toJson())
        json.remove("events")
        assertEquals(saved, Svitlobot.State.fromJson(json.toString()))
        json.put("events", org.json.JSONArray("[[3]]"))
        assertEquals(saved, Svitlobot.State.fromJson(json.toString()))
        val delayed = saved.copy(attemptedAt = saved.attemptedAt - 1, error = "offline")
        assertSame(saved, Svitlobot.merge(saved, delayed))
    }

    @Test fun historyIsBoundedAndClearedOnlyWithLastReference() {
        val p = place()
        val second = prefs.addPlace().copy(channel = name)
        prefs.updatePlace(second)
        val end = now.minusDays(1).toLocalDate().atTime(14, 0)
        val saved = check(p, (1..90).joinToString("") { event(it, end.minusMinutes(91L - it), it % 2 == 0) })
        assertEquals(64, saved.history.size)
        assertEquals(90, saved.history.last().postId)
        prefs.updatePlace(p.copy(channel = "other_channel"))
        assertNull(Svitlobot.state(ctx, "other_channel"))
        assertEquals(saved, Svitlobot.state(ctx, name))
        prefs.deletePlace(second.id)
        Svitlobot.record(ctx, saved)
        assertNull(Svitlobot.state(ctx, name))
    }

    @Test @Config(qualifiers = "uk-w320dp-h568dp-xhdpi")
    fun launcherToHistoryWorksWithAndWithoutPlan() {
        RuntimeEnvironment.setFontScale(1.45f)
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        val p = place()
        val today = now.toLocalDate()
        val slots = (0..47).joinToString(",") { """"${formatHm(it / 2, it % 2 * 30)}":0""" }
        val file = File(ctx.filesDir, "feed.json")
        file.writeText("""{"date_today":"$today","regions":[{"cpu":"kyiv","schedule":{"4.1":{"$today":{$slots}}}}]}""")
        prefs.fetchedAt = System.currentTimeMillis()
        ctx.getSharedPreferences(Prefs.NAME, 0).edit().putBoolean(OnboardingActivity.DONE, true).commit()
        val end = now.minusMinutes(1)
        check(p, event(1, end.minusMinutes(5), true) + event(2, end, false))
        val launcher = Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_MAIN)).setup()
        val intent = shadowOf(launcher.get()).nextStartedActivity
        assertEquals(HomeActivity::class.java.name, intent.component?.className)
        val c = Robolectric.buildActivity(HomeActivity::class.java, intent).setup()
        try {
            val home = c.get()
            val hero = home.findViewById<TextView>(R.id.hero_since)
            assertTrue(hero.text.contains(end.format(stamp)))
            assertFalse(home.findViewById<View>(R.id.hero_fact).isShown)
            assertTrue(hero.text.contains(home.getString(R.string.sb_checked, kyivStamp(Svitlobot.state(ctx, name)!!.checkedAt))))
            home.findViewById<View>(R.id.nav_schedule).performClick()
            val button = home.findViewById<TextView>(R.id.sch_history)
            val graph = home.findViewById<DayScheduleView>(R.id.sch_view)
            ShadowLooper.idleMainLooper()
            assertTrue(button.isShown)
            assertTrue(graph.isShown)
            assertEquals(1, graph.blocks.size)
            assertTrue(graph.blocks.single().off)
            if (end.toLocalDate() == today && end.toLocalTime() != java.time.LocalTime.MIDNIGHT) {
                assertTrue(graph.facts.any { !it.off })
                button.performClick()
                val dialog = ShadowDialog.getLatestDialog()
                val texts = (dialog.window!!.decorView as ViewGroup).descendants.filterIsInstance<TextView>().map { it.text.toString() }.toList()
                assertTrue(texts.toString(), texts.any { it.contains(end.format(stamp)) && it.contains(Widget.duration(home, 300000)) })
                dialog.dismiss()
            }
            home.findViewById<View>(R.id.sch_tomorrow).performClick()
            assertFalse(button.isShown)
            assertTrue(graph.facts.isEmpty())
            file.delete()
            home.findViewById<View>(R.id.sch_today).performClick()
            assertTrue(button.isShown)
            assertFalse(graph.isShown)
            prefs.updatePlace(p.copy(channel = null))
            ShadowLooper.idleMainLooper()
            assertFalse(button.isShown)
        } finally {
            c.pause().stop().destroy()
            launcher.destroy()
        }
    }
}
