package app.svitlograf

import android.view.View
import android.widget.*
import android.content.*
import android.os.Looper
import androidx.appcompat.app.AlertDialog
import androidx.core.view.descendants
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "uk-w320dp-h640dp")
class ReportFlowTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private fun home(): org.robolectric.android.controller.ActivityController<HomeActivity> {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        ctx.getSharedPreferences(Prefs.NAME, 0).edit().putBoolean(OnboardingActivity.DONE, true).apply()
        return Robolectric.buildActivity(HomeActivity::class.java).setup().visible()
    }
    private fun latest() = ShadowDialog.getLatestDialog() as AlertDialog
    @Test fun removalOpensOnlyAManualEmailDraft() {
        val ctl = home()
        val host = ctl.get()
        ProblemReport.open(host) {}
        val form = latest()
        val views = (form.window!!.decorView as android.view.ViewGroup).descendants
        views.filterIsInstance<EditText>().first().setText("PRIVATE TEST NOTE")
        views.filterIsInstance<Button>().first { it.text == host.getString(R.string.report_removal) }.performClick()
        val info = latest()
        assertNotSame(form, info)
        assertNull(shadowOf(host).nextStartedActivity)
        info.getButton(-1).performClick()
        val draft = shadowOf(host).nextStartedActivity
        assertEquals(Intent.ACTION_SENDTO, draft.action)
        assertEquals("mailto:viodance@gmail.com", draft.dataString)
        assertEquals(setOf(Intent.EXTRA_SUBJECT, Intent.EXTRA_TEXT), draft.extras!!.keySet())
        assertEquals(host.getString(R.string.report_subject), draft.getStringExtra(Intent.EXTRA_SUBJECT))
        assertEquals(host.getString(R.string.report_request), draft.getStringExtra(Intent.EXTRA_TEXT))
        assertNull(draft.clipData)
        info.dismiss()
        form.dismiss()
        ctl.pause().stop().destroy()
    }

    @Test fun formWithoutAttachment() {
        val controller = home()
        val host = controller.get()
        ProblemReport.open(host) {}
        val form = latest()
        val views = (form.window!!.decorView as android.view.ViewGroup).descendants
        val note = views.filterIsInstance<EditText>().first()
        val include = views.filterIsInstance<CheckBox>().first()
        include.isChecked = false
        form.getButton(-1).performClick()
        assertNotNull(note.error)
        note.setText("Widget test")
        form.getButton(-1).performClick()
        for (i in 0..100) {
            shadowOf(Looper.getMainLooper()).idle()
            if (latest() !== form) break
            Thread.sleep(10)
        }
        val review = latest()
        assertNotSame(form, review)
        val text = (review.window!!.decorView as android.view.ViewGroup).descendants.filterIsInstance<TextView>()
            .map { it.text.toString() }.first { "Widget test" in it }
        assertFalse(text.contains("Device:"))
        review.getButton(-2).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Widget test", note.text.toString())
        form.dismiss()
        controller.pause().stop().destroy()
    }

    @Test fun stopsOnPause() {
        val controller = home()
        val host = controller.get()
        FrameSample(host).start()
        assertNotNull(host.diagnosticSample)
        controller.pause()
        assertNull(host.diagnosticSample)
        assertTrue(Diagnostics.report(ctx).contains("PERFORMANCE"))
        controller.stop().destroy()
    }
}
