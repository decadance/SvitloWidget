package app.svitlograf.ui.channelmap

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import app.svitlograf.model.ChannelLink

/**
 * Keeps the SvitloBot map on svitlobot.in.ua and catches the tapped channel's t.me link instead
 * of opening Telegram.
 */
class ChannelMapClient(private val onChannel: (channel: String) -> Unit) : WebViewClient() {
    companion object {
        const val MAP_URL = "https://svitlobot.in.ua/map"

        /** The map in a new WebView; [onChannel] gets the channel of a tapped t.me link. */
        fun webView(context: Context, onChannel: (channel: String) -> Unit): WebView =
            WebView(context).apply {
                enableJavaScript(settings)
                settings.domStorageEnabled = true
                webViewClient = ChannelMapClient(onChannel)
                loadUrl(MAP_URL)
            }

        private const val MAP_HOST = "svitlobot.in.ua"
        private val TELEGRAM_HOSTS = setOf("t.me", "telegram.me")

        // SetJavaScriptEnabled: the map is a fixed, trusted page (svitlobot.in.ua/map) needing JS.
        @SuppressLint("SetJavaScriptEnabled")
        private fun enableJavaScript(settings: WebSettings) {
            settings.javaScriptEnabled = true
        }
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val host = request.url.host.orEmpty()

        if (host in TELEGRAM_HOSTS) {
            ChannelLink.name(request.url.toString())?.let(onChannel)

            return true
        }

        // Other sites don't open as the page; frames inside the map (its bot check) may load.
        val ownPage = host == MAP_HOST || host.endsWith(".$MAP_HOST")

        return request.isForMainFrame && !ownPage
    }
}
