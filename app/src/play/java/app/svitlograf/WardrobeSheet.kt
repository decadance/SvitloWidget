package app.svitlograf

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors

/**
 * Material 3 Expressive Wardrobe studio for both Ліхтарик and Іскра.
 * Features a pinned interactive character stage (with mood & home-framing toggles),
 * category pill tabs with active indicators, and a 3-column visual item grid.
 */
object WardrobeSheet {
    private val PREVIEW_MOODS = listOf(
        MascotView.Mood.RADIANT to R.string.wear_preview_on,
        MascotView.Mood.CANDLE to R.string.wear_preview_candle,
        MascotView.Mood.JOY to R.string.wear_preview_joy,
        MascotView.Mood.SLEEP to R.string.wear_preview_sleep,
        MascotView.Mood.CHEERFUL to R.string.mascot_cheerful,
        MascotView.Mood.CALM to R.string.mascot_calm,
        MascotView.Mood.THOUGHTFUL to R.string.mascot_thoughtful,
        MascotView.Mood.ALERT to R.string.mascot_alert,
        MascotView.Mood.SAD to R.string.mascot_sad,
        MascotView.Mood.HOPEFUL to R.string.mascot_hopeful,
        MascotView.Mood.CONFUSED to R.string.mascot_confused,
    )

    fun show(
        activity: HomeActivity,
        initialCharacter: MascotView.Character,
        initialLanternWear: Set<MascotView.Item>,
        initialIskraWear: Set<IskraItem>,
        initialIskraFraming: MascotView.Framing,
        hero: MascotView,
        onSaveCharacter: (MascotView.Character) -> Unit,
        onSaveLanternWear: (Set<MascotView.Item>) -> Unit,
        onSaveIskraWear: (Set<IskraItem>) -> Unit,
        onSaveIskraFraming: (MascotView.Framing) -> Unit,
    ) {
        val ctx = activity
        val dp = ctx.resources.displayMetrics.density
        fun d(v: Float) = (v * dp).toInt()
        fun col(attr: Int) = MaterialColors.getColor(hero, attr)

        var activeChar = initialCharacter
        // Paid items can be tried on in the preview (never saved, never on the hero) until any support is bought.
        var supporter = Unlocks.isSupporter(ctx)
        var tryLantern: MascotView.Item? = null
        var tryIskra: IskraItem? = null
        var currentLanternWear = Unlocks.ownedLantern(MascotView.Item.sanitizeWear(initialLanternWear), supporter)
        var currentIskraWear = Unlocks.ownedIskra(IskraItem.sanitizeWear(initialIskraWear), supporter)
        var iskraHeroFraming = initialIskraFraming
        var activeLanternSlot = MascotView.Slot.HEAD
        var activeIskraSlot = IskraSlot.HAIR
        var moodIdx = PREVIEW_MOODS.indexOfFirst { it.first == hero.mood }.let { if (it >= 0) it else 0 }
        var conflictMsg: String? = null
        val handler = Handler(Looper.getMainLooper())
        lateinit var updateHintFn: () -> Unit
        val clearConflict = Runnable {
            conflictMsg = null
            updateHintFn()
        }

        val iskraSpec by lazy { IskraRigSpec.load(ctx.resources) }

        val sheetHeight = (ctx.resources.displayMetrics.heightPixels * 0.88f).toInt()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, sheetHeight)
            setPadding(d(16f), d(8f), d(16f), 0)
        }

        // --- 1. Header Row ---
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(d(4f), 0, 0, d(8f))
        }
        header.addView(TextView(ctx).apply {
            setText(R.string.wear_title)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleLarge)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val resetBtn = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonTonalStyle).apply {
            setText(R.string.wear_reset)
            insetTop = 0; insetBottom = 0
            minHeight = d(36f); minimumHeight = d(36f)
            setPadding(d(14f), 0, d(14f), 0)
        }
        header.addView(resetBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(36f)).apply {
            marginEnd = d(8f)
        })
        val supportBtn = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonStyle).apply {
            setText(R.string.wear_support)
            insetTop = 0; insetBottom = 0
            minHeight = d(36f); minimumHeight = d(36f)
            setPadding(d(14f), 0, d(14f), 0)
            visibility = if (Unlocks.selling && !supporter) View.VISIBLE else View.GONE
        }
        header.addView(supportBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(36f)).apply {
            marginEnd = d(8f)
        })
        val closeBtn = ImageButton(ctx).apply {
            setImageDrawable(CloseXDrawable(col(com.google.android.material.R.attr.colorOnSurfaceVariant), dp))
            contentDescription = ctx.getString(R.string.wear_close)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(col(com.google.android.material.R.attr.colorSurfaceContainerHighest))
            }
            scaleType = ImageView.ScaleType.CENTER
        }
        header.addView(closeBtn, LinearLayout.LayoutParams(d(36f), d(36f)))
        root.addView(header)

        // --- 2. Pinned Live Character Stage ---
        val stageCard = MaterialCardView(ctx).apply {
            radius = 28f * dp
            strokeWidth = 0
            cardElevation = 0f
        }
        val stageCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(12f), d(12f), d(12f), d(10f))
        }

        val switcher = MaterialButtonToggleGroup(ctx).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        MascotView.Character.entries.forEachIndexed { i, ch ->
            val btn = (activity.layoutInflater.inflate(R.layout.item_toggle, switcher, false) as MaterialButton).apply {
                id = 950 + i
                setText(ch.label)
            }
            switcher.addView(btn)
        }
        switcher.check(950 + activeChar.ordinal)
        // The toggle buttons share the width by weight: a wrap_content group left «Ліхтарик» as «Ліхта…».
        stageCol.addView(switcher, LinearLayout.LayoutParams(d(260f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })

        val preview = MascotView(ctx).apply {
            character = activeChar
            framing = MascotView.Framing.FULL
            mood = hero.mood
            wear = currentLanternWear
            iskraWear = currentIskraWear
            speed = hero.speed
        }
        stageCol.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, d(204f)).apply {
            topMargin = d(4f)
        })

        val stageControls = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, d(4f), 0, 0)
        }
        val moodPill = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonTonalStyle).apply {
            insetTop = 0; insetBottom = 0
            minHeight = d(32f); minimumHeight = d(32f)
            setPadding(d(12f), 0, d(12f), 0)
            textSize = 12f
        }
        val framingPill = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonTonalStyle).apply {
            insetTop = 0; insetBottom = 0
            minHeight = d(32f); minimumHeight = d(32f)
            setPadding(d(12f), 0, d(12f), 0)
            textSize = 12f
        }
        stageControls.addView(moodPill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(32f)).apply {
            marginEnd = d(6f)
        })
        stageControls.addView(framingPill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(32f)))
        stageCol.addView(stageControls)
        stageCard.addView(stageCol)
        root.addView(stageCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // --- 3. Category Tabs ---
        val tabsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, d(10f), 0, d(6f))
        }
        val tabsScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            addView(tabsRow)
        }
        root.addView(tabsScroll)

        // --- 4. Inline Hint / Conflict Banner ---
        val hintBanner = TextView(ctx).apply {
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
            setPadding(d(12f), d(6f), d(12f), d(6f))
            visibility = View.GONE
        }
        root.addView(hintBanner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = d(6f)
        })

        // --- 5. Scrollable 3-Column Item Grid ---
        val gridCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, d(2f), 0, d(24f))
        }
        val gridScroll = NestedScrollView(ctx).apply {
            addView(gridCol)
        }
        root.addView(gridScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        fun updateStageTheme() {
            val (pm, pmLabel) = PREVIEW_MOODS[moodIdx]
            preview.mood = pm
            moodPill.setText(pmLabel)
            val isDarkMood = pm.body != MascotView.Body.LIT
            val cardBg = if (isDarkMood) 0xFF1D2432.toInt() else ctx.getColor(R.color.power_on_container)
            val pillBg = if (isDarkMood) 0xFF323B4E.toInt() else ColorUtils.setAlphaComponent(col(androidx.appcompat.R.attr.colorPrimary), 28)
            val pillFg = if (isDarkMood) 0xFFE6ECF7.toInt() else ctx.getColor(R.color.power_on_on_container)
            stageCard.setCardBackgroundColor(cardBg)
            listOf(moodPill, framingPill).forEach {
                it.backgroundTintList = ColorStateList.valueOf(pillBg)
                it.setTextColor(pillFg)
            }
            framingPill.visibility = if (activeChar == MascotView.Character.ISKRA) View.VISIBLE else View.GONE
            framingPill.setText(if (iskraHeroFraming == MascotView.Framing.WAIST) R.string.wear_framing_waist else R.string.wear_framing_full)
            val hasAny = if (activeChar == MascotView.Character.LANTERN) currentLanternWear.isNotEmpty() else currentIskraWear.isNotEmpty()
            resetBtn.visibility = if (hasAny) View.VISIBLE else View.INVISIBLE
        }

        updateHintFn = {
            val cMsg = conflictMsg
            val tryLabel = if (activeChar == MascotView.Character.LANTERN) tryLantern?.label else tryIskra?.label
            val showCandleHint = preview.mood == MascotView.Mood.CANDLE &&
                activeChar == MascotView.Character.LANTERN && activeLanternSlot == MascotView.Slot.HAND
            val showPropHint = activeChar == MascotView.Character.ISKRA && activeIskraSlot == IskraSlot.PROP && !showCandleHint
            when {
                tryLabel != null -> {
                    hintBanner.text = ctx.getString(R.string.wear_locked_try, ctx.getString(tryLabel))
                    hintBanner.setTextColor(col(com.google.android.material.R.attr.colorOnPrimaryContainer))
                    hintBanner.background = GradientDrawable().apply {
                        cornerRadius = 12f * dp
                        setColor(col(com.google.android.material.R.attr.colorPrimaryContainer))
                    }
                    hintBanner.visibility = View.VISIBLE
                }
                cMsg != null -> {
                    hintBanner.text = cMsg
                    hintBanner.setTextColor(col(com.google.android.material.R.attr.colorOnTertiaryContainer))
                    hintBanner.background = GradientDrawable().apply {
                        cornerRadius = 12f * dp
                        setColor(col(com.google.android.material.R.attr.colorTertiaryContainer))
                    }
                    hintBanner.visibility = View.VISIBLE
                }
                showCandleHint -> {
                    hintBanner.setText(R.string.wear_hand_candle_hint)
                    hintBanner.setTextColor(col(com.google.android.material.R.attr.colorOnSurfaceVariant))
                    hintBanner.background = GradientDrawable().apply {
                        cornerRadius = 12f * dp
                        setColor(col(com.google.android.material.R.attr.colorSurfaceContainerHigh))
                    }
                    hintBanner.visibility = View.VISIBLE
                }
                showPropHint -> {
                    hintBanner.setText(R.string.iskra_outfit_prop_hint)
                    hintBanner.setTextColor(col(com.google.android.material.R.attr.colorOnSurfaceVariant))
                    hintBanner.background = GradientDrawable().apply {
                        cornerRadius = 12f * dp
                        setColor(col(com.google.android.material.R.attr.colorSurfaceContainerHigh))
                    }
                    hintBanner.visibility = View.VISIBLE
                }
                else -> hintBanner.visibility = View.GONE
            }
        }

        lateinit var rebuildAll: () -> Unit

        fun addCategoryTab(labelRes: Int, selected: Boolean, hasEquipped: Boolean, onClick: () -> Unit) {
            val tab = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(d(14f), d(7f), d(14f), d(7f))
                background = GradientDrawable().apply {
                    cornerRadius = 18f * dp
                    setColor(col(if (selected) com.google.android.material.R.attr.colorPrimaryContainer else com.google.android.material.R.attr.colorSurfaceContainerHigh))
                }
                setOnClickListener { onClick() }
            }
            if (hasEquipped) {
                tab.addView(View(ctx).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(col(androidx.appcompat.R.attr.colorPrimary))
                    }
                }, LinearLayout.LayoutParams(d(7f), d(7f)).apply { marginEnd = d(6f) })
            }
            tab.addView(TextView(ctx).apply {
                setText(labelRes)
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
                setTextColor(col(if (selected) com.google.android.material.R.attr.colorOnPrimaryContainer else com.google.android.material.R.attr.colorOnSurfaceVariant))
                maxLines = 1
            })
            tabsRow.addView(tab, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = d(6f)
            })
        }

        fun makeTile(labelText: String, thumb: android.graphics.Bitmap, selected: Boolean, locked: Boolean = false, onClick: () -> Unit): MaterialCardView {
            val card = MaterialCardView(ctx).apply {
                radius = 18f * dp
                cardElevation = 0f
                setCardBackgroundColor(col(if (selected) com.google.android.material.R.attr.colorSecondaryContainer else com.google.android.material.R.attr.colorSurfaceContainerLow))
                strokeColor = col(if (selected) androidx.appcompat.R.attr.colorPrimary else com.google.android.material.R.attr.colorOutlineVariant)
                strokeWidth = d(if (selected) 2.2f else 1f)
                setOnClickListener { onClick() }
            }
            val box = FrameLayout(ctx)
            val inner = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(d(8f), d(10f), d(8f), d(10f))
            }
            inner.addView(ImageView(ctx).apply {
                setImageBitmap(thumb)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }, LinearLayout.LayoutParams(d(60f), d(60f)))
            inner.addView(TextView(ctx).apply {
                text = labelText
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelMedium)
                setTextColor(col(if (selected) com.google.android.material.R.attr.colorOnSecondaryContainer else com.google.android.material.R.attr.colorOnSurface))
                setPadding(0, d(6f), 0, 0)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            box.addView(inner, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

            if (locked) {
                box.addView(TextView(ctx).apply {
                    text = "\uD83D\uDD12"
                    textSize = 12f
                    contentDescription = ctx.getString(R.string.wear_locked_badge)
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
                    topMargin = d(6f); marginStart = d(8f)
                })
            }
            if (selected) {
                box.addView(View(ctx).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(col(androidx.appcompat.R.attr.colorPrimary))
                    }
                }, FrameLayout.LayoutParams(d(9f), d(9f), Gravity.TOP or Gravity.END).apply {
                    topMargin = d(8f); marginEnd = d(8f)
                })
            }
            card.addView(box)
            return card
        }

        fun populateGrid(tiles: List<MaterialCardView>) {
            gridCol.removeAllViews()
            var i = 0
            while (i < tiles.size) {
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, d(8f))
                }
                for (cIdx in 0 until 3) {
                    val idx = i + cIdx
                    val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (cIdx < 2) marginEnd = d(8f)
                    }
                    if (idx < tiles.size) row.addView(tiles[idx], lp)
                    else row.addView(View(ctx), lp)
                }
                gridCol.addView(row)
                i += 3
            }
            gridCol.addView(TextView(ctx).apply {
                setText(R.string.wear_hide_hint)
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
                setTextColor(col(com.google.android.material.R.attr.colorOnSurfaceVariant))
                gravity = Gravity.CENTER
                setPadding(0, d(8f), 0, 0)
            })
        }

        rebuildAll = {
            tabsRow.removeAllViews()
            val tiles = ArrayList<MaterialCardView>()
            val defThumb = WardrobeThumbs.forDefault(col(com.google.android.material.R.attr.colorOnSurfaceVariant))

            if (activeChar == MascotView.Character.LANTERN) {
                val catalog = Unlocks.lanternCatalog(Unlocks.selling)
                val slots = MascotView.Slot.entries.filter { s -> catalog.any { it.slot == s } }
                if (activeLanternSlot !in slots) activeLanternSlot = slots.first()
                slots.forEach { slot ->
                    addCategoryTab(slot.label, slot == activeLanternSlot, currentLanternWear.any { it.slot == slot }) {
                        activeLanternSlot = slot
                        conflictMsg = null
                        rebuildAll()
                    }
                }
                val slotItems = catalog.filter { it.slot == activeLanternSlot }
                val activeInSlot = currentLanternWear.firstOrNull { it.slot == activeLanternSlot }
                tiles += makeTile(ctx.getString(R.string.wear_none), defThumb, activeInSlot == null && tryLantern?.slot != activeLanternSlot) {
                    if (tryLantern != null) {
                        tryLantern = null
                        preview.wear = currentLanternWear
                        rebuildAll()
                    }
                    if (activeInSlot != null) {
                        currentLanternWear = MascotView.Item.resolveWear(currentLanternWear, activeInSlot, false)
                        conflictMsg = null
                        preview.wear = currentLanternWear
                        hero.wear = currentLanternWear
                        onSaveLanternWear(currentLanternWear)
                        preview.bounce()
                        rebuildAll()
                    }
                }
                slotItems.forEach { item ->
                    val locked = !Unlocks.owns(item, supporter)
                    tiles += makeTile(ctx.getString(item.label), WardrobeThumbs.forLantern(ctx.resources, item), item in currentLanternWear || item == tryLantern, locked) {
                        if (locked) {
                            tryLantern = if (tryLantern == item) null else item
                            conflictMsg = null
                            preview.wear = tryLantern?.let { MascotView.Item.resolveWear(currentLanternWear, it, true) } ?: currentLanternWear
                            preview.bounce()
                            rebuildAll()
                            return@makeTile
                        }
                        tryLantern = null
                        val willEquip = item !in currentLanternWear
                        val removedCrossSlot = if (willEquip) currentLanternWear.filter { it.conflictsWith(item) && it.slot != item.slot } else emptyList()
                        currentLanternWear = MascotView.Item.resolveWear(currentLanternWear, item, willEquip)
                        handler.removeCallbacks(clearConflict)
                        if (removedCrossSlot.isNotEmpty()) {
                            conflictMsg = ctx.getString(R.string.wear_swapped_conflict, ctx.getString(removedCrossSlot.first().label))
                            handler.postDelayed(clearConflict, 2600)
                        } else {
                            conflictMsg = null
                        }
                        preview.wear = currentLanternWear
                        hero.wear = currentLanternWear
                        onSaveLanternWear(currentLanternWear)
                        preview.bounce()
                        rebuildAll()
                    }
                }
            } else {
                val catalog = Unlocks.iskraCatalog(Unlocks.selling)
                val slots = IskraSlot.entries.filter { s -> catalog.any { it.slot == s } }
                if (activeIskraSlot !in slots) activeIskraSlot = slots.first()
                slots.forEach { slot ->
                    addCategoryTab(slot.label, slot == activeIskraSlot, currentIskraWear.any { it.slot == slot }) {
                        activeIskraSlot = slot
                        conflictMsg = null
                        rebuildAll()
                    }
                }
                val slotItems = catalog.filter { it.slot == activeIskraSlot }
                val activeInSlot = currentIskraWear.firstOrNull { it.slot == activeIskraSlot }
                tiles += makeTile(ctx.getString(R.string.wear_none), defThumb, activeInSlot == null && tryIskra?.slot != activeIskraSlot) {
                    if (tryIskra != null) {
                        tryIskra = null
                        preview.iskraWear = currentIskraWear
                        rebuildAll()
                    }
                    if (activeInSlot != null) {
                        currentIskraWear = IskraItem.resolveWear(currentIskraWear, activeInSlot, false)
                        conflictMsg = null
                        preview.iskraWear = currentIskraWear
                        hero.iskraWear = currentIskraWear
                        onSaveIskraWear(currentIskraWear)
                        preview.bounce()
                        rebuildAll()
                    }
                }
                slotItems.forEach { item ->
                    val locked = !Unlocks.owns(item, supporter)
                    tiles += makeTile(ctx.getString(item.label), WardrobeThumbs.forIskra(ctx.resources, item, iskraSpec), item in currentIskraWear || item == tryIskra, locked) {
                        if (locked) {
                            tryIskra = if (tryIskra == item) null else item
                            conflictMsg = null
                            preview.iskraWear = tryIskra?.let { IskraItem.resolveWear(currentIskraWear, it, true) } ?: currentIskraWear
                            preview.bounce()
                            rebuildAll()
                            return@makeTile
                        }
                        tryIskra = null
                        val willEquip = item !in currentIskraWear
                        val removedCrossSlot = if (willEquip) currentIskraWear.filter { it.conflictsWith(item) && it.slot != item.slot } else emptyList()
                        currentIskraWear = IskraItem.resolveWear(currentIskraWear, item, willEquip)
                        handler.removeCallbacks(clearConflict)
                        if (removedCrossSlot.isNotEmpty()) {
                            conflictMsg = ctx.getString(R.string.wear_swapped_conflict, ctx.getString(removedCrossSlot.first().label))
                            handler.postDelayed(clearConflict, 2600)
                        } else {
                            conflictMsg = null
                        }
                        preview.iskraWear = currentIskraWear
                        hero.iskraWear = currentIskraWear
                        onSaveIskraWear(currentIskraWear)
                        preview.bounce()
                        rebuildAll()
                    }
                }
            }

            populateGrid(tiles)
            updateStageTheme()
            updateHintFn()
        }

        // Actions
        switcher.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            val picked = MascotView.Character.entries[id - 950]
            if (picked == activeChar) return@addOnButtonCheckedListener
            activeChar = picked
            conflictMsg = null
            tryLantern = null
            tryIskra = null
            preview.wear = currentLanternWear
            preview.iskraWear = currentIskraWear
            preview.character = picked
            preview.framing = MascotView.Framing.FULL
            hero.character = picked
            hero.framing = if (picked == MascotView.Character.ISKRA) iskraHeroFraming else MascotView.Framing.FULL
            onSaveCharacter(picked)
            preview.bounce()
            rebuildAll()
        }

        moodPill.setOnClickListener {
            moodIdx = (moodIdx + 1) % PREVIEW_MOODS.size
            preview.bounce()
            updateStageTheme()
            updateHintFn()
        }

        framingPill.setOnClickListener {
            iskraHeroFraming = if (iskraHeroFraming == MascotView.Framing.WAIST) MascotView.Framing.FULL else MascotView.Framing.WAIST
            hero.framing = iskraHeroFraming
            onSaveIskraFraming(iskraHeroFraming)
            updateStageTheme()
        }

        resetBtn.setOnClickListener {
            conflictMsg = null
            tryLantern = null
            tryIskra = null
            if (activeChar == MascotView.Character.LANTERN) {
                currentLanternWear = emptySet()
                preview.wear = currentLanternWear
                hero.wear = currentLanternWear
                onSaveLanternWear(currentLanternWear)
            } else {
                currentIskraWear = emptySet()
                preview.iskraWear = currentIskraWear
                hero.iskraWear = currentIskraWear
                onSaveIskraWear(currentIskraWear)
            }
            preview.bounce()
            rebuildAll()
        }

        val onUnlocked = {
            supporter = Unlocks.isSupporter(ctx)
            if (supporter) {
                // The item being tried on is kept: it was the reason to support.
                tryLantern?.let {
                    currentLanternWear = MascotView.Item.resolveWear(currentLanternWear, it, true)
                    hero.wear = currentLanternWear
                    onSaveLanternWear(currentLanternWear)
                }
                tryIskra?.let {
                    currentIskraWear = IskraItem.resolveWear(currentIskraWear, it, true)
                    hero.iskraWear = currentIskraWear
                    onSaveIskraWear(currentIskraWear)
                }
                tryLantern = null
                tryIskra = null
                preview.wear = currentLanternWear
                preview.iskraWear = currentIskraWear
                preview.bounce()
            }
            supportBtn.visibility = if (Unlocks.selling && !supporter) View.VISIBLE else View.GONE
            rebuildAll()
        }
        supportBtn.setOnClickListener { SupportSheet.show(activity, onUnlocked) }
        hintBanner.setOnClickListener {
            if (tryLantern != null || tryIskra != null) SupportSheet.show(activity, onUnlocked)
        }

        rebuildAll()

        val dialog = BottomSheetDialog(ctx).apply {
            setContentView(root)
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            behavior.skipCollapsed = true
            setOnDismissListener { handler.removeCallbacksAndMessages(null) }
        }
        closeBtn.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private class CloseXDrawable(color: Int, dp: Float) : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 2.0f * dp
        }
        private val pad = 11f * dp
        private val size = (36f * dp).toInt()
        override fun getIntrinsicWidth(): Int = size
        override fun getIntrinsicHeight(): Int = size
        override fun draw(canvas: Canvas) {
            val b = bounds
            val l = b.left + pad; val r = b.right - pad
            val t = b.top + pad; val bt = b.bottom - pad
            canvas.drawLine(l, t, r, bt, p)
            canvas.drawLine(l, bt, r, t, p)
        }
        override fun setAlpha(alpha: Int) { p.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { p.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
