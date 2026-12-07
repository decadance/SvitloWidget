package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.svitlograf.model.WidgetSizeClass

@Composable
actual fun SizeChipRow(
    sizes: List<WidgetSizeClass>,
    selected: Int,
    onSelect: (index: Int) -> Unit,
    modifier: Modifier,
) {
    val chips = rememberLazyListState()

    // Brings the chip of the page on show to the middle of the row.
    LaunchedEffect(selected) {
        val info = chips.layoutInfo
        val chipWidth = info.visibleItemsInfo.firstOrNull()?.size ?: 0

        chips.animateScrollToItem(
            index = selected,
            scrollOffset = (chipWidth - info.viewportSize.width) / 2 + info.beforeContentPadding,
        )
    }

    LazyRow(
        state = chips,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        itemsIndexed(sizes) { index, size ->
            SizeChip(
                size = size,
                selected = index == selected,
                onClick = { onSelect(index) },
            )
        }
    }
}
