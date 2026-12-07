package app.svitlograf.schedule

import app.svitlograf.model.ChannelPage
import app.svitlograf.model.DaySlots
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

/**
 * Reads a public channel's web preview (`t.me/s/<name>`). SvitloBot posts "🔴/🟢 HH:MM Світло
 * зникло/з'явилося" in Kyiv time (the post's `<time datetime>` is UTC) and, once a day, a
 * "Розклад: на сьогодні, DD.MM.YYYY" post with the schedule of the group the channel follows.
 * Bad markup gives fewer posts, never an exception.
 */
object ChannelParser {
    /** The posts, the channel's title, its power switches and the latest schedule post's days. */
    fun parse(name: String, html: String): ChannelPage {
        val posts = posts(html)
        val title = TITLE.find(html)?.groupValues?.get(1)?.let(::plain) ?: name
        val schedule = posts
            .sortedByDescending { it.id }
            .firstNotNullOfOrNull { post -> schedule(post.text).takeIf { it.isNotEmpty() } }
            .orEmpty()

        return ChannelPage(
            name = name,
            title = title,
            events = posts.mapNotNull(::event).sortedBy { it.postId },
            schedule = schedule,
        )
    }

    /** The posts with an id, a text and a time; others are skipped. */
    fun posts(html: String): List<ChannelPage.Post> {
        val starts = POST.findAll(html).toList()

        return starts.mapIndexedNotNull { index, start ->
            val end = starts.getOrNull(index + 1)?.range?.first ?: html.length

            post(start, html.substring(start.range.first, end))
        }
    }

    /** The switch a post reports; null if it isn't a power post. */
    fun event(post: ChannelPage.Post): ChannelPage.Event? {
        val match = EVENT.find(post.text) ?: return null
        val (hour, minute, word) = match.destructured

        val posted = post.at.toLocalDateTime(ScheduleCalculator.KYIV)
        val stated = posted.date.atTime(
            hour = hour.toInt().coerceIn(0, MAX_HOUR),
            minute = minute.toInt().coerceIn(0, MAX_MINUTE),
        )
        val tolerated = (post.at + EARLY_POST_TOLERANCE).toLocalDateTime(ScheduleCalculator.KYIV)

        // "23:58 Світло зникло" posted at 00:03 belongs to the day before.
        val at = if (stated > tolerated) {
            stated.date.minus(1, DateTimeUnit.DAY).atTime(stated.time)
        } else {
            stated
        }

        return ChannelPage.Event(on = word != POWER_OFF_WORD, at = at, postId = post.id)
    }

    /**
     * The days of a "Розклад" post; a day with no ranges listed has no outages. Not a schedule
     * post: empty.
     */
    fun schedule(text: String): List<DaySlots> {
        if (SCHEDULE_MARK !in text) return emptyList()

        val headers = DAY.findAll(text).toList()

        return headers.mapIndexedNotNull { index, header ->
            val blockEnd = headers.getOrNull(index + 1)?.range?.first ?: text.length
            val lineEnd = text.indexOf('\n', startIndex = header.range.last + 1)
            val blockStart = if (lineEnd in 0 until blockEnd) lineEnd else blockEnd

            date(header)?.let { date ->
                DaySlots(date, outageSlots(text.substring(blockStart, blockEnd)))
            }
        }
    }

    private const val MAX_HOUR = 23
    private const val MAX_MINUTE = 59
    private const val MINUTES_PER_HOUR = 60

    /** The groups of [RANGE] where the range's start and end times begin. */
    private const val FROM_GROUP = 1
    private const val TO_GROUP = 3
    private const val POWER_OFF_WORD = "зникло"
    private const val SCHEDULE_MARK = "Розклад"

    /** A post may say a time a little ahead of when it was posted. */
    private val EARLY_POST_TOLERANCE = 10.minutes

    private val POST = Regex("""data-post="[^"/]+/(\d+)"""")
    private val TEXT =
        Regex("""<div class="tgme_widget_message_text[^"]*"[^>]*>([\s\S]*?)</div>""")
    private val TIME = Regex("""<time datetime="([^"]+)"""")
    private val TITLE = Regex("""<meta property="og:title" content="([^"]*)"""")
    private val EVENT = Regex("""(\d{1,2}):(\d{2})\s+Світло\s+(зникло|з.явилося)""")

    // Both stay within one line, so a day's header and ranges can't run into other text.
    private val DAY =
        Regex("""на\s+(?:сьогодні|завтра)[^0-9\n]*(\d{2})\.(\d{2})\.(\d{4})""")
    private val RANGE = Regex("""(\d{1,2}):(\d{2})[ \t]*[-–—][ \t]*(\d{1,2}):(\d{2})""")
    private val LINE_BREAK = Regex("""<br\s*/?>""")
    private val TAG = Regex("<[^>]+>")

    private fun post(start: MatchResult, chunk: String): ChannelPage.Post? {
        val id = start.groupValues[1].toIntOrNull() ?: return null
        val text = TEXT.find(chunk)?.groupValues?.get(1) ?: return null
        val at = TIME
            .find(chunk)
            ?.groupValues
            ?.get(1)
            ?.let { time -> runCatching { Instant.parse(time) }.getOrNull() }
            ?: return null

        return ChannelPage.Post(id, at, plain(text))
    }

    private fun plain(html: String): String = html
        .replace(LINE_BREAK, "\n")
        .replace(TAG, "")
        .replace("&#39;", "'")
        .replace("&#039;", "'")
        .replace("&apos;", "'")
        .replace("&quot;", "\"")
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")

    private fun date(header: MatchResult): LocalDate? {
        val (day, month, year) = header.destructured

        return runCatching {
            LocalDate(year = year.toInt(), month = month.toInt(), day = day.toInt())
        }.getOrNull()
    }

    /** The time whose hour is regex group [hourGroup], followed by its minute. */
    private fun minuteOfDay(range: MatchResult, hourGroup: Int): Int {
        val hour = range.groupValues[hourGroup].toInt()
        val minute = range.groupValues[hourGroup + 1].toInt()

        return hour * MINUTES_PER_HOUR + minute
    }

    private fun outageSlots(block: String): BooleanArray {
        val off = BooleanArray(DaySlots.SLOTS)

        RANGE.findAll(block).forEach { range ->
            val from = minuteOfDay(range, FROM_GROUP)
            val to = minuteOfDay(range, TO_GROUP)

            val first = (from / DaySlots.SLOT_MINUTES).coerceIn(0, DaySlots.SLOTS)
            val end = ((to + DaySlots.SLOT_MINUTES - 1) / DaySlots.SLOT_MINUTES)
                .coerceIn(0, DaySlots.SLOTS)

            for (slot in first until end) off[slot] = true
        }

        return off
    }
}
