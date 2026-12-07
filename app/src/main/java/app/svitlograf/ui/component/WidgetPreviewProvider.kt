package app.svitlograf.ui.component

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import app.svitlograf.localization.AppLanguage
import app.svitlograf.localization.LanguageManager
import app.svitlograf.widget.WidgetData

/**
 * Lets the screens in [content] show the widget as the home screen draws it: provides
 * [LocalWidgetPreview], which turns a preview state into a [WidgetPreview] at its size class.
 */
@Composable
fun WidgetPreviewProvider(content: @Composable () -> Unit) {
    val ctx = LocalContext.current

    CompositionLocalProvider(
        LocalWidgetPreview provides { preview, modifier ->
            WidgetPreview(
                data = remember(preview) { WidgetData.of(preview, language(ctx, preview)) },
                sizeClass = preview.sizeClass,
                modifier = modifier,
            )
        },
        content = content,
    )
}

/**
 * The language of a preview's texts: its own, or for a preview built without one (the
 * configure screen's) the one picked in the app, which below Android 13 the application context
 * doesn't follow by itself.
 */
private fun language(ctx: Context, preview: WidgetPreviewState): AppLanguage =
    if (preview.language == AppLanguage.SYSTEM) LanguageManager.selected(ctx) else preview.language
