package app.svitlograf

import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.descendants
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "uk-w411dp-h891dp-xhdpi")
class AppearanceTest {
    private val ctx get() = RuntimeEnvironment.getApplication()

    @Test fun independentStylesAndBackgrounds() {
        assertEquals(Look(false, false), Look.load(ctx))
        for (glass in listOf(false, true)) {
            for (live in listOf(true, false)) {
                val draft = Look(glass, live)
                assertTrue(draft.save(ctx))
                assertEquals(draft, Look.load(ctx))
            }
        }
    }

    @Test fun previousGlassInstallationRetainsItsScene() {
        ctx.getSharedPreferences(Prefs.NAME, 0).edit()
            .putBoolean(Glass.KEY, true).putString("debug_scene", "UNKNOWN").apply()
        assertEquals(Look(true, true), Look.load(ctx))
    }

    @Test fun previewDoesNotSaveUntilApply() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        val before = Look.load(ctx)
        val ctl = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
        val a = ctl.get()
        fun tap(label: Int) {
            val all = a.findViewById<ViewGroup>(android.R.id.content).descendants
            all.filterIsInstance<TextView>().first { it.text.toString() == a.getString(label) }.performClick()
        }
        tap(R.string.glass_title)
        tap(R.string.look_live)
        assertEquals(before, Look.load(ctx))
        tap(R.string.glass_apply)
        assertEquals(Look(true, true), Look.load(ctx))
        ctl.pause().stop().destroy()
    }
}
