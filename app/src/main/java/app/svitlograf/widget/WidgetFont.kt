package app.svitlograf.widget

import android.graphics.Typeface
import android.os.Build

/**
 * The widget's fonts, as upstream draws them: Google Sans where the system has it (Pixels),
 * Roboto at the same weight elsewhere. The layouts name the same families; Glance texts follow
 * the launcher's font, which is Google Sans Text on Pixels.
 */
enum class WidgetFont(private val family: String) {
    /** Countdowns and big numbers. */
    DISPLAY("google-sans"),

    /** Smaller texts: labels, the timeline. */
    TEXT("google-sans-text");

    companion object {
        const val REGULAR = 400
        const val MEDIUM = 500
        const val SEMIBOLD = 600

        private const val ROBOTO = "sans-serif"
        private const val ROBOTO_MEDIUM = "sans-serif-medium"
    }

    /** The typeface at [weight] (100–900); below Android 9, which has no weights, Roboto's. */
    fun typeface(weight: Int): Typeface {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return Typeface.create(if (weight >= MEDIUM) ROBOTO_MEDIUM else ROBOTO, Typeface.NORMAL)
        }

        return Typeface.create(Typeface.create(family, Typeface.NORMAL), weight, false)
    }
}
