package app.svitlograf.shortcut

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.core.graphics.createBitmap
import app.svitlograf.R
import app.svitlograf.model.Power

/** The adaptive icons of the app's shortcuts: a glyph in the middle of a coloured square. */
object ShortcutIcons {
    /** The shortcut's picture. */
    enum class Glyph(@DrawableRes val drawable: Int) {
        BOLT(R.drawable.ic_notification),
        REFRESH(R.drawable.ic_refresh),
        MAP(R.drawable.ic_map),
    }

    /** The icon's background and glyph colours. */
    data class Palette(val background: Int, val foreground: Int)

    /**
     * Material You colours, like themed launcher icons; the app's own colours before Android 12.
     */
    fun palette(ctx: Context): Palette {
        val night = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES

        return when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ->
                Palette(ctx.getColor(R.color.icon_bg), ctx.getColor(R.color.brand))
            night -> Palette(
                ctx.getColor(android.R.color.system_neutral1_800),
                ctx.getColor(android.R.color.system_accent1_100),
            )
            else -> Palette(
                ctx.getColor(android.R.color.system_accent1_100),
                ctx.getColor(android.R.color.system_accent1_700),
            )
        }
    }

    /**
     * The icon of [glyph] on the 108 dp adaptive canvas; its 72 dp safe zone keeps the glyph
     * uncropped. An address's bolt shows its [power] in the widget badge's colours; the other
     * glyphs stay in the palette.
     */
    fun icon(ctx: Context, glyph: Glyph, power: Power?, palette: Palette): Icon {
        val density = ctx.resources.displayMetrics.density
        val size = (CANVAS_DP * density).toInt()
        val inset = (GLYPH_INSET_DP * density).toInt()

        val bitmap = createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(palette.background)

        val drawable = checkNotNull(ctx.getDrawable(glyph.drawable)).mutate()
        drawable.setTint(
            when (power) {
                Power.ON -> ctx.getColor(R.color.power_on)
                Power.OFF -> ctx.getColor(R.color.power_off)
                else -> palette.foreground
            },
        )
        drawable.setBounds(inset, inset, size - inset, size - inset)
        drawable.draw(canvas)

        return Icon.createWithAdaptiveBitmap(bitmap)
    }

    private const val CANVAS_DP = 108
    private const val GLYPH_INSET_DP = 32
}
