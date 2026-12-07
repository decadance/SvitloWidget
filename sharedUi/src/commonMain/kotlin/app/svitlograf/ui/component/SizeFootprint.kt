package app.svitlograf.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.theme.SvitlografTheme

/**
 * The cells [sizeClass] spans on a 4×3 grid of home-screen cells: its own cells solid, the rest
 * faint, in the content colour.
 */
@Composable
fun SizeFootprint(sizeClass: WidgetSizeClass, modifier: Modifier = Modifier) {
    val color = LocalContentColor.current

    Canvas(modifier.size(20.dp)) {
        val columns = 4
        val rows = 3
        val cell = 4.dp.toPx()
        val gap = 1.2.dp.toPx()
        val origin = Offset(
            x = (size.width - (columns * cell + (columns - 1) * gap)) / 2,
            y = (size.height - (rows * cell + (rows - 1) * gap)) / 2,
        )

        repeat(rows) { row ->
            repeat(columns) { column ->
                drawRoundRect(
                    color = color,
                    topLeft = Offset(
                        x = origin.x + column * (cell + gap),
                        y = origin.y + row * (cell + gap),
                    ),
                    size = Size(cell, cell),
                    cornerRadius = CornerRadius(1.2.dp.toPx()),
                    alpha = if (column < sizeClass.columns && row < sizeClass.rows) 1f else 0.27f,
                )
            }
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun SizeFootprintAllSizesPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WidgetSizeClass.entries.forEach { sizeClass -> SizeFootprint(sizeClass) }
            }
        }
    }
}
