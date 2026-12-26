package app.svitlograf

import android.content.Context
import androidx.core.content.edit

internal data class Look(val glass: Boolean, val live: Boolean) {
    fun save(ctx: Context): Boolean {
        ctx.getSharedPreferences(Prefs.NAME, 0).edit {
            putBoolean(Glass.KEY, glass).putBoolean(LIVE, live)
        }
        return true
    }

    companion object {
        private const val LIVE = "live_background"
        const val MATERIAL_VEIL = 48
        fun load(ctx: Context): Look {
            val prefs = ctx.getSharedPreferences(Prefs.NAME, 0)
            val glass = Glass.enabled(ctx)
            return Look(glass, prefs.getBoolean(LIVE, glass))
        }
    }
}
