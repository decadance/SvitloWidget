package app.svitlograf

import java.time.Instant
import org.json.JSONObject
import java.time.LocalDate

/**
 * YASNO's public outage API (the official source for Kyiv, Dnipro DNEM and Dnipro CEK schedules).
 * The answer maps group -> today/tomorrow, with half-hour slots marked Definite, Possible or NotPlanned.
 */
object Yasno {
    enum class Region(val id: String, val uk: String, val en: String, val region: Int, val dso: Int) {
        KYIV("kyiv", "Київ", "Kyiv", 25, 902),
        DNIPRO_DNEM("dnipro-dnem", "м. Дніпро (ДТЕК ДнЕМ)", "Dnipro City (DTEK DNEM)", 3, 301),
        DNIPRO_CEK("dnipro-cek", "Дніпропетровська область (ЦЕК)", "Dnipropetrovsk Region (CEK)", 3, 303);

        val url: String
            get() = "https://app.yasno.ua/api/blackout-service/public/shutdowns/regions/$region/dsos/$dso/planned-outages"

        companion object {
            fun of(id: String?): Region? = entries.firstOrNull { it.id == id }
        }
    }

    fun convert(r: Region, raw: JSONObject, today: LocalDate, now: Long): JSONObject {
        val schedule = JSONObject()
        val stamps = JSONObject()
        var emergency = false
        for (group in raw.keys()) {
            if (group == "updatedOn") continue
            require(group in QueueCatalog.groups(null, r.id))
            val days = raw.getJSONObject(group)
            val at = Instant.parse(days.getString("updatedOn")).toEpochMilli()
            require(at in 1..now) { "invalid YASNO timestamp" }
            val out = JSONObject()
            for (key in listOf("today", "tomorrow")) {
                val d = days.optJSONObject(key) ?: continue
                val date = LocalDate.parse(d.getString("date").take(10))
                if (date != today && date != today.plusDays(1)) continue
                require(date == if (key == "today") today else today.plusDays(1))
                when (d.getString("status")) {
                    "WaitingForSchedule" -> continue
                    "EmergencyShutdowns" -> if (date == today) emergency = true
                    "ScheduleApplies" -> out.put(date.toString(), slots(d))
                    else -> error("unknown YASNO status")
                }
            }
            if (out.length() > 0) schedule.put(group, out)
            stamps.put(group, at)
        }
        require(emergency || schedule.length() > 0) { "no YASNO schedule" }
        return JSONObject().put("cpu", r.id).put("name_ua", r.uk).put("name_en", r.en)
            .put("schedule", schedule).put("emergency", emergency).put("published", stamps)
            .put("fetched_at", stamps.keys().asSequence().minOf { stamps.getLong(it) })
    }

    private fun slots(day: JSONObject): JSONObject {
        val arr = day.getJSONArray("slots")
        val out = JSONObject()
        var cursor = 0
        for (i in 0 until arr.length()) {
            val slot = arr.getJSONObject(i)
            val start = slot.get("start")
            val end = slot.get("end")
            require(start is Int && end is Int && start == cursor && end > start && end <= 1440 && end % 30 == 0)
            val value = when (slot.getString("type")) {
                "Definite" -> 2
                "NotPlanned" -> 1
                else -> error("unconfirmed YASNO slot")
            }
            for (k in start / 30 until end / 30) out.put(SLOT_HM[k], value)
            cursor = end
        }
        require(cursor == 1440) { "incomplete YASNO schedule" }
        return out
    }
}
