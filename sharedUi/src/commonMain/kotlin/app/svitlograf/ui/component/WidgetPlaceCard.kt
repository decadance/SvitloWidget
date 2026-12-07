package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.Place
import app.svitlograf.model.Power
import app.svitlograf.model.Region
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.group_lower
import app.svitlograf.sharedui.resources.ic_check
import app.svitlograf.sharedui.resources.place_not_set
import app.svitlograf.ui.label
import app.svitlograf.ui.preview.PreviewFakes
import app.svitlograf.ui.theme.SegSingle
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * One address in the widget's place picker: the [place] with its [region] and group, and a badge
 * for its current [power]. [selected] marks the place the widget is bound to.
 */
@Composable
fun WidgetPlaceCard(
    place: Place,
    region: Region?,
    power: Power,
    selected: Boolean,
    shape: Shape = SegSingle,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val language = AppLanguage.ofTexts(LocalLocale.current.language).tag
    val group = place.group
    val details = if (region != null && group != null) {
        "${region.name(language)} · ${stringResource(Res.string.group_lower, group)}"
    } else {
        stringResource(Res.string.place_not_set)
    }

    SegCard(
        shape = shape,
        color = if (selected) colors.secondaryContainer else colors.surfaceContainer,
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PowerBadge(power, place.configured)

            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 14.dp)
            ) {
                Text(
                    place.label(),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                )

                Text(
                    details,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }

            if (selected) {
                Icon(
                    painterResource(Res.drawable.ic_check),
                    null,
                    tint = colors.onSecondaryContainer
                )
            }
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WidgetPlaceCardSelectedPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetPlaceCard(
                PreviewFakes.homePlace,
                PreviewFakes.region,
                Power.ON,
                selected = true
            ) {}
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WidgetPlaceCardOffPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetPlaceCard(
                PreviewFakes.workPlace,
                PreviewFakes.region,
                Power.OFF,
                selected = false
            ) {}
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WidgetPlaceCardNotSetPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetPlaceCard(
                PreviewFakes.notSetPlace,
                region = null,
                power = Power.UNKNOWN,
                selected = false
            ) {}
        }
    }
}
