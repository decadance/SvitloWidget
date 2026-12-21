package app.svitlograf

import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.view.View
import android.widget.LinearLayout
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class HomeResizeTest {
    @Test fun mediumRail() = roundTrip(800)
    @Test fun expandedRail() = roundTrip(1280)

    private fun applyInsets(root: View, keyboard: Int = 0) {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 40, 12, 84))
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(96, 0, 0, 0))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard))
            .build()
        repeat(2) { ViewCompat.dispatchApplyWindowInsets(root, insets) }
    }

    @Test fun phoneNavigationClearsSystemBars() {
        WorkManagerTestInitHelper.initializeTestWorkManager(RuntimeEnvironment.getApplication())
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup()
        val home = activity.get()
        val nav = home.findViewById<View>(R.id.nav)
        val pages = home.findViewById<View>(R.id.pages)
        applyInsets(home.findViewById(R.id.root))
        assertEquals(96, pages.paddingLeft)
        assertEquals(0, pages.paddingTop)
        for (id in intArrayOf(R.id.page_now, R.id.page_settings, R.id.places_scroll, R.id.page_schedule)) {
            assertEquals(40, home.findViewById<View>(id).paddingTop)
        }
        assertEquals(0, home.findViewById<View>(R.id.sch_scroll).paddingTop)
        assertEquals(12, pages.paddingRight)
        val margins = nav.layoutParams as ViewGroup.MarginLayoutParams
        assertEquals(96, margins.leftMargin)
        assertEquals(84 + (16 * home.resources.displayMetrics.density).toInt(), margins.bottomMargin)
        activity.pause().stop().destroy()
    }

    @Test fun addressEditorReservesKeyboardSpace() {
        WorkManagerTestInitHelper.initializeTestWorkManager(RuntimeEnvironment.getApplication())
        val intent = Intent().putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_PLACE)
        val activity = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
        val scroll = activity.get().findViewById<View>(R.id.scroll)
        val root = scroll.parent as View
        applyInsets(root, keyboard = 680)
        assertEquals(96, root.paddingLeft)
        assertEquals(680, scroll.paddingBottom)
        applyInsets(root)
        assertEquals(84, scroll.paddingBottom)
        activity.pause().stop().destroy()
    }

    private fun roundTrip(width: Int) {
        WorkManagerTestInitHelper.initializeTestWorkManager(RuntimeEnvironment.getApplication())
        var activity = Robolectric.buildActivity(HomeActivity::class.java).setup()
        activity.get().findViewById<View>(R.id.nav_settings).performClick()
        for (w in listOf(width, 411)) {
            val state = Bundle()
            activity.pause().saveInstanceState(state).stop().destroy()
            RuntimeEnvironment.setQualifiers(if (w == 411) "w411dp-h891dp" else "w${w}dp-h600dp-land")
            activity = Robolectric.buildActivity(HomeActivity::class.java).setup(state)
            val home = activity.get()
            val tabs = home.findViewById<LinearLayout>(R.id.nav_tabs)
            assertEquals(if (w == 411) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL, tabs.orientation)
            assertEquals(View.VISIBLE, home.findViewById<View>(R.id.page_settings).visibility)
            if (w >= 600) {
                val root = home.findViewById<View>(R.id.root)
                applyInsets(root)
                assertEquals(96, root.paddingLeft)
                assertEquals(0, home.findViewById<View>(R.id.nav).paddingLeft)
                assertEquals(84, home.findViewById<View>(R.id.pages).paddingBottom)
            }
        }
        activity.pause().stop().destroy()
    }
}
