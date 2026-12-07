package app.svitlograf.widget.look

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.model.WidgetLook
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.widget.WidgetColors
import app.svitlograf.widget.ui.WidgetTheme
import app.svitlograf.widget.ui.look.CompactLook
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The fakes the looks' Glance previews are built from make every look at its size class's preview
 * size, in every state and in both fixed palettes, and compose without a system service.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class LookPreviewTest {
    @Test fun everyLookComposesFromTheFakes() {
        val states = listOf(
            LookStateFakes::powerOn,
            LookStateFakes::powerOff,
            LookStateFakes::notSet,
        )
        val palettes = listOf(WidgetColorsFakes.light, WidgetColorsFakes.dark)
        val variants = states.flatMap { state -> palettes.map { colors -> state to colors } }
        val looks = WidgetSizeClass.entries.flatMap { size ->
            size.looks.filterNot { it.classic }.map { look -> size to look }
        }

        for ((size, look) in looks) {
            for ((state, colors) in variants) {
                assertNotNull("$look", inflate(look, size, state, colors))
            }
        }
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun inflate(
        look: WidgetLook,
        size: WidgetSizeClass,
        state: (Context, WidgetLook) -> LookState,
        colors: WidgetColors,
    ): View {
        val remoteViews = runBlocking {
            GlanceRemoteViews()
                .compose(ctx, DpSize(size.previewWidthDp.dp, size.previewHeightDp.dp)) {
                    WidgetTheme(colors) { CompactLook(state(ctx, look), clicks = null) }
                }
                .remoteViews
        }

        return remoteViews.apply(ctx, FrameLayout(ctx))
    }
}
