package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.place_name
import app.svitlograf.sharedui.resources.place_name_hint
import app.svitlograf.sharedui.resources.sb_link
import app.svitlograf.sharedui.resources.sb_link_hint
import app.svitlograf.ui.preview.PreviewFakes
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

/**
 * A single-line text field set up by [config]; Done calls its `onDone` and then drops the focus.
 * [focus] asks for focus and reports its changes.
 */
@Composable
expect fun TextInput(
    value: String,
    onValueChange: (String) -> Unit,
    config: TextInputConfig,
    modifier: Modifier = Modifier,
    focus: TextInputFocus = TextInputFocus.NONE,
)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun TextInputNamePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            TextInput(
                value = PreviewFakes.homePlace.name,
                onValueChange = {},
                config = TextInputConfig(
                    label = stringResource(Res.string.place_name),
                    placeholder = stringResource(Res.string.place_name_hint),
                    kind = TextInputKind.Name,
                    onDone = {},
                ),
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun TextInputLinkEmptyPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            TextInput(
                value = "",
                onValueChange = {},
                config = TextInputConfig(
                    label = stringResource(Res.string.sb_link),
                    placeholder = stringResource(Res.string.sb_link_hint),
                    kind = TextInputKind.Link,
                    onDone = {},
                ),
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun TextInputLinkFilledPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            TextInput(
                value = PreviewFakes.CHANNEL,
                onValueChange = {},
                config = TextInputConfig(
                    label = stringResource(Res.string.sb_link),
                    placeholder = stringResource(Res.string.sb_link_hint),
                    kind = TextInputKind.Link,
                    onDone = {},
                ),
            )
        }
    }
}
