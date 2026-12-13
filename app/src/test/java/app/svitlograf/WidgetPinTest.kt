package app.svitlograf

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/** "Add to home screen" on the Widgets screen must pin a provider whose default size is the chosen size (4×2 came out 4×3). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetPinTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun cells(cls: Class<out Widget>): Pair<Int, Int> {
        val info = ctx.packageManager.getReceiverInfo(ComponentName(ctx, cls), PackageManager.GET_META_DATA)
        val xml = ctx.resources.getXml(info.metaData.getInt("android.appwidget.provider"))
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType == XmlPullParser.START_TAG && xml.name == "appwidget-provider") {
                return xml.getAttributeIntValue(NS, "targetCellWidth", -1) to xml.getAttributeIntValue(NS, "targetCellHeight", -1)
            }
        }
        error("no appwidget-provider in ${cls.simpleName}")
    }

    private fun expected(b: Compact.Bucket) = when (b) {
        Compact.Bucket.S11 -> 1 to 1
        Compact.Bucket.S21 -> 2 to 1
        Compact.Bucket.S12 -> 1 to 2
        Compact.Bucket.S22 -> 2 to 2
        Compact.Bucket.S41 -> 4 to 1
        Compact.Bucket.S42 -> 4 to 2
        Compact.Bucket.S43 -> 4 to 3
    }

    @Test fun everySizeAndLookPinsAtThatSize() {
        for (b in Compact.Bucket.values()) for (look in 0 until b.count) {
            val cls = Widget.pinTarget(b, look)
            assertEquals("${b.label} look $look → ${cls.simpleName}", expected(b), cells(cls))
        }
    }

    @Test fun fourByTwoClassicPinsWideWidget() {
        assertEquals(WidgetWide::class.java, Widget.pinTarget(Compact.Bucket.S42, 2))
        assertEquals(WidgetWide::class.java, Widget.pinTarget(Compact.Bucket.S42, 0))
        assertEquals(Widget::class.java, Widget.pinTarget(Compact.Bucket.S43, 1))
    }

    @Test fun everyProviderIsInManifest() {
        for (cls in Widget.providers) assertTrue(cls.simpleName, cells(cls).first > 0)
    }

    private companion object { const val NS = "http://schemas.android.com/apk/res/android" }
}
