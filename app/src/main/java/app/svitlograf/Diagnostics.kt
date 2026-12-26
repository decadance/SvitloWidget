package app.svitlograf

import android.content.Context
import android.os.SystemClock
import java.time.Instant
import java.time.format.DateTimeFormatter

/** Structured records only. A run groups one refresh, never a device or a place. */
internal object Diagnostics {
    const val LIMIT = 128
    const val KEEP_MS = 72 * 60 * 60_000L
    private const val KEY = "events"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("diagnostics_v1", 0)
    private val time = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", java.util.Locale.US).withZone(KYIV)
    enum class Stage {
        PERIODIC, REQUEST, WIDGET_REQUEST, BOOT, WORKER, NETWORK, PARSER, CACHE, BACKUP, VOLYN,
        DTEK, CHANNEL, WIDGETS, LIVE, ALARM, COVERAGE, DECISION, HOME_DRAW, PERFORMANCE
    }
    enum class Code {
        START, OK, FAILED, RETRY, NOT_MODIFIED, STALE, MISSING, UNCHANGED, UPDATED, OFFLINE, DNS,
        TIMEOUT, TLS, IO, HTTP_4XX, HTTP_5XX, INVALID_DAY, INVALID_SLOT, INCOMPLETE, DUPLICATE,
        INVALID_REGION, INVALID_FORMAT, EMPTY, FUTURE, PREVIOUS, HELD, BACKUP, MAIN, VOLYN,
        NO_EVENT, NOT_FOUND, CHANNEL, HOUSE, SCHEDULE, UNKNOWN, SUPPRESSED, ELIGIBLE, SKIPPED, NO_DATA
    }

    fun reason(e: Exception): Code {
        val msg = e.message.orEmpty()
        return when {
            e is java.net.SocketTimeoutException -> Code.TIMEOUT
            e is java.net.UnknownHostException -> Code.DNS
            e is javax.net.ssl.SSLException -> Code.TLS
            e is java.net.ConnectException -> Code.OFFLINE
            e is java.io.IOException -> Code.IO
            msg.startsWith("HTTP 4") -> Code.HTTP_4XX
            msg.startsWith("HTTP 5") -> Code.HTTP_5XX
            msg.startsWith("Duplicate") -> Code.DUPLICATE
            msg.startsWith("Incomplete") -> Code.INCOMPLETE
            msg.contains("slot", true) -> Code.INVALID_SLOT
            msg.contains("region", true) -> Code.INVALID_REGION
            msg.startsWith("stale feed") -> Code.PREVIOUS
            msg.startsWith("future feed") -> Code.FUTURE
            msg.contains("date", true) -> Code.INVALID_DAY
            msg.startsWith("no current") -> Code.EMPTY
            e is org.json.JSONException -> Code.INVALID_FORMAT
            else -> Code.FAILED
        }
    }

    inline fun measure(ctx: Context, stage: Stage, run: Int, block: () -> Unit) {
        val start = clock()
        try {
            block()
            event(ctx, stage, Code.OK, run, start)
        } catch (e: Exception) {
            event(ctx, stage, reason(e), run, start)
            throw e
        }
    }

    fun clock() = SystemClock.elapsedRealtime()
    fun newRun() = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, 1_000_000)
    private val format = Regex("""([0-9]{1,14}) ([0-9]{1,6}) ([A-Z_]+) ([A-Z0-9_]+) ([0-9]{1,9}) (-?[0-9]{1,9}) ([0-9]{1,9}) ([0-9]{1,9}) ([0-9]{1,9})""")
    private val stages = Stage.entries.map { it.name }.toSet()
    private val codes = Code.entries.map { it.name }.toSet()
    internal fun retained(raw: String, now: Long): List<String> = raw.lineSequence().filter { line ->
        val match = format.matchEntire(line) ?: return@filter false
        val g = match.groupValues
        g[3] in stages && g[4] in codes && now - g[1].toLong() in 0 until KEEP_MS
    }.toList().takeLast(LIMIT)

    @Synchronized
    fun event(ctx: Context, stage: Stage, code: Code, run: Int = 0, start: Long = clock(),
              value: Long = 0, frames: Int = 0, slow: Int = 0, dropped: Int = 0) {
        runCatching {
            val now = System.currentTimeMillis()
            val p = prefs(ctx)
            val old = p.getString(KEY, "").orEmpty().lineSequence().filter {
                val at = it.substringBefore(' ').toLongOrNull() ?: return@filter false
                now - at in 0 until KEEP_MS
            }.toList()
            val line = listOf(now, run, stage, code, (clock() - start).coerceIn(0, 999999999),
                value.coerceIn(-999999999, 999999999), frames, slow, dropped).joinToString(" ")
            p.edit().putString(KEY, (old.takeLast(LIMIT - 1) + line).joinToString("\n")).apply()
        }
    }

    @Synchronized
    fun report(ctx: Context): String {
        val p = prefs(ctx)
        val raw = p.getString(KEY, "").orEmpty()
        val rows = retained(raw, System.currentTimeMillis())
        if (rows.joinToString("\n") != raw) p.edit().putString(KEY, rows.joinToString("\n")).apply()
        if (rows.isEmpty()) return ""
        return rows.joinToString("\n", prefix = "Timeline v1 (Kyiv) · run / stage / result / elapsed\n") {
            val fields = it.split(' ')
            val (at, run, stage, code, elapsed) = fields
            val detail = when (stage) {
                "PERFORMANCE" -> " cpuMs=" + fields[5] + " frames=" + fields[6] + " slow=" + fields[7] + " droppedSamples=" + fields[8]
                "CACHE" -> " dayDelta=" + fields[5]
                "WORKER" -> " attempt=" + fields[5]
                "HOME_DRAW" -> " processAgeMs=" + fields[5]
                else -> ""
            }
            time.format(Instant.ofEpochMilli(at.toLong())) + " #" + run + " " + stage + " " + code + " " + elapsed + "ms" + detail
        }
    }
}
