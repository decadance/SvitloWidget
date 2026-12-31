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
    private var shownRegions: List<QueueCatalog.Region> = emptyList()
    private var regionsKey: Triple<Feed?, String, String?>? = null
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
        if (Glass.enabled(this)) Glass.install(findViewById(android.R.id.content))
        prefs = Prefs(this)
        Notifier.createChannels(this)
        Sync.schedulePeriodic(this)
        if (Store.load(this) == null) Sync.now(this)
        selectFromIntent(intent)

        val scroll = findViewById<View>(R.id.scroll)
        ViewCompat.setOnApplyWindowInsetsListener(scroll.parent as View) { root, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.updatePadding(left = bars.left, right = bars.right)
            val inset = maxOf(bars.bottom, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom)
            if (mode == MODE_WIDGETS) {
                findViewById<View>(R.id.pin_footer).updatePadding(bottom = inset + px(8))
            } else scroll.updatePadding(bottom = inset)
            insets
        }

        findViewById<MaterialAutoCompleteTextView>(R.id.region).setOnItemClickListener { _, _, pos, _ ->
            val r = shownRegions.getOrNull(pos) ?: return@setOnItemClickListener
            val p = place
            if (r.id == p.region) return@setOnItemClickListener
            placeChanged(p.copy(region = r.id, group = null))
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
        if (mode == MODE_ABOUT) {
            findViewById<View>(R.id.about_tour).setOnClickListener {
                startActivity(Intent(this, OnboardingActivity::class.java))
            }
            if (BuildConfig.DEBUG) findViewById<View>(R.id.footer).setOnLongClickListener {
                setResult(RESULT_OK, Intent().putExtra("tools", true))
                finish()
                true
            }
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
                val suggested = if (now.id == p.id && now.region == p.region && now.group == p.group)
                    QueueCatalog.applyHint(now, state) else now
                if (suggested != now) {
                    placeChanged(suggested)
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
            st.error == "house_not_found" || System.currentTimeMillis() - st.checkedAt !in 0 until Dtek.FRESH_MS ->
                getString(R.string.dtek_unconfirmed)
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
        if (s.error == "no_posts" && s.on == null) return getString(R.string.sb_page_unreadable)
        if (s.checkedAt == 0L && s.on == null) return getString(R.string.sb_failed, s.error.orEmpty())
        val lines = mutableListOf(s.title)
        if (s.on != null && s.since != null) {
            val today = LocalDateTime.now(KYIV).toLocalDate()
            val at = s.since.format(if (s.since.toLocalDate() == today) hmFmt else footerFmt)
            val fresh = Facts.fresh(s, System.currentTimeMillis()) != null
            lines += getString(when {
                !fresh && s.on -> R.string.sb_last_on_unconfirmed
                !fresh -> R.string.sb_last_off_unconfirmed
                s.on -> R.string.sb_now_on
                else -> R.string.sb_now_off
            }, at)
        } else lines += getString(R.string.v2_fact_unknown)
        if (s.checkedAt > 0) lines += getString(R.string.sb_checked, kyivStamp(s.checkedAt))
        val lang = lang()
        fun label(region: String?, group: String?) =
            "${QueueCatalog.name(feed, region, lang) ?: region}, ${getString(R.string.group_fmt, group)}"
        val candidates = s.candidates.filter { p.region == null || it.substringBefore('|') == p.region }
        lines += when {
            s.region != null && s.region == p.region && s.group == p.group -> getString(R.string.sb_group_same, label(s.region, s.group))
            p.region != null && s.region != null && s.region != p.region -> getString(R.string.sb_group_no_region_match)
            s.region != null && p.configured -> getString(R.string.sb_group_other, label(s.region, s.group))
            s.region != null -> getString(R.string.sb_group_found, label(s.region, s.group))
            candidates.size > 1 -> getString(R.string.sb_group_many, candidates.take(4).joinToString(", ") {
                label(it.substringBefore('|'), it.substringAfter('|'))
            })
            p.region != null && s.candidates.isNotEmpty() && candidates.isEmpty() -> getString(R.string.sb_group_no_region_match)
            else -> getString(R.string.sb_group_unknown)
        }
        s.error?.let { lines += if (it == "no_posts") getString(R.string.sb_page_unreadable) else getString(R.string.sb_last_error, it) }
        return lines.joinToString("\n")
    }

    private fun placeChanged(p: Place) {
        prefs.updatePlace(p)
        Store.reseed(this, p)
        Sync.onSelection(this, p)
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

    private fun setupLooks() {
        val box = findViewById<android.widget.LinearLayout>(R.id.widget_looks)
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val all = Compact.Bucket.values()
        val col = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL }
        col.addView(caption(R.string.ui_size, 14, true).apply {
            setPadding(dp(4), dp(10), 0, dp(6))
            setTextColor(tone(androidx.appcompat.R.attr.colorPrimary))
        })
        val sizes = android.widget.LinearLayout(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
        val rail = android.widget.HorizontalScrollView(this).apply {
            isFillViewport = true
            isHorizontalScrollBarEnabled = false
            addView(sizes, -2, -2)
        }
        col.addView(rail, -1, -2)
        val chips = all.mapIndexed { i, b ->
            MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                isSaveEnabled = false
                text = b.label
                textSize = 13f
                setSingleLine()
                ellipsize = null
                setPaddingRelative(dp(5), 0, dp(5), 0)
                minimumWidth = dp(43)
                minWidth = dp(43)
                minHeight = dp(48)
                sizes.addView(this, android.widget.LinearLayout.LayoutParams(-2, -2, 1f).apply {
                    if (i > 0) marginStart = dp(4)
                })
            }
        }
        fun mark(pos: Int) {
            chips.forEachIndexed { i, chip ->
                val active = i == pos
                chip.isSelected = active
                chip.cornerRadius = dp(if (active) 26 else 14)
                chip.strokeWidth = if (active) 0 else dp(1)
                chip.backgroundTintList = android.content.res.ColorStateList.valueOf(
                    if (active) chip.tone(androidx.appcompat.R.attr.colorPrimary) else android.graphics.Color.TRANSPARENT)
                chip.setTextColor(chip.tone(if (active) com.google.android.material.R.attr.colorOnPrimary
                    else com.google.android.material.R.attr.colorOnSurface))
            }
            rail.post { rail.smoothScrollTo(chips[pos].let { it.left + (it.width - rail.width) / 2 }, 0) }
        }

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
        val start = if (mode == MODE_WIDGETS) Compact.Bucket.S42.ordinal.also { v2Pick[it] = 0 } else 0
        val pages = all.mapIndexed { i, b -> lookPage(b, i) }
        pager.adapter = object : androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
            override fun getItemCount() = all.size
            // One view type per page: each keeps its own toggle ids and is never rebound to another size.
            override fun getItemViewType(position: Int) = position
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : androidx.recyclerview.widget.RecyclerView.ViewHolder(pages[viewType]) {}
            override fun onBindViewHolder(holder: androidx.recyclerview.widget.RecyclerView.ViewHolder, position: Int) = renderLook(position)
        }
        col.addView(pager, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })

        mark(start)
        lm.scrollToPosition(start)
        chips.forEachIndexed { index, chip ->
            chip.setOnClickListener {
                pager.stopScroll()
                mark(index)
                lm.scrollToPositionWithOffset(index, 0)
            }
        }
        val add = findViewById<MaterialButton>(R.id.pin_widget)
        pager.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: androidx.recyclerview.widget.RecyclerView, state: Int) {
                add.isEnabled = state == androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_IDLE
                if (add.isEnabled) lm.findFirstCompletelyVisibleItemPosition().takeIf { it >= 0 }?.let { mark(it) }
            }
        })
        box.addView(col, -1, -2)
        if (mode == MODE_WIDGETS) {
            val toolbar = findViewById<com.google.android.material.appbar.CollapsingToolbarLayout>(R.id.collapsing)
            toolbar.layoutParams = (toolbar.layoutParams as com.google.android.material.appbar.AppBarLayout.LayoutParams).apply {
                height = findViewById<View>(R.id.toolbar).layoutParams.height
                scrollFlags = 0
            }
            toolbar.isTitleEnabled = false
            findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar).setTitle(R.string.v2_widgets_title)
            val footer = findViewById<View>(R.id.pin_footer)
            val scroll = findViewById<View>(R.id.scroll)
            footer.visibility = View.VISIBLE
            footer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                if (scroll.paddingBottom != footer.height) scroll.updatePadding(bottom = footer.height)
            }
            add.setOnClickListener {
                val i = lm.findFirstCompletelyVisibleItemPosition()
                if (i !in all.indices) return@setOnClickListener
                val b = all[i]
                v2Pick[i]?.let { pinProvider(v2Looks(b)[it].cls) } ?: pinLook(b, prefs.widgetVariant(b))
            }
        }
    }

    private fun lookPage(b: Compact.Bucket, bi: Int): View {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val page = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutParams = androidx.recyclerview.widget.RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val stage = FrameLayout(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 24 * d
                setColor(com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorSurfaceContainerHighest, 0))
            }
            clipToOutline = true
            addView(landscape(), -1, -1)
        }
        val frame = FrameLayout(this).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        stage.addView(frame, FrameLayout.LayoutParams(dp(b.previewW), dp(b.previewH), android.view.Gravity.CENTER))
        // Previews are live RemoteViews with their own click intents; this layer keeps taps on the page.
        stage.addView(View(this).apply { isClickable = true }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        page.addView(stage, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(STAGE_DP)))

        page.addView(caption(R.string.ui_variant, 14, true).apply {
            setTextColor(tone(androidx.appcompat.R.attr.colorPrimary))
            setPadding(dp(4), dp(14), 0, 0)
        })
        val names = resources.getStringArray(b.names)
        // Looks wrap onto a second line instead of scrolling: every look stays in sight.
        val group = ChipGroup(this).apply {
            isSingleSelection = true; isSelectionRequired = true; isSingleLine = false
            chipSpacingHorizontal = dp(8); chipSpacingVertical = dp(4)
        }
        fun chip(label: String, id: Int) = (layoutInflater.inflate(R.layout.item_chip, group, false) as Chip).apply { this.id = id; text = label }
        v2Looks(b).forEachIndexed { j, l -> group.addView(chip(getString(l.name), v2ChipId(bi, j))) }
        names.forEachIndexed { i, label -> group.addView(chip(label, lookChipId(bi, i))) }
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
        page.addView(desc, -1, -2)
        lookPages[bi] = LookPage(b, stage, frame, desc, group)
        return page
    }

    /** Draws page [i]'s preview in the chosen look, scaled up to fill the stage. */
    private fun renderLook(i: Int) {
        val pg = lookPages[i] ?: return
        val b = pg.bucket
        val v2 = v2Pick[i]?.let { v2Looks(b).getOrNull(it) }
        val look = prefs.widgetVariant(b)
        pg.desc.text = if (v2 != null) getString(v2.desc) else listOf(
            resources.getStringArray(lookDescs(b)).getOrNull(look).orEmpty(), getString(R.string.ui_classic)
        ).joinToString(" ")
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
        val stageW = (pg.stage.width.takeIf { it > 0 } ?: (resources.displayMetrics.widthPixels - (32 * d).toInt())).toFloat()
        val scale = minOf((stageW - 36 * d) / (b.previewW * d), (STAGE_DP - 36) / b.previewH.toFloat(), 2.2f)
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
        val nextKey = Triple(feed, lang, p.region)
        if (regionsKey != nextKey) {
            val collator = Collator.getInstance(locale())
            shownRegions = QueueCatalog.regions(feed, p.region).sortedWith(compareBy(collator) { it.name(lang) })
            regionView.setAdapter(ArrayAdapter(this, android.R.layout.simple_list_item_1, shownRegions.map { it.name(lang) }))
            regionsKey = nextKey
        }
        regionView.setText(QueueCatalog.name(feed, p.region, lang).orEmpty(), false)
        findViewById<View>(R.id.region_layout).isEnabled = shownRegions.isNotEmpty()

        val staleNote = findViewById<TextView>(R.id.stale_note)
        val heldAt = prefs.heldAt(region?.id, p.group)
        staleNote.text = when {
            prefs.disputed(p.region, p.group) -> getString(R.string.disputed_detail)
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
        findViewById<TextView>(R.id.group_hint).setText(QueueCatalog.hint(feed, p))
        QueueCatalog.groups(feed, p.region, p.group).forEach { g ->
            val chip = layoutInflater.inflate(R.layout.item_chip, groups, false) as Chip
            chip.id = View.generateViewId()
            chip.text = g
            chip.tag = g
            chip.isChecked = g == p.group
            groups.addView(chip)
        }
        if (Glass.enabled(this)) Glass.chips(groups)
        groups.setOnCheckedStateChangeListener { group, ids ->
            val g = ids.firstOrNull()?.let { group.findViewById<Chip>(it).tag as String }
            if (g != place.group) {
                val before = place.group
                placeChanged(place.copy(group = g))
                if (Glass.enabled(this)) {
                    val tags = (0 until groups.childCount).map { groups.getChildAt(it).tag }
                    Glass.move(groups, tags.indexOf(before), tags.indexOf(g))
                }
            }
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
                keep += top(R.id.widget_looks)
            }
            MODE_ABOUT -> {
                keep += top(R.id.update_card); keep += top(R.id.footer); keep += top(R.id.btn_check_updates)
                keep += top(R.id.about_tour)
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
