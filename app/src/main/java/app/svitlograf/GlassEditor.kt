package app.svitlograf

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import kotlin.math.roundToInt

internal class GlassEditor private constructor(
    private val home: HomeActivity,
    private val original: GlassStyle,
    private val preview: (GlassStyle) -> Unit
) {
    companion object {
        fun open(home: HomeActivity, style: GlassStyle, preview: (GlassStyle) -> Unit) {
            if (!BuildConfig.DEBUG || home.findViewById<View>(R.id.glass_editor) != null) return
            GlassEditor(home, style, preview).show()
        }
    }

    private val host = home.findViewById<FrameLayout>(android.R.id.content)
    private val panel = home.layoutInflater.inflate(R.layout.glass_editor, host, false)
    private val controls = panel.findViewById<LinearLayout>(R.id.glass_controls)
    private var current = original
    private var section = 0
    private val save = Runnable { current.save(home) }
    private fun dp(n: Int) = (n * home.resources.displayMetrics.density).roundToInt()

    private fun show() {
        val tabs = panel.findViewById<MaterialButtonToggleGroup>(R.id.glass_tabs)
        val titles = listOf(R.string.glass_title, R.string.glass_edge, R.string.glass_bar)
        titles.forEach { label ->
            val tab = home.layoutInflater.inflate(R.layout.item_toggle, tabs, false) as MaterialButton
            tab.id = View.generateViewId()
            tab.setText(label)
            // Share the row by label width, including localized navigation text.
            val lp = tab.layoutParams as LinearLayout.LayoutParams
            lp.weight = tab.paint.measureText(tab.text.toString()) + tab.paddingStart + tab.paddingEnd
            tabs.addView(tab)
            tab.setSingleLine(false)
            tab.ellipsize = null
        }
        tabs.check(tabs.getChildAt(0).id)
        tabs.addOnButtonCheckedListener { group, id, checked ->
            if (checked) {
                section = group.indexOfChild(group.findViewById(id))
                render()
            }
        }
        panel.isSaveFromParentEnabled = false
        val rail = home.findViewById<LinearLayout>(R.id.nav_tabs).orientation == LinearLayout.VERTICAL
        val nav = home.findViewById<View>(R.id.nav)
        val bars = ViewCompat.getRootWindowInsets(host)?.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val lp = panel.layoutParams as FrameLayout.LayoutParams
        val bottom = (bars?.bottom ?: 0) + if (rail) dp(12) else nav.height + dp(24)
        val left = (bars?.left ?: 0) + dp(8) + if (rail) nav.width else 0
        val right = (bars?.right ?: 0) + dp(8)
        val top = (bars?.top ?: 0) + dp(8)
        lp.setMargins(left, maxOf(top, (host.height - bottom) * 46 / 100), right, bottom)
        lp.width = minOf(dp(440), (host.width - left - right).coerceAtLeast(dp(240)))
        lp.gravity = android.view.Gravity.BOTTOM or android.view.Gravity.START
        lp.leftMargin += ((host.width - left - right - lp.width) / 2).coerceAtLeast(0)
        val compact = lp.width < dp(344) * home.resources.configuration.fontScale
        if (compact) {
            val done = panel.findViewById<MaterialButton>(R.id.glass_done)
            val actions = done.parent as LinearLayout
            val column = actions.parent as LinearLayout
            for (id in listOf(R.id.glass_copy, R.id.glass_import)) {
                actions.findViewById<MaterialButton>(id).apply {
                    setPaddingRelative(dp(2), paddingTop, dp(2), paddingBottom)
                    (layoutParams as LinearLayout.LayoutParams).weight = if (id == R.id.glass_copy) 1.35f else 1f
                }
            }
            actions.removeView(done)
            column.addView(done, LinearLayout.LayoutParams(-1, -2))
        }
        if (host.height - bottom - top < dp(360) || compact) lp.topMargin = top

        val back = home.onBackPressedDispatcher.addCallback(home) {
            remove()
            host.removeView(panel)
        }
        panel.findViewById<View>(R.id.glass_done).setOnClickListener { back.handleOnBackPressed() }
        panel.findViewById<View>(R.id.glass_copy).setOnClickListener {
            home.getSystemService(ClipboardManager::class.java).setPrimaryClip(
                ClipData.newPlainText(home.getString(R.string.glass_title), current.encode()))
            if (Build.VERSION.SDK_INT < 33) Toast.makeText(home, R.string.glass_copied, Toast.LENGTH_SHORT).show()
        }
        panel.findViewById<View>(R.id.glass_import).setOnClickListener { importCode() }
        panel.findViewById<View>(R.id.glass_more).setOnClickListener { more(it) }
        panel.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                v.removeCallbacks(save)
                save.run()
                back.remove()
            }
        })
        render()
        host.addView(panel)
    }

    private fun render() {
        controls.removeAllViews()
        panel.findViewById<View>(R.id.glass_scroll).scrollTo(0, 0)
        for (key in GlassSetting.entries.drop(section * 3).take(3)) {
            if (Build.VERSION.SDK_INT < 33 && (key == GlassSetting.BLUR || key == GlassSetting.BEND)) continue
            val row = home.layoutInflater.inflate(R.layout.glass_control, controls, false)
            row.findViewById<TextView>(R.id.glass_label).setText(key.label)
            val value = row.findViewById<TextView>(R.id.glass_value)
            val slider = row.findViewById<Slider>(R.id.glass_slider)
            slider.contentDescription = home.getString(key.label)
            slider.valueTo = key.limit.toFloat()
            slider.value = current[key].toFloat()
            fun showValue() {
                value.text = when (key) {
                    GlassSetting.WIDTH -> home.getString(R.string.glass_dp, current.width)
                    GlassSetting.BLUR -> home.getString(R.string.glass_dp, current[key].toFloat())
                    else -> home.getString(R.string.glass_percent, current[key])
                }
                ViewCompat.setStateDescription(slider, value.text)
            }
            showValue()
            slider.addOnChangeListener { _, progress, _ ->
                current = current.change(key, progress.roundToInt())
                showValue()
                preview(current)
                panel.removeCallbacks(save)
                panel.postDelayed(save, 250)
            }
            controls.addView(row)
        }
    }

    private fun replace(style: GlassStyle) {
        current = style
        panel.removeCallbacks(save)
        save.run()
        preview(current)
        render()
    }

    private fun more(anchor: View) {
        val menu = PopupMenu(home, anchor)
        menu.menu.add(R.string.glass_share).setOnMenuItemClickListener {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, current.encode())
            home.startActivity(Intent.createChooser(send, home.getString(R.string.glass_share)))
            true
        }
        menu.menu.add(R.string.glass_undo).setOnMenuItemClickListener { replace(original); true }
        menu.menu.add(R.string.glass_reset).setOnMenuItemClickListener { replace(GlassStyle()); true }
        menu.show()
    }

    private fun importCode() {
        val input = EditText(home).apply {
            hint = home.getString(R.string.glass_import_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            maxLines = 6
            filters = arrayOf(InputFilter.LengthFilter(513))
        }
        val dialog = MaterialAlertDialogBuilder(home)
            .setTitle(R.string.glass_import_title)
            .setView(FrameLayout(home).apply { setPadding(dp(24), 0, dp(24), 0); addView(input) })
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.glass_apply, null)
            .show()
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val style = GlassStyle.decode(input.text.toString())
            if (style == null) input.error = home.getString(R.string.glass_invalid)
            else {
                replace(style)
                dialog.dismiss()
            }
        }
    }
}
