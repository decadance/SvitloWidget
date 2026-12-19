package app.svitlograf

import android.content.Context
import android.content.Intent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h568dp")
class DtekConsentTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = Prefs(ctx)
    private val address = Dtek.Address("kem", null, "Example", "1")

    private fun setup(a: Dtek.Address?): Place {
        val p = prefs.places.first().copy(region = "kyiv", group = "1.1", address = a)
        prefs.updatePlace(p)
        File(ctx.filesDir, "dtek_streets_kem.json").writeText("""["Other street"]""")
        return p
    }

    private fun open(p: Place) = Robolectric.buildActivity(AddressActivity::class.java,
        Intent(ctx, AddressActivity::class.java).putExtra(AddressActivity.EXTRA_PLACE, p.id)).setup()

    @Test fun oldAndMalformedRecordsNeverImplyConsent() {
        val json = address.toJson()
        json.remove("consented")
        assertEquals(address, Dtek.Address.fromJson(json))
        assertEquals(address, Dtek.Address.fromJson(json.put("consented", "true")))
        val yes = address.copy(consented = true)
        assertEquals(yes, Dtek.Address.fromJson(yes.toJson()))
    }

    @Test fun noAutomaticChecksBeforeConsentEvenIfForced() {
        val p = setup(address)
        assertNull(Dtek.check(ctx, p))
        Dtek.syncAll(ctx, force = true)
        Dtek.onOpen(ctx)
        assertNull(Dtek.state(ctx, p.id))
        assertEquals(p, prefs.place(p.id))
    }

    @Test fun allowedLookupUsesTheStreetAndDropsAResultAfterWithdrawal() {
        val p = setup(address.copy(consented = true))
        val house = Dtek.House("Outage", null, null, emptyList())
        val answer = Dtek.Street(mapOf("1" to house), null, "fixture", "")
        val result = Dtek.check(ctx, p) { _, site, city, street, allowed ->
            assertTrue(allowed())
            assertEquals(Dtek.Site.KEM, site)
            assertNull(city)
            assertEquals(address.street, street)
            answer
        }
        assertEquals("Outage", result?.house?.reason)
        assertNull(Dtek.check(ctx, p) { _, _, _, _, allowed ->
            prefs.updatePlace(p.copy(address = address))
            Dtek.clear(ctx, p.id)
            assertFalse(allowed())
            answer
        })
        assertNull(Dtek.state(ctx, p.id))
    }

    @Test @Config(qualifiers = "uk-w320dp-h568dp")
    fun ukrainianConsentActionFitsANarrowScreen() {
        val a = open(setup(null)).get()
        val button = a.findViewById<android.widget.TextView>(R.id.addr_allow)
        val layout = button.layout
        assertTrue(button.isShown)
        assertTrue(layout.lineCount > 0)
        assertEquals(button.text.length, layout.getLineEnd(layout.lineCount - 1))
        for (i in 0 until layout.lineCount) {
            assertEquals(0, layout.getEllipsisCount(i))
            assertTrue(layout.getLineWidth(i) <= layout.width + 1)
        }
    }

    @Test @Config(qualifiers = "w800dp-h1024dp")
    fun tabletUsesTheSameConsentFlow() {
        val p = setup(address)
        val a = open(p).get()
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.addr_consent).visibility)
        assertEquals(View.GONE, a.findViewById<View>(R.id.addr_form).visibility)
        a.findViewById<View>(R.id.addr_allow).performClick()
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.addr_form).visibility)
        assertTrue(prefs.place(p.id)!!.address!!.consented)
        a.findViewById<View>(R.id.addr_revoke).performClick()
        assertEquals(p, prefs.place(p.id))
    }

    @Test fun decliningLeavesTheScheduleAndSavedAddressIntact() {
        val p = setup(address)
        val a = open(p).get()
        assertEquals(View.GONE, a.findViewById<View>(R.id.addr_form).visibility)
        assertEquals(0, a.findViewById<android.view.ViewGroup>(R.id.addr_sites).childCount)
        a.findViewById<View>(R.id.addr_decline).performClick()
        assertTrue(a.isFinishing)
        assertEquals(p, prefs.place(p.id))
    }

    @Test fun unsavedChoiceDoesNotEnableFutureChecks() {
        val p = setup(null)
        val a = open(p).get()
        a.findViewById<View>(R.id.addr_allow).performClick()
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.addr_form).visibility)
        assertNull(prefs.place(p.id)?.address)
        a.finish()
        assertEquals(View.VISIBLE, open(p).get().findViewById<View>(R.id.addr_consent).visibility)
    }

    @Test fun canRevokeImmediatelyAfterGrantingOnTheSameScreen() {
        val p = setup(address)
        val a = open(p).get()
        a.findViewById<View>(R.id.addr_allow).performClick()
        assertTrue(prefs.place(p.id)!!.address!!.consented)
        val revoke = a.findViewById<View>(R.id.addr_revoke)
        assertEquals(View.VISIBLE, revoke.visibility)
        revoke.performClick()
        assertEquals(p, prefs.place(p.id))
    }

    @Test fun grantingIsPerAddressAndRevocationBlocksQueuedWork() {
        val p = setup(address)
        val other = prefs.addPlace().copy(address = address)
        prefs.updatePlace(other)
        val a = open(p).get()
        a.findViewById<View>(R.id.addr_allow).performClick()
        val queued = prefs.place(p.id)!!
        assertTrue(queued.address!!.consented)
        assertEquals(other, prefs.place(other.id))
        a.finish()
        val reopened = open(queued).get()
        assertEquals(View.GONE, reopened.findViewById<View>(R.id.addr_consent).visibility)
        reopened.findViewById<View>(R.id.addr_revoke).performClick()
        assertEquals(p, prefs.place(p.id))
        assertNull(Dtek.check(ctx, queued))
        assertNull(Dtek.state(ctx, p.id))
    }

    @Test fun canRemoveWithoutGrantingAndStaleChecksCannotFollowAReplacement() {
        val p = setup(address)
        open(p).get().findViewById<View>(R.id.addr_remove).performClick()
        assertEquals(p.copy(address = null), prefs.place(p.id))
        val stale = p.copy(address = address.copy(consented = true))
        assertNull(Dtek.check(ctx, stale))
        prefs.updatePlace(p.copy(address = address.copy(street = "Different", consented = true)))
        assertNull(Dtek.check(ctx, stale))
    }
}
