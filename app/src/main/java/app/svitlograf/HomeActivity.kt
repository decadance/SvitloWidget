package app.svitlograf

import androidx.core.view.doOnPreDraw

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.net.toUri
import com.google.android.material.materialswitch.MaterialSwitch
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.view.updateLayoutParams
import androidx.work.WorkInfo
import androidx.work.WorkManager
import android.view.HapticFeedbackConstants
import android.view.animation.PathInterpolator
import androidx.appcompat.widget.TooltipCompat
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.transition.ChangeBounds
import androidx.transition.TransitionManager
import com.google.android.material.behavior.HideBottomViewOnScrollBehavior
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.loadingindicator.LoadingIndicator
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.android.material.snackbar.Snackbar
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** 2.0: the full schedule inside the app. Now / Schedule / Addresses; Settings is the old screen. */
class HomeActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private val sp: SharedPreferences by lazy { getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE) }
    companion object {
    }
    /** Play build only; null in the GitHub build. */
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { render(); handler.postDelayed(this, 15_000) }
    }
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key in setOf("fetched_at", "last_error", "places", "selected_place") || key?.startsWith("sb_") == true || key?.startsWith("dtek_") == true) runOnUiThread {
            if (!isFinishing && !isDestroyed) render()
        }
    }
    private var page = R.id.nav_now
    /** An address just added from the Addresses tab: dropped on return if it was left empty. */
    private var pendingNew = -1
    private val askNotif = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { render() }
    private fun needNotif() = Build.VERSION.SDK_INT >= 33 &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    private var dialTomorrow = false
    private var schedTomorrow = false
    private val hm = DateTimeFormatter.ofPattern("HH:mm")
    private var lastUpcomingSig = ""
    private var factBg: GradientDrawable? = null

    private val place: Place get() = prefs.place(prefs.selectedPlace) ?: prefs.places.first().also { prefs.selectedPlace = it.id }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val opened = Diagnostics.clock()
        val finishTrace = CloudReports.beginHomeDraw(applicationContext)
        setContentView(R.layout.activity_home)
        window.decorView.doOnPreDraw {
            window.decorView.post {
                finishTrace?.invoke()
                Diagnostics.event(applicationContext, Diagnostics.Stage.HOME_DRAW, Diagnostics.Code.OK,
                    start = opened, value = Diagnostics.clock() - android.os.Process.getStartElapsedRealtime())
            }
        }
        prefs = Prefs(this)
        Notifier.createChannels(this)
        Sync.schedulePeriodic(this)
        if (Store.load(this) == null) Sync.now(this)
        selectFromIntent(intent)
        savedInstanceState?.let { page = it.getInt("page", page); dialTomorrow = it.getBoolean("dial"); schedTomorrow = it.getBoolean("sched"); pendingNew = it.getInt("new", -1) }

        val isRail = findViewById<LinearLayout>(R.id.nav_tabs).orientation == LinearLayout.VERTICAL
        val nav = findViewById<View>(R.id.nav)
        // Root and navigation change view types at 600dp. The selected page is saved separately.
        findViewById<View>(R.id.root).isSaveEnabled = false
        nav.isSaveFromParentEnabled = false
        val pages = findViewById<EdgePages>(R.id.pages)
        if (isRail) {
            ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { root, insets ->
                val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
                root.updatePadding(left = bars.left, right = bars.right)
                nav.updatePadding(top = bars.top + (16 * resources.displayMetrics.density).toInt(), bottom = bars.bottom + (16 * resources.displayMetrics.density).toInt())
                pages.updatePadding(top = bars.top, bottom = bars.bottom)
                insets
            }
        } else {
            pages.follow(nav)
            val initialBottom = (nav.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
            ViewCompat.setOnApplyWindowInsetsListener(nav) { v, insets ->
                val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
                val lp = v.layoutParams as ViewGroup.MarginLayoutParams
                val bottom = initialBottom + bars.bottom
                if (lp.bottomMargin != bottom || lp.leftMargin != bars.left || lp.rightMargin != bars.right) {
                    lp.setMargins(bars.left, lp.topMargin, bars.right, bottom)
                    v.layoutParams = lp
                }
                insets
            }
            ViewCompat.setOnApplyWindowInsetsListener(pages) { v, insets ->
                val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
                v.updatePadding(left = bars.left, right = bars.right)
                for (id in intArrayOf(R.id.page_now, R.id.page_settings, R.id.places_scroll, R.id.page_schedule)) {
                    findViewById<View>(id).updatePadding(top = bars.top)
                }
                pages.setBars(bars.top, bars.bottom)
                insets
            }
        }

        if (glass) {
            glassStyle = GlassStyle.load(this)
            val root = findViewById<ViewGroup>(R.id.root)
            Glass.install(root, nav, isRail, glassStyle)
            if (!isRail && Build.VERSION.SDK_INT >= 33) pages.takeBackdrop(root)
            pages.glassStyle = glassStyle
        }
        if (Look.load(this).live) {
            if (isRail) protectWideCaptions()
            meadow = MeadowView(this).also {
                it.veil = if (glass) glassStyle[GlassSetting.VEIL] else Look.MATERIAL_VEIL
                pages.addView(it, 0, FrameLayout.LayoutParams(-1, -1))
            }
        }
        pages.bind(
            listOf(R.id.page_now, R.id.page_schedule, R.id.page_places, R.id.page_settings),
            prepare = { render(tabs[it].first) },
            select = { selectTab(tabs[it].first) }
        )
        setupNav()
        if (BuildConfig.DEBUG) layoutInflater.inflate(R.layout.settings_tools, findViewById<LinearLayout>(R.id.settings_body), true)
        setupSettings()
        settings = SettingsMenu(this, ::openMode)
        settings.show(savedInstanceState?.getInt("settingsPanel") ?: R.id.settings_index)
        show(page)

        findViewById<MaterialButton>(R.id.btn_refresh).setOnClickListener {
            Sync.now(this)
            Snackbar.make(findViewById(R.id.pages), R.string.refreshing, Snackbar.LENGTH_SHORT).apply {
                if (!isRail) setAnchorView(nav)
            }.show()
        }
        findViewById<MaterialButton>(R.id.btn_all).setOnClickListener { selectTab(R.id.nav_schedule) }
        findViewById<MaterialButton>(R.id.hero_share).setOnClickListener { share() }
        findViewById<MaterialCardView>(R.id.hero).setOnClickListener { if (!place.configured) openPlace(place.id) }
        findViewById<MaterialButton>(R.id.btn_add_widget).setOnClickListener { openMode(MainActivity.MODE_WIDGETS) }
        findViewById<MaterialButtonToggleGroup>(R.id.dial_days).apply {
            check(if (dialTomorrow) R.id.dial_tomorrow else R.id.dial_today)
            addOnButtonCheckedListener { _, id, checked -> if (checked) { dialTomorrow = id == R.id.dial_tomorrow; render() } }
        }
        findViewById<MaterialButtonToggleGroup>(R.id.sch_days).apply {
            check(if (schedTomorrow) R.id.sch_tomorrow else R.id.sch_today)
            addOnButtonCheckedListener { _, id, checked -> if (checked) { schedTomorrow = id == R.id.sch_tomorrow; render() } }
        }
        findViewById<View>(R.id.fab_add).setOnClickListener {
            if (prefs.places.size >= Place.MAX) return@setOnClickListener
            val p = prefs.addPlace()
            prefs.selectedPlace = p.id
            pendingNew = p.id
            openPlace(p.id)
        }

        findViewById<View>(R.id.set_tour).setOnClickListener { startActivity(Intent(this, OnboardingActivity::class.java)) }
        if (savedInstanceState == null) maybeOnboard(intent)

        val loading = findViewById<LoadingIndicator>(R.id.loading)
        var shownAt = 0L
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData("sync_now").observe(this) { infos ->
            if (infos.any { it.state == WorkInfo.State.RUNNING }) {
                if (loading.visibility != View.VISIBLE) { shownAt = SystemClock.uptimeMillis(); loading.visibility = View.VISIBLE }
            } else if (loading.visibility == View.VISIBLE) {
                loading.postDelayed({ loading.visibility = View.GONE }, (900 - (SystemClock.uptimeMillis() - shownAt)).coerceAtLeast(0))
            }
        }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("settingsPanel", settings.current)
        out.putInt("page", page); out.putBoolean("dial", dialTomorrow); out.putBoolean("sched", schedTomorrow); out.putInt("new", pendingNew)
    }

    /** The first open of 2.0, for everyone: new users and people updating from 1.x (whose settings it shows, not resets). Debug builds: `--ez onboarding true`. */
    private fun maybeOnboard(intent: Intent?) {
        val forced = BuildConfig.DEBUG && intent?.getBooleanExtra("onboarding", false) == true
        if (!forced && sp.getBoolean(OnboardingActivity.DONE, false)) return
        startActivity(Intent(this, OnboardingActivity::class.java))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        maybeOnboard(intent)
        selectFromIntent(intent)
        selectTab(R.id.nav_now)
        render()
    }

    override fun onResume() {
        super.onResume()
        if (lookChanged()) {
            recreate()
            return
        }
        settings.refresh()
        meadow?.resume(true)
        prefs.place(pendingNew)?.let { p ->
            if (!p.configured && p.name.isBlank() && prefs.places.size > 1) removePlace(p.id)
        }
        pendingNew = -1
        sp.registerOnSharedPreferenceChangeListener(listener)
        handler.post(tick)
        Dtek.onOpen(applicationContext)
    }

    internal var diagnosticSample: FrameSample? = null

    override fun onPause() {
        diagnosticSample?.finish()
        powerTest?.stop()
        meadowDialog?.dismiss()
        meadow?.resume(false)
        super.onPause()
        handler.removeCallbacks(syncAppearance)
        sp.unregisterOnSharedPreferenceChangeListener(listener)
        handler.removeCallbacks(tick)
    }

    private fun selectFromIntent(intent: Intent?) {
        val id = intent?.getIntExtra(MainActivity.EXTRA_PLACE, -1) ?: -1
        if (id > 0 && prefs.place(id) != null) prefs.selectedPlace = id
    }

    // --- floating navigation ---

    private val tabs = listOf(
        Triple(R.id.nav_now, R.drawable.ic_v2_bolt, R.string.nav_now),
        Triple(R.id.nav_schedule, R.drawable.ic_v2_schedule, R.string.nav_schedule),
        Triple(R.id.nav_places, R.drawable.ic_v2_places, R.string.nav_places),
        Triple(R.id.nav_settings, R.drawable.ic_v2_settings, R.string.nav_settings),
    )
    /** Icons only: at large font sizes, or when the labelled pill would not fit the screen. */
    private var iconOnly = false
    private fun protectWideCaptions() {
        val surface = ColorUtils.setAlphaComponent(attr(com.google.android.material.R.attr.colorSurface), 218)
        val d = resources.displayMetrics.density
        for (id in intArrayOf(R.id.footer, R.id.places_hint)) {
            findViewById<TextView>(id).apply {
                background = GradientDrawable().apply {
                    cornerRadius = 18f * d
                    setColor(surface)
                }
                val h = (16 * d).toInt()
                val v = (12 * d).toInt()
                setPadding(h, v, h, v)
            }
        }
        findViewById<MaterialButton>(R.id.btn_all).backgroundTintList = ColorStateList.valueOf(surface)
    }

    private val isRail: Boolean get() = findViewById<LinearLayout>(R.id.nav_tabs).orientation == LinearLayout.VERTICAL

    @Suppress("UNCHECKED_CAST")
    private val navBehavior get() = (findViewById<View>(R.id.nav).layoutParams as? CoordinatorLayout.LayoutParams)?.behavior as? HideBottomViewOnScrollBehavior<View>

    private fun setupNav() {
        val d = resources.displayMetrics.density
        val box = findViewById<LinearLayout>(R.id.nav_tabs)
        if (isRail) {
            val rail = findViewById<View>(R.id.nav)
            tabs.forEach { (id, icon, label) ->
                val item = LinearLayout(this).apply {
                    this.id = id
                    orientation = LinearLayout.VERTICAL
                    gravity = android.view.Gravity.CENTER_HORIZONTAL
                    isClickable = true
                    isFocusable = true
                    contentDescription = getString(label)
                    TooltipCompat.setTooltipText(this, getString(label))
                    setPadding(0, (8 * d).toInt(), 0, (8 * d).toInt())
                    setOnClickListener { if (page != id) selectTab(id) }
                    val pill = FrameLayout(this@HomeActivity).apply {
                        tag = "pill"
                        addView(android.widget.ImageView(this@HomeActivity).apply {
                            tag = "icon"
                            setImageResource(icon)
                        }, FrameLayout.LayoutParams((24 * d).toInt(), (24 * d).toInt(), android.view.Gravity.CENTER))
                    }
                    addView(pill, LinearLayout.LayoutParams((56 * d).toInt(), (32 * d).toInt()))
                    addView(TextView(this@HomeActivity).apply {
                        tag = "label"
                        text = getString(label)
                        gravity = android.view.Gravity.CENTER
                        setTextAppearance(R.style.Type_LabelSmall)
                        val needed = paint.measureText(text.toString()).toInt() + px(8)
                        rail.layoutParams.width = maxOf(rail.layoutParams.width, needed.coerceAtMost(px(144)))
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (4 * d).toInt() })
                }
                box.addView(item, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = (8 * d).toInt()
                })
            }
            styleTabs(false)
            return
        }
        iconOnly = resources.configuration.fontScale >= 1.3f
        tabs.forEach { (id, icon, label) ->
            box.addView(MaterialButton(this).apply {
                this.id = id
                setIconResource(icon)
                iconSize = (24 * d).toInt()
                iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
                insetTop = 0; insetBottom = 0
                minWidth = (48 * d).toInt(); minimumWidth = (48 * d).toInt()
                cornerRadius = (24 * d).toInt()
                maxLines = 1
                setTextAppearance(R.style.Type_LabelLarge)
                contentDescription = getString(label)
                TooltipCompat.setTooltipText(this, getString(label))
                setOnClickListener { if (page != id) selectTab(id) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (48 * d).toInt()).apply { marginStart = (2 * d).toInt(); marginEnd = (2 * d).toInt() })
        }
        styleTabs(false)

        val nav = findViewById<View>(R.id.nav)
        val fab = findViewById<ExtendedFloatingActionButton>(R.id.fab_add)
        fab.contentDescription = getString(R.string.add_place)
        if (resources.configuration.screenWidthDp < 340 * resources.configuration.fontScale) {
            fab.shrink()
            fab.text = ""
        }
        // Content scrolls under the pill: every page gets room for it below its last item; the FAB sits above it.
        nav.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val root = findViewById<View>(R.id.root)
            val margins = v.layoutParams as ViewGroup.MarginLayoutParams
            if (!iconOnly && v.width > root.width - margins.leftMargin - margins.rightMargin - 24 * d) { iconOnly = true; v.post { styleTabs(false) } }
            val room = v.height + margins.bottomMargin
            listOf(R.id.page_now, R.id.sch_scroll, R.id.page_settings, R.id.places_scroll).forEach { sid ->
                findViewById<View>(sid).let { if (it.paddingBottom != room + (16 * d).toInt()) it.updatePadding(bottom = room + (16 * d).toInt()) }
            }
            (fab.layoutParams as ViewGroup.MarginLayoutParams).let {
                if (it.bottomMargin != room + (12 * d).toInt()) { it.bottomMargin = room + (12 * d).toInt(); fab.layoutParams = it }
            }
        }
        navBehavior?.addOnScrollStateChangedListener { _, state ->
            if (state == HideBottomViewOnScrollBehavior.STATE_SCROLLED_DOWN) fab.hide()
            else if (prefs.places.size < Place.MAX) fab.show()
        }
    }

    /** Active tab: icon and label on a filled pill. The rest: icons only (phone) or muted rail items (tablet). */
    private fun styleTabs(animate: Boolean) {
        val d = resources.displayMetrics.density
        val box = findViewById<LinearLayout>(R.id.nav_tabs)
        if (animate) TransitionManager.beginDelayedTransition(findViewById(R.id.root),
            ChangeBounds().apply { duration = 250; interpolator = PathInterpolator(0.2f, 0f, 0f, 1f) })
        val on = attr(com.google.android.material.R.attr.colorSecondaryContainer)
        val onFg = attr(com.google.android.material.R.attr.colorOnSecondaryContainer)
        val onText = attr(com.google.android.material.R.attr.colorOnSurface)
        val offFg = attr(com.google.android.material.R.attr.colorOnSurfaceVariant)
        if (isRail) {
            val rail = findViewById<View>(R.id.nav)
            tabs.forEach { (id, _, _) ->
                val item = box.findViewById<View>(id) ?: return@forEach
                val active = id == page
                item.isSelected = active
                item.findViewWithTag<View>("pill")?.background = if (active) GradientDrawable().apply {
                    cornerRadius = 16 * d; setColor(on)
                } else null
                item.findViewWithTag<android.widget.ImageView>("icon")?.imageTintList = ColorStateList.valueOf(if (active) onFg else offFg)
                item.findViewWithTag<TextView>("label")?.apply {
                    setTextColor(if (active) onText else offFg)
                    typeface = android.graphics.Typeface.create(typeface, if (active) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                }
            }
            return
        }
        tabs.forEach { (id, _, label) ->
            box.findViewById<MaterialButton>(id).apply {
                val active = id == page
                val text = active && !iconOnly
                this.text = if (text) getString(label) else null
                iconPadding = if (text) (8 * d).toInt() else 0
                val h = ((if (text) 20 else 12) * d).toInt()
                setPadding(h, 0, h, 0)
                backgroundTintList = ColorStateList.valueOf(if (active) on else android.graphics.Color.TRANSPARENT)
                iconTint = ColorStateList.valueOf(if (active) onFg else offFg)
                setTextColor(onFg)
                isSelected = active
            }
        }
    }

    /** Switches tab from anywhere: restyles the pill, brings it back if it was hidden, shows the page. */
    private fun selectTab(id: Int) {
        if (id != page) findViewById<View>(R.id.nav_tabs).performHapticFeedback(
            if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK)
        page = id
        styleTabs(true)
        navBehavior?.slideUp(findViewById(R.id.nav))
        show(id)
    }

    private fun show(id: Int) {
        if (id != R.id.nav_settings) {
            powerTest?.stop()
            if (settings.current != R.id.settings_index) settings.show(R.id.settings_index)
        }
        findViewById<EdgePages>(R.id.pages).resetSwipe()
        page = id
        findViewById<View>(R.id.page_now).visibility = if (id == R.id.nav_now) View.VISIBLE else View.GONE
        findViewById<View>(R.id.page_schedule).visibility = if (id == R.id.nav_schedule) View.VISIBLE else View.GONE
        findViewById<View>(R.id.page_places).visibility = if (id == R.id.nav_places) View.VISIBLE else View.GONE
        findViewById<View>(R.id.page_settings).visibility = if (id == R.id.nav_settings) View.VISIBLE else View.GONE
        render()
    }

    // --- colours ---

    private fun attr(a: Int) = MaterialColors.getColor(findViewById(R.id.root), a)
    private fun res(r: Int) = getColor(r)
    private class Tone(val bg: Int, val fg: Int, val strong: Int)
    private fun tone(state: Power) = when (state) {
        Power.ON -> Tone(res(R.color.power_on_container), res(R.color.power_on_on_container), res(R.color.power_on_on_container))
        Power.OFF -> Tone(res(R.color.power_off_container), res(R.color.power_off_on_container), res(R.color.power_off_on_container))
        Power.UNKNOWN -> Tone(attr(com.google.android.material.R.attr.colorSurfaceContainerHigh), attr(com.google.android.material.R.attr.colorOnSurface), attr(com.google.android.material.R.attr.colorOnSurfaceVariant))
    }

    private fun lang() = resources.configuration.locales[0].language.let { if (it == "uk") "uk" else "en" }

    // --- data ---

    private class Data(ctx: Context, val place: Place, val region: RegionData?, val now: LocalDateTime) {
        val configured = place.configured
        val days: List<DaySlots> = place.group?.let { region?.days(it) }.orEmpty()
        val snap = Prefs(ctx).displaySnapshot(region, place.group, now)
        val warning = snap.warning
        val scheduled = if (configured) snap.power else Power.UNKNOWN
        /** A fresh SvitloBot fact wins over the schedule. */
        val actual = Facts.of(ctx, place, scheduled, configured)
        val state = actual.power
        /** The schedule's next change; none while the fact differs from the schedule. */
        val change = snap.nextChange.takeIf { configured && scheduled != Power.UNKNOWN && !actual.offSchedule }
    }

    private var reportedSource: Diagnostics.Code? = null
    private fun render(target: Int = page) {
        if (!::prefs.isInitialized) return
        val feed = Store.load(this)
        val now = LocalDateTime.now(KYIV)
        val d = Data(this, place, feed?.region(place.region), now)
        val source = when {
            d.actual.outage != null && d.actual.power == Power.OFF -> Diagnostics.Code.HOUSE
            d.actual.since != null -> Diagnostics.Code.CHANNEL
            d.warning != null -> Diagnostics.Code.STALE
            d.scheduled == Power.UNKNOWN -> Diagnostics.Code.UNKNOWN
            else -> Diagnostics.Code.SCHEDULE
        }
        if (reportedSource != source) {
            reportedSource = source
            Diagnostics.event(this, Diagnostics.Stage.DECISION, source)
        }
        when (target) {
            R.id.nav_now -> renderNow(d, feed)
            R.id.nav_schedule -> renderSchedule(d)
            R.id.nav_places -> renderPlaces(feed, now)
            R.id.nav_settings -> renderSettings()
        }
    }

    private fun where(d: Data): String = when {
        d.configured -> getString(R.string.place_group_fmt, d.region?.name(lang()) ?: QueueCatalog.name(null, d.place.region, lang()), d.place.group)
        else -> getString(R.string.place_not_set)
    }

    private fun renderNow(d: Data, feed: Feed?) {
        val ctx = this
        findViewById<TextView>(R.id.now_sub).text = where(d)
        findViewById<TextView>(R.id.now_title).text = d.place.displayName(this)

        // Address chips
        val chips = findViewById<ChipGroup>(R.id.place_chips)
        val places = prefs.places
        if (chips.childCount != places.size || places.withIndex().any { (i, p) -> (chips.getChildAt(i) as Chip).text.toString() != p.displayName(ctx) }) {
            chips.removeAllViews()
            places.forEach { p ->
                chips.addView(Chip(ctx, null, com.google.android.material.R.attr.chipStyle).apply {
                    // Filter-chip look with a state dot.
                    id = View.generateViewId(); tag = p.id
                    text = p.displayName(ctx); isCheckable = true; isCheckedIconVisible = false
                    chipIcon = GradientDrawable().apply { shape = GradientDrawable.OVAL; setSize(24, 24) }
                    isChipIconVisible = true; chipIconSize = 10 * resources.displayMetrics.density
                    setOnClickListener {
                        if (glass) Glass.move(chips, places.indexOfFirst { it.id == prefs.selectedPlace }, chips.indexOfChild(this))
                        prefs.selectedPlace = p.id; render()
                    }
                })
            }
        }
        for (i in 0 until chips.childCount) {
            val c = chips.getChildAt(i) as Chip
            val p = places[i]
            c.isChecked = p.id == d.place.id
            val r = feed?.region(p.region)
            val s = if (p.id == d.place.id) d.state else Data(this, p, r, d.now).state
            (c.chipIcon as? GradientDrawable)?.setColor(when (s) {
                Power.ON -> res(R.color.power_on); Power.OFF -> res(R.color.power_off); else -> attr(com.google.android.material.R.attr.colorOutline)
            })
        }

        if (glass) Glass.chips(chips, glassStyle)

        // Hero
        val toneState = d.state
        val t = tone(toneState)
        Glass.tint(findViewById(R.id.hero), t.bg, glass, glassStyle)
        findViewById<CookieView>(R.id.hero_badge).apply {
            set(t.strong, t.bg, toneState == Power.OFF)
            visibility = View.VISIBLE
        }
        findViewById<View>(R.id.hero_text).updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = (16 * resources.displayMetrics.density).toInt()
        }
        val status = findViewById<TextView>(R.id.hero_status)
        val since = findViewById<TextView>(R.id.hero_since)
        val next = findViewById<TextView>(R.id.hero_next)
        val count = findViewById<TextView>(R.id.hero_countdown)
        val fact = findViewById<TextView>(R.id.hero_fact)
        val wave = findViewById<WavyBar>(R.id.hero_wave)
        listOf(status, count).forEach { it.setTextColor(t.fg) }
        listOf(since, next).forEach { it.setTextColor(ColorUtils.setAlphaComponent(t.fg, 210)) }
        status.text = getString(when {
            !d.configured -> R.string.v2_power_setup
            d.state == Power.UNKNOWN && d.warning != null -> R.string.unknown_state
            d.state == Power.ON -> R.string.power_on
            d.state == Power.OFF -> R.string.power_off
            else -> R.string.power_unknown
        })
        // Off schedule: the stretch is the fact's.
        val start = if (!d.configured || d.warning != null) null else if (d.actual.offSchedule) d.actual.since
            else V2.stretchStart(V2.withYesterday(this, d.region?.id, d.place.group, d.days, d.now), d.now)
        since.text = if (start != null) getString(R.string.v2_since, start.format(hm), Widget.duration(this, kyivMillisBetween(start, d.now) / 60_000 * 60_000)) else ""
        val sb = if (d.configured) Svitlobot.state(this, d.place.channel) else null
        val fresh = Facts.fresh(sb, System.currentTimeMillis()) != null
        if (fresh && sb?.since != null && (d.actual.outage == null || (d.state == Power.ON) == sb.on)) {
            since.text = getString(R.string.sb_event_time,
                kyivStamp(sb.since.atZone(KYIV).toInstant().toEpochMilli()),
                getString(R.string.sb_checked, kyivStamp(sb.checkedAt)))
        } else if (d.warning == null && d.scheduled != Power.UNKNOWN && !d.actual.offSchedule) {
            val at = prefs.fetchedAt(d.region?.id, d.place.group)
            val source = if (at > 0) getString(R.string.by_schedule) + " · " + kyivStamp(at) else getString(R.string.by_schedule)
            since.text = listOf(source, since.text).filter { it.isNotEmpty() }.joinToString("\n")
        }
        since.visibility = if (since.text.isNotEmpty()) View.VISIBLE else View.GONE
        val change = d.change
        if (d.warning != null) {
            next.text = listOfNotNull(d.warning.detail(this), Facts.note(this, d.actual, null, d.now)).joinToString("\n")
            count.visibility = View.GONE
            wave.visibility = View.GONE
        } else if (d.actual.offSchedule) {
            next.text = Facts.note(this, d.actual, d.snap.nextChange, d.now)
            count.visibility = View.GONE; wave.visibility = View.GONE
        } else if (change != null) {
            val midnight = change.toLocalDate() != d.now.toLocalDate() && change.hour == 0 && change.minute == 0
            val tomorrow = change.toLocalDate() != d.now.toLocalDate() && !midnight
            val time = if (midnight) "24:00" else change.format(hm)
            val on = d.state == Power.ON
            next.text = getString(if (on) (if (tomorrow) R.string.v2_off_in_tomorrow else R.string.v2_off_in) else (if (tomorrow) R.string.v2_on_in_tomorrow else R.string.v2_on_in), time)
            count.text = V2.hm(kyivMillisBetween(d.now, change))
            count.visibility = View.VISIBLE
            val frac = if (start != null) kyivMillisBetween(start, d.now).toFloat() / kyivMillisBetween(start, change).coerceAtLeast(1) else 0f
            wave.set(frac, t.strong, ColorUtils.setAlphaComponent(t.strong, 70)); wave.visibility = View.VISIBLE
        } else {
            next.text = getString(when {
                !d.configured -> R.string.v2_setup
                d.scheduled == Power.UNKNOWN -> R.string.not_published
                // The state holds to midnight and tomorrow isn't published: say so, not "until the schedule ends".
                d.snap.tomorrow == null -> R.string.until_eod
                else -> R.string.no_change
            })
            count.visibility = View.GONE; wave.visibility = View.GONE
        }
        // The status and both timestamps already describe a matching channel report.
        val matchesPlan = fresh && !d.actual.offSchedule && d.state == d.scheduled && d.warning == null
        if (sb == null || matchesPlan) fact.visibility = View.GONE else {
            fact.text = Facts.lastKnownLabel(this, d.actual) ?: if (fresh && d.actual.outage == null) getString(if (sb.on == true) R.string.v2_fact_on else R.string.v2_fact_off)
                else if (d.actual.offSchedule) Facts.short(this, d.actual)
                else getString(R.string.v2_fact_unknown)
            fact.setTextColor(t.fg)
            val bg = factBg ?: GradientDrawable().apply { cornerRadius = 12 * resources.displayMetrics.density }.also { factBg = it }
            bg.setColor(ColorUtils.setAlphaComponent(t.fg, 30))
            if (fact.background !== bg) fact.background = bg
            fact.visibility = View.VISIBLE
        }
        findViewById<View>(R.id.hero_actions).visibility = if (d.configured) View.VISIBLE else View.GONE
        findViewById<MaterialButton>(R.id.hero_share).apply {
            backgroundTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(t.strong, 40))
            setTextColor(t.fg); iconTint = ColorStateList.valueOf(t.fg)
        }

        // Dial
        val dial = findViewById<DialView>(R.id.dial)
        val dialDay = if (dialTomorrow) d.snap.tomorrow else d.snap.today
        dial.day = dialDay
        dial.nowH = if (!dialTomorrow && d.snap.today != null) V2.nowHours(d.now) else null
        dial.onColor = res(R.color.power_on); dial.offColor = res(R.color.power_off)
        dial.trackColor = attr(com.google.android.material.R.attr.colorSurfaceContainerHighest)
        dial.textColor = attr(com.google.android.material.R.attr.colorOnSurfaceVariant)
        dial.handColor = attr(com.google.android.material.R.attr.colorOnSurface)
        dial.bgColor = attr(com.google.android.material.R.attr.colorSurfaceContainer)
        val date = if (dialTomorrow) d.now.toLocalDate().plusDays(1) else d.now.toLocalDate()
        val locale = resources.configuration.locales[0]
        dial.center = if (dialTomorrow) (dialDay?.let { Widget.duration(this, V2.offMinutes(it) * 60_000L) } ?: "—") else d.now.format(hm)
        dial.sub = if (dialTomorrow) (if (dialDay == null) getString(R.string.no_schedule_yet) else getString(R.string.v2_legend_off))
            else "${date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)}, ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, locale)}"
        dial.invalidate()
        findViewById<TextView>(R.id.legend).text = SpannableStringBuilder().apply {
            dot(res(R.color.power_on)); append(" ").append(getString(R.string.v2_legend_on)).append("      ")
            dot(res(R.color.power_off)); append(" ").append(getString(R.string.v2_legend_off))
        }

        // Stats
        val offToday = V2.offMinutes(d.snap.today)
        val offTomorrow = d.snap.tomorrow?.let { V2.offMinutes(it) }
        Glass.tint(findViewById(R.id.stat_today), res(R.color.power_off_container), glass, glassStyle)
        listOf(R.id.stat_today_label, R.id.stat_today_value, R.id.stat_today_sub).forEach { findViewById<TextView>(it).setTextColor(res(R.color.power_off_on_container)) }
        findViewById<TextView>(R.id.stat_today_value).text = if (d.snap.today != null) Widget.duration(this, offToday * 60_000L) else "—"
        findViewById<TextView>(R.id.stat_today_sub).text = d.snap.today?.let { getString(R.string.v2_count, Logic.intervals(listOf(it)).size) } ?: getString(R.string.v2_unknown_yet)
        findViewById<TextView>(R.id.stat_tomorrow_value).text = offTomorrow?.let { Widget.duration(this, it * 60_000L) } ?: "—"
        findViewById<TextView>(R.id.stat_tomorrow_sub).text = when {
            offTomorrow == null -> getString(R.string.v2_unknown_yet)
            d.snap.today == null -> getString(R.string.v2_count, Logic.intervals(listOf(d.snap.tomorrow!!)).size)
            offTomorrow == offToday -> getString(R.string.v2_same)
            offTomorrow < offToday -> getString(R.string.v2_less, Widget.duration(this, (offToday - offTomorrow) * 60_000L))
            else -> getString(R.string.v2_more, Widget.duration(this, (offTomorrow - offToday) * 60_000L))
        }

        // Upcoming
        val list = findViewById<LinearLayout>(R.id.upcoming)
        val ahead = Logic.intervals(listOfNotNull(d.snap.today, d.snap.tomorrow)).filter { it.end.isAfter(d.now) }.take(4)
        val today = d.now.toLocalDate()
        val r = 20 * resources.displayMetrics.density; val r0 = 6 * resources.displayMetrics.density
        val rowData = ArrayList<Triple<String, String, String>>(maxOf(1, ahead.size))
        if (ahead.isEmpty()) {
            rowData.add(Triple(getString(when {
                !d.configured -> R.string.v2_setup
                d.snap.today == null -> R.string.not_published
                d.warning != null -> d.warning.short
                else -> R.string.no_more_today
            }), "", ""))
        } else {
            ahead.forEachIndexed { i, iv ->
                val day = iv.start.toLocalDate()
                val overnight = iv.end.toLocalDate() != day && !(iv.end.hour == 0 && iv.end.minute == 0)
                val dayLabel = when {
                    overnight && day == today -> getString(R.string.v2_overnight)
                    day == today -> getString(R.string.today)
                    else -> getString(R.string.tomorrow)
                }
                val sub = when {
                    d.warning != null -> getString(d.warning.short)
                    !iv.start.isAfter(d.now) && d.actual.offSchedule -> Facts.short(this, d.actual)
                    !iv.start.isAfter(d.now) && iv.open -> getString(R.string.now_label)
                    !iv.start.isAfter(d.now) -> getString(R.string.v2_going, Widget.duration(this, kyivMillisBetween(d.now, iv.end) / 60_000 * 60_000))
                    i == 0 -> "$dayLabel · " + getString(R.string.v2_in, Widget.duration(this, kyivMillisBetween(d.now, iv.start) / 60_000 * 60_000))
                    else -> dayLabel
                }
                val time = if (iv.open) getString(R.string.span_open, Logic.hm(iv.start, day)) else "${Logic.hm(iv.start, day)} – ${Logic.hm(iv.end, day)}"
                val len = if (iv.open) "" else Widget.duration(this, kyivMillisBetween(iv.start, iv.end))
                rowData.add(Triple(time, sub, len))
            }
        }
        val sig = buildString { rowData.forEach { append(it.first).append('|').append(it.second).append('|').append(it.third).append(';') } }
        if (sig != lastUpcomingSig || list.childCount != rowData.size) {
            lastUpcomingSig = sig
            list.removeAllViews()
            for (i in rowData.indices) {
                val (time, sub, len) = rowData[i]
                addRow(list, time, sub, len, if (i == 0) r else r0, if (i == rowData.lastIndex) r else r0)
            }
        }

        // Bars
        findViewById<DayBarsView>(R.id.bars).apply {
            rows = listOf(
                DayBarsView.Row(getString(R.string.today), d.snap.today, d.snap.today?.let { V2.nowHours(d.now) }),
                DayBarsView.Row(getString(R.string.tomorrow), d.snap.tomorrow, null),
            )
            empty = getString(R.string.no_schedule_yet)
            colors(this)
            requestLayout(); invalidate()
        }
        val fetched = prefs.fetchedAt(d.region?.id, d.place.group)
        findViewById<TextView>(R.id.footer).text = if (fetched > 0) getString(R.string.v2_updated, kyivStamp(fetched)) + "\n" + getString(R.string.footer_source) else getString(R.string.footer_source)
    }

    private fun SpannableStringBuilder.dot(color: Int) {
        val s = length; append("●"); setSpan(ForegroundColorSpan(color), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun colors(v: DayBarsView) {
        v.onColor = res(R.color.power_on); v.offColor = res(R.color.power_off)
        v.trackColor = attr(com.google.android.material.R.attr.colorSurfaceContainerHighest)
        v.textColor = attr(com.google.android.material.R.attr.colorOnSurfaceVariant)
        v.handColor = attr(com.google.android.material.R.attr.colorOnSurface)
    }

    private fun addRow(list: LinearLayout, time: String, sub: String, len: String, top: Float, bottom: Float) {
        val card = LayoutInflater.from(this).inflate(R.layout.item_v2_row, list, false) as MaterialCardView
        if (glass) Glass.card(card, glassStyle)
        card.shapeAppearanceModel = ShapeAppearanceModel.builder()
            .setTopLeftCornerSize(top).setTopRightCornerSize(top).setBottomLeftCornerSize(bottom).setBottomRightCornerSize(bottom).build()
        card.findViewById<CookieView>(R.id.row_icon).set(res(R.color.power_off_container), res(R.color.power_off_on_container), true)
        card.findViewById<TextView>(R.id.row_time).text = time
        card.findViewById<TextView>(R.id.row_sub).apply { text = sub; visibility = if (sub.isEmpty()) View.GONE else View.VISIBLE }
        card.findViewById<TextView>(R.id.row_len).text = len
        list.addView(card)
    }

    private fun renderSchedule(d: Data) {
        findViewById<TextView>(R.id.sch_sub).text = (d.warning?.let { getString(it.short) + " · " } ?: "") + "${d.place.displayName(this)} · ${where(d)}"
        val locale = resources.configuration.locales[0]
        val today = d.now.toLocalDate()
        fun label(name: Int, date: java.time.LocalDate) =
            getString(name) + "\n" + date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale) + ", " + date.dayOfMonth + " " + date.month.getDisplayName(TextStyle.FULL, locale)
        fun dayButton(id: Int, name: Int, date: java.time.LocalDate) {
            findViewById<MaterialButton>(id).apply {
                val full = label(name, date)
                val group = parent as View
                val available = (group.width.takeIf { it > 0 } ?: (resources.displayMetrics.widthPixels - px(48))) / 2
                // Keep the date format consistent across both days on compact screens with large text,
                // even when a short month/day name happens to fit on one of the buttons.
                val narrowLargeText = resources.configuration.screenWidthDp <= 360 && resources.configuration.fontScale >= 1.3f
                val compact = narrowLargeText || paint.measureText(full.substringAfter('\n')) + paddingStart + paddingEnd > available
                setSingleLine(false)
                ellipsize = null
                contentDescription = full
                text = if (compact) getString(name) + "\n" + date.format(DateTimeFormatter.ofPattern("dd.MM", locale)) else full
            }
        }
        dayButton(R.id.sch_today, R.string.today, today)
        dayButton(R.id.sch_tomorrow, R.string.tomorrow, today.plusDays(1))

        val day = if (schedTomorrow) d.snap.tomorrow else d.snap.today
        val chips = findViewById<ChipGroup>(R.id.sch_chips)
        chips.removeAllViews()
        findViewById<View>(R.id.sch_find).apply {
            isEnabled = day != null && d.warning == null
            setOnClickListener {
                if (day == null || d.warning != null) return@setOnClickListener
                val days = if (schedTomorrow) listOf(day) else listOfNotNull(day, d.snap.tomorrow)
                PowerWindow.show(this@HomeActivity, days, LocalDateTime.now(KYIV),
                    Facts.note(this@HomeActivity, d.actual, d.snap.nextChange, d.now))
            }
        }
        val view = findViewById<DayScheduleView>(R.id.sch_view)
        val empty = findViewById<TextView>(R.id.sch_empty)
        val channel = if (schedTomorrow || !d.configured) null else Svitlobot.state(this, d.place.channel)
        findViewById<MaterialButton>(R.id.sch_history).apply {
            visibility = if (channel?.since != null) View.VISIBLE else View.GONE
            setOnClickListener {
                Svitlobot.state(context, place.channel)?.let { ChannelHistory.show(this@HomeActivity, it, LocalDateTime.now(KYIV)) }
            }
        }
        view.facts = if (day == null || schedTomorrow) emptyList() else when {
            channel != null && channel.on != null -> ChannelHistory.bands(channel, d.now, System.currentTimeMillis())
            d.actual.outage != null && d.actual.since != null && d.actual.since <= d.now -> listOf(
                DayScheduleView.Fact(V2.nowHours(maxOf(today.atStartOfDay(), d.actual.since)), V2.nowHours(d.now), true))
            else -> emptyList()
        }
        if (day == null) {
            view.visibility = View.GONE; empty.visibility = View.VISIBLE
            empty.text = getString(if (!d.configured) R.string.v2_setup else if (schedTomorrow) R.string.v2_no_tomorrow else R.string.not_published)
            return
        }
        view.visibility = View.VISIBLE; empty.visibility = View.GONE
        val off = V2.offMinutes(day)
        fun chip(text: String, bg: Int, fg: Int) = chips.addView(Chip(this).apply {
            this.text = text; isClickable = false; isCheckable = false
            chipBackgroundColor = ColorStateList.valueOf(bg); setTextColor(fg); chipStrokeWidth = 0f
        })
        chip(getString(R.string.v2_hours_off, Widget.duration(this, off * 60_000L)), res(R.color.power_off_container), res(R.color.power_off_on_container))
        chip(getString(R.string.v2_hours_on, Widget.duration(this, (24 * 60 - off) * 60_000L)), res(R.color.power_on_container), res(R.color.power_on_on_container))
        val fetched = prefs.fetchedAt(d.region?.id, d.place.group)
        if (d.warning != null) chip(getString(d.warning.short), attr(com.google.android.material.R.attr.colorErrorContainer), attr(com.google.android.material.R.attr.colorOnErrorContainer))
        if (fetched > 0) chip(getString(R.string.v2_updated, kyivStamp(fetched)),
            attr(com.google.android.material.R.attr.colorSurfaceContainerHigh), attr(com.google.android.material.R.attr.colorOnSurfaceVariant))

        fun t(h: Float) = if (h >= 24f) "24:00" else "%02d:%02d".format(h.toInt(), if (h % 1 != 0f) 30 else 0)
        view.blocks = V2.runs(day).map { (a, b, isOff) ->
            val len = Widget.duration(this, ((b - a) * 60).toLong() * 60_000L)
            DayScheduleView.Block(a, b, isOff, "${t(a)} – ${t(b)}", getString(if (isOff) R.string.v2_block_off else R.string.v2_block_on, len))
        }
        view.nowH = if (!schedTomorrow) V2.nowHours(d.now) else null
        val factOff = d.actual.power == Power.OFF
        if (!schedTomorrow && d.actual.offSchedule) chip(d.actual.outage?.let { Facts.note(this, d.actual, null, d.now, Facts.Form.FULL) }
                ?: getString(if (factOff) R.string.dev_live_off else R.string.dev_live_on),
            res(if (factOff) R.color.power_off_container else R.color.power_on_container),
            res(if (factOff) R.color.power_off_on_container else R.color.power_on_on_container))
        view.nowLabel = getString(R.string.v2_now_tag, d.now.format(hm))
        view.onColor = res(R.color.power_on); view.offColor = res(R.color.power_off)
        view.onBg = res(R.color.power_on_container); view.offBg = res(R.color.power_off_container)
        view.onFg = res(R.color.power_on_on_container); view.offFg = res(R.color.power_off_on_container)
        view.gridColor = attr(com.google.android.material.R.attr.colorOutlineVariant)
        view.textColor = attr(com.google.android.material.R.attr.colorOnSurfaceVariant)
        view.handColor = attr(com.google.android.material.R.attr.colorOnSurface)
        view.bgColor = attr(com.google.android.material.R.attr.colorSurface)
        view.invalidate()
        // Today: start near "now" the first time the page opens.
        if (!schedTomorrow && view.tag == null) {
            view.tag = true
            val sv = findViewById<androidx.core.widget.NestedScrollView>(R.id.sch_scroll)
            sv.post { sv.scrollTo(0, (view.top + (V2.nowHours(d.now) - 2).coerceAtLeast(0f) * 46 * resources.displayMetrics.density).toInt()) }
        }
    }

    private fun renderPlaces(feed: Feed?, now: LocalDateTime) {
        val list = findViewById<LinearLayout>(R.id.places_list)
        list.removeAllViews()
        val places = prefs.places
        val cards = places.map { p ->
            val d = Data(this, p, feed?.region(p.region), now)
            val t = tone(d.state)
            val card = LayoutInflater.from(this).inflate(R.layout.item_v2_place, list, false) as MaterialCardView
            Glass.tint(card, t.bg, glass, glassStyle)
            card.findViewById<CookieView>(R.id.pl_badge).apply {
                if (resources.configuration.screenWidthDp < 340 * resources.configuration.fontScale) {
                    layoutParams.width = px(34)
                    layoutParams.height = px(34)
                }
                set(t.strong, t.bg, d.state == Power.OFF)
            }
            listOf(R.id.pl_name, R.id.pl_where, R.id.pl_left, R.id.pl_until).forEach { card.findViewById<TextView>(it).setTextColor(t.fg) }
            card.findViewById<TextView>(R.id.pl_name).text = p.displayName(this)
            card.findViewById<TextView>(R.id.pl_where).text = Facts.lastKnownLabel(this, d.actual) ?: when (d.state) {
                Power.ON -> getString(R.string.power_on) + " · " + where(d)
                Power.OFF -> getString(R.string.power_off) + " · " + where(d)
                else -> where(d)
            }
            val change = d.change
            if (d.warning != null) {
                card.findViewById<TextView>(R.id.pl_left).visibility = View.GONE
                card.findViewById<TextView>(R.id.pl_until).setText(d.warning.short)
            } else if (d.actual.offSchedule) {
                card.findViewById<TextView>(R.id.pl_left).visibility = View.GONE
                card.findViewById<TextView>(R.id.pl_until).text = Facts.short(this, d.actual)
            } else if (change != null) {
                val tomorrow = change.toLocalDate() != now.toLocalDate() && !(change.hour == 0 && change.minute == 0)
                val time = if (!tomorrow && change.toLocalDate() != now.toLocalDate()) "24:00" else change.format(hm)
                card.findViewById<TextView>(R.id.pl_left).apply { visibility = View.VISIBLE; text = V2.hm(kyivMillisBetween(now, change)) }
                card.findViewById<TextView>(R.id.pl_until).text = getString(if (tomorrow) R.string.c_until_tomorrow else R.string.c_until, time)
            } else {
                // Nothing to count down to: no big number, just why.
                card.findViewById<TextView>(R.id.pl_left).visibility = View.GONE
                card.findViewById<TextView>(R.id.pl_until).text = getString(when {
                    !d.configured -> R.string.v2_not_set_short
                    d.scheduled == Power.UNKNOWN -> R.string.v2_no_schedule_short
                    d.snap.tomorrow == null -> R.string.v2_until_eod_short
                    else -> R.string.v2_no_change_short
                })
            }
            card.findViewById<DayBarsView>(R.id.pl_bars).apply {
                rows = listOf(DayBarsView.Row("", d.snap.today, d.snap.today?.let { V2.nowHours(now) }))
                showLabels = false; showScale = false; barDp = 14f
                empty = getString(R.string.no_schedule_yet)
                colors(this)
                trackColor = ColorUtils.setAlphaComponent(t.fg, 40); textColor = t.fg; handColor = t.fg
            }
            val more = card.findViewById<MaterialButton>(R.id.pl_edit).apply {
                iconTint = ColorStateList.valueOf(t.fg)
                setOnClickListener { placeMenu(it, p) }
            }
            card.setOnLongClickListener { placeMenu(more, p); true }
            card.setOnClickListener {
                prefs.selectedPlace = p.id
                selectTab(R.id.nav_now)
            }
            card
        }
        if (resources.getBoolean(R.bool.tablet_wide) && cards.size >= 2) {
            val gap = (12 * resources.displayMetrics.density).toInt()
            var i = 0
            while (i < cards.size) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    isBaselineAligned = false
                }
                val left = cards[i]
                row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = gap / 2
                    bottomMargin = gap
                })
                if (i + 1 < cards.size) {
                    val right = cards[i + 1]
                    row.addView(right, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = gap / 2
                        bottomMargin = gap
                    })
                } else {
                    row.addView(View(this), LinearLayout.LayoutParams(0, 0, 1f).apply {
                        marginStart = gap / 2
                    })
                }
                list.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                i += 2
            }
        } else {
            cards.forEach { list.addView(it) }
        }
        findViewById<View>(R.id.fab_add).visibility = if (prefs.places.size < Place.MAX) View.VISIBLE else View.GONE
    }

    /** The card's ⋮ menu: edit the address, or delete it (never the last one). */
    private fun placeMenu(anchor: View, p: Place) {
        val menu = android.widget.PopupMenu(this, anchor, android.view.Gravity.END)
        menu.menu.add(0, 1, 0, R.string.v2_edit_place)
        if (prefs.places.size > 1) menu.menu.add(0, 2, 1, R.string.delete_place)
        menu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> { prefs.selectedPlace = p.id; openPlace(p.id) }
                2 -> confirmDelete(p)
            }
            true
        }
        menu.show()
    }

    private fun confirmDelete(p: Place) {
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setIcon(R.drawable.ic_v2_delete)
            .setTitle(R.string.delete_place)
            .setMessage(getString(R.string.delete_place_confirm, p.displayName(this)))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ -> removePlace(p.id) }
            .show()
    }

    private fun removePlace(id: Int) {
        prefs.deletePlace(id)
        Previews.publish(this)
        Widget.updateAll(this)
        Alarms.reschedule(this)
        Live.refresh(this)
        Shortcuts.update(this)
        render()
    }

    // --- settings: everything that is not about one address or the widgets ---

    private fun openPlace(id: Int) = startActivity(
        Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_PLACE, id).putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_PLACE))

    private lateinit var settings: SettingsMenu
    private val detail = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        if (BuildConfig.DEBUG && it.resultCode == RESULT_OK && it.data?.getBooleanExtra("tools", false) == true) {
            openDeveloperMenu()
        }
    }

    private fun openMode(mode: String) = detail.launch(
        Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_PLACE, place.id).putExtra(MainActivity.EXTRA_MODE, mode))

    internal fun openDeveloperMenu() {
        if (!BuildConfig.DEBUG) return
        selectTab(R.id.nav_settings)
        settings.show(R.id.tools_menu)
    }

    internal fun stopMeter() { powerTest?.stop() }

    private fun toggle(group: MaterialButtonToggleGroup, label: String, id: Int, tag: Any? = null) =
        group.addView((layoutInflater.inflate(R.layout.item_toggle, group, false) as MaterialButton).apply { this.id = id; this.tag = tag; text = label })

    private val minuteOptions = listOf(5, 10, 15, 30, 60)

    private var meadow: MeadowView? = null
    private fun lookChanged(): Boolean {
        val current = Look.load(this)
        return glass != current.glass || (meadow != null) != current.live
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && lookChanged()) {
            handler.removeCallbacks(syncAppearance)
            handler.post(syncAppearance)
        }
    }

    private val syncAppearance = Runnable {
        if (!isFinishing && !isDestroyed) {
            if (!lookChanged()) settings.refresh()
            else recreate()
        }
    }
    private var powerTest: MeadowPower? = null
    private var meadowDialog: android.app.Dialog? = null
    private val glass by lazy { Glass.enabled(this) }

    private var glassStyle = GlassStyle()

    private fun applyGlass(style: GlassStyle) {
        val old = glassStyle
        glassStyle = style
        val line = old.width != style.width || old.line != style.line
        if (line || old.alpha != style.alpha || old.tint != style.tint || old.shine != style.shine) {
            Glass.cards(findViewById(R.id.root), style)
            Glass.chips(findViewById(R.id.place_chips), style)
        }
        if (line || old.shine != style.shine || old[GlassSetting.BAR] != style[GlassSetting.BAR]) {
            Glass.navigation(findViewById(R.id.nav), isRail, style)
        }
        findViewById<EdgePages>(R.id.pages).glassStyle = style
        meadow?.veil = style[GlassSetting.VEIL]
    }

    private fun setupSettings() {
        if (glass && BuildConfig.DEBUG) {
            findViewById<View>(R.id.edit_glass).apply {
                visibility = View.VISIBLE
                setOnClickListener {
                    powerTest?.stop()
                    selectTab(R.id.nav_now)
                    GlassEditor.open(this@HomeActivity, glassStyle, ::applyGlass)
                }
            }
        }
        if (meadow != null && BuildConfig.DEBUG) {
            findViewById<MaterialSwitch>(R.id.set_meadow_demo).apply {
                visibility = View.VISIBLE
                setOnCheckedChangeListener { _, checked ->
                    stopMeter()
                    meadow?.demoStart = if (checked) SystemClock.uptimeMillis() else null
                }
            }
            findViewById<TextView>(R.id.meadow_measure).apply {
                visibility = View.VISIBLE
                powerTest = MeadowPower(requireNotNull(meadow), this)
            }
            findViewById<View>(R.id.show_meadow).apply {
                visibility = View.VISIBLE
                setOnClickListener {
                    powerTest?.stop()
                    val dialog = android.app.Dialog(this@HomeActivity, android.R.style.Theme_Material_NoActionBar_Fullscreen)
                    val landscape = MeadowView(this@HomeActivity, clear = true).apply {
                        demoStart = meadow?.demoStart
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                        contentDescription = getString(R.string.meadow_dismiss)
                        setOnClickListener { dialog.dismiss() }
                    }
                    dialog.setContentView(landscape)
                    dialog.setOnDismissListener {
                        landscape.resume(false)
                        meadowDialog = null
                    }
                    meadowDialog = dialog
                    dialog.show()
                    landscape.resume(true)
                }
            }
        }
        if (BuildConfig.DEBUG && !isRail) {
            val bar = findViewById<View>(R.id.nav)
            val params = bar.layoutParams as CoordinatorLayout.LayoutParams
            val behavior = navBehavior
            fun pin(pinned: Boolean) {
                if (pinned) {
                    behavior?.slideUp(bar, false)
                    bar.translationY = 0f
                }
                params.behavior = if (pinned) null else behavior
                bar.requestLayout()
            }
            findViewById<android.widget.CompoundButton>(R.id.set_pin_nav).apply {
                visibility = View.VISIBLE
                isChecked = sp.getBoolean("pin_nav_debug", false)
                if (isChecked) pin(true)
                setOnCheckedChangeListener { _, checked ->
                    sp.edit().putBoolean("pin_nav_debug", checked).apply()
                    pin(checked)
                }
            }
        }
        if (BuildConfig.DEBUG) findViewById<android.widget.CompoundButton>(R.id.set_glass).apply {
            visibility = View.VISIBLE
            isChecked = glass
            isSaveEnabled = false
            setOnCheckedChangeListener { _, enabled ->
                if (enabled != Glass.enabled(context)) {
                    Look.load(context).copy(glass = enabled).save(context)
                    Widget.updateAll(applicationContext)
                    recreate()
                }
            }
        }
        val language = findViewById<MaterialButtonToggleGroup>(R.id.set_language)
        val langs = listOf("" to R.string.lang_system, "uk" to R.string.lang_uk, "en" to R.string.lang_en)
        val langIds = langs.map { (code, label) ->
            View.generateViewId().also { vid -> toggle(language, getString(label), vid, code) }
        }
        val current = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')
        language.fitLabels()
        language.check(langIds[langs.indexOfFirst { it.first == current }.coerceAtLeast(0)])
        language.addOnButtonCheckedListener { g, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            val tag = g.findViewById<View>(id)?.tag as? String ?: return@addOnButtonCheckedListener
            if (tag != current) AppLanguage.set(this, tag)
        }

        val minutes = findViewById<MaterialButtonToggleGroup>(R.id.set_minutes)
        val minuteIds = minuteOptions.associateWith { m ->
            View.generateViewId().also { vid -> toggle(minutes, getString(R.string.minutes_fmt, m), vid, m) }
        }
        val curMin = if (prefs.minutesBefore in minuteIds) prefs.minutesBefore else 15
        minuteIds[curMin]?.let { minutes.check(it) }
        minutes.addOnButtonCheckedListener { g, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            val m = g.findViewById<View>(id)?.tag as? Int ?: return@addOnButtonCheckedListener
            if (m == prefs.minutesBefore) return@addOnButtonCheckedListener
            prefs.minutesBefore = m
            Alarms.reschedule(this)
        }

        findViewById<MaterialSwitch>(R.id.set_live).setOnCheckedChangeListener { _, c ->
            if (c == prefs.liveUpdates) return@setOnCheckedChangeListener
            prefs.liveUpdates = c
            Live.refresh(this)
            Alarms.reschedule(this)
            if (c && needNotif()) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
            else if (c && Build.VERSION.SDK_INT >= 36 && !Live.canPromote(this)) runCatching {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }
        findViewById<View>(R.id.set_log).setOnClickListener {
            ProblemReport.open(this) { renderSettings() }
        }
        findViewById<View>(R.id.set_notif).setOnClickListener { notificationSettings(blockedChannels().firstOrNull()) }
        findViewById<View>(R.id.set_quiet).setOnClickListener {
            Quiet.edit(this) { Live.refresh(this); Alarms.reschedule(this); render() }
        }
        findViewById<View>(R.id.set_test).setOnClickListener {
            if (!Notifier.test(this)) notificationSettings(Notifier.CH_REMIND)
        }
        findViewById<View>(R.id.set_exact).setOnClickListener {
            if (Build.VERSION.SDK_INT >= 31) runCatching {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:$packageName".toUri()))
            }
        }
        findViewById<View>(R.id.set_battery).setOnClickListener {
            if (backgroundRestricted()) runCatching {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
            }.onFailure { askBattery() } else askBattery()
        }
    }

    @SuppressLint("BatteryLife")
    private fun askBattery() {
        if (BuildConfig.DIRECT_BATTERY_REQUEST) {
            val ok = runCatching {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:$packageName".toUri()))
            }.isSuccess
            if (ok) return
        }
        runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }

    private fun blockedChannels() = listOfNotNull(
        Notifier.CH_FACT.takeIf { prefs.places.any { it.channel != null && (it.notifyOff || it.notifyOn) } },
        Notifier.CH_REMIND, Notifier.CH_CHANGES, Notifier.CH_LIVE.takeIf { prefs.liveUpdates }
    ).filterNot { Notifier.enabled(this, it) }

    private fun notificationSettings(channel: String?) {
        val intent = if (channel != null && Notifier.canPost(this))
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID, channel)
        else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        runCatching { startActivity(intent.putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }
    }

    private fun backgroundRestricted() =
        Build.VERSION.SDK_INT >= 28 && getSystemService(android.app.ActivityManager::class.java).isBackgroundRestricted

    private fun renderSettings() {
        findViewById<MaterialSwitch>(R.id.set_live).isChecked = prefs.liveUpdates
        val allowed = Notifier.canPost(this)
        findViewById<MaterialButton>(R.id.set_quiet).text = Quiet.read(this).label(this)
        val blocked = blockedChannels()
        val exact = Alarms.canExact(this)
        val restricted = backgroundRestricted()
        val optimized = !getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        findViewById<View>(R.id.set_notif).visibility = if (!allowed || blocked.isNotEmpty()) View.VISIBLE else View.GONE
        findViewById<View>(R.id.set_exact).visibility = if (!exact) View.VISIBLE else View.GONE
        findViewById<View>(R.id.set_battery).visibility = if (restricted || optimized) View.VISIBLE else View.GONE
        val at = prefs.fetchedAt(place.region, place.group)
        findViewById<TextView>(R.id.set_perm_text).text = buildList {
            add(getString(if (allowed) R.string.check_on else R.string.check_off))
            for (id in blocked) add(getString(R.string.check_channel,
                getSystemService(android.app.NotificationManager::class.java).getNotificationChannel(id).name))
            add(getString(if (exact) R.string.check_exact else R.string.check_inexact))
            add(getString(when {
                restricted -> R.string.check_restricted
                optimized -> R.string.check_optimized
                else -> R.string.check_free
            }))
            add(if (at <= 0) getString(R.string.check_wait) else getString(
                if (prefs.isStale(place.region, place.group)) R.string.tv_updated_stale else R.string.v2_updated, kyivStamp(at)))
        }.joinToString("\n")
        findViewById<TextView>(R.id.set_log_sub).setText(
            if (AppLog.hasCrash(this)) R.string.v2_log_crash_sub else R.string.v2_log_sub,
        )
    }

    private fun share() {
        val d = Data(this, place, Store.load(this)?.region(place.region), LocalDateTime.now(KYIV))
        if (!d.configured) return
        val text = buildString {
            append(d.place.displayName(this@HomeActivity)).append(" · ").append(where(d)).append('\n')
            d.warning?.let { appendLine(it.detail(this@HomeActivity)) }
            d.snap.today?.let { append(getString(R.string.intervals_today, Notifier.describe(this@HomeActivity, it))).append('\n') }
            d.snap.tomorrow?.let { append(getString(R.string.intervals_tomorrow, Notifier.describe(this@HomeActivity, it))).append('\n') }
            append(getString(R.string.app_name))
        }
        val days = listOfNotNull(d.snap.today, d.snap.tomorrow)
        val choices = mutableListOf(getString(R.string.share_text))
        if (days.isNotEmpty()) choices.add(getString(R.string.share_image))
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle(R.string.v2_share).setItems(choices.toTypedArray()) { _, index ->
                if (index == 0) {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    startActivity(Intent.createChooser(send, null))
                } else {
                    ScheduleCard.share(this, where(d), days, d.warning?.detail(this), null)
                }
            }.show()
    }
}
