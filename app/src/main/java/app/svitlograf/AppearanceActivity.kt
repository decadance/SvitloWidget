package app.svitlograf

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.google.android.material.R.attr
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch

/** The draft, clock and power simulation stay local until Apply. */
class AppearanceActivity : AppCompatActivity() {
    private lateinit var draft: Look
    private var night = false
    private var outage = false
    private lateinit var preview: FrameLayout
    private lateinit var previewContent: LinearLayout
    private lateinit var styles: MaterialButtonToggleGroup
    private lateinit var live: MaterialSwitch
    private lateinit var apply: MaterialButton
    private var themeMode = androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    private var scene: MeadowView? = null
    private var full: Dialog? = null
    private val style by lazy { GlassStyle.load(this) }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun weighted() = LinearLayout.LayoutParams(0, -2, 1f)
    private fun block(h: Int, top: Int = 0) = LinearLayout.LayoutParams(-1, if (h < 0) h else px(h)).apply {
        topMargin = px(top)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        draft = if (savedInstanceState == null) Look.load(this) else with(savedInstanceState) {
            night = getBoolean("night")
            outage = getBoolean("outage")
            Look(getBoolean("glass"), getBoolean("live"))
        }
        val sp = getSharedPreferences(Prefs.NAME, 0)
        val modes = listOf(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
            androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO, androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES)
        themeMode = savedInstanceState?.getInt("themeMode") ?: sp.getInt(App.THEME_KEY, modes.first())
        var bars = androidx.core.graphics.Insets.NONE
        val root = object : LinearLayout(this) {
            override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                // Apply the gutter before children measure, including on the very first frame.
                val space = MeasureSpec.getSize(widthSpec) - bars.left - bars.right
                val gap = maxOf(px(16), (space - px(540)) / 2)
                setPadding(gap + bars.left, bars.top, gap + bars.right, bars.bottom)
                super.onMeasure(widthSpec, heightSpec)
            }
        }
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(root.tone(attr.colorSurface))
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val next = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            if (bars != next) {
                bars = next
                v.requestLayout()
            }
            insets
        }
        setContentView(root)
        val toolbar = row()
        toolbar.addView(ImageButton(this).apply {
            setImageResource(R.drawable.ic_v2_back)
            imageTintList = ColorStateList.valueOf(tone(attr.colorOnSurface))
            background = null
            contentDescription = getString(R.string.v2_back)
            setOnClickListener { finish() }
        }, px(48), px(48))
        toolbar.addView(caption(R.string.look_title, 25, true), weighted())
        toolbar.minimumHeight = px(60)
        root.addView(toolbar, block(-2))
        val body = column()
        root.addView(ScrollView(this).apply {
            id = R.id.appearance_scroll
            isVerticalScrollBarEnabled = false
            addView(body, -1, -2)
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        // Let labels size the preview. The overscanned scene stays in a separate
        // match-parent layer and must never set the height of the scroll content.
        preview = object : FrameLayout(this) {
            override fun onMeasure(w: Int, h: Int) {
                // The ScrollView first asks for intrinsic height. Only the foreground
                // contributes to it; FrameLayout then measures this layer exactly.
                if (MeasureSpec.getMode(h) == MeasureSpec.EXACTLY) super.onMeasure(w, h)
                else setMeasuredDimension(MeasureSpec.getSize(w), 0)
            }
        }.apply { clipToOutline = true }
        previewContent = column()
        body.addView(FrameLayout(this).apply {
            minimumHeight = px(184)
            addView(preview, -1, -1)
            addView(previewContent, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        }, block(-2, 4))
        val section = row()
        section.addView(caption(R.string.look_style, 17, true), weighted())
        section.addView(action(R.string.look_reset, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            setOnClickListener {
                draft = Look(false, false)
                styles.check(styles.getChildAt(0).id)
                refresh()
            }
        })
        body.addView(section, block(-2, 6))
        styles = options(listOf(R.string.look_material, R.string.glass_title), if (draft.glass) 1 else 0) {
            draft = draft.copy(glass = it == 1)
            refresh()
        }
        body.addView(styles, block(-2))
        body.addView(caption(R.string.v2_theme, 16, true), block(-2, 8))
        body.addView(options(listOf(R.string.v2_theme_system, R.string.v2_theme_light, R.string.v2_theme_dark),
            modes.indexOf(themeMode).coerceAtLeast(0)) { themeMode = modes[it] }, block(-2, 4))
        live = MaterialSwitch(this).apply {
            isSaveEnabled = false
            setText(R.string.look_live)
            textSize = 18f
            minHeight = px(54)
            setOnCheckedChangeListener { _, enabled ->
                if (draft.live != enabled) {
                    draft = draft.copy(live = enabled)
                    refresh()
                }
            }
        }
        body.addView(live, block(-2, 6))
        apply = action(R.string.glass_apply, attr.materialButtonStyle).apply {
            minimumHeight = px(60)
            setOnClickListener {
                if (draft.save(context)) {
                    if (themeMode != sp.getInt(App.THEME_KEY, modes.first())) {
                        sp.edit().putInt(App.THEME_KEY, themeMode).apply()
                        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(themeMode)
                    }
                    Widget.updateAll(applicationContext)
                    Toast.makeText(context, R.string.look_applied, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
        root.addView(apply, block(-2, 4))
    }


    private fun refresh() {
        live.isChecked = draft.live
        preview.background = rounded(preview.tone(attr.colorSurfaceContainerHighest), 28)
        if (draft.glass) Glass.backdrop(preview)
        (preview.background as? android.graphics.drawable.GradientDrawable)?.cornerRadius = px(28).toFloat()
        if (!draft.live) {
            outage = false
            scene?.resume(false)
            scene = null
        }
        val view = if (draft.live) scene ?: MeadowView(this, true).also { scene = it } else null
        previewContent.removeAllViews()
        while (preview.childCount > (if (view?.parent == preview) 1 else 0)) preview.removeViewAt(preview.childCount - 1)
        if (view != null) {
            if (view.parent == null) {
                preview.addView(view, FrameLayout.LayoutParams(-1, px(740), Gravity.CENTER))
                view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    val target = (v.width * 1000 / 480)
                    if (target > 0 && v.layoutParams.height != target) v.layoutParams = v.layoutParams.apply { height = target }
                }
            }
            configure(view)
            view.resume(true)
            val tint = View(this)
            val veil = if (draft.glass) style[GlassSetting.VEIL] else Look.MATERIAL_VEIL
            tint.setBackgroundColor(androidx.core.graphics.ColorUtils.setAlphaComponent(
                tint.tone(attr.colorSurface), veil * 255 / 100))
            preview.addView(tint, -1, -1)
            val controls = row()
            fun chip(label: Int, click: () -> Unit) {
                controls.addView(action(label).apply {
                    setPadding(px(6), 0, px(6), 0)
                    textSize = 12f
                    setOnClickListener { click() }
                }, weighted().apply { marginEnd = px(3) })
            }
            chip(if (night) R.string.scene_night else R.string.scene_day) { night = !night; refresh() }
            chip(if (outage) R.string.scene_off else R.string.scene_on) { outage = !outage; refresh() }
            chip(R.string.look_preview) { expand() }
            previewContent.addView(controls, block(-2).apply { setMargins(px(10), px(6), px(8), 0) })
        }
        val card = MaterialCardView(this)
        val content = row()
        val info = column()
        val ink = getColor(if (outage) R.color.power_off_on_container else R.color.power_on_on_container)
        fun line(label: Int, size: Int) = info.addView(caption(label, size, size > 16).apply { setTextColor(ink) })
        line(R.string.look_address, 13)
        line(if (outage) R.string.scene_off else R.string.look_power, 24)
        line(if (outage) R.string.look_return else R.string.look_until, 13)
        content.setPadding(px(16), px(10), px(6), px(10))
        content.addView(info, weighted())
        card.addView(content, -1, -2)
        card.radius = px(24).toFloat()
        card.strokeWidth = 0
        card.cardElevation = 0f
        Glass.tint(card, getColor(if (outage) R.color.power_off_container else R.color.power_on_container), draft.glass, style)
        previewContent.addView(card, block(-2).apply {
            setMargins(px(14), px(6), px(14), px(12))
        })
    }

    private fun configure(view: MeadowView) {
        view.forcedHour = if (night) 23f else 12f
    }

    private fun expand() {
        val view = MeadowView(this, true)
        configure(view)
        val dialog = Dialog(this, android.R.style.Theme_Material_NoActionBar)
        val frame = FrameLayout(this)
        frame.addView(view, -1, -1)
        frame.addView(action(R.string.look_close).apply { setOnClickListener { dialog.dismiss() } },
            FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = px(48) })
        dialog.setContentView(frame)
        dialog.setOnDismissListener { view.resume(false); full = null }
        dialog.show()
        view.resume(true)
        full = dialog
    }

    override fun onSaveInstanceState(out: Bundle) {
        out.putBoolean("glass", draft.glass)
        out.putBoolean("live", draft.live)
        out.putBoolean("night", night)
        out.putBoolean("outage", outage)
        super.onSaveInstanceState(out)
        out.putInt("themeMode", themeMode)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onPause() {
        scene?.resume(false)
        full?.dismiss()
        super.onPause()
    }
}
