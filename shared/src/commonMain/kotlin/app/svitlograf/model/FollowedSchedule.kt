package app.svitlograf.model

/** Places that share one region and group: they get one set of notifications and reminders. */
class FollowedSchedule(
    val key: String,
    val region: String,
    val group: String,
    val places: List<Place>,
) {
    companion object {
        /**
         * Groups configured places by schedule, keeping only those that want a given kind of alert.
         */
        fun from(
            places: List<Place>,
            filter: (Place) -> Boolean = { true },
        ): List<FollowedSchedule> =
            places
                .filter { it.configured && filter(it) }
                .groupBy { it.scheduleKey!! }
                .map { (key, sharing) ->
                    FollowedSchedule(
                        key,
                        sharing.first().region!!,
                        sharing.first().group!!,
                        sharing,
                    )
                }
    }

    /** The smallest place id; notification ids and reminder alarms are keyed by it. */
    val firstPlaceId: Int get() = places.minOf { it.id }
}
