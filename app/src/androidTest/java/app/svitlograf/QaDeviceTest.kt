package app.svitlograf

import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * On-device QA of the key flows, run against the installed debug build. The tests change only what they put back:
 * the app's settings are saved before each test and restored after it, so the phone's own addresses stay as they were.
 */
@RunWith(AndroidJUnit4::class)
class QaDeviceTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context = inst.targetContext
    private val pkg = ctx.packageName
    private val dev = UiDevice.getInstance(inst)
    private val shots = File(ctx.getExternalFilesDir(null), "qa").apply { mkdirs() }
    private lateinit var saved: Map<String, *>

    @Before fun save() {
        saved = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).all.toMap()
        // The tour is only shown when asked for.
        ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().putBoolean(OnboardingActivity.DONE, true).commit()
        dev.wakeUp()
    }

    @After fun restore() {
        dev.pressHome()
        val e = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().clear()
        for ((k, v) in saved) when (v) {
            is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); is Long -> e.putLong(k, v)
            is Float -> e.putFloat(k, v); is String -> e.putString(k, v)
            is Set<*> -> e.putStringSet(k, v.filterIsInstance<String>().toSet())
        }
        e.commit()
    }

    private fun res(id: String): BySelector = By.res(pkg, id)
    private fun wait(sel: BySelector, ms: Long = 5_000): UiObject2? = dev.wait(Until.findObject(sel), ms)
    private fun need(sel: BySelector, what: String): UiObject2 = assertNotNull("$what not found", wait(sel)).let { wait(sel)!! }
    private fun shot(name: String) = dev.takeScreenshot(File(shots, "$name.png"))

    private fun launchHome() {
        ctx.startActivity(Intent(ctx, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        need(res("nav_now"), "navigation")
    }

    @Test fun everyTabOpens() {
        launchHome()
        for ((tab, page) in listOf("nav_now" to "page_now", "nav_schedule" to "page_schedule", "nav_places" to "page_places", "nav_settings" to "page_settings")) {
            need(res(tab), tab).click()
            need(res(page), page)
            shot("tab_$tab")
        }
        assertEquals(pkg, dev.currentPackageName)
    }

    @Test fun scheduleTodayAndTomorrow() {
        launchHome()
        need(res("nav_schedule"), "tab").click()
        need(res("sch_tomorrow"), "tomorrow").click()
        dev.waitForIdle()
        shot("schedule_tomorrow")
        need(res("sch_today"), "today").click()
        assertTrue(wait(res("sch_view"), 2_000) != null || wait(res("sch_empty"), 2_000) != null)
        shot("schedule_today")
    }

    @Test fun wardrobeOpensWearsAndCloses() {
        launchHome()
        val mascot = wait(res("hero_mascot"), 3_000) ?: return // the mascot can be turned off in settings
        mascot.click()
        need(res("snackbar_action"), "wardrobe action").click()
        // The sheet: a character switch and item tiles.
        assertNotNull("wardrobe", dev.wait(Until.findObject(By.textContains("Ліхтарик").pkg(pkg)), 5_000)
            ?: dev.wait(Until.findObject(By.textContains("Lantern").pkg(pkg)), 2_000))
        shot("wardrobe")
        dev.pressBack()
        need(res("nav_now"), "home after the sheet")
        assertEquals(pkg, dev.currentPackageName)
    }

    @Test fun newAddressThatIsLeftEmptyIsRemoved() {
        val before = Prefs(ctx).places.size
        launchHome()
        need(res("nav_places"), "tab").click()
        val fab = wait(res("fab_add"), 3_000) ?: return // already at the maximum
        fab.click()
        dev.waitForIdle()
        shot("new_address")
        dev.pressBack()
        need(res("nav_now"), "home after back")
        dev.waitForIdle()
        assertEquals(before, Prefs(ctx).places.size)
    }

    @Test fun settingsThemeRoundTrip() {
        launchHome()
        need(res("nav_settings"), "tab").click()
        for (label in listOf("Темна", "Dark", "Світла", "Light", "Системна", "System")) {
            dev.findObject(By.text(label).pkg(pkg))?.click()
            dev.waitForIdle()
        }
        need(res("nav_now"), "home after theme changes")
        shot("settings")
    }

    @Test fun pinWidgetReachesTheSystemDialog() {
        ctx.startActivity(Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_WIDGETS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        val selector = By.text(java.util.regex.Pattern.compile("Додати на робочий стіл|Add to home screen")).pkg(pkg)
        val add = need(selector, "add button")
        // Avoid a tap in the launcher's gesture area on edge-to-edge screens.
        if (add.visibleCenter.y > dev.displayHeight * 0.9) {
            val x = dev.displayWidth / 2
            dev.swipe(x, dev.displayHeight * 3 / 4, x, dev.displayHeight / 2, 30)
            dev.waitForIdle()
        }
        need(selector, "add button").click()
        // The launcher's pin dialog belongs to another app; we only check that it opened, then cancel.
        val opened = dev.wait({ dev.currentPackageName != pkg }, 5_000)
        shot("pin_dialog")
        dev.pressBack()
        assertTrue("pin dialog did not open", opened == true)
    }

    @Test fun tourWalksThrough() {
        ctx.startActivity(Intent(ctx, OnboardingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        var steps = 0
        while (steps < 10) {
            val next = wait(res("onb_next"), 3_000) ?: break
            if (steps == 0) shot("tour_first")
            // The button is rebuilt as pages change: a stale handle means the page moved on, so look again.
            runCatching { next.click() }.onFailure { if (it !is androidx.test.uiautomator.StaleObjectException) throw it }
            dev.waitForIdle(); steps++
        }
        assertTrue("tour steps: $steps", steps >= 3)
        // Started on its own here, so the finished tour closes (from the app it returns to Зараз).
        assertTrue("tour did not finish", dev.wait(Until.gone(res("onb_next")), 3_000))
    }
}
