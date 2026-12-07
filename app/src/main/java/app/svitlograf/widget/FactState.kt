package app.svitlograf.widget

/** The actual power state from the address's SvitloBot channel, next to the status. */
class FactState(
    /** "· actual: on 2 h", "⚠ · actual: off 30 min" or "· actual: ?". */
    val text: String,
    /** Disagrees with the schedule: drawn in the error colour. */
    val mismatch: Boolean,
)
