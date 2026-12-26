package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.materialswitch.MaterialSwitch
import androidx.core.view.descendants
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportPayloadTest {
    private val id = "1234567890abcdef".repeat(2)
    private val text = "Svitlograf / widget\n\nНа екрані віджет"

    @Test fun reviewedTextAndGateAreAtomic() {
        val writes = JSONObject(ReportPayload.commit("guest123", id, "proto", 3, text)).getJSONArray("writes")
        assertEquals(2, writes.length())
        val report = writes.getJSONObject(0)
        assertFalse(report.toString().contains("guest123"))
        assertFalse(report.getJSONObject("currentDocument").getBoolean("exists"))
        val fields = report.getJSONObject("update").getJSONObject("fields")
        assertEquals("widget", fields.getJSONObject("category").getString("stringValue"))
        assertEquals(text, fields.getJSONObject("body").getString("stringValue"))
        assertEquals(4, fields.length())
        val gate = writes.getJSONObject(1).getJSONObject("update")
        assertTrue(gate.getString("name").endsWith("/reportLimits/guest123"))
        assertEquals(id, gate.getJSONObject("fields").getJSONObject("id").getString("stringValue"))
    }

    @Test fun neverTreatsPartialOrRejectedResponsesAsDelivery() {
        val ok = """{"commitTime":"2026-12-25T09:00:00Z","writeResults":[{},{}]}"""
        assertTrue(ReportPayload.confirmed(200, ok))
        assertFalse(ReportPayload.confirmed(403, ok))
        assertFalse(ReportPayload.confirmed(200, """{"writeResults":[{}]}"""))
        assertFalse(ReportPayload.confirmed(200, ""))
        assertThrows(IllegalArgumentException::class.java) { ReportPayload.commit("bad/id", id, "proto", 1, text) }
        assertThrows(IllegalArgumentException::class.java) { ReportPayload.commit("guest", id, "proto", 1, "x".repeat(50001)) }
    }

    @Test fun startupWithNoConsentDoesNotCreateFirebaseOrAHomeTrace() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        CloudReports.resumeMonitoring(ctx)
        assertNull(CloudReports.beginHomeDraw(ctx))
        assertFalse(CloudReports.enabled(ctx))
        if (CloudReports.available) assertTrue(noApp(ctx))
    }

    @Test fun noMonitoringByDefaultAndClosingConsentKeepsItOff() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(CloudReports.enabled(ctx))
        if (!CloudReports.available) return
        assertTrue(noApp(ctx))
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        ctx.getSharedPreferences(Prefs.NAME, 0).edit().putBoolean(OnboardingActivity.DONE, true).apply()
        val controller = org.robolectric.Robolectric.buildActivity(HomeActivity::class.java).setup().visible()
        val home = controller.get()
        ProblemReport.open(home) {}
        val form = ShadowDialog.getLatestDialog()
        val toggle = (form.window!!.decorView as android.view.ViewGroup).descendants.filterIsInstance<MaterialSwitch>().single()
        assertFalse(toggle.isChecked)
        toggle.performClick()
        assertNotSame(form, ShadowDialog.getLatestDialog())
        ShadowDialog.getLatestDialog().cancel()
        assertFalse(toggle.isChecked)
        assertFalse(CloudReports.enabled(ctx))
        assertTrue(noApp(ctx))
        form.dismiss()
        controller.pause().stop().destroy()
    }

    private fun noApp(ctx: Context): Boolean {
        val firebase = Class.forName("com.google.firebase.FirebaseApp")
        return (firebase.getMethod("getApps", Context::class.java).invoke(null, ctx) as List<*>).isEmpty()
    }
}
