package app.svitlograf

import android.content.Context
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

internal object Chernivtsi {
    const val ID = "chernivetska-oblast"
    const val URL = "https://oblenergo.cv.ua/shutdowns/"
    const val RESERVE = "https://raw.githubusercontent.com/ABovsh/svitlyachok-data/main/data/chernivtsi.json"
    private val date = DateTimeFormatter.ofPattern("dd.MM.uuuu", java.util.Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)
    private val table = Regex("""<div id="gsv"[^>]*>\s*<ul>\s*<p>\s*(\d{2}\.\d{2}\.\d{4})\s*</p>""")
    private val label = Regex("""<li id="grp(\d+)" data-id="(\d+)">Група<b>(\d+)</b></li>""")
    private val row = Regex("""<div id="inf(\d+)" data-id="(\d+)">((?:<u>[^<>]{1,3}</u>\s*){48})</div>""")
    private val cell = Regex("""<u>(в|з|мз)</u>""")
    private val groups = (1..12).map(Int::toString)

    fun fetch(ctx: Context, today: LocalDate, now: Long, get: (String) -> String): JSONObject? {
        val direct = SourceHealth.attempt(ctx, ID, URL) {
            val html = get(URL)
            val entry = official(html, today, now)
            if ("?next" in html) {
                val url = URL + "?next"
                val tomorrow = today.plusDays(1)
                val next = SourceHealth.attempt(ctx, ID, url) {
                    official(get(url), tomorrow, now)
                }
                if (next != null) {
                    val schedule = entry.getJSONObject("schedule")
                    val future = next.getJSONObject("schedule")
                    for (group in future.keys()) {
                        val days = schedule.optJSONObject(group) ?: JSONObject().also { schedule.put(group, it) }
                        days.put(tomorrow.toString(), future.getJSONObject(group).getJSONObject(tomorrow.toString()))
                    }
                    entry.put("nextConditional", next.getJSONObject("conditional"))
                }
            }
            entry
        }
        // A conditional operator interval must not be replaced by another copy.
        return direct ?: SourceHealth.attempt(ctx, ID, RESERVE) {
            reserve(JSONObject(get(RESERVE)), today, now)
        }
    }

    // The page clock and "Сторінку відкрито" can be a day ahead of the table.
    fun official(html: String, day: LocalDate, now: Long): JSONObject {
        require('\uFFFD' !in html && html.length <= 500_000)
        val header = table.findAll(html).single()
        require(LocalDate.parse(header.groupValues[1], date) == day) { "wrong table date" }
        val body = html.substring(header.range.last + 1)
        require(label.findAll(body).map { it.groupValues.drop(1) }.toList() == groups.map { listOf(it, it, it) })
        require(body.split("id=\"inf").size == 13)
        val axis = body.substringAfter("</ul>", "").substringBefore("<div id=\"inf1\"", "")
        val labels = Regex("""(\d\d)<em>:(00|30)</em>""").findAll(axis).map {
            it.groupValues[1] + ":" + it.groupValues[2]
        }.toList()
        val expected = SLOT_HM.take(SLOTS)
        require(labels == expected || labels == expected.toMutableList().apply { add(47, "00:00") })
        val rows = row.findAll(body).toList()
        require(rows.size == groups.size)
        val values = groups.mapIndexed { index, group ->
            val (_, id, data, cells) = rows[index].groupValues
            require(id == group && data == group && cell.replace(cells, "").isBlank())
            cell.findAll(cells).map {
                when (it.groupValues[1]) {
                    "в" -> "0"
                    "з" -> "1"
                    "мз" -> "3"
                    else -> error("unknown cell")
                }
            }.joinToString("")
        }
        return entry(day, values, now, now)
    }

    fun reserve(json: JSONObject, day: LocalDate, now: Long): JSONObject {
        require(json.getString("region") == "chernivtsi")
        val checked = Instant.parse(json.getString("checked")).toEpochMilli()
        val updated = Instant.parse(json.getString("updated")).toEpochMilli()
        require(checked in (now - STALE_MS)..now && updated in 1..checked)
        val data = json.getJSONObject("days").getJSONObject(day.toString())
        require(data.length() == groups.size)
        return entry(day, groups.map { data.get(it) as String }, updated, checked)
    }

    private fun entry(day: LocalDate, values: List<String>, published: Long, checked: Long): JSONObject {
        val schedule = JSONObject()
        val conditional = JSONObject()
        for ((i, text) in values.withIndex()) {
            require(text.length == SLOTS && text.all { it in "013" })
            // The binary schedule cannot express possible energisation. Omit this group-day.
            if ('3' in text) {
                conditional.put(groups[i], true)
                continue
            }
            val slots = JSONObject()
            for (j in text.indices) slots.put(SLOT_HM[j], if (text[j] == '1') 1 else 2)
            schedule.put(groups[i], JSONObject().put(day.toString(), slots))
        }
        return JSONObject().put("cpu", ID).put("schedule", schedule)
            .put("conditional", conditional).put("source_at", published).put("checked_at", checked).put("fetched_at", checked)
    }
}
