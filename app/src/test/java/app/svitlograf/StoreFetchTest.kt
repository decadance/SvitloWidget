package app.svitlograf

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.time.LocalDate

class StoreFetchTest {
    private fun res(name: String) = javaClass.getResource("/$name")!!.readText()

    @Test fun staleAndUndatedAnswersCannotReplaceAFresherFeed() {
        val fresh = res("sample.json")
        val day = LocalDate.of(2026, 11, 4)
        val (_, parsedDay) = Store.parseFresh(fresh, null)
        assertEquals(day, parsedDay)

        val older = fresh.replace("\"date_today\": \"2026-11-04\"", "\"date_today\": \"2026-11-03\"")
        val e = runCatching { Store.parseFresh(older, fresh) }.exceptionOrNull()
        assertTrue(e!!.message!!.startsWith("stale feed"))

        val undated = fresh.replace(Regex("\"date_today\"\\s*:\\s*\"[^\"]+\"\\s*,?"), "")
        val e2 = runCatching { Store.parseFresh(undated, fresh) }.exceptionOrNull()
        assertEquals("stale feed no date < 2026-11-04", e2!!.message)

        // Corrupt JSON is still rejected before replacing anything.
        assertNotNull(runCatching { Store.parseFresh("{bad", fresh) }.exceptionOrNull())
        assertTrue(runCatching { Store.parseFresh(undated, null) }.isFailure)
    }

    @Test fun githubFilesGetIndependentMirrors() {
        val raw = "https://raw.githubusercontent.com/chaichuk/UA-power-outages-monitor/main/artifacts/last-message.json"
        assertEquals(
            listOf(
                raw,
                "https://cdn.jsdelivr.net/gh/chaichuk/UA-power-outages-monitor@main/artifacts/last-message.json",
            ),
            Net.mirrors(raw),
        )
        assertEquals(listOf("https://example.com/a.json"), Net.mirrors("https://example.com/a.json"))
        assertTrue(Net.mirrors(raw).map { Net.host(it) }.toSet().size == 2)
    }

    private var server: HttpServer? = null

    @After fun stop() { server?.stop(0); server = null }

    @Test fun netHandlesOkErrorsAndNotModified() {
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/feed") { ex ->
                when (ex.requestHeaders.getFirst("If-None-Match")) {
                    "\"v1\"" -> { ex.sendResponseHeaders(304, -1); ex.close() }
                    else -> {
                        val body = "ok-ї".toByteArray()
                        ex.responseHeaders.add("ETag", "\"v1\"")
                        ex.sendResponseHeaders(200, body.size.toLong())
                        ex.responseBody.use { it.write(body) }
                    }
                }
            }
            createContext("/missing") { ex -> ex.sendResponseHeaders(404, -1); ex.close() }
            start()
        }
        server = s
        val base = "http://127.0.0.1:${s.address.port}"
        val ok = Net.get("$base/feed")
        assertEquals(200, ok.code)
        assertEquals("ok-ї", ok.body)
        assertEquals("\"v1\"", ok.etag)
        val cached = Net.get("$base/feed", etag = "\"v1\"")
        assertEquals(304, cached.code)
        assertEquals("", cached.body)
        val err = runCatching { Net.get("$base/missing") }.exceptionOrNull()
        assertEquals("HTTP 404", err?.message)
    }
}
