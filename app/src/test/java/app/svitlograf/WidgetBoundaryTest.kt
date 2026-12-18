package app.svitlograf

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WidgetBoundaryTest {
    @Test fun redrawsAtSwitchEvenAfterLateRefresh() {
        val date = LocalDate.of(2026, 12, 19)
        val day = DaySlots(date, BooleanArray(SLOTS) { it in 28..32 })
        val before = V2.nowHours(date.atTime(13, 59, 45))
        val after = V2.nowHours(date.atTime(14, 0))
        fun dial(h: Float) = V2Widgets.dial(240, 1f, day, h, true, false)
        val first = dial(before)
        val second = dial(after)
        assertFalse(first[1]!!.sameAs(second[1]!!))
        assertSame(second, dial(after))
        fun bar(h: Float) = Masks.bar(320, 40, 1f, day, h, false)
        assertNotSame(bar(before), bar(after))
        assertNotSame(Masks.ring(240, 1f, day, before), Masks.ring(240, 1f, day, after))
    }
}
