package app.svitlograf.storage

import app.svitlograf.model.WidgetLook
import app.svitlograf.model.WidgetSizeClass
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetStorageTest {
    @Test fun appLookDefaultsAndRoundTrips() {
        assertEquals(1, storage.appLook(WidgetSizeClass.S22))

        storage.setAppLook(WidgetSizeClass.S22, index = 2)

        assertEquals(2, storage.appLook(WidgetSizeClass.S22))
        assertEquals(2, settings.getInt("look_22", -1))
    }

    @Test fun anOutOfRangeAppLookIsClamped() {
        settings.putInt("look_12", 9)

        assertEquals(1, storage.appLook(WidgetSizeClass.S12))
    }

    @Test fun aWidgetsOwnLookBeatsTheAppsOne() {
        storage.setAppLook(WidgetSizeClass.S22, index = 0)
        storage.setWidgetLook(widgetId = 5, size = WidgetSizeClass.S22, index = 2)

        assertEquals(2, settings.getInt("ws_5_22", -1))
        assertEquals(WidgetLook.TWO_DAYS, storage.looks(5).look(WidgetSizeClass.S22))
        assertEquals(WidgetLook.DIAL, storage.looks().look(WidgetSizeClass.S22))
    }

    @Test fun settingNullGoesBackToTheApp() {
        storage.setWidgetLook(widgetId = 5, size = WidgetSizeClass.S22, index = 2)

        storage.setWidgetLook(widgetId = 5, size = WidgetSizeClass.S22, index = null)

        assertNull(storage.widgetLook(widgetId = 5, size = WidgetSizeClass.S22))
        assertFalse(settings.hasKey("ws_5_22"))
    }

    @Test fun theOldBigKeyIsReadForTheLargestSizeAndRemovedOnWrite() {
        settings.putInt("ws_5_big", 0)

        assertEquals(0, storage.widgetLook(widgetId = 5, size = WidgetSizeClass.S43))
        assertNull(storage.widgetLook(widgetId = 5, size = WidgetSizeClass.S42))

        storage.setWidgetLook(widgetId = 5, size = WidgetSizeClass.S43, index = 1)

        assertFalse(settings.hasKey("ws_5_big"))
        assertEquals(1, settings.getInt("ws_5_43", -1))
    }

    @Test fun anOutOfRangeWidgetLookIsClamped() {
        settings.putInt("ws_5_43", 8)

        assertEquals(1, storage.widgetLook(widgetId = 5, size = WidgetSizeClass.S43))
    }

    @Test fun aPresetSeedsOnlyOnce() {
        val first = storage.seedPreset(widgetId = 3, size = WidgetSizeClass.S22, index = 0)
        storage.setWidgetLook(widgetId = 3, size = WidgetSizeClass.S22, index = 2)
        val second = storage.seedPreset(widgetId = 3, size = WidgetSizeClass.S22, index = 0)

        assertTrue(first)
        assertFalse(second)
        assertEquals(2, storage.widgetLook(widgetId = 3, size = WidgetSizeClass.S22))
    }

    @Test fun seedingKeepsAChoiceMadeBeforeIt() {
        storage.setWidgetLook(widgetId = 3, size = WidgetSizeClass.S22, index = 2)

        storage.seedPreset(widgetId = 3, size = WidgetSizeClass.S22, index = 0)

        assertEquals(2, storage.widgetLook(widgetId = 3, size = WidgetSizeClass.S22))
        assertTrue(settings.hasKey("ws_3_seeded"))
    }

    @Test fun forgettingAWidgetKeepsOtherIds() {
        storage.setWidgetLook(widgetId = 1, size = WidgetSizeClass.S22, index = 2)
        storage.setWidgetLook(widgetId = 12, size = WidgetSizeClass.S22, index = 2)
        storage.markSeeded(widgetId = 1)
        settings.putInt("widget_1", 1)

        storage.forget(widgetId = 1)

        assertFalse(settings.hasKey("ws_1_22"))
        assertFalse(settings.hasKey("ws_1_seeded"))
        assertTrue(settings.hasKey("ws_12_22"))
        assertTrue(settings.hasKey("widget_1"))
    }

    @Test fun publishedPreviewsAreKeyedByProvider() {
        assertNull(storage.publishedPreview(""))

        storage.setPublishedPreview("", PublishedPreview("sig", atMs = 7L))
        storage.setPublishedPreview("_WidgetDial", PublishedPreview("other", atMs = 9L))

        assertEquals(PublishedPreview("sig", 7L), storage.publishedPreview(""))
        assertEquals("other", settings.getString("preview_sig_WidgetDial", ""))
        assertEquals(9L, settings.getLong("preview_at_WidgetDial", 0))
    }

    private val settings = MapSettings()
    private val storage = WidgetStorage(settings)
}
