package app.svitlograf

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Closed-form damped spring state ported from Catchlight (`catchlight-core/src/motion_response.rs`).
 * Advances relative to a linearly moving target so it remains unconditionally stable at any dt.
 */
class SpringState(var x: Double = 0.0, var velocity: Double = 0.0) {
    fun reset(value: Double = 0.0) {
        x = value
        velocity = 0.0
    }

    fun advance(start: Double, end: Double, dt: Double, omega: Double, damping: Double) {
        if (dt <= 1e-6 || omega <= 0.0) {
            x = end
            velocity = 0.0
            return
        }
        val slope = (end - start) / dt
        val e = x - start
        val u = velocity - slope
        val a = omega * damping
        val c: Double
        val s: Double
        when {
            damping < 1.0 -> {
                val b = omega * sqrt(1.0 - damping * damping)
                val decay = exp(-a * dt)
                c = decay * cos(b * dt)
                s = decay * sin(b * dt) / b
            }
            damping == 1.0 -> {
                val decay = exp(-a * dt)
                c = decay
                s = dt * decay
            }
            else -> {
                val b = omega * sqrt(damping * damping - 1.0)
                val slow = exp(-omega / (damping + b / omega) * dt)
                val fast = exp(-(a + b) * dt)
                c = (slow + fast) * 0.5
                s = slow * -(-2.0 * b * dt).let { exp(it) - 1.0 } / (2.0 * b)
            }
        }
        x = end + c * e + s * (u + a * e)
        velocity = slope + c * u - s * (a * u + omega * omega * e)
    }
}

/**
 * Catchlight-style scalar spring driver: follows a target and outputs lag (`value - target`)
 * scaled by `gain`. Always settles to zero lag at rest while exposing unclipped `value` to children.
 */
class MotionResponse(
    val periodSec: Float = 0.4f,
    val dampingRatio: Float = 0.65f,
    val gain: Float = 1f,
) {
    private val spring = SpringState()
    private var prevTarget = 0.0
    private var initialized = false

    var value: Float = 0f
        private set

    var lag: Float = 0f
        private set

    fun reset(target: Float = 0f) {
        spring.reset(target.toDouble())
        prevTarget = target.toDouble()
        value = target
        lag = 0f
        initialized = true
    }

    fun step(target: Float, dt: Float): Float {
        val t = target.toDouble()
        if (!initialized) {
            reset(target)
            return 0f
        }
        if (dt <= 0f) {
            lag = ((value - target) * gain)
            return lag
        }
        val omega = (2.0 * PI) / max(0.05f, periodSec).toDouble()
        spring.advance(prevTarget, t, dt.toDouble(), omega, max(0.05f, dampingRatio).toDouble())
        prevTarget = t
        value = spring.x.toFloat()
        lag = ((spring.x - t) * gain).toFloat()
        return lag
    }
}

enum class DeformMode { RIGID, GLASS_25D, CAP_25D, BASE_SQUASH, SCARF_SWAY, HANDLE_SWAY }

enum class OutfitSlot { HAT, BODY, NECK, HELD, GROUND }

enum class Outfit(
    val drawableRes: Int,
    val slot: OutfitSlot,
    val parentBone: String,
    val zOrder: Int,
    val hidesHandle: Boolean = false,
    val deformMode: DeformMode = DeformMode.RIGID,
    val pivotX: Float = 415f,
    val pivotY: Float = 416f,
) {
    BEANIE(R.drawable.mascot_item_beanie, OutfitSlot.HAT, "cap", 70, hidesHandle = true, deformMode = DeformMode.CAP_25D, pivotY = 260f),
    WINTER_HAT(R.drawable.mascot_item_winter_hat, OutfitSlot.HAT, "cap", 70, hidesHandle = true, deformMode = DeformMode.CAP_25D, pivotY = 260f),
    SANTA(R.drawable.mascot_item_santa, OutfitSlot.HAT, "cap", 70, hidesHandle = true, deformMode = DeformMode.CAP_25D, pivotY = 260f),
    HEADPHONES(R.drawable.mascot_item_headphones, OutfitSlot.HAT, "cap", 72, hidesHandle = true, deformMode = DeformMode.CAP_25D, pivotY = 300f),
    HEADLAMP(R.drawable.mascot_item_headlamp, OutfitSlot.HAT, "cap", 70, hidesHandle = false, deformMode = DeformMode.CAP_25D, pivotY = 280f),
    WREATH(R.drawable.mascot_item_wreath, OutfitSlot.HAT, "cap", 70, hidesHandle = false, deformMode = DeformMode.CAP_25D, pivotY = 270f),
    WHEAT_WREATH(R.drawable.mascot_item_wheat_wreath, OutfitSlot.HAT, "cap", 70, hidesHandle = false, deformMode = DeformMode.CAP_25D, pivotY = 230f),

    VYSHYVANKA(R.drawable.mascot_item_vyshyvanka, OutfitSlot.BODY, "body", 46, deformMode = DeformMode.SCARF_SWAY, pivotY = 620f),
    BLANKET(R.drawable.mascot_item_blanket, OutfitSlot.BODY, "body", 49, deformMode = DeformMode.SCARF_SWAY, pivotY = 580f),

    SCARF(R.drawable.mascot_item_scarf, OutfitSlot.NECK, "body", 47, deformMode = DeformMode.SCARF_SWAY, pivotY = 590f),
    FLAG_SCARF(R.drawable.mascot_item_flag_scarf, OutfitSlot.NECK, "body", 47, deformMode = DeformMode.SCARF_SWAY, pivotY = 590f),

    POWERBANK(R.drawable.mascot_item_powerbank, OutfitSlot.HELD, "body", 64, pivotX = 560f, pivotY = 580f),
    THERMOS(R.drawable.mascot_item_thermos, OutfitSlot.HELD, "body", 64, pivotX = 580f, pivotY = 590f),
    BOOK(R.drawable.mascot_item_book, OutfitSlot.HELD, "body", 64, pivotX = 485f, pivotY = 620f),
    BORSCHT(R.drawable.mascot_item_borscht, OutfitSlot.HELD, "body", 64, pivotX = 480f, pivotY = 640f),
    PYSANKA(R.drawable.mascot_item_pysanka, OutfitSlot.HELD, "body", 64, pivotX = 570f, pivotY = 580f),
    STAR(R.drawable.mascot_item_star, OutfitSlot.HELD, "body", 64, pivotX = 560f, pivotY = 540f),
    SUNFLOWER(R.drawable.mascot_item_sunflower, OutfitSlot.HELD, "body", 64, pivotX = 560f, pivotY = 560f),

    STATION(R.drawable.mascot_item_station, OutfitSlot.GROUND, "ground", 5, pivotX = 185f, pivotY = 700f),
    GENERATOR(R.drawable.mascot_item_generator, OutfitSlot.GROUND, "ground", 5, pivotX = 190f, pivotY = 720f),
    ;

    val occupiesHands: Boolean get() = slot == OutfitSlot.HELD || this == BLANKET

    fun conflictsWith(other: Outfit): Boolean =
        slot == other.slot || (occupiesHands && other.occupiesHands)
}

data class PartSpec(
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
    val deformMode: DeformMode,
)

class RigSpec(
    val canvasW: Float,
    val canvasH: Float,
    val faceAnchorX: Float,
    val faceAnchorY: Float,
    val faceScale: Float,
    val candleWickX: Float,
    val candleWickY: Float,
    val candleFloorWickX: Float,
    val candleFloorWickY: Float,
    val springs: Map<String, SpringConfig>,
    val parts: Map<String, PartSpec>,
) {
    data class SpringConfig(val periodSec: Float, val dampingRatio: Float, val gain: Float)

    companion object {
        @Volatile private var cachedSpec: RigSpec? = null

        fun load(res: Resources): RigSpec {
            cachedSpec?.let { return it }
            val raw = res.openRawResource(R.raw.mascot_rig).bufferedReader().use { it.readText() }
            return parse(raw).also { cachedSpec = it }
        }

        fun parse(jsonText: String): RigSpec {
            val root = JSONObject(jsonText)
            val canvas = root.getJSONArray("canvas")
            val face = root.getJSONArray("faceAnchor")
            val wick = root.getJSONArray("candleWick")
            val floorWick = root.optJSONArray("candleFloorWick")

            val springsObj = root.getJSONObject("springs")
            val springs = HashMap<String, SpringConfig>()
            for (k in springsObj.keys()) {
                val s = springsObj.getJSONObject(k)
                springs[k] = SpringConfig(
                    s.getDouble("periodSec").toFloat(),
                    s.getDouble("dampingRatio").toFloat(),
                    s.getDouble("gain").toFloat(),
                )
            }

            val partsObj = root.getJSONObject("parts")
            val parts = LinkedHashMap<String, PartSpec>()
            for (k in partsObj.keys()) {
                val p = partsObj.getJSONObject(k)
                val rect = p.getJSONArray("rect")
                val pivot = p.getJSONArray("pivot")
                parts[k] = PartSpec(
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
                    deformMode = DeformMode.valueOf(p.getString("deformMode")),
                )
            }

            return RigSpec(
                canvasW = canvas.getDouble(0).toFloat(),
                canvasH = canvas.getDouble(1).toFloat(),
                faceAnchorX = face.getDouble(0).toFloat(),
                faceAnchorY = face.getDouble(1).toFloat(),
                faceScale = root.getDouble("faceScale").toFloat(),
                candleWickX = wick.getDouble(0).toFloat(),
                candleWickY = wick.getDouble(1).toFloat(),
                candleFloorWickX = floorWick?.getDouble(0)?.toFloat() ?: 634f,
                candleFloorWickY = floorWick?.getDouble(1)?.toFloat() ?: 661f,
                springs = springs,
                parts = parts,
            )
        }

        // Explicit R.drawable references prevent R8 shrinkResources from stripping part layers.
        private fun drawableForPart(id: String): Int = when (id) {
            "foot_l" -> R.drawable.mascot_part_foot_l
            "foot_r" -> R.drawable.mascot_part_foot_r
            "arm_l" -> R.drawable.mascot_part_arm_l
            "arm_candle" -> R.drawable.mascot_part_arm_candle
            "base" -> R.drawable.mascot_part_base
            "base_candle" -> R.drawable.mascot_part_base_candle
            "glass_lit" -> R.drawable.mascot_part_glass_lit
            "glass_dim" -> R.drawable.mascot_part_glass_dim
            "glass_dark" -> R.drawable.mascot_part_glass_dark
            "glass_candle" -> R.drawable.mascot_part_glass_candle
            "handle" -> R.drawable.mascot_part_handle
            "cap" -> R.drawable.mascot_part_cap
            "candle_floor" -> R.drawable.mascot_part_candle_floor
            else -> throw IllegalArgumentException("Unknown mascot part: $id")
        }
    }
}

/** Continuous pose parameters in canonical rig space. */
class RigParams {
    var headYaw = 0f
    var headPitch = 0f
    var headRoll = 0f
    var bodyX = 0f
    var bodyY = 0f
    var bodyTilt = 0f
    var squash = 0f // + = tall/stretched, - = squashed wide

    var eyeX = 0f
    var eyeY = 0f
    var eyeOpenL = 1f
    var eyeOpenR = 1f
    var eyeSmile = 0f
    var eyeTired = 0f
    var eyeTear = 0f

    var browY = 0f
    var browTiltL = 0f
    var browTiltR = 0f
    var browArchR = 0f

    var mouthSmile = 0.5f // -1 frown .. 0 flat .. +1 big grin
    var mouthOpen = 0f
    var mouthWidth = 1f
    var mouthWave = 0f
    var mouthPucker = 0f

    var glow = 0.8f
    var blush = 0.65f
    var rays = 0f
    var zzz = 0f
    var candleAlpha = 0f

    fun copyFrom(o: RigParams) {
        headYaw = o.headYaw; headPitch = o.headPitch; headRoll = o.headRoll
        bodyX = o.bodyX; bodyY = o.bodyY; bodyTilt = o.bodyTilt; squash = o.squash
        eyeX = o.eyeX; eyeY = o.eyeY
        eyeOpenL = o.eyeOpenL; eyeOpenR = o.eyeOpenR
        eyeSmile = o.eyeSmile; eyeTired = o.eyeTired; eyeTear = o.eyeTear
        browY = o.browY; browTiltL = o.browTiltL; browTiltR = o.browTiltR; browArchR = o.browArchR
        mouthSmile = o.mouthSmile; mouthOpen = o.mouthOpen; mouthWidth = o.mouthWidth
        mouthWave = o.mouthWave; mouthPucker = o.mouthPucker
        glow = o.glow; blush = o.blush; rays = o.rays; zzz = o.zzz; candleAlpha = o.candleAlpha
    }

    fun lerpToward(t: RigParams, a: Float) {
        fun l(x: Float, y: Float) = x + (y - x) * a
        headYaw = l(headYaw, t.headYaw); headPitch = l(headPitch, t.headPitch); headRoll = l(headRoll, t.headRoll)
        bodyX = l(bodyX, t.bodyX); bodyY = l(bodyY, t.bodyY); bodyTilt = l(bodyTilt, t.bodyTilt); squash = l(squash, t.squash)
        eyeX = l(eyeX, t.eyeX); eyeY = l(eyeY, t.eyeY)
        eyeOpenL = l(eyeOpenL, t.eyeOpenL); eyeOpenR = l(eyeOpenR, t.eyeOpenR)
        eyeSmile = l(eyeSmile, t.eyeSmile); eyeTired = l(eyeTired, t.eyeTired); eyeTear = l(eyeTear, t.eyeTear)
        browY = l(browY, t.browY); browTiltL = l(browTiltL, t.browTiltL); browTiltR = l(browTiltR, t.browTiltR); browArchR = l(browArchR, t.browArchR)
        mouthSmile = l(mouthSmile, t.mouthSmile); mouthOpen = l(mouthOpen, t.mouthOpen); mouthWidth = l(mouthWidth, t.mouthWidth)
        mouthWave = l(mouthWave, t.mouthWave); mouthPucker = l(mouthPucker, t.mouthPucker)
        glow = l(glow, t.glow); blush = l(blush, t.blush); rays = l(rays, t.rays); zzz = l(zzz, t.zzz); candleAlpha = l(candleAlpha, t.candleAlpha)
    }
}

/**
 * Evaluates Catchlight-style 2.5D mesh vertices in canonical space and renders via `drawBitmapMesh`.
 * Zero per-frame heap allocations: grows reusable FloatArrays only when needed.
 */
class MeshDeformer {
    private var verts = FloatArray(0)

    fun buildMesh(
        mode: DeformMode,
        rx: Float, ry: Float, rw: Float, rh: Float,
        cols: Int, rows: Int,
        yaw: Float, pitch: Float, squash: Float,
        lagX: Float, lagY: Float,
        refCx: Float = rx + rw * 0.5f,
        refCy: Float = ry + rh * 0.5f,
        refInvHalfW: Float = 1f / max(1f, rw * 0.5f),
        refInvHalfH: Float = 1f / max(1f, rh * 0.5f),
    ): FloatArray {
        val count = (cols + 1) * (rows + 1) * 2
        if (verts.size < count) verts = FloatArray(count)
        val out = verts
        var idx = 0
        val invCols = 1f / cols
        val invRows = 1f / rows

        when (mode) {
            DeformMode.GLASS_25D -> {
                val uBells = bellTable(cols)
                val vBells = bellTable(rows)
                val absYaw4 = abs(yaw) * 4f
                val yaw26 = yaw * 26f
                val pitch14 = pitch * 14f
                val sq16 = squash * 16f
                val sq10 = squash * 10f
                for (row in 0..rows) {
                    val v = row * invRows
                    val y = ry + v * rh
                    val ny = (y - refCy) * refInvHalfH
                    val vBell = vBells[row]
                    val vDepth = 0.4f + 0.6f * vBell
                    val pRow = pitch14 * (0.18f + 0.82f * vBell)
                    val sqRowX = sq16 * vBell
                    val sqRowY = sq10 * ny * vBell
                    for (col in 0..cols) {
                        val x = rx + col * invCols * rw
                        val nx = (x - refCx) * refInvHalfW
                        val uBell = uBells[col]
                        val dx = yaw26 * (0.08f + 0.92f * uBell * vDepth) - absYaw4 * nx * uBell - sqRowX * nx
                        val dy = pRow * (0.25f + 0.75f * uBell) + sqRowY
                        out[idx++] = x + dx
                        out[idx++] = y + dy
                    }
                }
            }
            DeformMode.CAP_25D -> {
                for (row in 0..rows) {
                    val y = ry + row * invRows * rh
                    val hf = ((336f - y) / 180f).coerceIn(-0.1f, 1.35f)
                    val hfPos = if (hf > 0f) hf else 0f
                    val lagW = 0.4f + 0.6f * hfPos
                    val baseDx = yaw * (14f * hf - 4f) + lagX * lagW
                    val baseDy = pitch * (12f * hf - 3f) + lagY * lagW
                    val yawEdge = yaw * 5f * (1f - hf.coerceIn(0f, 1f))
                    for (col in 0..cols) {
                        val x = rx + col * invCols * rw
                        val nx = (x - refCx) * refInvHalfW
                        out[idx++] = x + baseDx
                        out[idx++] = y + baseDy + yawEdge * nx
                    }
                }
            }
            DeformMode.BASE_SQUASH -> {
                val vBells = bellTable(rows)
                for (row in 0..rows) {
                    val v = row * invRows
                    val y = ry + v * rh
                    val yawDx = yaw * 6f * (1f - v)
                    val sqK = squash * 12f * (0.3f + 0.7f * vBells[row])
                    val dy = squash * (0.5f - v) * 8f
                    for (col in 0..cols) {
                        val x = rx + col * invCols * rw
                        val nx = (x - refCx) * refInvHalfW
                        out[idx++] = x + yawDx - sqK * nx
                        out[idx++] = y + dy
                    }
                }
            }
            DeformMode.SCARF_SWAY -> {
                for (row in 0..rows) {
                    val y = ry + row * invRows * rh
                    val ny = (y - refCy) * refInvHalfH
                    val tHang = ((y - 550f) / 240f).coerceIn(0f, 1f)
                    val hang = tHang * tHang
                    val dx = lagX * 1.6f * hang + yaw * 6f * (1f - tHang)
                    val dy = lagY * 0.9f * hang - squash * ny * 5f * tHang
                    val yy = y + dy
                    for (col in 0..cols) {
                        val x = rx + col * invCols * rw
                        out[idx++] = x + dx
                        out[idx++] = yy
                    }
                }
            }
            DeformMode.HANDLE_SWAY -> {
                for (row in 0..rows) {
                    val y = ry + row * invRows * rh
                    val tArch = ((248f - y) / 180f).coerceIn(0f, 1f)
                    val sway = tArch * tArch
                    val dx = lagX * 2.1f * sway + yaw * 6f * tArch
                    val yy = y + pitch * 10f * tArch + lagY * 0.4f * sway
                    for (col in 0..cols) {
                        val x = rx + col * invCols * rw
                        out[idx++] = x + dx
                        out[idx++] = yy
                    }
                }
            }
            DeformMode.RIGID -> {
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
        part: PartSpec,
        paint: Paint,
        yaw: Float,
        pitch: Float,
        squash: Float,
        lagX: Float,
        lagY: Float,
    ) {
        if (part.deformMode == DeformMode.RIGID || part.meshCols <= 1 || part.meshRows <= 1 ||
            (abs(yaw) < 1e-4f && abs(pitch) < 1e-4f && abs(squash) < 1e-4f && abs(lagX) < 0.02f && abs(lagY) < 0.02f)
        ) {
            drawBitmapRect(canvas, bmp, part.x, part.y, part.w, part.h, paint)
            return
        }
        val cols = if (part.deformMode == DeformMode.GLASS_25D) part.meshCols else 1
        val m = buildMesh(
            part.deformMode,
            part.x, part.y, part.w, part.h,
            cols, part.meshRows,
            yaw, pitch, squash, lagX, lagY,
        )
        canvas.drawBitmapMesh(bmp, cols, part.meshRows, m, 0, null, 0, paint)
    }

    internal class CroppedOutfit(val bmp: Bitmap, val x: Float, val y: Float, val w: Float, val h: Float)

    internal fun drawCroppedOutfit(
        canvas: Canvas,
        cropped: CroppedOutfit,
        outfit: Outfit,
        canvasW: Float,
        canvasH: Float,
        paint: Paint,
        yaw: Float,
        pitch: Float,
        squash: Float,
        lagX: Float,
        lagY: Float,
    ) {
        if (cropped.w <= 0f || cropped.h <= 0f) return
        if (outfit.deformMode == DeformMode.RIGID ||
            (abs(yaw) < 1e-4f && abs(pitch) < 1e-4f && abs(squash) < 1e-4f && abs(lagX) < 0.02f && abs(lagY) < 0.02f)
        ) {
            drawBitmapRect(canvas, cropped.bmp, cropped.x, cropped.y, cropped.w, cropped.h, paint)
            return
        }
        val cols = if (outfit.deformMode == DeformMode.GLASS_25D) 4 else 1
        val rows = 6
        val m = buildMesh(
            outfit.deformMode,
            cropped.x, cropped.y, cropped.w, cropped.h,
            cols, rows,
            yaw, pitch, squash, lagX, lagY,
            refCx = canvasW * 0.5f,
            refCy = canvasH * 0.5f,
            refInvHalfW = 1f / max(1f, canvasW * 0.5f),
            refInvHalfH = 1f / max(1f, canvasH * 0.5f),
        )
        canvas.drawBitmapMesh(cropped.bmp, cols, rows, m, 0, null, 0, paint)
    }

    companion object {
        private val tmpSrc = Rect()
        private val tmpDst = RectF()
        private val bellTables = Array(16) { n ->
            if (n <= 0) FloatArray(0) else FloatArray(n + 1) { i -> sin(i.toDouble() / n * PI).toFloat() }
        }

        internal fun bellTable(n: Int): FloatArray =
            if (n < bellTables.size) bellTables[n] else FloatArray(n + 1) { i -> sin(i.toDouble() / n * PI).toFloat() }

        fun drawBitmapRect(canvas: Canvas, bmp: Bitmap, x: Float, y: Float, w: Float, h: Float, paint: Paint) {
            tmpSrc.set(0, 0, bmp.width, bmp.height)
            tmpDst.set(x, y, x + w, y + h)
            canvas.drawBitmap(bmp, tmpSrc, tmpDst, paint)
        }
    }
}

/**
 * Full 2.5D skeletal rig + chained MotionResponse springs + layer stack for Светлячок (Ліхтарик).
 */
class MascotRig(
    private val res: Resources,
    val spec: RigSpec = RigSpec.load(res),
) {
    private val deformer = MeshDeformer()
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val boneMatrix = Matrix()
    private val mGround = Matrix()
    private val mFeet = Matrix()
    private val mBody = Matrix()
    private val mHead = Matrix()
    private val mCap = Matrix()
    private val cmds = ArrayList<DrawCmd>(18)

    private fun spring(key: String, defPeriod: Float, defDamp: Float, defGain: Float): MotionResponse {
        val c = spec.springs[key]
        return if (c != null) MotionResponse(c.periodSec, c.dampingRatio, c.gain)
        else MotionResponse(defPeriod, defDamp, defGain)
    }

    val capX = spring("capX", 0.42f, 0.62f, 1.0f)
    val capY = spring("capY", 0.36f, 0.64f, 1.0f)
    val capRot = spring("capRot", 0.46f, 0.60f, 1.0f)
    val handle = spring("handle", 0.68f, 0.36f, 1.15f)
    val armL = spring("armL", 0.48f, 0.52f, 1.0f)
    val armCandle = spring("armCandle", 0.44f, 0.66f, 0.9f)
    val feet = spring("feet", 0.32f, 0.58f, 1.0f)
    val outfitX = spring("outfitX", 0.54f, 0.48f, 1.05f)
    val outfitY = spring("outfitY", 0.38f, 0.58f, 1.0f)

    // Evaluated spring lags for the current frame
    var lagCapX = 0f; private set
    var lagCapY = 0f; private set
    var lagCapRot = 0f; private set
    var lagHandle = 0f; private set
    var lagArmL = 0f; private set
    var lagArmCandle = 0f; private set
    var lagFeet = 0f; private set
    var lagOutfitX = 0f; private set
    var lagOutfitY = 0f; private set

    private fun bitmap(resId: Int): Bitmap = sharedBitmaps.getOrPut(resId) {
        BitmapFactory.decodeResource(res, resId)
    }

    private fun croppedOutfit(resId: Int): MeshDeformer.CroppedOutfit = sharedOutfits.getOrPut(resId) {
        val src = BitmapFactory.decodeResource(res, resId)
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        var t = 0
        top@ while (t < h) {
            val row = t * w
            for (x in 0 until w) if ((px[row + x] ushr 24) > 0) break@top
            t++
        }
        if (t >= h) {
            src.recycle()
            return@getOrPut MeshDeformer.CroppedOutfit(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), 0f, 0f, 0f, 0f)
        }
        var b = h - 1
        bot@ while (b > t) {
            val row = b * w
            for (x in 0 until w) if ((px[row + x] ushr 24) > 0) break@bot
            b--
        }
        var l = w - 1
        var r = 0
        for (y in t..b) {
            val row = y * w
            var x = 0
            while (x < l) {
                if ((px[row + x] ushr 24) > 0) { l = x; break }
                x++
            }
            x = w - 1
            while (x > r) {
                if ((px[row + x] ushr 24) > 0) { r = x; break }
                x--
            }
        }
        val pad = 2
        val cl = (l - pad).coerceAtLeast(0)
        val ct = (t - pad).coerceAtLeast(0)
        val cr = (r + 1 + pad).coerceAtMost(w)
        val cb = (b + 1 + pad).coerceAtMost(h)
        val cropped = Bitmap.createBitmap(src, cl, ct, cr - cl, cb - ct)
        if (cropped !== src) src.recycle()
        val kx = spec.canvasW / w
        val ky = spec.canvasH / h
        MeshDeformer.CroppedOutfit(cropped, cl * kx, ct * ky, (cr - cl) * kx, (cb - ct) * ky)
    }

    fun resetSprings(p: RigParams) {
        capX.reset(p.bodyX + p.headYaw * 12f)
        capY.reset(p.bodyY + p.headPitch * 8f)
        capRot.reset(p.bodyTilt + p.headRoll)
        handle.reset(capX.value * 0.4f + p.bodyTilt * 1.4f)
        armL.reset(p.bodyTilt * 1.5f + p.bodyY * 0.25f)
        armCandle.reset(p.bodyTilt * 0.8f + p.bodyY * 0.2f)
        feet.reset(p.bodyY)
        outfitX.reset(p.bodyX + p.headYaw * 10f)
        outfitY.reset(p.bodyY)
        lagCapX = 0f; lagCapY = 0f; lagCapRot = 0f; lagHandle = 0f
        lagArmL = 0f; lagArmCandle = 0f; lagFeet = 0f; lagOutfitX = 0f; lagOutfitY = 0f
    }

    fun stepSprings(p: RigParams, dt: Float) {
        lagCapX = capX.step(p.bodyX + p.headYaw * 12f, dt)
        lagCapY = capY.step(p.bodyY + p.headPitch * 8f, dt)
        lagCapRot = capRot.step(p.bodyTilt + p.headRoll, dt)
        // Child response reads parent's unclipped followed value (Catchlight MotionResponse rule)
        lagHandle = handle.step(capX.value * 0.4f + p.bodyTilt * 1.4f, dt)
        lagArmL = armL.step(p.bodyTilt * 1.5f + p.bodyY * 0.25f, dt)
        lagArmCandle = armCandle.step(p.bodyTilt * 0.8f + p.bodyY * 0.2f, dt)
        lagFeet = feet.step(p.bodyY, dt)
        lagOutfitX = outfitX.step(p.bodyX + p.headYaw * 10f, dt)
        lagOutfitY = outfitY.step(p.bodyY, dt)
    }

    /** Computes the world-canonical matrix for a bone in 830x832 space. */
    fun computeBoneMatrix(bone: String, p: RigParams, out: Matrix) {
        out.reset()
        when (bone) {
            "ground" -> Unit
            "feet" -> {
                val footY = p.bodyY * 0.58f + lagFeet * 0.45f
                out.postTranslate(p.bodyX * 0.65f, footY)
                out.postRotate(p.bodyTilt * 0.25f, 415f, 740f + footY)
            }
            "body" -> {
                val sx = 1f - p.squash * 0.45f
                val sy = 1f + p.squash * 0.65f
                out.postScale(sx, sy, 415f, 700f)
                out.postRotate(p.bodyTilt, 415f, 700f)
                out.postTranslate(p.bodyX, p.bodyY)
            }
            "head" -> {
                val sx = 1f - p.squash * 0.35f
                val sy = 1f + p.squash * 0.55f
                out.postScale(sx, sy, 415f, 650f)
                out.postRotate(p.bodyTilt + p.headRoll, 415f, 598f)
                out.postTranslate(p.bodyX + p.headYaw * 6f, p.bodyY + p.headPitch * 4f)
            }
            "cap" -> {
                val sx = 1f - p.squash * 0.25f
                val sy = 1f + p.squash * 0.35f
                out.postScale(sx, sy, 415f, 650f)
                out.postRotate(p.bodyTilt + p.headRoll + lagCapRot * 0.7f, 415f, 336f)
                out.postTranslate(
                    p.bodyX + p.headYaw * 10f + lagCapX * 0.45f,
                    p.bodyY + p.headPitch * 6f + lagCapY * 0.65f,
                )
            }
        }
    }

    private sealed class DrawCmd(val zOrder: Int) {
        class Part(val spec: PartSpec, val alpha: Float, val extraRotDeg: Float = 0f, val offsetX: Float = 0f, val offsetY: Float = 0f) : DrawCmd(spec.zOrder)
        class Item(val outfit: Outfit) : DrawCmd(outfit.zOrder)
        class InnerGlowOverlay(z: Int) : DrawCmd(z)
        class FaceOverlay(z: Int) : DrawCmd(z)
        class CandleFlameOverlay(z: Int, val onFloor: Boolean, val offsetX: Float = 0f, val offsetY: Float = 0f) : DrawCmd(z)
        class BodyOverlay(z: Int) : DrawCmd(z)
    }

    fun render(
        canvas: Canvas,
        p: RigParams,
        currentBody: MascotView.Body,
        prevBody: MascotView.Body?,
        bodyFade: Float,
        outfits: Set<Outfit>,
        drawFace: (Canvas) -> Unit,
        drawInnerGlow: (Canvas) -> Unit,
        drawCandleFlame: (Canvas, Float, Boolean) -> Unit,
        drawOverBody: ((Canvas) -> Unit)? = null,
    ) {
        cmds.clear()
        val hideHandle = outfits.any { it.hidesHandle }
        val blanketOn = Outfit.BLANKET in outfits
        val hasHeld = outfits.any { it.slot == OutfitSlot.HELD }
        val candleOnFloor = blanketOn || hasHeld
        val floorDx = if (hasHeld) 58f else 0f
        val floorDy = if (hasHeld) 16f else 0f

        fun addBodyParts(body: MascotView.Body, alpha: Float) {
            if (alpha <= 0.01f) return
            val glassId = when (body) {
                MascotView.Body.LIT -> "glass_lit"
                MascotView.Body.DIM -> "glass_dim"
                MascotView.Body.DARK -> "glass_dark"
                MascotView.Body.CANDLE -> "glass_candle"
            }
            val baseId = if (body == MascotView.Body.CANDLE) "base_candle" else "base"
            spec.parts[glassId]?.let { cmds += DrawCmd.Part(it, alpha) }
            spec.parts[baseId]?.let { cmds += DrawCmd.Part(it, alpha) }
            if (body == MascotView.Body.CANDLE) {
                if (candleOnFloor) {
                    // Blanket or held item occupies his hand: place standalone candle beside him on the floor
                    spec.parts["candle_floor"]?.let { cmds += DrawCmd.Part(it, alpha, offsetX = floorDx, offsetY = floorDy) }
                } else {
                    spec.parts["arm_l"]?.let { cmds += DrawCmd.Part(it, alpha, extraRotDeg = (lagArmL * 3.5f + p.bodyTilt * 1.2f).coerceIn(-16f, 16f)) }
                    spec.parts["arm_candle"]?.let { cmds += DrawCmd.Part(it, alpha, extraRotDeg = (lagArmCandle * 1.4f - p.bodyTilt * 0.5f).coerceIn(-9f, 9f)) }
                }
            }
        }

        // Rigid / shared parts
        spec.parts["foot_l"]?.let { cmds += DrawCmd.Part(it, 1f, extraRotDeg = (-p.bodyY * 0.25f - lagFeet * 0.3f).coerceIn(-12f, 12f)) }
        spec.parts["foot_r"]?.let { cmds += DrawCmd.Part(it, 1f, extraRotDeg = (p.bodyY * 0.25f + lagFeet * 0.3f).coerceIn(-12f, 12f)) }
        if (!hideHandle) {
            spec.parts["handle"]?.let {
                cmds += DrawCmd.Part(it, 1f, extraRotDeg = 0f)
            }
        }
        spec.parts["cap"]?.let { cmds += DrawCmd.Part(it, 1f) }

        // Body skin (cross-fading cleanly if switching mood skins)
        if (prevBody != null && prevBody != currentBody && bodyFade < 1f) {
            addBodyParts(prevBody, 1f)
            addBodyParts(currentBody, bodyFade)
        } else {
            addBodyParts(currentBody, 1f)
        }

        // Inner glow stays inside the glass (z=41); face draws over outfits (2.0 rule: only sunglasses cover eyes).
        cmds += DrawCmd.InnerGlowOverlay(41)
        cmds += DrawCmd.FaceOverlay(FACE_Z)
        if (drawOverBody != null) cmds += DrawCmd.BodyOverlay(48)

        // Candle live flame sits right above arm_candle (or candle_floor when blanket is worn)
        val candleA = when {
            currentBody == MascotView.Body.CANDLE && prevBody != null && prevBody != MascotView.Body.CANDLE -> bodyFade
            currentBody == MascotView.Body.CANDLE -> 1f
            prevBody == MascotView.Body.CANDLE && bodyFade < 1f -> 1f - bodyFade
            else -> 0f
        }
        if (candleA > 0.02f) {
            cmds += DrawCmd.CandleFlameOverlay(62, onFloor = candleOnFloor, offsetX = floorDx, offsetY = floorDy)
        }

        for (item in outfits) {
            cmds += DrawCmd.Item(item)
        }

        cmds.sortBy { it.zOrder }

        computeBoneMatrix("ground", p, mGround)
        computeBoneMatrix("feet", p, mFeet)
        computeBoneMatrix("body", p, mBody)
        computeBoneMatrix("head", p, mHead)
        computeBoneMatrix("cap", p, mCap)
        fun boneFor(name: String): Matrix = when (name) {
            "feet" -> mFeet
            "body" -> mBody
            "head" -> mHead
            "cap" -> mCap
            else -> mGround
        }

        for (ci in cmds.indices) {
            val cmd = cmds[ci]
            when (cmd) {
                is DrawCmd.Part -> {
                    val baseMat = boneFor(cmd.spec.parent)
                    val needsMod = cmd.spec.id == "handle" || cmd.extraRotDeg != 0f || cmd.offsetX != 0f || cmd.offsetY != 0f
                    val mat = if (!needsMod) baseMat else boneMatrix.also {
                        it.set(baseMat)
                        if (cmd.spec.id == "handle") {
                            // Follow CAP_25D lug offset at y=260 so wire ends stay seated inside cap
                            val lugH = (336f - 260f) / 180f
                            it.preTranslate(
                                p.headYaw * (14f * lugH - 4f) + lagCapX * (0.4f + 0.6f * lugH),
                                p.headPitch * (12f * lugH - 3f) + lagCapY * (0.4f + 0.6f * lugH),
                            )
                        }
                        if (cmd.extraRotDeg != 0f) {
                            it.preRotate(cmd.extraRotDeg, cmd.spec.pivotX, cmd.spec.pivotY)
                        }
                        if (cmd.offsetX != 0f || cmd.offsetY != 0f) {
                            it.preTranslate(cmd.offsetX, cmd.offsetY)
                        }
                    }
                    canvas.save()
                    canvas.concat(mat)
                    bmpPaint.alpha = (cmd.alpha.coerceIn(0f, 1f) * 255).toInt()
                    deformer.draw(
                        canvas,
                        bitmap(cmd.spec.drawableRes),
                        cmd.spec,
                        bmpPaint,
                        p.headYaw, p.headPitch, p.squash,
                        if (cmd.spec.id == "handle") lagHandle * 2.2f - p.bodyTilt * 1.5f else lagCapX,
                        lagCapY,
                    )
                    canvas.restore()
                }
                is DrawCmd.InnerGlowOverlay -> {
                    canvas.save()
                    canvas.concat(mHead)
                    drawInnerGlow(canvas)
                    canvas.restore()
                }
                is DrawCmd.FaceOverlay -> {
                    canvas.save()
                    canvas.concat(mHead)
                    canvas.translate(
                        spec.faceAnchorX + p.headYaw * 24f,
                        spec.faceAnchorY + (if (blanketOn) -8f else 0f) + p.headPitch * 14f,
                    )
                    canvas.scale(spec.faceScale, spec.faceScale)
                    drawFace(canvas)
                    canvas.restore()
                }
                is DrawCmd.BodyOverlay -> {
                    canvas.save()
                    canvas.concat(mBody)
                    drawOverBody?.invoke(canvas)
                    canvas.restore()
                }
                is DrawCmd.CandleFlameOverlay -> {
                    if (cmd.onFloor) {
                        boneMatrix.set(mGround)
                        if (cmd.offsetX != 0f || cmd.offsetY != 0f) {
                            boneMatrix.preTranslate(cmd.offsetX, cmd.offsetY)
                        }
                    } else {
                        boneMatrix.set(mBody)
                        val armRot = (lagArmCandle * 1.4f - p.bodyTilt * 0.5f).coerceIn(-9f, 9f)
                        val armPivot = spec.parts["arm_candle"]
                        if (armPivot != null && armRot != 0f) {
                            boneMatrix.preRotate(armRot, armPivot.pivotX, armPivot.pivotY)
                        }
                    }
                    canvas.save()
                    canvas.concat(boneMatrix)
                    drawCandleFlame(canvas, candleA, cmd.onFloor)
                    canvas.restore()
                }
                is DrawCmd.Item -> {
                    canvas.save()
                    canvas.concat(boneFor(cmd.outfit.parentBone))
                    bmpPaint.alpha = 255
                    deformer.drawCroppedOutfit(
                        canvas,
                        croppedOutfit(cmd.outfit.drawableRes),
                        cmd.outfit,
                        spec.canvasW,
                        spec.canvasH,
                        bmpPaint,
                        p.headYaw, p.headPitch, p.squash,
                        lagOutfitX, lagOutfitY,
                    )
                    canvas.restore()
                }
            }
        }
    }

    companion object {
        /** Above every outfit layer (max 72). */
        const val FACE_Z = 90
        private val sharedBitmaps = BitmapCache<Int, Bitmap>(3 * MIB, 24) { it.allocationByteCount }
        private val sharedOutfits = BitmapCache<Int, MeshDeformer.CroppedOutfit>(4 * MIB, 16) { it.bmp.allocationByteCount }
    }
}
