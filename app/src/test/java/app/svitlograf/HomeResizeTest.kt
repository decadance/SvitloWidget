package app.svitlograf

import android.os.Bundle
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
        }
        activity.pause().stop().destroy()
    }
}
