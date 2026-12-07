package app.svitlograf.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChannelLinkTest {
    @Test fun nameFromLinks() {
        listOf(
            "https://t.me/svitlobot_DesantniyBylv",
            "t.me/s/svitlobot_DesantniyBylv",
            "https://t.me/svitlobot_DesantniyBylv/116",
            "@svitlobot_DesantniyBylv",
            "svitlobot_DesantniyBylv",
            " http://telegram.me/svitlobot_DesantniyBylv?single ",
        ).forEach { input ->
            assertEquals("svitlobot_DesantniyBylv", ChannelLink.name(input), input)
        }
    }

    @Test fun otherLinksAreNotChannels() {
        assertNull(ChannelLink.name("https://svitlobot.in.ua/map"))
        assertNull(ChannelLink.name("t.me/"))
    }

    @Test fun findsTheLinkInSharedText() {
        val text = "Глянь канал https://t.me/svitlobot_x1 біля нас"

        assertEquals("svitlobot_x1", ChannelLink.find(text))
    }

    @Test fun shortFormIsWhatTheFieldShows() {
        assertEquals("t.me/x_name", ChannelLink.short("x_name"))
    }
}
