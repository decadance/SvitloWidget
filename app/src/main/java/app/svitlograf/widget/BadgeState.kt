package app.svitlograf.widget

import androidx.annotation.DrawableRes
import app.svitlograf.model.Power

/** The status badge in the header: a bolt on a circle in the power's colours. */
class BadgeState(
    /** Picks the colours; [Power.UNKNOWN] when the address isn't configured. */
    val power: Power,
    /** The bolt, crossed out while the power is off. */
    @param:DrawableRes val icon: Int,
)
