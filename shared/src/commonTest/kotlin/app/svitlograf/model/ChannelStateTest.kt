package app.svitlograf.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDateTime

class ChannelStateTest {
    @Test fun roundTrip() {
        val state = ChannelState(
            name = "svitlobot_x",
            title = "Title",
            checkedAt = 123L,
            on = false,
            since = LocalDateTime(2026, 12, 5, 9, 30),
            region = "kyiv",
            group = "2.1",
            candidates = listOf(GroupMatch("kyiv", "2.1"), GroupMatch("kyiv", "2.2")),
            error = null,
        )

        assertEquals(state, ChannelState.fromJson(state.toJson()))
    }

    @Test fun readsStateWrittenByUpstream() {
        val state = ChannelState.fromJson(UPSTREAM_JSON)

        assertEquals("svitlobot_x", state?.name)
        assertEquals(false, state?.on)
        assertEquals(LocalDateTime(2026, 12, 5, 9, 30), state?.since)
        assertEquals(GroupMatch("kyiv", "2.1"), state?.match)
        assertEquals(
            listOf(GroupMatch("kyiv", "2.1"), GroupMatch("kyiv", "2.2")),
            state?.candidates,
        )
        assertNull(state?.error)
    }

    @Test fun writesTheKeysUpstreamReads() {
        val json = ChannelState.fromJson(UPSTREAM_JSON)?.toJson()

        assertEquals(ChannelState.fromJson(UPSTREAM_JSON), ChannelState.fromJson(json))
        assertTrue(json.orEmpty().contains(""""since":"2026-12-05T09:30""""))
        assertTrue(json.orEmpty().contains(""""candidates":"kyiv|2.1,kyiv|2.2""""))
        assertTrue(json.orEmpty().contains(""""error":null"""))
    }

    @Test fun unreadableStateIsNull() {
        assertNull(ChannelState.fromJson(null))
        assertNull(ChannelState.fromJson("x"))
        assertNull(ChannelState.fromJson("{}"))
    }

    @Test fun onlyAFreshPowerPostIsCurrent() {
        val state = ChannelState.fromJson(UPSTREAM_JSON)!!.copy(checkedAt = NOW)

        assertTrue(state.isCurrent(NOW + 1_000L))
        assertFalse(state.isCurrent(NOW + 2 * 60 * 60_000L))
        assertFalse(state.copy(on = null).isCurrent(NOW))
    }

    private companion object {
        const val NOW = 1_000_000L
        const val UPSTREAM_JSON =
            """{"name":"svitlobot_x","title":"Title","checkedAt":123,"on":false,""" +
                """"since":"2026-12-05T09:30","region":"kyiv","group":"2.1",""" +
                """"candidates":"kyiv|2.1,kyiv|2.2","error":null}"""
    }
}
