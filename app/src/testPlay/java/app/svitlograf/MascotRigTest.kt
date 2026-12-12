package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MascotRigTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun springConvergesAcrossRegimesAndTimesteps() {
        for (damping in doubleArrayOf(0.4, 1.0, 1.4)) {
            for (dt in doubleArrayOf(1.0 / 120.0, 1.0 / 60.0, 1.0 / 15.0)) {
                val s = SpringState(0.0, 0.0)
                val omega = 2.0 * Math.PI / 0.4
                val steps = (3.0 / dt).toInt()
                for (i in 0 until steps) {
                    s.advance(1.0, 1.0, dt, omega, damping)
                }
                assertTrue("spring did not converge for damping=$damping dt=$dt: x=${s.x}", abs(s.x - 1.0) < 0.02)
                assertTrue("velocity did not settle for damping=$damping dt=$dt: v=${s.velocity}", abs(s.velocity) < 0.05)
            }
        }
    }

    @Test
    fun motionResponseReturnsToZeroAtRestAndChains() {
        val parent = MotionResponse(periodSec = 0.4f, dampingRatio = 0.65f, gain = 1f)
        val child = MotionResponse(periodSec = 0.65f, dampingRatio = 0.4f, gain = 1.1f)
        parent.reset(0f)
        child.reset(0f)

        // Impulse
        val pLag = parent.step(10f, 1f / 60f)
        val cLag = child.step(parent.value, 1f / 60f)
        assertTrue(pLag != 0f)
        assertTrue(cLag != 0f)

        // Hold target steady -> both settle to zero lag
        repeat(240) {
            parent.step(10f, 1f / 60f)
            child.step(parent.value, 1f / 60f)
        }
        assertEquals(10f, parent.value, 0.02f)
        assertEquals(0f, parent.lag, 0.02f)
        assertEquals(10f, child.value, 0.05f)
        assertEquals(0f, child.lag, 0.05f)
    }

    @Test
    fun rigSpecLoadsAllTwelveParts() {
        val spec = RigSpec.load(ctx.resources)
        val expected = listOf(
            "foot_l", "foot_r", "arm_l", "arm_candle",
            "base", "base_candle", "glass_lit", "glass_dim",
            "glass_dark", "glass_candle", "handle", "cap", "candle_floor",
        )
        assertEquals(830f, spec.canvasW, 0.1f)
        assertEquals(832f, spec.canvasH, 0.1f)
        assertTrue(spec.candleFloorWickX > 580f && spec.candleFloorWickY > 600f)
        for (id in expected) {
            val part = spec.parts[id] ?: error("Missing part $id")
            assertTrue("$id width <= 0", part.w > 0f)
            assertTrue("$id height <= 0", part.h > 0f)
            assertTrue("$id drawableRes == 0", part.drawableRes != 0)
        }
    }

    @Test
    fun meshDeformerShiftsOn25dYawAndIsZeroAtRest() {
        val deformer = MeshDeformer()
        val rest = deformer.buildMesh(DeformMode.GLASS_25D, 266f, 307f, 292f, 307f, 8, 8, 0f, 0f, 0f, 0f, 0f).copyOf()
        val turned = deformer.buildMesh(DeformMode.GLASS_25D, 266f, 307f, 292f, 307f, 8, 8, 0.8f, 0f, 0f, 0f, 0f).copyOf()

        for (v in turned) assertTrue(v.isFinite())

        // Center vertex (row 4, col 4 in 9x9 grid -> index 4*9 + 4 = 40)
        val centerIdx = (4 * 9 + 4) * 2
        assertEquals(266f + 292f * 0.5f, rest[centerIdx], 0.01f)
        assertTrue("Expected positive yaw shift at glass center", turned[centerIdx] > rest[centerIdx] + 10f)
    }

    @Test
    fun outfitSlotReplacementAndHandleHiding() {
        val view = MascotView(ctx)
        view.setOutfit(Outfit.BEANIE)
        view.setOutfit(Outfit.SCARF)
        view.setOutfit(Outfit.STATION)
        assertEquals(setOf(Outfit.BEANIE, Outfit.SCARF, Outfit.STATION), view.outfits)
        assertTrue(view.outfits.any { it.hidesHandle })

        // Same slot replaces previous hat
        view.setOutfit(Outfit.HEADLAMP)
        assertEquals(setOf(Outfit.SCARF, Outfit.STATION, Outfit.HEADLAMP), view.outfits)
        assertFalse(view.outfits.any { it.hidesHandle })

        // Toggle removes active item
        view.toggleOutfit(Outfit.SCARF)
        assertEquals(setOf(Outfit.STATION, Outfit.HEADLAMP), view.outfits)
    }

    @Test
    fun blanketAndHeldItemsAreMutuallyExclusive() {
        val view = MascotView(ctx)
        view.wear = setOf(MascotView.Item.BEANIE, MascotView.Item.POWERBANK, MascotView.Item.STATION)

        // Putting on BLANKET evicts POWERBANK while keeping BEANIE & STATION
        val afterBlanket = MascotView.Item.resolveWear(view.wear, MascotView.Item.BLANKET, true)
        assertEquals(setOf(MascotView.Item.BEANIE, MascotView.Item.BLANKET, MascotView.Item.STATION), afterBlanket)

        // Putting on BOOK evicts BLANKET while keeping BEANIE & STATION
        val afterBook = MascotView.Item.resolveWear(afterBlanket, MascotView.Item.BOOK, true)
        assertEquals(setOf(MascotView.Item.BEANIE, MascotView.Item.BOOK, MascotView.Item.STATION), afterBook)

        // Sanitizing legacy conflicting prefs drops both conflicting hand & same-slot items
        val sanitized = MascotView.Item.sanitizeWear(listOf(MascotView.Item.BLANKET, MascotView.Item.POWERBANK, MascotView.Item.SCARF, MascotView.Item.SHADES))
        assertEquals(setOf(MascotView.Item.BLANKET, MascotView.Item.SHADES), sanitized)

        // Rig Outfit API enforces the same hand exclusion
        view.clearOutfits()
        view.setOutfit(Outfit.POWERBANK)
        view.setOutfit(Outfit.BLANKET)
        assertEquals(setOf(Outfit.BLANKET), view.outfits)
    }
}
