package app.svitlograf.sync

import app.svitlograf.schedule.FeedParser
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import kotlin.coroutines.resume
import kotlin.time.Clock
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setValue

/** [FeedFetcher] over Foundation's NSURLSession, for iOS and watchOS. */
class UrlSessionFeedFetcher(
    private val prefs: PreferenceStorage,
    private val storage: FeedStorage,
) : FeedFetcher {
    companion object {
        private const val TIMEOUT_SECONDS = 20.0
        private const val HTTP_OK = 200
        private const val HTTP_NOT_MODIFIED = 304
    }

    override suspend fun fetch(): FeedFetcher.Result {
        val reply = download(request(prefs.etag?.takeIf { storage.exists() }))

        return when {
            reply.error != null -> fail(reply.error)
            reply.status == HTTP_NOT_MODIFIED -> {
                prefs.recordNotModified(nowMillis())
                FeedFetcher.Result.Unchanged
            }
            reply.status == HTTP_OK -> store(reply)
            else -> fail("HTTP ${reply.status}")
        }
    }

    /** What came back: the HTTP status, the body and ETag, or what went wrong. */
    private class Reply(
        val status: Int? = null,
        val body: String? = null,
        val etag: String? = null,
        val error: String? = null,
    )

    /**
     * A conditional GET when the stored feed's ETag is known; the HTTP cache must not hide a
     * 304.
     */
    private fun request(etag: String?): NSMutableURLRequest {
        val url = NSURL.URLWithString(FeedFetcher.SOURCE_URL)!!
        val request = NSMutableURLRequest.requestWithURL(url)

        request.setTimeoutInterval(TIMEOUT_SECONDS)
        request.setCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
        request.setValue("svitlograf-apple", forHTTPHeaderField = "User-Agent")
        etag?.let { request.setValue(it, forHTTPHeaderField = "If-None-Match") }

        return request
    }

    private suspend fun download(request: NSMutableURLRequest): Reply =
        suspendCancellableCoroutine { continuation ->
            val session = NSURLSession.sharedSession
            val task = session.dataTaskWithRequest(request) { data, response, error ->
                val http = response as? NSHTTPURLResponse
                val text = data?.let { NSString.create(data = it, encoding = NSUTF8StringEncoding) }

                continuation.resume(
                    Reply(
                        status = http?.statusCode?.toInt(),
                        body = text?.toString(),
                        etag = http?.valueForHTTPHeaderField("ETag"),
                        error = error?.localizedDescription,
                    ),
                )
            }

            continuation.invokeOnCancellation { task.cancel() }
            task.resume()
        }

    private fun store(reply: Reply): FeedFetcher.Result =
        try {
            val body = requireNotNull(reply.body) { "empty body" }
            val feed = FeedParser.parse(body)

            storage.save(body, feed)
            prefs.recordFetch(reply.etag, nowMillis())

            FeedFetcher.Result.Updated(feed)
        } catch (e: IllegalArgumentException) {
            // The body isn't a feed.
            fail(e.message ?: e::class.simpleName.orEmpty())
        }

    private fun fail(error: String): FeedFetcher.Result {
        prefs.lastError = error

        return FeedFetcher.Result.Failed(error)
    }

    private fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()
}
