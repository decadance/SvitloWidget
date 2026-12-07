package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import app.svitlograf.sharedui.resources.live_updates
import app.svitlograf.sharedui.resources.minutes_before
import app.svitlograf.sharedui.resources.minutes_fmt
import app.svitlograf.sharedui.resources.section_reminders
import app.svitlograf.ui.liveCountdownHint
import app.svitlograf.ui.preview.PreviewFakes
import app.svitlograf.ui.theme.SegBottom
import app.svitlograf.ui.theme.SegSingle
import app.svitlograf.ui.theme.SegTop
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

/**
 * Picks how many minutes before an outage the reminder fires: one of [choices], [selected]
 * checked. Below it, a switch for the live countdown when [live] says whether it is on; null where
 * the platform has none.
 */
@Composable
fun ReminderSection(
    choices: List<Int>,
    selected: Int,
    live: Boolean?,
    onSelect: (minutes: Int) -> Unit,
    onLive: (Boolean) -> Unit,
) {
    Text(
        stringResource(Res.string.section_reminders),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, top = 24.dp, bottom = 10.dp),
    )

    SegCard(shape = if (live == null) SegSingle else SegTop) {
        Text(
            stringResource(Res.string.minutes_before),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        ConnectedToggleRow(
            labels = choices.map { stringResource(Res.string.minutes_fmt, it) },
            selected = choices.indexOf(selected),
            modifier = Modifier.padding(top = 10.dp),
        ) { onSelect(choices[it]) }
    }

    if (live != null) {
        Spacer(Modifier.height(2.dp))

        SegCard(shape = SegBottom) {
            SwitchRow(Res.string.live_updates, liveCountdownHint, live, onLive)
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ReminderSectionDefaultPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ReminderSection(
                choices = PreviewFakes.reminderChoices,
                selected = PreviewFakes.REMINDER_MINUTES,
                live = null,
                onSelect = {},
                onLive = {},
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ReminderSectionLiveCountdownPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ReminderSection(
                choices = PreviewFakes.reminderChoices,
                selected = PreviewFakes.REMINDER_MINUTES,
                live = true,
                onSelect = {},
                onLive = {},
            )
        }
    }
}
