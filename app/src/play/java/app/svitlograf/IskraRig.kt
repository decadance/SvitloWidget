package app.svitlograf

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max

enum class IskraDeformMode {
    RIGID,
    HEAD_25D,
    HAIR_TAIL_SWAY,
    HAIR_FRONT_25D,
    BODY_BREATH,
    ARM_SWAY_L,
    ARM_SWAY_R,
    ACCESSORY_SWAY,
}

/** Iskra wardrobe sections in order shown in the Wardrobe sheet. */
enum class IskraSlot(val label: Int) {
    HAIR(R.string.iskra_slot_hair),
    OUTFIT(R.string.iskra_slot_outfit),
    NECK(R.string.iskra_slot_neck),
    EYES(R.string.iskra_slot_eyes),
    PROP(R.string.iskra_slot_prop),
}

/**
 * Modular wardrobe items for Іскра. Names are persisted in prefs; never rename.
 * Full-sleeve outfits ([customSleeves]) conflict with hand [IskraSlot.PROP] items so extra sleeves never appear.
 */
enum class IskraItem(
    val slot: IskraSlot,
    val partId: String,
    val label: Int,
    val customSleeves: Boolean = false,
) {
    HAIR_WAVES(IskraSlot.HAIR, "hair_waves", R.string.iskra_hair_waves),
    HAIR_BRAID(IskraSlot.HAIR, "hair_braid", R.string.iskra_hair_braid),

    OUTFIT_ANORAK(IskraSlot.OUTFIT, "outfit_anorak", R.string.iskra_outfit_anorak, customSleeves = true),
    OUTFIT_VYSHYVANKA(IskraSlot.OUTFIT, "outfit_vyshyvanka", R.string.iskra_outfit_vyshyvanka, customSleeves = true),

    ACC_SCARF(IskraSlot.NECK, "acc_scarf", R.string.iskra_acc_scarf),
    ACC_HEADPHONES(IskraSlot.NECK, "acc_headphones", R.string.iskra_acc_headphones),

    ACC_GLASSES(IskraSlot.EYES, "acc_glasses", R.string.iskra_acc_glasses),

    PROP_CANDLE(IskraSlot.PROP, "prop_candle", R.string.iskra_prop_candle),
    PROP_PHONE(IskraSlot.PROP, "prop_phone", R.string.iskra_prop_phone),
    PROP_MUG(IskraSlot.PROP, "prop_mug", R.string.iskra_prop_mug),
    ;

    fun conflictsWith(other: IskraItem): Boolean =
        slot == other.slot ||
            (customSleeves && other.slot == IskraSlot.PROP) ||
            (slot == IskraSlot.PROP && other.customSleeves)

    companion object {
        fun resolveWear(current: Set<IskraItem>, item: IskraItem, checked: Boolean): Set<IskraItem> {
            val out = current.filterTo(LinkedHashSet()) { it != item && !it.conflictsWith(item) }
            if (checked) out += item
            return out
        }

        fun sanitizeWear(items: Iterable<IskraItem>): Set<IskraItem> {
            val out = LinkedHashSet<IskraItem>()
            for (item in items) {
                if (out.none { it.conflictsWith(item) }) out += item
            }
            return out
        }
    }
}

data class IskraPartSpec(
    val id: String,
    val drawableRes: Int,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val pivotX: Float,
    val pivotY: Float,
    val parent: String,
    val zOrder: Int,
    val meshCols: Int,
    val meshRows: Int,
    val deformMode: IskraDeformMode,
)

class IskraRigSpec(
    val canvasW: Float,
    val canvasH: Float,
    val faceAnchorX: Float,
    val faceAnchorY: Float,
    val faceScale: Float,
    val headPivotX: Float,
    val headPivotY: Float,
    val candleWickX: Float,
    val candleWickY: Float,
    val candleSoloWickX: Float,
    val candleSoloWickY: Float,
    val pinAnchors: Map<String, Pair<Float, Float>>,
    val cropFull: RectF,
    val cropWaist: RectF,
    val cropFace: RectF,
    val springs: Map<String, RigSpec.SpringConfig>,
    val parts: Map<String, IskraPartSpec>,
) {
    companion object {
        @Volatile private var cachedSpec: IskraRigSpec? = null

        fun load(res: Resources): IskraRigSpec {
            cachedSpec?.let { return it }
            val raw = res.openRawResource(R.raw.iskra_rig).bufferedReader().use { it.readText() }
            return parse(raw).also { cachedSpec = it }
        }

        fun parse(jsonText: String): IskraRigSpec {
            val root = JSONObject(jsonText)
            val canvas = root.getJSONArray("canvas")
            val face = root.getJSONArray("faceAnchor")
            val headPivot = root.getJSONArray("headPivot")
            val wick = root.getJSONArray("candleWick")
            val soloWick = root.getJSONArray("candleSoloWick")

            val pinsObj = root.getJSONObject("pinAnchors")
            val pinAnchors = HashMap<String, Pair<Float, Float>>()
            for (k in pinsObj.keys()) {
                val arr = pinsObj.getJSONArray(k)
                pinAnchors[k] = arr.getDouble(0).toFloat() to arr.getDouble(1).toFloat()
            }

            fun rectOf(key: String): RectF {
                val a = root.getJSONObject("crops").getJSONArray(key)
                return RectF(a.getDouble(0).toFloat(), a.getDouble(1).toFloat(), a.getDouble(2).toFloat(), a.getDouble(3).toFloat())
            }

            val springsObj = root.getJSONObject("springs")
            val springs = HashMap<String, RigSpec.SpringConfig>()
            for (k in springsObj.keys()) {
                val s = springsObj.getJSONObject(k)
                springs[k] = RigSpec.SpringConfig(
                    s.getDouble("periodSec").toFloat(),
                    s.getDouble("dampingRatio").toFloat(),
                    s.getDouble("gain").toFloat(),
                )
            }

            val partsObj = root.getJSONObject("parts")
            val parts = LinkedHashMap<String, IskraPartSpec>()
            for (k in partsObj.keys()) {
                val p = partsObj.getJSONObject(k)
                val rect = p.getJSONArray("rect")
                val pivot = p.getJSONArray("pivot")
                parts[k] = IskraPartSpec(
                    id = k,
                    drawableRes = drawableForPart(k),
                    x = rect.getDouble(0).toFloat(),
                    y = rect.getDouble(1).toFloat(),
                    w = rect.getDouble(2).toFloat(),
                    h = rect.getDouble(3).toFloat(),
                    pivotX = pivot.getDouble(0).toFloat(),
                    pivotY = pivot.getDouble(1).toFloat(),
                    parent = p.getString("parent"),
                    zOrder = p.getInt("zOrder"),
                    meshCols = p.getInt("meshCols"),
                    meshRows = p.getInt("meshRows"),
                    deformMode = IskraDeformMode.valueOf(p.getString("deformMode")),
                )
            }

            return IskraRigSpec(
                canvasW = canvas.getDouble(0).toFloat(),
                canvasH = canvas.getDouble(1).toFloat(),
                faceAnchorX = face.getDouble(0).toFloat(),
                faceAnchorY = face.getDouble(1).toFloat(),
                faceScale = root.getDouble("faceScale").toFloat(),
                headPivotX = headPivot.getDouble(0).toFloat(),
                headPivotY = headPivot.getDouble(1).toFloat(),
                candleWickX = wick.getDouble(0).toFloat(),
                candleWickY = wick.getDouble(1).toFloat(),
                candleSoloWickX = soloWick.getDouble(0).toFloat(),
                candleSoloWickY = soloWick.getDouble(1).toFloat(),
                pinAnchors = pinAnchors,
                cropFull = rectOf("full"),
                cropWaist = rectOf("waist"),
                cropFace = rectOf("face"),
                springs = springs,
                parts = parts,
            )
        }

        // Explicit R.drawable mappings prevent R8 shrinkResources from stripping Iskra parts.
        private fun drawableForPart(id: String): Int = when (id) {
            "hair_tail_l" -> R.drawable.iskra_hair_tail_l
            "hair_tail_r" -> R.drawable.iskra_hair_tail_r
            "arm_l" -> R.drawable.iskra_arm_l
            "body" -> R.drawable.iskra_body
            "head_base" -> R.drawable.iskra_head_base
            "arm_r" -> R.drawable.iskra_arm_r
            "hair_front" -> R.drawable.iskra_hair_front
            "iconic_pin" -> R.drawable.iskra_iconic_pin
            "hair_waves" -> R.drawable.iskra_hair_waves
            "hair_braid" -> R.drawable.iskra_hair_braid
            "outfit_anorak" -> R.drawable.iskra_outfit_anorak
            "outfit_vyshyvanka" -> R.drawable.iskra_outfit_vyshyvanka
            "acc_headphones" -> R.drawable.iskra_acc_headphones
            "acc_scarf" -> R.drawable.iskra_acc_scarf
            "acc_glasses" -> R.drawable.iskra_acc_glasses
            "prop_candle" -> R.drawable.iskra_prop_candle
            "candle_solo" -> R.drawable.iskra_candle_solo
            "prop_phone" -> R.drawable.iskra_prop_phone
            "prop_mug" -> R.drawable.iskra_prop_mug
            else -> throw IllegalArgumentException("Unknown Iskra part: $id")
        }
    }
}

/**
 * Root-pinned 2.5D mesh deformer for Iskra so pigtails never detach past 8 deg and arms keep seamless shoulders.
 */
class IskraMeshDeformer {
    private var verts = FloatArray(0)

    fun buildMesh(
        mode: IskraDeformMode,
        rx: Float, ry: Float, rw: Float, rh: Float,
        cols: Int, rows: Int,
        yaw: Float, pitch: Float, squash: Float,
        lagX: Float, lagY: Float,
    ): FloatArray {
        val count = (cols + 1) * (rows + 1) * 2
        if (verts.size < count) verts = FloatArray(count)
        val out = verts
        var idx = 0
        val invCols = 1f / cols
        val invRows = 1f / rows

        when (mode) {
            IskraDeformMode.HAIR_TAIL_SWAY -> {
                val invH = 1f / max(1f, rh - 12f)
                val ry12 = ry + 12f
                val absLag = abs(lagX) * 0.08f
                for (row in 0..rows) {
                    val y = ry + row * invRows * rh
                    val t = ((y - ry12) * invH).coerceIn(0f, 1f)
                    val sway = t * t
                    val dx = lagX * 1.9f * sway + yaw * 8f * t
                    val yy = y + (lagY * 0.6f + absLag) * sway
                    for (col in 0..cols) {
                        out[idx++] = rx + col * invCols * rw + dx
                        out[idx++] = yy
                    }
                }
            }
            IskraDeformMode.HAIR_FRONT_25D -> {
                for (row in 0..rows) {
                    val y = ry + row * invRows * rh
                    val hang = ((y - 235f) / 210f).coerceIn(0f, 1f)
                    val hang2 = hang * hang
                    val upper = 1f - hang
                    val dx = yaw * 10f * upper + lagX * 1.6f * hang2
                    val yy = y + pitch * 6f * upper + lagY * 0.5f * hang2
                    for (col in 0..cols) {
                        out[idx++] = rx + col * invCols * rw + dx
                        out[idx++] = yy
                    }
                }
            }
            IskraDeformMode.HEAD_25D -> {
                val uBells = MeshDeformer.bellTable(cols)
                val vBells = MeshDeformer.bellTable(rows)
                for (row in 0..rows) {
                    val y = ry + row * invRows * rh
                    val chinLock = ((256f - y) / 140f).coerceIn(0f, 1f)
                    val vBell = vBells[row]
                    val yawK = yaw * 8f * vBell * chinLock
                    val yy = y + pitch * 5f * vBell * chinLock
                    for (col in 0..cols) {
                        out[idx++] = rx + col * invCols * rw + yawK * uBells[col]
                        out[idx++] = yy
                    }
                }
            }
            IskraDeformMode.BODY_BREATH -> {
                val cx = rx + rw * 0.5f
                val invHalfW = 1f / max(1f, rw * 0.5f)
                for (row in 0..rows) {
                    val y = ry + row * invRows * rh
                    val upper = ((950f - y) / 710f).coerceIn(0f, 1f)
                    val yawDx = yaw * 5f * upper
                    val sqK = squash * 6f * upper
                    val yy = y + squash * (0.5f - upper) * 5f
                    for (col in 0..cols) {
                        val x = rx + col * invCols * rw
                        val nx = (x - cx) * invHalfW
                        out[idx++] = x + yawDx - sqK * nx
                        out[idx++] = yy
                    }
                }
            }
            IskraDeformMode.ARM_SWAY_L -> {
                val invH = 1f / max(1f, rh - 24f)
                val ry24 = ry + 24f
                for (row in 0..rows) {
                    val y = ry + row * invRows * rh
                    val down = ((y - ry24) * invH).coerceIn(0f, 1f)
                    val down2 = down * down
                    val sqDx = squash * 4f * down
                    val lxK = lagX * 1.3f * down2
                    val lyK = lagY * 0.55f * down2
                    for (col in 0..cols) {
                        val u = col * invCols
                        val outer = (1f - u) * 0.7f + 0.3f
                        out[idx++] = rx + u * rw + lxK * outer + sqDx
                        out[idx++] = y + lyK * outer
                    }
                }
            }
            IskraDeformMode.ARM_SWAY_R -> {
                val invH = 1f / max(1f, rh - 24f)
                val ry24 = ry + 24f
                for (row in 0..rows) {
                    val y = ry + row * invRows * rh
                    val down = ((y - ry24) * invH).coerceIn(0f, 1f)
                    val down2 = down * down
                    val sqDx = -squash * 4f * down
                    val lxK = lagX * 1.3f * down2
                    val lyK = lagY * 0.55f * down2
                    for (col in 0..cols) {
                        val u = col * invCols
                        val outer = u * 0.7f + 0.3f
                        out[idx++] = rx + u * rw + lxK * outer + sqDx
                        out[idx++] = y + lyK * outer
                    }
                }
            }
            IskraDeformMode.ACCESSORY_SWAY -> {
                for (row in 0..rows) {
                    val y = ry + row * invRows * rh
                    val t = ((y - 290f) / 220f).coerceIn(0f, 1f)
                    val sway = t * t
                    val dx = lagX * 1.6f * sway + yaw * 4f * (1f - t)
                    val yy = y + lagY * 0.5f * sway
                    for (col in 0..cols) {
                        out[idx++] = rx + col * invCols * rw + dx
                        out[idx++] = yy
                    }
                }
            }
            IskraDeformMode.RIGID -> {
                for (row in 0..rows) {
                    val y = ry + row * invRows * rh
                    for (col in 0..cols) {
                        out[idx++] = rx + col * invCols * rw
                        out[idx++] = y
                    }
                }
            }
        }
        return out
    }

    fun draw(
        canvas: Canvas,
        bmp: Bitmap,
        part: IskraPartSpec,
        paint: Paint,
        yaw: Float,
        pitch: Float,
        squash: Float,
        lagX: Float,
        lagY: Float,
    ) {
        if (part.deformMode == IskraDeformMode.RIGID || part.meshCols <= 1 || part.meshRows <= 1 ||
            (abs(yaw) < 1e-4f && abs(pitch) < 1e-4f && abs(squash) < 1e-4f && abs(lagX) < 0.02f && abs(lagY) < 0.02f)
        ) {
            MeshDeformer.drawBitmapRect(canvas, bmp, part.x, part.y, part.w, part.h, paint)
            return
        }
        // Only HEAD_25D varies non-linearly across columns; affine-in-u modes are exact at cols = 1.
        val cols = if (part.deformMode == IskraDeformMode.HEAD_25D) part.meshCols else 1
        val m = buildMesh(
            part.deformMode,
            part.x, part.y, part.w, part.h,
            cols, part.meshRows,
            yaw, pitch, squash, lagX, lagY,
        )
        canvas.drawBitmapMesh(bmp, cols, part.meshRows, m, 0, null, 0, paint)
    }
}

/**
 * Full 2.5D skeletal rig + chained MotionResponse hair/sleeve springs + conflict-free wardrobe for Іскра.
 */
class IskraRig(
    private val res: Resources,
    val spec: IskraRigSpec = IskraRigSpec.load(res),
) {
    private val deformer = IskraMeshDeformer()
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val boneMatrix = Matrix()
    private val mBody = Matrix()
    private val mHead = Matrix()
    private val cmds = ArrayList<DrawCmd>(14)

    private fun spring(key: String, defPeriod: Float, defDamp: Float, defGain: Float): MotionResponse {
        val c = spec.springs[key]
        return if (c != null) MotionResponse(c.periodSec, c.dampingRatio, c.gain)
        else MotionResponse(defPeriod, defDamp, defGain)
    }

    val headX = spring("headX", 0.36f, 0.68f, 0.9f)
    val headY = spring("headY", 0.34f, 0.70f, 0.9f)
    val headRot = spring("headRot", 0.42f, 0.62f, 1.0f)
    val hairFront = spring("hairFront", 0.46f, 0.54f, 1.05f)
    val hairTailL = spring("hairTailL", 0.60f, 0.42f, 1.25f)
    val hairTailR = spring("hairTailR", 0.64f, 0.42f, 1.25f)
    val armL = spring("armL", 0.50f, 0.56f, 0.95f)
    val armR = spring("armR", 0.52f, 0.56f, 0.95f)
    val outfitSway = spring("outfitSway", 0.56f, 0.48f, 1.1f)

    var lagHeadX = 0f; private set
    var lagHeadY = 0f; private set
    var lagHeadRot = 0f; private set
    var lagHairFront = 0f; private set
    var lagHairTailL = 0f; private set
    var lagHairTailR = 0f; private set
    var lagArmL = 0f; private set
    var lagArmR = 0f; private set
    var lagOutfitSway = 0f; private set

    private fun bitmap(resId: Int): Bitmap = sharedBitmaps.getOrPut(resId) {
        BitmapFactory.decodeResource(res, resId)
    }

    fun resetSprings(p: RigParams) {
        headX.reset(p.bodyX + p.headYaw * 8f)
        headY.reset(p.bodyY + p.headPitch * 5f)
        headRot.reset(p.bodyTilt * 0.55f + p.headRoll)
        hairFront.reset(headX.value * 0.55f + headRot.value * 0.75f)
        hairTailL.reset(headX.value * 0.75f + headRot.value * 1.1f)
        hairTailR.reset(headX.value * 0.75f + headRot.value * 1.1f)
        armL.reset(p.bodyX * 0.6f + p.bodyTilt * 0.9f)
        armR.reset(p.bodyX * 0.6f + p.bodyTilt * 0.9f)
        outfitSway.reset(p.bodyX * 0.5f + p.bodyTilt * 1.1f)
        lagHeadX = 0f; lagHeadY = 0f; lagHeadRot = 0f
        lagHairFront = 0f; lagHairTailL = 0f; lagHairTailR = 0f
        lagArmL = 0f; lagArmR = 0f; lagOutfitSway = 0f
    }

    fun stepSprings(p: RigParams, dt: Float) {
        lagHeadX = headX.step(p.bodyX + p.headYaw * 8f, dt)
        lagHeadY = headY.step(p.bodyY + p.headPitch * 5f, dt)
        lagHeadRot = headRot.step(p.bodyTilt * 0.55f + p.headRoll, dt)
        // Secondary hair chains read head spring's unclipped followed value (Catchlight rule)
        lagHairFront = hairFront.step(headX.value * 0.55f + headRot.value * 0.75f, dt)
        lagHairTailL = hairTailL.step(headX.value * 0.75f + headRot.value * 1.1f, dt)
        lagHairTailR = hairTailR.step(headX.value * 0.75f + headRot.value * 1.1f, dt)
        lagArmL = armL.step(p.bodyX * 0.6f + p.bodyTilt * 0.9f, dt)
        lagArmR = armR.step(p.bodyX * 0.6f + p.bodyTilt * 0.9f, dt)
        lagOutfitSway = outfitSway.step(p.bodyX * 0.5f + p.bodyTilt * 1.1f, dt)
    }

    fun computeBoneMatrix(bone: String, p: RigParams, out: Matrix) {
        out.reset()
        // Shared body transform anchors boots near y=975
        val sx = 1f - p.squash * 0.25f
        val sy = 1f + p.squash * 0.35f
        out.postScale(sx, sy, 512f, 975f)
        out.postRotate(p.bodyTilt * 0.55f, 512f, 975f)
        out.postTranslate(p.bodyX, p.bodyY)

        if (bone == "head") {
            out.preTranslate(p.headYaw * 6f + lagHeadX * 0.2f, p.headPitch * 4f + lagHeadY * 0.2f)
            out.preRotate(p.headRoll + lagHeadRot * 0.35f, spec.headPivotX, spec.headPivotY)
        }
    }

    private sealed class DrawCmd(val zOrder: Int) {
        class Part(val spec: IskraPartSpec, val offsetX: Float = 0f, val offsetY: Float = 0f) : DrawCmd(spec.zOrder)
        class FaceBaseOverlay(z: Int) : DrawCmd(z)
        class FaceBrowsOverlay(z: Int) : DrawCmd(z)
        class CandleFlameOverlay(z: Int, val solo: Boolean, val soloOffsetX: Float, val soloOffsetY: Float) : DrawCmd(z)
        class PinGlowOverlay(z: Int, val pinKey: String) : DrawCmd(z)
    }

    fun render(
        canvas: Canvas,
        p: RigParams,
        currentBody: MascotView.Body,
        items: Set<IskraItem>,
        drawFaceBase: (Canvas) -> Unit,
        drawBrows: (Canvas) -> Unit,
        drawCandleFlame: (Canvas, Float, Float, Boolean) -> Unit,
        drawPinGlow: (Canvas, Float, Float) -> Unit,
    ) {
        cmds.clear()
        val hairItem = items.firstOrNull { it.slot == IskraSlot.HAIR }
        val outfitItem = items.firstOrNull { it.slot == IskraSlot.OUTFIT }
        val neckItem = items.firstOrNull { it.slot == IskraSlot.NECK }
        val eyesItem = items.firstOrNull { it.slot == IskraSlot.EYES }
        val wornProp = items.firstOrNull { it.slot == IskraSlot.PROP }

        val customSleeves = outfitItem?.customSleeves == true
        val candleActive = !customSleeves &&
            ((currentBody == MascotView.Body.CANDLE && wornProp == null) || wornProp == IskraItem.PROP_CANDLE)

        // Hair back + front + iconic pin (alternate hairstyles already include the baked hairpin)
        val pinKey: String
        if (hairItem != null) {
            spec.parts[hairItem.partId]?.let { cmds += DrawCmd.Part(it) }
            pinKey = hairItem.partId
        } else {
            spec.parts["hair_tail_l"]?.let { cmds += DrawCmd.Part(it) }
            spec.parts["hair_tail_r"]?.let { cmds += DrawCmd.Part(it) }
            spec.parts["hair_front"]?.let { cmds += DrawCmd.Part(it) }
            spec.parts["iconic_pin"]?.let { cmds += DrawCmd.Part(it) }
            pinKey = "default"
        }

        // Prop resolution: worn props stay cleanly in hand; default sweater + no conflicting prop holds candle during outages
        val activePropId: String? = when {
            customSleeves -> null
            wornProp != null -> wornProp.partId
            candleActive -> "prop_candle"
            else -> null
        }

        if (customSleeves) {
            spec.parts[outfitItem!!.partId]?.let { cmds += DrawCmd.Part(it) }
        } else {
            spec.parts["body"]?.let { cmds += DrawCmd.Part(it) }
            if (activePropId == null) {
                spec.parts["arm_l"]?.let { cmds += DrawCmd.Part(it) }
            } else {
                spec.parts[activePropId]?.let { cmds += DrawCmd.Part(it) }
            }
            spec.parts["arm_r"]?.let { cmds += DrawCmd.Part(it) }
        }

        if (neckItem != null) spec.parts[neckItem.partId]?.let { cmds += DrawCmd.Part(it) }
        if (eyesItem != null) spec.parts[eyesItem.partId]?.let { cmds += DrawCmd.Part(it) }

        spec.parts["head_base"]?.let { cmds += DrawCmd.Part(it) }
        cmds += DrawCmd.FaceBaseOverlay(50)
        cmds += DrawCmd.FaceBrowsOverlay(62)

        if (candleActive) {
            cmds += DrawCmd.CandleFlameOverlay(70, solo = false, soloOffsetX = 0f, soloOffsetY = 0f)
        }
        cmds += DrawCmd.PinGlowOverlay(76, pinKey)

        cmds.sortBy { it.zOrder }

        computeBoneMatrix("body", p, mBody)
        computeBoneMatrix("head", p, mHead)

        for (ci in cmds.indices) {
            val cmd = cmds[ci]
            when (cmd) {
                is DrawCmd.Part -> {
                    val baseMat = if (cmd.spec.parent == "head") mHead else mBody
                    val needsMod = cmd.spec.id == "acc_glasses" || cmd.offsetX != 0f || cmd.offsetY != 0f
                    val mat = if (!needsMod) baseMat else boneMatrix.also {
                        it.set(baseMat)
                        if (cmd.spec.id == "acc_glasses") {
                            it.preTranslate(p.headYaw * 3.5f, p.headPitch * 2.0f)
                        }
                        if (cmd.offsetX != 0f || cmd.offsetY != 0f) {
                            it.preTranslate(cmd.offsetX, cmd.offsetY)
                        }
                    }
                    canvas.save()
                    canvas.concat(mat)
                    bmpPaint.alpha = 255
                    val lagX = when (cmd.spec.id) {
                        "hair_tail_l" -> lagHairTailL
                        "hair_tail_r" -> lagHairTailR
                        "hair_front", "hair_waves", "hair_braid" -> lagHairFront
                        "arm_l", "prop_candle", "prop_phone", "prop_mug" -> lagArmL
                        "arm_r" -> lagArmR
                        "acc_scarf", "acc_headphones" -> lagOutfitSway
                        else -> lagHeadX
                    }
                    val lagY = when (cmd.spec.deformMode) {
                        IskraDeformMode.HAIR_TAIL_SWAY, IskraDeformMode.HAIR_FRONT_25D -> lagHeadY * 0.9f
                        else -> lagHeadY * 0.5f
                    }
                    deformer.draw(canvas, bitmap(cmd.spec.drawableRes), cmd.spec, bmpPaint, p.headYaw, p.headPitch, p.squash, lagX, lagY)
                    canvas.restore()
                }
                is DrawCmd.FaceBaseOverlay -> {
                    canvas.save()
                    canvas.concat(mHead)
                    canvas.translate(spec.faceAnchorX + p.headYaw * 7f, spec.faceAnchorY + p.headPitch * 4.5f)
                    canvas.scale(spec.faceScale, spec.faceScale)
                    drawFaceBase(canvas)
                    canvas.restore()
                }
                is DrawCmd.FaceBrowsOverlay -> {
                    canvas.save()
                    canvas.concat(mHead)
                    canvas.translate(spec.faceAnchorX + p.headYaw * 7f, spec.faceAnchorY + p.headPitch * 4.5f)
                    canvas.scale(spec.faceScale, spec.faceScale)
                    drawBrows(canvas)
                    canvas.restore()
                }
                is DrawCmd.CandleFlameOverlay -> {
                    canvas.save()
                    canvas.concat(mBody)
                    val wx = (if (cmd.solo) spec.candleSoloWickX else spec.candleWickX) + cmd.soloOffsetX
                    val wy = (if (cmd.solo) spec.candleSoloWickY else spec.candleWickY) + cmd.soloOffsetY
                    drawCandleFlame(canvas, wx, wy, cmd.solo)
                    canvas.restore()
                }
                is DrawCmd.PinGlowOverlay -> {
                    val anchor = spec.pinAnchors[cmd.pinKey] ?: (571f to 133f)
                    canvas.save()
                    canvas.concat(mHead)
                    drawPinGlow(canvas, anchor.first + p.headYaw * 8f, anchor.second + p.headPitch * 4f)
                    canvas.restore()
                }
            }
        }
    }

    companion object {
        private val sharedBitmaps = BitmapCache<Int, Bitmap>(6 * MIB, 24) { it.allocationByteCount }
    }
}
