package app.svitlograf.tv

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import app.svitlograf.Alarms
import app.svitlograf.AppLanguage
import app.svitlograf.BuildConfig
import app.svitlograf.KYIV
import app.svitlograf.Place
import app.svitlograf.Prefs
import app.svitlograf.QueueCatalog
import app.svitlograf.R
import app.svitlograf.Store
import app.svitlograf.Sync
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.text.Collator
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** TV settings: addresses and options on the left, the chosen one on the right. No widgets, no notifications. */
class TvSettingsActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var nav: LinearLayout
    private lateinit var pane: LinearLayout

    private sealed class Item {
        data class Address(val id: Int) : Item()
        data object Add : Item()
        data object Reminders : Item()
        data object Language : Item()
        data object About : Item()
    }
    private var selected: Item = Item.Reminders
    /** Region chips are shown only while picking; a set region collapses to one chip. */
    private var pickRegion = false
    /** Set while the pane is rebuilt, so focus falling onto the list doesn't switch items. */
    private var quiet = false

    override fun onCreate(savedInstanceState: Bundle?) {
        delegate.localNightMode = AppCompatDelegate.MODE_NIGHT_YES
        super.onCreate(savedInstanceState)
        setContentView(R.layout.tv_settings)
        prefs = Prefs(this)
        nav = findViewById(R.id.tv_nav)
        pane = findViewById(R.id.tv_pane)
        selected = Item.Address(prefs.places.firstOrNull { !it.configured }?.id ?: prefs.selectedPlace)
        buildNav(focus = true)
        showPane()
        // BACK closes an open region list before leaving settings.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (pickRegion) closeRegions() else { isEnabled = false; onBackPressedDispatcher.onBackPressed() }
            }
        })
    }

    // Left from the content goes back to the item it belongs to, not to whatever row is level with it.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val f = currentFocus
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT && f != null && isIn(f, pane)) {
            val next = f.focusSearch(View.FOCUS_LEFT)
            if (next == null || !isIn(next, pane)) {
                if (event.action == KeyEvent.ACTION_DOWN) nav.findViewWithTag<View>(selected)?.requestFocus()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isIn(v: View, parent: View): Boolean {
        var p: Any? = v
        while (p is View) { if (p == parent) return true; p = p.parent }
        return false
    }

    private fun lang(): String = AppLanguage.get(this).ifEmpty { resources.configuration.locales[0].language }

    private fun buildNav(focus: Boolean = false) {
        nav.removeAllViews()
        val feed = Store.load(this)
        prefs.places.forEach { p ->
            val sub = if (p.configured) {
                val r = QueueCatalog.name(feed, p.region, lang())
                "$r · ${getString(R.string.group_lower, p.group)}"
            } else getString(R.string.tv_not_set)
            addNav(Item.Address(p.id), R.drawable.ic_tv_place, p.displayName(this), sub)
        }
        if (prefs.places.size < Place.MAX) addNav(Item.Add, R.drawable.ic_add, getString(R.string.add_place), null)
        nav.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(16)) })
        addNav(Item.Reminders, R.drawable.ic_tv_bell, getString(R.string.section_reminders), getString(R.string.tv_minutes, prefs.minutesBefore))
        addNav(Item.Language, R.drawable.ic_tv_lang, getString(R.string.section_language), null)
        addNav(Item.About, R.drawable.ic_tv_info, getString(R.string.tv_about), BuildConfig.VERSION_NAME)
        if (focus) nav.findViewWithTag<View>(selected)?.requestFocus()
    }

    private fun addNav(item: Item, icon: Int, title: String, sub: String?) {
        val v = layoutInflater.inflate(R.layout.tv_nav_item, nav, false)
        v.tag = item
        v.findViewById<ImageView>(R.id.tv_nav_icon).setImageResource(icon)
        v.findViewById<TextView>(R.id.tv_nav_title).text = title
        v.findViewById<TextView>(R.id.tv_nav_sub).apply { text = sub; visibility = if (sub == null) View.GONE else View.VISIBLE }
        v.isActivated = item == selected
        // Moving through the list previews the item, as in the TV system settings.
        v.setOnFocusChangeListener { _, has -> if (has && !quiet && item != Item.Add && item != selected) select(item) }
        v.setOnClickListener {
            if (item == Item.Add) addPlace() else {
                select(item)
                firstFocusable(pane)?.requestFocus()
            }
        }
        nav.addView(v)
    }

    private fun select(item: Item) {
        selected = item
        pickRegion = false
        for (i in 0 until nav.childCount) nav.getChildAt(i).let { it.isActivated = it.tag == item }
        if (item is Item.Address) prefs.selectedPlace = item.id
        showPane()
    }

    private fun firstFocusable(g: ViewGroup): View? {
        for (i in 0 until g.childCount) {
            val c = g.getChildAt(i)
            if (c.visibility != View.VISIBLE) continue
            if (c is ViewGroup && c !is Chip && c !is MaterialButtonToggleGroup) firstFocusable(c)?.let { return it }
            if (c is MaterialButtonToggleGroup) return c.getChildAt(0)
            if (c.isFocusable) return c
        }
        return null
    }

    private fun showPane() {
        pane.removeAllViews()
        findViewById<ScrollView>(R.id.tv_pane_scroll).scrollTo(0, 0)
        when (val s = selected) {
            is Item.Address -> addressPane(prefs.place(s.id) ?: prefs.places.first())
            Item.Reminders -> remindersPane()
            Item.Language -> languagePane()
            Item.About -> aboutPane()
            Item.Add -> Unit
        }
    }

    private fun title(text: String) = pane.addView(TextView(this).apply {
        this.text = text
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineMedium)
        setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
    })

    private fun label(text: String, top: Int = 28) = pane.addView(TextView(this).apply {
        this.text = text
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
        setTextColor(color(androidx.appcompat.R.attr.colorPrimary))
        setPadding(0, dp(top), 0, dp(10))
    })

    private fun body(text: String, top: Int = 8) = pane.addView(TextView(this).apply {
        this.text = text
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
        setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant))
        setPadding(0, dp(top), 0, 0)
    })

    private fun chips(): ChipGroup = ChipGroup(this).apply {
        isSingleSelection = true
        isSelectionRequired = false
        chipSpacingHorizontal = dp(8); chipSpacingVertical = dp(8)
        pane.addView(this)
    }

    private fun chip(group: ChipGroup, text: String, checked: Boolean, tag: String? = null, onSame: () -> Unit = {}, onPick: () -> Unit) {
        val c = layoutInflater.inflate(R.layout.tv_chip, group, false) as Chip
        c.id = View.generateViewId()
        c.tag = tag
        c.text = text
        c.isChecked = checked
        // A single-select chip must stay picked; picking another rebuilds the pane.
        c.setOnClickListener {
            c.isChecked = true
            if (checked) onSame() else onPick()
        }
        group.addView(c)
    }

    private fun addressPane(p: Place) {
        title(p.displayName(this))

        val feed = Store.load(this)
        val regions = QueueCatalog.regions(feed, p.region)
        val region = regions.firstOrNull { it.id == p.region }
        label(getString(R.string.region))
        when {
            region != null && !pickRegion -> {
                // One chip for the set region; pressing it opens the full list.
                val g = chips()
                g.tag = "region"
                chip(g, region.name(lang()), true) {}
                g.getChildAt(0).setOnClickListener {
                    pickRegion = true
                    // quiet: rebuilding drops focus onto the first nav item, which must not select it
                    quiet = true
                    showPane()
                    pane.post { pane.findViewWithTag<View>("region:" + p.region)?.requestFocus(); quiet = false }
                }
            }
            else -> {
                val collator = Collator.getInstance(Locale.forLanguageTag(lang()))
                val g = chips()
                regions.sortedWith(compareBy(collator) { it.name(lang()) }).forEach { r ->
                    chip(g, r.name(lang()), r.id == p.region, "region:" + r.id, onSame = ::closeRegions) {
                        pickRegion = false
                        changed(p.copy(region = r.id, group = null), focusGroups = true)
                    }
                }
            }
        }

        if (region != null && !pickRegion) {
            label(getString(R.string.group))
            val g = chips()
            g.tag = "groups"
            QueueCatalog.groups(feed, p.region, p.group).forEach { gr -> chip(g, gr, gr == p.group) { changed(p.copy(group = gr)) } }
            body(getString(QueueCatalog.hint(feed, p)))
        }

        // Last, so DOWN never gets stuck in the text field on the way to the chips.
        label(getString(R.string.place_name))
        val til = layoutInflater.inflate(R.layout.tv_name_field, pane, false) as TextInputLayout
        val edit = til.findViewById<TextInputEditText>(R.id.tv_name)
        edit.setText(p.name)
        edit.setOnFocusChangeListener { _, has -> if (!has) saveName(p.id, edit.text.toString()) }
        edit.setOnEditorActionListener { v, _, _ -> saveName(p.id, v.text.toString()); false }
        pane.addView(til)

        if (prefs.places.size > 1) {
            val del = layoutInflater.inflate(R.layout.tv_outlined_button, pane, false) as MaterialButton
            del.text = getString(R.string.delete_place)
            del.setOnClickListener { confirmDelete(p) }
            pane.addView(del)
        }
    }

    private fun closeRegions() {
        pickRegion = false
        quiet = true
        showPane()
        pane.post { pane.findViewWithTag<ChipGroup>("region")?.getChildAt(0)?.requestFocus(); quiet = false }
    }

    private fun changed(p: Place, focusGroups: Boolean = false) {
        quiet = true
        prefs.updatePlace(p)
        Store.reseed(this, p)
        Sync.onSelection(this, p)
        Alarms.reschedule(this)
        buildNav()
        showPane()
        // Keep the remote where the user is: on the new region's groups, or on the picked chip.
        pane.post {
            val target = if (focusGroups) pane.findViewWithTag<ChipGroup>("groups")?.getChildAt(0) else null
            (target ?: pane.findFocusedChecked() ?: firstFocusable(pane))?.requestFocus()
            quiet = false
        }
    }

    private fun ViewGroup.findFocusedChecked(): View? {
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c is Chip && c.isChecked && c.parent == pane.findViewWithTag<ChipGroup>("groups")) return c
            if (c is ViewGroup) c.findFocusedChecked()?.let { return it }
        }
        return null
    }

    private fun saveName(id: Int, raw: String) {
        val p = prefs.place(id) ?: return
        val name = raw.trim()
        if (name == p.name) return
        prefs.updatePlace(p.copy(name = name))
        buildNav()
        (pane.getChildAt(0) as? TextView)?.text = prefs.place(id)?.displayName(this)
    }

    private fun addPlace() {
        if (prefs.places.size >= Place.MAX) return
        val p = prefs.addPlace()
        selected = Item.Address(p.id)
        prefs.selectedPlace = p.id
        buildNav(focus = true)
        showPane()
    }

    private fun confirmDelete(p: Place) {
        MaterialAlertDialogBuilder(this)
            .setMessage(getString(R.string.tv_delete_confirm, p.displayName(this)))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                prefs.deletePlace(p.id)
                Alarms.reschedule(this)
                selected = Item.Address(prefs.places.first().id)
                buildNav(focus = true)
                showPane()
            }
            .show()
    }

    private fun remindersPane() {
        title(getString(R.string.section_reminders))
        body(getString(R.string.tv_reminder_desc))
        label(getString(R.string.minutes_before))
        val options = listOf(5, 10, 15, 30, 60)
        val group = layoutInflater.inflate(R.layout.tv_toggle_group, pane, false) as MaterialButtonToggleGroup
        options.forEach { m -> group.addView(toggle(group, getString(R.string.tv_minutes, m), m)) }
        group.check(if (prefs.minutesBefore in options) prefs.minutesBefore else 15)
        group.addOnButtonCheckedListener { _, id, checked ->
            if (!checked || id == prefs.minutesBefore) return@addOnButtonCheckedListener
            prefs.minutesBefore = id
            Alarms.reschedule(this)
            buildNav()
        }
        pane.addView(group)
    }

    private fun languagePane() {
        title(getString(R.string.section_language))
        label(getString(R.string.tv_language_label))
        val langs = listOf("" to R.string.lang_system, "uk" to R.string.lang_uk, "en" to R.string.lang_en)
        val current = AppLanguage.get(this)
        val group = layoutInflater.inflate(R.layout.tv_toggle_group, pane, false) as MaterialButtonToggleGroup
        langs.forEachIndexed { i, (_, l) -> group.addView(toggle(group, getString(l), 100 + i)) }
        group.check(100 + langs.indexOfFirst { it.first == current }.coerceAtLeast(0))
        group.addOnButtonCheckedListener { _, id, checked ->
            if (checked && langs[id - 100].first != current) AppLanguage.set(this, langs[id - 100].first)
        }
        pane.addView(group)
    }

    private fun aboutPane() {
        title(getString(R.string.app_name))
        body(getString(R.string.footer_version, BuildConfig.VERSION_NAME))
        val f = prefs.fetchedAt
        val time = if (f == 0L) getString(R.string.footer_never)
        else LocalDateTime.ofInstant(Instant.ofEpochMilli(f), KYIV).format(DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag(lang())))
        body(getString(R.string.footer_updated, time))
        prefs.lastError?.let { body(getString(R.string.footer_error, it)) }
        body(getString(R.string.footer_source), 24)
        body(getString(R.string.privacy_policy) + ": beta.decadance.me/svitlograf/privacy.html", 24)
    }

    private fun toggle(parent: ViewGroup, text: String, id: Int): MaterialButton =
        (layoutInflater.inflate(R.layout.tv_toggle, parent, false) as MaterialButton).also { it.id = id; it.text = text }

    private fun color(attr: Int) = com.google.android.material.color.MaterialColors.getColor(pane, attr)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
