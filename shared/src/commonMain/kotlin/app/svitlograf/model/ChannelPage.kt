package app.svitlograf.model

import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime

/** One read of a channel's public page. */
class ChannelPage(
    val name: String,
    val title: String,
    val events: List<Event>,
    /** Days from the latest "Розклад" post. */
    val schedule: List<DaySlots>,
) {
    class Post(val id: Int, val at: Instant, val text: String)

    /** One switch, Kyiv wall-clock time. */
    class Event(val on: Boolean, val at: LocalDateTime, val postId: Int)

    val lastEvent: Event? get() = events.maxByOrNull { it.postId }
}
