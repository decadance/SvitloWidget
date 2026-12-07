package app.svitlograf.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.ui.preview.MainScreenFakes
import app.svitlograf.ui.theme.SvitlografTheme

/**
 * The home-screen [widget] preview, with a loading indicator fading in over its top while a
 * sync is [syncing].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WidgetPreviewBox(widget: WidgetPreviewState, syncing: Boolean, modifier: Modifier = Modifier) {
    Box(modifier) {
        LocalWidgetPreview.current(widget, Modifier)

        AnimatedVisibility(
            visible = syncing,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp),
        ) {
            ContainedLoadingIndicator()
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WidgetPreviewBoxIdlePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetPreviewBox(MainScreenFakes.singlePlace.widget, syncing = false)
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WidgetPreviewBoxSyncingPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetPreviewBox(MainScreenFakes.singlePlace.widget, syncing = true)
        }
    }
}
