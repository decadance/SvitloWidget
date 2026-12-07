package app.svitlograf.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

@Composable
internal actual fun colorScheme(dark: Boolean): ColorScheme {
    val ctx = LocalContext.current

    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> expressiveLightColorScheme()
    }
}

/** The "unknown" pair follows the wallpaper palette on Android 12+, as the widget's colours do. */
@Composable
internal actual fun powerColors(dark: Boolean): PowerColors {
    val static = if (dark) PowerColors.dark else PowerColors.light
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return static

    return PowerColors(
        onContainer = static.onContainer,
        onOnContainer = static.onOnContainer,
        offContainer = static.offContainer,
        offOnContainer = static.offOnContainer,
        unknownContainer = colorResource(
            if (dark) android.R.color.system_neutral2_800 else android.R.color.system_neutral2_100,
        ),
        unknownOnContainer = colorResource(
            if (dark) android.R.color.system_neutral2_200 else android.R.color.system_neutral2_700,
        ),
    )
}

/**
 * Upstream's type scale: Google Sans for display, headline, title and label styles, Google Sans
 * Text for body styles, at Material 3's weights. Where the system lacks them (not a Pixel) the
 * device font names resolve to nothing and Compose falls back to Roboto at the same weights.
 */
internal actual fun typography(): Typography {
    val display = deviceFamily(GOOGLE_SANS)
    val text = deviceFamily(GOOGLE_SANS_TEXT)
    val base = Typography()

    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = display),
        displayMedium = base.displayMedium.copy(fontFamily = display),
        displaySmall = base.displaySmall.copy(fontFamily = display),
        headlineLarge = base.headlineLarge.copy(fontFamily = display),
        headlineMedium = base.headlineMedium.copy(fontFamily = display),
        headlineSmall = base.headlineSmall.copy(fontFamily = display),
        titleLarge = base.titleLarge.copy(fontFamily = display),
        titleMedium = base.titleMedium.copy(fontFamily = display),
        titleSmall = base.titleSmall.copy(fontFamily = display),
        bodyLarge = base.bodyLarge.copy(fontFamily = text),
        bodyMedium = base.bodyMedium.copy(fontFamily = text),
        bodySmall = base.bodySmall.copy(fontFamily = text),
        labelLarge = base.labelLarge.copy(fontFamily = display),
        labelMedium = base.labelMedium.copy(fontFamily = display),
        labelSmall = base.labelSmall.copy(fontFamily = display),
    )
}

private const val GOOGLE_SANS = "google-sans"
private const val GOOGLE_SANS_TEXT = "google-sans-text"

/** The weights Material 3 draws with. */
private val WEIGHTS = listOf(
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.SemiBold,
    FontWeight.Bold,
)

/** The system font family [name] at [WEIGHTS]. */
private fun deviceFamily(name: String) = FontFamily(
    WEIGHTS.map { weight -> Font(DeviceFontFamilyName(name), weight = weight) },
)
