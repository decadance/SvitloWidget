package app.svitlograf

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.descendants
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.materialswitch.MaterialSwitch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "uk-w320dp-h568dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CompactUiTest {
    @Before fun setup() {
        RuntimeEnvironment.setFontScale(1.45f)
        WorkManagerTestInitHelper.initializeTestWorkManager(RuntimeEnvironment.getApplication())
    }

    private fun layout(root: View) {
        repeat(3) {
            root.measure(View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1136, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, 640, 1136)
            ShadowLooper.idleMainLooper()
        }
    }

    private fun fits(label: TextView) {
        val lines = requireNotNull(label.layout)
        assertTrue(label.text.toString(), label.width > 0 && lines.lineCount > 0)
        assertEquals(label.text.length, lines.getLineEnd(lines.lineCount - 1))
        assertTrue(label.text.toString(), (0 until lines.lineCount).none { lines.getEllipsisCount(it) > 0 })
        assertTrue(label.text.toString(), lines.height <= label.height)
    }

    @Test fun scheduleButtonsAndLongPlaceNamesFit() {
        val ctx = RuntimeEnvironment.getApplication()
        val prefs = Prefs(ctx)
        prefs.updatePlace(prefs.places.first().copy(name = "Офіс на проспекті Князя Володимира Великого",
            region = "odeska-oblast", group = "2.1"))
        ctx.getSharedPreferences(Prefs.NAME, 0).edit().putBoolean(OnboardingActivity.DONE, true).commit()
        val controller = Robolectric.buildActivity(HomeActivity::class.java).setup()
        try {
            val home = controller.get()
            home.findViewById<View>(R.id.nav_schedule).performClick()
            layout(home.window.decorView)
            for (id in listOf(R.id.sch_today, R.id.sch_tomorrow)) {
                val label = home.findViewById<TextView>(id)
                fits(label)
                assertTrue(label.text.contains('\n'))
                assertTrue(label.contentDescription.length > label.text.length)
            }
            home.findViewById<View>(R.id.nav_places).performClick()
            layout(home.window.decorView)
            fits(home.findViewById(R.id.pl_name))
            fits(home.findViewById(R.id.pl_where))
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test fun styleLabelsFitAndLivePreviewStaysCompact() {
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
        try {
            val root = controller.get().window.decorView as ViewGroup
            layout(root)
            val styles = root.descendants.filterIsInstance<MaterialButtonToggleGroup>().first()
            assertEquals(LinearLayout.VERTICAL, styles.orientation)
            styles.descendants.filterIsInstance<TextView>().forEach(::fits)
            val live = root.descendants.filterIsInstance<MaterialSwitch>().first()
            live.isChecked = true
            layout(root)
            val scene = root.descendants.filterIsInstance<MeadowView>().first()
            val frame = scene.parent as View
            assertTrue(frame.height in 1 until root.height * 2 / 3)
            styles.getChildAt(1).performClick()
            layout(root)
            assertTrue(live.isChecked)
            assertEquals(styles.getChildAt(1).id, styles.checkedButtonId)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
