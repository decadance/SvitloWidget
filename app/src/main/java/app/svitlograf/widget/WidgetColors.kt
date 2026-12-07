package app.svitlograf.widget

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProviders
import androidx.glance.unit.ColorProvider
import app.svitlograf.R
import app.svitlograf.model.Power
import androidx.glance.color.ColorProvider as DayNightColorProvider

/**
 * The widget's colour roles, keyed by their `R.color` resource. Backgrounds aren't tinted from
 * here: their `shape_*` drawables take the same `@color` roles, resolved by the launcher.
 */
class WidgetColors(private val palette: Map<Int, WidgetColor>) {
    companion object {
        /**
         * The runtime palette. On Android 12+ the Material You roles take [theme]'s providers,
         * which reach the launcher as colour resources, so a wallpaper or night mode change
         * recolours the widget without an update. The static roles, and every role below 12, are
         * day/night pairs of our own colours.
         */
        fun load(ctx: Context, theme: ColorProviders): WidgetColors {
            val day = ctx.withNightMode(Configuration.UI_MODE_NIGHT_NO)
            val night = ctx.withNightMode(Configuration.UI_MODE_NIGHT_YES)
            val dynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

            return WidgetColors(
                roles.associateWith { role ->
                    val themed = themeRoles[role]?.takeIf { dynamic }?.invoke(theme)
                    val provider = themed ?: DayNightColorProvider(
                        day = day.color(role),
                        night = night.color(role),
                    )

                    WidgetColor(provider, res = role)
                },
            )
        }

        private val roles = listOf(
            R.color.w_surface,
            R.color.w_on_surface,
            R.color.w_on_surface_variant,
            R.color.w_track,
            R.color.w_pill,
            R.color.w_on_pill,
            R.color.w_on_wallpaper,
            R.color.w_row,
            R.color.w_error,
            R.color.power_on,
            R.color.power_off,
            R.color.power_on_container,
            R.color.power_on_on_container,
            R.color.power_off_container,
            R.color.power_off_on_container,
        )

        /**
         * Glance theme roles in the system_* tones of ours (`values-v31`). The track's dark tone is
         * neutral2_700 instead of our 800: Glance has no exact twin, and its timeline mask can only
         * be tinted by a Glance role.
         */
        private val themeRoles = mapOf<Int, (ColorProviders) -> ColorProvider>(
            R.color.w_on_surface to { theme -> theme.onSurface },
            R.color.w_on_surface_variant to { theme -> theme.onSurfaceVariant },
            R.color.w_track to { theme -> theme.surfaceVariant },
            R.color.w_pill to { theme -> theme.secondaryContainer },
            R.color.w_on_pill to { theme -> theme.onSecondaryContainer },
        )

        private fun Context.withNightMode(nightMode: Int): Context {
            val configuration = Configuration(resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightMode
            }

            return createConfigurationContext(configuration)
        }

        private fun Context.color(@ColorRes role: Int) = Color(getColor(role))
    }

    val surface = palette.getValue(R.color.w_surface)
    val onSurface = palette.getValue(R.color.w_on_surface)
    val onSurfaceVariant = palette.getValue(R.color.w_on_surface_variant)
    val track = palette.getValue(R.color.w_track)
    val pill = palette.getValue(R.color.w_pill)
    val onPill = palette.getValue(R.color.w_on_pill)
    val onWallpaper = palette.getValue(R.color.w_on_wallpaper)
    val row = palette.getValue(R.color.w_row)
    val error = palette.getValue(R.color.w_error)
    val powerOn = palette.getValue(R.color.power_on)
    val powerOff = palette.getValue(R.color.power_off)

    /** The status badge's circle: [badgeShape]'s colour. */
    fun badgeContainer(power: Power): WidgetColor = palette.getValue(
        when (power) {
            Power.ON -> R.color.power_on_container
            Power.OFF -> R.color.power_off_container
            Power.UNKNOWN -> R.color.w_track
        },
    )

    /** The status badge's circle drawable, filled with [badgeContainer]'s `@color`. */
    @DrawableRes
    fun badgeShape(power: Power): Int = when (power) {
        Power.ON -> R.drawable.shape_badge_on
        Power.OFF -> R.drawable.shape_badge_off
        Power.UNKNOWN -> R.drawable.shape_badge_unknown
    }

    /** The bolt icon on the status badge. */
    fun badgeContent(power: Power): WidgetColor = palette.getValue(
        when (power) {
            Power.ON -> R.color.power_on_on_container
            Power.OFF -> R.color.power_off_on_container
            Power.UNKNOWN -> R.color.w_on_surface_variant
        },
    )

    /**
     * The bolt icon of a look in [style]; the icon is tinted at runtime, as the badge's is. Mirrors
     * upstream's `c_ic_*_{c,oc,inv,glance}` drawables.
     */
    fun bolt(power: Power, style: BoltStyle): WidgetColor = when (style) {
        BoltStyle.ACCENT -> palette.getValue(
            when (power) {
                Power.ON -> R.color.power_on
                Power.OFF -> R.color.power_off
                Power.UNKNOWN -> R.color.w_on_surface_variant
            },
        )
        BoltStyle.ON_CONTAINER -> badgeContent(power)
        BoltStyle.INVERSE -> surface
        BoltStyle.ON_WALLPAPER -> onWallpaper
    }

    /**
     * A tile's drawable (`c_tile_*`), filled with [badgeContainer]'s `@color`: the 1×1 time look's
     * background.
     */
    @DrawableRes
    fun tileShape(power: Power): Int = when (power) {
        Power.ON -> R.drawable.c_tile_on
        Power.OFF -> R.drawable.c_tile_off
        Power.UNKNOWN -> R.drawable.c_tile_unknown
    }

    /** A pill's drawable (`c_pill_*`), filled with [badgeContainer]'s `@color`. */
    @DrawableRes
    fun pillShape(power: Power): Int = when (power) {
        Power.ON -> R.drawable.c_pill_on
        Power.OFF -> R.drawable.c_pill_off
        Power.UNKNOWN -> R.drawable.c_pill_unknown
    }

    /** The small status dot's drawable (`c_dot_*`), filled with [dotColor]'s `@color`. */
    @DrawableRes
    fun dotShape(power: Power): Int = when (power) {
        Power.ON -> R.drawable.c_dot_on
        Power.OFF -> R.drawable.c_dot_off
        Power.UNKNOWN -> R.drawable.c_dot_unknown
    }

    fun dotColor(power: Power): WidgetColor = bolt(power, BoltStyle.ACCENT)

    /** The time in an upcoming outages row: an outage's stands out, a note's doesn't. */
    fun upcomingTime(outage: Boolean): WidgetColor = if (outage) onSurface else onSurfaceVariant

    /**
     * The actual state next to the status: the error colour when it disagrees with the schedule.
     */
    fun fact(mismatch: Boolean): WidgetColor = if (mismatch) error else onSurfaceVariant
}

/** Which colour a look gives its bolt icon. */
enum class BoltStyle {
    /** The state's own colour, on the widget surface. */
    ACCENT,

    /** The colour on the state's container: the badge's. */
    ON_CONTAINER,

    /** The surface colour, on the state's colour. */
    INVERSE,

    /** White, straight on the wallpaper. */
    ON_WALLPAPER,
}

/** The [WidgetColors] of the widget being composed; `WidgetTheme` provides it. */
val LocalWidgetColors = staticCompositionLocalOf<WidgetColors> { error("No WidgetColors") }
