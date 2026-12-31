package app.svitlograf

import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

val KYIV: ZoneId = ZoneId.of("Europe/Kiev")
const val SLOTS = 48

private val SLOT_TIMES = Array(SLOTS) { idx -> LocalTime.of(idx / 2, (idx % 2) * 30) }
internal val SLOT_HM = Array(SLOTS + 1) { idx ->
    if (idx == SLOTS) "24:00" else formatHm(idx / 2, (idx % 2) * 30)
}

internal fun formatHm(h: Int, m: Int): String {
    val c = CharArray(5)
    c[0] = ('0'.code + h / 10).toChar()
    c[1] = ('0'.code + h % 10).toChar()
    c[2] = ':'
    c[3] = ('0'.code + m / 10).toChar()
    c[4] = ('0'.code + m % 10).toChar()
    return String(c)
}

/** One day of a group's schedule: off[i] == true means no power in half-hour slot i. */
class DaySlots(val date: LocalDate, val off: BooleanArray) {
    val signature: String by lazy { CharArray(off.size) { if (off[it]) '1' else '0' }.concatToString() }
}

class RegionData(
    val id: String,
    val nameUk: String,
    val nameEn: String,
    val emergency: Boolean,
    val groups: Map<String, List<DaySlots>>,
) {
    fun days(group: String): List<DaySlots> = groups[group].orEmpty()
    fun name(lang: String): String = QueueCatalog.knownName(id, lang) ?: if (lang == "uk") nameUk else nameEn
    val sortedGroups: List<String> by lazy { groups.keys.sortedWith(GroupOrder) }
}

class Feed(val regions: List<RegionData>, val day: LocalDate? = null) {
    private val byId = HashMap<String, RegionData>(regions.size * 2).apply {
        for (r in regions) put(r.id, r)
    }
    fun region(id: String?): RegionData? = if (id == null) null else byId[id]
}

/** [open]: the outage runs to the end of the last known day, so when it ends is not known yet. */
class Interval(val start: LocalDateTime, val end: LocalDateTime, val open: Boolean = false)

/** Real time between two Kyiv wall-clock moments, correct across the DST switch. */
fun kyivMillisBetween(from: LocalDateTime, to: LocalDateTime): Long {
    val m = from.monthValue
    if (m != 3 && m != 10 && from.toLocalDate() == to.toLocalDate()) {
        return (to.toLocalTime().toNanoOfDay() - from.toLocalTime().toNanoOfDay()) / 1_000_000L
    }
    return java.time.Duration.between(from.atZone(KYIV), to.atZone(KYIV)).toMillis()
}

/** Natural order: 1.1, 1.2, 2.1 … 10.1 */
object GroupOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var ia = 0
        var ib = 0
        while (ia < a.length || ib < b.length) {
            val ea = a.indexOf('.', ia).let { if (it < 0) a.length else it }
            val eb = b.indexOf('.', ib).let { if (it < 0) b.length else it }
            val va = if (ia < a.length) parsePart(a, ia, ea) else 0
            val vb = if (ib < b.length) parsePart(b, ib, eb) else 0
            if (va != vb) return va.compareTo(vb)
            ia = if (ea < a.length) ea + 1 else a.length
            ib = if (eb < b.length) eb + 1 else b.length
        }
        return a.compareTo(b)
    }

    private fun parsePart(s: String, start: Int, end: Int): Int {
        if (start >= end) return 0
        var v = 0
        for (i in start until end) {
            val d = s[i] - '0'
            if (d !in 0..9) return 0
            v = v * 10 + d
        }
        return v
    }
}

object Parser {
    internal val slotKeys = Array(SLOTS) { idx -> SLOT_HM[idx] }

    internal class BackupData(val regions: List<RegionData>, val at: Map<String, Long>, val overrides: Set<String>)

    fun parse(json: String): Feed = Scanner(json).parseFeed()

    internal fun parseNetwork(json: String): Feed = Scanner(json, true).parseFeed()

    internal fun parseHeld(json: String): Map<String, Held.Entry> = Scanner(json).parseHeld()

    internal fun parseBackup(json: String): BackupData = Scanner(json).parseBackup()

    internal fun parseRegion(r: JSONObject, dates: MutableMap<String, LocalDate?> = HashMap()): RegionData {
        val groups = LinkedHashMap<String, List<DaySlots>>()
        val sched = r.optJSONObject("schedule")
        if (sched != null) {
            val gKeys = sched.keys()
            while (gKeys.hasNext()) {
                val g = gKeys.next()
                val byDate = sched.optJSONObject(g) ?: continue
                val days = ArrayList<DaySlots>(byDate.length())
                val dKeys = byDate.keys()
                while (dKeys.hasNext()) {
                    val d = dKeys.next()
                    val date = parseDateCached(d, dates) ?: continue
                    val slots = byDate.optJSONObject(d) ?: continue
                    val off = BooleanArray(SLOTS)
                    for (idx in 0 until SLOTS) {
                        if (slots.optInt(slotKeys[idx], 1) != 1) off[idx] = true
                    }
                    days.add(DaySlots(date, off))
                }
                sortDays(days)
                groups[g] = days
            }
        }
        val id = r.optString("cpu")
        return RegionData(
            id,
            r.optString("name_ua", id),
            r.optString("name_en", id),
            r.optBoolean("emergency", false),
            groups,
        )
    }

    internal fun parseDateCached(d: String, cache: MutableMap<String, LocalDate?>): LocalDate? {
        if (cache.containsKey(d)) return cache[d]
        val parsed = parseIsoDateFast(d) ?: runCatching { LocalDate.parse(d) }.getOrNull()
        cache[d] = parsed
        return parsed
    }

    internal fun parseIsoDateFast(s: String): LocalDate? {
        if (s.length != 10 || s[4] != '-' || s[7] != '-') return null
        val y = parseDigits(s, 0, 4)
        val m = parseDigits(s, 5, 2)
        val d = parseDigits(s, 8, 2)
        if (y < 0 || m !in 1..12 || d !in 1..31) return null
        return runCatching { LocalDate.of(y, m, d) }.getOrNull()
    }

    private fun parseDigits(s: String, off: Int, len: Int): Int {
        var v = 0
        for (i in off until off + len) {
            val c = s[i] - '0'
            if (c !in 0..9) return -1
            v = v * 10 + c
        }
        return v
    }

    private fun sortDays(days: ArrayList<DaySlots>) {
        if (days.size == 2) {
            if (days[0].date > days[1].date) {
                val tmp = days[0]
                days[0] = days[1]
                days[1] = tmp
            }
        } else if (days.size > 2) {
            days.sortBy { it.date }
        }
    }

    /** Zero-DOM single-pass JSON scanner for the feed format. */
    private class Scanner(private val s: String, private val strict: Boolean = false) {
        private var pos = 0
        private val len = s.length
        private val dates = HashMap<String, LocalDate?>(8)
        private val strBuf = StringBuilder(64)

        private fun finishDocument() {
            expect('}')
            skipWs()
            if (pos != len) throw JSONException("Trailing content at $pos")
        }

        fun parseFeed(): Feed {
            skipWs()
            expect('{')
            var regions: List<RegionData>? = null
            var day: LocalDate? = null
            skipWs()
            if (peek() != '}') {
                while (true) {
                    val key = readString()
                    skipWs()
                    expect(':')
                    skipWs()
                    when (key) {
                        "date_today" -> {
                            if (day != null || peek() != '"') throw JSONException("Invalid feed date")
                            day = parseDateCached(readString(), dates) ?: throw JSONException("Invalid feed date")
                        }
                        "regions" -> {
                            if (regions != null) throw JSONException("Duplicate regions")
                            regions = readRegions()
                        }
                        else -> skipValue()
                    }
                    skipWs()
                    if (consume(',')) {
                        skipWs()
                    } else {
                        break
                    }
                }
            }
            finishDocument()
            val data = regions ?: throw JSONException("No value for regions")
            if (strict && data.distinctBy { it.id }.size != data.size) throw JSONException("Duplicate region")
            return Feed(data, day)
        }

        fun parseHeld(): Map<String, Held.Entry> {
            skipWs()
            expect('{')
            var out: Map<String, Held.Entry>? = null
            skipWs()
            if (peek() != '}') {
                while (true) {
                    val key = readString()
                    skipWs(); expect(':'); skipWs()
                    if (key == "regions") out = readHeldRegions() else skipValue()
                    skipWs()
                    if (consume(',')) skipWs() else break
                }
            }
            finishDocument()
            return out ?: throw JSONException("No value for regions")
        }

        private fun readHeldRegions(): Map<String, Held.Entry> {
            expect('[')
            val out = LinkedHashMap<String, Held.Entry>(16)
            skipWs()
            if (peek() != ']') {
                while (true) {
                    if (peek() == '{') {
                        val e = readHeldRegion()
                        out[e.region.id] = e
                    } else {
                        skipValue()
                    }
                    skipWs()
                    if (consume(',')) skipWs() else break
                }
            }
            expect(']')
            return out
        }

        private fun readHeldRegion(): Held.Entry {
            expect('{')
            var id = ""
            var nameUk: String? = null
            var nameEn: String? = null
            var emergency = false
            var groups: Map<String, List<DaySlots>> = emptyMap()
            var heldAt = 0L
            var partial = false
            var groupsAt: Map<String, Long> = emptyMap()
            skipWs()
            if (peek() != '}') {
                while (true) {
                    val key = readString()
                    skipWs(); expect(':'); skipWs()
                    when (key) {
                        "cpu" -> id = readOptString() ?: ""
                        "name_ua" -> nameUk = readOptString()
                        "name_en" -> nameEn = readOptString()
                        "emergency" -> emergency = readOptBoolean()
                        "schedule" -> groups = readSchedule()
                        "held_at" -> heldAt = readOptLong()
                        "partial" -> partial = readOptBoolean()
                        "groups_at" -> groupsAt = readLongMap()
                        else -> skipValue()
                    }
                    skipWs()
                    if (consume(',')) skipWs() else break
                }
            }
            expect('}')
            return Held.Entry(RegionData(id, nameUk ?: id, nameEn ?: id, emergency, groups), heldAt, partial, groupsAt)
        }

        fun parseBackup(): BackupData {
            skipWs()
            expect('{')
            var out: BackupData? = null
            skipWs()
            if (peek() != '}') {
                while (true) {
                    val key = readString()
                    skipWs(); expect(':'); skipWs()
                    if (key == "regions") out = readBackupRegions() else skipValue()
                    skipWs()
                    if (consume(',')) skipWs() else break
                }
            }
            finishDocument()
            return out ?: throw JSONException("No value for regions")
        }

        private fun readBackupRegions(): BackupData {
            expect('[')
            val regions = ArrayList<RegionData>(16)
            val at = HashMap<String, Long>(16)
            val overrides = HashSet<String>()
            skipWs()
            if (peek() != ']') {
                while (true) {
                    expect('{')
                    var id = ""
                    var nameUk: String? = null
                    var nameEn: String? = null
                    var emergency = false
                    var groups: Map<String, List<DaySlots>> = emptyMap()
                    var fetchedAt = 0L
                    var override = false
                    skipWs()
                    if (peek() != '}') {
                        while (true) {
                            val key = readString()
                            skipWs(); expect(':'); skipWs()
                            when (key) {
                                "cpu" -> id = readOptString() ?: ""
                                "name_ua" -> nameUk = readOptString()
                                "name_en" -> nameEn = readOptString()
                                "emergency" -> emergency = readOptBoolean()
                                "schedule" -> groups = readSchedule()
                                "fetched_at" -> fetchedAt = readOptLong()
                                "override" -> override = readOptBoolean()
                                else -> skipValue()
                            }
                            skipWs()
                            if (consume(',')) skipWs() else break
                        }
                    }
                    expect('}')
                    regions.add(RegionData(id, nameUk ?: id, nameEn ?: id, emergency, groups))
                    at[id] = fetchedAt
                    if (override) overrides.add(id)
                    skipWs()
                    if (consume(',')) skipWs() else break
                }
            }
            expect(']')
            return BackupData(regions, at, overrides)
        }

        private fun readOptLong(): Long {
            val c = peek()
            if (c in '0'..'9' || c == '-') {
                var neg = false
                val start = pos
                if (c == '-') { neg = true; pos++ }
                var v = 0L
                var digits = 0
                while (pos < len) {
                    val d = s[pos] - '0'
                    if (d in 0..9) { v = v * 10L + d; pos++; digits++ } else break
                }
                if (digits > 0 && (pos >= len || isDelim(s[pos]))) return if (neg) -v else v
                pos = start
                skipNumber()
                return s.substring(start, pos).toDoubleOrNull()?.toLong() ?: 0L
            }
            if (c == '"') return readString().toDoubleOrNull()?.toLong() ?: 0L
            skipValue()
            return 0L
        }

        private fun readLongMap(): Map<String, Long> {
            if (peek() != '{') { skipValue(); return emptyMap() }
            pos++
            val map = HashMap<String, Long>(16)
            skipWs()
            if (peek() != '}') {
                while (true) {
                    val k = readString()
                    skipWs(); expect(':'); skipWs()
                    map[k] = readOptLong()
                    skipWs()
                    if (consume(',')) skipWs() else break
                }
            }
            expect('}')
            return map
        }

        private fun readRegions(): List<RegionData> {
            expect('[')
            val out = ArrayList<RegionData>(24)
            skipWs()
            if (peek() != ']') {
                while (true) {
                    out.add(readRegion())
                    skipWs()
                    if (consume(',')) skipWs() else break
                }
            }
            expect(']')
            return out
        }

        private fun readRegion(): RegionData {
            expect('{')
            var id = ""
            var nameUk: String? = null
            var nameEn: String? = null
            var emergency = false
            var groups: Map<String, List<DaySlots>> = emptyMap()
            var hasSchedule = false
            var hasEmergency = false
            skipWs()
            if (peek() != '}') {
                while (true) {
                    val key = readString()
                    skipWs()
                    expect(':')
                    skipWs()
                    when (key) {
                        "cpu" -> {
                            if (strict && (id.isNotEmpty() || peek() != '"')) throw JSONException("Invalid region")
                            id = readOptString() ?: ""
                        }
                        "name_ua" -> nameUk = readOptString()
                        "name_en" -> nameEn = readOptString()
                        "emergency" -> {
                            if (strict && (hasEmergency || peek() !in "tf")) throw JSONException("Invalid emergency flag")
                            hasEmergency = true
                            emergency = readOptBoolean()
                        }
                        "schedule" -> {
                            if (strict && hasSchedule) throw JSONException("Duplicate schedule")
                            hasSchedule = true
                            groups = readSchedule()
                        }
                        else -> skipValue()
                    }
                    skipWs()
                    if (consume(',')) skipWs() else break
                }
            }
            expect('}')
            if (strict && (id.isBlank() || !emergency && groups.values.none { it.isNotEmpty() })) {
                throw JSONException("Unusable region")
            }
            return RegionData(id, nameUk ?: id, nameEn ?: id, emergency, groups)
        }

        private fun readSchedule(): Map<String, List<DaySlots>> {
            if (peek() != '{') { skipValue(); return emptyMap() }
            pos++
            val groups = LinkedHashMap<String, List<DaySlots>>(16)
            skipWs()
            if (peek() != '}') {
                while (true) {
                    val g = readString()
                    skipWs()
                    expect(':')
                    skipWs()
                    if (peek() == '{') {
                        if (strict && (g.isBlank() || g in groups)) throw JSONException("Invalid group")
                        groups[g] = readGroupDays()
                    } else {
                        skipValue()
                    }
                    skipWs()
                    if (consume(',')) skipWs() else break
                }
            }
            expect('}')
            return groups
        }

        private fun readGroupDays(): List<DaySlots> {
            pos++ // '{'
            val days = ArrayList<DaySlots>(3)
            skipWs()
            if (peek() != '}') {
                while (true) {
                    val d = readString()
                    skipWs()
                    expect(':')
                    skipWs()
                    val date = parseDateCached(d, dates)
                    if (date != null && peek() == '{') {
                        if (strict && days.any { it.date == date }) throw JSONException("Duplicate day")
                        days.add(DaySlots(date, readSlots()))
                    } else {
                        skipValue()
                    }
                    skipWs()
                    if (consume(',')) skipWs() else break
                }
            }
            expect('}')
            sortDays(days)
            return days
        }

        private fun readSlots(): BooleanArray {
            pos++ // '{'
            val off = BooleanArray(SLOTS)
            var seen = 0L
            skipWs()
            if (peek() != '}') {
                while (true) {
                    val idx = readSlotKeyIndex()
                    skipWs()
                    expect(':')
                    skipWs()
                    if (idx < 0) {
                        if (strict) throw JSONException("Invalid slot key")
                        skipValue()
                    } else {
                        val bit = 1L shl idx
                        if (seen and bit != 0L) throw JSONException("Duplicate slot at $pos")
                        seen = seen or bit
                        off[idx] = readSlotIsOff()
                    }
                    skipWs()
                    if (consume(',')) skipWs() else break
                }
            }
            expect('}')
            if (strict && seen != (1L shl SLOTS) - 1) throw JSONException("Incomplete day")
            return off
        }

        /** Reads a JSON string key and returns its half-hour slot index (0..47) without allocating a String. */
        private fun readSlotKeyIndex(): Int {
            expect('"')
            val start = pos
            if (start + 5 < len && s[start + 5] == '"' && s[start + 2] == ':') {
                val h0 = s[start] - '0'
                val h1 = s[start + 1] - '0'
                val m0 = s[start + 3] - '0'
                val m1 = s[start + 4] - '0'
                if (h0 in 0..2 && h1 in 0..9 && (m0 == 0 || m0 == 3) && m1 == 0) {
                    val hh = h0 * 10 + h1
                    if (hh < 24) {
                        pos = start + 6
                        return hh * 2 + if (m0 == 3) 1 else 0
                    }
                }
            }
            pos = start - 1
            val key = readString()
            if (key.length == 5 && key[2] == ':') {
                val h0 = key[0] - '0'; val h1 = key[1] - '0'
                val m0 = key[3] - '0'; val m1 = key[4] - '0'
                val hh = h0 * 10 + h1
                if (h0 in 0..2 && h1 in 0..9 && hh < 24 && (m0 == 0 || m0 == 3) && m1 == 0) {
                    return hh * 2 + if (m0 == 3) 1 else 0
                }
            }
            return -1
        }

        private fun readSlotIsOff(): Boolean {
            val c = peek()
            if (c in '0'..'9' && pos + 1 < len && isDelim(s[pos + 1])) {
                pos++
                if (c !in '0'..'2') throw JSONException("Unknown slot at $pos")
                return c != '1'
            }
            val raw = if (c == '"') readString() else {
                val start = pos
                skipNumber()
                s.substring(start, pos)
            }
            val value = raw.toDoubleOrNull()
            if (value != 0.0 && value != 1.0 && value != 2.0) {
                throw JSONException("Invalid slot at $pos")
            }
            return value != 1.0
        }

        private fun isDelim(c: Char) = c == ',' || c == '}' || c == ' ' || c == '\n' || c == '\r' || c == '\t'

        private fun readOptString(): String? {
            val c = peek()
            if (c == '"') return readString()
            if (c == 'n') { skipLiteral("null"); return null }
            val start = pos
            skipValue()
            return s.substring(start, pos)
        }

        private fun readOptBoolean(): Boolean {
            val c = peek()
            if (c == 't') { skipLiteral("true"); return true }
            if (c == 'f') { skipLiteral("false"); return false }
            if (c == '"') return readString().equals("true", ignoreCase = true)
            skipValue()
            return false
        }

        private fun readString(): String {
            expect('"')
            val start = pos
            while (pos < len) {
                val c = s[pos]
                if (c == '"') {
                    val res = s.substring(start, pos)
                    pos++
                    return res
                }
                if (c < ' ') throw JSONException("Control character at $pos")
                if (c == '\\') break
                pos++
            }
            if (pos >= len) throw JSONException("Unterminated string")
            strBuf.setLength(0)
            strBuf.append(s, start, pos)
            while (pos < len) {
                val c = s[pos++]
                if (c == '"') return strBuf.toString()
                if (c == '\\') {
                    if (pos >= len) throw JSONException("Unterminated escape")
                    when (val e = s[pos++]) {
                        '"', '\\', '/' -> strBuf.append(e)
                        'b' -> strBuf.append('\b')
                        'f' -> strBuf.append('\u000C')
                        'n' -> strBuf.append('\n')
                        'r' -> strBuf.append('\r')
                        't' -> strBuf.append('\t')
                        'u' -> {
                            if (pos + 4 > len) throw JSONException("Invalid unicode escape")
                            var code = 0
                            for (k in 0 until 4) {
                                val h = hexDigit(s[pos++])
                                if (h < 0) throw JSONException("Invalid unicode escape")
                                code = (code shl 4) or h
                            }
                            strBuf.append(code.toChar())
                        }
                        else -> throw JSONException("Invalid escape at $pos")
                    }
                } else {
                    if (c < ' ') throw JSONException("Control character at $pos")
                    strBuf.append(c)
                }
            }
            throw JSONException("Unterminated string")
        }

        private fun hexDigit(c: Char): Int = when (c) {
            in '0'..'9' -> c - '0'
            in 'a'..'f' -> c - 'a' + 10
            in 'A'..'F' -> c - 'A' + 10
            else -> -1
        }

        private fun skipValue(depth: Int = 0) {
            if (depth > 48) throw JSONException("JSON nesting too deep")
            skipWs()
            when (val c = peek()) {
                '"' -> skipString()
                '{' -> {
                    pos++; skipWs()
                    if (peek() != '}') {
                        while (true) {
                            skipString(); skipWs(); expect(':'); skipValue(depth + 1); skipWs()
                            if (consume(',')) skipWs() else break
                        }
                    }
                    expect('}')
                }
                '[' -> {
                    pos++; skipWs()
                    if (peek() != ']') {
                        while (true) {
                            skipValue(depth + 1); skipWs()
                            if (consume(',')) skipWs() else break
                        }
                    }
                    expect(']')
                }
                't' -> skipLiteral("true")
                'f' -> skipLiteral("false")
                'n' -> skipLiteral("null")
                '-', in '0'..'9' -> skipNumber()
                else -> throw JSONException("Unexpected char '$c' at $pos")
            }
        }

        private fun skipString() {
            readString()
        }

        private fun skipNumber() {
            consume('-')
            if (!consume('0')) digits()
            if (consume('.')) digits()
            if (consume('e') || consume('E')) {
                if (!consume('+')) consume('-')
                digits()
            }
        }

        private fun digits() {
            val start = pos
            while (pos < len && s[pos] in '0'..'9') pos++
            if (pos == start) throw JSONException("Expected digit at $pos")
        }

        private fun skipLiteral(lit: String) {
            if (!s.regionMatches(pos, lit, 0, lit.length)) throw JSONException("Expected $lit at $pos")
            pos += lit.length
        }

        private fun skipWs() {
            while (pos < len) {
                val c = s[pos]
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t') pos++ else break
            }
        }

        private fun peek(): Char = if (pos < len) s[pos] else '\u0000'

        private fun consume(ch: Char): Boolean {
            if (pos < len && s[pos] == ch) { pos++; return true }
            return false
        }

        private fun expect(ch: Char) {
            if (pos >= len || s[pos] != ch) throw JSONException("Expected '$ch' at $pos")
            pos++
        }
    }
}

object Logic {
    fun slotIndex(t: LocalDateTime): Int = (t.hour * 60 + t.minute) / 30

    fun slotStart(date: LocalDate, idx: Int): LocalDateTime =
        if (idx < SLOTS) LocalDateTime.of(date, SLOT_TIMES[idx])
        else LocalDateTime.of(date.plusDays((idx / SLOTS).toLong()), SLOT_TIMES[idx % SLOTS])

    /** Outage intervals, merged across midnight when consecutive days touch. */
    fun intervals(days: List<DaySlots>): List<Interval> {
        val out = ArrayList<Interval>(6)
        var prevDate: LocalDate? = null
        for (dIdx in days.indices) {
            val day = days[dIdx]
            val off = day.off
            val contiguous = prevDate != null && day.date == prevDate.plusDays(1)
            var i = 0
            while (i < SLOTS) {
                if (!off[i]) { i++; continue }
                var j = i + 1
                while (j < SLOTS && off[j]) j++
                val start = slotStart(day.date, i)
                val end = slotStart(day.date, j)
                val last = if (out.isNotEmpty()) out[out.size - 1] else null
                if (i == 0 && contiguous && last != null && last.end == start) {
                    out[out.size - 1] = Interval(last.start, end)
                } else {
                    out.add(Interval(start, end))
                }
                i = j
            }
            prevDate = day.date
        }
        if (out.isEmpty()) return out
        var dateSet: Set<LocalDate>? = null
        for (k in out.indices) {
            val iv = out[k]
            if (iv.end.hour == 0 && iv.end.minute == 0 && iv.end.second == 0 && iv.end.nano == 0) {
                val endDate = iv.end.toLocalDate()
                val hasDate = when (days.size) {
                    1 -> days[0].date == endDate
                    2 -> days[0].date == endDate || days[1].date == endDate
                    else -> {
                        val set = dateSet ?: HashSet<LocalDate>(days.size * 2).also { s ->
                            for (d in days) s.add(d.date)
                            dateSet = s
                        }
                        endDate in set
                    }
                }
                if (!hasDate) out[k] = Interval(iv.start, iv.end, true)
            }
        }
        return out
    }

    fun hm(t: LocalDateTime, day: LocalDate): String =
        if (t.toLocalDate() != day && t.hour == 0 && t.minute == 0) "24:00" else formatHm(t.hour, t.minute)

    /** "03:30–10:30, 14:00–18:00"; empty list → null so callers can pick the "no outages" wording. */
    fun formatDay(day: DaySlots): String? {
        val off = day.off
        var sb: StringBuilder? = null
        var i = 0
        while (i < SLOTS) {
            if (!off[i]) { i++; continue }
            var j = i + 1
            while (j < SLOTS && off[j]) j++
            val b = sb ?: StringBuilder(32).also { sb = it }
            if (b.isNotEmpty()) b.append(", ")
            b.append(SLOT_HM[i]).append('–').append(SLOT_HM[j])
            i = j
        }
        return sb?.toString()
    }
}

enum class Power { ON, OFF, UNKNOWN }

class Snapshot(
    val power: Power,
    /** When the current state ends, if that happens within known data. */
    val nextChange: LocalDateTime?,
    val today: DaySlots?,
    val tomorrow: DaySlots?,
    val emergency: Boolean,
    val warning: ScheduleWarning? = null,
) {
    companion object {
        fun build(region: RegionData?, group: String?, now: LocalDateTime): Snapshot {
            val days = if (region != null && group != null) region.days(group) else emptyList()
            val todayDate = now.toLocalDate()
            val tomorrowDate = todayDate.plusDays(1)
            var today: DaySlots? = null
            var tomorrow: DaySlots? = null
            for (i in days.indices) {
                val d = days[i]
                if (d.date == todayDate) today = d
                else if (d.date == tomorrowDate) tomorrow = d
            }
            if (today == null || region?.emergency == true)
                return Snapshot(Power.UNKNOWN, null, today, tomorrow, region?.emergency ?: false)
            val idx = Logic.slotIndex(now)
            val cur = today.off[idx]
            var next: LocalDateTime? = null
            val tOff = today.off
            for (i in idx + 1 until SLOTS) {
                if (tOff[i] != cur) { next = Logic.slotStart(today.date, i); break }
            }
            if (next == null && tomorrow != null) {
                val tmOff = tomorrow.off
                for (i in 0 until SLOTS) {
                    if (tmOff[i] != cur) { next = Logic.slotStart(tomorrow.date, i); break }
                }
            }
            return Snapshot(if (cur) Power.OFF else Power.ON, next, today, tomorrow, region?.emergency ?: false)
        }
    }
}

sealed class Change {
    data class NewDay(val date: LocalDate) : Change()
    data class DayChanged(val date: LocalDate) : Change()
}

object Diff {
    data class Delta(val added: String?, val removed: String?, val minutes: Int)

    fun delta(previous: String?, day: DaySlots): Delta? {
        if (previous == null || previous.length != SLOTS || previous.any { it != '0' && it != '1' }) return null
        val added = BooleanArray(SLOTS) { day.off[it] && previous[it] == '0' }
        val removed = BooleanArray(SLOTS) { !day.off[it] && previous[it] == '1' }
        val minutes = (removed.count { it } - added.count { it }) * 30
        return Delta(Logic.formatDay(DaySlots(day.date, added)), Logic.formatDay(DaySlots(day.date, removed)), minutes)
    }

    /**
     * Compares against signatures already announced (not the previous fetch),
     * so a day that briefly vanishes from the feed and returns unchanged doesn't notify twice.
     */
    fun changes(seen: Map<LocalDate, String>, region: RegionData, group: String, today: LocalDate): List<Change> {
        val days = region.days(group)
        val out = ArrayList<Change>()
        for (i in days.indices) {
            val d = days[i]
            if (d.date < today) continue
            when (seen[d.date]) {
                null -> out.add(Change.NewDay(d.date))
                d.signature -> Unit
                else -> out.add(Change.DayChanged(d.date))
            }
        }
        return out
    }
}
