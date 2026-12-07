package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.ui.preview.PreviewFakes
import app.svitlograf.ui.theme.SegSingle
import app.svitlograf.ui.theme.SvitlografTheme
import app.svitlograf.ui.theme.segShape

/** A card of a segmented list (Android 16+ settings look); [shape] is one of the Seg* shapes. */
@Composable
expect fun SegCard(
    modifier: Modifier = Modifier,
    shape: Shape = SegSingle,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun SegCardGroupPreview() = SvitlografTheme {
    Surface {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            PreviewFakes.placeNames.forEachIndexed { index, name ->
                SegCard(
                    shape = segShape(index, PreviewFakes.placeNames.size),
                    onClick = {}
                ) { Text(name) }
            }
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun SegCardSinglePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            SegCard(color = MaterialTheme.colorScheme.primaryContainer) {
                Text(PreviewFakes.homePlace.name)
            }
        }
    }
}
