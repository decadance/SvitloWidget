package app.svitlograf

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * The official SvitloBot map (prototype). The user taps the point near home and then the channel link in
 * its card; we catch that t.me link instead of opening Telegram and hand the channel name back.
 */
class MapActivity : AppCompatActivity() {
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val web = WebView(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url
                    val host = url.host.orEmpty()
                    if (host == "t.me" || host == "telegram.me") {
                        val name = Svitlobot.channelName(url.toString())
                        if (name != null) {
                            setResult(RESULT_OK, Intent().putExtra(EXTRA_CHANNEL, name))
                            finish()
                        }
                        return true
                    }
                    // Stay on the map; other sites are not needed here.
                    return url.scheme != "https" || (host != "svitlobot.in.ua" && !host.endsWith(".svitlobot.in.ua"))
                }
            }
        }
        setContentView(web)
        ViewCompat.setOnApplyWindowInsetsListener(web) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            insets
        }
        web.loadUrl(MAP_URL)
        if (savedInstanceState == null) Toast.makeText(this, R.string.sb_map_toast, Toast.LENGTH_LONG).show()
    }

    companion object {
        const val EXTRA_CHANNEL = "channel"
        const val MAP_URL = "https://svitlobot.in.ua/map"
    }
}
