package app.svitlograf.ui.preview

import android.content.Context
import android.widget.RemoteViews
import app.svitlograf.model.WidgetLook
import app.svitlograf.model.WidgetLooks
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.widget.CountdownViews
import app.svitlograf.widget.WidgetColor
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.look.LookState

/**
 * Look states for the Glance previews, built from [WidgetDataFakes] the way the widget builds
 * them, at the preview size of the look's size class. [Context] is the preview's own
 * (`androidx.glance.LocalContext`): strings and mask bitmaps need one, and nothing here asks a
 * system service.
 */
object LookStateFakes {
    /** [look] while the power is on, with a countdown to the next outage. */
    fun powerOn(ctx: Context, look: WidgetLook): LookState =
        create(ctx, WidgetDataFakes.configured, look)

    /** [look] while the power is off, with the outage's end to count down to. */
    fun powerOff(ctx: Context, look: WidgetLook): LookState =
        create(ctx, WidgetDataFakes.outageNow, look)

    /** [look] of an address without a schedule: the setup prompt, nothing to count down to. */
    fun notSet(ctx: Context, look: WidgetLook): LookState =
        create(ctx, WidgetDataFakes.notSet, look)

    /** The [state]'s chronometer in [color], as the look builds it; null: no countdown. */
    fun timerViews(ctx: Context, state: LookState, color: WidgetColor): RemoteViews? =
        CountdownViews.create(ctx, state.timer, color)

    private fun create(ctx: Context, data: WidgetData, look: WidgetLook): LookState {
        val size = WidgetSizeClass.entries.first { sizeClass -> look in sizeClass.looks }
        val looks = WidgetLooks().with(size, size.looks.indexOf(look))

        return requireNotNull(
            LookState.create(
                ctx,
                WidgetDataFakes.withLooks(data, looks),
                size.previewWidthDp,
                size.previewHeightDp,
            ),
        )
    }
}
