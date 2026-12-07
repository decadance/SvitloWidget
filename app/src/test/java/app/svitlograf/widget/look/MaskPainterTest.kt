package app.svitlograf.widget.look

import app.svitlograf.model.DaySlots
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The masks of bars, rings and progress arcs: which layers a drawing fills, and how big. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MaskPainterTest {
    @Test fun aBarFillsTheTrackLayersAndTheMarker() {
        val layers = painter.bar(WIDTH, HEIGHT, day, nowHour = 15f, vertical = false)

        assertNull(layers.track)
        assertNotNull(layers.on)
        assertNotNull(layers.off)
        assertNotNull(layers.marker)
        assertEquals(WIDTH, layers.on!!.width)
        assertEquals(HEIGHT, layers.on!!.height)
    }

    @Test fun aBarWithoutANowHasNoMarker() {
        val layers = painter.bar(WIDTH, HEIGHT, day, nowHour = null, vertical = false)

        assertNull(layers.marker)
        assertNotNull(layers.off)
    }

    @Test fun aBarWithoutADayIsJustTheTrack() {
        val layers = painter.bar(WIDTH, HEIGHT, day = null, nowHour = 15f, vertical = false)

        assertNotNull(layers.track)
        assertNull(layers.on)
        assertNull(layers.off)
        assertNull(layers.marker)
    }

    @Test fun aVerticalBarKeepsItsSize() {
        val layers = painter.bar(WIDTH_VERTICAL, 300, day, nowHour = 3f, vertical = true)

        assertEquals(WIDTH_VERTICAL, layers.off!!.width)
        assertEquals(300, layers.off!!.height)
    }

    @Test fun aDayWithoutOutagesHasNoOffLayer() {
        val empty = DaySlots(DATE, BooleanArray(DaySlots.SLOTS))

        val layers = painter.bar(WIDTH, HEIGHT, empty, nowHour = null, vertical = false)

        assertNull(layers.off)
        assertNotNull(layers.on)
    }

    @Test fun aRingIsSquareAndFilledLikeABar() {
        val layers = painter.ring(RING, day, nowHour = 15f)

        assertEquals(RING, layers.off!!.width)
        assertEquals(RING, layers.off!!.height)
        assertNotNull(layers.on)
        assertNotNull(layers.marker)
    }

    @Test fun aRingWithoutADayIsJustTheTrack() {
        val layers = painter.ring(RING, day = null, nowHour = null)

        assertNotNull(layers.track)
        assertNull(layers.on)
    }

    @Test fun progressDrawsTheTrackAndTheShareInOneColour() {
        val off = painter.progress(RING, share = 0.4f, off = true)
        val on = painter.progress(RING, share = 0.4f, off = false)

        assertNotNull(off.track)
        assertNotNull(off.off)
        assertNull(off.on)
        assertNotNull(on.on)
        assertNull(on.off)
    }

    @Test fun noProgressIsJustTheTrack() {
        val layers = painter.progress(RING, share = 0f, off = false)

        assertNotNull(layers.track)
        assertNull(layers.on)
        assertNull(layers.off)
    }

    private val painter = MaskPainter(density = 2f)
    private val day = DaySlots(DATE, BooleanArray(DaySlots.SLOTS) { it in 28..35 })

    private companion object {
        val DATE = LocalDate(2026, 11, 4)
        const val WIDTH = 400
        const val HEIGHT = 40
        const val WIDTH_VERTICAL = 30
        const val RING = 200
    }
}
