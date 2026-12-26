package app.svitlograf

import android.app.NotificationManager
import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReleaseRegressionTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val home = Place(1, "Home", "kyiv", "1.1")

    @Test fun shiftedAndSplitIntervals() {
        val day = DaySlots(LocalDate.now(), BooleanArray(48) { it in 10..13 || it == 47 })
        val old = DaySlots(day.date, BooleanArray(48) { it in 8..11 || it in 14..17 })
        assertEquals(Diff.Delta("06:00–07:00, 23:30–24:00", "04:00–05:00, 07:00–09:00", 90),
            Diff.delta(old.signature, day))
        assertNull(Diff.delta("bad", day))
        assertNull(Diff.delta(null, day))
        assertEquals(-150, Diff.delta("0".repeat(48), day)!!.minutes)
    }

    @Test fun reminderWindow() {
        assertNull(Alarms.reminderMinutes(-1, 15))
        assertNull(Alarms.reminderMinutes(0, 15))
        assertNull(Alarms.reminderMinutes(900001, 15))
        assertEquals(15L, Alarms.reminderMinutes(900000, 15))
        assertEquals(1L, Alarms.reminderMinutes(60000, 15))
    }

    @Test fun oneBuildingCannotSpeakForTheGroup() {
        val building = home.copy(address = Dtek.Address("kem", null, "Example", "1", consented = true))
        Dtek.save(ctx, 1, Dtek.House("Аварія", null, null, emptyList()), null)
        val office = home.copy(id = 2, name = "Work")
        val group = Schedules.followed(listOf(building, office)).single()
        assertEquals(listOf(office), group.matching(ctx, Power.ON)!!.places)
        assertNull(Schedules.followed(listOf(building)).single().matching(ctx, Power.ON))
        assertEquals(listOf(office), group.matching(ctx, Power.OFF)!!.places)
    }

    @Test fun freshFactSuppressesContradictoryReminder() {
        val p = home.copy(channel = "sample")
        val group = Schedules.followed(listOf(p)).single()
        for (age in listOf(0L, Facts.OVERRIDE_MS + 1)) {
            val state = Svitlobot.State("sample", "", System.currentTimeMillis() - age, false, LocalDateTime.now(KYIV).minusHours(1), null, null, emptyList(), null)
            ctx.getSharedPreferences(Prefs.NAME, 0).edit().putString("sb_sample", state.toJson()).commit()
            assertEquals(age == 0L, group.matching(ctx, Power.ON) == null)
        }
    }

    @Test fun emergencyAndOldSchedulesStopTimers() {
        val prefs = Prefs(ctx)
        val now = LocalDateTime.of(2026, 12, 20, 10, 0)
        val day = DaySlots(now.toLocalDate(), BooleanArray(48) { it >= 24 })
        for (emergency in listOf(true, false)) {
            prefs.fetchedAt = System.currentTimeMillis() - if (emergency) 0 else STALE_MS + 1
            val region = RegionData("kyiv", "Київ", "Kyiv", emergency, mapOf("1.1" to listOf(day)))
            val snap = prefs.displaySnapshot(region, "1.1", now)
            assertNull(snap.nextChange)
            assertEquals(Power.UNKNOWN, snap.power)
            assertSame(day, snap.today)
            val rv = V2Widgets.build(ctx, V2Widgets.Kind.STATUS, home, 320, 180, now, prefs, Feed(listOf(region)), 1)
            val view = rv.apply(ctx, FrameLayout(ctx))
            assertEquals(View.GONE, view.findViewById<View>(R.id.countdown).visibility)
            assertEquals(ctx.getString(if (emergency) R.string.warn_emergency else R.string.warn_old),
                view.findViewById<TextView>(R.id.next).text.toString())
        }
    }

    @Test fun changeAlertContainsOnlyChangedSlots() {
        shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val date = LocalDate.now(KYIV)
        val day = DaySlots(date, BooleanArray(48) { it in 10..15 })
        val old = DaySlots(date, BooleanArray(48) { it in 8..13 })
        val region = RegionData("kyiv", "Київ", "Kyiv", false, mapOf("1.1" to listOf(day)))
        Notifier.scheduleChanged(ctx, Schedules.followed(listOf(home)).single(), region,
            listOf(Change.DayChanged(date)), false, mapOf(date to old.signature))
        val notification = shadowOf(ctx.getSystemService(NotificationManager::class.java)).allNotifications.single()
        val body = notification.extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT).toString()
        assertTrue(body, "04:00–05:00" in body && "07:00–08:00" in body)
        assertFalse(body, "05:00–08:00" in body)
    }

    @Test fun testUsesReminderChannel() {
        shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(Notifier.test(ctx))
        val nm = ctx.getSystemService(NotificationManager::class.java)
        assertEquals(Notifier.CH_REMIND, shadowOf(nm).getNotification(-1).channelId)
    }

    @Test fun reportsOmitExceptionMessagesAndOldThreadNames() {
        val frame = "\tat app.svitlograf.App.onCreate(App.kt:10)"
        val raw = "[CRASH/Private] bad\njava.lang.Exception: https://t.me/private\nExample Street 7\n$frame"
        assertEquals(frame, AppLog.safeLog(raw))
    }

    @Test fun officialSitesCoverTheFeed() {
        val regions = Parser.parse(javaClass.getResource("/sample.json")!!.readText()).regions
        for (id in regions.map { it.id } + Volyn.ID) assertTrue(id, operatorSite(id)?.startsWith("https://") == true)
    }
}
