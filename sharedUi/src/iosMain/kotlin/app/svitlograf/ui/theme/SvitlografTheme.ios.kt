package app.svitlograf.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlinx.cinterop.DoubleVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.UIKit.UIColor
import platform.UIKit.UITraitCollection
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.colorNamed
import platform.UIKit.labelColor
import platform.UIKit.resolvedColorWithTraitCollection
import platform.UIKit.secondaryLabelColor
import platform.UIKit.secondarySystemGroupedBackgroundColor
import platform.UIKit.systemBlueColor
import platform.UIKit.systemGroupedBackgroundColor
import platform.UIKit.systemRedColor
import platform.UIKit.tertiarySystemFillColor
import platform.UIKit.tertiarySystemGroupedBackgroundColor

@Composable
internal actual fun colorScheme(dark: Boolean): ColorScheme {
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    val accent = (UIColor.colorNamed("AccentColor") ?: UIColor.systemBlueColor).resolved(dark)
    val onAccent = if (accent.luminance() > ACCENT_LUMINANCE_LIMIT) Color.Black else Color.White
    val card = UIColor.secondarySystemGroupedBackgroundColor.resolved(dark)
    val label = UIColor.labelColor.resolved(dark)

    return scheme.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = UIColor.tertiarySystemFillColor.resolved(dark),
        onPrimaryContainer = label,
        tertiary = accent,
        onTertiary = onAccent,
        tertiaryContainer = card,
        onTertiaryContainer = label,
        background = UIColor.systemGroupedBackgroundColor.resolved(dark),
        surface = UIColor.systemGroupedBackgroundColor.resolved(dark),
        surfaceContainer = card,
        surfaceContainerHigh = UIColor.tertiarySystemGroupedBackgroundColor.resolved(dark),
        onSurface = label,
        onSurfaceVariant = UIColor.secondaryLabelColor.resolved(dark),
        error = UIColor.systemRedColor.resolved(dark),
    )
}

@Composable
internal actual fun powerColors(dark: Boolean): PowerColors =
    if (dark) PowerColors.dark else PowerColors.light

internal actual fun typography(): Typography = Typography()

/** A light accent needs dark text on it, a dark one light text. */
private const val ACCENT_LUMINANCE_LIMIT = 0.5f

/** The colour as it looks in the light or dark interface style. */
private fun UIColor.resolved(dark: Boolean): Color {
    val style = if (dark) {
        UIUserInterfaceStyle.UIUserInterfaceStyleDark
    } else {
        UIUserInterfaceStyle.UIUserInterfaceStyleLight
    }
    val traits = UITraitCollection.traitCollectionWithUserInterfaceStyle(style)
    val resolved = resolvedColorWithTraitCollection(traits)

    return memScoped {
        val red = alloc<DoubleVar>()
        val green = alloc<DoubleVar>()
        val blue = alloc<DoubleVar>()
        val alpha = alloc<DoubleVar>()

        resolved.getRed(red.ptr, green.ptr, blue.ptr, alpha.ptr)

        Color(
            red = red.value.toFloat(),
            green = green.value.toFloat(),
            blue = blue.value.toFloat(),
            alpha = alpha.value.toFloat(),
        )
    }
}
