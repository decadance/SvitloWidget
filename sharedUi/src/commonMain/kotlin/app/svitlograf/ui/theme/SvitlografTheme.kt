package app.svitlograf.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember

@Composable
fun SvitlografTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val typography = remember { typography() }

    MaterialExpressiveTheme(colorScheme = colorScheme(dark), typography = typography) {
        CompositionLocalProvider(LocalPowerColors provides powerColors(dark), content = content)
    }
}

/** Material You on Android 12+, otherwise the static expressive schemes. */
@Composable
internal expect fun colorScheme(dark: Boolean): ColorScheme

@Composable
internal expect fun powerColors(dark: Boolean): PowerColors

/** Google Sans on Android where the system has it (Pixels), the platform font elsewhere. */
internal expect fun typography(): Typography
