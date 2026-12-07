package app.svitlograf.ui.component

import android.appwidget.AppWidgetManager
import android.content.res.Configuration
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.svitlograf.R
import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.preview.PlatformViewsContext
import app.svitlograf.ui.preview.WidgetDataFakes
import app.svitlograf.ui.theme.SvitlografTheme
import app.svitlograf.widget.WidgetClicks
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.ui.WidgetScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * The home-screen widget showing [data], at full width and a launcher cell's height; with a
 * [sizeClass], at that class's preview size and without taps, for the look previews. Its
 * RemoteViews are composed by Glance for the measured size and rebuilt when [data], the width or
 * the app language changes. Taps open the app or refresh, as on the home screen. Android Studio
 * previews (layoutlib) run no effects, so there the widget is composed right away, as Glance's own
 * previews do, and ignores taps.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@Composable
fun WidgetPreview(
    data: WidgetData,
    sizeClass: WidgetSizeClass? = null,
    modifier: Modifier = Modifier,
) {
    val inspection = LocalInspectionMode.current
    // The application context, as the home-screen widget is built from; previews have only theirs.
    val ctx = LocalContext.current.let { context ->
        if (inspection) context else context.applicationContext
    }
    val language = AppLanguage.ofTexts(LocalLocale.current.platformLocale.language)
    val glance = remember { GlanceRemoteViews() }
    val clicks = remember(data, inspection, sizeClass) {
        if (inspection || sizeClass != null) {
            null
        } else {
            WidgetClicks.create(ctx, data.place?.id, AppWidgetManager.INVALID_APPWIDGET_ID)
        }
    }
    val sizing = if (sizeClass == null) {
        Modifier
            .fillMaxWidth()
            .height(HEIGHT_DP.dp)
    } else {
        Modifier.requiredSize(sizeClass.previewWidthDp.dp, sizeClass.previewHeightDp.dp)
    }

    BoxWithConstraints(modifier.then(sizing)) {
        val size = if (sizeClass == null) {
            DpSize(maxWidth.value.toInt().dp, HEIGHT_DP.dp)
        } else {
            DpSize(sizeClass.previewWidthDp.dp, sizeClass.previewHeightDp.dp)
        }
        val views = if (inspection) {
            remember(data, size, language) {
                runBlocking {
                    glance.compose(ctx, size) { WidgetScreen(data, clicks) }.remoteViews
                }
            }
        } else {
            produceState<RemoteViews?>(initialValue = null, data, size, language) {
                // Composing (masks, text fitting) keeps the caller's dispatcher: off the main
                // thread, or a screen of previews would stall input.
                value = withContext(Dispatchers.Default) {
                    glance.compose(ctx, size) { WidgetScreen(data, clicks) }.remoteViews
                }
            }.value
        }

        WidgetPreviewContent(views, Modifier.fillMaxSize())
    }
}

/**
 * Hosts [views], inflating them again only when they change; until there are some, a rounded
 * placeholder of the same size.
 */
@Composable
private fun WidgetPreviewContent(views: RemoteViews?, modifier: Modifier = Modifier) {
    val inspection = LocalInspectionMode.current

    if (views == null) {
        Box(
            modifier.background(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(dimensionResource(R.dimen.widget_radius)),
            )
        )
    } else {
        AndroidView(
            factory = { FrameLayout(it) },
            update = { frame ->
                // The application context: an activity's AppCompat inflater would swap in views
                // RemoteViews cannot drive. Previews swap them in for any context of theirs.
                val inflationContext = if (inspection) {
                    PlatformViewsContext(frame.context)
                } else {
                    frame.context.applicationContext
                }

                // Skip a re-inflation when only unrelated state (e.g. download progress) changed.
                if (frame.tag !== views) {
                    frame.tag = views
                    frame.removeAllViews()
                    frame.addView(views.apply(inflationContext, frame))
                }
            },
            modifier = modifier,
        )
    }
}

/** Height of the preview; the widget is laid out as on a launcher cell this tall. */
private const val HEIGHT_DP = 260

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WidgetPreviewPowerOnPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetPreview(WidgetDataFakes.configured)
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WidgetPreviewOutageNowPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetPreview(WidgetDataFakes.outageNow)
        }
    }
}

@Preview(name = "Light")
@Composable
private fun WidgetPreviewEmergencyPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetPreview(WidgetDataFakes.emergency)
        }
    }
}

@Preview(name = "Light")
@Composable
private fun WidgetPreviewNotSetPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetPreview(WidgetDataFakes.notSet)
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WidgetPreviewSizedPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetPreview(WidgetDataFakes.configured, sizeClass = WidgetSizeClass.S22)
        }
    }
}
