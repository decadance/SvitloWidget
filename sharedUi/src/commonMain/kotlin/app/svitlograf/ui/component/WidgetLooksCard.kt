package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.preview.MainScreenFakes
import app.svitlograf.ui.theme.SvitlografTheme
import kotlinx.coroutines.launch

/**
 * The widget's looks, one size at a time: chips to pick the size, a swipeable pager with that
 * size's looks and page dots, kept in step. Choosing a look reports [onLook] only; [onAdd] gets
 * the size whose look is added to the home screen.
 */
@Composable
fun WidgetLooksCard(
    widget: WidgetPreviewState,
    sizes: List<WidgetSizeClass>,
    onLook: (WidgetSizeClass, Int) -> Unit,
    onAdd: (WidgetSizeClass) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pager = rememberPagerState { sizes.size }
    val scope = rememberCoroutineScope()

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(top = 14.dp, bottom = 16.dp)) {
            SizeChipRow(
                sizes = sizes,
                selected = pager.currentPage,
                onSelect = { index -> scope.launch { pager.animateScrollToPage(index) } },
            )

            HorizontalPager(
                state = pager,
                verticalAlignment = Alignment.Top,
                modifier = Modifier.padding(top = 12.dp),
            ) { page ->
                WidgetLookPage(sizes[page], widget, onLook, onAdd)
            }

            PagerDots(
                count = sizes.size,
                selected = pager.currentPage,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 10.dp),
            )
        }
    }
}

@Preview(name = "Light", heightDp = 800)
@Preview(name = "Dark", heightDp = 800, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WidgetLooksCardChosenLooksPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetLooksCard(
                widget = MainScreenFakes.liveAndLooks.widget,
                sizes = MainScreenFakes.liveAndLooks.lookSizes,
                onLook = { _, _ -> },
                onAdd = {},
            )
        }
    }
}
