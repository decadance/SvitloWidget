package app.svitlograf.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WidgetSizeClassTest {
    @Test fun widthsBelowTheThresholdsStayNarrow() {
        assertEquals(WidgetSizeClass.S11, WidgetSizeClass.of(widthDp = 149, heightDp = 149))
        assertEquals(WidgetSizeClass.S21, WidgetSizeClass.of(widthDp = 150, heightDp = 149))
        assertEquals(WidgetSizeClass.S21, WidgetSizeClass.of(widthDp = 279, heightDp = 149))
        assertEquals(WidgetSizeClass.S41, WidgetSizeClass.of(widthDp = 280, heightDp = 149))
    }

    @Test fun heightsBelowTheThresholdsStayShort() {
        assertEquals(WidgetSizeClass.S12, WidgetSizeClass.of(widthDp = 100, heightDp = 150))
        assertEquals(WidgetSizeClass.S12, WidgetSizeClass.of(widthDp = 100, heightDp = 269))
        assertEquals(WidgetSizeClass.S12, WidgetSizeClass.of(widthDp = 100, heightDp = 270))
        assertEquals(WidgetSizeClass.S42, WidgetSizeClass.of(widthDp = 330, heightDp = 269))
        assertEquals(WidgetSizeClass.S43, WidgetSizeClass.of(widthDp = 330, heightDp = 270))
    }

    @Test fun everyClassIsReachable() {
        val reached = listOf(
            WidgetSizeClass.of(100, 100),
            WidgetSizeClass.of(210, 100),
            WidgetSizeClass.of(100, 210),
            WidgetSizeClass.of(210, 210),
            WidgetSizeClass.of(330, 100),
            WidgetSizeClass.of(330, 210),
            WidgetSizeClass.of(330, 320),
        )

        assertEquals(WidgetSizeClass.entries, reached)
    }

    @Test fun previewSizesFallInTheirOwnClass() {
        WidgetSizeClass.entries.forEach {
            assertEquals(it, WidgetSizeClass.of(it.previewWidthDp, it.previewHeightDp))
        }
    }

    @Test fun defaultsAreUpstreams() {
        val defaults = WidgetSizeClass.entries.map { it.defaultIndex }

        assertEquals(listOf(0, 0, 1, 1, 2, 2, 1), defaults)
    }

    @Test fun clampKeepsTheIndexInsideTheLooks() {
        assertEquals(0, WidgetSizeClass.S11.clamp(-3))
        assertEquals(2, WidgetSizeClass.S11.clamp(9))
        assertEquals(1, WidgetSizeClass.S43.clamp(5))
    }

    @Test fun keysAreFound() {
        assertEquals(WidgetSizeClass.S43, WidgetSizeClass.fromKey("43"))
        assertNull(WidgetSizeClass.fromKey("44"))
    }

    @Test fun onlyTheClassicChoicesAreClassic() {
        val classic = WidgetLook.entries.filter { it.classic }

        assertEquals(
            listOf(WidgetLook.CLASSIC, WidgetLook.BIG_COUNTDOWN, WidgetLook.COUNTDOWN_PILL),
            classic,
        )
    }

    @Test fun looksUseTheDefaultUntilChosen() {
        val looks = WidgetLooks()

        assertEquals(WidgetLook.COLUMN, looks.look(WidgetSizeClass.S12))

        val chosen = looks.with(WidgetSizeClass.S12, index = 0)

        assertEquals(WidgetLook.DAY, chosen.look(WidgetSizeClass.S12))
        assertEquals(WidgetLook.COLUMN, looks.look(WidgetSizeClass.S12))
    }

    @Test fun looksClampAStoredIndex() {
        val looks = WidgetLooks().with(WidgetSizeClass.S12, index = 7)

        assertEquals(1, looks.index(WidgetSizeClass.S12))
    }
}
