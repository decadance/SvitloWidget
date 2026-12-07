package app.svitlograf.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.model.Power
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.ic_bolt
import app.svitlograf.sharedui.resources.ic_bolt_off
import app.svitlograf.ui.theme.LocalPowerColors
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.painterResource

/** The power state as a round badge: bolt on a green or red container, grey when unknown. */
@Composable
fun PowerBadge(power: Power, configured: Boolean) {
    val colors = LocalPowerColors.current
    val (container, onContainer, icon) = when {
        configured && power == Power.ON -> Triple(
            colors.onContainer,
            colors.onOnContainer,
            Res.drawable.ic_bolt,
        )
        configured && power == Power.OFF -> Triple(
            colors.offContainer,
            colors.offOnContainer,
            Res.drawable.ic_bolt_off,
        )
        else -> Triple(
            colors.unknownContainer,
            colors.unknownOnContainer,
            Res.drawable.ic_bolt,
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .background(container, CircleShape)
    ) {
        Icon(
            painterResource(icon),
            null,
            tint = onContainer,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PowerBadgeOnPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PowerBadge(Power.ON, configured = true)
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PowerBadgeOffPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PowerBadge(Power.OFF, configured = true)
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PowerBadgeUnknownPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PowerBadge(Power.UNKNOWN, configured = false)
        }
    }
}
