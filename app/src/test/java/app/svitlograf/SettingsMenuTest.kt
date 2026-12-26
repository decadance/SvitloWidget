package app.svitlograf

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.descendants
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "uk-w320dp-h560dp-xhdpi")
class SettingsMenuTest {
    private val ctx get() = RuntimeEnvironment.getApplication()

    @Before fun init() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        ctx.getSharedPreferences(Prefs.NAME, 0).edit().putBoolean(OnboardingActivity.DONE, true).apply()
    }

    @Test fun developerToolsAreSeparateAndReturnToSettings() {
        val c = Robolectric.buildActivity(HomeActivity::class.java).setup()
        val a = c.get()
        a.findViewById<View>(R.id.nav_settings).performClick()
        assertTrue(a.findViewById<View>(R.id.settings_index).isShown)
        assertFalse(a.findViewById<View>(R.id.tools_menu).isShown)
        assertFalse(a.findViewById<View>(R.id.set_pin_nav).isShown)
        a.openDeveloperMenu()
        assertTrue(a.findViewById<View>(R.id.tools_menu).isShown)
        assertFalse(a.findViewById<View>(R.id.settings_index).isShown)
        a.onBackPressedDispatcher.onBackPressed()
        assertTrue(a.findViewById<View>(R.id.settings_index).isShown)
        c.pause().stop().destroy()
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun firstRunPreviewDoesNotEditPlacesOrCompleteTheTour() {
        val prefs = Prefs(ctx)
        val configured = prefs.places.first().copy(name = "Original", region = "odesa", group = "1.1")
        prefs.updatePlace(configured)
        val sp = ctx.getSharedPreferences(Prefs.NAME, 0)
        sp.edit().remove(OnboardingActivity.DONE).apply()
        val cls = OnboardingActivity::class.java
        val c = Robolectric.buildActivity(cls, Intent(ctx, cls).putExtra("preview_new", true)).setup()
        val a = c.get()
        a.findViewById<View>(R.id.onb_next).performClick()
        val name = a.findViewById<TextView>(R.id.onb_name)
        assertEquals("", name.text.toString())
        name.requestFocus()
        name.text = "Preview"
        name.clearFocus()
        val address = a.findViewById<TextView>(R.id.onb_address_button)
        address.text = a.getString(R.string.ui_address_example).repeat(3)
        address.textSize = 22f
        address.measure(View.MeasureSpec.makeMeasureSpec(a.px(270), View.MeasureSpec.EXACTLY), 0)
        assertTrue(address.measuredHeight > a.px(56))
        assertTrue(address.layout.lineCount > 1)
        assertEquals(address.text.length, address.layout.getLineEnd(address.layout.lineCount - 1))
        a.findViewById<View>(R.id.onb_skip).performClick()
        assertFalse(sp.contains(OnboardingActivity.DONE))
        assertEquals(configured, prefs.places.first())
        c.pause().stop().destroy()
    }

    @Test fun widgetActionIsOutsideScrollArea() {
        val cls = MainActivity::class.java
        val c = Robolectric.buildActivity(cls, Intent(ctx, cls).putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_WIDGETS)).setup()
        val a = c.get()
        ShadowLooper.idleMainLooper()
        val scroll = a.findViewById<ViewGroup>(R.id.scroll)
        val footer = a.findViewById<View>(R.id.pin_footer)
        val pin = a.findViewById<View>(R.id.pin_widget)
        assertTrue(pin.isShown)
        assertFalse(scroll.descendants.contains(pin))
        assertTrue(footer.height > 0)
        assertTrue(scroll.paddingBottom >= footer.height)
        val looks = a.findViewById<ViewGroup>(R.id.widget_looks)
        assertTrue(looks.descendants.filterIsInstance<TextView>().any { it.text == "4×2" && it.isSelected })
        c.pause().stop().destroy()
    }
}
