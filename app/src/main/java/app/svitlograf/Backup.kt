package app.svitlograf

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Regional fallback schedules, including YASNO for Kyiv and Dnipro. */
object Backup {
    private const val OE = "https://raw.githubusercontent.com/yaroslav2901/OE_OUTAGE_DATA/main/data/"
    private const val DTEK = "https://raw.githubusercontent.com/uapowerguardkit/outage-data-ua/main/data/"

    class Source(
        val url: String, val id: String, val uk: String, val en: String,
        val regionId: String, val poltava: Boolean = false,
    )

    val SOURCES = listOf(
        Source(Chernivtsi.URL, Chernivtsi.ID, "Чернівецька область", "Chernivtsi Region", "chernivtsi"),
        Source(DTEK + "kyiv-region.json", "kiivska-oblast", "Київська область", "Kyiv Region", "kyiv-region"),
        Source(DTEK + "odesa.json", "odeska-oblast", "Одеська область", "Odesa Region", "odesa"),
        Source(DTEK + "dnipro.json", "dnipropetrovska-oblast", "Дніпропетровська область (ДТЕК)", "Dnipropetrovsk Region (DTEK)", "dnipro"),
        Source(DTEK + "kyiv.json", "kyiv", "Київ", "Kyiv", "kyiv"),
        Source(DTEK + "dnipro.json", "dnipro-dnem", "м. Дніпро (ДТЕК ДнЕМ)", "Dnipro City (DTEK DNEM)", "dnipro"),
        Source("https://raw.githubusercontent.com/szheliab/DNIPRO_CEK_PARSER/main/out/cek.json", "dnipro-cek", "Дніпропетровська область (ЦЕК)", "Dnipropetrovsk Region (CEK)", "dnipro"),
        Source(OE + "Lvivoblenerho.json", "lvivska-oblast", "Львівська область", "Lviv Region", "Lviv"),
        Source(OE + "Poltavaoblenergo.json", "poltavska-oblast", "Полтавська", "Poltava", "Poltava", poltava = true),
        Source(OE + "Cherkasyoblenergo.json", "cherkaska-oblast", "Черкаська область", "Cherkasy Region", "Cherkasy"),
        Source(OE + "Chernihivoblenergo.json", "chernihivska-oblast", "Чернігівська область", "Chernihiv Region", "Chernihivoblenergo"),
        Source(OE + "Kharkivoblenerho.json", "kharkivska-oblast", "Харківська область", "Kharkiv Region", "Kharkiv"),
        Source(OE + "Khmelnytskoblenerho.json", "khmelnytska-oblast", "Хмельницька область", "Khmelnytskyi Region", "Khmelnytskoblenerho"),
        Source(OE + "Prykarpattiaoblenerho.json", "ivano-frankivska-oblast", "Івано-Франківська область", "Ivano-Frankivsk Region", "Ivano-Frankivsk"),
        Source(OE + "Rivneoblenergo.json", "rivnenska-oblast", "Рівненська область", "Rivne Region", "Rivne"),
        Source(OE + "Ternopiloblenerho.json", "ternopilska-oblast", "Тернопільська область", "Ternopil Region", "Ternopil"),
        Source(OE + "Zakarpattiaoblenerho.json", "zakarpatska-oblast", "Закарпатська область", "Zakarpattia Region", "Uzhhorod"),
        Source(OE + "Zaporizhzhiaoblenergo.json", "zaporizka-oblast", "Запорізька область", "Zaporizhzhia Region", "Zaporizhzhia"),
        Source(OE + "Zhytomyroblenergo.json", "zhytomyrska-oblast", "Житомирська область", "Zhytomyr Region", "Zhytomyr"),
        Source("https://raw.githubusercontent.com/vn-progr/gpv-voe-vinnytsia/main/data/Vinnytsiaoblenerho.json", "vinnitska-oblast", "Вінницька область", "Vinnytsia Region", "vinnytsia"),
    )

    private val HOUR_KEYS = Array(24) { (it + 1).toString() }
    private val HOUR_00 = Array(24) { SLOT_HM[it * 2] }
    private val HOUR_30 = Array(24) { SLOT_HM[it * 2 + 1] }
    private val EMERG_CANCEL = arrayOf("скасовано", "відновлено", "повертаємось до графіків")
    private val EMERG_WORDS = arrayOf("екстрені", "аварійні")
    private val EMERG_LOCAL = arrayOf("районі", "громаді", "частині", "населеному пункті")

    private fun file(ctx: Context) = File(ctx.filesDir, "backup.json")

    fun stamp(ctx: Context): Long = file(ctx).let { if (it.exists()) it.lastModified() xor it.length() else 0L }

    private class Cached(
        val stamp: Long, val regions: List<RegionData>, val at: Map<String, Long>, val override: Set<String>,
        val groups: Map<String, Map<String, Long>>,
    )

    @Volatile private var cache: Cached? = null

    private fun read(ctx: Context): Cached? {
        val s = stamp(ctx)
        if (s == 0L) return null
        cache?.takeIf { it.stamp == s }?.let { return it }
        return runCatching {
            val text = file(ctx).readText()
            val parsed = Parser.parseBackup(text)
            val entries = JSONObject(text).getJSONArray("regions")
            val groups = mutableMapOf<String, Map<String, Long>>()
            for (i in 0 until entries.length()) {
                val entry = entries.getJSONObject(i)
                val stamps = entry.optJSONObject("checks") ?: entry.optJSONObject("stamps") ?: continue
                if (stamps.length() == 0) continue
                groups[entry.getString("cpu")] = stamps.keys().asSequence().groupBy { it.substringBefore('/') }
                    .mapValues { (_, keys) -> keys.minOf { stamps.getLong(it) } }
            }
            Cached(s, parsed.regions, parsed.at, parsed.overrides, groups)
        }.getOrNull()?.also { cache = it }
    }

    fun load(ctx: Context): List<RegionData> = read(ctx)?.regions.orEmpty()

    /** Regions the backup shows instead of the feed's own copy, because the feed stopped updating. */
    fun overrides(ctx: Context): Set<String> = read(ctx)?.override.orEmpty()

    /** When the backup last read [region] successfully; null when the backup does not serve it. */
    fun fetchedAt(ctx: Context, region: String?, group: String? = null): Long? {
        if (region == null) return null
        val cached = read(ctx) ?: return null
        if (group != null) cached.groups[region]?.let { return it[group] }
        return cached.at[region]
    }

    /** Backup regions fill in what the feed lacks, and replace the [override] ones. */
    fun merge(base: Feed?, extra: List<RegionData>, override: Set<String> = emptySet()): Feed? {
        if (extra.isEmpty()) return base
        val byId = extra.associateBy { it.id }
        val replaced = base?.regions.orEmpty().map { r ->
            val b = byId[r.id]?.takeIf { r.id in override } ?: return@map r
            val today = LocalDate.now(KYIV)
            val missing = r.groups.mapValues { (group, days) ->
                days.filter { day -> day.date >= today && b.days(group).none { it.date == day.date } }
            }.filterValues { it.isNotEmpty() }
            if (missing.isEmpty()) b else RegionData(b.id, b.nameUk, b.nameEn, b.emergency,
                b.groups + missing.mapValues { (g, days) -> (b.days(g) + days).sortedBy { it.date } })
        }
        val add = extra.filter { base?.region(it.id) == null }
        return if (base != null && add.isEmpty() && override.none { base.region(it) != null && byId[it] != null }) base
        else Feed(replaced + add)
    }

    data class Refresh(val changed: Boolean, val covered: Boolean)

    fun sync(ctx: Context, base: Feed?, frozen: Boolean) = refresh(ctx, base, frozen).changed

    internal fun refresh(
        ctx: Context, base: Feed?, stale: Boolean,
        today: LocalDate = LocalDate.now(KYIV),
        get: (String, Long) -> String = { url, deadline -> Net.get(url, deadline = deadline).body },
    ): Refresh {
        val dst = file(ctx)
        val old = if (dst.exists()) runCatching { JSONObject(dst.readText()).getJSONArray("regions") }
            .getOrDefault(JSONArray()) else JSONArray()
        val prior = (0 until old.length()).map { old.getJSONObject(it) }.associateBy { it.getString("cpu") }
        val prefs = Prefs(ctx)
        val followed = Schedules.followed(prefs.places).groupBy({ it.region }, { it.group })
        val now = System.currentTimeMillis()
        val deadline = System.nanoTime() + 24_000_000_000L
        val known = Held.merge(base, Held.load(ctx))
        val missing = SOURCES.filter { s ->
            val region = base?.region(s.id)
            val groups = followed[s.id].orEmpty()
            groups.isNotEmpty() && (stale || region?.emergency != true && groups.any { g -> region?.days(g).orEmpty().none { it.date == today } })
        }
        val checks = SOURCES.filter { s ->
            s.id in followed && s !in missing && base?.region(s.id)?.emergency == false &&
                (s.poltava || s.regionId == "dnipro" && s.id != "dnipro-cek")
        }
        val needed = missing + checks
        val mirrors by lazy {
            Net.feedMirrors().firstNotNullOfOrNull { url ->
                SourceHealth.attempt(ctx, "feed", url) {
                    val body = get(url, deadline)
                    require(Store.parseFresh(body, null).second == today) { "outdated mirror" }
                    val regions = JSONObject(body).getJSONArray("regions")
                    (0 until regions.length()).map { regions.getJSONObject(it) }.associateBy { it.getString("cpu") }
                }
            }
        }
        val candidates = mutableMapOf<String, JSONObject>()
        if (needed.isNotEmpty()) {
            val pool = Executors.newFixedThreadPool(minOf(4, needed.size))
            try {
                val jobs = needed.map { s -> Callable {
                    val groups = followed[s.id].orEmpty()
                    if (s in checks) {
                        val url = if (s.poltava) checkNotNull(Gpv.url(s.id)) else s.url
                        return@Callable SourceHealth.attempt(ctx, s.id, url) {
                            val body = get(url, deadline)
                            if (!s.poltava) return@attempt regionalFact(s, JSONObject(body), today, now, false)
                            val check = Gpv.convert(s, body, today, now)
                            require(check.optBoolean("emergency") || groups.all { group ->
                                check.getJSONObject("conditional").has(group) ||
                                    check.getJSONObject("schedule").optJSONObject(group)?.has(today.toString()) == true
                            })
                            check
                        }
                    }
                    fun validate(entry: JSONObject): JSONObject {
                        require(entry.getString("cpu") == s.id)
                        val schedule = entry.getJSONObject("schedule")
                        val ids = QueueCatalog.groups(null, s.id)
                        require(schedule.keys().asSequence().all { it in ids })
                        if (!entry.optBoolean("emergency") && (entry.optJSONObject("conditional")?.length() ?: 0) == 0) {
                            require(schedule.keys().asSequence().any { schedule.getJSONObject(it).has(today.toString()) })
                            require(groups.any { schedule.optJSONObject(it)?.has(today.toString()) == true }) { "missing group" }
                        }
                        return entry
                    }
                    if (s.id == Chernivtsi.ID) return@Callable Chernivtsi.fetch(ctx, today, now) { get(it, deadline) }
                    val yasno = Yasno.Region.of(s.id)?.let { r ->
                        SourceHealth.attempt(ctx, s.id, r.url) {
                            validate(Yasno.convert(r, JSONObject(get(r.url, deadline)), today, now))
                        }
                    }
                    if (s.id == "dnipro-dnem" && yasno != null && !yasno.optBoolean("emergency")) {
                        val notice = SourceHealth.attempt(ctx, s.id, s.url) {
                            regionalFact(s, JSONObject(get(s.url, deadline)), today, now, false)
                        }
                        if (notice?.optBoolean("emergency") == true) {
                            yasno.put("conditional", JSONObject().apply { for (g in groups) put(g, true) })
                        }
                    }
                    val gpv = Gpv.url(s.id)
                    val sources = Net.mirrors(s.url).toMutableList()
                    if (gpv != null) sources.add(1, gpv)
                    val regional = yasno ?: sources.firstNotNullOfOrNull { url ->
                        SourceHealth.attempt(ctx, s.id, url) {
                            if (url == gpv) return@attempt validate(Gpv.convert(s, get(url, deadline), today, now))
                            validate(regionalFact(s, JSONObject(get(url, deadline)), today, now, url != s.url))
                        }
                    }
                    if (regional != null && (regional.optJSONObject("conditional")?.length() ?: 0) > 0) {
                        return@Callable regional.put("checked_at", regional.optLong("checked_at", now))
                    }
                    val days = regional?.getJSONObject("schedule")
                    val tomorrow = today.plusDays(1).toString()
                    val incomplete = days == null || (groups.ifEmpty { days.keys().asSequence().toList() })
                        .any { days.optJSONObject(it)?.has(tomorrow) != true }
                    val fromCdn = regional?.optBoolean("cdn") == true
                    val mirror = if (incomplete || fromCdn) mirrors?.get(s.id) else null
                    val shared = mirror?.optJSONObject("schedule")
                    if (regional == null && shared == null) return@Callable null
                    val entry = regional ?: JSONObject().put("schedule", JSONObject()).put("fetched_at", 0L)
                        .put("emergency", mirror?.optBoolean("emergency") == true)
                    val gaps = JSONObject()
                    if (shared != null && !entry.optBoolean("emergency")) for (g in shared.keys()) {
                        if (g !in QueueCatalog.groups(null, s.id)) continue
                        val schedule = entry.getJSONObject("schedule")
                        val dst = schedule.optJSONObject(g) ?: JSONObject().also { schedule.put(g, it) }
                        val src = shared.getJSONObject(g)
                        for (d in src.keys()) if (!dst.has(d)) {
                            dst.put(d, src.getJSONObject(d))
                            gaps.put("$g/$d", true)
                        }
                    }
                    val checked = if (entry.optLong("fetched_at") > 0) entry.optLong("checked_at", now) else 0L
                    entry.put("gaps", gaps).put("checked_at", checked)
                } }
                val results = pool.invokeAll(jobs, 24, TimeUnit.SECONDS)
                results.forEachIndexed { i, result ->
                    runCatching { result.get() }.getOrNull()?.let { candidates[needed[i].id] = it }
                }
            } finally {
                pool.shutdownNow()
            }
        }
        val out = linkedMapOf<String, JSONObject>()
        for (s in SOURCES) {
            val prev = prior[s.id]
            val result = candidates[s.id]
            if (result != null) {
                val doubtful = result.optJSONObject("conditional")?.keys()?.asSequence()?.toMutableSet() ?: mutableSetOf<String>()
                if (s in checks) {
                    if (result.optBoolean("emergency")) doubtful.addAll(followed.getValue(s.id))
                    if (s.poltava) for (g in followed.getValue(s.id)) {
                        val alt = result.getJSONObject("schedule").optJSONObject(g)?.optJSONObject(today.toString()) ?: continue
                        val mainDay = base?.region(s.id)?.days(g)?.find { it.date == today } ?: continue
                        if ((0 until SLOTS).any { (alt.getInt(SLOT_HM[it]) != 1) != mainDay.off[it] }) doubtful += g
                    }
                }
                prefs.setDisputed(s.id, today, doubtful)
            } else if (s !in needed && !stale && s.id in followed) {
                prefs.setDisputed(s.id, today, emptySet())
            }
            val candidate = result.takeUnless { s in checks }
            if (prev == null && candidate == null) continue
            val main = base?.region(s.id)
            val fallback = main == null || (s in needed && stale)
            val mainAt = if (main == null) Held.heldAt(ctx, s.id, null) ?: 0L else prefs.fetchedAt
            select(s, main, known?.region(s.id), mainAt, prev, candidate, fallback, today)?.let { out[s.id] = it }
        }
        val covered = followed.isNotEmpty() && followed.all { (id, groups) ->
            val entry = candidates[id]
            if (id == Volyn.ID) prefs.volynFetchedAt > now - STALE_MS
            else entry != null && groups.all { g ->
                val time = if (entry.optJSONObject("gaps")?.has("$g/$today") == true) 0L else entry.optLong("checked_at")
                val slots = entry.getJSONObject("schedule").optJSONObject(g)?.optJSONObject(today.toString())
                val backup = out[id]?.optJSONObject("schedule")?.optJSONObject(g)?.optJSONObject(today.toString())
                val main = base?.region(id)?.days(g)?.find { it.date == today }
                time >= now - STALE_MS && (slots != null && (0 until SLOTS).all { i ->
                    val value = slots.getInt(SLOT_HM[i])
                    if (backup != null) backup.getInt(SLOT_HM[i]) == value else main?.off?.get(i) == (value != 1)
                } || entry.optBoolean("emergency") && out[id]?.optBoolean("emergency") == true)
            }
        }
        if (out.isEmpty()) {
            val removed = dst.exists() && dst.delete()
            if (removed) cache = null
            return Refresh(removed, covered)
        }
        val json = JSONObject().put("regions", JSONArray(out.values)).toString()
        if (dst.exists() && dst.readText() == json) return Refresh(false, covered)
        val tmp = File(ctx.filesDir, "backup.json.tmp")
        tmp.writeText(json)
        tmp.replaceCache(dst)
        cache = null
        return Refresh(true, covered)
    }

    internal fun regionalFact(s: Source, raw: JSONObject, today: LocalDate, now: Long, cdn: Boolean): JSONObject {
        require(raw.getString("regionId") == s.regionId)
        val status = raw.optJSONObject("lastUpdateStatus")
        require(!raw.has("lastUpdateStatus") || status?.get("ok") == true) { "failed scrape" }
        val entry = convert(s, raw, null, today, now, definiteOnly = true)
        val schedule = entry.getJSONObject("schedule")
        require(entry.getJSONObject("conditional").keys().asSequence().all { it in QueueCatalog.groups(null, s.id) })
        val hasToday = schedule.keys().asSequence().any { schedule.getJSONObject(it).has(today.toString()) }
        require(hasToday || entry.getJSONObject("conditional").length() > 0)
        require(schedule.keys().asSequence().all { it in QueueCatalog.groups(null, s.id) })
        // Both Dnipro operators use regionId=dnipro, but their group inventories differ.
        if (s.regionId == "dnipro") require(schedule.keys().asSequence().filter { schedule.getJSONObject(it).has(today.toString()) }.toSet() ==
            QueueCatalog.groups(null, s.id).toSet())
        val timestamp = status?.getString("at") ?: raw.optString("lastUpdated").takeIf { it.isNotEmpty() }
        if (timestamp != null) {
            val at = Instant.parse(timestamp).toEpochMilli()
            require(at in 1..now)
            entry.put("source_at", at).put("fetched_at", at)
            if (cdn || entry.optBoolean("emergency")) entry.put("checked_at", at)
        } else entry.put("fetched_at", 0L)
        return entry.put("cdn", cdn)
    }

    /** Keep only backup days that win over the main feed or fill its gaps. */
    internal fun select(
        s: Source, main: RegionData?, known: RegionData?, mainAt: Long, prev: JSONObject?,
        candidate: JSONObject?, fallback: Boolean, today: LocalDate,
    ): JSONObject? {
        val old = prev?.getJSONObject("schedule") ?: JSONObject()
        val fresh = candidate?.getJSONObject("schedule") ?: JSONObject()
        val schedule = JSONObject()
        val stamps = JSONObject()
        val checks = JSONObject()
        val original = JSONObject()
        var checked = Long.MAX_VALUE
        for (g in (old.keys().asSequence() + fresh.keys().asSequence()).distinct()) {
            val days = JSONObject()
            for (date in listOf(today, today.plusDays(1))) {
                val d = date.toString()
                val key = "$g/$d"
                if (s.id == Chernivtsi.ID) {
                    val field = if (date == today) "conditional" else "nextConditional"
                    if (candidate?.optJSONObject(field)?.has(g) == true) continue
                }
                val previous = old.optJSONObject(g)?.optJSONObject(d)
                val incoming = fresh.optJSONObject(g)?.optJSONObject(d)
                val primary = main?.days(g)?.find { it.date == date }
                val baseline = prev?.optJSONObject("original")?.optString(key)
                if (!fallback && primary != null && primary.signature != baseline) continue
                val existing = known?.days(g)?.find { it.date == date }
                val priorAt = prev?.optJSONObject("stamps")?.optLong(key) ?: prev?.optLong("fetched_at") ?: 0L
                val gap = candidate?.optJSONObject("gaps")?.has(key) == true
                val at = if (gap) 0L else candidate?.optJSONObject("published")?.optLong(g) ?: candidate?.optLong("source_at") ?: 0L
                val hasPrior = previous != null || existing != null
                val same = incoming != null && if (previous != null) {
                    (0 until SLOTS).all { incoming.getInt(SLOT_HM[it]) == previous.getInt(SLOT_HM[it]) }
                } else existing != null && (0 until SLOTS).all { (incoming.getInt(SLOT_HM[it]) != 1) == existing.off[it] }
                val floor = if (previous != null) priorAt else mainAt
                val use = incoming != null && (!hasPrior || !gap && (at > floor || same))
                val chosen = (if (use) incoming else previous) ?: continue
                val time = when {
                    !use -> prev?.optJSONObject("checks")?.optLong(key) ?: priorAt
                    gap -> 0L
                    else -> candidate!!.optLong("checked_at", at)
                }
                if (primary != null) {
                    if ((!fallback || time == 0L) && (0 until SLOTS).all { (chosen.getInt(SLOT_HM[it]) != 1) == primary.off[it] }) continue
                    original.put(key, primary.signature)
                }
                days.put(d, chosen)
                stamps.put(key, if (use) maxOf(at, if (same) floor else 0L) else priorAt)
                checks.put(key, time)
                checked = minOf(checked, time)
            }
            if (days.length() > 0) schedule.put(g, days)
        }
        val sourceAt = candidate?.optLong("fetched_at") ?: 0L
        val confirmed = candidate?.has("published") == true || candidate?.has("source_at") == true
        val priorEmergency = prev?.takeIf { it.optString("emergency_day") == today.toString() }?.optBoolean("emergency")
        val emergency = when {
            !fallback && main?.emergency == true -> true
            candidate?.optBoolean("emergency") == true -> true
            !fallback && main != null -> main.emergency
            confirmed && sourceAt > maxOf(mainAt, prev?.optLong("fetched_at") ?: 0L) -> candidate.optBoolean("emergency")
            else -> priorEmergency ?: known?.emergency ?: false
        }
        if (schedule.length() == 0 && emergency == (known?.emergency ?: false)) return null
        if (checked == Long.MAX_VALUE) checked = candidate?.optLong("checked_at") ?: sourceAt.takeIf { it > 0 } ?: prev?.optLong("fetched_at") ?: 0L
        return JSONObject().put("cpu", s.id).put("name_ua", s.uk).put("name_en", s.en)
            .put("emergency", emergency).put("emergency_day", today.toString())
            .put("schedule", schedule).put("stamps", stamps).put("original", original).put("checks", checks)
            .put("fetched_at", checked).put("override", true)
    }

    /**
     * One region in the feed's own format, plus "fetched_at": when the source was last current.
     * Converted like the main feed does it. Days from [today] on that [prev] had and the source dropped are kept;
     * then, or when the source has nothing for today or reports a failed scrape, the time does not move on.
     */
    fun convert(
        s: Source, src: JSONObject, prev: JSONObject?, today: LocalDate, now: Long, definiteOnly: Boolean = false,
    ): JSONObject {
        val uncertain = JSONObject()
        val data = src.getJSONObject("fact").getJSONObject("data")
        val sched = JSONObject()
        var current = false
        val tsKeys = data.keys()
        while (tsKeys.hasNext()) {
            val ts = tsKeys.next()
            val date = Instant.ofEpochSecond(ts.toLong()).atZone(KYIV).toLocalDate()
            if (date == today) current = true
            val dateStr = date.toString()
            val groups = data.getJSONObject(ts)
            val gKeys = groups.keys()
            while (gKeys.hasNext()) {
                val gpv = gKeys.next()
                val hours = groups.getJSONObject(gpv)
                require(hours.length() == 24)
                val slots = JSONObject()
                var before = "yes"
                var conditional = false
                for (h in 0 until 24) {
                    val v = hours.optString(HOUR_KEYS[h])
                    if (v == "mfirst" || v == "msecond" || v == "maybe") conditional = true
                    val a: Int
                    val b: Int
                    when (v) {
                        "no" -> { a = 2; b = 2 }
                        "first" -> { a = 2; b = 1 }
                        "second" -> { a = 1; b = 2 }
                        // "Maybe" in the second half: the first half still continues an outage (always in Poltava).
                        "msecond" -> { a = if (s.poltava || before == "no") 2 else 1; b = 1 }
                        "yes", "mfirst", "maybe" -> { a = 1; b = 1 }
                        else -> error("unknown or missing hour")
                    }
                    slots.put(HOUR_00[h], a)
                    slots.put(HOUR_30[h], b)
                    before = v
                }
                val g = if (gpv.startsWith("GPV")) gpv.substring(3) else gpv
                if (definiteOnly && conditional) {
                    if (date == today) uncertain.put(g, true)
                    continue
                }
                val days = sched.optJSONObject(g) ?: JSONObject().also { sched.put(g, it) }
                require(!days.has(dateStr)) { "duplicate group day" }
                days.put(dateStr, slots)
            }
        }
        if (sched.length() == 0 && uncertain.length() == 0) error("no schedule")
        var kept = false
        val prevSched = prev?.optJSONObject("schedule")
        if (prevSched != null) {
            val todayStr = today.toString()
            val pgKeys = prevSched.keys()
            while (pgKeys.hasNext()) {
                val g = pgKeys.next()
                val days = prevSched.getJSONObject(g)
                val dKeys = days.keys()
                while (dKeys.hasNext()) {
                    val d = dKeys.next()
                    val date = Parser.parseIsoDateFast(d) ?: LocalDate.parse(d)
                    if (date < today && d < todayStr) continue
                    if (date < today) continue
                    val dst = sched.optJSONObject(g) ?: JSONObject().also { sched.put(g, it) }
                    if (!dst.has(d)) { dst.put(d, days.get(d)); kept = true }
                }
            }
        }
        val status = src.optJSONObject("lastUpdateStatus")
        val ok = status == null || status.optBoolean("ok")
        val at = runCatching { Instant.parse(status!!.getString("at")).toEpochMilli() }.getOrNull() ?: now
        val prevAt = prev?.optLong("fetched_at") ?: 0L
        val fetched = if (ok && current && !kept) maxOf(at, prevAt) else prevAt
        return JSONObject()
            .put("cpu", s.id)
            .put("name_ua", s.uk)
            .put("name_en", s.en)
            .put("emergency", src.optJSONObject("meta")?.optBoolean("emergency") == true ||
                emergency(src.optJSONObject("attention")?.optString("text").orEmpty()))
            .put("conditional", uncertain)
            .put("fetched_at", fetched)
            .put("schedule", sched)
    }

    /** Same idea as the main feed's check: emergency outages announced for the whole region, not one village. */
    fun emergency(text: String): Boolean {
        val t = text.lowercase()
        if (t.isBlank()) return false
        for (w in EMERG_CANCEL) if (w in t) return false
        var hasWord = false
        for (w in EMERG_WORDS) if (w in t) { hasWord = true; break }
        if (!hasWord) return false
        if ("укренерго" in t && "екстрені" in t) return true
        for (w in EMERG_LOCAL) if (w in t) return false
        return true
    }
}
