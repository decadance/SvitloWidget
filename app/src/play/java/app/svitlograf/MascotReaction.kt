package app.svitlograf

import app.svitlograf.MascotView.Mood
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class MascotReaction(val seconds: Float) {
    WINK(.68f), YAWN(2.25f), STRETCH(1.9f), TIMER(1.55f);

    fun allowed(mood: Mood, countdown: Boolean) = when (this) {
        WINK -> mood == Mood.CALM || mood == Mood.CHEERFUL || mood == Mood.RADIANT || mood == Mood.HOPEFUL
        YAWN -> mood == Mood.SLEEP || mood == Mood.CANDLE || mood == Mood.CALM
        STRETCH -> mood != Mood.SAD && mood != Mood.ALERT && mood != Mood.JOY
        TIMER -> countdown && mood != Mood.SLEEP && mood != Mood.JOY
    }

    fun applyTo(p: RigParams, phase: Float) {
        if (phase <= 0f || phase >= 1f) return
        val wave = sin(phase * PI.toFloat())
        val amount = wave * wave
        when (this) {
            WINK -> {
                p.eyeSmile *= 1f - amount
                p.eyeOpenL *= 1f - (amount * 1.45f).coerceAtMost(1f)
                p.headRoll -= 6f * amount
                p.browArchR += .65f * amount
                p.mouthSmile += (1f - p.mouthSmile) * amount
            }
            YAWN -> {
                p.eyeOpenL *= 1f - amount
                p.eyeOpenR *= 1f - amount
                p.eyeTired += (1f - p.eyeTired) * amount
                p.mouthPucker = amount
                p.headPitch -= .36f * amount
                p.bodyY -= 5f * amount
                p.squash += .03f * amount
            }
            STRETCH -> {
                val reach = amount * (1f - .24f * sin(phase * 2f * PI.toFloat()))
                p.squash += .075f * reach
                p.bodyY -= 9f * reach
                p.headPitch -= .22f * reach
                p.bodyTilt += 4f * wave * sin(phase * 2f * PI.toFloat())
                p.eyeOpenL *= 1f - .75f * amount
                p.eyeOpenR *= 1f - .75f * amount
            }
            TIMER -> {
                val glance = (amount * 2f).coerceAtMost(1f)
                p.eyeSmile *= 1f - glance
                p.eyeX += (-.9f - p.eyeX) * glance
                p.eyeY += (.52f - p.eyeY) * glance
                p.headYaw += (-.55f - p.headYaw) * amount
                p.headPitch += (.28f - p.headPitch) * amount
                p.headRoll -= 4f * amount
            }
        }
    }
}

internal class IdleReactions(private val random: Random = Random.Default) {
    private var next = random.nextFloat() * 3f + 3f
    private var start = 0f
    private var last: MascotReaction? = null
    var active: MascotReaction? = null
        private set

    fun update(clock: Float, mood: Mood, countdown: Boolean, interacting: Boolean) {
        val current = active
        if (interacting || current != null && (!current.allowed(mood, countdown) || clock - start >= current.seconds)) {
            active = null
            next = clock + if (interacting) 3f else 7f + random.nextFloat() * 9f
        }
        if (clock < next || active != null) return
        val choices = MascotReaction.entries.filter { it.allowed(mood, countdown) }
        active = if (choices.size > 1) choices.filterNot { it == last }.random(random) else choices.singleOrNull()
        last = active
        start = clock
        next = clock + 3f
    }

    fun applyTo(p: RigParams, clock: Float) {
        active?.let { it.applyTo(p, (clock - start) / it.seconds) }
    }
}
