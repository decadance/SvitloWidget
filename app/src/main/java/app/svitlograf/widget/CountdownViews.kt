package app.svitlograf.widget

import android.content.Context
import android.os.Build
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import app.svitlograf.R
import app.svitlograf.widget.look.LookTimer

/**
 * The countdown Chronometer as RemoteViews for Glance's `AndroidRemoteViews`: Glance has no
 * chronometer, and this one ticks on the launcher without updates.
 */
object CountdownViews {
    /** [timer]'s countdown in [color]; null when [timer] has no switch time to count down to. */
    fun create(ctx: Context, timer: LookTimer, color: WidgetColor): RemoteViews? =
        create(ctx, timer.endElapsed, timer.textSizeSp, timer.style, color)

    /**
     * A countdown to [endElapsed] ([android.os.SystemClock.elapsedRealtime] at the switch) in
     * [style]'s layout at [textSizeSp]; null when there is no switch time to count down to.
     *
     * The colour resolves in the launcher, so a wallpaper or night mode change recolours it
     * without an update: [color]'s resource on Android 12+, the layout's own colour below it.
     * Previews have no launcher: [WidgetColor.fixed] is set there and replaces it.
     */
    fun create(
        ctx: Context,
        endElapsed: Long?,
        textSizeSp: Float,
        style: TimerStyle,
        color: WidgetColor,
    ): RemoteViews? {
        endElapsed ?: return null
        val views = RemoteViews(ctx.packageName, style.layout)

        views.setChronometer(R.id.countdown, endElapsed, null, true)
        views.setChronometerCountDown(R.id.countdown, true)
        views.setTextViewTextSize(R.id.countdown, TypedValue.COMPLEX_UNIT_SP, textSizeSp)

        if (color.fixed != null) {
            views.setTextColor(R.id.countdown, color.fixed.toArgb())
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setColorStateList(R.id.countdown, "setTextColor", color.res)
        }

        return views
    }
}
