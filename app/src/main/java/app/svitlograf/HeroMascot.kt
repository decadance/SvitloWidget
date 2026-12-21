package app.svitlograf

import java.time.LocalDateTime

/**
 * The mascot in the Зараз card. Ліхтарик and Іскра with their Гардероб are in the Play build only (src/play);
 * the GitHub build has no mascots and its [Mascots.create] returns null.
 */
interface HeroMascot {
    /** Debug builds: the card colour picked in the mascot debug panel. */
    val debugTone: Power?
    /** Debug builds: some override from the debug panel is on, so the card shows a DEBUG mark. */
    val debugOn: Boolean
    fun show(visible: Boolean, configured: Boolean, state: Power, now: LocalDateTime, since: LocalDateTime?, change: LocalDateTime?,
             offTodayMin: Int, deviation: Deviation)
    fun shareArt(): android.graphics.Bitmap?
    fun openDebug()
}
