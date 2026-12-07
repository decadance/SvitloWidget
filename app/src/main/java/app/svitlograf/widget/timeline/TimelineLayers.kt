package app.svitlograf.widget.timeline

import android.graphics.Bitmap

/**
 * The timeline is drawn as alpha-only masks, one per colour role. The widget layout tints each
 * mask from theme resources, so the launcher resolves light/dark/dynamic colours itself and the
 * bitmap never has to be re-rendered when the system theme flips. Empty layers stay null to cut
 * RemoteViews IPC memory.
 */
class TimelineLayers(
    val track: Bitmap?,
    val on: Bitmap?,
    val off: Bitmap?,
    val text: Bitmap?,
    val marker: Bitmap?,
)
