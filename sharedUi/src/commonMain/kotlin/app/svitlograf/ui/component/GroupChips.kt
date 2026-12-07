package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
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
import app.svitlograf.sharedui.resources.group
import app.svitlograf.sharedui.resources.group_hint
import app.svitlograf.ui.preview.PreviewFakes
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

/** The outage groups as chips; tapping the [selected] one again clears it (null). */
@Composable
fun GroupChips(groups: List<String>, selected: String?, onSelect: (group: String?) -> Unit) {
    Text(
        stringResource(Res.string.group),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )

    Text(
        stringResource(Res.string.group_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    ChoiceChips(groups, selected, onSelect, modifier = Modifier.padding(top = 10.dp))
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun GroupChipsSelectedPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            GroupChips(PreviewFakes.groups, selected = "2.1") {}
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun GroupChipsUnselectedPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            GroupChips(PreviewFakes.groups, selected = null) {}
        }
    }
}
