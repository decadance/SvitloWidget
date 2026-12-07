package app.svitlograf.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.glance.action.Action
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import app.svitlograf.MainActivity
import app.svitlograf.Widget

/**
 * What tapping the widget does: [open] opens the app, [refresh] reloads the schedule. Glance turns
 * them into PendingIntents only when it renders, so previews, which can't create those, pass none.
 */
class WidgetClicks(val open: Action, val refresh: Action) {
    companion object {
        private const val OPEN_SCHEME = "svitlograf-widget"

        /**
         * A tap opens the app on [placeId] (null: on no particular address). [widgetId] becomes the
         * "open the app" intent's data, which keeps each widget's intent, and so its address,
         * distinct (in place of the per-view data Glance adds otherwise).
         */
        fun create(ctx: Context, placeId: Int?, widgetId: Int): WidgetClicks {
            val openIntent = Intent(ctx, MainActivity::class.java)
                .setData(Uri.fromParts(OPEN_SCHEME, widgetId.toString(), null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply { placeId?.let { putExtra(MainActivity.EXTRA_PLACE, it) } }
            val refreshIntent = Intent(ctx, Widget::class.java).setAction(Widget.ACTION_REFRESH)

            return WidgetClicks(
                open = actionStartActivity(openIntent),
                refresh = actionSendBroadcast(refreshIntent),
            )
        }
    }
}
