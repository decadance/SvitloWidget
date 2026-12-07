package app.svitlograf.model

import kotlin.test.Test
import kotlin.test.assertEquals

class WidgetLooksTest {
    @Test fun aLookOfTheSizeWinsOverTheApps() {
        val looks = WidgetLooks().with(WidgetSizeClass.S22, 0)

        val own = looks.override(WidgetSizeClass.S22, WidgetLook.TWO_DAYS)

        assertEquals(WidgetLook.TWO_DAYS, own.look(WidgetSizeClass.S22))
    }

    @Test fun aForeignOrMissingLookKeepsTheApps() {
        val looks = WidgetLooks().with(WidgetSizeClass.S22, 0)

        val none = looks.override(WidgetSizeClass.S22, null)
        val foreign = looks.override(WidgetSizeClass.S22, WidgetLook.DAY)

        assertEquals(WidgetLook.DIAL, none.look(WidgetSizeClass.S22))
        assertEquals(WidgetLook.DIAL, foreign.look(WidgetSizeClass.S22))
    }

    @Test fun otherSizesAreUntouched() {
        val own = WidgetLooks().override(WidgetSizeClass.S22, WidgetLook.TWO_DAYS)

        assertEquals(
            WidgetSizeClass.S11.looks[WidgetSizeClass.S11.defaultIndex],
            own.look(WidgetSizeClass.S11),
        )
    }
}
