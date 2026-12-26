package app.svitlograf

import android.app.Activity
import android.app.Dialog
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.LocalDateTime

/**
 * QA crawl: opens every screen in uk and en, in every power state, and taps every visible clickable view (and every
 * view of the sheets and dialogs those taps open). A crash, an intent nothing can open, or a dialog that can't be
 * closed is a finding.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class QaScreensTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val json = javaClass.getResource("/sample.json")!!.readText()
    private val findings = mutableListOf<String>()
    private val out = File(System.getProperty("user.dir"), "build/qa").apply { mkdirs() }
    private var taps = 0
    private val log = mutableListOf<String>()

    @Before fun setup() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        // The sample feed's day is today, so the app shows real states (on/off/off schedule).
        val today = LocalDateTime.now(KYIV).toLocalDate()
        File(ctx.filesDir, "feed.json").writeText(json.replace("2026-11-04", today.toString()).replace("2026-11-05", today.plusDays(1).toString()))
        val sp = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        sp.edit().putBoolean(OnboardingActivity.DONE, true).commit()
        Prefs(ctx).apply {
            updatePlace(places.first().copy(name = "Дім", region = "odeska-oblast", group = "2.1", channel = "ch"))
            addPlace("Робота").let { updatePlace(it.copy(region = "odeska-oblast", group = "1.1")) }
            fetchedAt = System.currentTimeMillis() - 60_000
        }
    }

    private fun fact(on: Boolean?, ageMin: Long = 2) {
        val sp = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        if (on == null) { sp.edit().remove("sb_ch").commit(); return }
        sp.edit().putString("sb_ch", Svitlobot.State("ch", "Ch", System.currentTimeMillis() - ageMin * 60_000, on,
            LocalDateTime.now(KYIV).minusMinutes(30), null, null, emptyList(), null).toJson()).commit()
    }

    private fun idle() = runCatching { ShadowLooper.idleMainLooper() }.onFailure { findings += "looper after ${log.lastOrNull()}: ${it.stackTraceToString().take(600)}" }

    private fun name(v: View) = if (v.id == View.NO_ID) v.javaClass.simpleName else runCatching { v.resources.getResourceEntryName(v.id) }.getOrDefault("#${v.id}")

    private fun clickables(root: View): List<View> {
        val list = mutableListOf<View>()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE || !v.isEnabled) return
            // Buttons in toggle groups and switches react through their checked state, not a click listener.
            if (v.isClickable && (v.hasOnClickListeners() || v is android.widget.Checkable)) list += v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return list
    }

    /** Every activity an app tap starts must exist; external intents (share, store, browser) are only checked to be well-formed. */
    private fun checkStarted(tag: String, a: Activity) {
        while (true) {
            val i = shadowOf(a).nextStartedActivity ?: break
            val target = i.component?.className
            if (target != null && target.startsWith("app.svitlograf")) {
                val found = runCatching { ctx.packageManager.getActivityInfo(i.component!!, PackageManager.MATCH_ALL) }.isSuccess
                if (!found) findings += "$tag: starts missing activity $target"
            } else if (i.action == null && target == null) findings += "$tag: empty intent"
        }
    }

    /** Taps everything in an open dialog or sheet, then closes it. */
    private fun crawlDialog(tag: String, depth: Int) {
        val d: Dialog = ShadowDialog.getLatestDialog() ?: return
        if (!d.isShowing) return
        val decor = d.window?.decorView ?: return
        // "touch_outside" closes the sheet: tapped last, by dismiss().
        // Close buttons (image buttons) last; the sheet's contents rebuild on taps, so pick by index each time.
        fun targets() = clickables(decor).filter { name(it) != "touch_outside" && it.isShown }.sortedBy { it is android.widget.ImageButton }
        var i = 0
        while (depth < 2 && i < 120 && d.isShowing) {
            val list = targets()
            if (i >= list.size) break
            val v = list[i++]
            val t = "$tag › ${name(v)}" + ((v as? TextView)?.text?.toString()?.replace('\n', ' ')?.take(20)?.let { " «$it»" } ?: "")
            log += t
            runCatching { v.performClick(); taps++ }.onFailure { findings += "$t: CRASH ${it.stackTraceToString().take(800)}" }
            idle()
            val inner = ShadowDialog.getLatestDialog()
            if (inner != null && inner !== d && inner.isShowing) crawlDialog(t, depth + 1)
        }
        runCatching { if (d.isShowing) d.dismiss() }.onFailure { findings += "$tag: dialog won't close ${it.message}" }
        idle()
    }

    /**
     * Taps the page's clickable views one by one. [before] opens the page under test; it runs again whenever a tap moved
     * away from it. A tap that closes or recreates the activity (theme, language) starts a fresh one from [make].
     */
    private fun <A : Activity> crawl(tag: String, make: () -> ActivityController<A>, before: (A) -> Unit = {}) {
        var c = make()
        fun open() { before(c.get()); idle() }
        open()
        var i = 0
        while (i < 80) {
            val act = c.get()
            var targets = clickables(act.window.decorView).filter { it.isShown }
            if (i >= targets.size) { open(); targets = clickables(act.window.decorView).filter { it.isShown } }
            if (i >= targets.size) break
            val v = targets[i]
            val label = (v as? TextView)?.text?.toString()?.replace('\n', ' ')?.take(24)?.let { " «$it»" } ?: ""
            val t = "$tag ${name(v)}$label"
            log += t
            runCatching { v.performClick(); taps++ }.onFailure { findings += "$t: CRASH ${it.stackTraceToString().take(800)}" }
            idle()
            crawlDialog(t, 0)
            checkStarted(t, act)
            if (act !== c.get() && !c.get().isDestroyed && !c.get().isFinishing) {
                // Robolectric keeps the recreated activity in the same controller.
                open()
            } else if (act.isFinishing || act.isDestroyed) {
                log += "$t → activity closed, reopening"
                runCatching { c.pause().stop().destroy() }
                c = make(); open()
            }
            i++
        }
        runCatching { c.pause().stop().destroy() }
    }

    private fun home(state: String, tabs: List<Int>) {
        for (tab in tabs) {
            val tag = "[${RuntimeEnvironment.getQualifiers().substringBefore('-')} $state ${ctx.resources.getResourceEntryName(tab)}]"
            runCatching {
                crawl(tag, { Robolectric.buildActivity(HomeActivity::class.java).setup() }) { a -> a.findViewById<View>(tab).performClick() }
            }.onFailure { findings += "$tag: CRASH ${it.stackTraceToString().take(800)}" }
        }
    }

    private val tabs = listOf(R.id.nav_now, R.id.nav_schedule, R.id.nav_places, R.id.nav_settings)

    private fun report() {
        File(out, "screen-findings.txt").writeText(findings.joinToString("\n\n"))
        File(out, "screen-taps-${System.nanoTime()}.txt").writeText(log.joinToString("\n"))
        println("QA screens: $taps taps, ${findings.size} findings")
        assertTrue("${findings.size} findings (build/qa/screen-findings.txt):\n" + findings.take(5).joinToString("\n\n"), findings.isEmpty())
    }

    @Test fun homeEveryTabEveryStateUk() = homeSweep("uk")

    @Test fun homeEveryTabEveryStateEn() = homeSweep("en")

    private fun homeSweep(lang: String) {
        RuntimeEnvironment.setQualifiers("$lang-w411dp-h891dp-xxhdpi")
        fact(true); home("fact-on", tabs)
        fact(false); home("fact-off", tabs)
        fact(true, ageMin = 120); home("stale", listOf(R.id.nav_now, R.id.nav_places))
        fact(null); home("no-fact", listOf(R.id.nav_now))
        report()
    }

    @Test fun unconfiguredAndNoFeed() {
        File(ctx.filesDir, "feed.json").delete()
        Prefs(ctx).apply { places.forEach { updatePlace(it.copy(region = null, group = null)) } }
        home("unconfigured", tabs)
        report()
    }

    @Test fun otherScreens() {
        fact(true)
        val place = Prefs(ctx).places.first().id
        fun main(mode: String) = Robolectric.buildActivity(MainActivity::class.java,
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_MODE, mode).putExtra(MainActivity.EXTRA_PLACE, place)).setup()
        for (mode in listOf(MainActivity.MODE_PLACE, MainActivity.MODE_WIDGETS, MainActivity.MODE_ABOUT)) {
            val tag = "[main $mode]"
            runCatching { crawl(tag, { main(mode) }) }.onFailure { findings += "$tag: CRASH ${it.stackTraceToString().take(800)}" }
        }
        runCatching { crawl("[main legacy]", { Robolectric.buildActivity(MainActivity::class.java).setup() }) }
            .onFailure { findings += "[main legacy]: CRASH ${it.stackTraceToString().take(800)}" }
        val widgetId = shadowOf(AppWidgetManager.getInstance(ctx)).createWidget(Widget::class.java, R.layout.widget)
        runCatching {
            crawl("[widget config]", { Robolectric.buildActivity(WidgetConfigActivity::class.java,
                Intent(ctx, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)).setup() })
        }.onFailure { findings += "[widget config]: CRASH ${it.stackTraceToString().take(800)}" }
        runCatching { crawl("[onboarding]", { Robolectric.buildActivity(OnboardingActivity::class.java).setup() }) }
            .onFailure { findings += "[onboarding]: CRASH ${it.stackTraceToString().take(800)}" }
        for (cls in listOf(app.svitlograf.tv.TvActivity::class.java, app.svitlograf.tv.TvSettingsActivity::class.java)) {
            val tag = "[${cls.simpleName}]"
            runCatching { crawl(tag, { Robolectric.buildActivity(cls).setup() }) }.onFailure { findings += "$tag: CRASH ${it.stackTraceToString().take(800)}" }
        }
        report()
    }

    /** Onboarding page by page: "next" until it finishes, then the app opens. */
    @Test fun onboardingWalksThrough() {
        val c = Robolectric.buildActivity(OnboardingActivity::class.java).setup()
        val a = c.get()
        var steps = 0
        while (!a.isFinishing && steps < 20) {
            val next = clickables(a.window.decorView).lastOrNull { it is TextView && it.isShown } ?: break
            next.performClick(); idle(); steps++
        }
        println("onboarding: $steps steps, finishing=${a.isFinishing}")
        report()
    }
}
