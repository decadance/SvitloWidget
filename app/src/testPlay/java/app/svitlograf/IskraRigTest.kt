package app.svitlograf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class IskraRigTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun allPartDrawablesDecodeCleanly() {
        val spec = IskraRigSpec.load(ctx.resources)
        assertEquals(19, spec.parts.size)
        for ((id, part) in spec.parts) {
            val bmp = BitmapFactory.decodeResource(ctx.resources, part.drawableRes)
            assertNotNull("Failed to decode Iskra part $id", bmp)
            assertTrue("Part $id empty", bmp.width > 0 && bmp.height > 0)
            bmp.recycle()
        }
    }

    @Test
    fun wardrobeConflictsPreventExtraArmsAndSameSlotOverlap() {
        // Same-slot mutual exclusion
        val w1 = IskraItem.resolveWear(setOf(IskraItem.HAIR_WAVES), IskraItem.HAIR_BRAID, true)
        assertEquals(setOf(IskraItem.HAIR_BRAID), w1)

        val w2 = IskraItem.resolveWear(setOf(IskraItem.ACC_SCARF), IskraItem.ACC_HEADPHONES, true)
        assertEquals(setOf(IskraItem.ACC_HEADPHONES), w2)

        val w3 = IskraItem.resolveWear(setOf(IskraItem.PROP_PHONE), IskraItem.PROP_MUG, true)
        assertEquals(setOf(IskraItem.PROP_MUG), w3)

        // Full-sleeve outfit replaces held prop & vice versa (prevents 3 arms!)
        val anorakDropsMug = IskraItem.resolveWear(
            setOf(IskraItem.HAIR_WAVES, IskraItem.ACC_GLASSES, IskraItem.PROP_MUG),
            IskraItem.OUTFIT_ANORAK,
            true,
        )
        assertFalse(IskraItem.PROP_MUG in anorakDropsMug)
        assertTrue(IskraItem.OUTFIT_ANORAK in anorakDropsMug)
        assertTrue(IskraItem.HAIR_WAVES in anorakDropsMug)
        assertTrue(IskraItem.ACC_GLASSES in anorakDropsMug)

        val phoneDropsVyshyvanka = IskraItem.resolveWear(
            setOf(IskraItem.OUTFIT_VYSHYVANKA, IskraItem.ACC_SCARF),
            IskraItem.PROP_PHONE,
            true,
        )
        assertFalse(IskraItem.OUTFIT_VYSHYVANKA in phoneDropsVyshyvanka)
        assertTrue(IskraItem.PROP_PHONE in phoneDropsVyshyvanka)
        assertTrue(IskraItem.ACC_SCARF in phoneDropsVyshyvanka)

        // sanitizeWear drops conflicting trailing items deterministically
        val sanitized = IskraItem.sanitizeWear(listOf(IskraItem.OUTFIT_ANORAK, IskraItem.PROP_MUG, IskraItem.ACC_GLASSES, IskraItem.HAIR_WAVES))
        assertEquals(setOf(IskraItem.OUTFIT_ANORAK, IskraItem.ACC_GLASSES, IskraItem.HAIR_WAVES), sanitized)
    }

    @Test
    fun rootPinnedMeshesLockTopAndSwayTips() {
        val deformer = IskraMeshDeformer()

        // Hair tail: top tie stays locked, lower curl swings strongly
        val tail = deformer.buildMesh(
            mode = IskraDeformMode.HAIR_TAIL_SWAY,
            rx = 368f, ry = 88f, rw = 76f, rh = 234f,
            cols = 4, rows = 8,
            yaw = 0.7f, pitch = 0f, squash = 0f, lagX = 12f, lagY = 3f,
        )
        val topIdx = 0 // row 0, col 0
        val tipIdx = (8 * 5 + 2) * 2 // row 8, col 2
        val topDx = abs(tail[topIdx] - 368f)
        val tipDx = abs(tail[tipIdx] - (368f + 38f))
        assertTrue("Hair tail root must stay locked (was $topDx)", topDx < 0.5f)
        assertTrue("Hair tail tip must sway visibly (was $tipDx)", tipDx > 10f)

        // Left arm: top shoulder corner stays pinned, lower wrist sways
        val arm = deformer.buildMesh(
            mode = IskraDeformMode.ARM_SWAY_L,
            rx = 288f, ry = 316f, rw = 156f, rh = 283f,
            cols = 4, rows = 6,
            yaw = 0.5f, pitch = 0f, squash = 0.03f, lagX = 10f, lagY = 2f,
        )
        val shoulderIdx = (0 * 5 + 4) * 2 // top-right (shoulder edge)
        val wristIdx = (6 * 5 + 0) * 2 // bottom-left (wrist/hand)
        val shoulderDx = abs(arm[shoulderIdx] - 444f)
        val wristDx = abs(arm[wristIdx] - 288f)
        assertTrue("Shoulder join must stay pinned (was $shoulderDx)", shoulderDx < 0.5f)
        assertTrue("Wrist must sway visibly (was $wristDx)", wristDx > 8f)
    }

    @Test
    fun allMoodsAndFramingsRenderCleanly() {
        val view = MascotView(ctx).apply { character = MascotView.Character.ISKRA }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 360, 360)
        val bmp = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        for (framing in MascotView.Framing.entries) {
            view.framing = framing
            for (mood in MascotView.Mood.entries) {
                view.mood = mood
                bmp.eraseColor(0)
                view.renderAt(c, elapsedSec = 1.2f, yaw = 0.4f, pitch = -0.2f, hopPhase = 0.3f)
            }
        }
        bmp.recycle()
    }

    @Test
    fun wardrobeThumbnailsGenerateNonEmptyBitmapsForAllItems() {
        val spec = IskraRigSpec.load(ctx.resources)
        val def = WardrobeThumbs.forDefault(0xFF555555.toInt())
        assertEquals(128, def.width)
        assertEquals(128, def.height)

        fun hasOpaquePixels(bmp: Bitmap): Boolean {
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            return px.any { (it ushr 24) > 30 }
        }

        assertTrue(hasOpaquePixels(def))
        for (item in MascotView.Item.entries) {
            val t = WardrobeThumbs.forLantern(ctx.resources, item)
            assertEquals(128, t.width)
            assertEquals(128, t.height)
            assertTrue("Empty Lantern thumb for ${item.name}", hasOpaquePixels(t))
        }
        for (item in IskraItem.entries) {
            val t = WardrobeThumbs.forIskra(ctx.resources, item, spec)
            assertEquals(128, t.width)
            assertEquals(128, t.height)
            assertTrue("Empty Iskra thumb for ${item.name}", hasOpaquePixels(t))
        }
    }
}
