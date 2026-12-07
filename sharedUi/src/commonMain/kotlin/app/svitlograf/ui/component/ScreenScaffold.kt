package app.svitlograf.ui.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.app_name
import app.svitlograf.sharedui.resources.app_subtitle
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The frame of a screen: a title bar above [content], which gets the padding the bars and system
 * insets take. On Android the bar is a collapsing top app bar and [snackbarHost] sits at the
 * bottom; on iOS the native navigation bar outside Compose shows the title and there are no
 * snackbars.
 */
@Composable
expect fun ScreenScaffold(
    title: String,
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
)

@Preview(name = "Light", heightDp = 400)
@Preview(name = "Dark", heightDp = 400, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ScreenScaffoldPreview() = SvitlografTheme {
    ScreenScaffold(title = stringResource(Res.string.app_name)) { innerPadding ->
        Text(
            stringResource(Res.string.app_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
        )
    }
}
