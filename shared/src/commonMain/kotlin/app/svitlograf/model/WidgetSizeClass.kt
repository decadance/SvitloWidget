package app.svitlograf.model

/**
 * The size buckets a widget's look is chosen for, with the looks each offers. Keys, order and
 * look indices are upstream's and are stored in the preferences: don't change them.
 */
enum class WidgetSizeClass(
    val key: String,
    val label: String,
    val looks: List<WidgetLook>,
    val defaultIndex: Int,
    val previewWidthDp: Int,
    val previewHeightDp: Int,
) {
    S11(
        key = "11",
        label = "1×1",
        looks = listOf(WidgetLook.SHAPE, WidgetLook.RING, WidgetLook.TIME),
        defaultIndex = 0,
        previewWidthDp = 100,
        previewHeightDp = 100,
    ),
    S21(
        key = "21",
        label = "2×1",
        looks = listOf(WidgetLook.STATUS, WidgetLook.COUNTDOWN_BAR, WidgetLook.PILL),
        defaultIndex = 0,
        previewWidthDp = 210,
        previewHeightDp = 100,
    ),
    S12(
        key = "12",
        label = "1×2",
        looks = listOf(WidgetLook.DAY, WidgetLook.COLUMN),
        defaultIndex = 1,
        previewWidthDp = 100,
        previewHeightDp = 210,
    ),
    S22(
        key = "22",
        label = "2×2",
        looks = listOf(WidgetLook.DIAL, WidgetLook.COUNTDOWN, WidgetLook.TWO_DAYS),
        defaultIndex = 1,
        previewWidthDp = 210,
        previewHeightDp = 210,
    ),
    S41(
        key = "41",
        label = "4×1",
        looks = listOf(WidgetLook.BAR, WidgetLook.NO_BACKGROUND, WidgetLook.CLASSIC),
        defaultIndex = 2,
        previewWidthDp = 330,
        previewHeightDp = 100,
    ),
    S42(
        key = "42",
        label = "4×2",
        looks = listOf(WidgetLook.WIDE_COUNTDOWN, WidgetLook.WIDE_DIAL, WidgetLook.CLASSIC),
        defaultIndex = 2,
        previewWidthDp = 330,
        previewHeightDp = 210,
    ),
    S43(
        key = "43",
        label = "4×3+",
        looks = listOf(WidgetLook.BIG_COUNTDOWN, WidgetLook.COUNTDOWN_PILL),
        defaultIndex = 1,
        previewWidthDp = 330,
        previewHeightDp = 320,
    );

    /** The launcher cells the size spans: the key's digits. */
    val columns: Int get() = key[0].digitToInt()
    val rows: Int get() = key[1].digitToInt()

    /** [index] brought into the range of [looks]. */
    fun clamp(index: Int): Int = index.coerceIn(0, looks.lastIndex)

    companion object {
        private const val TWO_COLUMNS_FROM_DP = 150
        private const val FOUR_COLUMNS_FROM_DP = 280
        private const val TWO_ROWS_FROM_DP = 150
        private const val THREE_ROWS_FROM_DP = 270
        private const val WIDE_COLUMNS = 4
        private const val TALL_ROWS = 3

        /** The class of a widget [widthDp] wide and [heightDp] high. */
        fun of(widthDp: Int, heightDp: Int): WidgetSizeClass {
            val columns = when {
                widthDp < TWO_COLUMNS_FROM_DP -> 1
                widthDp < FOUR_COLUMNS_FROM_DP -> 2
                else -> WIDE_COLUMNS
            }
            val rows = when {
                heightDp < TWO_ROWS_FROM_DP -> 1
                heightDp < THREE_ROWS_FROM_DP -> 2
                else -> TALL_ROWS
            }

            return when {
                columns == 1 && rows == 1 -> S11
                columns == 1 -> S12
                columns == 2 && rows == 1 -> S21
                columns == 2 -> S22
                rows == 1 -> S41
                rows == 2 -> S42
                else -> S43
            }
        }

        fun fromKey(key: String): WidgetSizeClass? = entries.firstOrNull { it.key == key }
    }
}
