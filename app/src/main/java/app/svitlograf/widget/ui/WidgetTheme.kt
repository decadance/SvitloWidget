package app.svitlograf.widget.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.WidgetColors

/** Provides the widget's [colors] to its components through [LocalWidgetColors]. */
@Composable
fun WidgetTheme(colors: WidgetColors, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalWidgetColors provides colors, content = content)
}
