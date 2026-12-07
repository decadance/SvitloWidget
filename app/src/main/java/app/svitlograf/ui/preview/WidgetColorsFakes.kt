package app.svitlograf.ui.preview

import androidx.annotation.ColorRes
import androidx.compose.ui.graphics.Color
import androidx.glance.unit.ColorProvider
import app.svitlograf.R
import app.svitlograf.widget.WidgetColor
import app.svitlograf.widget.WidgetColors

/**
 * Fixed widget palettes for the Glance previews: Android Studio renders them in the light theme
 * only, so every role is fixed, the `shape_*` drawables and the countdown included, and the dark
 * previews are dark throughout. Hex values from `values/colors.xml` and `values-night/colors.xml`.
 */
object WidgetColorsFakes {
    /** A dark wallpaper, behind the looks that have no background of their own. */
    val wallpaper = Color(0xFF3B4559)

    val light = WidgetColors(
        mapOf(
            R.color.w_surface to fixed(R.color.w_surface, 0xFFF3EDF7),
            R.color.w_on_surface to fixed(R.color.w_on_surface, 0xFF1D1B20),
            R.color.w_on_surface_variant to fixed(R.color.w_on_surface_variant, 0xFF49454F),
            R.color.w_track to fixed(R.color.w_track, 0xFFE2DCE7),
            R.color.w_pill to fixed(R.color.w_pill, 0xFFE8DEF8),
            R.color.w_on_pill to fixed(R.color.w_on_pill, 0xFF1D192B),
            R.color.w_on_wallpaper to fixed(R.color.w_on_wallpaper, 0xFFFFFFFF),
            R.color.w_row to fixed(R.color.w_row, 0xFFECE6F0),
            R.color.w_error to fixed(R.color.w_error, 0xFFBA1A1A),
            R.color.power_on to fixed(R.color.power_on, 0xFF2E9E5B),
            R.color.power_off to fixed(R.color.power_off, 0xFFE0473F),
            R.color.power_on_container to fixed(R.color.power_on_container, 0xFFC4EED0),
            R.color.power_on_on_container to fixed(R.color.power_on_on_container, 0xFF00391B),
            R.color.power_off_container to fixed(R.color.power_off_container, 0xFFFFDAD6),
            R.color.power_off_on_container to fixed(R.color.power_off_on_container, 0xFF410002),
        ),
    )

    val dark = WidgetColors(
        mapOf(
            R.color.w_surface to fixed(R.color.w_surface, 0xFF1D1B20),
            R.color.w_on_surface to fixed(R.color.w_on_surface, 0xFFE6E0E9),
            R.color.w_on_surface_variant to fixed(R.color.w_on_surface_variant, 0xFFCAC4D0),
            R.color.w_track to fixed(R.color.w_track, 0xFF36343B),
            R.color.w_pill to fixed(R.color.w_pill, 0xFF4A4458),
            R.color.w_on_pill to fixed(R.color.w_on_pill, 0xFFE8DEF8),
            R.color.w_on_wallpaper to fixed(R.color.w_on_wallpaper, 0xFFFFFFFF),
            R.color.w_row to fixed(R.color.w_row, 0xFF2B2930),
            R.color.w_error to fixed(R.color.w_error, 0xFFFFB4AB),
            R.color.power_on to fixed(R.color.power_on, 0xFF6FD99A),
            R.color.power_off to fixed(R.color.power_off, 0xFFFF8A80),
            R.color.power_on_container to fixed(R.color.power_on_container, 0xFF14502F),
            R.color.power_on_on_container to fixed(R.color.power_on_on_container, 0xFFB8F3CA),
            R.color.power_off_container to fixed(R.color.power_off_container, 0xFF7E1E19),
            R.color.power_off_on_container to fixed(R.color.power_off_on_container, 0xFFFFDAD6),
        ),
    )

    /** The same colour by day and by night, in place of the role's resource. */
    private fun fixed(@ColorRes role: Int, argb: Long): WidgetColor {
        val color = Color(argb)

        return WidgetColor(ColorProvider(color), res = role, fixed = color)
    }
}
