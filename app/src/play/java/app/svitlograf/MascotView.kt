package app.svitlograf

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Ліхтарик (Светлячок): 2.5D skeletal lantern mascot with mesh deformation,
 * chained spring physics, modular outfits, interactive gaze, and expressive moods.
 * The Гардероб items ([Item], stored in prefs) map onto the rig's [Outfit] layers; the sunglasses
 * and the fairy lights have no picture and are drawn in code.
 */
class MascotView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    enum class Body { LIT, DIM, DARK, CANDLE }
    enum class Character(val label: Int) { LANTERN(R.string.mascot_lantern), ISKRA(R.string.mascot_iskra) }
    enum class Framing { FULL, WAIST, FACE }
    enum class Eyes { OPEN, HAPPY, CLOSED, TIRED }
    enum class Mouth { SMILE, GRIN, O, FROWN, FLAT, WAVE, SMALL }
    enum class Brows { NONE, SAD, WORRY, RAISED }

    enum class Mood(
        val body: Body, val glow: Float, val eyes: Eyes, val mouth: Mouth, val brows: Brows = Brows.NONE,
        val breath: Float = 4.2f, val amp: Float = 1f, val look: Boolean = false, val lookY: Float = 0f,
        val hop: Boolean = false, val blush: Boolean = true, val label: Int,
    ) {
        RADIANT(Body.LIT, 1f, Eyes.HAPPY, Mouth.GRIN, breath = 3.4f, amp = 1.2f, label = R.string.mascot_radiant),
        CHEERFUL(Body.LIT, .95f, Eyes.OPEN, Mouth.GRIN, breath = 3.7f, label = R.string.mascot_cheerful),
        THOUGHTFUL(Body.LIT, .78f, Eyes.OPEN, Mouth.SMALL, Brows.RAISED, breath = 4.6f, label = R.string.mascot_thoughtful),
        HOPEFUL(Body.DIM, .48f, Eyes.OPEN, Mouth.SMILE, Brows.RAISED, breath = 3.2f, lookY = -1f, label = R.string.mascot_hopeful),
        CALM(Body.LIT, .8f, Eyes.OPEN, Mouth.SMILE, label = R.string.mascot_calm),
        ALERT(Body.LIT, .75f, Eyes.OPEN, Mouth.O, Brows.WORRY, breath = 2.6f, amp = 1.1f, look = true, label = R.string.mascot_alert),
        SAD(Body.DIM, .3f, Eyes.OPEN, Mouth.FROWN, Brows.SAD, breath = 5.2f, amp = .7f, lookY = 3f, label = R.string.mascot_sad),
        CANDLE(Body.CANDLE, 0f, Eyes.TIRED, Mouth.FLAT, breath = 5f, amp = .7f, blush = false, label = R.string.mascot_candle),
        JOY(Body.LIT, 1f, Eyes.HAPPY, Mouth.GRIN, breath = 2.2f, amp = 1.6f, hop = true, label = R.string.mascot_joy),
        CONFUSED(Body.LIT, .55f, Eyes.OPEN, Mouth.WAVE, Brows.RAISED, label = R.string.mascot_confused),
        SLEEP(Body.DIM, .35f, Eyes.CLOSED, Mouth.SMALL, breath = 6.5f, amp = .9f, label = R.string.mascot_sleep),
    }

    /** Wardrobe sections, in the order the Гардероб sheet lists them. One item per slot. */
    enum class Slot(val label: Int) {
        HEAD(R.string.wear_slot_head), NECK(R.string.wear_slot_neck), HAND(R.string.wear_slot_hand),
        GROUND(R.string.wear_slot_ground), EYES(R.string.wear_slot_eyes),
    }

    /**
     * Wardrobe items. Picture layers share the body's framing; the sunglasses and the fairy lights are drawn in code.
     * Names are stored in prefs, so never rename one.
     */
    enum class Item(val slot: Slot, val layer: Int?, val label: Int) {
        BEANIE(Slot.HEAD, R.drawable.mascot_item_beanie, R.string.wear_beanie),
        SANTA(Slot.HEAD, R.drawable.mascot_item_santa, R.string.wear_santa),
        HEADLAMP(Slot.HEAD, R.drawable.mascot_item_headlamp, R.string.wear_headlamp),
        WINTER_HAT(Slot.HEAD, R.drawable.mascot_item_winter_hat, R.string.wear_winter_hat),
        HEADPHONES(Slot.HEAD, R.drawable.mascot_item_headphones, R.string.wear_headphones),
        WREATH(Slot.HEAD, R.drawable.mascot_item_wreath, R.string.wear_wreath),
        WHEAT_WREATH(Slot.HEAD, R.drawable.mascot_item_wheat_wreath, R.string.wear_wheat_wreath),
        SCARF(Slot.NECK, R.drawable.mascot_item_scarf, R.string.wear_scarf),
        FLAG_SCARF(Slot.NECK, R.drawable.mascot_item_flag_scarf, R.string.wear_flag_scarf),
        VYSHYVANKA(Slot.NECK, R.drawable.mascot_item_vyshyvanka, R.string.wear_vyshyvanka),
        GARLAND(Slot.NECK, null, R.string.wear_garland),
        BLANKET(Slot.NECK, R.drawable.mascot_item_blanket, R.string.wear_blanket),
        POWERBANK(Slot.HAND, R.drawable.mascot_item_powerbank, R.string.wear_powerbank),
        THERMOS(Slot.HAND, R.drawable.mascot_item_thermos, R.string.wear_thermos),
        SUNFLOWER(Slot.HAND, R.drawable.mascot_item_sunflower, R.string.wear_sunflower),
        STAR(Slot.HAND, R.drawable.mascot_item_star, R.string.wear_star),
        PYSANKA(Slot.HAND, R.drawable.mascot_item_pysanka, R.string.wear_pysanka),
        BOOK(Slot.HAND, R.drawable.mascot_item_book, R.string.wear_book),
        BORSCHT(Slot.HAND, R.drawable.mascot_item_borscht, R.string.wear_borscht),
        STATION(Slot.GROUND, R.drawable.mascot_item_station, R.string.wear_station),
        GENERATOR(Slot.GROUND, R.drawable.mascot_item_generator, R.string.wear_generator),
        SHADES(Slot.EYES, null, R.string.wear_shades),
        ;

        /** The rig layer with the same name; null for the items drawn in code. */
        val outfit: Outfit? get() = Outfit.entries.firstOrNull { it.name == name }

        /** Items that occupy both or one of the mascot's hands (mutually exclusive with each other). */
        val occupiesHands: Boolean get() = slot == Slot.HAND || this == BLANKET

        fun conflictsWith(other: Item): Boolean =
            slot == other.slot || (occupiesHands && other.occupiesHands)

        companion object {
            fun resolveWear(current: Set<Item>, item: Item, checked: Boolean): Set<Item> {
                val out = current.filterTo(LinkedHashSet()) { it != item && !it.conflictsWith(item) }
                if (checked) out += item
                return out
            }

            fun sanitizeWear(items: Iterable<Item>): Set<Item> {
                val out = LinkedHashSet<Item>()
                for (item in items) {
                    if (out.none { it.conflictsWith(item) }) out += item
                }
                return out
            }
        }
    }

    /** What he wears, at most one item per slot and no conflicting hand items. */
    var wear: Set<Item> = emptySet()
        set(v) {
            val clean = Item.sanitizeWear(v)
            if (clean == field) return
            field = clean; box = null
            outfits = clean.mapNotNullTo(LinkedHashSet()) { it.outfit }
            invalidate()
        }

    var character: Character = Character.LANTERN
        set(v) {
            if (v == field) return
            field = v
            box = null
            paramsInitialized = false
            updateDesc()
            invalidate()
        }

    var framing: Framing = Framing.FULL
        set(v) {
            if (v == field) return
            field = v
            invalidate()
        }

    var iskraWear: Set<IskraItem> = emptySet()
        set(v) {
            val clean = IskraItem.sanitizeWear(v)
            if (clean == field) return
            field = clean
            invalidate()
        }

    /** Idle animation speed (breathing, glow, hop, candle). 1 is normal; the debug panel changes it. */
    var speed = 1f
    var countdownVisible = false
    private val reactions = IdleReactions()

    var mood: Mood = Mood.CALM
        set(v) {
            if (v == field) return
            prevBody = field.body
            fadeAt = SystemClock.uptimeMillis()
            field = v
            updateDesc()
            invalidate()
        }

    /** Active outfit items (max one per slot when managed via [setOutfit] / [toggleOutfit]). */
    var outfits: Set<Outfit> = emptySet()
        set(value) {
            if (field == value) return
            field = value
            box = null
            invalidate()
        }

    fun setOutfit(outfit: Outfit) {
        outfits = outfits.filterTo(LinkedHashSet()) { !it.conflictsWith(outfit) }.apply { add(outfit) }
    }

    fun toggleOutfit(outfit: Outfit) {
        outfits = if (outfit in outfits) {
            outfits.filterTo(LinkedHashSet()) { it != outfit }
        } else {
            outfits.filterTo(LinkedHashSet()) { !it.conflictsWith(outfit) }.apply { add(outfit) }
        }
    }

    fun clearOutfits() {
        outfits = emptySet()
    }

    /** Aims Светлячок's 2.5D head and eyes toward normalized screen coordinates (-1..+1). */
    fun lookAt(nx: Float, ny: Float) {
        manualLook = true
        ltx = nx.coerceIn(-1f, 1f)
        lty = ny.coerceIn(-1f, 1f)
        invalidate()
    }

    fun clearLookTarget() {
        manualLook = false
        ltx = 0f
        lty = 0f
        invalidate()
    }

    /** The tap reaction: a springy hop and a blink. */
    fun bounce() = triggerTap()

    fun blink() { blinkStart = -1; blinkAt = SystemClock.uptimeMillis(); invalidate() }

    /** Looks to one side, then back. */
    fun glance() { lookAtTimer = SystemClock.uptimeMillis(); invalidate() }

    fun triggerTap() {
        tapAt = SystemClock.uptimeMillis()
        blinkAt = tapAt + 120
        invalidate()
    }

    private val rig by lazy { MascotRig(resources) }
    private val face = MascotFace()
    private val iskraRig by lazy { IskraRig(resources) }
    private val iskraFace by lazy { IskraFace() }
    private val fadeMaskPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private var fadeMaskH = -1f
    private val current = RigParams()
    private val target = RigParams()
    private val poseBuf = RigParams()
    private var paramsInitialized = false

    private var prevBody: Body? = null
    private var fadeAt = 0L
    private val t0 = SystemClock.uptimeMillis()
    private var lastFrameMs = t0
    private var blinkAt = t0 + 2500
    private var blinkStart = -1L
    private var lookAtTimer = t0 + 6000
    private var lookBackAt = -1L
    private var manualLook = false
    private var lx = 0f
    private var ly = 0f
    private var ltx = 0f
    private var lty = 0f
    private var tapAt = -1L
    private var clock = 0f

    private var touchDownX = 0f
    private var touchDownY = 0f
    private var touchDragging = false
    private val touchSlop by lazy { ViewConfiguration.get(context).scaledTouchSlop }

    init {
        isClickable = true
        updateDesc()
    }

    private fun updateDesc() {
        val fmt = if (character == Character.ISKRA) R.string.iskra_desc else R.string.mascot_desc
        contentDescription = context.getString(fmt, context.getString(mood.label))
    }

    private fun animating() = isAttachedToWindow && windowVisibility == VISIBLE && isShown && ValueAnimator.areAnimatorsEnabled()

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) lastFrameMs = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val cx = width * 0.5f
        val cy = height * 0.52f
        val radius = max(1f, min(width, height) * 0.45f)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = e.x
                touchDownY = e.y
                touchDragging = false
                lookAt((e.x - cx) / radius, (e.y - cy) / radius)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!touchDragging && hypot(e.x - touchDownX, e.y - touchDownY) > touchSlop) {
                    touchDragging = true
                    // He follows the finger: keep the scroll view from taking the gesture.
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                lookAt((e.x - cx) / radius, (e.y - cy) / radius)
            }
            MotionEvent.ACTION_UP -> {
                clearLookTarget()
                if (touchDragging) {
                    // A drag is not a click: cancel it so the Гардероб doesn't open.
                    val cancel = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }
                    super.onTouchEvent(cancel)
                    cancel.recycle()
                    return true
                }
                triggerTap()
            }
            MotionEvent.ACTION_CANCEL -> clearLookTarget()
        }
        return super.onTouchEvent(e)
    }

    internal fun cardPortrait(): Bitmap {
        val size = 512
        val portrait = MascotView(context)
        portrait.character = character
        portrait.mood = mood
        portrait.wear = wear
        portrait.iskraWear = iskraWear
        portrait.framing = framing
        portrait.layout(0, 0, size, size)
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            portrait.renderAt(Canvas(it), elapsedSec = 1.25f)
        }
    }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val s = 1f
        val m = mood
        val now = SystemClock.uptimeMillis()
        val live = animating()
        val dt = ((now - lastFrameMs).coerceIn(1L, 64L)) / 1000f
        lastFrameMs = now
        if (live) clock += dt * speed
        val t = clock

        fillMoodTarget(m, target)
        if (!paramsInitialized) {
            current.copyFrom(target)
            if (character == Character.ISKRA) iskraRig.resetSprings(current) else rig.resetSprings(current)
            paramsInitialized = true
        } else {
            val rate = if (live) 1f - exp(-9.5f * dt) else 1f
            current.lerpToward(target, rate)
        }

        // Autonomous blink & idle look-around
        var lid = 1f
        if (live) {
            reactions.update(t, m, countdownVisible, manualLook || tapAt >= 0)
            if (now >= blinkAt && blinkStart < 0 && reactions.active != MascotReaction.WINK) blinkStart = now
            if (blinkStart >= 0) {
                val d = (now - blinkStart).toFloat()
                if (d < 150f) {
                    lid = 1f - sin(d / 150f * PI.toFloat()) * 0.92f
                } else {
                    blinkStart = -1
                    blinkAt = now + if (Random.nextFloat() < .2f) 180 else 2800 + Random.nextLong(4200)
                }
            }
            if (!manualLook) {
                if (now >= lookAtTimer) {
                    val r = Random.nextFloat()
                    ltx = if (m.look) 0.72f else if (r < .4f) -0.62f else if (r < .8f) 0.62f else 0f
                    lty = (Random.nextFloat() - .5f) * 0.5f
                    lookAtTimer = now + if (m.look) 1700 else 4800 + Random.nextLong(6500)
                    lookBackAt = if (!m.look && ltx != 0f) now + 1500 else -1
                }
                if (lookBackAt in 0..now) {
                    ltx = 0f
                    lty = 0f
                    lookBackAt = -1
                }
            }
            val gazeLerp = 1f - exp(-8.5f * dt)
            lx += (ltx - lx) * gazeLerp
            ly += (lty - ly) * gazeLerp
        } else {
            lx = 0f
            ly = 0f
        }

        // Compose idle breathing, mood hop, tap squash-and-stretch, and 2.5D gaze turn
        val pose = poseBuf.apply { copyFrom(current) }
        var hopHeight = 0f
        val isIskra = character == Character.ISKRA
        if (live) {
            val breath = sin(t * 2f * PI.toFloat() / m.breath)
            pose.squash += (if (isIskra) 0.014f else 0.022f) * m.amp * breath
            pose.bodyY -= (if (isIskra) 2.2f else 2.5f) * m.amp * breath
            pose.headPitch += 0.04f * m.amp * breath
            pose.headYaw += lx * 0.78f + (if (m.look) 0.14f * sin(t * 2.1f) else 0.08f * sin(t * 0.7f))
            pose.headPitch += ly * 0.55f
            pose.headRoll += lx * (if (isIskra) 2.6f else 3.5f) + (if (isIskra) 1.0f else 1.4f) * sin(t * 1.1f)
            pose.bodyTilt += lx * (if (isIskra) 1.4f else 2.2f) + (if (m == Mood.JOY) (if (isIskra) 2.6f else 4.2f) * sin(t * PI.toFloat() * 2f / 1.1f) else 0f)
            pose.bodyX += lx * (if (isIskra) 3.5f else 4.5f)
            pose.eyeX = (lx + pose.eyeX * 0.25f).coerceIn(-1f, 1f)
            pose.eyeY = (ly + pose.eyeY).coerceIn(-1f, 1f)

            val hopScale = if (isIskra && framing != Framing.FULL) 0.58f else 1f
            if (m.hop) {
                val h = max(0f, sin(t * PI.toFloat() * 2f / 1.1f))
                hopHeight = h * h * 34f * hopScale
                pose.bodyY -= hopHeight
                pose.squash += (h - 0.35f) * (if (isIskra) 0.038f else 0.055f)
            }
            if (tapAt >= 0) {
                val d = (now - tapAt) / 1000f
                if (d > 1.1f) {
                    tapAt = -1
                } else {
                    val k = exp(-5f * d) * cos(d * 18f)
                    pose.squash -= (if (isIskra) 0.08f else 0.14f) * k
                    val tapHop = max(0f, sin(min(d, .45f) / .45f * PI.toFloat())) * 38f * hopScale
                    hopHeight = max(hopHeight, tapHop)
                    pose.bodyY -= tapHop
                    pose.bodyTilt += (if (isIskra) 3.2f else 5.5f) * exp(-4.5f * d) * sin(d * 14f)
                }
            }
            reactions.applyTo(pose, t)
            if (isIskra) iskraRig.stepSprings(pose, dt) else rig.stepSprings(pose, dt)
        } else {
            if (isIskra) iskraRig.resetSprings(pose) else rig.resetSprings(pose)
        }

        val fade = if (prevBody != null) min(1f, (now - fadeAt) / 600f) else 1f
        if (fade >= 1f) prevBody = null

        drawFrame(c, s, pose, m.body, prevBody, fade, t, live, hopHeight, lid, lid)

        if (live) postInvalidateOnAnimation()
    }

    /** Deterministic render entry point for unit and Robolectric visual snapshot tests. */
    fun renderAt(
        c: Canvas,
        elapsedSec: Float,
        yaw: Float = 0f,
        pitch: Float = 0f,
        hopPhase: Float = 0f,
        lid: Float = 1f,
        reaction: MascotReaction? = null,
        phase: Float = .5f,
    ) {
        if (width <= 0 || height <= 0) return
        val s = 1f
        val pose = poseBuf
        fillMoodTarget(mood, pose)
        pose.headYaw = (pose.headYaw + yaw).coerceIn(-1f, 1f)
        pose.headPitch = (pose.headPitch + pitch).coerceIn(-1f, 1f)
        pose.headRoll += yaw * 4.5f
        pose.bodyTilt += yaw * 2.5f
        pose.bodyX += yaw * 6f
        pose.eyeX = (yaw * 0.85f).coerceIn(-1f, 1f)
        pose.eyeY = (pitch * 0.7f + pose.eyeY).coerceIn(-1f, 1f)

        val hopHeight = if (hopPhase > 0f) sin(hopPhase * PI.toFloat()) * 36f else 0f
        pose.bodyY -= hopHeight
        if (hopPhase > 0f) pose.squash += 0.06f * sin(hopPhase * PI.toFloat())

        reaction?.applyTo(pose, phase)
        if (character == Character.ISKRA) {
            iskraRig.resetSprings(pose)
            if (yaw != 0f || hopPhase > 0f) {
                iskraRig.stepSprings(pose.apply { bodyX += yaw * 14f; bodyTilt += yaw * 6f }, 0.032f)
                pose.bodyX -= yaw * 14f
                pose.bodyTilt -= yaw * 6f
            }
        } else {
            rig.resetSprings(pose)
            // Briefly nudge spring lag if turned or hopping so secondary sway shows cleanly in static frames
            if (yaw != 0f || hopPhase > 0f) {
                rig.stepSprings(pose.apply { bodyX += yaw * 14f; bodyTilt += yaw * 6f }, 0.032f)
                pose.bodyX -= yaw * 14f
                pose.bodyTilt -= yaw * 6f
            }
        }

        drawFrame(c, s, pose, mood.body, null, 1f, elapsedSec, true, hopHeight, lid, lid)
    }

    private fun drawFrame(
        c: Canvas,
        s: Float,
        pose: RigParams,
        body: Body,
        prevBody: Body?,
        bodyFade: Float,
        t: Float,
        live: Boolean,
        hopHeight: Float,
        lidL: Float,
        lidR: Float,
    ) {
        if (character == Character.ISKRA) {
            drawIskraFrame(c, pose, body, t, live, hopHeight, lidL, lidR)
            return
        }
        // He and everything he wears fit inside this view: centred, standing on its bottom edge, with a tenth
        // of its height left above for the hop and the tap bounce. A wider outfit makes him a bit smaller;
        // the view (and the card around it) never changes size.
        val fb = spriteBox()
        val scale = min(width / fb.width(), height * 0.9f / fb.height())
        if (!(scale > 0f)) return

        c.save()
        c.translate(width / 2f - scale * fb.centerX(), height - scale * fb.bottom)
        c.scale(scale, scale)

        face.drawGroundShadow(c, pose.bodyX, hopHeight, pose.squash)
        face.drawRadiantRays(c, t, pose.rays)

        rig.render(
            canvas = c,
            p = pose,
            currentBody = body,
            prevBody = prevBody,
            bodyFade = bodyFade,
            outfits = outfits,
            drawFace = { fc ->
                face.drawFace(fc, pose, lidL, lidR, body == Body.CANDLE || body == Body.DARK, shades = Item.SHADES in wear && mood != Mood.SLEEP)
            },
            drawOverBody = if (Item.GARLAND in wear) { gc -> drawGarland(gc, t) } else null,
            drawInnerGlow = { gc -> face.drawInnerGlow(gc, pose.glow, t, live) },
            drawCandleFlame = { cc, alpha, onFloor ->
                face.drawCandleFlame(
                    cc,
                    if (onFloor) rig.spec.candleFloorWickX else rig.spec.candleWickX,
                    if (onFloor) rig.spec.candleFloorWickY else rig.spec.candleWickY,
                    t,
                    alpha,
                    if (onFloor) 0f else pose.bodyTilt * 1.4f + rig.lagArmCandle * 2.2f,
                )
            },
        )

        face.drawSleepZzz(c, t, pose.zzz)
        c.restore()
    }

    private fun drawIskraFrame(
        c: Canvas,
        pose: RigParams,
        body: Body,
        t: Float,
        live: Boolean,
        hopHeight: Float,
        lidL: Float,
        lidR: Float,
    ) {
        val crop = when (framing) {
            Framing.FULL -> iskraRig.spec.cropFull
            Framing.WAIST -> iskraRig.spec.cropWaist
            Framing.FACE -> iskraRig.spec.cropFace
        }
        val topRoom = if (framing == Framing.FULL) 0.90f else 0.93f
        val scale = min(width / crop.width(), height * topRoom / crop.height())
        if (!(scale > 0f)) return

        val softBottom = framing != Framing.FULL
        val layerId = if (softBottom) c.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null) else -1

        c.save()
        c.translate(width / 2f - scale * crop.centerX(), height - scale * crop.bottom)
        c.scale(scale, scale)

        if (framing == Framing.FULL) iskraFace.drawGroundShadow(c, pose.bodyX, hopHeight, pose.squash)
        iskraFace.drawRadiantRays(c, t, pose.rays)

        val dimMood = body == Body.CANDLE || body == Body.DARK || mood == Mood.SAD
        val wornProp = iskraWear.firstOrNull { it.slot == IskraSlot.PROP }
        val candleOnIskra = iskraWear.none { it.customSleeves } &&
            ((body == Body.CANDLE && wornProp == null) || wornProp == IskraItem.PROP_CANDLE)
        val pinGlow = if (body == Body.CANDLE && !candleOnIskra) maxOf(pose.glow, 0.68f) else pose.glow
        iskraRig.render(
            canvas = c,
            p = pose,
            currentBody = body,
            items = iskraWear,
            drawFaceBase = { fc -> iskraFace.drawFaceBase(fc, pose, lidL, lidR, dimMood, squintSmile = mood == Mood.JOY) },
            drawBrows = { fc -> iskraFace.drawBrows(fc, pose) },
            drawCandleFlame = { cc, wx, wy, solo ->
                iskraFace.drawCandleFlame(
                    cc,
                    wx,
                    wy,
                    t,
                    1f,
                    if (solo) 0f else pose.bodyTilt * 1.1f + iskraRig.lagArmL * 0.45f,
                )
            },
            drawPinGlow = { pc, px, py -> iskraFace.drawPinGlow(pc, px, py, pinGlow, t, live) },
        )

        iskraFace.drawSleepZzz(c, t, pose.zzz)
        c.restore()

        if (softBottom && layerId >= 0) {
            val h = height.toFloat()
            if (fadeMaskH != h) {
                fadeMaskH = h
                fadeMaskPaint.shader = LinearGradient(
                    0f, h * 0.84f, 0f, h,
                    Color.BLACK, Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
            }
            c.drawRect(0f, h * 0.84f, width.toFloat(), h, fadeMaskPaint)
            c.restoreToCount(layerId)
        }
    }

    private var box: RectF? = null

    /**
     * Where he and everything he wears is drawn, in the rig's 830×832 space. Every body part counts (the
     * candle arm too), so his size doesn't change with the mood, only with the outfit.
     */
    private fun spriteBox(): RectF = box ?: RectF().also { u ->
        rig.spec.parts.values.forEach { u.union(it.x, it.y, it.x + it.w, it.y + it.h) }
        u.union(u.left, u.top, u.right, 780f) // ground shadow
        outfits.forEach { u.union(opaqueBox(it.drawableRes)) }
        if (outfits.any { it.slot == OutfitSlot.HELD }) u.union(646f, 635f, 754f, 780f)
        if (Item.GARLAND in wear) u.union(240f, 480f, 600f, 720f)
        box = u
    }

    /** The layer's non-transparent area in rig space, from a quarter-size decode. */
    private fun opaqueBox(res: Int): RectF = OPAQUE.getOrPut(res) {
        val b = BitmapFactory.decodeResource(resources, res, BitmapFactory.Options().apply { inSampleSize = 4 })
            ?: return@getOrPut RectF()
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        b.recycle()
        var t = 0
        top@ while (t < h) {
            val row = t * w
            for (x in 0 until w) if (px[row + x] ushr 24 > 24) break@top
            t++
        }
        if (t >= h) return@getOrPut RectF()
        var btm = h - 1
        bot@ while (btm > t) {
            val row = btm * w
            for (x in 0 until w) if (px[row + x] ushr 24 > 24) break@bot
            btm--
        }
        var l = w - 1; var r = 0
        for (y in t..btm) {
            val row = y * w
            var x = 0
            while (x < l) { if (px[row + x] ushr 24 > 24) { l = x; break }; x++ }
            x = w - 1
            while (x > r) { if (px[row + x] ushr 24 > 24) { r = x; break }; x-- }
        }
        val kx = rig.spec.canvasW / w
        val ky = rig.spec.canvasH / h
        RectF(l * kx, t * ky, (r + 1) * kx, (btm + 1) * ky)
    }

    private val gFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val gPath = Path()

    /** Fairy lights: two strands across the glass and the base, bulbs twinkling on the idle clock. */
    private fun drawGarland(c: Canvas, t: Float) {
        c.save()
        c.scale(2f, 2f) // the strands were laid out on the old 415-px frame
        gStroke.color = WIRE; gStroke.alpha = 140; gStroke.strokeWidth = 1.2f
        for (q in GARLAND_STRANDS) {
            gPath.reset(); gPath.moveTo(q[0], q[1]); gPath.quadTo(q[2], q[3], q[4], q[5]); c.drawPath(gPath, gStroke)
        }
        var i = 0
        for (q in GARLAND_STRANDS) for (j in 0 until 8) {
            val u = (j + 0.5f) / 8f
            val v = 1 - u
            val x = v * v * q[0] + 2 * v * u * q[2] + u * u * q[4]
            val y = v * v * q[1] + 2 * v * u * q[3] + u * u * q[5]
            val a = (0.55f + 0.45f * sin(3 * t + 1.7f * i++)).coerceIn(0f, 1f)
            gFill.color = HALO; gFill.alpha = (255 * 0.35f * a).toInt(); c.drawCircle(x, y, 9f, gFill)
            gFill.color = BULB; gFill.alpha = (255 * a).toInt(); c.drawCircle(x, y, 4f, gFill)
        }
        c.restore()
    }

    private fun fillMoodTarget(m: Mood, out: RigParams) {
        out.headYaw = 0f; out.headPitch = 0f; out.headRoll = 0f
        out.bodyX = 0f; out.bodyY = 0f; out.bodyTilt = 0f; out.squash = 0f
        out.eyeX = 0f; out.eyeY = m.lookY * 0.16f
        out.eyeOpenL = 1f; out.eyeOpenR = 1f
        out.eyeSmile = 0f; out.eyeTired = 0f; out.eyeTear = 0f
        out.browY = 0f; out.browTiltL = 0f; out.browTiltR = 0f; out.browArchR = 0f
        out.mouthSmile = 0.5f; out.mouthOpen = 0f; out.mouthWidth = 1f
        out.mouthWave = 0f; out.mouthPucker = 0f
        out.glow = m.glow; out.blush = if (m.blush) 0.72f else 0f
        out.rays = 0f; out.zzz = 0f; out.candleAlpha = if (m.body == Body.CANDLE) 1f else 0f

        when (m) {
            Mood.RADIANT -> {
                out.eyeSmile = 1f
                out.mouthOpen = 0.95f; out.mouthSmile = 0.95f; out.mouthWidth = 1.05f
                out.browY = -2.5f
                out.rays = 0.85f
            }
            Mood.CHEERFUL -> {
                out.headRoll = -3f
                out.mouthOpen = .56f; out.mouthSmile = .9f; out.mouthWidth = 1.06f
                out.browY = -1.7f
                out.blush = .92f
            }
            Mood.THOUGHTFUL -> {
                out.headRoll = 5f; out.headPitch = .07f
                out.browArchR = .85f; out.browTiltL = .16f
                out.mouthSmile = .23f; out.mouthWidth = .72f
            }
            Mood.HOPEFUL -> {
                out.headPitch = -.19f; out.headRoll = -4f
                out.browY = -3f; out.browTiltL = .38f; out.browTiltR = .38f
                out.eyeY = -.39f; out.eyeTear = .26f
                out.mouthSmile = .83f; out.mouthWidth = .86f
                out.blush = .95f
            }
            Mood.CALM -> {
                out.mouthSmile = 0.65f
            }
            Mood.ALERT -> {
                out.browY = -1.5f; out.browTiltL = 0.28f; out.browTiltR = 0.28f
                out.mouthPucker = 1f
                out.headPitch = -0.06f
            }
            Mood.SAD -> {
                out.eyeTired = 0.42f; out.eyeTear = 0.9f
                out.browY = 0.5f; out.browTiltL = 0.65f; out.browTiltR = 0.65f
                out.mouthSmile = -0.65f; out.mouthWidth = 0.88f
                out.headPitch = 0.14f
            }
            Mood.CANDLE -> {
                out.eyeTired = 0.55f; out.eyeOpenL = 0.86f; out.eyeOpenR = 0.86f
                out.browY = 0.5f; out.browTiltL = 0.38f; out.browTiltR = 0.38f
                out.mouthSmile = -0.18f; out.mouthWidth = 0.8f
                out.headPitch = 0.08f
            }
            Mood.JOY -> {
                out.eyeSmile = 1f
                out.mouthOpen = 1f; out.mouthSmile = 1f; out.mouthWidth = 1.1f
                out.browY = -3f
                out.rays = 1f
            }
            Mood.CONFUSED -> {
                out.browTiltL = 0.1f; out.browArchR = 1f
                out.mouthWave = 1f
                out.headRoll = -5.5f; out.headYaw = 0.15f
            }
            Mood.SLEEP -> {
                out.eyeOpenL = 0f; out.eyeOpenR = 0f; out.eyeTired = 1f
                out.browY = 1.5f; out.browTiltL = -0.2f; out.browTiltR = -0.2f
                out.mouthSmile = 0.4f; out.mouthWidth = 0.65f
                out.headPitch = 0.12f
                out.zzz = 1f
            }
        }
    }

    companion object {
        private const val WIRE = 0xFF2F3B22.toInt()
        private const val BULB = 0xFFFFE9A0.toInt()
        private const val HALO = 0xFFFFD66B.toInt()
        private val GARLAND_STRANDS = arrayOf(
            floatArrayOf(134f, 262f, 207f, 300f, 281f, 250f),
            floatArrayOf(128f, 318f, 207f, 346f, 288f, 318f),
        )
        private val OPAQUE = HashMap<Int, RectF>()

        fun moodFor(configured: Boolean, power: Power, now: LocalDateTime, since: LocalDateTime?, next: LocalDateTime?, offTodayMin: Int,
                    deviation: Deviation = Deviation.NONE): Mood {
            if (!configured || power == Power.UNKNOWN) return Mood.CONFUSED
            val recent = since != null && kyivMillisBetween(since, now) in 0..600_000L
            if (recent) return if (power == Power.ON) Mood.JOY else Mood.SAD

            val remaining = next?.takeIf { deviation == Deviation.NONE }
                ?.let { kyivMillisBetween(now, it) }?.takeIf { it > 0 }
            if (power == Power.OFF) {
                return if (remaining != null && remaining <= 30 * 60_000L) Mood.HOPEFUL else Mood.CANDLE
            }
            if (remaining != null && remaining < 30 * 60_000L) return Mood.ALERT
            if (now.hour >= 23 || now.hour < 7) {
                val morning = (if (now.hour >= 23) now.toLocalDate().plusDays(1) else now.toLocalDate()).atTime(7, 0)
                if (remaining == null || remaining >= kyivMillisBetween(now, morning)) return Mood.SLEEP
            }
            return when {
                remaining != null && remaining < 60 * 60_000L -> Mood.THOUGHTFUL
                offTodayMin == 0 && deviation == Deviation.NONE -> Mood.RADIANT
                remaining != null && remaining > 180 * 60_000L -> Mood.CHEERFUL
                else -> Mood.CALM
            }
        }
    }
}
