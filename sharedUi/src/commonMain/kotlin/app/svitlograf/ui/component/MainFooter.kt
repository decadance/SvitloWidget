package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.footer_error
import app.svitlograf.sharedui.resources.footer_never
import app.svitlograf.sharedui.resources.footer_source
import app.svitlograf.sharedui.resources.footer_updated
import app.svitlograf.sharedui.resources.footer_version
import app.svitlograf.ui.preview.PreviewFakes
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The main screen's last lines: when the schedule was fetched ([fetchedAt], formatted Kyiv time;
 * null = never), the last error, the data source and the [appVersion], then "Check for updates"
 * (when [onCheckUpdates] is given) and the privacy policy links.
 */
@Composable
fun MainFooter(
    fetchedAt: String?,
    lastError: String?,
    appVersion: String,
    onCheckUpdates: (() -> Unit)?,
    onOpenPrivacy: () -> Unit,
) {
    val time = fetchedAt ?: stringResource(Res.string.footer_never)
    val lines = buildList {
        add(stringResource(Res.string.footer_updated, time))
        lastError?.let { add(stringResource(Res.string.footer_error, it)) }
        add(stringResource(Res.string.footer_source))
        add(stringResource(Res.string.footer_version, appVersion))
    }

    Text(
        lines.joinToString("\n"),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp, start = 4.dp, end = 4.dp),
    )

    FooterLinks(onCheckUpdates, onOpenPrivacy)
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun MainFooterFetchedPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            MainFooter(
                fetchedAt = PreviewFakes.fetchedAt,
                lastError = null,
                appVersion = PreviewFakes.APP_VERSION,
                onCheckUpdates = {},
            ) {}
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun MainFooterNeverFetchedErrorPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            MainFooter(
                fetchedAt = null,
                lastError = PreviewFakes.FETCH_ERROR,
                appVersion = PreviewFakes.APP_VERSION,
                onCheckUpdates = null,
            ) {}
        }
    }
}
