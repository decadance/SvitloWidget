package app.svitlograf.sync

import kotlin.coroutines.resume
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

/** [ChannelFetcher] over Foundation's NSURLSession, for iOS and watchOS. */
class UrlSessionChannelFetcher : ChannelFetcher {
    companion object {
        private const val TIMEOUT_SECONDS = 20.0
        private const val HTTP_OK = 200
    }

    override suspend fun fetch(name: String): ChannelFetcher.Result {
        val url = NSURL.URLWithString(ChannelFetcher.pageUrl(name))
            ?: return ChannelFetcher.Result.Failed("Bad channel name")

        val reply = download(request(url))
        val body = reply.body

        return when {
            reply.error != null -> ChannelFetcher.Result.Failed(reply.error)
            reply.status == HTTP_OK && body != null -> ChannelFetcher.Result.Page(body)
            else -> ChannelFetcher.Result.Failed("HTTP ${reply.status}")
        }
    }

    /** What came back: the HTTP status and body, or what went wrong. */
    private class Reply(
        val status: Int? = null,
        val body: String? = null,
        val error: String? = null,
    )

    private fun request(url: NSURL): NSMutableURLRequest {
        val request = NSMutableURLRequest.requestWithURL(url)

        request.setTimeoutInterval(TIMEOUT_SECONDS)
        request.setCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
        request.setValue("svitlograf-apple", forHTTPHeaderField = "User-Agent")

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
                        error = error?.localizedDescription,
                    ),
                )
            }

            continuation.invokeOnCancellation { task.cancel() }
            task.resume()
        }
}
