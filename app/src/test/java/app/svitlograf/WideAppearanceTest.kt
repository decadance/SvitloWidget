package app.svitlograf

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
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
@Config(sdk = [34], qualifiers = "uk-w360dp-h800dp-mdpi")
class WideAppearanceTest {
    private val ctx get() = RuntimeEnvironment.getApplication()

    @Test fun glassRoundTrip() = resize(true)
    @Test fun materialRoundTrip() = resize(false)

    private fun resize(glass: Boolean) {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        ctx.getSharedPreferences(Prefs.NAME, 0).edit().putBoolean(OnboardingActivity.DONE, true).commit()
        val look = Look(glass, true)
        assertTrue(look.save(ctx))
        var ctl = Robolectric.buildActivity(HomeActivity::class.java).setup().visible()
        ctl.get().findViewById<View>(R.id.nav_settings).performClick()
        for (width in listOf(599, 600, 720, 839, 840, 1280, 360)) {
            val state = Bundle()
            ctl.pause().saveInstanceState(state).stop().destroy()
            val size = if (width > 800) "h720dp-land" else "h850dp-port"
            RuntimeEnvironment.setQualifiers("uk-w${width}dp-$size-mdpi")
            ctl = Robolectric.buildActivity(HomeActivity::class.java).setup(state).visible()
            val home = ctl.get()
            val tabs = home.findViewById<LinearLayout>(R.id.nav_tabs)
            assertEquals(if (width < 600) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL, tabs.orientation)
            assertEquals(View.VISIBLE, home.findViewById<View>(R.id.page_settings).visibility)
            assertEquals(look, Look.load(home))
            val pane = home.findViewById<ViewGroup>(R.id.pages)
            val scene = pane.getChildAt(0) as MeadowView
            assertEquals(look.live, scene.isShown)
            assertTrue(scene.width > 0 && scene.height > 0)
            assertEquals(pane.width - pane.paddingLeft - pane.paddingRight, scene.width)
            assertEquals(pane.height - pane.paddingTop - pane.paddingBottom, scene.height)
        }
        ctl.pause().stop().destroy()
    }

    @Test fun draftSurvivesUnfold() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        val before = Look.load(ctx)
        var ctl = Robolectric.buildActivity(AppearanceActivity::class.java).setup().visible()
        fun tap(id: Int) {
            val a = ctl.get()
            a.findViewById<ViewGroup>(android.R.id.content).descendants.filterIsInstance<TextView>()
                .first { it.text.toString() == a.getString(id) }.performClick()
        }
        tap(R.string.glass_title)
        tap(R.string.look_live)
        val state = Bundle()
        ctl.pause().saveInstanceState(state).stop().destroy()
        RuntimeEnvironment.setQualifiers("uk-w1100dp-h800dp-land-mdpi")
        ctl = Robolectric.buildActivity(AppearanceActivity::class.java).setup(state).visible()
        val root = ctl.get().findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        val scroll = ctl.get().findViewById<View>(R.id.appearance_scroll)
        assertEquals(540, root.width - root.paddingLeft - root.paddingRight)
        assertEquals(root.paddingLeft, scroll.left)
        assertEquals(540, scroll.width)
        assertEquals(root.width - root.paddingRight, scroll.right)
        assertEquals(before, Look.load(ctx))
        tap(R.string.glass_apply)
        assertEquals(Look(true, true), Look.load(ctx))
        ctl.pause().stop().destroy()
    }
}
