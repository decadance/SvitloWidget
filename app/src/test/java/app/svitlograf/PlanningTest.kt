package app.svitlograf

import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlanningTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val now = LocalDateTime.of(2026, 12, 20, 22, 30)
    private val day = DaySlots(now.toLocalDate(), BooleanArray(48) { it < 44 })
    private val next = DaySlots(day.date.plusDays(1), BooleanArray(48) { it in 3..12 })

    @Test fun joinsOnlyPublishedAdjacentSlots() {
        assertNull(PowerWindow.find(listOf(day), now, 120))
        assertEquals(PowerWindow(now, next.date.atTime(1, 30)), PowerWindow.find(listOf(day, next), now, 180))
        assertEquals(next.date.atTime(6, 30), PowerWindow.find(listOf(day, next), now.plusSeconds(1), 180)?.start)
        assertNull(PowerWindow.find(listOf(day), now.plusNanos(1), 90))
    }

    @Test fun springForwardIsNotAnExtraHour() {
        val start = LocalDateTime.of(2026, 3, 29, 2, 0)
        val slots = DaySlots(start.toLocalDate(), BooleanArray(48) { it >= 10 })
        assertNull(PowerWindow.find(listOf(slots), start, 180))
        assertNotNull(PowerWindow.find(listOf(slots), start, 120))
    }

    @Test fun quietHoursWrapWithIndependentExceptions() {
        val q = Quiet(true, 1380, 420, Quiet.EMERGENCY or Quiet.FACT)
        assertTrue(q.blocks(Quiet.REMIND, LocalTime.of(23, 0)))
        assertTrue(q.blocks(Quiet.CHANGES, LocalTime.of(6, 59)))
        assertFalse(q.blocks(Quiet.REMIND, LocalTime.of(7, 0)))
        assertFalse(q.blocks(Quiet.FACT, LocalTime.MIDNIGHT))
        assertFalse(q.blocks(Quiet.EMERGENCY, LocalTime.MIDNIGHT))
        assertFalse(q.copy(enabled = false).blocks(Quiet.CHANGES, LocalTime.MIDNIGHT))
        assertTrue(q.copy(start = 420).blocks(Quiet.CHANGES, LocalTime.NOON))
        assertTrue(q.copy(start = 360).blocks(Quiet.CHANGES, LocalTime.of(6, 10)))
    }

    @Test fun perPlaceFactsSkipFirstDuplicateOldAndQuietEvents() {
        org.robolectric.Shadows.shadowOf(org.robolectric.RuntimeEnvironment.getApplication())
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val prefs = Prefs(ctx)
        val p = prefs.places.first().copy(channel = "sample", notifyOn = true)
        prefs.updatePlace(p)
        assertEquals(p, prefs.place(p.id))
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val at = LocalDateTime.now(KYIV).withNano(0).withSecond(0)
        fun event(on: Boolean, age: Long) {
            Svitlobot.record(ctx, Svitlobot.State("sample", "", System.currentTimeMillis(),
                on, at.minusMinutes(age), null, null, emptyList(), null))
        }
        event(true, 120)
        event(false, 110)
        event(true, 80)
        event(false, 20)
        assertEquals(0, nm.activeNotifications.size)
        event(true, 10)
        assertEquals(Notifier.CH_FACT, nm.activeNotifications.single().notification.channelId)
        nm.cancelAll()
        event(false, 12)
        event(true, 10)
        assertEquals(0, nm.activeNotifications.size)
        prefs.updatePlace(p.copy(notifyOff = true))
        ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("quiet", true).putInt("quiet_start", 420).apply()
        event(false, 5)
        assertEquals(0, nm.activeNotifications.size)
        assertEquals(false, Svitlobot.state(ctx, "sample")?.on)
        assertTrue(Notifier.test(ctx))
    }

    @Test fun dialogsAndPrivateCardProvider() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().putBoolean(OnboardingActivity.DONE, true).apply()
        val activity = org.robolectric.Robolectric.buildActivity(HomeActivity::class.java).setup().visible()
        val home = activity.get()
        assertEquals(home.getString(R.string.talk_setup), home.mascotLine())
        home.findViewById<android.view.View>(R.id.nav_settings).performClick()
        home.findViewById<android.view.View>(R.id.set_quiet).performClick()
        fun dialog() = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        PowerWindow.show(home, listOf(day, next), now, null)
        assertTrue(dialog().isShowing)
        dialog().dismiss()
        val provider = ctx.packageManager.resolveContentProvider(ctx.packageName + ".cards", 0)!!
        assertFalse(provider.exported)
        assertTrue(provider.grantUriPermissions)
        assertEquals(CardProvider::class.java.name, provider.name)
        activity.pause().stop().destroy()
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun cardHandlesManyIntervalsAndWarnings() {
        val busy = DaySlots(day.date, BooleanArray(48) { it % 2 == 0 })
        val card = ScheduleCard.render(ctx, "Одеська область · 1.1", listOf(busy, next),
            ctx.getString(R.string.warn_old), null)
        assertEquals(1080, card.width)
        val out = File("build/renders/share-card.png")
        out.parentFile!!.mkdirs()
        out.outputStream().use { assertTrue(card.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
