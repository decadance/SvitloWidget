package app.svitlograf

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

internal object Gpv {
    private val regions = mapOf(
        "poltavska-oblast" to ("poltavska-oblast" to "poltava"),
        "chernihivska-oblast" to ("chernihivska-oblast" to "chernihiv"),
        "kharkivska-oblast" to ("kharkivska-oblast" to "kharkiv"),
        "zhytomyrska-oblast" to ("zhytomyrska-oblast" to "zhytomyr"),
        "odeska-oblast" to ("odeska-oblast" to "odesa"),
        "dnipropetrovska-oblast" to ("dnipropetrovska-oblast" to "dnipro"),
        "kiivska-oblast" to ("kyivska-oblast" to "kyiv-region"),
        "kyiv" to ("kyiv" to "kyiv"),
        "dnipro-cek" to ("dnipropetrovska-oblast/tsek" to "dnipro-cek"),
        "dnipro-dnem" to ("dnipropetrovska-oblast" to "dnipro"),
    )

    fun url(id: String) = regions[id]?.let { "https://gpv-ua.com/${it.first}" }

    fun convert(s: Backup.Source, html: String, today: LocalDate, now: Long): JSONObject {
        val body = html.substringAfter("""<script data-page="app" type="application/json">""", "")
            .substringBefore("</script>", "")
        val page = JSONObject(body)
        require(page.getString("component") == "Region")
        val props = page.getJSONObject("props")
        val region = props.getJSONObject("region")
        require(region.getString("slug") == regions.getValue(s.id).second)
        val health = region.getJSONObject("health")
        require(health.getString("status") == "ok" && health.get("stale") == false)
        val checked = Instant.parse(health.getString("succeededAt")).toEpochMilli()
        require(checked in (now - STALE_MS)..now) { "stale GPV check" }
        val published = listOf("sourceUpdatedAt", "changedAt").firstOrNull { !health.isNull(it) }
            ?.let { Instant.parse(health.getString(it)).toEpochMilli().also { at -> require(at in 1..checked) } }
        val groups = props.getJSONArray("groups")
        val conditional = JSONObject()
        val schedule = JSONObject()
        val seen = mutableSetOf<String>()
        var emergency = false
        for (i in 0 until groups.length()) {
            val item = groups.getJSONObject(i)
            val group = item.getString("group")
            require(seen.add(group) && group in QueueCatalog.groups(null, s.id))
            val days = item.getJSONArray("days")
            val out = JSONObject()
            val dates = mutableSetOf<String>()
            for (j in 0 until days.length()) {
                val day = days.getJSONObject(j)
                val date = day.getString("date")
                if (date != today.toString() && date != today.plusDays(1).toString()) continue
                require(dates.add(date))
                when (day.getString("status")) {
                    "unknown" -> continue
                    "emergency" -> if (date == today.toString()) emergency = true
                    "scheduled" -> {
                        val values = slots(day, s.poltava)
                        if (values != null) out.put(date, values)
                        else if (date == today.toString()) conditional.put(group, true)
                    }
                    else -> error("unknown GPV status")
                }
            }
            if (out.length() > 0) schedule.put(group, out)
        }
        return JSONObject().put("cpu", s.id).put("name_ua", s.uk).put("name_en", s.en)
            .put("emergency", emergency).put("schedule", schedule)
            .put("conditional", conditional).put("source_at", published ?: 0L)
            .put("checked_at", checked).put("fetched_at", checked)
    }

    private fun slots(day: JSONObject, poltava: Boolean): JSONObject? {
        var conditional = false
        val intervals = day.getJSONArray("intervals")
        val out = JSONObject()
        for (i in 0 until SLOTS) out.put(SLOT_HM[i], 1)
        var cursor = 0
        var minutes = 0
        for (i in 0 until intervals.length()) {
            val span = intervals.getJSONArray(i)
            val start = span.get(0)
            val end = span.get(1)
            require(start is Int && end is Int && span.length() == 3)
            when (span.getString(2)) {
                "off" -> Unit
                "maybe" -> { require(poltava); conditional = true }
                else -> error("invalid interval")
            }
            require(start >= cursor && end > start && end <= 1440 && start % 30 == 0 && end % 30 == 0)
            for (k in start / 30 until end / 30) out.put(SLOT_HM[k], 2)
            minutes += end - start
            cursor = end
        }
        // Conditional minutes are counted inconsistently by the source. Never publish such a day.
        if (conditional) return null
        require(day.get("minutesOff") == minutes)
        return out
    }
}
