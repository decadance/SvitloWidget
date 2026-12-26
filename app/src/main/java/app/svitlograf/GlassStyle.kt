package app.svitlograf

import android.content.Context
import android.graphics.Color
import kotlin.math.roundToInt

internal enum class GlassSetting(val token: String, val label: Int, val initial: Int, val limit: Int = 100) {
    CLEAR("clear", R.string.glass_clear, 32),
    COLOR("color", R.string.glass_color, 72),
    VEIL("veil", R.string.glass_veil, 22),
    WIDTH("dp10", R.string.glass_width, 5, 20),
    LINE("line", R.string.glass_line, 32),
    SHINE("shine", R.string.glass_shine, 22),
    BAR("bar", R.string.glass_bar_clear, 34),
    BLUR("blur", R.string.glass_blur, 4, 16),
    BEND("bend", R.string.glass_bend, 45)
}

internal data class GlassStyle(private val values: Map<GlassSetting, Int> = GlassSetting.entries.associateWith { it.initial }) {
    operator fun get(key: GlassSetting) = values.getValue(key)
    fun sameLens(other: GlassStyle) = shine == other.shine &&
        this[GlassSetting.BLUR] == other[GlassSetting.BLUR] && this[GlassSetting.BEND] == other[GlassSetting.BEND]
    fun change(key: GlassSetting, value: Int) = copy(values = values + (key to value.coerceIn(0, key.limit)))
    val alpha get() = ((100 - this[GlassSetting.CLEAR]) * 255 + 50) / 100
    val tint get() = this[GlassSetting.COLOR] / 100f
    val shine get() = this[GlassSetting.SHINE] / 100f
    val width get() = this[GlassSetting.WIDTH] / 10f
    val line get() = Color.argb((this[GlassSetting.LINE] * 255 + 50) / 100, 255, 255, 255)
    fun pixels(dp: Float) = if (width == 0f) 0 else (width * dp).roundToInt().coerceAtLeast(1)
    fun encode() = GlassSetting.entries.joinToString(" ", prefix = "SG1 ") { "${it.token}=${this[it]}" }

    fun save(context: Context) {
        if (BuildConfig.DEBUG) context.getSharedPreferences(Prefs.NAME, 0).edit().putString(KEY, encode()).apply()
    }

    companion object {
        private const val KEY = "debug_glass_sg1"
        fun load(context: Context): GlassStyle {
            if (!BuildConfig.DEBUG) return GlassStyle()
            return decode(context.getSharedPreferences(Prefs.NAME, 0).getString(KEY, null)) ?: GlassStyle()
        }

        fun decode(code: String?): GlassStyle? {
            if (code == null || code.length > 512) return null
            val parts = code.trim().split(Regex("\\s+"))
            if (parts.size != GlassSetting.entries.size + 1 || parts.first() != "SG1") return null
            val parsed = mutableMapOf<GlassSetting, Int>()
            for (part in parts.drop(1)) {
                val key = GlassSetting.entries.firstOrNull { it.token == part.substringBefore('=') } ?: return null
                val value = part.substringAfter('=').toIntOrNull() ?: return null
                if (value !in 0..key.limit || parsed.put(key, value) != null) return null
            }
            return GlassStyle(parsed)
        }
    }
}
