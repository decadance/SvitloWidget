package app.svitlograf

import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Filter
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Exact address on a DTEK site: city → street → house, each with suggestions from DTEK's own lists.
 * Picking the house shows its queue and any outage on it right away.
 */
class AddressActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private var placeId = 0
    private var site: Dtek.Site? = null
    private var streets: Map<String, List<String>> = emptyMap()
    private var houses: Map<String, Dtek.House> = emptyMap()
    private var lastStreet: Dtek.Street? = null
    private var city: String? = null
    private var street: String? = null
    private var house: String? = null
    private var job = 0
    @Volatile private var allowed = false
    private var original: Dtek.Address? = null

    private fun canQuery() = allowed && !isFinishing && prefs.place(placeId)?.let { it.address == original } == true

    override fun onDestroy() {
        allowed = false
        super.onDestroy()
    }

    private val cityView by lazy { findViewById<MaterialAutoCompleteTextView>(R.id.addr_city) }
    private val streetView by lazy { findViewById<MaterialAutoCompleteTextView>(R.id.addr_street) }
    private val houseView by lazy { findViewById<MaterialAutoCompleteTextView>(R.id.addr_house) }
    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val dm = DateTimeFormatter.ofPattern("HH:mm, d.MM", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_address)
        prefs = Prefs(this)
        placeId = intent.getIntExtra(EXTRA_PLACE, prefs.places.firstOrNull()?.id ?: 0)
        val place = prefs.place(placeId) ?: return finish()

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.addr_root)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            insets
        }
        findViewById<MaterialToolbar>(R.id.addr_toolbar).apply {
            setNavigationIcon(R.drawable.ic_v2_back)
            navigationContentDescription = getString(R.string.v2_back)
            setNavigationOnClickListener { finish() }
        }

        original = place.address
        val saved = original
        fun stop(remove: Boolean) {
            allowed = false
            val current = prefs.place(placeId) ?: return finish()
            if (current.address == original) {
                prefs.updatePlace(current.copy(address = if (remove) null else current.address?.copy(consented = false)))
                Dtek.clear(this, placeId)
                Widget.updateAll(this)
                Live.refresh(this)
            }
            finish()
        }
        findViewById<View>(R.id.addr_remove).apply {
            if (saved != null) visibility = View.VISIBLE
            setOnClickListener { stop(remove = true) }
        }
        findViewById<View>(R.id.addr_revoke).apply {
            if (saved?.consented == true) visibility = View.VISIBLE
            setOnClickListener { stop(remove = false) }
        }
        findViewById<View>(R.id.addr_decline).setOnClickListener { finish() }
        findViewById<View>(R.id.addr_allow).setOnClickListener {
            val current = prefs.place(placeId) ?: return@setOnClickListener finish()
            if (current.address != saved || allowed) return@setOnClickListener
            if (saved != null) {
                original = saved.copy(consented = true)
                prefs.updatePlace(current.copy(address = original))
                findViewById<View>(R.id.addr_revoke).visibility = View.VISIBLE
            }
            showPicker(current)
        }
        if (saved?.consented == true) showPicker(place)
        else if (saved != null) findViewById<TextView>(R.id.addr_saved).apply {
            text = saved.label()
            visibility = View.VISIBLE
        }
    }

    private fun showPicker(place: Place) {
        allowed = true
        val saved = original
        findViewById<View>(R.id.addr_consent).visibility = View.GONE
        findViewById<View>(R.id.addr_form).visibility = View.VISIBLE
        val sites = findViewById<MaterialButtonToggleGroup>(R.id.addr_sites)
        Dtek.Site.entries.forEachIndexed { i, s ->
            sites.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                id = 3000 + i
                text = getString(siteShort(s))
                isCheckable = true
            }, android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        val start = Dtek.Site.byKey(saved?.site) ?: Dtek.Site.of(place.region) ?: Dtek.Site.OEM
        sites.check(3000 + start.ordinal)
        sites.addOnButtonCheckedListener { _, id, checked -> if (checked) pickSite(Dtek.Site.entries[id - 3000], null) }

        cityView.setOnItemClickListener { parent, _, pos, _ -> pickCity(parent.getItemAtPosition(pos) as String) }
        streetView.setOnItemClickListener { parent, _, pos, _ -> pickStreet(parent.getItemAtPosition(pos) as String) }
        houseView.setOnItemClickListener { parent, _, pos, _ -> pickHouse(parent.getItemAtPosition(pos) as String) }
        listOf(cityView, streetView, houseView).forEach { v -> v.setOnClickListener { if (v.adapter != null && v.text.isEmpty()) v.showDropDown() } }

        findViewById<MaterialButton>(R.id.addr_save).setOnClickListener { save() }
        pickSite(start, saved)
        showDebug()
    }

    private fun siteShort(s: Dtek.Site) = when (s) {
        Dtek.Site.OEM -> R.string.dtek_short_oem
        Dtek.Site.KREM -> R.string.dtek_short_krem
        Dtek.Site.DNEM -> R.string.dtek_short_dnem
        Dtek.Site.KEM -> R.string.dtek_short_kem
    }

    private fun busy(text: Int?) {
        findViewById<LinearProgressIndicator>(R.id.addr_progress).visibility = if (text != null) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.addr_loading).apply {
            visibility = if (text != null) View.VISIBLE else View.GONE
            if (text != null) setText(text)
        }
    }

    /** Runs [work] off the main thread; [done] only if nothing newer was started meanwhile. */
    private fun <T> background(text: Int, work: () -> T, done: (Result<T>) -> Unit) {
        val my = ++job
        busy(text)
        Thread {
            val r = runCatching(work)
            runOnUiThread {
                if (my != job || isFinishing || isDestroyed) return@runOnUiThread
                busy(null)
                done(r)
            }
        }.start()
    }

    private fun pickSite(s: Dtek.Site, restore: Dtek.Address?) {
        site = s
        city = null; street = null; house = null; houses = emptyMap()
        findViewById<TextView>(R.id.addr_provider).setText(s.label)
        findViewById<View>(R.id.addr_city_layout).visibility = if (s.hasCity) View.VISIBLE else View.GONE
        listOf(cityView, streetView, houseView).forEach { it.setText("", false); it.setAdapter(null) }
        setEnabled(street = false, house = false)
        showResult()
        background(R.string.dtek_loading_streets, { Dtek.streets(applicationContext, s, ::canQuery) }) { r ->
            r.onFailure { findViewById<TextView>(R.id.addr_loading).apply { visibility = View.VISIBLE; text = getString(R.string.dtek_failed, it.message) } }
            r.onSuccess { m ->
                streets = m
                if (s.hasCity) {
                    cityView.setAdapter(SearchAdapter(this, m.keys.toList()))
                    if (restore?.city != null && restore.city in m) { cityView.setText(restore.city, false); pickCity(restore.city, restore) }
                } else pickCity("", restore)
            }
        }
    }

    private fun setEnabled(street: Boolean, house: Boolean) {
        findViewById<View>(R.id.addr_street_layout).isEnabled = street
        findViewById<View>(R.id.addr_house_layout).isEnabled = house
    }

    private fun pickCity(c: String, restore: Dtek.Address? = null) {
        city = c.ifEmpty { null }
        street = null; house = null; houses = emptyMap()
        streetView.setText("", false); houseView.setText("", false); houseView.setAdapter(null)
        streetView.setAdapter(SearchAdapter(this, streets[c].orEmpty()))
        setEnabled(street = true, house = false)
        showResult()
        if (restore != null && streets[c].orEmpty().contains(restore.street)) {
            streetView.setText(restore.street, false); pickStreet(restore.street, restore)
        } else if (c.isNotEmpty()) streetView.requestFocus()
    }

    private fun pickStreet(st: String, restore: Dtek.Address? = null) {
        street = st
        house = null
        houseView.setText("", false)
        setEnabled(street = true, house = false)
        showResult()
        val s = site ?: return
        val c = city
        background(R.string.dtek_loading_houses, { Dtek.street(applicationContext, s, c, st, ::canQuery) }) { r ->
            r.onFailure { findViewById<TextView>(R.id.addr_loading).apply { visibility = View.VISIBLE; text = getString(R.string.dtek_failed, it.message) } }
            r.onSuccess { res ->
                lastStreet = res
                houses = res.houses
                houseView.setAdapter(SearchAdapter(this, Dtek.sortHouses(res.houses.keys), prefix = true))
                setEnabled(street = true, house = true)
                showDebug()
                if (restore != null && restore.house in res.houses) { houseView.setText(restore.house, false); pickHouse(restore.house) }
                else { houseView.requestFocus(); houseView.showDropDown() }
            }
        }
    }

    private fun pickHouse(h: String) {
        house = h
        showResult()
    }

    private fun showResult() {
        val card = findViewById<View>(R.id.addr_result_card)
        val save = findViewById<MaterialButton>(R.id.addr_save)
        val h = house?.let { houses[it] }
        save.isEnabled = h != null
        if (h == null) { card.visibility = View.GONE; return }
        card.visibility = View.VISIBLE
        val title = findViewById<TextView>(R.id.addr_result_title)
        val body = findViewById<TextView>(R.id.addr_result_body)
        title.text = if (h.groups.isEmpty()) getString(R.string.dtek_no_group) else getString(R.string.dtek_group_fmt, h.groups.joinToString(", "))
        val now = LocalDateTime.now(KYIV)
        body.text = when {
            !h.hasOutage -> getString(R.string.dtek_no_outage)
            else -> {
                val from = h.start?.let { fmt(it, now) } ?: "?"
                val to = h.end?.let { fmt(it, now) } ?: "?"
                getString(R.string.dtek_outage_fmt, h.reason, from, to)
            }
        }
    }

    private fun fmt(t: LocalDateTime, now: LocalDateTime) = t.format(if (t.toLocalDate() == now.toLocalDate()) hm else dm)

    private fun save() {
        if (!canQuery()) return
        val s = site ?: return
        val st = street ?: return
        val h = house ?: return
        val info = houses[h] ?: return
        var p = prefs.place(placeId) ?: return
        val feed = Store.load(this)
        // An address without a schedule yet takes DTEK's region and queue.
        val region = p.region ?: s.regions.firstOrNull { feed?.region(it) != null }
        val groups = region?.let { feed?.region(it)?.groups?.keys }.orEmpty()
        val group = p.group ?: info.groups.firstOrNull { it in groups }
        p = p.copy(address = Dtek.Address(s.key, city, st, h, consented = true), region = region, group = group)
        prefs.updatePlace(p)
        Dtek.save(this, placeId, info, lastStreet)
        Store.reseed(this, p)
        Widget.updateAll(this)
        Live.refresh(this)
        finish()
    }

    private fun showDebug() {
        if (!BuildConfig.DEBUG || !getSharedPreferences(Prefs.NAME, 0).getBoolean("debug_dtek", false)) return
        val s = Dtek.state(this, placeId)
        val last = lastStreet
        findViewById<TextView>(R.id.addr_debug).apply { visibility = View.VISIBLE }.text = buildString {
            if (last != null) append("this screen: via ${last.via}; ${last.debug}; houses ${last.houses.size}; DTEK updated ${last.updated}\n")
            if (s != null) append("saved: checked ${java.text.DateFormat.getTimeInstance().format(java.util.Date(s.checkedAt))}, via ${s.via}; ${s.debug}; error ${s.error}")
        }
    }

    /** Suggestions: words anywhere in the name ("князя" → "просп. Князя …"), or a prefix for house numbers. Matches in bold. */
    private class SearchAdapter(ctx: Context, val all: List<String>, val prefix: Boolean = false) :
        ArrayAdapter<String>(ctx, android.R.layout.simple_dropdown_item_1line, ArrayList()) {
        private var query = ""
        private val indexed: List<Dtek.SearchEntry>? = if (prefix) null else Dtek.indexNames(all)

        private val filter = object : Filter() {
            override fun performFiltering(q: CharSequence?): FilterResults {
                val text = q?.toString().orEmpty().trim()
                val r = if (prefix) all.filter { it.startsWith(text, true) }.take(80)
                else Dtek.searchIndexed(indexed!!, text, 50)
                return FilterResults().apply { values = r; count = r.size }
            }

            override fun publishResults(q: CharSequence?, res: FilterResults?) {
                query = q?.toString().orEmpty()
                clear()
                @Suppress("UNCHECKED_CAST")
                (res?.values as? List<String>)?.let { addAll(it) }
                notifyDataSetChanged()
            }

            override fun convertResultToString(v: Any?) = v as? String ?: ""
        }

        override fun getFilter(): Filter = filter

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = super.getView(position, convertView, parent) as TextView
            val name = getItem(position).orEmpty()
            v.text = bold(name, query, prefix)
            return v
        }

        private fun bold(name: String, q: String, prefix: Boolean): CharSequence {
            val words = Dtek.norm(q).split(' ').filter { it.isNotEmpty() }
            if (words.isEmpty()) return name
            val span = SpannableString(name)
            val lower = Dtek.norm(name).let { if (it.length == name.length) it else name.lowercase(Locale.ROOT) }
            if (prefix) {
                span.setSpan(StyleSpan(Typeface.BOLD), 0, q.trim().length.coerceAtMost(name.length), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                return span
            }
            for (w in words) {
                var i = 0
                while (i <= lower.length - w.length) {
                    val at = lower.indexOf(w, i)
                    if (at < 0) break
                    if (at == 0 || !lower[at - 1].isLetterOrDigit()) {
                        span.setSpan(StyleSpan(Typeface.BOLD), at, at + w.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        break
                    }
                    i = at + 1
                }
            }
            return span
        }
    }

    companion object {
        const val EXTRA_PLACE = "place"
    }
}
