package app.svitlograf.widget

import androidx.annotation.LayoutRes
import app.svitlograf.R

/**
 * The countdown Chronometer's layout. RemoteViews can set a TextView's size, colour and gravity
 * but not its typeface, weight or shadow, so each of those needs a layout of its own. [weight] is
 * the layout's Google Sans weight ([WidgetFont.DISPLAY]), which the countdown is fitted with.
 */
enum class TimerStyle(@LayoutRes val layout: Int, val weight: Int) {
    /** The semibold most countdowns use, the classic widget's pill included. */
    SEMIBOLD(R.layout.widget_countdown, WidgetFont.SEMIBOLD),

    /** The medium weight: the countdown bar, dial, countdown and wide dial looks. */
    MEDIUM(R.layout.widget_countdown_medium, WidgetFont.MEDIUM),

    /** The regular weight: the 2×1 status look, the 4×2 wide countdown and the big countdown. */
    REGULAR(R.layout.widget_countdown_regular, WidgetFont.REGULAR),

    /** Medium, white and shadowed, for the No background look. */
    SHADOW(R.layout.widget_countdown_shadow, WidgetFont.MEDIUM),
}
