package app.svitlograf

import android.content.Context
import androidx.core.content.edit

/**
 * Which wardrobe items are free and which need support.
 *
 * Any one of the three Google Play support purchases (see [SupportStore.PRODUCTS]) opens the whole wardrobe of both
 * mascots, future items included. Only the Play build can sell them; the GitHub build has no billing and shows the
 * free items only. Change what is free here and nowhere else.
 */
object Unlocks {
    /**
     * Off during the closed alpha: every item is free, nothing is locked, no support button, no billing connection.
     * On with `-Pbilling` (the Play Billing store in src/playBilling); everything else (sheet, locks) is ready.
     */
    const val PAYWALL_ENABLED = SupportStore.CAN_SELL

    /** True when this build both has a paywall and can sell (Play build with the flag on). */
    val selling: Boolean get() = PAYWALL_ENABLED && SupportStore.CAN_SELL
    /** Free for Ліхтарик: the everyday set and every Ukrainian item. */
    val FREE_LANTERN: Set<MascotView.Item> = setOf(
        MascotView.Item.BEANIE,
        MascotView.Item.SCARF,
        MascotView.Item.SHADES,
        MascotView.Item.THERMOS,
        MascotView.Item.POWERBANK,
        MascotView.Item.VYSHYVANKA,
        MascotView.Item.WREATH,
        MascotView.Item.WHEAT_WREATH,
        MascotView.Item.FLAG_SCARF,
        MascotView.Item.SUNFLOWER,
    )

    /** Free for Іскра (she herself, her sweater and pigtails are always free): scarf, mug, candle, vyshyvanka. */
    val FREE_ISKRA: Set<IskraItem> = setOf(
        IskraItem.ACC_SCARF,
        IskraItem.PROP_MUG,
        IskraItem.PROP_CANDLE,
        IskraItem.OUTFIT_VYSHYVANKA,
    )

    /** Cached result of the last Play check, so the wardrobe stays open offline (during an outage). */
    const val KEY_SUPPORTER = "support_owned"

    fun isFree(item: MascotView.Item, paywall: Boolean = PAYWALL_ENABLED) = !paywall || item in FREE_LANTERN
    fun isFree(item: IskraItem, paywall: Boolean = PAYWALL_ENABLED) = !paywall || item in FREE_ISKRA

    fun owns(item: MascotView.Item, supporter: Boolean, paywall: Boolean = PAYWALL_ENABLED) = supporter || isFree(item, paywall)
    fun owns(item: IskraItem, supporter: Boolean, paywall: Boolean = PAYWALL_ENABLED) = supporter || isFree(item, paywall)

    /** Items the wardrobe lists: everything where support can be bought (or with no paywall), only the free ones elsewhere. */
    fun lanternCatalog(canSell: Boolean, paywall: Boolean = PAYWALL_ENABLED): List<MascotView.Item> =
        MascotView.Item.entries.filter { canSell || isFree(it, paywall) }

    fun iskraCatalog(canSell: Boolean, paywall: Boolean = PAYWALL_ENABLED): List<IskraItem> =
        IskraItem.entries.filter { canSell || isFree(it, paywall) }

    /** Drops what is not owned (a refunded purchase, a GitHub build, a try-on that was never bought). */
    fun ownedLantern(wear: Set<MascotView.Item>, supporter: Boolean, paywall: Boolean = PAYWALL_ENABLED): Set<MascotView.Item> =
        wear.filterTo(LinkedHashSet()) { owns(it, supporter, paywall) }

    fun ownedIskra(wear: Set<IskraItem>, supporter: Boolean, paywall: Boolean = PAYWALL_ENABLED): Set<IskraItem> =
        wear.filterTo(LinkedHashSet()) { owns(it, supporter, paywall) }

    internal const val ALPHA_PRODUCT = "alpha_lifetime"
    private const val KEY_ALPHA = "play_alpha_owned"

    internal data class Access(val alpha: Boolean, val paid: Boolean, val pending: Boolean = false) {
        val unlocked get() = alpha || paid
        val canBuy get() = !unlocked && !pending

        fun inventory(purchased: Boolean, waiting: Boolean, incremental: Boolean, promo: Boolean = false) = copy(
            alpha = promo || (incremental && alpha),
            paid = purchased || (incremental && paid),
            pending = waiting || (incremental && pending && !purchased && !promo),
        )
    }

    internal fun access(ctx: Context): Access {
        val prefs = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        return Access(prefs.getBoolean(KEY_ALPHA, false), prefs.getBoolean(KEY_SUPPORTER, false))
    }

    fun isSupporter(ctx: Context): Boolean = SupportStore.CAN_SELL && access(ctx).unlocked

    internal fun saveAccess(ctx: Context, access: Access) {
        ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ALPHA, access.alpha)
            putBoolean(KEY_SUPPORTER, access.paid)
        }
    }
}
