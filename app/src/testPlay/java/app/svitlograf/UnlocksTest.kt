package app.svitlograf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlocksTest {
    @Test
    fun ukrainianAndEverydayItemsAreFree() {
        listOf(
            MascotView.Item.BEANIE, MascotView.Item.SCARF, MascotView.Item.SHADES, MascotView.Item.THERMOS,
            MascotView.Item.POWERBANK, MascotView.Item.VYSHYVANKA, MascotView.Item.WREATH,
            MascotView.Item.WHEAT_WREATH, MascotView.Item.FLAG_SCARF, MascotView.Item.SUNFLOWER,
        ).forEach { assertTrue(it.name, Unlocks.isFree(it, paywall = true)) }
        listOf(IskraItem.ACC_SCARF, IskraItem.PROP_MUG, IskraItem.PROP_CANDLE, IskraItem.OUTFIT_VYSHYVANKA)
            .forEach { assertTrue(it.name, Unlocks.isFree(it, paywall = true)) }
    }

    @Test
    fun someItemsNeedSupport() {
        assertFalse(Unlocks.isFree(MascotView.Item.SANTA, paywall = true))
        assertFalse(Unlocks.isFree(MascotView.Item.GENERATOR, paywall = true))
        assertFalse(Unlocks.isFree(IskraItem.HAIR_BRAID, paywall = true))
        assertFalse(Unlocks.isFree(IskraItem.OUTFIT_ANORAK, paywall = true))
    }

    @Test
    fun anySupportOwnsEverything() {
        MascotView.Item.entries.forEach { assertTrue(Unlocks.owns(it, supporter = true, paywall = true)) }
        IskraItem.entries.forEach { assertTrue(Unlocks.owns(it, supporter = true, paywall = true)) }
    }

    @Test
    fun catalogWithoutBillingShowsOnlyFreeItems() {
        assertEquals(Unlocks.FREE_LANTERN, Unlocks.lanternCatalog(canSell = false, paywall = true).toSet())
        assertEquals(Unlocks.FREE_ISKRA, Unlocks.iskraCatalog(canSell = false, paywall = true).toSet())
        assertEquals(MascotView.Item.entries, Unlocks.lanternCatalog(canSell = true, paywall = true))
        assertEquals(IskraItem.entries, Unlocks.iskraCatalog(canSell = true, paywall = true))
    }

    @Test
    fun refundDropsPaidItemsButKeepsFreeOnes() {
        val worn = setOf(MascotView.Item.SANTA, MascotView.Item.SCARF, MascotView.Item.GENERATOR)
        assertEquals(setOf(MascotView.Item.SCARF), Unlocks.ownedLantern(worn, supporter = false, paywall = true))
        assertEquals(worn, Unlocks.ownedLantern(worn, supporter = true, paywall = true))
        val iskra = setOf(IskraItem.HAIR_WAVES, IskraItem.ACC_SCARF)
        assertEquals(setOf(IskraItem.ACC_SCARF), Unlocks.ownedIskra(iskra, supporter = false, paywall = true))
    }

    @Test
    fun everySlotStillHasSomethingFree() {
        // The GitHub build hides paid items; the wardrobe must not end up with only empty tabs.
        assertTrue(Unlocks.lanternCatalog(canSell = false, paywall = true).map { it.slot }.toSet().size >= 3)
        assertTrue(Unlocks.iskraCatalog(canSell = false, paywall = true).map { it.slot }.toSet().size >= 2)
    }

    @Test
    fun withoutPaywallEverythingIsFreeEverywhere() {
        MascotView.Item.entries.forEach { assertTrue(Unlocks.owns(it, supporter = false, paywall = false)) }
        IskraItem.entries.forEach { assertTrue(Unlocks.owns(it, supporter = false, paywall = false)) }
        assertEquals(MascotView.Item.entries, Unlocks.lanternCatalog(canSell = false, paywall = false))
        assertEquals(IskraItem.entries, Unlocks.iskraCatalog(canSell = false, paywall = false))
        val worn = setOf(MascotView.Item.SANTA, MascotView.Item.GENERATOR)
        assertEquals(worn, Unlocks.ownedLantern(worn, supporter = false, paywall = false))
    }

    @Test
    fun alphaSurvivesRefundsAndNeverOffersCheckout() {
        val alpha = Unlocks.Access(alpha = true, paid = true).inventory(false, false, false, promo = true)
        assertTrue(alpha.unlocked)
        assertFalse(alpha.paid)
        assertFalse(alpha.canBuy)
        assertTrue(Unlocks.owns(MascotView.Item.SANTA, alpha.unlocked, true))
        assertTrue(Unlocks.owns(IskraItem.OUTFIT_ANORAK, alpha.unlocked, true))
    }

    @Test
    fun pendingBlocksEveryTierWithoutGrantingAccess() {
        val waiting = Unlocks.Access(false, false).inventory(false, true, false)
        assertFalse(waiting.canBuy)
        assertFalse(waiting.unlocked)
        assertTrue(waiting.inventory(false, false, false).canBuy)
        val bought = waiting.inventory(true, false, true)
        assertTrue(bought.unlocked)
        assertFalse(bought.canBuy)
        assertFalse(bought.pending)
    }

    @Test
    fun onlyFullInventoryCanRevokePaidAccess() {
        val paid = Unlocks.Access(false, true)
        assertEquals(paid, paid.inventory(false, false, true))
        assertTrue(paid.inventory(false, false, false).canBuy)
    }

    @Test
    fun paywallMatchesBuildFlag() {
        val billing = java.lang.Boolean.getBoolean("svitlograf.billing")
        val selling = billing && !java.lang.Boolean.getBoolean("svitlograf.alphaOnly")
        assertEquals(selling, Unlocks.PAYWALL_ENABLED)
        assertEquals(selling, Unlocks.selling)
        assertEquals(billing, SupportStore.PRODUCTS.isNotEmpty())
        assertEquals(!selling, Unlocks.owns(MascotView.Item.SANTA, supporter = false))
        assertEquals(!selling, Unlocks.owns(IskraItem.OUTFIT_ANORAK, supporter = false))
    }
}
