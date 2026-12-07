package app.svitlograf.model

/** A region's outage group. */
data class GroupMatch(val region: String, val group: String) {
    companion object {
        /**
         * The groups whose published schedule equals [schedule] on every day both know (at least
         * one), in region and group order.
         */
        fun find(feed: Feed, schedule: List<DaySlots>): List<GroupMatch> {
            if (schedule.isEmpty()) return emptyList()

            val wanted = schedule.associate { day -> day.date to day.signature }

            return feed.regions.flatMap { region ->
                region.sortedGroups.mapNotNull { group ->
                    val common = region.days(group).filter { day -> day.date in wanted }
                    val same = common.isNotEmpty() && common.all { day ->
                        wanted[day.date] == day.signature
                    }

                    if (same) GroupMatch(region.id, group) else null
                }
            }
        }

        /** The channel's group: the place's own if it is among [matches], else the only match. */
        fun pick(matches: List<GroupMatch>, place: Place?): GroupMatch? {
            val own = matches.firstOrNull { match ->
                place != null && match.region == place.region && match.group == place.group
            }

            return own ?: matches.singleOrNull()
        }
    }
}
