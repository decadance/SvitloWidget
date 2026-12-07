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
 * "Pick on map", "Check" and, when the address has a channel ([canRemove]), "Remove" in the error
 * colour. The buttons wrap onto a second line when they don't fit, and grow with the font, so no
 * label is cut off.
 */
@Composable
expect fun ChannelButtons(
    canRemove: Boolean,
    onPickOnMap: () -> Unit,
    onCheck: () -> Unit,
    onRemove: () -> Unit,
)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Narrow", widthDp = 300)
@Composable
private fun ChannelButtonsWithChannelPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ChannelButtons(canRemove = true, onPickOnMap = {}, onCheck = {}, onRemove = {})
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ChannelButtonsWithoutChannelPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ChannelButtons(canRemove = false, onPickOnMap = {}, onCheck = {}, onRemove = {})
        }
    }
}
