package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiagnosticsTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun boundedExpiryAndUnknownFields() {
        val now = 1800000000000L
        fun row(at: Long) = "$at 1 CACHE OK 2 0 0 0 0"
        val raw = listOf(row(now - Diagnostics.KEEP_MS), row(now + 1), row(now),
            row(now).replace("CACHE", "PRIVATE"), row(now) + " token", "https://t.me/private").joinToString("\n")
        assertEquals(listOf(row(now)), Diagnostics.retained(raw, now))
        val burst = (1..150).joinToString("\n") { row(now - it) }
        assertEquals(128, Diagnostics.retained(burst, now).size)
        assertEquals(row(now - 150), Diagnostics.retained(burst, now).last())
    }

    @Test fun aRefreshIsTraceableWithoutPrivateDetails() {
        val secret = "https://t.me/private?street=Example"
        Store.fetch(ctx, 420) { _, _ -> throw SocketTimeoutException(secret) }
        Store.fetch(ctx, 421) { _, _ -> Net.Reply(200, """{"date_today":"${LocalDate.now(KYIV)}","regions":[{}]}""", secret) }
        val output = AppLog.buildReport(ctx)
        assertTrue(output, output.contains("#420 NETWORK TIMEOUT"))
        assertTrue(output, output.contains("#421 NETWORK OK"))
        assertTrue(output, output.contains("#421 PARSER INVALID_REGION"))
        assertFalse(output, output.contains("private"))
        assertFalse(output, output.contains("Example"))
        assertFalse(output, output.contains("https://"))
    }

    @Test fun sharingUsesReviewedContentOnly() {
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        val report = ProblemReport.compose(3, "widget failed", null)
        assertEquals("Svitlograf / widget\n\nwidget failed", report)
        Diagnostics.event(ctx, Diagnostics.Stage.WORKER, Diagnostics.Code.FAILED)
        AppLog.share(activity, report)
        val chooser = org.robolectric.Shadows.shadowOf(activity).nextStartedActivity
        val payload = chooser.getParcelableExtra(android.content.Intent.EXTRA_INTENT, android.content.Intent::class.java)!!
        assertEquals(report, payload.getStringExtra(android.content.Intent.EXTRA_TEXT))
    }

    @Test fun previewDoesNotStartAChooserOrDismissACrash() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        ctx.getSharedPreferences(Prefs.NAME, 0).edit().putBoolean(OnboardingActivity.DONE, true)
            .putBoolean("log_has_crash", true).apply()
        val controller = org.robolectric.Robolectric.buildActivity(HomeActivity::class.java).setup().visible()
        val home = controller.get()
        home.findViewById<android.view.View>(R.id.nav_settings).performClick()
        home.findViewById<android.view.View>(R.id.set_log).performClick()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        assertTrue(dialog.isShowing)
        assertEquals(home.getString(R.string.diag_preview), dialog.getButton(-1).text.toString())
        dialog.cancel()
        assertTrue(AppLog.hasCrash(home))
        controller.pause().stop().destroy()
    }

    @Test fun frameSummaryOnlyContainsCounts() {
        Diagnostics.event(ctx, Diagnostics.Stage.PERFORMANCE, Diagnostics.Code.OK, value = 37, frames = 400, slow = 2, dropped = 3)
        assertTrue(Diagnostics.report(ctx).contains("cpuMs=37 frames=400 slow=2 droppedSamples=3"))
        assertTrue(ProblemReport.compose(4, "a".repeat(2000), "metrics").endsWith("a".repeat(1000) + "\n\nmetrics"))
    }
}
