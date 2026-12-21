package app.svitlograf

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

internal object Gpv {
    private val regions = mapOf(
        "odeska-oblast" to ("odeska-oblast" to "odesa"),
        "dnipropetrovska-oblast" to ("dnipropetrovska-oblast" to "dnipro"),
        "kiivska-oblast" to ("kyivska-oblast" to "kyiv-region"),
        "kyiv" to ("kyiv" to "kyiv"),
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
        val groups = props.getJSONArray("groups")
        val schedule = JSONObject()
        for (i in 0 until groups.length()) {
            val item = groups.getJSONObject(i)
            val group = item.getString("group")
            require(!schedule.has(group))
            val days = item.getJSONArray("days")
            val out = JSONObject()
            for (j in 0 until days.length()) {
                val day = days.getJSONObject(j)
                val date = day.getString("date")
                if (date != today.toString() && date != today.plusDays(1).toString()) continue
                if (day.getString("status") == "unknown") continue
                require(day.getString("status") == "scheduled" && !out.has(date))
                out.put(date, slots(day))
            }
            if (out.length() > 0) schedule.put(group, out)
        }
        return JSONObject().put("cpu", s.id).put("name_ua", s.uk).put("name_en", s.en)
            .put("schedule", schedule).put("source_at", checked).put("checked_at", checked).put("fetched_at", checked)
    }

    private fun slots(day: JSONObject): JSONObject {
        val intervals = day.getJSONArray("intervals")
        val out = JSONObject()
        for (key in SLOT_HM) out.put(key, 1)
        var cursor = 0
        var minutes = 0
        for (i in 0 until intervals.length()) {
            val span = intervals.getJSONArray(i)
            val start = span.get(0)
            val end = span.get(1)
            require(start is Int && end is Int && span.getString(2) == "off")
            require(start >= cursor && end > start && end <= 1440 && start % 30 == 0 && end % 30 == 0)
            for (k in start / 30 until end / 30) out.put(SLOT_HM[k], 2)
            minutes += end - start
            cursor = end
        }
        require(day.get("minutesOff") == minutes)
        return out
    }
}
