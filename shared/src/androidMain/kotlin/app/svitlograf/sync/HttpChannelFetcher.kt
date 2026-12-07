package app.svitlograf.sync

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [ChannelFetcher] over HttpURLConnection. */
class HttpChannelFetcher : ChannelFetcher {
    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 20_000
    }

    override suspend fun fetch(name: String): ChannelFetcher.Result =
        withContext(Dispatchers.IO) { download(name) }

    private fun download(name: String): ChannelFetcher.Result {
        var connection: HttpURLConnection? = null

        return try {
            connection = openConnection(name)

            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val html = connection.inputStream.bufferedReader().use { it.readText() }

                    ChannelFetcher.Result.Page(html)
                }
                else -> ChannelFetcher.Result.Failed("HTTP $code")
            }
        } catch (e: IOException) {
            fail(e)
        } catch (e: IllegalArgumentException) {
            // A malformed response, e.g. a proxy's or captive portal's odd header.
            fail(e)
        } catch (e: SecurityException) {
            // Thrown when the network is blocked for the app, e.g. by a firewall.
            fail(e)
        } finally {
            connection?.disconnect()
        }
    }

    /** Redirects are not followed: a channel that moved or doesn't exist is an error. */
    private fun openConnection(name: String) =
        (URL(ChannelFetcher.pageUrl(name)).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "svitlograf-android")
        }

    private fun fail(error: Exception) =
        ChannelFetcher.Result.Failed(error.message ?: error.javaClass.simpleName)
}
