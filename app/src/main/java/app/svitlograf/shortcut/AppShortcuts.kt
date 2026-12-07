package app.svitlograf.shortcut

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import app.svitlograf.MainActivity
import app.svitlograf.R
import app.svitlograf.localization.displayName
import app.svitlograf.localization.localized
import app.svitlograf.model.Power
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.ui.main.AppShortcutPlan
import kotlin.concurrent.thread
import kotlinx.datetime.LocalDateTime

/**
 * The shortcuts of the app icon's long-press menu: each address with its current state, then
 * Refresh and the SvitloBot map. Their icons follow the Material You colours.
 */
object AppShortcuts {
    const val ACTION_REFRESH = "app.svitlograf.action.REFRESH"
    const val ACTION_MAP = "app.svitlograf.action.MAP"

    /** Republishes the shortcuts in the background when something visible about them changed. */
    fun update(context: Context) {
        // ShortcutManager calls are @WorkerThread and touch disk: keep them off the main thread.
        val ctx = context.localized()

        thread { runCatching { publish(ctx) } }
    }

    /** [update] on the calling thread. */
    internal fun publish(ctx: Context, now: LocalDateTime = ScheduleCalculator.now()) {
        val manager = ctx.getSystemService(ShortcutManager::class.java) ?: return
        val slots = manager.maxShortcutCountPerActivity.coerceAtMost(AppShortcutPlan.MAX_SHORTCUTS)
        val entries = entries(ctx, now, slots)

        // Background calls are rate-limited: only touch the shortcuts when something changed.
        val palette = ShortcutIcons.palette(ctx)
        val signature = entries.joinToString("|") { "${it.id}:${it.long}:${it.power}" } +
            "|${palette.background}:${palette.foreground}"
        val prefs = PreferenceStorage(ctx)
        if (signature == prefs.shortcutsSignature) return

        val shortcuts = entries.mapIndexed { rank, entry ->
            ShortcutInfo.Builder(ctx, entry.id)
                .setShortLabel(entry.short)
                .setLongLabel(entry.long)
                .setRank(rank)
                .setIcon(ShortcutIcons.icon(ctx, entry.glyph, entry.power, palette))
                .setIntent(entry.intent)
                .build()
        }

        // The limit may bite despite the check: keep the old signature and try again later.
        val published = runCatching { manager.setDynamicShortcuts(shortcuts) }.getOrDefault(false)
        if (published) prefs.shortcutsSignature = signature
    }

    private class Entry(
        val id: String,
        val short: String,
        val long: String,
        val intent: Intent,
        val glyph: ShortcutIcons.Glyph,
        val power: Power? = null,
    )

    private fun entries(ctx: Context, now: LocalDateTime, slots: Int): List<Entry> {
        val feed = FeedStorage(ctx).load()
        val addresses = AppShortcutPlan.addresses(PreferenceStorage(ctx).places, feed, now, slots)
            .map { address ->
                val name = address.place.displayName(ctx)

                Entry(
                    id = "place_${address.place.id}",
                    short = name,
                    long = "$name · ${state(ctx, address)}",
                    intent = Intent(ctx, MainActivity::class.java)
                        .setAction(Intent.ACTION_VIEW)
                        .putExtra(MainActivity.EXTRA_PLACE, address.place.id),
                    glyph = ShortcutIcons.Glyph.BOLT,
                    power = address.power,
                )
            }

        return addresses + listOf(
            Entry(
                id = "refresh",
                short = ctx.getString(R.string.refresh),
                long = ctx.getString(R.string.sc_refresh_long),
                intent = Intent(ctx, MainActivity::class.java).setAction(ACTION_REFRESH),
                glyph = ShortcutIcons.Glyph.REFRESH,
            ),
            Entry(
                id = "map",
                short = ctx.getString(R.string.sc_map),
                long = ctx.getString(R.string.sc_map_long),
                intent = Intent(ctx, MainActivity::class.java).setAction(ACTION_MAP),
                glyph = ShortcutIcons.Glyph.MAP,
            ),
        )
    }

    /** "on until 14:00", "off until 18:00", or just the power state without a next switch. */
    private fun state(ctx: Context, address: AppShortcutPlan.Address): String {
        val until = address.until

        return when {
            address.power == Power.ON && until != null ->
                ctx.getString(R.string.sc_on_until, until)
            address.power == Power.OFF && until != null ->
                ctx.getString(R.string.sc_off_until, until)
            address.power == Power.ON -> ctx.getString(R.string.power_on)
            address.power == Power.OFF -> ctx.getString(R.string.power_off)
            else -> ctx.getString(R.string.power_unknown)
        }
    }
}
