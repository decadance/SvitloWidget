package app.svitlograf

import android.app.Activity
import android.os.BatteryManager
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MeadowPowerTest {
    @Test fun comparesDischargeAndStopsOnCharge() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val a = controller.get()
        val bg = MeadowView(a)
        val button = TextView(a)
        a.setContentView(FrameLayout(a).apply { addView(bg, 0, 0); addView(button) })
        controller.windowFocusChanged(true)
        bg.onVisibilityAggregated(true)
        bg.resume(true)
        // Robolectric has no accelerated window to start the texture worker.
        ReflectionHelpers.setField(bg, "scene", Meadow(MeadowArt(1f)))
        val battery = shadowOf(a.getSystemService(BatteryManager::class.java))
        fun discharge(mA: Int) = battery.setIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW, -1000*mA)
        fun advance(s: Long) = ShadowLooper.idleMainLooper(s, TimeUnit.SECONDS)
        battery.setIsCharging(false)
        discharge(280)
        MeadowPower(bg, button)
        button.performClick()
        assertTrue(button.keepScreenOn)
        assertTrue(bg.hold)
        advance(24)
        assertFalse(bg.hold)
        discharge(410)
        advance(42)
        assertTrue(bg.hold)
        discharge(320)
        advance(24)
        assertFalse(bg.hold)
        assertFalse(button.keepScreenOn)
        assertEquals(a.getString(R.string.meadow_result, 300, 410), button.text.toString())
        button.performClick()
        battery.setIsCharging(true)
        advance(1)
        assertFalse(bg.hold)
        assertFalse(button.keepScreenOn)
        assertEquals(a.getString(R.string.meadow_unavailable), button.text.toString())
        controller.pause().stop().destroy()
    }
}
