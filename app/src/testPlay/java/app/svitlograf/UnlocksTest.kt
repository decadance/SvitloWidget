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
    fun closedAlphaShipsWithoutPaywall() {
        assertFalse(Unlocks.PAYWALL_ENABLED)
        assertFalse(Unlocks.selling)
    }
}
