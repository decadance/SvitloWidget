package app.svitlograf

import android.content.Context
import android.content.SharedPreferences
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import java.time.LocalDateTime

/** Ліхтарик and Іскра in the Зараз card, with the Гардероб (Play build only; see [HeroMascot]). */
object Mascots {
    fun create(activity: HomeActivity, frame: FrameLayout, render: () -> Unit): HeroMascot? = Hero(activity, frame, render)
}

private class Hero(private val a: HomeActivity, private val frame: FrameLayout, private val render: () -> Unit) : HeroMascot {
    private companion object {
        const val MASCOT_CHARACTER = "mascot_character"
        /** Ліхтарик's worn items, comma-separated MascotView.Item names. */
        const val MASCOT_WEAR = "mascot_wear"
        /** Іскра's worn items, comma-separated IskraItem names. */
        const val ISKRA_WEAR = "iskra_wear"
        const val ISKRA_HERO_FRAMING = "iskra_hero_framing"
        // Debug builds only: the mascot debug panel's overrides.
        const val DBG_MOOD = "dbg_mascot_mood"
        const val DBG_TONE = "dbg_mascot_tone"
        const val DBG_SPEED = "dbg_mascot_speed"
        const val DBG_FRAMING = "dbg_mascot_framing"
    }

    private val sp: SharedPreferences = a.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
    private val mascot = MascotView(a).apply { id = R.id.hero_mascot }

    init {
        // Sized in fit() to fill the free corner right of the text, above the fact chip.
        val dp = a.resources.displayMetrics.density
        frame.addView(mascot, frame.indexOfChild(a.findViewById(R.id.hero_debug)),
            FrameLayout.LayoutParams((160 * dp).toInt(), (160 * dp).toInt(), Gravity.TOP or Gravity.END))
        // Re-check support purchases (refunds, other devices) and refresh what the mascot wears.
        if (Unlocks.selling) SupportStore.start(a) {
            mascot.wear = wearing()
            mascot.iskraWear = iskraWearing()
        }
        mascot.setOnClickListener { openWardrobe() }
        if (BuildConfig.DEBUG) mascot.setOnLongClickListener { openDebug(); true }
        fit()
    }

    override val debugTone: Power? get() = dbgTone()
    override val debugOn: Boolean get() = dbgTone() != null || dbgMood() != null || dbgSpeed() != 1f || dbgFraming() != null

    override fun show(visible: Boolean, configured: Boolean, state: Power, now: LocalDateTime, since: LocalDateTime?, change: LocalDateTime?,
                      offTodayMin: Int, deviation: Deviation) {
        mascot.apply {
            visibility = if (visible) View.VISIBLE else View.GONE
            // Debug builds: `--es mascot SAD` shows a mood without waiting for the schedule.
            val forced = dbgMood() ?: if (BuildConfig.DEBUG) a.intent?.getStringExtra("mascot")?.let { n -> MascotView.Mood.entries.firstOrNull { it.name == n } } else null
            val ch = mascotCharacter()
            character = ch
            framing = heroFraming(ch)
            countdownVisible = change != null
            speed = dbgSpeed()
            wear = wearing()
            iskraWear = iskraWearing()
            if (visible) mood = forced ?: MascotView.moodFor(configured, state, now, since, change, offTodayMin, deviation)
        }
    }

    /**
     * Ліхтарик fills the free corner of the hero card: right of the status text and the countdown,
     * from the card's top edge down to just above the fact chip, the wave and the buttons. He shrinks when the text needs the room
     * (long status, large font) and hides if too little is left.
     */
    private fun fit() {
        val r = android.graphics.Rect()
        val dp = a.resources.displayMetrics.density
        fun box(id: Int): android.graphics.Rect? {
            val v = a.findViewById<View>(id)
            if (v.visibility != View.VISIBLE || v.width == 0) return null
            r.set(0, 0, v.width, v.height); frame.offsetDescendantRectToMyCoords(v, r); return android.graphics.Rect(r)
        }
        frame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (!sp.getBoolean(HomeActivity.MASCOT_ON, true)) return@addOnLayoutChangeListener
            // Text widths, not their containers: the views are wrap_content inside full-width rows.
            val textRight = listOf(R.id.hero_status, R.id.hero_since, R.id.hero_next, R.id.hero_countdown)
                .mapNotNull { box(it)?.right }.maxOrNull() ?: 0
            // Above everything under the text: the «факт» chip, the wave and always the buttons. Without SvitloBot
            // and with no countdown (no change until the end of the schedule) only the buttons are left, and he
            // used to reach down over them.
            val bottom = listOfNotNull(box(R.id.hero_fact), box(R.id.hero_wave), box(R.id.hero_actions))
                .minOfOrNull { it.top }.let { it ?: frame.height } - (4 * dp).toInt()
            // A fixed box at the right of the card, clear of the texts, the countdown and the «факт» chip.
            // It depends only on the card's text, never on what he wears, so the card keeps its height and he
            // keeps his place; MascotView fits him (and his outfit) inside it.
            val right = frame.width - (14 * dp).toInt()
            val left = maxOf(textRight + (8 * dp).toInt(), right - (180 * dp).toInt())
            val top = (6 * dp).toInt()
            // At least 1 px: with no room (long text, large font) the raw size goes negative, and comparing the
            // stored 1 px with it re-posted the layout params on every pass, an endless relayout.
            val w = (right - left).coerceAtLeast(1); val h = (bottom - top).coerceAtLeast(1)
            val show = w >= (72 * dp).toInt() && h >= (72 * dp).toInt()
            val lp = mascot.layoutParams as FrameLayout.LayoutParams
            val end = frame.width - right
            if (lp.width != w || lp.height != h || lp.topMargin != top || lp.marginEnd != end) {
                lp.width = w; lp.height = h; lp.topMargin = top; lp.marginEnd = end
                mascot.post { mascot.layoutParams = lp }
            }
            val vis = if (show) View.VISIBLE else View.INVISIBLE
            if (mascot.visibility != View.GONE && mascot.visibility != vis) mascot.post { mascot.visibility = vis }
        }
    }

    // --- Mascot & Wardrobe ---

    private fun mascotCharacter(): MascotView.Character =
        sp.getString(MASCOT_CHARACTER, null)?.let { n -> MascotView.Character.entries.firstOrNull { it.name == n } }
            ?: MascotView.Character.LANTERN

    private fun savedIskraHeroFraming(): MascotView.Framing =
        sp.getString(ISKRA_HERO_FRAMING, null)?.let { n -> MascotView.Framing.entries.firstOrNull { it.name == n } }
            ?: MascotView.Framing.WAIST

    private fun heroFraming(ch: MascotView.Character): MascotView.Framing =
        if (ch == MascotView.Character.ISKRA) (dbgFraming() ?: savedIskraHeroFraming())
        else MascotView.Framing.FULL

    // Only owned items are worn: a refund (or the GitHub build) quietly drops the paid ones.
    private fun wearing(): Set<MascotView.Item> = Unlocks.ownedLantern(
        MascotView.Item.sanitizeWear(
            sp.getString(MASCOT_WEAR, "").orEmpty().split(',')
                .mapNotNull { n -> MascotView.Item.entries.firstOrNull { it.name == n } },
        ),
        Unlocks.isSupporter(a),
    )

    private fun iskraWearing(): Set<IskraItem> = Unlocks.ownedIskra(
        IskraItem.sanitizeWear(
            sp.getString(ISKRA_WEAR, "").orEmpty().split(',')
                .mapNotNull { n -> IskraItem.entries.firstOrNull { it.name == n } },
        ),
        Unlocks.isSupporter(a),
    )

    /** Tap on the mascot: opens the Material 3 Wardrobe studio for Ліхтарик & Іскра. */
    private fun openWardrobe() {
        WardrobeSheet.show(
            activity = a,
            initialCharacter = mascotCharacter(),
            initialLanternWear = wearing(),
            initialIskraWear = iskraWearing(),
            initialIskraFraming = savedIskraHeroFraming(),
            hero = mascot,
            onSaveCharacter = { sp.edit().putString(MASCOT_CHARACTER, it.name).apply() },
            onSaveLanternWear = { now -> sp.edit().putString(MASCOT_WEAR, now.joinToString(",") { it.name }).apply() },
            onSaveIskraWear = { now -> sp.edit().putString(ISKRA_WEAR, now.joinToString(",") { it.name }).apply() },
            onSaveIskraFraming = { f -> sp.edit().putString(ISKRA_HERO_FRAMING, f.name).apply() },
        )
    }

    // --- Mascot debug panel (debug builds only) ---

    private fun dbgMood() = if (BuildConfig.DEBUG) sp.getString(DBG_MOOD, null)?.let { n -> MascotView.Mood.entries.firstOrNull { it.name == n } } else null
    private fun dbgTone() = if (BuildConfig.DEBUG) sp.getString(DBG_TONE, null)?.let { n -> Power.entries.firstOrNull { it.name == n } } else null
    private fun dbgSpeed() = if (BuildConfig.DEBUG) sp.getFloat(DBG_SPEED, 1f) else 1f
    private fun dbgFraming() = if (BuildConfig.DEBUG) sp.getString(DBG_FRAMING, null)?.let { n -> MascotView.Framing.entries.firstOrNull { it.name == n } } else null
    private fun dbgText(uk: String, en: String) = if (a.resources.configuration.locales[0].language == "uk") uk else en

    /**
     * A half-height sheet over the Зараз tab: pick character, framing, mood, and card colour, fire one-shot animations
     * and change the idle speed. Overrides stay until set back to Авто; the card shows a DEBUG mark meanwhile.
     */
    override fun openDebug() {
        if (!BuildConfig.DEBUG) return
        val dp = a.resources.displayMetrics.density
                val col = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (4 * dp).toInt(), (20 * dp).toInt(), (24 * dp).toInt())
        }
        fun title(text: String) = col.addView(TextView(a).apply {
            this.text = text
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
            setPadding(0, (14 * dp).toInt(), 0, (6 * dp).toInt())
        })
        fun chips(options: List<Pair<String, String?>>, current: String?, pick: (String?) -> Unit) = col.addView(ChipGroup(a).apply {
            isSingleSelection = true; isSelectionRequired = true
            options.forEach { (label, value) ->
                addView(Chip(a, null, com.google.android.material.R.attr.chipStyle).apply {
                    id = View.generateViewId(); text = label; isCheckable = true; isCheckedIconVisible = false
                    isChecked = value == current
                    setOnClickListener { pick(value) }
                })
            }
        })
        fun put(key: String, value: String?) { sp.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply(); render() }

        col.addView(TextView(a).apply {
            text = dbgText("Маскот: налагодження", "Mascot: debug")
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleLarge)
        })
        title(dbgText("Персонаж", "Character"))
        chips(MascotView.Character.entries.map { a.getString(it.label) to it.name }, mascotCharacter().name) { put(MASCOT_CHARACTER, it) }
        title(dbgText("Кадрування (Іскра)", "Framing (Iskra)"))
        chips(listOf(
            dbgText("Авто (по пояс)", "Auto (waist-up)") to null,
            dbgText("Повний зріст", "Full body") to MascotView.Framing.FULL.name,
            dbgText("По пояс", "Waist-up") to MascotView.Framing.WAIST.name,
            dbgText("Обличчя", "Face") to MascotView.Framing.FACE.name,
        ), dbgFraming()?.name) { put(DBG_FRAMING, it) }
        title(dbgText("Настрій", "Mood"))
        chips(listOf(dbgText("Авто", "Auto") to null) + MascotView.Mood.entries.map { a.getString(it.label) to it.name }, dbgMood()?.name) { put(DBG_MOOD, it) }
        title(dbgText("Колір картки", "Card colour"))
        chips(listOf(
            dbgText("Авто", "Auto") to null,
            dbgText("Зелена · світло є", "Green · power on") to Power.ON.name,
            dbgText("Червона · світла немає", "Red · power off") to Power.OFF.name,
            dbgText("Невідомо", "Unknown") to Power.UNKNOWN.name,
        ), dbgTone()?.name) { put(DBG_TONE, it) }
        title(dbgText("Анімації", "Animations"))
        col.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            listOf(dbgText("Підскок", "Bounce") to { mascot.bounce() }, dbgText("Моргнути", "Blink") to { mascot.blink() }, dbgText("Озирнутись", "Look") to { mascot.glance() })
                .forEachIndexed { i, (label, act) ->
                    addView(MaterialButton(a, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                        text = label; setOnClickListener { act() }
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (i > 0) marginStart = (8 * dp).toInt() })
                }
        })
        val speedLabel = TextView(a).apply {
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
            setPadding(0, (14 * dp).toInt(), 0, 0)
        }
        fun showSpeed(v: Float) { speedLabel.text = dbgText("Швидкість анімацій: %.2f×", "Animation speed: %.2f×").format(v) }
        col.addView(speedLabel)
        showSpeed(dbgSpeed())
        col.addView(com.google.android.material.slider.Slider(a).apply {
            valueFrom = 0.5f; valueTo = 2f; stepSize = 0.25f; value = dbgSpeed()
            addOnChangeListener { _, v, _ ->
                showSpeed(v); mascot.speed = v
                sp.edit().apply { if (v == 1f) remove(DBG_SPEED) else putFloat(DBG_SPEED, v) }.apply()
            }
            addOnSliderTouchListener(object : com.google.android.material.slider.Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: com.google.android.material.slider.Slider) {}
                override fun onStopTrackingTouch(slider: com.google.android.material.slider.Slider) { render() }
            })
        })
        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(a)
        col.addView(MaterialButton(a).apply {
            text = dbgText("Скинути все", "Reset all")
            setOnClickListener { sp.edit().remove(DBG_MOOD).remove(DBG_TONE).remove(DBG_SPEED).remove(DBG_FRAMING).apply(); render(); sheet.dismiss() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (12 * dp).toInt() })
        sheet.setContentView(androidx.core.widget.NestedScrollView(a).apply { addView(col) })
        sheet.window?.setDimAmount(0f)
        // Half height, so the card stays visible above it.
        sheet.behavior.peekHeight = (a.resources.displayMetrics.heightPixels * 0.5f).toInt()
        sheet.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED
        sheet.show()
    }
}
