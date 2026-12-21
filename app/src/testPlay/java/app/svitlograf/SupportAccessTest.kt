package app.svitlograf

import android.app.Activity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SupportAccessTest {
    @Test fun restoredPromoSkipsCheckout() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        val restored = Unlocks.access(activity).inventory(false, false, false, promo = true)
        Unlocks.saveAccess(activity, restored)
        assertTrue(Unlocks.access(activity).alpha)
        assertFalse(Unlocks.access(activity).paid)
        assertEquals(Unlocks.selling, Unlocks.isSupporter(activity))
        var callbacks = 0
        SupportSheet.show(activity) { callbacks++ }
        assertEquals(if (Unlocks.selling) 1 else 0, callbacks)
        assertFalse(ShadowDialog.getLatestDialog()?.isShowing == true)
        controller.pause().stop().destroy()
    }

    @Test fun lifetimeProductIsNeverSoldAndFollowsPlayAccount() {
        assertFalse(Unlocks.ALPHA_PRODUCT in SupportStore.PRODUCTS)
        val granted = Unlocks.Access(false, false).inventory(false, false, true, promo = true)
        assertTrue(granted.alpha)
        assertTrue(granted.inventory(true, false, true).alpha)
        assertFalse(granted.inventory(false, false, false).unlocked)
    }

    @Test fun noPriceBeforePlayResponds() {
        SupportStore.PRODUCTS.forEach { assertEquals(null, SupportStore.price(it)) }
    }
}
