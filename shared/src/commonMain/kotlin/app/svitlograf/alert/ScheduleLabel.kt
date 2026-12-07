package app.svitlograf.alert

import app.svitlograf.model.Place

/**
 * Names a followed schedule in an alert: "Group 2.1", or with several addresses "Home, Work ·
 * group 2.1". The platform formats it, in the app's language.
 */
data class ScheduleLabel(val group: String, val places: List<Place>, val manyPlaces: Boolean)
