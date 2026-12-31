package app.svitlograf

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.transition.TransitionManager
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.transition.MaterialSharedAxis
import java.text.Collator
import java.time.LocalDateTime
import kotlin.math.abs

/** First-run tour: what the app does, the first address, how to read it, widgets and reminders. Replayable from Settings. */
class OnboardingActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var stage: FrameLayout
    private lateinit var next: MaterialButton
    private lateinit var dots: LinearLayout
    private var page = 0
    private var regions: List<QueueCatalog.Region> = emptyList()
    private var addressFeed: Feed? = null

    private val previewOnly by lazy { BuildConfig.DEBUG && intent.getBooleanExtra("preview_new", false) }
    private var sample = Place(-1, "", null, null)
    private var sampleAddress = ""
    private var sampleMinutes = 15
    private var sampleLive = false
    private val place: Place get() = if (previewOnly) sample else prefs.place(prefs.selectedPlace) ?: prefs.places.first()
    private val d get() = resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()
    private fun attr(id: Int) = MaterialColors.getColor(this, id, 0)
    private fun lang() = resources.configuration.locales[0].language.let { if (it == "uk") "uk" else "en" }
    /** Someone updating from 1.x: an address is already set up. The tour then shows their settings as they are. */
    private val upgrade by lazy { !previewOnly && prefs.places.any { it.configured } }

    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (page == PAGES - 1) show(page, null) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)
        prefs = Prefs(this)
        if (previewOnly && savedInstanceState != null) with(savedInstanceState) {
            sample = Place(-1, getString("sampleName").orEmpty(), getString("sampleRegion"), getString("sampleGroup"))
            sampleAddress = getString("sampleAddress").orEmpty()
            sampleMinutes = getInt("sampleMinutes", 15)
            sampleLive = getBoolean("sampleLive")
        }
        stage = findViewById(R.id.onb_stage)
        next = findViewById(R.id.onb_next)
        dots = findViewById(R.id.onb_dots)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.onb_root)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            insets
        }
        if (!previewOnly && Store.load(this) == null) Sync.now(this)
        findViewById<View>(R.id.onb_skip).setOnClickListener { done() }
        next.setOnClickListener { if (page < PAGES - 1) show(page + 1, true) else done() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (page > 0) show(page - 1, false) else done() }
        })
        repeat(PAGES) { dots.addView(View(this), LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(6) }) }
        // Refresh availability after sync without replacing the saved selection.
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData("sync_now").observe(this) { infos ->
            if (page == 1 && infos.none { it.state == WorkInfo.State.RUNNING } && Store.load(this) !== addressFeed) show(1, null)
        }
        show(savedInstanceState?.getInt("page") ?: 0, null)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("page", page)
        if (previewOnly) {
            out.putString("sampleName", sample.name)
            out.putString("sampleRegion", sample.region)
            out.putString("sampleGroup", sample.group)
            out.putString("sampleAddress", sampleAddress)
            out.putInt("sampleMinutes", sampleMinutes)
            out.putBoolean("sampleLive", sampleLive)
        }
    }

    override fun onResume() {
        super.onResume()
        if (page == PAGES - 1 || page == 1 || page == 5) show(page, null)
    }

    private val swipe by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                val dx = e2.x - (e1?.x ?: return false)
                if (abs(vx) < 600 * d || abs(dx) < 60 * d || abs(vx) < abs(vy) * 1.5f) return false
                val rtl = stage.layoutDirection == View.LAYOUT_DIRECTION_RTL
                val forward = (dx < 0) != rtl
                if (forward && page < PAGES - 1) show(page + 1, true)
                else if (!forward && page > 0) show(page - 1, false)
                return true
            }
        })
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        swipe.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    private fun done() {
        stage.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.CONFIRM else android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        hideKeyboard()
        if (previewOnly) return finish()
        getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().putBoolean(DONE, true).apply()
        Widget.updateAll(this)
        finish()
    }

    private fun hideKeyboard() {
        currentFocus?.let {
            it.clearFocus()
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0)
        }
    }

    /** [forward] null redraws the page in place. */
    private fun show(i: Int, forward: Boolean?) {
        if (forward != null) {
            hideKeyboard()
            // A light tick on every page turn.
            stage.performHapticFeedback(if (Build.VERSION.SDK_INT >= 34) android.view.HapticFeedbackConstants.SEGMENT_TICK else android.view.HapticFeedbackConstants.CLOCK_TICK)
            TransitionManager.beginDelayedTransition(stage, MaterialSharedAxis(MaterialSharedAxis.X, forward).apply { duration = 380 })
        }
        page = i
        stage.removeAllViews()
        stage.addView(pageView(i))
        next.setText(if (i == PAGES - 1) R.string.onb_done else R.string.onb_next)
        findViewById<View>(R.id.onb_skip).visibility = if (i == PAGES - 1) View.INVISIBLE else View.VISIBLE
        val on = attr(androidx.appcompat.R.attr.colorPrimary)
        val off = attr(com.google.android.material.R.attr.colorOutlineVariant)
        for (k in 0 until dots.childCount) dots.getChildAt(k).apply {
            layoutParams = (layoutParams as LinearLayout.LayoutParams).apply { width = dp(if (k == i) 24 else 8) }
            background = GradientDrawable().apply { cornerRadius = 4 * d; setColor(if (k == i) on else off) }
        }
    }

    private fun pageView(i: Int): View {
        val v = layoutInflater.inflate(R.layout.onb_page, stage, false)
        val art = v.findViewById<FrameLayout>(R.id.onb_art)
        val title = v.findViewById<TextView>(R.id.onb_title)
        val body = v.findViewById<TextView>(R.id.onb_body)
        val extra = v.findViewById<LinearLayout>(R.id.onb_extra)
        when (i) {
            0 -> {
                art.addView(hero(), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)))
                title.setText(if (upgrade) R.string.onb_upgrade_title else R.string.onb_welcome_title)
                body.setText(if (upgrade) R.string.onb_upgrade_body else R.string.onb_welcome_body)
                extra.addView(callout(R.drawable.ic_v2_schedule, null, R.string.onb_w1, R.string.onb_w1_sub))
                extra.addView(callout(R.drawable.ic_v2_bolt, null, R.string.onb_w2, R.string.onb_w2_sub))
                extra.addView(callout(R.drawable.ic_v2_bell, null, R.string.onb_w3, R.string.onb_w3_sub))
                extra.addView(callout(R.drawable.ic_v2_places, null, R.string.onb_w4, R.string.onb_w4_sub))
                language(extra)
            }
            1 -> {
                art.addView(badge(R.drawable.ic_v2_places), FrameLayout.LayoutParams(dp(88), dp(88)))
                title.setText(R.string.onb_addr_title)
                body.setText(if (upgrade) R.string.onb_addr_body_upgrade else R.string.onb_addr_body)
                address(extra)
                exactAddress(extra)
            }
            2 -> {
                art.addView(preview(V2Widgets.Kind.STATUS, 330, 190))
                title.setText(R.string.onb_main_title)
                body.setText(R.string.onb_main_body)
                extra.addView(callout(R.drawable.ic_v2_bolt, null, R.string.onb_m1, R.string.onb_m1_sub))
                extra.addView(callout(R.drawable.ic_v2_timer, null, R.string.onb_m2, R.string.onb_m2_sub))
                extra.addView(callout(R.drawable.ic_v2_schedule, null, R.string.onb_m3, R.string.onb_m3_sub))
            }
            3 -> {
                art.addView(preview(V2Widgets.Kind.PLACES, 330, (if (previewOnly) 96 else (prefs.places.size.coerceIn(1, 4) * 62 + 16).coerceAtLeast(96))))
                title.setText(R.string.onb_tabs_title)
                body.setText(R.string.onb_tabs_body)
                extra.addView(callout(R.drawable.ic_v2_schedule, null, R.string.onb_t1, R.string.onb_t1_sub))
                extra.addView(callout(R.drawable.ic_v2_places, null, R.string.onb_t2, R.string.onb_t2_sub))
                extra.addView(callout(R.drawable.ic_v2_settings, null, R.string.onb_t3, R.string.onb_t3_sub))
            }
            4 -> {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val w = contentDp()
                row.addView(preview(V2Widgets.Kind.DAY, 160, 160, (w - 12) * 2 / 5))
                val nextWidth = if (resources.configuration.fontScale > 1.2f) 300 else 250
                row.addView(preview(V2Widgets.Kind.NEXT, nextWidth, 170, (w - 12) * 3 / 5).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginStart = dp(12)
                })
                art.addView(row)
                title.setText(R.string.onb_widgets_title)
                body.setText(R.string.onb_widgets_body)
                extra.addView(MaterialButton(this).apply {
                    minimumHeight = dp(56)
                    setText(R.string.onb_add_status)
                    setIconResource(R.drawable.ic_add)
                    onCommit { pinStatus() }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                extra.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    minimumHeight = dp(56)
                    setText(R.string.onb_all_widgets)
                    onCommit {
                        startActivity(Intent(this@OnboardingActivity, MainActivity::class.java)
                            .putExtra(MainActivity.EXTRA_PLACE, place.id).putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_WIDGETS))
                    }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            }
            5 -> {
                art.addView(lookBanner(), FrameLayout.LayoutParams(-1, dp(152)))
                title.setText(R.string.look_tour)
                body.setText(R.string.look_tour_free)
                extra.addView(callout(R.drawable.ic_v2_schedule, null, R.string.look_always, R.string.look_core))
                extra.addView(caption(R.string.look_ads, 15, true).apply { setPadding(0, dp(12), 0, dp(12)) })
                extra.addView(action(R.string.look_title).apply {
                    onCommit { startActivity(Intent(this@OnboardingActivity, AppearanceActivity::class.java)) }
                }, -1, -2)
            }
            else -> {
                art.addView(badge(R.drawable.ic_v2_bell), FrameLayout.LayoutParams(dp(88), dp(88)))
                title.setText(R.string.onb_final_title)
                body.text = getString(R.string.onb_rem_body, if (previewOnly) sampleMinutes else prefs.minutesBefore)
                reminders(extra)
            }
        }
        return v
    }

    private fun View.onCommit(action: () -> Unit) {
        setOnClickListener {
            if (previewOnly) android.widget.Toast.makeText(context, R.string.ui_preview_note, android.widget.Toast.LENGTH_SHORT).show()
            else action()
        }
    }

    private fun contentDp(): Int {
        val wDp = if (stage.width > 0) (stage.width / d).toInt() else minOf(resources.configuration.screenWidthDp, 560)
        return (wDp.coerceAtMost(560) - 48).coerceAtLeast(240)
    }

    // --- pieces ---

    /** The app's cookie badge on two soft rings. */
    private fun hero(): View {
        val box = FrameLayout(this)
        val ring = { size: Int, alpha: Int ->
            View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(attr(com.google.android.material.R.attr.colorPrimaryContainer))
                    this.alpha = alpha
                }
            }.also { box.addView(it, FrameLayout.LayoutParams(dp(size), dp(size), Gravity.CENTER)) }
        }
        ring(250, 70); ring(196, 140)
        box.addView(CookieView(this).apply { set(getColor(R.color.power_on_on_container), getColor(R.color.power_on_container), false) },
            FrameLayout.LayoutParams(dp(150), dp(150), Gravity.CENTER))
        return box
    }

    private fun badge(icon: Int) = FrameLayout(this).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(attr(com.google.android.material.R.attr.colorPrimaryContainer)) }
        addView(ImageView(this@OnboardingActivity).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(attr(com.google.android.material.R.attr.colorOnPrimaryContainer))
        }, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))
    }

    /** One explained point: an icon or a number in a tonal circle, a title and a line under it. */
    private fun callout(icon: Int, number: String?, title: Int, sub: Int): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(8))
        }
        val circle = FrameLayout(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(attr(com.google.android.material.R.attr.colorSecondaryContainer)) }
            val fg = attr(com.google.android.material.R.attr.colorOnSecondaryContainer)
            if (number != null) addView(TextView(this@OnboardingActivity).apply {
                text = number; setTextAppearance(R.style.Type_TitleMedium); setTextColor(fg); gravity = Gravity.CENTER
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            else addView(ImageView(this@OnboardingActivity).apply { setImageResource(icon); imageTintList = ColorStateList.valueOf(fg) },
                FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        }
        row.addView(circle, LinearLayout.LayoutParams(dp(40), dp(40)))
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@OnboardingActivity).apply { setText(title); setTextAppearance(R.style.Type_TitleMedium); setTextColor(attr(com.google.android.material.R.attr.colorOnSurface)) })
            addView(TextView(this@OnboardingActivity).apply { setText(sub); setTextAppearance(R.style.Type_BodyMedium); setTextColor(attr(com.google.android.material.R.attr.colorOnSurfaceVariant)) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(16) })
        return row
    }

    /**
     * A live 2.0 widget for the current address, scaled to [boxDp] wide. Laid out at [wDp]×[hDp] but never shorter than
     * its content, measured, so nothing is clipped at any font scale. Taps stay on the page.
     */
    private fun preview(kind: V2Widgets.Kind, wDp: Int, hDp: Int, boxDp: Int = contentDp()): View {
        val scale = (boxDp.toFloat() / wDp).coerceAtMost(1.55f)
        val outer = FrameLayout(this)
        val inner = FrameLayout(this)
        var h = dp(hDp)
        runCatching {
            val shown = if (previewOnly && sample.name.isBlank())
                sample.copy(name = getString(R.string.place_default, 1)) else place
            val rv = V2Widgets.build(this, kind, shown, wDp, hDp, LocalDateTime.now(KYIV), prefs, Store.load(this), 0,
                previewPlaces = if (previewOnly) listOf(shown) else null)
            val content = rv.apply(applicationContext, inner)
            content.measure(View.MeasureSpec.makeMeasureSpec(dp(wDp), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            h = maxOf(h, content.measuredHeight)
            inner.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        inner.pivotX = 0f; inner.pivotY = 0f; inner.scaleX = scale; inner.scaleY = scale
        outer.addView(inner, FrameLayout.LayoutParams(dp(wDp), h))
        val pw = (dp(wDp) * scale).toInt()
        val ph = (h * scale).toInt()
        outer.layoutParams = if (boxDp < contentDp()) {
            LinearLayout.LayoutParams(pw, ph)
        } else {
            FrameLayout.LayoutParams(pw, ph, Gravity.CENTER_HORIZONTAL)
        }
        outer.addView(View(this).apply { isClickable = true }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        return outer
    }

    // --- page 2: the first address ---

    private fun address(extra: LinearLayout) {
        val v = layoutInflater.inflate(R.layout.onb_address, extra, false)
        extra.addView(v)
        val p = place
        val feed = Store.load(this)
        val lang = lang()
        val collator = Collator.getInstance(resources.configuration.locales[0])
        addressFeed = feed
        regions = QueueCatalog.regions(feed, p.region).sortedWith(compareBy(collator) { it.name(lang) })

        v.findViewById<TextInputEditText>(R.id.onb_name).apply {
            setText(p.name)
            fun save() {
                val n = text.toString().trim()
                if (n == place.name) return
                if (previewOnly) { sample = sample.copy(name = n); return }
                prefs.updatePlace(place.copy(name = n))
                Widget.updateAll(this@OnboardingActivity); Shortcuts.update(this@OnboardingActivity); Live.refresh(this@OnboardingActivity)
            }
            setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_DONE) { save(); hideKeyboard() }; false }
            setOnFocusChangeListener { _, has -> if (!has) save() }
        }
        val region = regions.firstOrNull { it.id == p.region }
        val regionView = v.findViewById<MaterialAutoCompleteTextView>(R.id.onb_region)
        regionView.setAdapter(ArrayAdapter(this, android.R.layout.simple_list_item_1, regions.map { it.name(lang) }))
        regionView.setText(region?.name(lang).orEmpty(), false)
        v.findViewById<View>(R.id.onb_region_layout).isEnabled = regions.isNotEmpty()
        regionView.setOnItemClickListener { _, _, pos, _ ->
            val r = regions.getOrNull(pos) ?: return@setOnItemClickListener
            if (r.id != place.region) changed(place.copy(region = r.id, group = null))
            show(1, null)
        }

        val groups = v.findViewById<ChipGroup>(R.id.onb_groups)
        listOf(R.id.onb_group_title, R.id.onb_group_hint, R.id.onb_groups).forEach { v.findViewById<View>(it).visibility = if (region != null) View.VISIBLE else View.GONE }
        v.findViewById<TextView>(R.id.onb_group_hint).setText(QueueCatalog.hint(feed, p))
        QueueCatalog.groups(feed, p.region, p.group).forEach { g ->
            groups.addView((layoutInflater.inflate(R.layout.item_chip, groups, false) as Chip).apply {
                id = View.generateViewId(); text = g; tag = g; isChecked = g == p.group
            })
        }
        groups.setOnCheckedStateChangeListener { group, ids ->
            val g = ids.firstOrNull()?.let { group.findViewById<Chip>(it).tag as String }
            if (g != place.group) {
                changed(place.copy(group = g))
                v.findViewById<TextView>(R.id.onb_group_hint).setText(QueueCatalog.hint(feed, place))
                showResult(v)
            }
        }
        if (feed == null) {
            label(extra, R.string.group_offline, 8)
            extra.addView(MaterialButton(this).apply {
                setText(R.string.retry)
                onCommit { Sync.now(this@OnboardingActivity) }
            })
        }
        if (region != null) {
            extra.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                setText(R.string.group_help)
                onCommit { groupHelp(region.id) }
            })
        }
        showResult(v)
    }

    private fun groupHelp(region: String) {
        val actions = linkedMapOf<Int, () -> Unit>()
        if (Dtek.Site.of(region) != null) actions[R.string.onb_dtek_button] = {
            startActivity(Intent(this, AddressActivity::class.java).putExtra(AddressActivity.EXTRA_PLACE, place.id))
        }
        actions[R.string.group_map] = {
            com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setMessage(R.string.group_info)
                .setPositiveButton(R.string.sb_map) { _, _ ->
                    startActivity(Intent(this, MainActivity::class.java).setAction(Shortcuts.ACTION_MAP)
                        .putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_PLACE))
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        operatorSite(region)?.let { url ->
            actions[R.string.group_site] = {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                    .onFailure { android.widget.Toast.makeText(this, url, android.widget.Toast.LENGTH_LONG).show() }
            }
        }
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle(R.string.group_help)
            .setItems(actions.keys.map { getString(it) }.toTypedArray()) { _, index -> actions.values.elementAt(index)() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Why the exact address matters, and the way to the picker (DTEK regions, or no region yet). */
    private fun exactAddress(extra: LinearLayout) {
        val p = place
        if (p.region != null && Dtek.Site.of(p.region) == null) return
        extra.addView(callout(R.drawable.ic_v2_bolt, null, R.string.onb_dtek_title, R.string.onb_dtek_sub).apply { setPadding(0, dp(20), 0, dp(8)) })
        extra.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = R.id.onb_address_button
            isSingleLine = false
            ellipsize = null
            maxLines = Int.MAX_VALUE
            minHeight = dp(56)
            setPaddingRelative(dp(18), dp(13), dp(18), dp(13))
            gravity = Gravity.CENTER
            text = (if (previewOnly) sampleAddress.takeIf { it.isNotBlank() } else p.address?.label()) ?: getString(R.string.onb_dtek_button)
            setOnClickListener {
                if (previewOnly) {
                    val field = android.widget.EditText(context).apply {
                        setText(sampleAddress.ifBlank { getString(R.string.ui_address_example) })
                        setPadding(dp(24), dp(12), dp(24), dp(12))
                    }
                    com.google.android.material.dialog.MaterialAlertDialogBuilder(context)
                        .setTitle(R.string.ui_sample).setView(field)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            val label = field.text.toString().trim()
                            sampleAddress = label
                            text = if (label.isBlank()) getString(R.string.onb_dtek_button) else label
                        }.setNegativeButton(android.R.string.cancel, null).show()
                    return@setOnClickListener
                }
                startActivity(Intent(this@OnboardingActivity, AddressActivity::class.java).putExtra(AddressActivity.EXTRA_PLACE, place.id))
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** Once region and queue are set: a line saying so and the live status card for this address. */
    private fun showResult(v: View) {
        val box = v.findViewById<LinearLayout>(R.id.onb_result)
        box.removeAllViews()
        if (!place.configured) return
        box.addView(TextView(this).apply {
            setText(R.string.onb_addr_ready)
            setTextAppearance(R.style.Type_TitleSmall)
            setTextColor(attr(androidx.appcompat.R.attr.colorPrimary))
            setPadding(0, 0, 0, dp(10))
        })
        box.addView(preview(V2Widgets.Kind.STATUS, 330, 170))
    }

    private fun changed(p: Place) {
        if (previewOnly) { sample = p; return }
        prefs.updatePlace(p)
        Store.reseed(this, p)
        if (p.region == Volyn.ID && System.currentTimeMillis() - prefs.volynFetchedAt > 15 * 60_000) Sync.now(this)
        Widget.updateAll(this)
        Live.refresh(this)
        Shortcuts.update(this)
        Alarms.reschedule(this)
    }

    // --- page 5: widgets ---

    private fun pinStatus() {
        val mgr = getSystemService(AppWidgetManager::class.java)
        if (!mgr.isRequestPinAppWidgetSupported) { Toast.makeText(this, R.string.add_widget_manual, Toast.LENGTH_LONG).show(); return }
        val p = place
        val callback = PendingIntent.getBroadcast(
            this, 5000 + p.id,
            Intent(this, Widget::class.java).setAction(Widget.ACTION_PINNED).putExtra(Widget.EXTRA_PLACE, p.id),
            (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0) or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val extras = Bundle().apply {
            putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, V2Widgets.preview(this@OnboardingActivity, p, V2Widgets.Kind.STATUS, LocalDateTime.now(KYIV)))
        }
        mgr.requestPinAppWidget(ComponentName(this, WidgetStatus::class.java), extras, callback)
    }

    // --- page 6: reminders ---

    private fun reminders(extra: LinearLayout) {
        extra.addView(TextView(this).apply {
            setText(R.string.onb_rem_minutes)
            setTextAppearance(R.style.Type_TitleMedium)
            setTextColor(attr(com.google.android.material.R.attr.colorOnSurface))
        })
        val minutes = MaterialButtonToggleGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        val minuteIds = mutableMapOf<Int, Int>()
        listOf(5, 10, 15, 30, 60).forEach { m ->
            val vid = View.generateViewId()
            minuteIds[m] = vid
            minutes.addView((layoutInflater.inflate(R.layout.item_toggle, minutes, false) as MaterialButton).apply { id = vid; tag = m; text = getString(R.string.minutes_fmt, m) })
        }
        val curMin = if (previewOnly) sampleMinutes else if (prefs.minutesBefore in minuteIds) prefs.minutesBefore else 15
        minuteIds[curMin]?.let { minutes.check(it) }
        minutes.addOnButtonCheckedListener { g, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            val m = g.findViewById<View>(id)?.tag as? Int ?: return@addOnButtonCheckedListener
            if (previewOnly) {
                sampleMinutes = m
                stage.getChildAt(0)?.findViewById<TextView>(R.id.onb_body)?.text = getString(R.string.onb_rem_body, m)
                return@addOnButtonCheckedListener
            }
            if (m == prefs.minutesBefore) return@addOnButtonCheckedListener
            prefs.minutesBefore = m
            Alarms.reschedule(this)
            (stage.getChildAt(0)?.findViewById<TextView>(R.id.onb_body))?.text = getString(R.string.onb_rem_body, m)
        }
        extra.addView(minutes, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })

        val needNotif = Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        val needExact = !Alarms.canExact(this)
        val gap = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
        if (needNotif) extra.addView(MaterialButton(this).apply {
            minimumHeight = dp(56)
            setText(R.string.allow_notifications); setIconResource(R.drawable.ic_v2_bell)
            onCommit { askNotif.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }, LinearLayout.LayoutParams(gap).apply { topMargin = dp(24) })
        if (needExact && Build.VERSION.SDK_INT >= 31) extra.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            minimumHeight = dp(56)
            setText(R.string.allow_exact)
            onCommit { runCatching { startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:$packageName".toUri())) } }
        }, LinearLayout.LayoutParams(gap).apply { if (!needNotif) topMargin = dp(24) })
        if (!needNotif && !needExact) extra.addView(callout(R.drawable.ic_v2_bell, null, R.string.onb_rem_ok, R.string.onb_rem_ok_sub).apply { setPadding(0, dp(24), 0, 0) })
        live(extra)
        theme(extra)
    }

    private fun label(extra: LinearLayout, text: Int, top: Int) = extra.addView(TextView(this).apply {
        setText(text)
        setTextAppearance(R.style.Type_TitleMedium)
        setTextColor(attr(com.google.android.material.R.attr.colorOnSurface))
        setPadding(0, dp(top), 0, dp(10))
    })

    private fun toggles(labels: List<Int>, checked: Int, onPick: (Int) -> Unit): MaterialButtonToggleGroup {
        val g = MaterialButtonToggleGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        val ids = labels.mapIndexed { i, l ->
            View.generateViewId().also { vid ->
                g.addView((layoutInflater.inflate(R.layout.item_toggle, g, false) as MaterialButton).apply { id = vid; tag = i; setText(l) })
            }
        }
        g.fitLabels()
        ids.getOrNull(checked)?.let { g.check(it) }
        g.addOnButtonCheckedListener { grp, id, on ->
            if (!on) return@addOnButtonCheckedListener
            val idx = grp.findViewById<View>(id)?.tag as? Int ?: return@addOnButtonCheckedListener
            if (idx != checked) onPick(idx)
        }
        return g
    }

    /** Page 1: the language, first thing, so the rest reads right. */
    private fun language(extra: LinearLayout) {
        label(extra, R.string.section_language, 20)
        val tags = listOf("", "uk", "en")
        val current = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')
        extra.addView(toggles(listOf(R.string.lang_system, R.string.lang_uk, R.string.lang_en), tags.indexOf(current).coerceAtLeast(0)) {
            if (!previewOnly) AppLanguage.set(this, tags[it])
        })
    }

    private fun theme(extra: LinearLayout) {
        label(extra, R.string.onb_theme, 24)
        val modes = listOf(
            androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
            androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO,
            androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES,
        )
        val sp = getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        val cur = modes.indexOf(sp.getInt(App.THEME_KEY, modes[0])).coerceAtLeast(0)
        extra.addView(toggles(listOf(R.string.v2_theme_system, R.string.v2_theme_light, R.string.v2_theme_dark), cur) {
            if (previewOnly) return@toggles
            sp.edit().putInt(App.THEME_KEY, modes[it]).apply()
            androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(modes[it])
        })
    }

    private fun live(extra: LinearLayout) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(24), 0, 0) }
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@OnboardingActivity).apply { setText(R.string.onb_live); setTextAppearance(R.style.Type_TitleMedium); setTextColor(attr(com.google.android.material.R.attr.colorOnSurface)) })
            addView(TextView(this@OnboardingActivity).apply { setText(R.string.onb_live_sub); setTextAppearance(R.style.Type_BodyMedium); setTextColor(attr(com.google.android.material.R.attr.colorOnSurfaceVariant)) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(16) })
        row.addView(com.google.android.material.materialswitch.MaterialSwitch(this).apply {
            isChecked = if (previewOnly) sampleLive else prefs.liveUpdates
            setOnCheckedChangeListener { _, c ->
                if (previewOnly) { sampleLive = c; return@setOnCheckedChangeListener }
                if (c == prefs.liveUpdates) return@setOnCheckedChangeListener
                prefs.liveUpdates = c
                Live.refresh(this@OnboardingActivity)
                Alarms.reschedule(this@OnboardingActivity)
                if (c && Build.VERSION.SDK_INT >= 36 && !Live.canPromote(this@OnboardingActivity)) runCatching {
                    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                }
            }
        })
        extra.addView(row)
    }

    companion object {
        /** A 2.0 key of its own: an earlier test build's flag must not skip the tour. */
        const val DONE = "onboarding_v2_done"
        private const val PAGES = 7
    }
}
