package app.svitlograf

import android.content.Intent
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import com.google.android.material.R.attr
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

internal class SettingsMenu(val home: HomeActivity, private val open: (String) -> Unit) {
    private val panels = mutableMapOf<Int, Pair<Int, Int>>()
    private val title = home.findViewById<TextView>(R.id.settings_title)
    private val back = home.findViewById<View>(R.id.settings_back)
    private val scroll = home.findViewById<NestedScrollView>(R.id.page_settings)
    private val index = home.findViewById<LinearLayout>(R.id.settings_index)
    private val handler = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = up()
    }
    var current = R.id.settings_index
        private set
    var onShow: (Int) -> Unit = {}

    fun register(panel: Int, label: Int, parent: Int = R.id.settings_index) {
        panels[panel] = label to parent
    }

    init {
        register(R.id.settings_index, R.string.nav_settings)
        register(R.id.settings_notifications, R.string.ui_notify)
        register(R.id.settings_language, R.string.section_language)
        register(R.id.settings_help, R.string.ui_help)
        home.findViewById<LinearLayout>(R.id.settings_help).addView(home.action(R.string.ui_faq).apply {
            setOnClickListener {
                val answers = listOf(
                    R.string.ui_faq_widget, R.string.ui_faq_widget_answer, R.string.look_ads)
                MaterialAlertDialogBuilder(home).setTitle(R.string.ui_faq)
                    .setMessage(answers.joinToString("\n\n") { home.getString(it) })
                    .setPositiveButton(android.R.string.ok, null).show()
            }
        }, 0, LinearLayout.LayoutParams(-1, -2))
        home.onBackPressedDispatcher.addCallback(home, handler)
        back.setOnClickListener { up() }
        if (BuildConfig.DEBUG) DebugMenu.install(this)
    }

    private fun up() = show(panels.getValue(current).second)
    fun show(id: Int) {
        current = id.takeIf { it in panels } ?: R.id.settings_index
        for (panel in panels.keys) home.findViewById<View>(panel).isVisible = current == panel
        title.setText(panels.getValue(current).first)
        handler.isEnabled = current != R.id.settings_index
        back.isVisible = handler.isEnabled
        title.textSize = if (handler.isEnabled) 23f else 32f
        scroll.scrollTo(0, 0)
        onShow(current)
    }

    fun section(parent: LinearLayout, label: Int) {
        parent.addView(home.caption(label, 14, true).apply {
            setTextColor(tone(androidx.appcompat.R.attr.colorPrimary))
            setPadding(home.px(4), home.px(15), 0, home.px(8))
        })
    }

    fun item(parent: LinearLayout, drawable: Int, label: Int, sub: String? = null, accent: Int = 0,
             first: Boolean = false, last: Boolean = false, promo: Boolean = false, onClick: () -> Unit) = with(home) {
        val card = MaterialCardView(home)
        val big = px(24).toFloat()
        val small = px(5).toFloat()
        val fill = when (accent) {
            1 -> attr.colorSecondaryContainer
            2 -> attr.colorTertiaryContainer
            else -> attr.colorPrimaryContainer
        }
        val ink = when (accent) {
            1 -> attr.colorOnSecondaryContainer
            2 -> attr.colorOnTertiaryContainer
            else -> attr.colorOnPrimaryContainer
        }
        val container = card.tone(if (promo) fill else attr.colorSurfaceContainer)
        val row = LinearLayout(home).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(58)
            setPaddingRelative(px(14), px(10), px(12), px(10))
        }
        row.addView(ImageView(home).apply {
            setImageResource(drawable)
            imageTintList = ColorStateList.valueOf(tone(ink))
            background = rounded(if (promo) androidx.core.graphics.ColorUtils.blendARGB(container, tone(ink), .1f) else tone(fill), 22)
            setPadding(px(9), px(9), px(9), px(9))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, px(39), px(39))
        val labels = LinearLayout(home).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(caption(label, 16, true).apply { if (promo) setTextColor(tone(ink)) })
        if (!sub.isNullOrEmpty()) labels.addView(caption(label, 13).apply {
            text = sub
            if (promo) setTextColor(tone(ink))
        })
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = px(12); marginEnd = px(4) })
        row.addView(ImageView(home).apply {
            setImageResource(R.drawable.ui_next)
            imageTintList = ColorStateList.valueOf(tone(if (promo) ink else attr.colorOnSurfaceVariant))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, px(19), px(19))
        card.apply {
            cardElevation = 0f
            strokeWidth = 0
            shapeAppearanceModel = shapeAppearanceModel.toBuilder()
                .setTopLeftCornerSize(if (first) big else small).setTopRightCornerSize(if (first) big else small)
                .setBottomLeftCornerSize(if (last) big else small).setBottomRightCornerSize(if (last) big else small).build()
            setCardBackgroundColor(container)
            addView(row, -1, -2)
            setOnClickListener { onClick() }
            if (Glass.enabled(home)) Glass.card(this, GlassStyle.load(home))
        }
        parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(if (promo) 14 else 2) })
    }

    fun refresh() = with(home) {
        index.removeAllViews()
        val look = Look.load(home)
        val description = getString(if (look.glass) R.string.glass_title else R.string.look_material) +
            " · " + getString(if (look.live) R.string.scene_meadow else R.string.look_plain)
        item(index, R.drawable.ui_paint, R.string.look_title, description, first = true) {
            startActivity(Intent(home, AppearanceActivity::class.java))
        }
        item(index, R.drawable.ui_widgets, R.string.v2_widgets_title, accent = 1, last = true) {
            open(MainActivity.MODE_WIDGETS)
        }
        section(index, R.string.ui_params)
        item(index, R.drawable.ic_v2_bell, R.string.ui_notify, accent = 2, first = true) { show(R.id.settings_notifications) }
        val language = when (AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')) {
            "uk" -> R.string.lang_uk
            "en" -> R.string.lang_en
            else -> R.string.lang_system
        }
        item(index, R.drawable.ui_globe, R.string.section_language, getString(language), 1, last = true) { show(R.id.settings_language) }
        section(index, R.string.ui_info)
        item(index, R.drawable.ui_help, R.string.ui_help, if (AppLog.hasCrash(home)) getString(R.string.v2_log_crash_sub) else null,
            first = true) { show(R.id.settings_help) }
        item(index, R.drawable.ui_info, R.string.v2_about_title, accent = 1, last = true) { open(MainActivity.MODE_ABOUT) }
    }
}
