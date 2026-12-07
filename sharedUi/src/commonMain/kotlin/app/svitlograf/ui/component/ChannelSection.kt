package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.sb_link
import app.svitlograf.sharedui.resources.sb_link_hint
import app.svitlograf.sharedui.resources.sb_title
import app.svitlograf.ui.preview.ChannelSectionFakes
import app.svitlograf.ui.text
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The selected address's SvitloBot channel: what it says, the link field (Done attaches the
 * link), "Pick on map", "Check" and, with a channel, "Remove".
 */
@Composable
fun ChannelSection(
    state: ChannelSectionState,
    onAttach: (text: String) -> Unit,
    onCheck: (text: String) -> Unit,
    onPickOnMap: () -> Unit,
    onRemove: () -> Unit,
) {
    // A new link (attached, removed, another address) replaces what was typed.
    var link by rememberSaveable(state.link) { mutableStateOf(state.link) }

    Text(
        stringResource(Res.string.sb_title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )

    Text(
        state.status.text(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    TextInput(
        value = link,
        onValueChange = { link = it },
        config = TextInputConfig(
            label = stringResource(Res.string.sb_link),
            placeholder = stringResource(Res.string.sb_link_hint),
            kind = TextInputKind.Link,
            onDone = { onAttach(link) },
        ),
        modifier = Modifier.padding(top = 10.dp),
    )

    ChannelButtons(
        canRemove = state.canRemove,
        onPickOnMap = onPickOnMap,
        onCheck = { onCheck(link) },
        onRemove = onRemove,
    )
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ChannelSectionNotSetPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ChannelSection(
                ChannelSectionFakes.notSet,
                onAttach = {},
                onCheck = {},
                onPickOnMap = {},
                onRemove = {},
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ChannelSectionCheckingPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ChannelSection(
                ChannelSectionFakes.checking,
                onAttach = {},
                onCheck = {},
                onPickOnMap = {},
                onRemove = {},
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ChannelSectionOnSameGroupPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ChannelSection(
                ChannelSectionFakes.onSameGroup,
                onAttach = {},
                onCheck = {},
                onPickOnMap = {},
                onRemove = {},
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ChannelSectionOffOtherGroupPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ChannelSection(
                ChannelSectionFakes.offOtherGroup,
                onAttach = {},
                onCheck = {},
                onPickOnMap = {},
                onRemove = {},
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ChannelSectionFailedPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ChannelSection(
                ChannelSectionFakes.failed,
                onAttach = {},
                onCheck = {},
                onPickOnMap = {},
                onRemove = {},
            )
        }
    }
}
