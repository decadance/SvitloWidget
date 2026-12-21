package app.svitlograf

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.loadingindicator.LoadingIndicator
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import java.text.Collator
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private val sp: SharedPreferences by lazy { getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE) }
    private var shownRegions: List<RegionData> = emptyList()
    private var regionsKey: Pair<Feed?, String>? = null
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key in setOf("fetched_at", "last_error", "update_available")) runOnUiThread {
            if (!isFinishing && !isDestroyed) refresh()
        }
    }

    private val minuteOptions = listOf(5, 10, 15, 30, 60)
    private var checkingUpdates = false
    private var downloading = false
    private var installWhenAllowed = false

    private val pickChannel = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringExtra(MapActivity.EXTRA_CHANNEL)?.let { setChannel(it) }
    }
    private var checkingChannel = false

    /** The address being edited; always one of prefs.places. */
    private val place: Place
        get() = prefs.place(prefs.selectedPlace) ?: prefs.places.first().also { prefs.selectedPlace = it.id }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (forwardHome(intent)) return
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        Notifier.createChannels(this)
        Sync.schedulePeriodic(this)
        if (Store.load(this) == null) Sync.now(this)
        selectFromIntent(intent)

        val scroll = findViewById<View>(R.id.scroll)
        ViewCompat.setOnApplyWindowInsetsListener(scroll.parent as View) { root, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.updatePadding(left = bars.left, right = bars.right)
            scroll.updatePadding(bottom = maxOf(bars.bottom, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom))
            insets
        }

        findViewById<MaterialAutoCompleteTextView>(R.id.region).setOnItemClickListener { _, _, pos, _ ->
            val r = shownRegions.getOrNull(pos) ?: return@setOnItemClickListener
            val p = place
            if (r.id == p.region) return@setOnItemClickListener
            placeChanged(p.copy(region = r.id, group = p.group?.takeIf { it in r.groups.keys }))
        }

        findViewById<TextInputEditText>(R.id.name).apply {
            setOnEditorActionListener { v, action, _ ->
                if (action == EditorInfo.IME_ACTION_DONE) { saveName(v.text.toString()); v.clearFocus() }
                false
            }
            setOnFocusChangeListener { v, has -> if (!has) saveName((v as TextView).text.toString()) }
        }

        // refresh() sets these to the saved values, so only real changes get past the comparison.
        findViewById<MaterialSwitch>(R.id.sw_on).setOnCheckedChangeListener { _, c ->
            if (c != place.notifyOn) prefs.updatePlace(place.copy(notifyOn = c))
        }
        findViewById<MaterialSwitch>(R.id.sw_off).setOnCheckedChangeListener { _, c ->
            if (c != place.notifyOff) prefs.updatePlace(place.copy(notifyOff = c))
        }
        findViewById<MaterialSwitch>(R.id.sw_changes).setOnCheckedChangeListener { _, c ->
            if (c != place.notifyChanges) prefs.updatePlace(place.copy(notifyChanges = c))
        }
        findViewById<MaterialSwitch>(R.id.sw_before).setOnCheckedChangeListener { _, c ->
            if (c != place.notifyBefore) { prefs.updatePlace(place.copy(notifyBefore = c)); Alarms.reschedule(this); refresh() }
        }

        findViewById<MaterialSwitch>(R.id.sw_live).setOnCheckedChangeListener { _, c ->
            if (c == prefs.liveUpdates) return@setOnCheckedChangeListener
            prefs.liveUpdates = c
            Live.refresh(this)
            Alarms.reschedule(this)
            // Android 16+: the status bar chip can be switched off per app; offer the setting right away.
            if (c && Build.VERSION.SDK_INT >= 36 && !Live.canPromote(this)) runCatching {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }
        // Prototype builds: fake outages to walk the live notification through its phases.
        findViewById<View>(R.id.debug_card).visibility = if (BuildConfig.DEBUG) View.VISIBLE else View.GONE
        if (BuildConfig.DEBUG) {
            findViewById<MaterialButton>(R.id.btn_debug_soon).setOnClickListener { Live.debugOutage(this, 2, 7); refresh() }
            findViewById<MaterialButton>(R.id.btn_debug_now).setOnClickListener { Live.debugOutage(this, -1, 30); refresh() }
            findViewById<MaterialButton>(R.id.btn_debug_end).setOnClickListener { Live.debugOutage(this, -28, 2); refresh() }
            findViewById<MaterialButton>(R.id.btn_debug_clear).setOnClickListener { Live.clearDebug(this); refresh() }
        }

        if (mode == null || mode == MODE_WIDGETS) setupLooks()

        // Expressive loading indicator over the widget while a refresh runs; kept up briefly so it doesn't flash.
        val loading = findViewById<LoadingIndicator>(R.id.loading)
        var shownAt = 0L
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData("sync_now").observe(this) { infos ->
            if (infos.any { it.state == WorkInfo.State.RUNNING }) {
                if (loading.visibility != View.VISIBLE) { shownAt = SystemClock.uptimeMillis(); loading.visibility = View.VISIBLE }
            } else if (loading.visibility == View.VISIBLE) {
                val wait = (900 - (SystemClock.uptimeMillis() - shownAt)).coerceAtLeast(0)
                loading.postDelayed({ loading.visibility = View.GONE }, wait)
            }
        }

        val minutes = findViewById<MaterialButtonToggleGroup>(R.id.minutes)
        minuteOptions.forEach { m -> minutes.addView(toggle(minutes, getString(R.string.minutes_fmt, m), m)) }
        minutes.check(if (prefs.minutesBefore in minuteOptions) prefs.minutesBefore else 15)
        minutes.addOnButtonCheckedListener { _, id, checked ->
            if (!checked || id == prefs.minutesBefore) return@addOnButtonCheckedListener
            prefs.minutesBefore = id
            Alarms.reschedule(this)
        }

        val language = findViewById<MaterialButtonToggleGroup>(R.id.language)
        val langs = listOf("" to R.string.lang_system, "uk" to R.string.lang_uk, "en" to R.string.lang_en)
        langs.forEachIndexed { i, (_, label) -> language.addView(toggle(language, getString(label), 100 + i)) }
        val current = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')
        language.check(100 + langs.indexOfFirst { it.first == current }.coerceAtLeast(0))
        language.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            val tag = langs[id - 100].first
            if (tag == current) return@addOnButtonCheckedListener
            AppLanguage.set(this, tag)
        }

        // SvitloBot channel: pick on the map, paste a link, or share it here from Telegram.
        findViewById<MaterialButton>(R.id.btn_sb_map).setOnClickListener {
            pickChannel.launch(Intent(this, MapActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btn_sb_check).setOnClickListener {
            val text = findViewById<TextInputEditText>(R.id.sb_link).text?.toString().orEmpty()
            setChannel(Svitlobot.channelInText(text) ?: place.channel ?: return@setOnClickListener toastBadLink())
        }
        findViewById<MaterialButton>(R.id.btn_sb_remove).setOnClickListener {
            findViewById<TextInputEditText>(R.id.sb_link).setText("")
            placeChanged(place.copy(channel = null, notifyOn = false, notifyOff = false))
        }
        findViewById<TextInputEditText>(R.id.sb_link).setOnEditorActionListener { v, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) {
                v.clearFocus()
                Svitlobot.channelInText(v.text.toString())?.let { setChannel(it) } ?: toastBadLink()
            }
            false
        }

        findViewById<MaterialButton>(R.id.btn_dtek_address).setOnClickListener {
            startActivity(Intent(this, AddressActivity::class.java).putExtra(AddressActivity.EXTRA_PLACE, place.id))
        }
        findViewById<MaterialButton>(R.id.btn_refresh).setOnClickListener { Sync.now(this) }
        findViewById<MaterialButton>(R.id.btn_widget).setOnClickListener { pinWidget() }
        findViewById<MaterialButton>(R.id.btn_delete).setOnClickListener { confirmDelete() }
        findViewById<MaterialButton>(R.id.btn_notif).setOnClickListener {
            runCatching { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }
        }
        findViewById<MaterialButton>(R.id.btn_exact).setOnClickListener {
            if (Build.VERSION.SDK_INT >= 31) {
                runCatching { startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:$packageName".toUri())) }
            }
        }
        findViewById<MaterialButton>(R.id.btn_battery).setOnClickListener { askBattery() }
        findViewById<MaterialButton>(R.id.btn_privacy).setOnClickListener {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, PRIVACY_URL.toUri())) }
        }
        findViewById<MaterialButton>(R.id.btn_check_updates).apply {
            visibility = if (Updates.enabled) View.VISIBLE else View.GONE
            setOnClickListener { checkUpdates(manual = true) }
        }
        findViewById<MaterialButton>(R.id.update_button).setOnClickListener { startUpdate() }
        setupMode()

        // 2.0 opens this screen for one part only: the home screen asks for notifications when they're turned on.
        if (mode == null && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    /**
     * 2.0: the launcher icon, 1.x pinned shortcuts and old widget taps still name this activity.
     * Anything that isn't one of its parts (address, widgets, about) or a shared link goes on to the new home screen.
     */
    /** Set once this activity has handed off to HomeActivity and is only finishing. */
    private var forwarded = false

    private fun forwardHome(i: Intent?): Boolean {
        if (i == null || i.getStringExtra(EXTRA_MODE) != null || i.action == Intent.ACTION_SEND) return false
        startActivity(Intent(this, HomeActivity::class.java).apply { i.extras?.let { putExtras(it) } }
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        forwarded = true
        finish()
        return true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (forwardHome(intent)) return
        val modeChanged = intent.getStringExtra(EXTRA_MODE) != mode
        setIntent(intent)
        selectFromIntent(intent)
        if (modeChanged) { recreate(); return }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (forwarded) return
        sp.registerOnSharedPreferenceChangeListener(listener)
        // Language may have changed: refresh channel names and the home-screen widgets.
        Notifier.createChannels(this)
        Widget.updateAll(this)
        Live.refresh(this)
        Shortcuts.update(this)
        Alarms.reschedule(this)
        refresh()
        if (Updates.dueForCheck(this)) checkUpdates(manual = false)
        if (installWhenAllowed && Installer.canInstall(this)) { installWhenAllowed = false; startUpdate() }
    }

    override fun onPause() {
        if (!forwarded) {
            sp.unregisterOnSharedPreferenceChangeListener(listener)
            Previews.publish(this)
        }
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }

    private fun selectFromIntent(intent: Intent?) {
        when (intent?.action) {
            Shortcuts.ACTION_REFRESH -> {
                Sync.now(this)
                snack(getString(R.string.refreshing))
                return
            }
            Shortcuts.ACTION_MAP -> {
                pickChannel.launch(Intent(this, MapActivity::class.java))
                return
            }
        }
        if (intent?.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            Svitlobot.channelInText(text)?.let { setChannel(it) } ?: toastBadLink()
            return
        }
        val id = intent?.getIntExtra(EXTRA_PLACE, -1) ?: -1
        if (id > 0 && prefs.place(id) != null) prefs.selectedPlace = id
    }

    // --- SvitloBot channel (prototype) ---

    private fun toastBadLink() = snack(getString(R.string.sb_bad_link), long = true)

    private fun snack(text: CharSequence, long: Boolean = false, action: Int = 0, onAction: () -> Unit = {}) =
        Snackbar.make(findViewById(R.id.scroll), text, if (long) Snackbar.LENGTH_LONG else Snackbar.LENGTH_SHORT)
            .apply { if (action != 0) setAction(action) { onAction() } }
            .show()

    /** Attaches the channel to the current address and checks it right away. */
    private fun setChannel(name: String) {
        val p = if (place.channel == name) place else place.copy(channel = name, notifyOn = false, notifyOff = false)
        prefs.updatePlace(p)
        findViewById<TextInputEditText>(R.id.sb_link).setText(getString(R.string.sb_link_fmt, name))
        checkingChannel = true
        refresh()
        val appCtx = applicationContext
        thread {
            val state = Svitlobot.check(appCtx, name, p)
            runOnUiThread {
                checkingChannel = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                // An address without a schedule yet takes the channel's one.
                val now = place
                if (!now.configured && now.channel == name && state.region != null && state.group != null) {
                    placeChanged(now.copy(region = state.region, group = state.group))
                } else {
                    Widget.updateAll(this)
                    refresh()
                }
            }
        }
    }

    private fun describeDtek(p: Place): CharSequence {
        val a = p.address ?: return getString(R.string.dtek_card_hint)
        if (!a.consented) return a.label() + "\n" + getString(R.string.dtek_paused)
        val st = Dtek.state(this, p.id)
        val h = st?.house
        val line = when {
            st == null -> ""
            h != null && h.unplanned -> getString(R.string.dtek_card_outage, h.reason, h.end?.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm, d.MM")) ?: "?")
            h != null -> getString(R.string.dtek_no_outage)
            else -> getString(R.string.dtek_failed, st.error)
        }
        val checked = st?.takeIf { it.checkedAt > 0 }?.let { getString(R.string.dtek_card_checked, java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(it.checkedAt))) }.orEmpty()
        return listOf(a.label(), line, checked).filter { it.isNotEmpty() }.joinToString("\n")
    }

    private fun describeChannel(p: Place, feed: Feed?): String {
        val name = p.channel ?: return getString(R.string.sb_hint)
        if (checkingChannel) return getString(R.string.sb_checking)
        val s = Svitlobot.state(this, name) ?: return getString(R.string.sb_checking)
        if (s.checkedAt == 0L) return getString(R.string.sb_failed, s.error.orEmpty())
        if (s.error == "no_posts") return getString(R.string.sb_no_posts, s.title)
        val lines = mutableListOf(s.title)
        if (s.on != null && s.since != null) {
            val today = LocalDateTime.now(KYIV).toLocalDate()
            val at = s.since.format(if (s.since.toLocalDate() == today) hmFmt else footerFmt)
            lines += getString(if (s.on) R.string.sb_now_on else R.string.sb_now_off, at)
        }
        val lang = lang()
        fun label(region: String?, group: String?) =
            "${feed?.region(region)?.name(lang) ?: region}, ${getString(R.string.group_fmt, group)}"
        lines += when {
            s.region != null && s.region == p.region && s.group == p.group -> getString(R.string.sb_group_same, label(s.region, s.group))
            s.region != null && p.configured -> getString(R.string.sb_group_other, label(s.region, s.group))
            s.region != null -> getString(R.string.sb_group_found, label(s.region, s.group))
            s.candidates.size > 1 -> getString(R.string.sb_group_many, s.candidates.take(4).joinToString(", ") {
                label(it.substringBefore('|'), it.substringAfter('|'))
            })
            else -> getString(R.string.sb_group_unknown)
        }
        s.error?.let { lines += getString(R.string.sb_last_error, it) }
        return lines.joinToString("\n")
    }

    private fun placeChanged(p: Place) {
        prefs.updatePlace(p)
        Store.reseed(this, p)
        if (p.region == Volyn.ID && System.currentTimeMillis() - prefs.volynFetchedAt > 15 * 60_000) Sync.now(this)
        Widget.updateAll(this)
        Live.refresh(this)
        Shortcuts.update(this)
        Alarms.reschedule(this)
        refresh()
    }

    private fun saveName(raw: String) {
        val name = raw.trim()
        if (name != place.name) placeChanged(place.copy(name = name))
    }

    private fun addPlace() {
        if (prefs.places.size >= Place.MAX) return
        val p = prefs.addPlace()
        prefs.selectedPlace = p.id
        refresh()
        findViewById<TextInputEditText>(R.id.name).requestFocus()
    }

    private fun confirmDelete() {
        val p = place
        MaterialAlertDialogBuilder(this)
            .setMessage(getString(R.string.delete_place_confirm, p.displayName(this)))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                prefs.deletePlace(p.id)
                Widget.updateAll(this)
                Alarms.reschedule(this)
                Live.refresh(this)
                Shortcuts.update(this)
                if (mode == MODE_PLACE) finish() else refresh()
            }
            .show()
    }

    /** "Widget look": one size at a time in a swipeable pager, with its look picker, a description and an add button. */
    private class LookPage(val bucket: Compact.Bucket, val stage: FrameLayout, val frame: FrameLayout, val desc: TextView, val group: ChipGroup)

    /** A 2.0 widget offered as one more look of the size it is placed at. Picking it only previews it; classic looks also restyle existing widgets. */
    private class V2Look(val cls: Class<out Widget>, val kind: V2Widgets.Kind, val name: Int, val desc: Int)

    private fun v2Looks(b: Compact.Bucket): List<V2Look> = when (b) {
        Compact.Bucket.S22 -> listOf(V2Look(WidgetDay::class.java, V2Widgets.Kind.DAY, R.string.v2l_day, R.string.v2w_day_desc))
        Compact.Bucket.S42 -> listOf(
            V2Look(WidgetStatus::class.java, V2Widgets.Kind.STATUS, R.string.v2l_status, R.string.v2w_status_desc),
            V2Look(WidgetNext::class.java, V2Widgets.Kind.NEXT, R.string.v2l_next, R.string.v2w_next_desc),
            V2Look(WidgetPlaces::class.java, V2Widgets.Kind.PLACES, R.string.v2l_places, R.string.v2w_places_desc),
        )
        else -> emptyList()
    }

    /** Page index → the 2.0 look picked on it; absent means the page shows its classic look. */
    private val v2Pick = mutableMapOf<Int, Int>()

    private fun lookChipId(bi: Int, look: Int) = 1000 + bi * 10 + look
    private fun v2ChipId(bi: Int, j: Int) = 1000 + bi * 10 + 5 + j
    private val lookPages = mutableMapOf<Int, LookPage>()
    private var lookPlace: Place? = null
    private var lookRegion: RegionData? = null
    private var lookSyncing = false

    private fun setupLooks() {
        val box = findViewById<android.widget.LinearLayout>(R.id.widget_looks)
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val all = Compact.Bucket.values()
        val card = com.google.android.material.card.MaterialCardView(this).apply {
            setCardBackgroundColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorSurfaceContainer, 0))
            cardElevation = 0f
            strokeWidth = 0
            radius = 28 * d
            setContentPadding(0, dp(14), 0, dp(16))
        }
        val col = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL }

        // Size selector, kept in step with the pager below.
        // Filter chips, each with a small grid icon of the size's footprint on a 4×3 home screen.
        val sizes = ChipGroup(this).apply { isSingleSelection = true; isSelectionRequired = true; isSingleLine = false }
        val iconTint = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(
                com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSecondaryContainer, 0),
                com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, 0),
            ),
        )
        val chips = all.mapIndexed { i, b ->
            Chip(this).apply {
                setChipDrawable(com.google.android.material.chip.ChipDrawable.createFromAttributes(
                    this@MainActivity, null, 0, com.google.android.material.R.style.Widget_Material3_Chip_Filter))
                id = View.generateViewId()
                text = b.label
                isCheckable = true
                isCheckedIconVisible = false
                chipIcon = footprint(b)
                isChipIconVisible = true
                chipIconTint = iconTint
                chipIconSize = 20 * d
            }.also { sizes.addView(it) }
        }
        // Sizes wrap like the looks below, so none is ever half hidden.
        val chipScroll = FrameLayout(this).apply {
            setPadding(dp(16), 0, dp(16), 0)
            addView(sizes)
        }
        col.addView(chipScroll)

        val pager = androidx.recyclerview.widget.RecyclerView(this)
        val lm = androidx.recyclerview.widget.LinearLayoutManager(this, androidx.recyclerview.widget.LinearLayoutManager.HORIZONTAL, false)
        pager.layoutManager = lm
        pager.overScrollMode = View.OVER_SCROLL_NEVER
        // RecyclerView is focusable in touch mode; when it or a page child gains or loses focus the scroll view
        // scrolls to whatever takes it next. The pager needs no focus: taps still reach its buttons.
        pager.isFocusable = false
        pager.isFocusableInTouchMode = false
        pager.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        androidx.recyclerview.widget.PagerSnapHelper().attachToRecyclerView(pager)
        // All pages up front, so each can be measured: they all take the tallest one's height and the pager never jumps.
        val pages = all.mapIndexed { i, b -> lookPage(b, i) }
        pager.post {
            val w = pager.width.takeIf { it > 0 } ?: return@post
            val tallest = pages.maxOf {
                it.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                it.measuredHeight
            }
            pages.forEach { it.minimumHeight = tallest }
            pager.requestLayout()
        }
        pager.adapter = object : androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
            override fun getItemCount() = all.size
            // One view type per page: each keeps its own toggle ids and is never rebound to another size.
            override fun getItemViewType(position: Int) = position
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : androidx.recyclerview.widget.RecyclerView.ViewHolder(pages[viewType]) {}
            override fun onBindViewHolder(holder: androidx.recyclerview.widget.RecyclerView.ViewHolder, position: Int) = renderLook(position)
        }
        col.addView(pager, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })

        // Page dots under the pager.
        val dots = android.widget.LinearLayout(this).apply { gravity = android.view.Gravity.CENTER; setPadding(0, dp(10), 0, 0) }
        val dotOn = com.google.android.material.color.MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, 0)
        val dotOff = com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, 0)
        val dotViews = all.map {
            View(this).also { v -> dots.addView(v, android.widget.LinearLayout.LayoutParams(dp(6), dp(6)).apply { marginStart = dp(3); marginEnd = dp(3) }) }
        }
        fun markDots(pos: Int) = dotViews.forEachIndexed { i, v ->
            v.layoutParams = (v.layoutParams as android.widget.LinearLayout.LayoutParams).apply { width = dp(if (i == pos) 16 else 6) }
            v.background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 3 * d; setColor(if (i == pos) dotOn else dotOff) }
        }
        markDots(0)
        col.addView(dots)

        // The widgets screen opens on 4×2 with the 2.0 status card: the newest look first.
        val start = if (mode == MODE_WIDGETS) Compact.Bucket.S42.ordinal.also { v2Pick[it] = 0 } else 0
        sizes.check(chips[start].id)
        if (start != 0) {
            markDots(start); lm.scrollToPosition(start)
        }
        sizes.setOnCheckedStateChangeListener { _, ids ->
            val checked = ids.firstOrNull() ?: return@setOnCheckedStateChangeListener
            val pos = chips.indexOfFirst { it.id == checked }.takeIf { it >= 0 } ?: return@setOnCheckedStateChangeListener
            markDots(pos)
            if (!lookSyncing) pager.smoothScrollToPosition(pos)
        }
        pager.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: androidx.recyclerview.widget.RecyclerView, state: Int) {
                if (state != androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_IDLE) return
                val pos = lm.findFirstCompletelyVisibleItemPosition().takeIf { it >= 0 } ?: return
                val chip = chips.getOrNull(pos) ?: return
                if (sizes.checkedChipId == chip.id) return
                lookSyncing = true
                sizes.check(chip.id)
                lookSyncing = false
            }
        })
        card.addView(col)
        box.addView(card, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** A size's footprint on a 4×3 grid of home-screen cells: its cells solid, the rest faint. Tinted by the chip. */
    private fun footprint(b: Compact.Bucket): android.graphics.drawable.Drawable {
        val d = resources.displayMetrics.density
        val (cols, rows) = when (b) {
            Compact.Bucket.S11 -> 1 to 1; Compact.Bucket.S21 -> 2 to 1; Compact.Bucket.S12 -> 1 to 2
            Compact.Bucket.S22 -> 2 to 2; Compact.Bucket.S41 -> 4 to 1; Compact.Bucket.S42 -> 4 to 2
            Compact.Bucket.S43 -> 4 to 3
        }
        val cell = 4f * d; val gap = 1.2f * d
        val w = 4 * cell + 3 * gap; val h = 3 * cell + 2 * gap
        val size = (20 * d).toInt()
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val x0 = (size - w) / 2; val y0 = (size - h) / 2
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
        for (r in 0 until 3) for (k in 0 until 4) {
            paint.alpha = if (k < cols && r < rows) 255 else 70
            val l = x0 + k * (cell + gap); val t = y0 + r * (cell + gap)
            c.drawRoundRect(l, t, l + cell, t + cell, 1.2f * d, 1.2f * d, paint)
        }
        return android.graphics.drawable.BitmapDrawable(resources, bmp)
    }

    /** One page: a large live preview on a wallpaper-like stage, the look picker, a line about the look, and an add button. */
    private fun lookPage(b: Compact.Bucket, bi: Int): View {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val page = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
            layoutParams = androidx.recyclerview.widget.RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val stage = FrameLayout(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 24 * d
                setColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorSurfaceContainerHighest, 0))
            }
            clipChildren = false
        }
        val frame = FrameLayout(this)
        stage.addView(frame, FrameLayout.LayoutParams(dp(b.previewW), dp(b.previewH), android.view.Gravity.CENTER))
        // Previews are live RemoteViews with their own click intents; this layer keeps taps on the page.
        stage.addView(View(this).apply { isClickable = true }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        page.addView(stage, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(STAGE_DP)))

        page.addView(TextView(this).apply {
            text = b.label
            setTextAppearance(R.style.Type_TitleMedium)
            setTextColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOnSurface, 0))
            setPadding(dp(4), dp(14), 0, 0)
        })
        val names = resources.getStringArray(b.names)
        // Looks wrap onto a second line instead of scrolling: every look stays in sight.
        val group = ChipGroup(this).apply {
            isSingleSelection = true; isSelectionRequired = true; isSingleLine = false
            chipSpacingHorizontal = dp(8); chipSpacingVertical = dp(4)
        }
        fun chip(label: String, id: Int) = (layoutInflater.inflate(R.layout.item_chip, group, false) as Chip).apply { this.id = id; text = label }
        names.forEachIndexed { i, label -> group.addView(chip(label, lookChipId(bi, i))) }
        v2Looks(b).forEachIndexed { j, l -> group.addView(chip(getString(l.name), v2ChipId(bi, j)).apply { chipIcon = getDrawable(R.drawable.ic_v2_new); isChipIconVisible = true }) }
        group.check(v2Pick[bi]?.let { v2ChipId(bi, it) } ?: lookChipId(bi, prefs.widgetVariant(b)))
        group.setOnCheckedStateChangeListener { _, ids ->
            val id = ids.firstOrNull() ?: return@setOnCheckedStateChangeListener
            val off = id - 1000 - bi * 10
            if (off >= 5) {
                if (v2Pick[bi] == off - 5) return@setOnCheckedStateChangeListener
                v2Pick[bi] = off - 5
                renderLook(bi)
                return@setOnCheckedStateChangeListener
            }
            val wasV2 = v2Pick.remove(bi) != null
            if (off == prefs.widgetVariant(b)) { if (wasV2) renderLook(bi); return@setOnCheckedStateChangeListener }
            prefs.setWidgetVariant(b, off)
            Widget.updateAll(this)
            // Only the previews change. A full refresh() also resets the address fields and chip groups above,
            // and the screen jumped up to them after every tap.
            renderLook(bi)
            renderPreview(place, lookRegion)
        }
        page.addView(group, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        val desc = TextView(this).apply {
            setTextAppearance(R.style.Type_BodyMedium)
            setTextColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOnSurfaceVariant, 0))
            setPadding(dp(4), dp(10), dp(4), 0)
            minLines = 2
        }
        // The description takes any extra height, so the add button stays at the bottom of every page.
        page.addView(desc, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        page.addView(MaterialButton(this).apply {
            setText(R.string.looks_add)
            setIconResource(R.drawable.ic_add)
            setOnClickListener { v2Pick[bi]?.let { pinProvider(v2Looks(b)[it].cls) } ?: pinLook(b, prefs.widgetVariant(b)) }
        }, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        lookPages[bi] = LookPage(b, stage, frame, desc, group)
        return page
    }

    /** Draws page [i]'s preview in the chosen look, scaled up to fill the stage. */
    private fun renderLook(i: Int) {
        val pg = lookPages[i] ?: return
        val b = pg.bucket
        val v2 = v2Pick[i]?.let { v2Looks(b).getOrNull(it) }
        val look = prefs.widgetVariant(b)
        pg.desc.text = if (v2 != null) getString(v2.desc) else resources.getStringArray(lookDescs(b)).getOrNull(look).orEmpty()
        val chipId = if (v2 != null) v2ChipId(i, v2Pick[i]!!) else lookChipId(i, look)
        if (pg.group.checkedChipId != chipId) pg.group.check(chipId)
        val p = lookPlace ?: return
        val d = resources.displayMetrics.density
        pg.frame.removeAllViews()
        val views = if (v2 != null) {
            V2Widgets.build(this, v2.kind, p, b.previewW, b.previewH, LocalDateTime.now(KYIV), prefs, Store.load(this), 0)
        } else {
            val opts = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, b.previewW)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, b.previewH)
            }
            Widget.build(this, p, opts, region = lookRegion, prefs = prefs)
        }
        runCatching { pg.frame.addView(views.apply(applicationContext, pg.frame)) }
        val stageW = (pg.stage.width.takeIf { it > 0 } ?: (resources.displayMetrics.widthPixels - (64 * d).toInt())).toFloat()
        val scale = minOf((stageW - 40 * d) / (b.previewW * d), (STAGE_DP - 36) / b.previewH.toFloat(), 2.2f)
        pg.frame.scaleX = scale; pg.frame.scaleY = scale
    }

    private fun lookDescs(b: Compact.Bucket) = when (b) {
        Compact.Bucket.S11 -> R.array.looks_11_desc; Compact.Bucket.S21 -> R.array.looks_21_desc
        Compact.Bucket.S12 -> R.array.looks_12_desc; Compact.Bucket.S22 -> R.array.looks_22_desc
        Compact.Bucket.S41 -> R.array.looks_41_desc; Compact.Bucket.S42 -> R.array.looks_42_desc
        Compact.Bucket.S43 -> R.array.looks_43_desc
    }

    private fun refreshLookPreviews(p: Place, region: RegionData?) {
        lookPlace = p; lookRegion = region
        lookPages.keys.forEach { renderLook(it) }
    }

    /** Pins this size in this look ([Widget.pinTarget]); the callback gives the new widget this look and the current address. */
    private fun pinLook(b: Compact.Bucket, look: Int) {
        val mgr = getSystemService(AppWidgetManager::class.java)
        if (!mgr.isRequestPinAppWidgetSupported) { snack(getString(R.string.add_widget_manual), long = true); return }
        val provider = Widget.pinTarget(b, look)
        val callback = android.app.PendingIntent.getBroadcast(
            this, 2000 + b.ordinal * 10 + look,
            Intent(this, Widget::class.java).setAction(Widget.ACTION_PINNED)
                .putExtra(Widget.EXTRA_PLACE, place.id).putExtra(Widget.EXTRA_BUCKET, b.key).putExtra(Widget.EXTRA_LOOK, look),
            (if (Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0) or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, b.previewW)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, b.previewH)
        }
        val preview = Widget.build(this, place, opts, prefs = prefs, style = { if (it == b) look else prefs.widgetVariant(it) })
        mgr.requestPinAppWidget(ComponentName(this, provider), Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) }, callback)
    }

    private fun toggle(parent: ViewGroup, label: String, id: Int): MaterialButton =
        (layoutInflater.inflate(R.layout.item_toggle, parent, false) as MaterialButton).apply {
            this.id = id
            text = label
        }

    /** The widget preview at the top, rendered from the same RemoteViews as the home-screen widget. */
    private fun renderPreview(p: Place, region: RegionData?) {
        val preview = findViewById<FrameLayout>(R.id.preview)
        preview.removeAllViews()
        val widthDp = (resources.displayMetrics.widthPixels / resources.displayMetrics.density - 32).toInt()
        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 260)
        }
        // Plain app context: the AppCompat inflater would swap in views RemoteViews cannot drive.
        preview.addView(Widget.build(this, p, opts, region = region, prefs = prefs).apply(applicationContext, preview))
    }

    fun refresh() {
        val feed = Store.load(this)
        val lang = lang()
        val places = prefs.places
        val p = place

        // Address chips + "add"
        val chips = findViewById<ChipGroup>(R.id.places)
        chips.setOnCheckedStateChangeListener(null)
        chips.removeAllViews()
        places.forEach { pl ->
            val chip = layoutInflater.inflate(R.layout.item_chip, chips, false) as Chip
            chip.id = View.generateViewId()
            chip.text = pl.displayName(this)
            chip.tag = pl.id
            chip.isChecked = pl.id == p.id
            chips.addView(chip)
        }
        if (places.size < Place.MAX) {
            val add = layoutInflater.inflate(R.layout.item_chip_add, chips, false) as Chip
            add.setOnClickListener { addPlace() }
            chips.addView(add)
        }
        chips.setOnCheckedStateChangeListener { group, ids ->
            val id = ids.firstOrNull()?.let { group.findViewById<Chip>(it).tag as? Int } ?: return@setOnCheckedStateChangeListener
            if (id != prefs.selectedPlace) {
                currentFocus?.clearFocus()
                prefs.selectedPlace = id
                refresh()
            }
        }

        findViewById<TextView>(R.id.place_section).text =
            if (places.size > 1) p.displayName(this) else getString(R.string.section_location)
        val nameView = findViewById<TextInputEditText>(R.id.name)
        if (!nameView.hasFocus()) nameView.setText(p.name)

        // Region dropdown
        val region = feed?.region(p.region)
        val regionView = findViewById<MaterialAutoCompleteTextView>(R.id.region)
        val nextKey = feed to lang
        if (regionsKey != nextKey) {
            val collator = Collator.getInstance(locale())
            shownRegions = feed?.regions.orEmpty().sortedWith(compareBy(collator) { it.name(lang) })
            regionView.setAdapter(ArrayAdapter(this, android.R.layout.simple_list_item_1, shownRegions.map { it.name(lang) }))
            regionsKey = nextKey
        }
        regionView.setText(region?.name(lang) ?: "", false)
        findViewById<View>(R.id.region_layout).isEnabled = feed != null
        if (feed == null) regionView.setText(getString(R.string.no_data_yet), false)

        val staleNote = findViewById<TextView>(R.id.stale_note)
        val heldAt = prefs.heldAt(region?.id, p.group)
        staleNote.text = when {
            heldAt != null && Held.isWhole(this, region?.id) -> getString(R.string.stale_held, kyivStamp(heldAt))
            heldAt != null -> getString(R.string.stale_partial, kyivStamp(heldAt))
            region != null && prefs.isStale(region.id, p.group) -> getString(R.string.stale_failed, kyivStamp(prefs.fetchedAt(region.id, p.group)))
            else -> null
        }
        staleNote.visibility = if (staleNote.text.isNullOrEmpty()) View.GONE else View.VISIBLE

        // Group chips
        val groups = findViewById<ChipGroup>(R.id.groups)
        groups.setOnCheckedStateChangeListener(null)
        groups.removeAllViews()
        region?.sortedGroups?.forEach { g ->
            val chip = layoutInflater.inflate(R.layout.item_chip, groups, false) as Chip
            chip.id = View.generateViewId()
            chip.text = g
            chip.tag = g
            chip.isChecked = g == p.group
            groups.addView(chip)
        }
        groups.setOnCheckedStateChangeListener { group, ids ->
            val g = ids.firstOrNull()?.let { group.findViewById<Chip>(it).tag as String }
            if (g != place.group) placeChanged(place.copy(group = g))
        }

        findViewById<TextView>(R.id.sb_status).text = describeChannel(p, feed)
        val sbLink = findViewById<TextInputEditText>(R.id.sb_link)
        findViewById<TextView>(R.id.dtek_status).text = describeDtek(p)
        findViewById<MaterialButton>(R.id.btn_dtek_address).setText(if (p.address != null) R.string.dtek_card_change else R.string.dtek_card_add)
        if (!sbLink.hasFocus()) sbLink.setText(p.channel?.let { getString(R.string.sb_link_fmt, it) } ?: "")
        findViewById<View>(R.id.btn_sb_remove).visibility = if (p.channel != null) View.VISIBLE else View.GONE

        findViewById<MaterialSwitch>(R.id.sw_changes).isChecked = p.notifyChanges
        findViewById<View>(R.id.fact_options).visibility = if (p.channel != null) View.VISIBLE else View.GONE
        findViewById<MaterialSwitch>(R.id.sw_on).isChecked = p.notifyOn
        findViewById<MaterialSwitch>(R.id.sw_off).isChecked = p.notifyOff
        findViewById<MaterialSwitch>(R.id.sw_before).isChecked = p.notifyBefore
        findViewById<MaterialSwitch>(R.id.sw_live).isChecked = prefs.liveUpdates
        if (BuildConfig.DEBUG) findViewById<TextView>(R.id.debug_status).text = debugStatus()
        findViewById<View>(R.id.btn_delete).visibility = if (places.size > 1) View.VISIBLE else View.INVISIBLE

        if (mode == null) renderPreview(p, region)
        if (mode == null || mode == MODE_WIDGETS) refreshLookPreviews(p, region)

        // Permission card
        val needNotif = Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        val needExact = places.any { it.notifyBefore } && !Alarms.canExact(this)
        val restricted = !getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        findViewById<View>(R.id.btn_notif).visibility = if (needNotif) View.VISIBLE else View.GONE
        findViewById<View>(R.id.btn_exact).visibility = if (needExact) View.VISIBLE else View.GONE
        findViewById<View>(R.id.btn_battery).visibility = if (restricted) View.VISIBLE else View.GONE
        findViewById<View>(R.id.perm_card).visibility = if (needNotif || needExact || restricted) View.VISIBLE else View.GONE

        refreshUpdateCard()

        // Footer
        val f = prefs.fetchedAt
        val time = if (f == 0L) getString(R.string.footer_never)
        else LocalDateTime.ofInstant(Instant.ofEpochMilli(f), KYIV).format(footerFmt)
        val lines = mutableListOf(getString(R.string.footer_updated, time))
        prefs.lastError?.let { lines += getString(R.string.footer_error, it) }
        lines += getString(R.string.footer_source)
        lines += getString(R.string.footer_version, BuildConfig.VERSION_NAME)
        findViewById<TextView>(R.id.footer).text = lines.joinToString("\n")
        applyMode()
    }

    // --- 2.0: this screen opens as one part at a time (address, widgets, about), with a back arrow ---

    private val mode: String? get() = intent?.getStringExtra(EXTRA_MODE)

    private fun setupMode() {
        val m = mode ?: return
        val collapsing = findViewById<com.google.android.material.appbar.CollapsingToolbarLayout>(R.id.collapsing)
        collapsing.title = when (m) {
            MODE_WIDGETS -> getString(R.string.v2_widgets_title)
            MODE_ABOUT -> getString(R.string.v2_about_title)
            else -> place.displayName(this)
        }
        findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar).apply {
            setNavigationIcon(R.drawable.ic_v2_back)
            navigationContentDescription = getString(R.string.v2_back)
            setNavigationOnClickListener { finish() }
            // Address screen: delete sits in the top bar, where it can be found (never for the last address).
            if (m == MODE_PLACE && prefs.places.size > 1) {
                menu.add(0, 1, 0, R.string.delete_place).setIcon(R.drawable.ic_v2_delete)
                    .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
                setOnMenuItemClickListener { confirmDelete(); true }
            }
        }
    }

    private fun pinProvider(cls: Class<out Widget>) {
        val mgr = getSystemService(AppWidgetManager::class.java)
        if (!mgr.isRequestPinAppWidgetSupported) { snack(getString(R.string.add_widget_manual), long = true); return }
        val callback = android.app.PendingIntent.getBroadcast(
            this, 5000 + place.id,
            Intent(this, Widget::class.java).setAction(Widget.ACTION_PINNED).putExtra(Widget.EXTRA_PLACE, place.id),
            (if (Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0) or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val kind = V2Widgets.kindOfClass(cls)
        val extras = Bundle()
        if (kind != null) extras.putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, V2Widgets.preview(this, place, kind, LocalDateTime.now(KYIV)))
        mgr.requestPinAppWidget(ComponentName(this, cls), extras, callback)
    }

    /** Hides every part of the screen that doesn't belong to the open mode. */
    private fun applyMode() {
        val m = mode ?: return
        val content = findViewById<View>(R.id.widget_looks).parent as ViewGroup
        fun top(id: Int): View {
            var v: View = findViewById(id)
            while (v.parent !== content) v = v.parent as View
            return v
        }
        fun idx(id: Int) = content.indexOfChild(top(id))
        val keep = mutableSetOf<View>()
        when (m) {
            MODE_PLACE -> {
                (idx(R.id.place_section)..idx(R.id.btn_delete)).forEach { keep += content.getChildAt(it) }
                keep += top(R.id.stale_note)
                findViewById<View>(R.id.btn_widget).visibility = View.GONE
                // The name is the title and delete is in the top bar: no second copy of either.
                findViewById<View>(R.id.place_section).visibility = View.GONE
                findViewById<View>(R.id.btn_delete).visibility = View.GONE
            }
            MODE_WIDGETS -> {
                (idx(R.id.widget_looks) - 2..idx(R.id.widget_looks)).forEach { keep += content.getChildAt(it) }
                (content.getChildAt(idx(R.id.widget_looks) - 1) as? TextView)?.setText(R.string.v2_looks_hint)
            }
            MODE_ABOUT -> {
                keep += top(R.id.update_card); keep += top(R.id.footer); keep += top(R.id.btn_check_updates)
                if (BuildConfig.DEBUG) keep += top(R.id.debug_card)
            }
        }
        for (i in 0 until content.childCount) content.getChildAt(i).let { if (it !in keep) it.visibility = View.GONE }
    }

    // --- updates (GitHub build) ---

    private fun refreshUpdateCard() {
        val card = findViewById<View>(R.id.update_card)
        val r = if (Updates.enabled) Updates.available(this) else null
        if (r == null) { card.visibility = View.GONE; return }
        card.visibility = View.VISIBLE
        findViewById<TextView>(R.id.update_title).text = getString(R.string.update_title, r.versionName)
        val notes = findViewById<TextView>(R.id.update_notes)
        notes.text = r.notes(lang()).orEmpty()
        notes.visibility = if (notes.text.isNullOrBlank()) View.GONE else View.VISIBLE
        findViewById<View>(R.id.update_button).isEnabled = !downloading
    }

    private fun checkUpdates(manual: Boolean) {
        if (checkingUpdates) return
        checkingUpdates = true
        val appCtx = applicationContext
        thread {
            val r = Updates.check(appCtx)
            runOnUiThread {
                checkingUpdates = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                refreshUpdateCard()
                if (manual && r == null) snack(getString(R.string.up_to_date))
            }
        }
    }

    private fun startUpdate() {
        val r = Updates.available(this) ?: return
        if (downloading) return
        if (!Installer.canInstall(this)) {
            installWhenAllowed = true
            Toast.makeText(this, R.string.update_allow, Toast.LENGTH_LONG).show()
            Installer.openInstallPermission(this)
            return
        }
        downloading = true
        val bar = findViewById<LinearProgressIndicator>(R.id.update_progress)
        val button = findViewById<MaterialButton>(R.id.update_button)
        bar.visibility = View.VISIBLE
        bar.isIndeterminate = false
        button.isEnabled = false
        val appCtx = applicationContext
        thread {
            val result = runCatching {
                Updates.download(appCtx, r) { share ->
                    val pct = (share * 100).toInt()
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        bar.setProgressCompat(pct, true)
                        button.text = getString(R.string.update_downloading, pct)
                    }
                }
            }
            runOnUiThread {
                downloading = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                bar.visibility = View.GONE
                button.isEnabled = true
                button.setText(R.string.update_install)
                result.onSuccess { Installer.install(this, it) }
                result.onFailure { e ->
                    snack(getString(R.string.update_failed, e.message ?: e.javaClass.simpleName), long = true, action = R.string.retry) { startUpdate() }
                }
            }
        }
    }

    // --- system settings ---

    @SuppressLint("BatteryLife")
    private fun askBattery() {
        // The direct exemption dialog is only allowed outside Google Play; the Play build opens the system list.
        if (BuildConfig.DIRECT_BATTERY_REQUEST) {
            val ok = runCatching {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:$packageName".toUri()))
            }.isSuccess
            if (ok) return
        }
        runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }

    private fun pinWidget() {
        val mgr = getSystemService(AppWidgetManager::class.java)
        if (!mgr.isRequestPinAppWidgetSupported) {
            snack(getString(R.string.add_widget_manual), long = true)
            return
        }
        // The system adds the new widget id to this broadcast, so it must be mutable.
        val callback = android.app.PendingIntent.getBroadcast(
            this, place.id,
            Intent(this, Widget::class.java).setAction(Widget.ACTION_PINNED).putExtra(Widget.EXTRA_PLACE, place.id),
            (if (Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0) or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Shows this address's real widget in the "Add widget?" dialog instead of the static layout.
        val extras = Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, Previews.views(this@MainActivity, place)) }
        mgr.requestPinAppWidget(ComponentName(this, Widget::class.java), extras, callback)
    }

    private fun debugStatus(): String {
        val d = prefs.debugOutage
        val lines = mutableListOf(
            if (d == null) getString(R.string.debug_none) else getString(R.string.debug_active, d.start.format(hmFmt), d.end.format(hmFmt)),
            getString(R.string.debug_shown, prefs.liveIds.size),
        )
        if (Build.VERSION.SDK_INT >= 36) lines += getString(if (Live.canPromote(this)) R.string.debug_chip_on else R.string.debug_chip_off)
        if (!Alarms.canExact(this)) lines += getString(R.string.debug_no_exact)
        return lines.joinToString("\n")
    }

    companion object {
        /** Height of the stage the "Widget look" preview sits on. */
        private const val STAGE_DP = 250
        const val EXTRA_PLACE = "place"
        const val EXTRA_MODE = "mode"
        const val MODE_PLACE = "place"
        const val MODE_WIDGETS = "widgets"
        const val MODE_ABOUT = "about"
        const val PRIVACY_URL = "https://beta.decadance.me/svitlograf/privacy.html"
        private val footerFmt = DateTimeFormatter.ofPattern("dd.MM HH:mm", Locale.US)
        private val hmFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    }
}
