package app.svitlograf.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalPowerColors = staticCompositionLocalOf { PowerColors.light }

/** Containers and their content colours for the power states the badge shows. */
@Immutable
class PowerColors(
    val onContainer: Color,
    val onOnContainer: Color,
    val offContainer: Color,
    val offOnContainer: Color,
    val unknownContainer: Color,
    val unknownOnContainer: Color,
) {
    companion object {
        val light = PowerColors(
            onContainer = Color(0xFFC4EED0),
            onOnContainer = Color(0xFF00391B),
            offContainer = Color(0xFFFFDAD6),
            offOnContainer = Color(0xFF410002),
            unknownContainer = Color(0xFFE2DCE7),
            unknownOnContainer = Color(0xFF49454F),
        )

        val dark = PowerColors(
            onContainer = Color(0xFF14502F),
            onOnContainer = Color(0xFFB8F3CA),
            offContainer = Color(0xFF7E1E19),
            offOnContainer = Color(0xFFFFDAD6),
            unknownContainer = Color(0xFF36343B),
            unknownOnContainer = Color(0xFFCAC4D0),
        )
    }
}
