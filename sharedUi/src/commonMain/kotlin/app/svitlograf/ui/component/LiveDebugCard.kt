package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.debug_title
import app.svitlograf.ui.label
import app.svitlograf.ui.preview.LiveDebugFakes
import app.svitlograf.ui.text
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

/**
 * Debug builds: what the live countdown is doing, with a button per fake outage to walk its
 * notification through the phases; [onAction] gets the button that was tapped.
 */
@Composable
fun LiveDebugCard(state: LiveDebugState, onAction: (LiveDebugAction) -> Unit) {
    val colors = MaterialTheme.colorScheme

    SegCard(modifier = Modifier.padding(top = 8.dp)) {
        Text(
            stringResource(Res.string.debug_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
        )

        Text(
            state.text(),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )

        LiveDebugAction.entries.forEach { action ->
            FilledTonalButton(
                onClick = { onAction(action) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                Text(stringResource(action.label))
            }
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun LiveDebugCardFakeOutagePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            LiveDebugCard(LiveDebugFakes.fakeOutage, onAction = {})
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun LiveDebugCardRealScheduleWarningsPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            LiveDebugCard(LiveDebugFakes.realSchedule, onAction = {})
        }
    }
}
