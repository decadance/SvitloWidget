package app.svitlograf.ui.component

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.svitlograf.ui.channelmap.ChannelMapClient
import app.svitlograf.ui.theme.SvitlografTheme

/**
 * The SvitloBot map in a WebView; a tap on a channel's link reports the channel. Android Studio
 * previews show a placeholder: layoutlib has no WebView.
 */
@Composable
fun ChannelMap(onChannel: (channel: String) -> Unit, modifier: Modifier = Modifier) {
    val currentOnChannel by rememberUpdatedState(onChannel)

    if (LocalInspectionMode.current) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh))
    } else {
        AndroidView(
            factory = { context ->
                ChannelMapClient.webView(context) { channel -> currentOnChannel(channel) }
            },
            onRelease = { webView -> webView.destroy() },
            modifier = modifier,
        )
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ChannelMapPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ChannelMap(
                onChannel = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp),
            )
        }
    }
}
