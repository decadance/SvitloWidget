package app.svitlograf.ui.preview

import android.content.Context
import android.widget.RemoteViews
import app.svitlograf.model.WidgetLook
import app.svitlograf.model.WidgetLooks
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.widget.CountdownState
import app.svitlograf.widget.CountdownViews
import app.svitlograf.widget.WidgetColors
import app.svitlograf.widget.WidgetState

/** The classic widget's big countdown for its Glance previews. */
object BigCountdownFakes {
    /** The big countdown look at 4×4 cells: "Off at 16:00" over the number. */
    fun state(ctx: Context): CountdownState {
        val looks = WidgetLooks().with(
            WidgetSizeClass.S43,
            WidgetSizeClass.S43.looks.indexOf(WidgetLook.BIG_COUNTDOWN),
        )
        val data = WidgetDataFakes.withLooks(WidgetDataFakes.configured, looks)
        val widget = WidgetState.create(
            ctx,
            data,
            WidgetStateFakes.TALL_WIDTH_DP,
            WidgetStateFakes.TALL_HEIGHT_DP,
        )

        return requireNotNull(widget.countdown)
    }

    /** The [state]'s chronometer in [colors], as `BigCountdown` builds it. */
    fun views(ctx: Context, state: CountdownState, colors: WidgetColors): RemoteViews? =
        CountdownViews.create(
            ctx,
            state.endElapsed,
            CountdownState.BIG_TEXT_SP,
            state.style,
            colors.onSurface,
        )
}
