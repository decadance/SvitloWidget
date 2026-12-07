package app.svitlograf.ui.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.ui.theme.SvitlografTheme

/** [count] page dots with the [selected] one stretched into a bar in the primary colour. */
@Composable
fun PagerDots(count: Int, selected: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        repeat(count) { index ->
            val active = index == selected
            val width by animateDpAsState(if (active) 16.dp else 6.dp)

            Box(
                Modifier
                    .size(width = width, height = 6.dp)
                    .background(
                        color = if (active) colors.primary else colors.outlineVariant,
                        shape = RoundedCornerShape(3.dp),
                    )
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PagerDotsSecondPagePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PagerDots(count = 7, selected = 1)
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PagerDotsLastPagePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PagerDots(count = 7, selected = 6)
        }
    }
}
