package app.svitlograf.sync

import app.svitlograf.schedule.FeedParser
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [FeedFetcher] over HttpURLConnection. */
class HttpFeedFetcher(
    private val prefs: PreferenceStorage,
    private val storage: FeedStorage,
) : FeedFetcher {
    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 20_000
    }

    override suspend fun fetch(): FeedFetcher.Result = withContext(Dispatchers.IO) { download() }

    private fun download(): FeedFetcher.Result {
        var connection: HttpURLConnection? = null

        return try {
            connection = openConnection(prefs.etag?.takeIf { storage.exists() })

            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    prefs.recordNotModified(System.currentTimeMillis())
                    FeedFetcher.Result.Unchanged
                }
                HttpURLConnection.HTTP_OK -> store(connection)
                else -> fail("HTTP $code")
            }
        } catch (e: IOException) {
            fail(e)
        } catch (e: IllegalArgumentException) {
            // The body isn't a feed.
            fail(e)
        } catch (e: SecurityException) {
            // Thrown when the network is blocked for the app, e.g. by a firewall.
            fail(e)
        } finally {
            connection?.disconnect()
        }
    }

    /** A conditional GET when the stored feed's ETag is known. */
    private fun openConnection(etag: String?) =
        (URL(FeedFetcher.SOURCE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", "svitlograf-android")
            etag?.let { setRequestProperty("If-None-Match", it) }
        }

    private fun store(connection: HttpURLConnection): FeedFetcher.Result {
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val feed = FeedParser.parse(body)

        storage.save(body, feed)
        prefs.recordFetch(connection.getHeaderField("ETag"), System.currentTimeMillis())

        return FeedFetcher.Result.Updated(feed)
    }

    private fun fail(error: Exception): FeedFetcher.Result =
        fail(error.message ?: error.javaClass.simpleName)

    private fun fail(error: String): FeedFetcher.Result {
        prefs.lastError = error

        return FeedFetcher.Result.Failed(error)
    }
}
