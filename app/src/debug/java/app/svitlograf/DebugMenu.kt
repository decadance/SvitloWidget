package app.svitlograf

import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.materialswitch.MaterialSwitch
import java.time.format.DateTimeFormatter
import org.json.JSONObject

internal object DebugMenu {
    fun install(menu: SettingsMenu) = with(menu.home) {
        val root = findViewById<LinearLayout>(R.id.tools_menu)
        menu.register(R.id.tools_menu, R.string.ui_dev)
        menu.register(R.id.tools_scene, R.string.ui_scenes, R.id.tools_menu)
        menu.register(R.id.tools_glass, R.string.ui_glass, R.id.tools_menu)
        menu.register(R.id.tools_diagnostics, R.string.ui_diag, R.id.tools_menu)
        val prefs = Prefs(this)
        val store = getSharedPreferences(Prefs.NAME, 0)
        menu.section(root, R.string.ui_screens)
        menu.item(root, R.drawable.ic_v2_settings, R.string.ui_user, first = true) { menu.show(R.id.settings_index) }
        menu.item(root, R.drawable.ui_reload, R.string.ui_intro, getString(R.string.ui_first), 1, last = true) {
            startActivity(Intent(this, OnboardingActivity::class.java).putExtra("preview_new", true))
        }
        menu.section(root, R.string.ui_tools)
        menu.item(root, R.drawable.ui_land, R.string.ui_scenes, getString(R.string.ui_scene_help), first = true) {
            menu.show(R.id.tools_scene)
        }
        menu.item(root, R.drawable.ui_tune, R.string.ui_glass, getString(R.string.ui_glass_help), 1) {
            menu.show(R.id.tools_glass)
        }
        menu.item(root, R.drawable.ui_activity, R.string.ui_diag, accent = 1, last = true) {
            menu.show(R.id.tools_diagnostics)
        }
        val scene = findViewById<LinearLayout>(R.id.tools_scene)
        scene.addView(MaterialSwitch(this).apply {
            setText(R.string.ui_scene_enable)
            isChecked = Look.load(context).live
            minHeight = px(52)
            setOnCheckedChangeListener { _, enabled ->
                if (Look.load(context).live != enabled) {
                    Look.load(context).copy(live = enabled).save(context)
                    recreate()
                }
            }
        }, 0, LinearLayout.LayoutParams(-1, -2))

        val diag = findViewById<LinearLayout>(R.id.tools_diagnostics)
        diag.addView(MaterialSwitch(this).apply {
            setText(R.string.ui_tools_addr)
            minHeight = px(54)
            isChecked = store.getBoolean("debug_dtek", false)
            setOnCheckedChangeListener { _, enabled -> store.edit().putBoolean("debug_dtek", enabled).apply() }
        }, -1, -2)
        menu.section(diag, R.string.ui_sources)
        val sources = caption(R.string.ui_none, 14)
        diag.addView(sources)
        diag.addView(action(R.string.v2_log_send).apply { setOnClickListener { menu.home.findViewById<android.view.View>(R.id.set_log).performClick() } }, -1, -2)
        fun status() {
            val d = prefs.debugOutage
            val hm = DateTimeFormatter.ofPattern("HH:mm")
            val lines = mutableListOf(
                if (d == null) getString(R.string.debug_none) else getString(R.string.debug_active, d.start.format(hm), d.end.format(hm)),
                getString(R.string.debug_shown, prefs.liveIds.size)
            )
            if (Build.VERSION.SDK_INT >= 36) lines += getString(if (Live.canPromote(this)) R.string.debug_chip_on else R.string.debug_chip_off)
            if (!Alarms.canExact(this)) lines += getString(R.string.debug_no_exact)
            findViewById<TextView>(R.id.debug_status).text = lines.joinToString("\n")
        }
        listOf(R.id.btn_debug_soon to (2L to 7L), R.id.btn_debug_now to (-1L to 30L), R.id.btn_debug_end to (-28L to 2L))
            .forEach { (id, times) ->
                findViewById<View>(id).setOnClickListener { Live.debugOutage(this, times.first, times.second); status() }
            }
        findViewById<View>(R.id.btn_debug_clear).setOnClickListener { Live.clearDebug(this); status() }
        menu.onShow = { id ->
            if (id != R.id.tools_scene) stopMeter()
            if (id == R.id.tools_diagnostics) {
                status()
                val format = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                sources.text = store.all.keys.filter { it.startsWith("health_") }.sorted().mapNotNull { key ->
                    runCatching {
                        val j = JSONObject(store.getString(key, null) ?: return@runCatching null)
                        val label = getString(if (j.getBoolean("ok")) R.string.ui_ok else R.string.ui_failed)
                        key.removePrefix("health_") + "\n" + label + " · " + format.format(java.util.Date(j.getLong("at")))
                    }.getOrNull()
                }.joinToString("\n\n").ifEmpty { getString(R.string.ui_none) }
            }
        }
    }
}
