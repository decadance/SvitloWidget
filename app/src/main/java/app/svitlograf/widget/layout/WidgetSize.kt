package app.svitlograf.widget.layout

/** The widget's size as the launcher reports it, plus the system font scale. */
data class WidgetSize(val widthDp: Int, val heightDp: Int, val fontScale: Float) {
    companion object {
        /**
         * The widget root's padding (16dp on every side in widget.xml), both sides together, dp.
         */
        private const val CONTENT_PADDING_DP = 32
    }

    val contentWidthDp = widthDp - CONTENT_PADDING_DP
    val contentHeightDp = heightDp - CONTENT_PADDING_DP
}
