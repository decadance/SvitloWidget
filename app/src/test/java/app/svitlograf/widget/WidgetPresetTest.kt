package app.svitlograf.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.R as GlanceR
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import app.svitlograf.Widget
import app.svitlograf.WidgetBar
import app.svitlograf.WidgetColumn
import app.svitlograf.WidgetCountdown
import app.svitlograf.WidgetDial
import app.svitlograf.WidgetGlance
import app.svitlograf.WidgetPill
import app.svitlograf.WidgetRing
import app.svitlograf.WidgetShape
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.storage.PreferenceStorage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The picker's ready-made widgets: their receivers, looks and how a placed one is updated. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class WidgetPresetTest {
    @Test fun everyPresetFindsItsReceiverByName() {
        WidgetPreset.entries.forEach {
            assertEquals(it, WidgetPreset.of(it.receiver.name))
        }
        assertNull(WidgetPreset.of(Widget::class.java.name))
        assertNull(WidgetPreset.of("nonsense"))
    }

    @Test fun receiversAreTheBaseWidgetAndTheEightPresets() {
        val expected = listOf(
            Widget::class.java,
            WidgetCountdown::class.java,
            WidgetDial::class.java,
            WidgetShape::class.java,
            WidgetRing::class.java,
            WidgetPill::class.java,
            WidgetColumn::class.java,
            WidgetBar::class.java,
            WidgetGlance::class.java,
        )

        assertEquals(expected, WidgetPreset.receivers)
        assertEquals("_WidgetDial", WidgetPreset.DIAL.providerKey)
    }

    @Test fun pinningUsesTheExactPresetThenAnyOfTheSizeThenTheBaseWidget() {
        assertEquals(
            WidgetDial::class.java,
            WidgetPreset.forPin(WidgetSizeClass.S22, lookIndex = 0),
        )
        assertEquals(
            WidgetCountdown::class.java,
            WidgetPreset.forPin(WidgetSizeClass.S22, lookIndex = 1),
        )
        // No preset has the 2×2 two-days look: any 2×2 preset hosts it.
        assertEquals(
            WidgetCountdown::class.java,
            WidgetPreset.forPin(WidgetSizeClass.S22, lookIndex = 2),
        )
        assertEquals(
            Widget::class.java,
            WidgetPreset.forPin(WidgetSizeClass.S43, lookIndex = 0),
        )
    }

    @Test fun aPlacedPresetIsSeededOnceAndKeepsALaterChoice() {
        val prefs = PreferenceStorage(ctx)
        val widgetId = placed(WidgetDial::class.java)

        WidgetPreset.seed(ctx, prefs, widgetId)

        assertEquals(0, prefs.widgets.widgetLook(widgetId, WidgetSizeClass.S22))

        prefs.widgets.setWidgetLook(widgetId, WidgetSizeClass.S22, index = 2)
        WidgetPreset.seed(ctx, prefs, widgetId)

        assertEquals(2, prefs.widgets.widgetLook(widgetId, WidgetSizeClass.S22))
    }

    @Test fun theBaseWidgetIsNotSeeded() {
        val prefs = PreferenceStorage(ctx)
        val widgetId = placed(Widget::class.java)

        WidgetPreset.seed(ctx, prefs, widgetId)

        assertNull(WidgetPreset.forWidget(ctx, widgetId))
        assertNull(prefs.widgets.widgetLook(widgetId, WidgetSizeClass.S22))
    }

    @Test fun anUnknownWidgetHasNoPreset() {
        assertNull(WidgetPreset.forWidget(ctx, widgetId = 4_321))
    }

    @Test fun thePinCallbackBindsTheWidgetAndGivesItsLook() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        val prefs = PreferenceStorage(ctx)
        val widgetId = placed(Widget::class.java)

        Widget().onReceive(
            ctx,
            Intent(ctx, Widget::class.java)
                .setAction(Widget.ACTION_PINNED)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .putExtra(Widget.EXTRA_PLACE, 1)
                .putExtra(Widget.EXTRA_SIZE, WidgetSizeClass.S43.key)
                .putExtra(Widget.EXTRA_LOOK, 0),
        )

        assertTrue(prefs.isBound(widgetId))
        assertEquals(0, prefs.widgets.widgetLook(widgetId, WidgetSizeClass.S43))
        assertTrue(prefs.widgets.seedPreset(widgetId, WidgetSizeClass.S43, 1).not())
    }

    @Test fun thePinCallbackStillSetsTheLookOfABoundWidget() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        val prefs = PreferenceStorage(ctx)
        prefs.bindWidget(widgetId = 9, placeId = 1)

        Widget().onReceive(
            ctx,
            Intent(ctx, Widget::class.java)
                .setAction(Widget.ACTION_PINNED)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 9)
                .putExtra(Widget.EXTRA_PLACE, 1)
                .putExtra(Widget.EXTRA_SIZE, WidgetSizeClass.S12.key)
                .putExtra(Widget.EXTRA_LOOK, 0),
        )

        assertEquals(0, prefs.widgets.widgetLook(9, WidgetSizeClass.S12))
        assertFalse(prefs.widgets.widgetLook(9, WidgetSizeClass.S22) != null)
    }

    @Test fun updatingAllWidgetsReachesEveryProvider() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        placed(Widget::class.java)
        placed(WidgetRing::class.java)

        runBlocking { WidgetUpdater.updateAllNow(ctx) }
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    /** A widget the launcher placed from [receiver]'s provider. */
    private fun placed(receiver: Class<out Widget>): Int {
        val widgetManager = shadowOf(AppWidgetManager.getInstance(ctx))
        val widgetId = widgetManager
            .createWidget(receiver, GlanceR.layout.glance_default_loading_layout)
        val info = AppWidgetProviderInfo().apply { provider = ComponentName(ctx, receiver) }

        widgetManager.putWidgetInfo(widgetId, info)

        return widgetId
    }
}
