package app.svitlograf

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.shape.ShapeAppearanceModel
import java.time.LocalDateTime

/** Shown when a widget is added or reconfigured: pick which address it shows and its look per size. */
class WidgetConfigActivity : AppCompatActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    /** This widget's look per size, saved on "Done"; [APP] = follow the app setting. */
    private val picked = mutableMapOf<Compact.Bucket, Int>()
    private var chosenPlace: Place? = null
    private val placeCards = mutableListOf<Pair<Place, MaterialCardView>>()
    private val styleCards = mutableListOf<StyleCard>()
    private class StyleCard(val bucket: Compact.Bucket, val index: Int, val card: MaterialCardView, val frame: FrameLayout)
    // 2.0 widgets have one look of their own: only the address is picked.
    private val pickStyles get() = Build.VERSION.SDK_INT >= 31 &&
        V2Widgets.kindOf(AppWidgetManager.getInstance(this), widgetId) == null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, result())
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        setContentView(R.layout.activity_widget_config)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.config_root)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(top = bars.top, bottom = bars.bottom, left = bars.left, right = bars.right)
            insets
        }

        val prefs = Prefs(this)
        val places = prefs.places
        val feed = Store.load(this)
        val now = LocalDateTime.now(KYIV)
        val current = if (prefs.isBound(widgetId)) prefs.placeForWidget(widgetId)?.id else null
        chosenPlace = places.firstOrNull { it.id == current } ?: places.firstOrNull { it.configured }
        val container = findViewById<LinearLayout>(R.id.options)

        places.forEachIndexed { i, p ->
            val card = layoutInflater.inflate(R.layout.item_place_option, container, false) as MaterialCardView
            card.shapeAppearanceModel = segment(i, places.size)
            card.isCheckable = true
            card.isChecked = p.id == current
            card.findViewById<TextView>(R.id.option_title).text = p.displayName(this)
            val region = feed?.region(p.region)
            card.findViewById<TextView>(R.id.option_sub).text =
                if (p.configured) "${QueueCatalog.name(feed, p.region, lang())} · ${getString(R.string.group_lower, p.group)}"
                else getString(R.string.place_not_set)
            val power = prefs.displaySnapshot(region, p.group, now).power
            card.findViewById<ImageView>(R.id.option_badge).setImageResource(
                when {
                    !p.configured -> R.drawable.badge_unknown
                    power == Power.ON -> R.drawable.badge_on
                    power == Power.OFF -> R.drawable.badge_off
                    else -> R.drawable.badge_unknown
                },
            )
            card.setOnClickListener {
                if (!pickStyles || !p.configured) { choose(p, openApp = !p.configured); return@setOnClickListener }
                chosenPlace = p
                placeCards.forEach { (q, c) -> c.isChecked = q.id == p.id }
                refreshPreviews()
            }
            if (pickStyles) card.isChecked = p.id == chosenPlace?.id
            placeCards += p to card
            container.addView(card)
        }

        findViewById<MaterialButton>(R.id.btn_new).apply {
            isEnabled = places.size < Place.MAX
            setOnClickListener {
                // A fresh install has one empty address: use it instead of adding a second.
                val p = places.singleOrNull()?.takeIf { !it.configured } ?: prefs.addPlace()
                choose(p, openApp = true)
            }
        }

        if (pickStyles) {
            setupStyles(prefs)
            findViewById<MaterialButton>(R.id.btn_done).apply {
                visibility = View.VISIBLE
                setOnClickListener { chosenPlace?.let { choose(it, openApp = false) } ?: choose(prefs.places.first(), openApp = true) }
            }
        }
    }

    /** One row of live previews per widget size; the size the widget has now comes first. */
    private fun setupStyles(prefs: Prefs) {
        val box = findViewById<LinearLayout>(R.id.styles)
        box.visibility = View.VISIBLE
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        box.addView(TextView(this).apply {
            setText(R.string.widget_style_title)
            setTextAppearance(R.style.Type_TitleMedium)
            setPadding(dp(4), 0, dp(4), dp(4))
        })
        box.addView(TextView(this).apply {
            setText(R.string.widget_style_hint)
            setTextAppearance(R.style.Type_BodyMedium)
            setTextColor(MaterialColors.getColor(this@WidgetConfigActivity, com.google.android.material.R.attr.colorOnSurfaceVariant, 0))
            setPadding(dp(4), 0, dp(4), dp(8))
        })

        val mgr = AppWidgetManager.getInstance(this)
        Widget.lookFor(mgr, widgetId, prefs) // a preset widget takes its preset look first, so it shows as picked here
        val opts = mgr.getAppWidgetOptions(widgetId)
        val nowB = Compact.bucket(
            opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0),
            opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0),
        )
        Compact.Bucket.values().sortedBy { if (it == nowB) 0 else 1 }.forEach { b ->
            picked[b] = prefs.widgetOverride(widgetId, b) ?: APP
            box.addView(TextView(this).apply {
                text = if (b == nowB) getString(R.string.widget_style_now, b.label) else b.label
                setTextAppearance(R.style.Type_LabelLarge)
                setPadding(dp(4), dp(16), 0, dp(8))
            })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, dp(16), 0) }
            // First choice: whatever the app's "Widget look" says for this size, named so the user sees which one that is.
            val names = resources.getStringArray(b.names)
            val labels = listOf(APP to getString(R.string.widget_style_app, names[prefs.widgetVariant(b)])) +
                names.mapIndexed { i, n -> i to n }
            labels.forEach { (i, label) ->
                val frame = FrameLayout(this)
                val wall = FrameLayout(this).apply {
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    addView(frame, FrameLayout.LayoutParams(dp(b.previewW), dp(b.previewH)))
                    // Previews are live RemoteViews with their own click intents; this layer takes the taps instead.
                    addView(View(this@WidgetConfigActivity), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                }
                val inner = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(wall)
                    addView(TextView(this@WidgetConfigActivity).apply {
                        text = label
                        setTextAppearance(R.style.Type_LabelLarge)
                        textAlignment = View.TEXT_ALIGNMENT_CENTER
                        setPadding(0, 0, 0, dp(10))
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
                val card = MaterialCardView(this).apply {
                    radius = 24 * d
                    cardElevation = 0f
                    isCheckable = true
                    checkedIcon = null
                    strokeWidth = dp(3)
                    setCardBackgroundColor(MaterialColors.getColor(this@WidgetConfigActivity, com.google.android.material.R.attr.colorSurfaceContainerHigh, 0))
                    addView(inner)
                    setOnClickListener {
                        picked[b] = i
                        markStyles()
                    }
                }
                row.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10) })
                styleCards += StyleCard(b, i, card, frame)
            }
            box.addView(HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                clipToPadding = false
                addView(row)
            })
        }
        markStyles()
        refreshPreviews()
    }

    private fun markStyles() {
        val on = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, 0)
        styleCards.forEach {
            val sel = picked[it.bucket] == it.index
            it.card.isChecked = sel
            it.card.strokeColor = if (sel) on else android.graphics.Color.TRANSPARENT
        }
    }

    private fun refreshPreviews() {
        if (styleCards.isEmpty()) return
        val prefs = Prefs(this)
        val place = chosenPlace ?: prefs.places.firstOrNull()
        val region = Store.load(this)?.region(place?.region)
        fun look(b: Compact.Bucket, i: Int?) = if (i == null || i == APP) prefs.widgetVariant(b) else i
        styleCards.forEach { c ->
            c.frame.removeAllViews()
            val opts = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, c.bucket.previewW)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, c.bucket.previewH)
            }
            val style = { k: Compact.Bucket -> look(k, if (k == c.bucket) c.index else picked[k]) }
            runCatching { c.frame.addView(Widget.build(this, place, opts, region = region, prefs = prefs, style = style).apply(applicationContext, c.frame)) }
        }
    }

    private fun choose(p: Place, openApp: Boolean) {
        val prefs = Prefs(this)
        prefs.bindWidget(widgetId, p.id)
        picked.forEach { (b, v) -> prefs.setWidgetOverride(widgetId, b, v.takeIf { it != APP }) }
        Widget.update(this, AppWidgetManager.getInstance(this), widgetId)
        setResult(RESULT_OK, result())
        if (openApp) {
            prefs.selectedPlace = p.id
            startActivity(
                Intent(this, HomeActivity::class.java)
                    .putExtra(MainActivity.EXTRA_PLACE, p.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
        finish()
    }

    private companion object { const val APP = -1 }

    private fun result() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private fun segment(i: Int, n: Int): ShapeAppearanceModel {
        val d = resources.displayMetrics.density
        val big = 28 * d
        val small = 6 * d
        val top = if (i == 0) big else small
        val bottom = if (i == n - 1) big else small
        return ShapeAppearanceModel.builder()
            .setTopLeftCornerSize(top).setTopRightCornerSize(top)
            .setBottomLeftCornerSize(bottom).setBottomRightCornerSize(bottom)
            .build()
    }
}
