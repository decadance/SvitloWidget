package app.svitlograf

import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class SvitlobotContinuityTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val name = "test_channel"
    private val now = LocalDateTime.now(KYIV).withSecond(0).withNano(0)
    private val oldEvent = now.minusDays(3)
    private val fmt = DateTimeFormatter.ofPattern("HH:mm")

    private fun place(): Place = Prefs(ctx).places.first().copy(
        region = "odeska-oblast", group = "2.1", channel = name, notifyOn = true, notifyOff = true,
    ).also { Prefs(ctx).updatePlace(it) }

    private fun post(id: Int, at: LocalDateTime, text: String): String =
        """<div data-post="$name/$id"><div class="tgme_widget_message_text">$text</div><time datetime="${at.atZone(KYIV).toOffsetDateTime()}"></time></div>"""

    private fun event(id: Int, at: LocalDateTime, on: Boolean): String = post(id, at,
        "${at.format(fmt)} Світло ${if (on) "з'явилося" else "зникло"}")

    private fun schedule(): String = post(2, now,
        "Розклад: на сьогодні, ${now.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}:<br>Відключень не заплановано")

    private fun check(p: Place, html: String) = Svitlobot.check(ctx, name, p, fetchPage = { html })

    @Test fun oldOnAndOffRemainCurrentThroughCheckAndScheduleOnlyPage() {
        val p = place()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        for (on in listOf(true, false)) {
            ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().remove("sb_$name").commit()
            Svitlobot.forgetCached(name)
            val first = check(p, event(1, oldEvent, on))
            assertEquals(oldEvent, first.since)
            assertEquals(on, Facts.fresh(first, System.currentTimeMillis()))
            val repeated = check(p, event(1, oldEvent, on))
            assertEquals(oldEvent, repeated.since)
            assertEquals(on, Facts.fresh(repeated, System.currentTimeMillis()))
            val staleAt = System.currentTimeMillis() - Facts.OVERRIDE_MS - 1
            val stale = repeated.copy(checkedAt = staleAt, attemptedAt = staleAt)
            ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit()
                .putString("sb_$name", stale.toJson()).commit()
            assertNull(Facts.fresh(Svitlobot.state(ctx, name), System.currentTimeMillis()))
            val scheduleOnly = check(p, schedule())
            assertEquals(oldEvent, scheduleOnly.since)
            assertEquals(on, Facts.fresh(scheduleOnly, System.currentTimeMillis()))
            assertTrue(scheduleOnly.checkedAt >= first.checkedAt)
            assertTrue(nm.activeNotifications.isEmpty())
        }
    }

    @Test fun validScheduleWithoutAnyKnownEventDoesNotInventAState() {
        val p = place()
        val result = check(p, schedule())
        assertNull(result.on)
        assertNull(result.since)
        assertNull(result.error)
        assertTrue(result.checkedAt > 0)
        assertNull(Facts.fresh(result, System.currentTimeMillis()))
    }

    @Test fun invalidPageAndNetworkErrorKeepLastEventButDoNotConfirmIt() {
        val p = place()
        val first = check(p, event(1, oldEvent, true))
        for (html in listOf("", "<html>Channel is private</html>", post(2, now, "Unknown content"))) {
            val failed = check(p, html)
            assertEquals(first.checkedAt, failed.checkedAt)
            assertEquals(oldEvent, failed.since)
            assertEquals(true, failed.on)
            assertNotNull(failed.error)
            assertNull(Facts.fresh(failed, System.currentTimeMillis()))
        }
        val failed = Svitlobot.check(ctx, name, p, fetchPage = { error("offline") })
        assertEquals(first.checkedAt, failed.checkedAt)
        assertEquals(true, Facts.resolve(Power.UNKNOWN, failed, System.currentTimeMillis()).lastKnown)
        val restored = check(p, schedule())
        assertNull(restored.error)
        assertEquals(true, Facts.fresh(restored, System.currentTimeMillis()))
    }

    @Test fun transitionNotifiesOnceAndDoesNotRewind() {
        val p = place()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val first = check(p, event(1, oldEvent, true))
        val recent = now.minusMinutes(2)
        val changed = check(p, event(3, recent, false))
        assertEquals(false, changed.on)
        assertEquals(recent, changed.since)
        assertTrue(Svitlobot.shouldNotify(first, changed, System.currentTimeMillis()))
        assertEquals(1, nm.activeNotifications.size)
        nm.cancelAll()
        check(p, event(3, recent, false))
        check(p, schedule())
        assertTrue(nm.activeNotifications.isEmpty())
        val oldPage = check(p, event(1, oldEvent, true))
        assertEquals(false, oldPage.on)
        assertEquals(recent, oldPage.since)
        assertNull(Facts.fresh(oldPage, System.currentTimeMillis()))
        assertTrue(nm.activeNotifications.isEmpty())
    }

    @Test fun classicWidgetUsesOldEventAndDisplaysLastKnownWarningOnFailedCheck() {
        val p = place()
        val region = Parser.parse(javaClass.getResource("/sample.json")!!.readText()).region(p.region)!!
        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 400)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 420)
        }
        val ui = ctx.localized()
        fun widget() = Widget.build(ui, p, opts, LocalDateTime.now(KYIV), region, SystemClock.elapsedRealtime(), style = { -1 })
            .apply(ui, FrameLayout(ui))
        check(p, event(1, oldEvent, true))
        assertEquals(ui.getString(R.string.power_on), widget().findViewById<TextView>(R.id.status).text.toString())
        check(p, "")
        assertEquals(ui.getString(R.string.fact_last_on), widget().findViewById<TextView>(R.id.fact).text.toString())
    }
}
