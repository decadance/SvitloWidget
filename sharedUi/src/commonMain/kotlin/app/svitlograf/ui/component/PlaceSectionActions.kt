package app.svitlograf.ui.component

/** Saves one field of the selected place each; every member is a no-op by default. */
interface PlaceSectionActions {
    /**
     * Takes the place id so a save on focus loss after the selection moved still hits the right
     * place.
     */
    fun rename(placeId: Int, text: String) {}
    fun setRegion(regionId: String) {}
    fun setGroup(group: String?) {}
    fun setNotifyChanges(enabled: Boolean) {}
    fun setNotifyBefore(enabled: Boolean) {}

    /** Attaches the channel in [text] (Done on the link field). */
    fun attachChannel(text: String) {}

    /** "Check": the channel in [text], or the place's own. */
    fun checkChannel(text: String) {}
    fun pickChannelOnMap() {}
    fun removeChannel() {}
}
