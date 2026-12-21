package app.svitlograf

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.os.Build
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.concurrent.thread

/** Long-press shortcuts on the app icon: each address with its current state, refresh, SvitloBot map. Material You icons. */
object Shortcuts {
    const val ACTION_REFRESH = "app.svitlograf.action.REFRESH"
    const val ACTION_MAP = "app.svitlograf.action.MAP"
    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    fun update(context: Context, now: LocalDateTime = LocalDateTime.now(KYIV)) {
        // ShortcutManager calls are @WorkerThread and touch disk; keep them off the main thread.
        val ctx = context.localized()
        thread { runCatching { publish(ctx, now) } }
    }

    private class Entry(val id: String, val short: String, val long: String, val intent: Intent, val power: Power? = null)

    private fun entries(ctx: Context, now: LocalDateTime, slots: Int): List<Entry> {
        val prefs = Prefs(ctx)
        val feed = Store.load(ctx)
        val places = prefs.places.filter { it.configured }.take((slots - 2).coerceAtLeast(1))
        val list = places.map { p ->
            val region = feed?.region(p.region)
            val snap = prefs.displaySnapshot(region, p.group, now)
            val warning = snap.warning
            val name = p.displayName(ctx)
            val actual = Facts.of(ctx, p, snap.power, region != null)
            val until = snap.nextChange?.format(hm)
            val state = when {
                warning != null -> ctx.getString(warning.short)
                actual.outage != null -> Facts.short(ctx, actual)
                actual.deviation == Deviation.ON_UNPLANNED -> ctx.getString(R.string.dev_live_on)
                actual.deviation == Deviation.OFF_UNPLANNED -> ctx.getString(R.string.dev_live_off)
                snap.power == Power.ON && until != null -> ctx.getString(R.string.sc_on_until, until)
                snap.power == Power.OFF && until != null -> ctx.getString(R.string.sc_off_until, until)
                snap.power == Power.ON -> ctx.getString(R.string.power_on)
                snap.power == Power.OFF -> ctx.getString(R.string.power_off)
                else -> ctx.getString(R.string.power_unknown)
            }
            Entry(
                "place_${p.id}", name, "$name · $state",
                Intent(ctx, HomeActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(MainActivity.EXTRA_PLACE, p.id),
                actual.power,
            )
        }
        return list + listOf(
            Entry("refresh", ctx.getString(R.string.refresh), ctx.getString(R.string.sc_refresh_long),
                Intent(ctx, MainActivity::class.java).setAction(ACTION_REFRESH)),
            Entry("map", ctx.getString(R.string.sc_map), ctx.getString(R.string.sb_map_title),
                Intent(ctx, MainActivity::class.java).setAction(ACTION_MAP)),
        )
    }

    private fun publish(ctx: Context, now: LocalDateTime) {
        val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return
        val list = entries(ctx, now, sm.maxShortcutCountPerActivity.coerceAtMost(4))
        // Background calls are rate-limited: only touch the shortcuts when something visible changed.
        val pal = palette(ctx)
        val sig = list.joinToString("|") { "${it.id}:${it.long}:${it.power}" } + "|${pal.bg}:${pal.fg}"
        val prefs = Prefs(ctx)
        if (sig == prefs.shortcutsSig) return
        val infos = list.mapIndexed { rank, e ->
            ShortcutInfo.Builder(ctx, e.id)
                .setShortLabel(e.short)
                .setLongLabel(e.long)
                .setRank(rank)
                .setIcon(icon(ctx, e.id, e.power, pal))
                .setIntent(e.intent)
                .build()
        }
        if (sm.setDynamicShortcuts(infos)) prefs.shortcutsSig = sig
    }

    private class Palette(val bg: Int, val fg: Int)

    /** Material You colours like themed launcher icons; the app's own colours before Android 12. */
    private fun palette(ctx: Context): Palette {
        val night = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        return if (Build.VERSION.SDK_INT >= 31) {
            if (night) Palette(ctx.getColor(android.R.color.system_neutral1_800), ctx.getColor(android.R.color.system_accent1_100))
            else Palette(ctx.getColor(android.R.color.system_accent1_100), ctx.getColor(android.R.color.system_accent1_700))
        } else Palette(ctx.getColor(R.color.icon_bg), ctx.getColor(R.color.brand))
    }

    private fun glyph(id: String) = when (id) {
        "refresh" -> R.drawable.ic_refresh
        "map" -> R.drawable.ic_map
        else -> R.drawable.ic_notification
    }

    /** Adaptive icon bitmap: a glyph in the middle of the 108 dp canvas (the 72 dp safe zone keeps it uncropped). */
    private fun icon(ctx: Context, id: String, power: Power?, pal: Palette): Icon {
        val d = ctx.resources.displayMetrics.density
        val size = (108 * d).toInt()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(pal.bg)
        val g = ctx.getDrawable(glyph(id))!!.mutate()
        // An address's bolt shows its state in the widget badge's colours; refresh and map stay in the palette.
        g.setTint(
            when (power) {
                Power.ON -> ctx.getColor(R.color.power_on)
                Power.OFF -> ctx.getColor(R.color.power_off)
                else -> pal.fg
            }
        )
        val inset = (32 * d).toInt()
        g.setBounds(inset, inset, size - inset, size - inset)
        g.draw(c)
        return Icon.createWithAdaptiveBitmap(bmp)
    }
}
