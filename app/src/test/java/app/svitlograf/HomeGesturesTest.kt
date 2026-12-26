package app.svitlograf

import android.os.SystemClock
import android.widget.EditText
import android.view.ViewGroup
import android.content.DialogInterface
import com.google.android.material.slider.Slider
import com.google.android.material.card.MaterialCardView
import androidx.core.view.descendants
import android.view.MotionEvent
import android.view.View
import android.widget.CompoundButton
import android.widget.TextView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper


@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "uk-w411dp-h891dp-xhdpi")
class HomeGesturesTest {
    private fun home(block: (HomeActivity) -> Unit) {
        val ctx = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        ctx.getSharedPreferences(Prefs.NAME, 0).edit()
            .putBoolean(OnboardingActivity.DONE, true).putBoolean(Glass.KEY, true).apply()
        val controller = Robolectric.buildActivity(HomeActivity::class.java).setup()
        try {
            ShadowLooper.idleMainLooper()
            block(controller.get())
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test fun unequalStatsFillBothCards() = home { a ->
        val today = a.findViewById<android.view.ViewGroup>(R.id.stat_today)
        val tomorrow = a.findViewById<View>(R.id.stat_tomorrow)
        a.findViewById<TextView>(R.id.stat_today_value).text = "3 год 30 хв"
        a.findViewById<TextView>(R.id.stat_today_sub).text = "відключень: 1"
        a.findViewById<TextView>(R.id.stat_tomorrow_sub).text = "ще не\nопубліковано"
        val row = today.parent as View
        row.measure(View.MeasureSpec.makeMeasureSpec(760, View.MeasureSpec.EXACTLY), 0)
        row.layout(0, 0, 760, row.measuredHeight)
        assertTrue(today.height > 0)
        assertEquals(tomorrow.height, today.height)
        assertEquals(today.height, today.getChildAt(0).height)
    }

    private fun HomeActivity.scenePanel() {
        findViewById<View>(R.id.nav_settings).performClick()
        assertFalse(findViewById<View>(R.id.tools_scene).isShown)
        openDeveloperMenu()
        val list = findViewById<ViewGroup>(R.id.tools_menu)
        assertTrue(list.isShown)
        list.descendants.filterIsInstance<android.widget.TextView>()
            .first { it.text == getString(R.string.ui_scenes) }.let { label ->
                var current: View = label
                while (!current.isClickable) current = current.parent as View
                current.performClick()
            }
        assertTrue(findViewById<View>(R.id.tools_scene).isShown)
    }

    @Test fun meadowSettings() = home { a ->
        val bg = a.findViewById<EdgePages>(R.id.pages).getChildAt(0) as MeadowView
        a.scenePanel()
        val demo = a.findViewById<CompoundButton>(R.id.set_meadow_demo)
        assertEquals(View.VISIBLE, demo.visibility)
        assertNull(bg.demoStart)
        demo.performClick()
        assertNotNull(bg.demoStart)
        val measure = a.findViewById<TextView>(R.id.meadow_measure)
        measure.performClick()
        assertFalse(measure.keepScreenOn)
        assertEquals(a.getString(R.string.meadow_unavailable), measure.text.toString())
        a.findViewById<View>(R.id.show_meadow).performClick()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        assertTrue(dialog.isShowing)
        val content = dialog.findViewById<android.view.ViewGroup>(android.R.id.content)
        val preview = content.getChildAt(0) as MeadowView
        assertEquals(bg.demoStart, preview.demoStart)
        preview.performClick()
        assertFalse(dialog.isShowing)
        demo.performClick()
        assertNull(bg.demoStart)
    }

    @Test @Config(qualifiers = "en-w840dp-h600dp-land-mdpi")
    fun tabletEditor() = home { a ->
        a.findViewById<View>(R.id.edit_glass).performClick()
        ShadowLooper.idleMainLooper()
        val panel = a.findViewById<View>(R.id.glass_editor)
        assertTrue(panel.left >= a.findViewById<View>(R.id.nav).width)
        assertTrue(panel.width > 0 && panel.height > 0)
        a.onBackPressedDispatcher.onBackPressed()
        assertNull(a.findViewById<View>(R.id.glass_editor))
    }

    @Test fun profileFormat() {
        val style = GlassStyle().change(GlassSetting.CLEAR, 0).change(GlassSetting.LINE, 100)
        assertEquals(GlassStyle(), GlassStyle.decode(GlassStyle().encode()))
        assertTrue(style.sameLens(style.change(GlassSetting.VEIL, 0)))
        assertFalse(style.sameLens(style.change(GlassSetting.BLUR, 16)))
        val text = style.encode()
        assertEquals(text, GlassStyle.decode(text.replace(" ", "\n"))!!.encode())
        assertNull(GlassStyle.decode(text.replace("SG1", "SG2")))
        assertNull(GlassStyle.decode(text.replace("clear=0", "clear=101")))
        assertNull(GlassStyle.decode(text.replace("clear=0", "clear=-1")))
        assertNull(GlassStyle.decode(text.replace("clear=0", "line=10")))
        assertNull(GlassStyle.decode(text.substringBeforeLast(" ")))
        assertNull(GlassStyle.decode("$text extra=5"))
    }

    @Test fun tuneAndImport() = home { a ->
        fun click(id: Int) { a.findViewById<View>(id).performClick() }
        click(R.id.nav_settings)
        click(R.id.edit_glass)
        val page = a.findViewById<EdgePages>(R.id.pages)
        val bg = page.getChildAt(0) as MeadowView
        val controls = a.findViewById<ViewGroup>(R.id.glass_controls)
        fun slider(i: Int) = controls.getChildAt(i).findViewById<Slider>(R.id.glass_slider)
        slider(0).value = 100f
        slider(2).value = 0f
        assertEquals(0, bg.veil)
        assertEquals(0, android.graphics.Color.alpha(a.findViewById<MaterialCardView>(R.id.stat_tomorrow).cardBackgroundColor.defaultColor))
        val tabs = a.findViewById<ViewGroup>(R.id.glass_tabs)
        tabs.getChildAt(1).performClick()
        slider(0).value = 0f
        assertEquals(0, a.findViewById<MaterialCardView>(R.id.stat_today).strokeWidth)
        tabs.getChildAt(2).performClick()
        slider(1).value = 0f
        assertEquals(0, page.glassStyle[GlassSetting.BLUR])
        click(R.id.glass_copy)
        val clip = a.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!
        val code = clip.getItemAt(0).text.toString()
        assertEquals(page.glassStyle.encode(), code)
        slider(1).value = 6f
        click(R.id.glass_import)
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val input = (dialog.window!!.decorView as ViewGroup).descendants.filterIsInstance<EditText>().single()
        input.setText("invalid")
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        assertTrue(dialog.isShowing)
        assertEquals(6, page.glassStyle[GlassSetting.BLUR])
        input.setText(code)
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        assertFalse(dialog.isShowing)
        assertEquals(0f, slider(1).value, .01f)
        click(R.id.glass_done)
        assertNull(a.findViewById<View>(R.id.glass_editor))
        assertEquals(code, GlassStyle.load(a).encode())
        click(R.id.edit_glass)
        click(R.id.glass_more)
        val popup = org.robolectric.shadows.ShadowPopupMenu.getLatestPopupMenu()
        assertEquals(3, popup.menu.size())
        popup.dismiss()
        click(R.id.glass_done)
    }

    @Test fun pinAndUnpin() = home { a ->
        val toggle = a.findViewById<CompoundButton>(R.id.set_pin_nav)
        val bar = a.findViewById<View>(R.id.nav)
        val params = bar.layoutParams as CoordinatorLayout.LayoutParams
        val original = params.behavior
        assertNotNull(original)
        bar.translationY = 120f
        toggle.performClick()
        assertNull(params.behavior)
        assertEquals(0f, bar.translationY, .01f)
        toggle.performClick()
        assertSame(original, params.behavior)
    }

    @Test fun swipes() = home { a ->
        val pages = a.findViewById<EdgePages>(R.id.pages)
        val tabs = listOf(R.id.page_now, R.id.page_schedule, R.id.page_places, R.id.page_settings)
        fun swipe(left: Boolean, expected: Int, cancel: Boolean = false) {
            val t = SystemClock.uptimeMillis()
            val w = pages.width
            assertTrue(w > 0)
            fun event(ms: Long, action: Int, offset: Float) {
                val x = w * if (left) offset else 1f - offset
                val e = MotionEvent.obtain(t, t + ms, action, x, pages.height * .65f, 0)
                pages.dispatchTouchEvent(e)
                e.recycle()
            }
            event(0, MotionEvent.ACTION_DOWN, .84f)
            event(50, MotionEvent.ACTION_MOVE, .69f)
            event(100, MotionEvent.ACTION_MOVE, .28f)
            event(150, if (cancel) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, .18f)
            ShadowLooper.idleMainLooper(600, java.util.concurrent.TimeUnit.MILLISECONDS)
            assertEquals(listOf(tabs[expected]), tabs.filter { a.findViewById<View>(it).visibility == View.VISIBLE })
        }
        swipe(false, 0)
        swipe(true, 0, cancel = true)
        swipe(true, 1)
        swipe(true, 2)
        swipe(true, 3)
        swipe(true, 3)
        swipe(false, 2)
        swipe(false, 1)
        swipe(false, 0)
    }
}
