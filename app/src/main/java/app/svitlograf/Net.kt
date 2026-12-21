package app.svitlograf

import java.net.HttpURLConnection
import java.net.URL

/** Tiny text HTTP client plus mirror URLs for GitHub raw files. */
object Net {
    private val rawRe = Regex("""^https://raw\.githubusercontent\.com/([^/]+)/([^/]+)/([^/]+)/(.+)$""")

    class Reply(val code: Int, val body: String, val etag: String?)

    /** The URL itself followed by the jsDelivr mirror when it is a raw GitHub file. */
    fun mirrors(url: String): List<String> {
        val m = rawRe.find(url) ?: return listOf(url)
        val (user, repo, branch, path) = m.destructured
        return listOf(
            url,
            "https://cdn.jsdelivr.net/gh/$user/$repo@$branch/$path",
        )
    }

    fun feedMirrors(): List<String> {
        val cdn = mirrors(SOURCE_URL).last()
        return listOf(cdn, cdn.replace("cdn.jsdelivr.net", "fastly.jsdelivr.net"))
    }

    fun host(url: String): String = runCatching { URL(url).host }.getOrDefault(url)

    fun get(
        url: String,
        accept: String? = null,
        etag: String? = null,
        ua: String = "svitlograf-android",
        connectMs: Int = 4_000,
        readMs: Int = 6_000,
        deadline: Long = System.nanoTime() + 10_000_000_000L,
    ): Reply {
        fun remaining(): Int {
            val ms = (deadline - System.nanoTime()) / 1_000_000
            if (ms <= 0) throw java.net.SocketTimeoutException("source deadline")
            return ms.toInt()
        }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = minOf(connectMs, remaining())
            readTimeout = minOf(readMs, remaining())
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", ua)
            if (accept != null) setRequestProperty("Accept", accept)
            if (etag != null) setRequestProperty("If-None-Match", etag)
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_NOT_MODIFIED) {
                error("HTTP $code")
            }
            val body = if (code == HttpURLConnection.HTTP_NOT_MODIFIED) "" else
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val buf = CharArray(8192)
                    buildString {
                        while (true) {
                            remaining()
                            val n = reader.read(buf)
                            if (n < 0) break
                            require(length + n <= 4_000_000) { "response too large" }
                            append(buf, 0, n)
                        }
                    }
                }
            return Reply(code, body, conn.getHeaderField("ETag"))
        } finally {
            conn.disconnect()
        }
    }
}
