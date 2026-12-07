package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.ui.theme.SvitlografTheme

/**
 * The footer's links: "Check for updates" when [onCheckUpdates] is given, then the privacy
 * policy.
 */
@Composable
expect fun FooterLinks(onCheckUpdates: (() -> Unit)?, onOpenPrivacy: () -> Unit)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun FooterLinksWithUpdatesPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            FooterLinks(onCheckUpdates = {}, onOpenPrivacy = {})
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun FooterLinksPrivacyOnlyPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            FooterLinks(onCheckUpdates = null, onOpenPrivacy = {})
        }
    }
}
